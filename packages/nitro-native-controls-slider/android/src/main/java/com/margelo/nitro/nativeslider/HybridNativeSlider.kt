package com.margelo.nitro.nativeslider

import com.margelo.nitro.nativecontrols.NitroComposeControlHost
import com.margelo.nitro.nativecontrols.NitroControlSizing
import com.margelo.nitro.core.Callback
import com.margelo.nitro.core.callAndForget
import com.margelo.nitro.nitroui.SliderContent
import com.margelo.nitro.nitroui.SliderModel
import com.margelo.nitro.nitroui.core.asFunction
import com.margelo.nitro.renderer.AndroidHost
import com.margelo.nitro.renderer.NativeView
import com.margelo.nitro.renderer.ViewOperations
import com.margelo.nitro.renderer.ViewState

/** The Slider in NitroUI: react-native-nitro-ui's Material 3 `Slider` in a NitroUI view. */
class HybridNativeSlider private constructor(
  private val host: NitroComposeControlHost<SliderModel>,
  override val nativeState: ViewState,
) : HybridNativeSliderSpec(), NativeView, ViewOperations by nativeState {
  init {
    nativeState.bind(this)
    host.markLayoutDirty = { nativeState.layoutNode.markDirty() }
  }

  private val model: SliderModel
    get() = host.model

  override var value: Double?
    get() = model.state.js
    set(next) {
      model.state.js = next
    }

  override var defaultValue: Double?
    get() = model.defaultValue
    set(next) {
      model.defaultValue = next
    }

  override var mostRecentEventCount: Double
    get() = model.state.jsEvents.toDouble()
    set(next) {
      model.state.jsEvents = next.toInt()
    }

  override var minimumValue: Double
    get() = model.minimumValue
    set(next) {
      model.minimumValue = next
    }

  override var maximumValue: Double
    get() = model.maximumValue
    set(next) {
      model.maximumValue = next
    }

  override var step: Double
    get() = model.step
    set(next) {
      model.step = next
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

  override var onValueChange: Callback<(value: Double, eventCount: Double) -> Unit>? = null
    set(next) {
      field = next
      model.onChange = next?.asFunction()
    }

  override var onSlidingStart: Callback<(value: Double, eventCount: Double) -> Unit>? = null
    set(next) {
      field = next
      model.onSlidingStart = next?.asFunction()
    }

  override var onSlidingComplete: Callback<(value: Double, eventCount: Double) -> Unit>? = null
    set(next) {
      field = next
      model.onSlidingComplete = next?.asFunction()
    }

  override var onNativeSizeChange: Callback<() -> Unit>? = null
    set(next) {
      field = next
      host.onSizeChange = next?.let { callback -> { callback.callAndForget() } }
    }

  override fun afterUpdate() {
    nativeState.afterUpdate()
    // Value, range and step can arrive in one batch in any order, so quantise only here.
    model.state.js?.let { js ->
      val quantised = model.quantize(js)
      if (quantised != js) model.state.js = quantised
    }
    if (model.state.js == null && !model.didApplyDefault) {
      model.defaultValue?.let { initial ->
        model.didApplyDefault = true
        val seeded = model.quantize(initial)
        model.state.displayed = seeded
        model.displayed = seeded
      }
    }
    if (model.state.reconcile()) {
      model.displayed = model.state.displayed
    }
    val shown = model.quantize(model.state.displayed)
    if (shown != model.state.displayed) {
      model.state.displayed = shown
      model.displayed = shown
    }
    // Disabling removes the gesture modifiers, which cancels an open drag without any end
    // callback. Close it here, last, so the app hears the value before the end.
    if (!model.enabled && model.dragging) {
      model.endDrag()
    }
  }

  companion object : HybridNativeSliderSpec.Companion {
    override fun constructor(): HybridNativeSlider {
      val host = NitroComposeControlHost(AndroidHost.context, SliderModel()) { model -> SliderContent(model) }
      host.sizing = NitroControlSizing.FILL_WIDTH
      return HybridNativeSlider(host, ViewState(host, host.measure))
    }
  }
}
