package com.margelo.nitro.slider

import com.margelo.nitro.core.Callback
import com.margelo.nitro.core.callAndForget
import com.margelo.nitro.renderer.AndroidHost
import com.margelo.nitro.renderer.NativeView
import com.margelo.nitro.renderer.ViewOperations
import com.margelo.nitro.renderer.ViewState
import com.margelo.nitro.slider.core.asFunction

/** The Slider in NitroUI: a Material Components `Slider` ([SliderHost]) in a NitroUI view. */
class HybridSliderView private constructor(
  private val host: SliderHost,
  override val nativeState: ViewState,
) : HybridSliderViewSpec(), NativeView, ViewOperations by nativeState {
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
    // The event counts decide whether React's write wins over what the user just dragged to;
    // mid-drag it does not.
    if (model.state.reconcile()) {
      model.displayed = model.state.displayed
    }
    val shown = model.quantize(model.state.displayed)
    if (shown != model.state.displayed) {
      model.state.displayed = shown
      model.displayed = shown
    }
    // Disabling stops the slider's touch handling, which leaves an open drag without an end.
    // Close it here, last, so the app hears the value before the end.
    if (!model.enabled && model.dragging) {
      model.endDrag()
    }
    // Range, step, enabled and tint are shown once per batch.
    host.sync()
  }

  companion object : HybridSliderViewSpec.Companion {
    override fun constructor(): HybridSliderView {
      val host = SliderHost(AndroidHost.context, SliderModel())
      return HybridSliderView(host, ViewState(host, host.measure))
    }
  }
}
