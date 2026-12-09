package com.margelo.nitro.textfield

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.margelo.nitro.textfield.core.NitroUiControlledValue
import com.margelo.nitro.textfield.core.NitroUiModel
import java.util.concurrent.atomic.AtomicBoolean

// The TextField's model and Compose content, shared by the React Native and NitroUI hosts.

// The TextField component: Compose `BasicTextField(TextFieldState)`. The state belongs to
// the model, not the composition, so a React write is applied in `afterUpdate()` at once.

internal class TextFieldModel : NitroUiModel() {
  /**
   * The handshake. `unreported` is never set: edits are discrete, and setting it per
   * keystroke would make a fast typist's writes permanently stale.
   */
  val state = NitroUiControlledValue<String>("")

  /** What the user edits. Replaced, never cleared, by [reset]. Observed. */
  var textState by mutableStateOf(TextFieldState(""))

  var defaultValue: String? = null
  var didApplyDefault = false
  var placeholder by mutableStateOf<String?>(null)
  var multiline by mutableStateOf(false)
  var keyboardType by mutableStateOf("default")
  var autoCapitalize by mutableStateOf("sentences")
  var autoCorrect by mutableStateOf(true)
  var secureTextEntry by mutableStateOf(false)
  /** Read only by [NitroUiTextLimit] inside an edit, so not observed. */
  var maxLength: Int? = null
  var returnKeyType by mutableStateOf("default")
  var editable by mutableStateOf(true)
  var accessibilityLabel by mutableStateOf<String?>(null)
  /** Look and autofill. `null` keeps the Material theme's text style and no content type, which is
   *  what the React Native host never sets. Colours are ARGB. */
  var textColor by mutableStateOf<Int?>(null)
  var placeholderColor by mutableStateOf<Int?>(null)
  var fontSize by mutableStateOf<Double?>(null)
  var fontWeight by mutableStateOf<String?>(null)
  var textAlign by mutableStateOf<String?>(null)
  var autoComplete by mutableStateOf<String?>(null)
  /** `submit`, `blurAndSubmit` or `newline`; `null` is the original behaviour: a single line
   *  submits and blurs, multiline inserts a newline. */
  var submitBehavior by mutableStateOf<String?>(null)
  var sizingKey = ""
  var lastWrite = "none"

  var focused = false

  // What the last composition drew, written from a `SideEffect`; read by tests.
  var drawnSecure = false
  var drawnMultiline = false

  /** `focus()` / `blur()` as ticks: they must run where a focus owner exists. */
  var focusTick by mutableIntStateOf(0)
  var blurTick by mutableIntStateOf(0)

  var onChange: ((String, Double) -> Unit)? = null
  var onFocusChange: ((Boolean) -> Unit)? = null
  var onSubmit: ((String) -> Unit)? = null

  /** Republishes the harness snapshot; installed by the Hybrid View. */
  var publish: (() -> Unit)? = null

  val secureApplied: Boolean
    get() = secureTextEntry && !multiline

  val composing: Boolean
    get() = (textState.composition?.length ?: 0) > 0

  /**
   * The text [textState] is known to hold. A user edit is a difference from this, not
   * from `state.displayed`, which a default or a reset moves before the field is written.
   */
  var accounted = ""

  private var wasComposing = false

  // A `maxLength` cut that is waiting for an open composition to end: editing the field
  // inside a composition closes it and clears the IME's undo state.
  private var capOwed = false

  /** Runs a `value` write that a composition held back, once the composition ends. */
  var settle: (() -> Unit)? = null

  /** Decides a pending `value` write: applied, stale, or held back by an open composition. */
  fun applyWrite() {
    val js = state.js
    if (js != null && js != state.displayed) {
      lastWrite =
        when {
          // A write under an open IME composition destroys it. Held back, not queued:
          // `settle` decides again when the composition ends.
          composing -> "composing"
          state.reconcile() -> "applied"
          else -> "stale"
        }
    }
  }
  /** Writes the shown text into the field when they differ, never into an open composition. */
  fun syncText() {
    if (composing) {
      return
    }
    val field = textState
    val text = state.displayed
    if (field.text.toString() != text) {
      field.edit {
        replace(0, length, text)
        placeCursorBeforeCharAt(length)
      }
    }
    accounted = text
  }
  fun catchUp() = observe(textState.text.toString(), composing)

  /**
   * The field holds [observed]. An uncounted edit is counted and emitted, composing or
   * not: Gboard keeps every Latin word composing while autocorrect is on. Text past
   * `maxLength` is cut at a grapheme boundary, after any open composition ends. When a
   * composition ends, a write it held back is settled.
   */
  fun observe(observed: String, isComposing: Boolean) {
    var text = observed
    val limit = maxLength
    if (limit != null && text.length > limit) {
      val grewPastCap = text != accounted && text.length > accounted.length
      if (isComposing) {
        // The composition keeps its text; the cut is owed until one is reported over.
        if (grewPastCap) capOwed = true
      } else if (grewPastCap || capOwed) {
        val keep = NitroUiTextLimit.graphemeFloor(text, limit)
        text = text.substring(0, keep)
        textState.edit { replace(keep, length, "") }
        capOwed = false
      }
    } else {
      capOwed = false
    }
    val ended = wasComposing && !isComposing
    wasComposing = isComposing
    if (text != accounted) {
      accounted = text
      val eventCount = state.user(text)
      publish?.invoke()
      onChange?.invoke(text, eventCount.toDouble())
    }
    if (ended && lastWrite == "composing") {
      settle?.invoke()
    }
  }

  fun focusMoved(isFocused: Boolean) {
    if (focused == isFocused) {
      return
    }
    focused = isFocused
    publish?.invoke()
    onFocusChange?.invoke(isFocused)
  }

  override fun reset() {
    state.displayed = ""
    state.js = null
    state.unreported = null
    state.nativeEvents = 0
    state.jsEvents = 0
    textState = TextFieldState("")
    accounted = ""
    wasComposing = false
    capOwed = false
    defaultValue = null
    didApplyDefault = false
    placeholder = null
    multiline = false
    keyboardType = "default"
    autoCapitalize = "sentences"
    autoCorrect = true
    secureTextEntry = false
    maxLength = null
    returnKeyType = "default"
    editable = true
    accessibilityLabel = null
    textColor = null
    placeholderColor = null
    fontSize = null
    fontWeight = null
    textAlign = null
    autoComplete = null
    submitBehavior = null
    sizingKey = ""
    lastWrite = "none"
    focused = false
    drawnSecure = false
    drawnMultiline = false
    focusTick = 0
    blurTick = 0
    onChange = null
    onFocusChange = null
    onSubmit = null
  }
}

/**
 * `maxLength` as React Native enforces it: counted in UTF-16 units, cutting the inserted
 * text and never inside a grapheme cluster. The built-in `InputTransformation.maxLength`
 * refuses the whole edit instead.
 */
internal class NitroUiTextLimit(private val model: TextFieldModel) : InputTransformation {
  // `changes` is the one experimental member read here: it is what says which part
  // of the edit was inserted, which is the part RN cuts.
  @OptIn(ExperimentalFoundationApi::class)
  override fun TextFieldBuffer.transformInput() {
    val limit = model.maxLength ?: return
    // Within the limit, or an edit that did not grow the text (a deletion inside a
    // field a JS write put over it): nothing to cut.
    if (length <= limit || length <= originalText.length) {
      return
    }
    // Composing text is cut too, or an IME that composes whole words would exceed the limit.
    val changes = changes
    if (changes.changeCount != 1) {
      replace(graphemeFloor(asCharSequence(), limit), length, "")
      return
    }
    val range = changes.getRange(0)
    val allowed = limit - (length - range.length)
    if (allowed <= 0) {
      revertAllChanges()
      return
    }
    val inserted = asCharSequence().subSequence(range.start, range.end)
    val keep = graphemeFloor(inserted, allowed)
    replace(range.start + keep, range.end, "")
    placeCursorBeforeCharAt(range.start + keep)
  }

  companion object {
    /** The largest grapheme boundary of [text] at or before [limit]. */
    fun graphemeFloor(text: CharSequence, limit: Int): Int {
      if (limit >= text.length) return text.length
      if (limit <= 0) return 0
      // `java.text`, not `android.icu`: on Android it is ICU's character iterator
      // (extended grapheme clusters), and it also runs in a JVM unit test.
      val breaks = java.text.BreakIterator.getCharacterInstance()
      breaks.setText(text.toString())
      return if (breaks.isBoundary(limit)) limit else breaks.preceding(limit).coerceAtLeast(0)
    }
  }
}

/** The field's text styles, shared between every field drawn with one colour scheme. */
private object TextFieldStyleCache {
  private var scheme: ColorScheme? = null
  private var typography: Typography? = null
  private var text: TextStyle? = null
  private var placeholder: TextStyle? = null
  private var cursor: SolidColor? = null

  @Synchronized
  fun get(scheme: ColorScheme, typography: Typography): Triple<TextStyle, TextStyle, SolidColor> {
    if (this.scheme !== scheme || this.typography !== typography) {
      this.scheme = scheme
      this.typography = typography
      text = typography.bodyLarge.copy(color = scheme.onSurface)
      placeholder = typography.bodyLarge.copy(color = scheme.onSurfaceVariant)
      cursor = SolidColor(scheme.primary)
    }
    return Triple(text!!, placeholder!!, cursor!!)
  }
}

internal fun keyboardTypeOf(name: String, secure: Boolean): KeyboardType =
  when {
    // A secure number pad stays a number pad, as `inputType` NUMBER_VARIATION_PASSWORD
    // does in React Native.
    secure && name == "number-pad" -> KeyboardType.NumberPassword
    secure -> KeyboardType.Password
    name == "number-pad" -> KeyboardType.Number
    name == "decimal-pad" -> KeyboardType.Decimal
    // RN's `numeric` is a signed decimal on Android; Compose has no signed flag, and
    // `Decimal` is the nearest keyboard it offers.
    name == "numeric" -> KeyboardType.Decimal
    name == "email-address" -> KeyboardType.Email
    name == "phone-pad" -> KeyboardType.Phone
    name == "url" -> KeyboardType.Uri
    else -> KeyboardType.Text
  }

/** Whether return submits rather than inserting a newline. */
internal fun submitsOnReturn(model: TextFieldModel): Boolean =
  !model.multiline || (model.submitBehavior != null && model.submitBehavior != "newline")

/** The model's look over the theme's text style. */
internal fun styled(base: TextStyle, model: TextFieldModel, color: Int?): TextStyle {
  if (color == null && model.fontSize == null && model.fontWeight == null && model.textAlign == null) return base
  return base.copy(
    color = color?.let { Color(it) } ?: base.color,
    fontSize = model.fontSize?.sp ?: base.fontSize,
    fontWeight =
      when (model.fontWeight) {
        "medium" -> FontWeight.Medium
        "semibold" -> FontWeight.SemiBold
        "bold" -> FontWeight.Bold
        "regular" -> FontWeight.Normal
        else -> base.fontWeight
      },
    // Size changes leave the theme's line height behind; let it follow the font.
    lineHeight = if (model.fontSize != null) androidx.compose.ui.unit.TextUnit.Unspecified else base.lineHeight,
    textAlign =
      when (model.textAlign) {
        "center" -> TextAlign.Center
        "end" -> TextAlign.End
        "start" -> TextAlign.Start
        else -> base.textAlign
      },
  )
}

/** Where a single line's inner text sits in the field: its `textAlign` has no room to act. */
internal fun alignmentOf(textAlign: String?): Alignment =
  when (textAlign) {
    "center" -> Alignment.TopCenter
    "end" -> Alignment.TopEnd
    else -> Alignment.TopStart
  }

/** React Native's `autoComplete` names, as Compose autofill content types. */
internal fun contentTypeOf(name: String?): ContentType? =
  when (name) {
    "username" -> ContentType.Username
    "username-new" -> ContentType.NewUsername
    "password" -> ContentType.Password
    "new-password" -> ContentType.NewPassword
    "email" -> ContentType.EmailAddress
    "tel", "tel-device" -> ContentType.PhoneNumber
    "tel-country-code" -> ContentType.PhoneCountryCode
    "tel-national" -> ContentType.PhoneNumberNational
    "name" -> ContentType.PersonFullName
    "given-name" -> ContentType.PersonFirstName
    "family-name" -> ContentType.PersonLastName
    "middle-name" -> ContentType.PersonMiddleName
    "name-prefix" -> ContentType.PersonNamePrefix
    "name-suffix" -> ContentType.PersonNameSuffix
    "postal-code" -> ContentType.PostalCode
    "street-address", "postal-address" -> ContentType.PostalAddress
    "address-line1", "address-line-1" -> ContentType.AddressStreet
    "address-line2", "address-line-2" -> ContentType.AddressAuxiliaryDetails
    "postal-address-locality" -> ContentType.AddressLocality
    "postal-address-region" -> ContentType.AddressRegion
    "country", "postal-address-country" -> ContentType.AddressCountry
    "sms-otp", "one-time-code" -> ContentType.SmsOtpCode
    "cc-number" -> ContentType.CreditCardNumber
    "cc-csc" -> ContentType.CreditCardSecurityCode
    "cc-exp" -> ContentType.CreditCardExpirationDate
    "birthdate-full" -> ContentType.BirthDateFull
    "gender" -> ContentType.Gender
    else -> null
  }

internal fun imeActionOf(name: String, newline: Boolean): ImeAction =
  when {
    // Return inserts a newline in a multi-line field, as it does in RN; any other
    // action would take the key away from it.
    newline -> ImeAction.Default
    name == "done" -> ImeAction.Done
    name == "go" -> ImeAction.Go
    name == "next" -> ImeAction.Next
    name == "search" -> ImeAction.Search
    name == "send" -> ImeAction.Send
    else -> ImeAction.Default
  }

internal fun capitalizationOf(name: String): KeyboardCapitalization =
  when (name) {
    "none" -> KeyboardCapitalization.None
    "words" -> KeyboardCapitalization.Words
    "characters" -> KeyboardCapitalization.Characters
    else -> KeyboardCapitalization.Sentences
  }

/**
 * `autoCorrect={false}` as React Native sends it: `TYPE_TEXT_FLAG_NO_SUGGESTIONS`, which is the
 * flag that stops a keyboard offering suggestions and corrections - leaving the autocorrect flag
 * out is not enough. It is a text-class flag, so a non-text `inputType` is returned as it came.
 */
internal fun nuiApplyAutoCorrect(inputType: Int, autoCorrect: Boolean): Int =
  if (
    autoCorrect ||
      inputType and android.text.InputType.TYPE_MASK_CLASS !=
        android.text.InputType.TYPE_CLASS_TEXT
  ) {
    inputType
  } else {
    inputType or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
  }

/**
 * Decodes a configured keyboard back to React Native's names, for the test state. `numeric`
 * and `decimal-pad` both read back as `decimal-pad`: Compose has one keyboard for both.
 */
internal object NitroUiKeyboardNames {
  // The class is read first and the variation only inside `CLASS_TEXT`: the masks
  // overlap between classes (a number password and a text URI are the same bit).
  fun nameOfInputType(inputType: Int): String =
    when (inputType and android.text.InputType.TYPE_MASK_CLASS) {
      android.text.InputType.TYPE_CLASS_PHONE -> "phone-pad"
      android.text.InputType.TYPE_CLASS_NUMBER ->
        if (inputType and android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL != 0) {
          "decimal-pad"
        } else {
          "number-pad"
        }
      android.text.InputType.TYPE_CLASS_TEXT ->
        when (inputType and android.text.InputType.TYPE_MASK_VARIATION) {
          android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
          android.text.InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
          -> "email-address"
          android.text.InputType.TYPE_TEXT_VARIATION_URI -> "url"
          else -> "default"
        }
      else -> "default"
    }

  // The `CAP_*` bits overlap another class's flags, so only a text keyboard has
  // capitalisation to read.
  fun nameOfCapitalization(inputType: Int): String =
    when (inputType and android.text.InputType.TYPE_MASK_CLASS) {
      android.text.InputType.TYPE_CLASS_TEXT ->
        when {
          inputType and android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS != 0 ->
            "characters"
          inputType and android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS != 0 -> "words"
          inputType and android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES != 0 ->
            "sentences"
          else -> "none"
        }
      else -> "none"
    }

  // Compose writes `TYPE_TEXT_FLAG_AUTO_CORRECT` only for a text keyboard with autocorrect
  // enabled. Other classes carry no such flag, so [asked] answers for them.
  fun autoCorrectOf(inputType: Int, asked: Boolean): Boolean {
    if (inputType and android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS != 0) {
      return false
    }
    return (
      if (inputType and android.text.InputType.TYPE_MASK_CLASS ==
        android.text.InputType.TYPE_CLASS_TEXT
      ) {
        inputType and android.text.InputType.TYPE_TEXT_FLAG_AUTO_CORRECT != 0
      } else {
        asked
      }
    )
  }

  /**
   * Whether a keyboard handed `inputType` is left its suggestions and corrections:
   * `TYPE_TEXT_FLAG_NO_SUGGESTIONS` is the flag a keyboard reads for both, and the separate
   * multi-line bit says nothing about it.
   */
  fun suggestionsOf(inputType: Int): Boolean =
    inputType and android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS == 0

  fun nameOfKeyboardType(type: KeyboardType): String =
    when (type) {
      KeyboardType.Number, KeyboardType.NumberPassword -> "number-pad"
      KeyboardType.Decimal -> "decimal-pad"
      KeyboardType.Phone -> "phone-pad"
      KeyboardType.Email -> "email-address"
      KeyboardType.Uri -> "url"
      else -> "default"
    }

  fun nameOfCapitalization(capitalization: KeyboardCapitalization): String =
    when (capitalization) {
      KeyboardCapitalization.Words -> "words"
      KeyboardCapitalization.Characters -> "characters"
      KeyboardCapitalization.Sentences -> "sentences"
      else -> "none"
    }
}


@Composable
private fun TextFieldFields(model: TextFieldModel) {
  val state = model.textState
  val (themeText, themePlaceholder, cursor) =
    TextFieldStyleCache.get(MaterialTheme.colorScheme, MaterialTheme.typography)
  val textStyle = styled(themeText, model, model.textColor)
  val placeholderStyle = styled(themePlaceholder, model, model.placeholderColor)
  val limit = remember(model) { NitroUiTextLimit(model) }
  val focusRequester = remember { FocusRequester() }
  val focusManager = LocalFocusManager.current

  // `snapshotFlow` sees every change to the text, the IME's included. `catchUp` tells a
  // user edit from a React write.
  LaunchedEffect(state) {
    snapshotFlow { state.text.toString() to (state.composition != null) }
      .collect { model.catchUp() }
  }

  // `focus()` and `blur()` arrive as ticks: `FocusRequester.requestFocus()` needs a focus
  // owner, so a call made before attach is honoured once the composition exists.
  var seenFocus by remember { mutableIntStateOf(0) }
  var seenBlur by remember { mutableIntStateOf(model.blurTick) }
  LaunchedEffect(model.focusTick) {
    if (model.focusTick != seenFocus) {
      seenFocus = model.focusTick
      if (model.editable) {
        runCatching { focusRequester.requestFocus() }
      }
    }
  }
  LaunchedEffect(model.blurTick) {
    if (model.blurTick != seenBlur) {
      seenBlur = model.blurTick
      // Through Compose's focus system: `View.clearFocus()` on the host does not
      // release a Compose field.
      if (model.focused) {
        focusManager.clearFocus(force = true)
      }
    }
  }
  // Not editable any more: a focused field gives focus up, as iOS's does.
  LaunchedEffect(model.editable) {
    if (!model.editable && model.focused) {
      focusManager.clearFocus(force = true)
    }
  }
  DisposableEffect(model) {
    onDispose {
      // A disposed field is not focused, whatever its last callback said.
      model.focused = false
    }
  }

  val label = model.accessibilityLabel
  val autofill = contentTypeOf(model.autoComplete)
  val modifier =
    Modifier.fillMaxWidth()
      // The name goes on the field, not on the host view around it.
      .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
      .then(if (autofill != null) Modifier.semantics { contentType = autofill } else Modifier)
      .focusRequester(focusRequester)
      .onFocusChanged { focus -> model.focusMoved(focus.isFocused) }
  val secure = model.secureApplied
  val multiline = model.multiline
  SideEffect {
    if (model.drawnSecure != secure || model.drawnMultiline != multiline) {
      model.drawnSecure = secure
      model.drawnMultiline = multiline
      model.publish?.invoke()
    }
  }
  val keyboardOptions =
    KeyboardOptions(
      capitalization = capitalizationOf(model.autoCapitalize),
      autoCorrectEnabled = model.autoCorrect && !secure,
      keyboardType = keyboardTypeOf(model.keyboardType, secure),
      imeAction = imeActionOf(model.returnKeyType, !submitsOnReturn(model)),
    )
  // RN's default for a single-line field: report the submit, then give focus up.
  // `submitBehavior="submit"` keeps focus.
  val onKeyboardAction =
    KeyboardActionHandler {
      model.onSubmit?.invoke(state.text.toString())
      if (model.submitBehavior != "submit") focusManager.clearFocus(force = true)
    }
  val placeholder = model.placeholder
  val isEmpty by remember(state) { derivedStateOf { state.text.isEmpty() } }
  val decorator =
    TextFieldDecorator { inner ->
      // Full width, so `textAlign` has room to act on the placeholder. A single-line field's inner
      // text is only as wide as its content, so it's aligned as a whole too.
      Box(Modifier.fillMaxWidth(), contentAlignment = alignmentOf(model.textAlign)) {
        if (placeholder != null && isEmpty) {
          Text(
            placeholder,
            style = placeholderStyle,
            maxLines = if (model.multiline) Int.MAX_VALUE else 1,
            modifier = Modifier.fillMaxWidth(),
          )
        }
        inner()
      }
    }

  if (secure) {
    BasicSecureTextField(
      state = state,
      modifier = modifier,
      enabled = model.editable,
      inputTransformation = limit,
      textStyle = textStyle,
      keyboardOptions = keyboardOptions,
      onKeyboardAction = onKeyboardAction,
      cursorBrush = cursor,
      decorator = decorator,
      textObfuscationMode = TextObfuscationMode.RevealLastTyped,
    )
  } else {
    BasicTextField(
      state = state,
      modifier = modifier,
      enabled = model.editable,
      inputTransformation = limit,
      textStyle = textStyle,
      keyboardOptions = keyboardOptions,
      onKeyboardAction = if (submitsOnReturn(model)) onKeyboardAction else null,
      lineLimits =
        if (model.multiline) TextFieldLineLimits.MultiLine() else TextFieldLineLimits.SingleLine,
      cursorBrush = cursor,
      decorator = decorator,
    )
  }
}

@Composable
internal fun TextFieldContent(model: TextFieldModel) {
  InterceptPlatformTextInput(remember(model) { NitroUiAutoCorrectInterceptor(model) }) {
    TextFieldFields(model)
  }
}
