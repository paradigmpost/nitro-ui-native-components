package com.margelo.nitro.nativecheckbox

import com.margelo.nitro.nativecontrols.NitroComposeControlHost
import com.margelo.nitro.nativecontrols.NitroControlSizing
import com.margelo.nitro.core.Callback
import com.margelo.nitro.core.callAndForget
import com.margelo.nitro.nitroui.CheckboxContent
import com.margelo.nitro.nitroui.CheckboxModel
import com.margelo.nitro.nitroui.core.asFunction
import com.margelo.nitro.renderer.AndroidHost
import com.margelo.nitro.renderer.NativeView
import com.margelo.nitro.renderer.ViewOperations
import com.margelo.nitro.renderer.ViewState

/** The Checkbox in NitroUI: react-native-nitro-ui's Material 3 checkbox in a NitroUI view. */
class HybridNativeCheckbox private constructor(
  private val host: NitroComposeControlHost<CheckboxModel>,
  override val nativeState: ViewState,
) : HybridNativeCheckboxSpec(), NativeView, ViewOperations by nativeState {
  init {
    nativeState.bind(this)
    host.markLayoutDirty = { nativeState.layoutNode.markDirty() }
  }

  private val model: CheckboxModel
    get() = host.model

  private var sizeMayHaveChanged = false

  override var checked: Boolean?
    get() = model.state.js
    set(next) {
      model.state.js = next
    }

  override var defaultChecked: Boolean?
    get() = model.defaultChecked
    set(next) {
      model.defaultChecked = next
      if (model.state.js != null || model.didApplyDefault || next == null) return
      model.didApplyDefault = true
      if (next != model.state.displayed) {
        model.state.displayed = next
        model.displayed = next
      }
    }

  override var indeterminate: Boolean
    get() = model.indeterminate
    set(next) {
      if (next == model.indeterminate) return
      model.indeterminate = next
      sizeMayHaveChanged = true
    }

  /** iOS only; stored for the getter. */
  override var iosStyle: String
    get() = model.iosStyle
    set(next) {
      model.iosStyle = next
    }

  override var mostRecentEventCount: Double
    get() = model.state.jsEvents.toDouble()
    set(next) {
      model.state.jsEvents = next.toInt()
    }

  override var label: String?
    get() = model.label
    set(next) {
      if (next == model.label) return
      model.label = next
      sizeMayHaveChanged = true
    }

  override var disabled: Boolean
    get() = !model.enabled
    set(next) {
      model.enabled = !next
    }

  private var tintRGBA: Double? = null
  override var tintColor: Double?
    get() = tintRGBA
    set(next) {
      tintRGBA = next
      model.tint = next?.let { ViewState.colorToArgb(it) }
    }

  override var accessibilityLabel: String?
    get() = model.accessibilityLabel
    set(next) {
      model.accessibilityLabel = next
    }

  override var onCheckedChange: Callback<(checked: Boolean, eventCount: Double) -> Unit>? = null
    set(next) {
      field = next
      model.onCheckedChange = next?.asFunction()
    }

  override var onNativeSizeChange: Callback<() -> Unit>? = null
    set(next) {
      field = next
      host.onSizeChange = next?.let { callback -> { callback.callAndForget() } }
    }

  override fun afterUpdate() {
    nativeState.afterUpdate()
    if (model.state.reconcile()) {
      model.displayed = model.state.displayed
    }
    if (sizeMayHaveChanged) {
      sizeMayHaveChanged = false
      host.noteSizeMayHaveChanged()
    }
  }

  companion object : HybridNativeCheckboxSpec.Companion {
    override fun constructor(): HybridNativeCheckbox {
      val host = NitroComposeControlHost(AndroidHost.context, CheckboxModel()) { model -> CheckboxContent(model) }
      host.sizing = NitroControlSizing.INTRINSIC
      return HybridNativeCheckbox(host, ViewState(host, host.measure))
    }
  }
}
