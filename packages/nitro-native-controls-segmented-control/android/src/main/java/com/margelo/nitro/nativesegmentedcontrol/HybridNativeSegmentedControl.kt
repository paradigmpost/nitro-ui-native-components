package com.margelo.nitro.nativesegmentedcontrol

import com.margelo.nitro.nativecontrols.NitroComposeControlHost
import com.margelo.nitro.nativecontrols.NitroControlSizing
import com.margelo.nitro.core.Callback
import com.margelo.nitro.core.callAndForget
import com.margelo.nitro.nitroui.SegmentedControlContent
import com.margelo.nitro.nitroui.SegmentedControlModel
import com.margelo.nitro.nitroui.core.asFunction
import com.margelo.nitro.renderer.AndroidHost
import com.margelo.nitro.renderer.NativeView
import com.margelo.nitro.renderer.ViewOperations
import com.margelo.nitro.renderer.ViewState

/**
 * The SegmentedControl in NitroUI: react-native-nitro-ui's Material 3 connected button group in a
 * NitroUI view.
 */
class HybridNativeSegmentedControl private constructor(
  private val host: NitroComposeControlHost<SegmentedControlModel>,
  override val nativeState: ViewState,
) : HybridNativeSegmentedControlSpec(), NativeView, ViewOperations by nativeState {
  init {
    nativeState.bind(this)
    host.markLayoutDirty = { nativeState.layoutNode.markDirty() }
  }

  private val model: SegmentedControlModel
    get() = host.model

  private var sizeMayHaveChanged = false

  override var options: Array<String>
    get() = model.options
    set(next) {
      if (next.contentEquals(model.options)) return
      model.options = next
      // The labels decide the control's width.
      sizeMayHaveChanged = true
    }

  override var selectedIndex: Double?
    get() = model.state.js
    set(next) {
      model.state.js = next
    }

  override var defaultSelectedIndex: Double
    get() = model.defaultSelectedIndex
    set(next) {
      model.defaultSelectedIndex = next
    }

  override var mostRecentEventCount: Double
    get() = model.state.jsEvents.toDouble()
    set(next) {
      model.state.jsEvents = next.toInt()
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
      model.tintColor = next?.let { ViewState.colorToArgb(it) }
    }

  override var accessibilityLabel: String?
    get() = model.accessibilityLabel
    set(next) {
      model.accessibilityLabel = next
    }

  override var onValueChange: Callback<(index: Double, eventCount: Double) -> Unit>? = null
    set(next) {
      field = next
      model.onChange = next?.asFunction()
    }

  override var onNativeSizeChange: Callback<() -> Unit>? = null
    set(next) {
      field = next
      host.onSizeChange = next?.let { callback -> { callback.callAndForget() } }
    }

  override fun afterUpdate() {
    nativeState.afterUpdate()
    val optionCount = model.options.size
    // The props of one batch arrive in any order, so they are interpreted here.
    model.state.js?.let { js ->
      val clamped = model.clampToDouble(js)
      if (clamped != js) model.state.js = clamped
    }
    if (model.state.js == null && !model.didApplyDefault && optionCount > 0) {
      model.didApplyDefault = true
      val seeded = model.clamp(model.defaultSelectedIndex)
      if (seeded != model.displayed) {
        model.state.displayed = seeded.toDouble()
        model.displayed = seeded
      }
    }
    if (model.state.reconcile()) {
      model.displayed = model.clamp(model.state.displayed)
    }
    val shown = model.clamp(model.state.displayed)
    if (shown != model.displayed) {
      model.state.displayed = shown.toDouble()
      model.displayed = shown
    }
    if (sizeMayHaveChanged) {
      sizeMayHaveChanged = false
      host.noteSizeMayHaveChanged()
    }
  }

  companion object : HybridNativeSegmentedControlSpec.Companion {
    override fun constructor(): HybridNativeSegmentedControl {
      val host = NitroComposeControlHost(AndroidHost.context, SegmentedControlModel()) { model -> SegmentedControlContent(model) }
      host.sizing = NitroControlSizing.INTRINSIC
      return HybridNativeSegmentedControl(host, ViewState(host, host.measure))
    }
  }
}
