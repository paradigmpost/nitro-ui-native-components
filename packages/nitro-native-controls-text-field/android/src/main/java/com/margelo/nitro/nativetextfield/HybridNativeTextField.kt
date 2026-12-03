package com.margelo.nitro.nativetextfield

import com.margelo.nitro.nativecontrols.NitroComposeControlHost
import com.margelo.nitro.nativecontrols.NitroControlSizing
import com.margelo.nitro.core.Callback
import com.margelo.nitro.core.callAndForget
import com.margelo.nitro.nitroui.TextFieldContent
import com.margelo.nitro.nitroui.TextFieldModel
import com.margelo.nitro.nitroui.core.asFunction
import com.margelo.nitro.renderer.AndroidHost
import com.margelo.nitro.renderer.NativeView
import com.margelo.nitro.renderer.ViewOperations
import com.margelo.nitro.renderer.ViewState

/** The TextField in NitroUI: react-native-nitro-ui's Compose `BasicTextField` in a NitroUI view. */
class HybridNativeTextField private constructor(
  private val host: NitroComposeControlHost<TextFieldModel>,
  override val nativeState: ViewState,
) : HybridNativeTextFieldSpec(), NativeView, ViewOperations by nativeState {
  init {
    nativeState.bind(this)
    host.markLayoutDirty = { nativeState.layoutNode.markDirty() }
    model.settle = {
      model.applyWrite()
      model.syncText()
    }
  }

  private val model: TextFieldModel
    get() = host.model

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
      model.placeholder = next
    }

  override var multiline: Boolean
    get() = model.multiline
    set(next) {
      model.multiline = next
    }

  override var keyboardType: String
    get() = model.keyboardType
    set(next) {
      model.keyboardType = next
    }

  override var autoCapitalize: String
    get() = model.autoCapitalize
    set(next) {
      model.autoCapitalize = next
    }

  override var autoCorrect: Boolean
    get() = model.autoCorrect
    set(next) {
      model.autoCorrect = next
    }

  override var secureTextEntry: Boolean
    get() = model.secureTextEntry
    set(next) {
      model.secureTextEntry = next
    }

  override var maxLength: Double?
    get() = model.maxLength?.toDouble()
    set(next) {
      model.maxLength = if (next != null && next.isFinite()) next.toInt() else null
    }

  override var returnKeyType: String
    get() = model.returnKeyType
    set(next) {
      model.returnKeyType = next
    }

  override var editable: Boolean
    get() = model.editable
    set(next) {
      model.editable = next
    }

  override var accessibilityLabel: String?
    get() = model.accessibilityLabel
    set(next) {
      model.accessibilityLabel = next
    }

  // Look and autofill. NitroUI colours are 0xRRGGBBAA; the shared content takes ARGB.
  override var textColor: Double? = null
    set(next) {
      field = next
      model.textColor = next?.let { ViewState.colorToArgb(it) }
    }

  override var placeholderTextColor: Double? = null
    set(next) {
      field = next
      model.placeholderColor = next?.let { ViewState.colorToArgb(it) }
    }

  override var fontSize: Double?
    get() = model.fontSize
    set(next) {
      model.fontSize = next?.takeIf { it.isFinite() && it > 0 }
    }

  override var fontWeight: String?
    get() = model.fontWeight
    set(next) {
      model.fontWeight = next
    }

  override var textAlign: String?
    get() = model.textAlign
    set(next) {
      model.textAlign = next
    }

  /** iOS's autofill name; Android takes `autoComplete` (the JS side translates between them). */
  override var textContentType: String? = null

  override var autoComplete: String?
    get() = model.autoComplete
    set(next) {
      model.autoComplete = next
    }

  override var submitBehavior: String
    get() = model.submitBehavior ?: "blurAndSubmit"
    set(next) {
      model.submitBehavior = next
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
      host.onSizeChange = next?.let { callback -> { callback.callAndForget() } }
    }

  override fun afterUpdate() {
    nativeState.afterUpdate()
    model.catchUp()
    model.applyWrite()
    model.syncText()
    // A new configuration (multiline, a default text) can change the height.
    host.noteSizeMayHaveChanged()
  }

  override fun focus() {
    host.post { model.focusTick += 1 }
  }

  override fun blur() {
    host.post { model.blurTick += 1 }
  }

  companion object : HybridNativeTextFieldSpec.Companion {
    override fun constructor(): HybridNativeTextField {
      val host =
        NitroComposeControlHost(AndroidHost.context, TextFieldModel()) { model -> TextFieldContent(model) }
      host.sizing = NitroControlSizing.FILL_WIDTH
      return HybridNativeTextField(host, ViewState(host, host.measure))
    }
  }
}
