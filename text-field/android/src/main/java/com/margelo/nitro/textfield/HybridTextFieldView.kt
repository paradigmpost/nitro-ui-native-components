package com.margelo.nitro.textfield

import com.margelo.nitro.core.Callback
import com.margelo.nitro.core.callAndForget
import com.margelo.nitro.renderer.AndroidHost
import com.margelo.nitro.renderer.NativeView
import com.margelo.nitro.renderer.ViewOperations
import com.margelo.nitro.renderer.ViewState
import com.margelo.nitro.textfield.core.asFunction

/**
 * The TextField in NitroUI: an `EditText` ([NitroTextFieldEditText]) as the NitroUI view. Props
 * are written to the model; the field takes them in [afterUpdate], once per batch.
 */
class HybridTextFieldView private constructor(
  private val editor: NitroTextFieldEditText,
  private val model: TextFieldModel,
  override val nativeState: ViewState,
) : HybridTextFieldViewSpec(), NativeView, ViewOperations by nativeState {
  /** A prop the field draws changed in this batch. */
  private var configurationChanged = true

  init {
    nativeState.bind(this)
    // `bind` gives the view NitroUI's background, which has no padding; NitroUI's layout sets
    // the padding at each frame.
    editor.setPadding(0, 0, 0, 0)
    editor.markLayoutDirty = { nativeState.layoutNode.markDirty() }
    editor.settle = {
      model.applyWrite(editor.composing)
      editor.syncText()
    }
  }

  private fun changed() {
    configurationChanged = true
  }

  override var value: String?
    get() = model.state.js
    set(next) {
      model.state.js = next
    }

  override var defaultValue: String?
    get() = model.defaultValue
    set(next) {
      model.defaultValue = next
      if (model.state.js != null || model.didApplyDefault || next == null) return
      model.didApplyDefault = true
      if (next != model.state.displayed) model.state.displayed = next
    }

  override var mostRecentEventCount: Double
    get() = model.state.jsEvents.toDouble()
    set(next) {
      model.state.jsEvents = next.toInt()
    }

  override var placeholder: String?
    get() = model.placeholder
    set(next) {
      if (next == model.placeholder) return
      model.placeholder = next
      changed()
    }

  override var multiline: Boolean
    get() = model.multiline
    set(next) {
      if (next == model.multiline) return
      model.multiline = next
      changed()
    }

  override var keyboardType: String
    get() = model.keyboardType
    set(next) {
      if (next == model.keyboardType) return
      model.keyboardType = next
      changed()
    }

  override var autoCapitalize: String
    get() = model.autoCapitalize
    set(next) {
      if (next == model.autoCapitalize) return
      model.autoCapitalize = next
      changed()
    }

  override var autoCorrect: Boolean
    get() = model.autoCorrect
    set(next) {
      if (next == model.autoCorrect) return
      model.autoCorrect = next
      changed()
    }

  override var secureTextEntry: Boolean
    get() = model.secureTextEntry
    set(next) {
      if (next == model.secureTextEntry) return
      model.secureTextEntry = next
      changed()
    }

  override var maxLength: Double?
    get() = model.maxLength?.toDouble()
    set(next) {
      // Read only by the field's input filter, inside an edit; nothing to draw.
      model.maxLength = if (next != null && next.isFinite()) next.toInt() else null
    }

  override var returnKeyType: String
    get() = model.returnKeyType
    set(next) {
      if (next == model.returnKeyType) return
      model.returnKeyType = next
      changed()
    }

  override var editable: Boolean
    get() = model.editable
    set(next) {
      if (next == model.editable) return
      model.editable = next
      changed()
    }

  override var accessibilityLabel: String?
    get() = model.accessibilityLabel
    set(next) {
      if (next == model.accessibilityLabel) return
      model.accessibilityLabel = next
      changed()
    }

  // Look and autofill. NitroUI colours are 0xRRGGBBAA; the field takes ARGB.
  override var textColor: Double? = null
    set(next) {
      if (next == field) return
      field = next
      model.textColor = next?.let { ViewState.colorToArgb(it) }
      changed()
    }

  override var placeholderTextColor: Double? = null
    set(next) {
      if (next == field) return
      field = next
      model.placeholderColor = next?.let { ViewState.colorToArgb(it) }
      changed()
    }

  override var fontSize: Double?
    get() = model.fontSize
    set(next) {
      val size = next?.takeIf { it.isFinite() && it > 0 }
      if (size == model.fontSize) return
      model.fontSize = size
      changed()
    }

  override var fontWeight: String?
    get() = model.fontWeight
    set(next) {
      if (next == model.fontWeight) return
      model.fontWeight = next
      changed()
    }

  override var textAlign: String?
    get() = model.textAlign
    set(next) {
      if (next == model.textAlign) return
      model.textAlign = next
      changed()
    }

  /** iOS's autofill name; Android takes `autoComplete` (the JS side translates between them). */
  override var textContentType: String? = null

  override var autoComplete: String?
    get() = model.autoComplete
    set(next) {
      if (next == model.autoComplete) return
      model.autoComplete = next
      changed()
    }

  override var submitBehavior: String
    get() = model.submitBehavior ?: "blurAndSubmit"
    set(next) {
      if (next == model.submitBehavior) return
      model.submitBehavior = next
      changed()
    }

  override var onValueChange: Callback<(value: String, eventCount: Double) -> Unit>? = null
    set(next) {
      field = next
      model.onChange = next?.asFunction()
    }

  override var onFocusChange: Callback<(focused: Boolean) -> Unit>? = null
    set(next) {
      field = next
      model.onFocusChange = next?.asFunction()
    }

  override var onSubmitEditing: Callback<(text: String) -> Unit>? = null
    set(next) {
      field = next
      model.onSubmit = next?.asFunction()
    }

  override var onNativeSizeChange: Callback<() -> Unit>? = null
    set(next) {
      field = next
      editor.onSizeChange = next?.let { callback -> { callback.callAndForget() } }
    }

  override fun afterUpdate() {
    nativeState.afterUpdate()
    if (configurationChanged) {
      configurationChanged = false
      editor.configure()
      // A new configuration (multiline, a font) can change the height.
      editor.noteSizeMayHaveChanged()
    }
    editor.catchUp()
    model.applyWrite(editor.composing)
    editor.syncText()
  }

  override fun focus() {
    editor.post { editor.focusField() }
  }

  override fun blur() {
    editor.post { editor.blurField() }
  }

  companion object : HybridTextFieldViewSpec.Companion {
    override fun constructor(): HybridTextFieldView {
      val model = TextFieldModel()
      val editor = NitroTextFieldEditText(AndroidHost.context, model)
      return HybridTextFieldView(editor, model, ViewState(editor, editor.measure))
    }
  }
}
