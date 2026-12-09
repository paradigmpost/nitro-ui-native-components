package com.margelo.nitro.textfield

import android.text.InputFilter
import android.text.InputType
import android.text.Spanned
import android.view.View
import android.view.inputmethod.EditorInfo
import com.margelo.nitro.textfield.core.NitroUiControlledValue

// The TextField's model: its props as the field shows them, and the controlled-value handshake.
// `NitroTextFieldEditText` draws it; `HybridTextFieldView` writes it from React.

internal class TextFieldModel {
  /**
   * The handshake. `unreported` is never set: edits are discrete, and setting it per
   * keystroke would make a fast typist's writes permanently stale.
   */
  val state = NitroUiControlledValue<String>("")

  var defaultValue: String? = null
  var didApplyDefault = false
  var placeholder: String? = null
  var multiline = false
  var keyboardType = "default"
  var autoCapitalize = "sentences"
  var autoCorrect = true
  var secureTextEntry = false
  /** Read only by [NitroUiTextLimit] inside an edit. */
  var maxLength: Int? = null
  var returnKeyType = "default"
  var editable = true
  var accessibilityLabel: String? = null
  /** Look and autofill. `null` keeps the Material look and no autofill hint. Colours are ARGB. */
  var textColor: Int? = null
  var placeholderColor: Int? = null
  var fontSize: Double? = null
  var fontWeight: String? = null
  var textAlign: String? = null
  var autoComplete: String? = null
  /** `submit`, `blurAndSubmit` or `newline`; `null` is the original behaviour: a single line
   *  submits and blurs, multiline inserts a newline. */
  var submitBehavior: String? = null
  var lastWrite = "none"

  var focused = false

  var onChange: ((String, Double) -> Unit)? = null
  var onFocusChange: ((Boolean) -> Unit)? = null
  var onSubmit: ((String) -> Unit)? = null

  val secureApplied: Boolean
    get() = secureTextEntry && !multiline

  /**
   * The text the field is known to hold. A user edit is a difference from this, not
   * from `state.displayed`, which a default moves before the field is written.
   */
  var accounted = ""

  /** Decides a pending `value` write: applied, stale, or held back by an open composition. */
  fun applyWrite(composing: Boolean) {
    val js = state.js
    if (js != null && js != state.displayed) {
      lastWrite =
        when {
          // A write under an open IME composition destroys it. Held back, not queued:
          // the field decides again when the composition ends.
          composing -> "composing"
          state.reconcile() -> "applied"
          else -> "stale"
        }
    }
  }

  /**
   * The field holds [observed]. An uncounted edit is counted and emitted, composing or
   * not: Gboard keeps every Latin word composing while autocorrect is on. Returns whether it
   * was an edit.
   */
  fun observe(observed: String): Boolean {
    if (observed == accounted) return false
    accounted = observed
    val eventCount = state.user(observed)
    onChange?.invoke(observed, eventCount.toDouble())
    return true
  }

  fun focusMoved(isFocused: Boolean) {
    if (focused == isFocused) {
      return
    }
    focused = isFocused
    onFocusChange?.invoke(isFocused)
  }
}

/**
 * `maxLength` as React Native enforces it: counted in UTF-16 units, cutting the inserted
 * text and never inside a grapheme cluster (`InputFilter.LengthFilter` cuts inside one). Text
 * the field writes itself (a React `value`) is not cut, and an edit that does not grow the text
 * (a deletion in a field a React write put over the limit) is let through.
 */
internal class NitroUiTextLimit(
  private val model: TextFieldModel,
  private val isWriting: () -> Boolean,
) : InputFilter {
  override fun filter(
    source: CharSequence,
    start: Int,
    end: Int,
    dest: Spanned,
    dstart: Int,
    dend: Int,
  ): CharSequence? {
    val limit = model.maxLength ?: return null
    if (isWriting()) return null
    val kept = dest.length - (dend - dstart)
    val length = kept + (end - start)
    if (length <= limit || length <= dest.length) {
      return null
    }
    // Composing text is cut too, or an IME that composes whole words would exceed the limit.
    val allowed = limit - kept
    if (allowed <= 0) {
      // Nothing fits: the edit is refused whole, the replaced text kept.
      return dest.subSequence(dstart, dend)
    }
    val keep = graphemeFloor(source.subSequence(start, end), allowed)
    return source.subSequence(start, start + keep)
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

/** Whether return submits rather than inserting a newline. */
internal fun submitsOnReturn(model: TextFieldModel): Boolean =
  !model.multiline || (model.submitBehavior != null && model.submitBehavior != "newline")

/**
 * The field's `inputType`: the keyboard, then (for a text keyboard) capitalisation, autocorrect
 * and lines.
 */
internal fun inputTypeOf(model: TextFieldModel): Int {
  val secure = model.secureApplied
  val name = model.keyboardType
  var type =
    when {
      // A secure number pad stays a number pad, as React Native's does.
      secure && name == "number-pad" ->
        InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
      secure -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
      name == "number-pad" -> InputType.TYPE_CLASS_NUMBER
      name == "decimal-pad" -> InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
      // RN's `numeric` is a signed decimal on Android.
      name == "numeric" ->
        InputType.TYPE_CLASS_NUMBER or
          InputType.TYPE_NUMBER_FLAG_DECIMAL or
          InputType.TYPE_NUMBER_FLAG_SIGNED
      name == "email-address" ->
        InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
      name == "phone-pad" -> InputType.TYPE_CLASS_PHONE
      name == "url" -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
      else -> InputType.TYPE_CLASS_TEXT
    }
  // The `CAP_*`, autocorrect and multi-line bits are text-class flags: another class's flags
  // share their bits.
  if (type and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT) {
    type =
      type or
        when (model.autoCapitalize) {
          "none" -> 0
          "words" -> InputType.TYPE_TEXT_FLAG_CAP_WORDS
          "characters" -> InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
          else -> InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
    if (model.autoCorrect && !secure) type = type or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
    // `autoCorrect={false}` as React Native sends it: `TYPE_TEXT_FLAG_NO_SUGGESTIONS` is the flag
    // that stops a keyboard offering suggestions and corrections; leaving the autocorrect flag
    // out is not enough.
    if (!model.autoCorrect) type = type or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
    // A multiline field whose return submits is not multi-line to the keyboard, as in React
    // Native: the keyboard then shows the return key's action instead of a newline key.
    if (model.multiline && !submitsOnReturn(model)) {
      type = type or InputType.TYPE_TEXT_FLAG_MULTI_LINE
    }
  }
  return type
}

/** The field's `imeOptions`: the return key's action. */
internal fun imeOptionsOf(model: TextFieldModel): Int {
  // Return inserts a newline in a multi-line field, as it does in RN; any other
  // action would take the key away from it.
  if (!submitsOnReturn(model)) {
    return EditorInfo.IME_ACTION_UNSPECIFIED or
      EditorInfo.IME_FLAG_NO_ENTER_ACTION or
      EditorInfo.IME_FLAG_NO_FULLSCREEN
  }
  val action =
    when (model.returnKeyType) {
      "go" -> EditorInfo.IME_ACTION_GO
      "next" -> EditorInfo.IME_ACTION_NEXT
      "search" -> EditorInfo.IME_ACTION_SEARCH
      "send" -> EditorInfo.IME_ACTION_SEND
      // `default` and `done`: a single line's return finishes it, as Compose's default did.
      else -> EditorInfo.IME_ACTION_DONE
    }
  return action or EditorInfo.IME_FLAG_NO_FULLSCREEN
}

/** React Native's `autoComplete` names, as Android autofill hints (`androidx.autofill`'s values). */
internal fun autofillHintOf(name: String?): String? =
  when (name) {
    "username" -> View.AUTOFILL_HINT_USERNAME
    "username-new" -> "newUsername"
    "password" -> View.AUTOFILL_HINT_PASSWORD
    "new-password" -> "newPassword"
    "email" -> View.AUTOFILL_HINT_EMAIL_ADDRESS
    "tel", "tel-device" -> View.AUTOFILL_HINT_PHONE
    "tel-country-code" -> "phoneCountryCode"
    "tel-national" -> "phoneNational"
    "name" -> "personName"
    "given-name" -> "personGivenName"
    "family-name" -> "personFamilyName"
    "middle-name" -> "personMiddleName"
    "name-prefix" -> "personNamePrefix"
    "name-suffix" -> "personNameSuffix"
    "postal-code" -> View.AUTOFILL_HINT_POSTAL_CODE
    "street-address", "postal-address" -> View.AUTOFILL_HINT_POSTAL_ADDRESS
    "address-line1", "address-line-1" -> "streetAddress"
    "address-line2", "address-line-2" -> "extendedAddress"
    "postal-address-locality" -> "addressLocality"
    "postal-address-region" -> "addressRegion"
    "country", "postal-address-country" -> "addressCountry"
    "sms-otp", "one-time-code" -> "smsOTPCode"
    "cc-number" -> View.AUTOFILL_HINT_CREDIT_CARD_NUMBER
    "cc-csc" -> View.AUTOFILL_HINT_CREDIT_CARD_SECURITY_CODE
    "cc-exp" -> View.AUTOFILL_HINT_CREDIT_CARD_EXPIRATION_DATE
    "birthdate-full" -> "birthDateFull"
    "gender" -> "gender"
    else -> null
  }
