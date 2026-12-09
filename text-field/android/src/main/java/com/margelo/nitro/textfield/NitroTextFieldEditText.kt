package com.margelo.nitro.textfield

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.text.Editable
import android.text.SpannableString
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.LineHeightSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import com.margelo.nitro.renderer.LayoutNode
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * The TextField's Android view: a plain `EditText` with no background or padding of its own,
 * drawn in Material 3's body text style and colours (dynamic colour on Android 12+), as the
 * Compose `BasicTextField` it replaces was. NitroUI's layout sizes it through [measure]: it fills
 * the width it is offered and is as tall as its text.
 */
@SuppressLint("ViewConstructor", "AppCompatCustomView")
internal class NitroTextFieldEditText(context: Context, private val model: TextFieldModel) :
  EditText(context) {
  /** Set while the field writes its own text (a React `value`): that is not a user edit. */
  var writing = false
    private set

  /** Marks the layout node dirty. Set by the owning view once its node exists. */
  var markLayoutDirty: () -> Unit = {}

  /** Asks JS for another commit, which runs layout again. Set from the view's JS callback. */
  var onSizeChange: (() -> Unit)? = null

  /** Runs a `value` write that a composition held back, once the composition ends. */
  var settle: (() -> Unit)? = null

  private var focusWhenAttached = false
  private var wasComposing = false
  private var lineHeightPx = 0
  private val lineHeight = CenteredLineHeightSpan()

  private var lastOfferedWidth = 0f
  private var lastOfferedMode = 0
  private var lastWidthDp = 0f
  private var lastHeightDp = 0f
  private var sizeCheckPending = false

  init {
    background = null
    setPadding(0, 0, 0, 0)
    includeFontPadding = false
    minWidth = 0
    minimumWidth = 0
    minimumHeight = 0
    filters = arrayOf(NitroUiTextLimit(model) { writing })
    addTextChangedListener(
      object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}

        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}

        override fun afterTextChanged(s: Editable?) {
          if (s != null) coverWithLineHeight(s)
          if (writing) return
          if (model.observe(text.toString())) noteSizeMayHaveChanged()
        }
      }
    )
    setOnFocusChangeListener { _, hasFocus ->
      model.focusMoved(hasFocus)
      compositionMayHaveEnded()
    }
    setOnEditorActionListener { _, _, event -> onReturn(event) }
    applyLook()
  }

  val composing: Boolean
    get() {
      val editable = text ?: return false
      val start = BaseInputConnection.getComposingSpanStart(editable)
      val end = BaseInputConnection.getComposingSpanEnd(editable)
      return start >= 0 && end > start
    }

  // MARK: - Text

  /** Writes the shown text into the field when they differ, never into an open composition. */
  fun syncText() {
    if (composing) return
    val shown = model.state.displayed
    if (text.toString() != shown) {
      writing = true
      try {
        setText(shown)
        setSelection(shown.length)
      } finally {
        writing = false
      }
      noteSizeMayHaveChanged()
    }
    model.accounted = shown
  }

  /** Counts an edit the field holds but has not reported, as after a prop batch. */
  fun catchUp() {
    if (!writing) model.observe(text.toString())
  }

  /** After each IME call: a composition that ended settles a write it held back. */
  private fun compositionMayHaveEnded() {
    val now = composing
    val ended = wasComposing && !now
    wasComposing = now
    if (ended && model.lastWrite == "composing") settle?.invoke()
  }

  override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? {
    val connection = super.onCreateInputConnection(outAttrs) ?: return null
    return object : InputConnectionWrapper(connection, true) {
      override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean =
        super.setComposingText(text, newCursorPosition).also { compositionMayHaveEnded() }

      override fun setComposingRegion(start: Int, end: Int): Boolean =
        super.setComposingRegion(start, end).also { compositionMayHaveEnded() }

      override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean =
        super.commitText(text, newCursorPosition).also { compositionMayHaveEnded() }

      override fun finishComposingText(): Boolean =
        super.finishComposingText().also { compositionMayHaveEnded() }

      override fun endBatchEdit(): Boolean =
        super.endBatchEdit().also { compositionMayHaveEnded() }
    }
  }

  // MARK: - Return

  private fun onReturn(event: KeyEvent?): Boolean {
    // A multi-line field's return inserts a newline.
    if (!submitsOnReturn(model)) return false
    // A hardware return reports down and up; submit once.
    if (event != null && event.action != KeyEvent.ACTION_DOWN) return true
    model.onSubmit?.invoke(text.toString())
    // RN's default for a single-line field: report the submit, then give focus up.
    // `submitBehavior="submit"` keeps focus. Either way the key's own action (moving focus on
    // `next`, closing the keyboard on `done`) is replaced.
    if (model.submitBehavior != "submit") blurField()
    return true
  }

  // MARK: - Focus

  fun focusField() {
    if (!model.editable) return
    if (!isAttachedToWindow) {
      // Not on screen yet: the field takes focus when it gets a window.
      focusWhenAttached = true
      return
    }
    if (requestFocus()) {
      context.getSystemService(InputMethodManager::class.java)
        ?.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
    }
  }

  fun blurField() {
    focusWhenAttached = false
    if (!hasFocus()) return
    // Not focusable for a moment, so Android does not hand focus straight back to this field
    // (the first focusable view in touch mode), as React Native's `TextInput` does.
    isFocusableInTouchMode = false
    clearFocus()
    isFocusableInTouchMode = true
    context.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(windowToken, 0)
  }

  override fun onAttachedToWindow() {
    super.onAttachedToWindow()
    if (focusWhenAttached) {
      focusWhenAttached = false
      post { focusField() }
    }
  }

  // MARK: - Configuration

  /** Applies the model's configuration and look; only what changed is written. */
  fun configure() {
    val type = inputTypeOf(model)
    val options = imeOptionsOf(model)
    var restart = false
    if (inputType != type) {
      // Restarts input itself when focused.
      inputType = type
    }
    if (imeOptions != options) {
      imeOptions = options
      restart = true
    }
    // `inputType` decides single or multiple lines; a multiline field whose return submits is
    // single-line to the keyboard but still wraps, and shows any newline React writes.
    if (model.multiline) {
      setHorizontallyScrolling(false)
      maxLines = Int.MAX_VALUE
      if (type and android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE == 0 && !model.secureApplied) {
        transformationMethod = null
      }
    }
    val hint = autofillHintOf(model.autoComplete)
    val hints = autofillHints
    if (hints?.singleOrNull() != hint) {
      if (hint != null) setAutofillHints(hint) else setAutofillHints()
    }
    if (isEnabled != model.editable) {
      // Not editable any more: a focused field gives focus up, as iOS's does.
      if (!model.editable) blurField()
      isEnabled = model.editable
    }
    if (contentDescription?.toString() != model.accessibilityLabel) {
      contentDescription = model.accessibilityLabel
    }
    applyLook()
    if (restart && hasFocus()) {
      context.getSystemService(InputMethodManager::class.java)?.restartInput(this)
    }
  }

  override fun onConfigurationChanged(newConfig: Configuration?) {
    super.onConfigurationChanged(newConfig)
    // Light and dark follow the system, as Compose's `isSystemInDarkTheme` did.
    applyLook()
  }

  /** Material 3's `bodyLarge` in the scheme's colours, under the model's look. */
  private fun applyLook() {
    val scheme = TextFieldColors.of(this)
    setTextColor(model.textColor ?: scheme.onSurface)
    setHintTextColor(model.placeholderColor ?: scheme.onSurfaceVariant)
    highlightColor = (scheme.primary and 0x00ffffff) or 0x66000000
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) tintSelection(scheme.primary)

    val sizeSp = (model.fontSize ?: BODY_SIZE_SP).toFloat()
    if (textSize != TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp, resources.displayMetrics)) {
      setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
    }
    // Material's 0.5sp tracking, in ems of this size.
    letterSpacing = BODY_TRACKING_SP / sizeSp
    val face = typefaceOf(model.fontWeight)
    if (typeface != face) typeface = face

    // A size of its own leaves the theme's line height behind; the line follows the font.
    val nextLineHeight =
      if (model.fontSize == null) {
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, BODY_LINE_HEIGHT_SP, resources.displayMetrics)
          .roundToInt()
      } else {
        0
      }
    if (nextLineHeight != lineHeightPx) {
      lineHeightPx = nextLineHeight
      lineHeight.heightPx = nextLineHeight
      minHeight = nextLineHeight
      text?.let(::coverWithLineHeight)
      invalidateLayoutOfText()
    }
    val placeholder = model.placeholder?.let(::SpannableString)
    placeholder?.setSpan(lineHeight, 0, placeholder.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
    if (hint?.toString() != model.placeholder) {
      hint = placeholder
    }

    // Top-aligned, as the Compose field was; `textAlign` moves the text and placeholder across.
    val horizontal =
      when (model.textAlign) {
        "center" -> Gravity.CENTER_HORIZONTAL
        "end" -> Gravity.END
        else -> Gravity.START
      }
    if (gravity != Gravity.TOP or horizontal) gravity = Gravity.TOP or horizontal
  }

  private fun tintSelection(primary: Int) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
    textCursorDrawable?.mutate()?.let {
      it.setTint(primary)
      textCursorDrawable = it
    }
    textSelectHandle?.mutate()?.let {
      it.setTint(primary)
      setTextSelectHandle(it)
    }
    textSelectHandleLeft?.mutate()?.let {
      it.setTint(primary)
      setTextSelectHandleLeft(it)
    }
    textSelectHandleRight?.mutate()?.let {
      it.setTint(primary)
      setTextSelectHandleRight(it)
    }
  }

  /** The line height span covers the whole text, and grows with what is typed into it. */
  private fun coverWithLineHeight(editable: Editable) {
    if (lineHeightPx <= 0) {
      editable.removeSpan(lineHeight)
      return
    }
    if (editable.getSpanStart(lineHeight) == 0 && editable.getSpanEnd(lineHeight) == editable.length) return
    editable.setSpan(lineHeight, 0, editable.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
  }

  private fun invalidateLayoutOfText() {
    requestLayout()
    invalidate()
    noteSizeMayHaveChanged()
  }

  // MARK: - Measuring

  /** NitroUI's measure callback: widths and heights in dp, modes 0 undefined, 1 exactly, 2 at most. */
  val measure =
    LayoutNode.Measure { width, widthMode, height, heightMode ->
      measureContent(width, widthMode)
      pack(clamp(lastWidthDp, width, widthMode), clamp(lastHeightDp, height, heightMode))
    }

  /** The content box at the width offered: the layout engine adds padding itself. */
  private fun measureContent(width: Float, widthMode: Int) {
    lastOfferedWidth = width
    lastOfferedMode = widthMode
    val density = resources.displayMetrics.density
    // The field fills the width it is given; unbounded, it is as wide as its text.
    val widthSpec =
      if (widthMode != 0) {
        View.MeasureSpec.makeMeasureSpec(ceil(width * density).toInt().coerceAtLeast(0), View.MeasureSpec.EXACTLY)
      } else {
        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
      }
    val heightSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
    val left = paddingLeft
    val top = paddingTop
    val right = paddingRight
    val bottom = paddingBottom
    setPadding(0, 0, 0, 0)
    measure(widthSpec, heightSpec)
    setPadding(left, top, right, bottom)
    lastWidthDp = measuredWidth / density
    lastHeightDp = measuredHeight / density
  }

  /**
   * Called after an edit or a prop batch. A multiline field grows as it is typed in, and nothing
   * else would tell NitroUI's layout: measure again after this frame's changes, and ask for a new
   * layout if the size moved.
   */
  fun noteSizeMayHaveChanged() {
    if (sizeCheckPending || !isAttachedToWindow) return
    sizeCheckPending = true
    post {
      sizeCheckPending = false
      val before = Pair(lastWidthDp, lastHeightDp)
      measureContent(lastOfferedWidth, lastOfferedMode)
      // That measure was not at the frame's size: the parent measures again at it.
      requestLayout()
      if (Pair(lastWidthDp, lastHeightDp) != before) {
        markLayoutDirty()
        onSizeChange?.invoke()
      }
    }
  }

  private fun clamp(value: Float, limit: Float, mode: Int): Float =
    when (mode) {
      1 -> limit
      2 -> minOf(value, limit)
      else -> value
    }

  private fun pack(width: Float, height: Float): Long {
    val widthBits = width.toRawBits().toLong()
    val heightBits = height.toRawBits().toLong() and 0xffffffffL
    return (widthBits shl 32) or heightBits
  }

  private companion object {
    // Material 3's `bodyLarge`.
    const val BODY_SIZE_SP = 16.0
    const val BODY_LINE_HEIGHT_SP = 24f
    const val BODY_TRACKING_SP = 0.5f

    fun typefaceOf(weight: String?): Typeface {
      val value =
        when (weight) {
          "medium" -> 500
          "semibold" -> 600
          "bold" -> 700
          else -> 400
        }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        return Typeface.create(Typeface.DEFAULT, value, false)
      }
      return when (value) {
        500 -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
        400 -> Typeface.DEFAULT
        else -> Typeface.DEFAULT_BOLD
      }
    }
  }
}

/** Each line [heightPx] tall, the text centred in it, as Material's line height style draws it. */
private class CenteredLineHeightSpan : LineHeightSpan {
  var heightPx = 0

  override fun chooseHeight(
    text: CharSequence?,
    start: Int,
    end: Int,
    spanstartv: Int,
    lineHeight: Int,
    fm: Paint.FontMetricsInt,
  ) {
    if (heightPx <= 0) return
    val extra = heightPx - (fm.descent - fm.ascent)
    if (extra == 0) return
    val above = extra / 2
    fm.ascent -= above
    fm.descent += extra - above
    fm.top = fm.ascent
    fm.bottom = fm.descent
  }
}

/**
 * Material 3's colours for a field: dynamic colour on Android 12+ (the system's own roles on 14+),
 * the baseline scheme before. Light or dark follows the system.
 */
internal class TextFieldColors(val onSurface: Int, val onSurfaceVariant: Int, val primary: Int) {
  companion object {
    fun of(view: View): TextFieldColors {
      val context = view.context
      val dark =
        view.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
          Configuration.UI_MODE_NIGHT_YES
      return when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
          if (dark) {
            TextFieldColors(
              context.getColor(android.R.color.system_on_surface_dark),
              context.getColor(android.R.color.system_on_surface_variant_dark),
              context.getColor(android.R.color.system_primary_dark),
            )
          } else {
            TextFieldColors(
              context.getColor(android.R.color.system_on_surface_light),
              context.getColor(android.R.color.system_on_surface_variant_light),
              context.getColor(android.R.color.system_primary_light),
            )
          }
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
          if (dark) {
            TextFieldColors(
              context.getColor(android.R.color.system_neutral1_100),
              context.getColor(android.R.color.system_neutral2_200),
              context.getColor(android.R.color.system_accent1_200),
            )
          } else {
            TextFieldColors(
              context.getColor(android.R.color.system_neutral1_900),
              context.getColor(android.R.color.system_neutral2_700),
              context.getColor(android.R.color.system_accent1_600),
            )
          }
        dark -> TextFieldColors(0xFFE6E0E9.toInt(), 0xFFCAC4D0.toInt(), 0xFFD0BCFF.toInt())
        else -> TextFieldColors(0xFF1D1B20.toInt(), 0xFF49454F.toInt(), 0xFF6750A4.toInt())
      }
    }
  }
}
