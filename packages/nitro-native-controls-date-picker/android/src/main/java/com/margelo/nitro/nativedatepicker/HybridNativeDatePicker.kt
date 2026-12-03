package com.margelo.nitro.nativedatepicker

import com.margelo.nitro.nativecontrols.NitroComposeControlHost
import com.margelo.nitro.nativecontrols.NitroControlSizing
import com.margelo.nitro.core.Callback
import com.margelo.nitro.core.callAndForget
import com.margelo.nitro.nitroui.DatePickerContent
import com.margelo.nitro.nitroui.DatePickerModel
import com.margelo.nitro.nitroui.DatePickerUi
import com.margelo.nitro.nitroui.core.asFunction
import com.margelo.nitro.renderer.AndroidHost
import com.margelo.nitro.renderer.NativeView
import com.margelo.nitro.renderer.ViewOperations
import com.margelo.nitro.renderer.ViewState

/**
 * The DatePicker in NitroUI: react-native-nitro-ui's Material 3 date and time pickers in a NitroUI
 * view. The compact variant opens a dialog, which closes with the composition when the view leaves
 * its window.
 */
class HybridNativeDatePicker private constructor(
  private val host: NitroComposeControlHost<DatePickerModel>,
  private val ui: DatePickerUi,
  override val nativeState: ViewState,
) : HybridNativeDatePickerSpec(), NativeView, ViewOperations by nativeState {
  init {
    nativeState.bind(this)
    host.markLayoutDirty = { nativeState.layoutNode.markDirty() }
  }

  private val model: DatePickerModel
    get() = host.model

  private var sizeMayHaveChanged = false

  override var valueMillis: Double?
    get() = model.state.js?.let { model.clamp(it) }
    set(next) {
      model.state.js = next
    }

  override var defaultValueMillis: Double
    get() = model.defaultValueMillis
    set(next) {
      model.defaultValueMillis = next
    }

  override var mostRecentEventCount: Double
    get() = model.state.jsEvents.toDouble()
    set(next) {
      model.state.jsEvents = next.toInt()
    }

  override var mode: String
    get() = model.mode
    set(next) {
      if (next == model.mode) return
      model.mode = next
      sizeMayHaveChanged = true
    }

  override var variant: String
    get() = model.variant
    set(next) {
      if (next == model.variant) return
      model.variant = next
      host.sizing = if (next == "compact") NitroControlSizing.INTRINSIC else NitroControlSizing.FILL_WIDTH
      sizeMayHaveChanged = true
    }

  override var minimumMillis: Double?
    get() = model.minimum
    set(next) {
      model.minimum = next
    }

  override var maximumMillis: Double?
    get() = model.maximum
    set(next) {
      model.maximum = next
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

  override var onValueChange: Callback<(millis: Double, eventCount: Double) -> Unit>? = null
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
    val shownBefore = model.displayed
    model.state.js?.let { js ->
      val clamped = model.clamp(js)
      if (clamped != js) model.state.js = clamped
    }
    if (model.state.js == null && !model.didApplyDefault) {
      model.didApplyDefault = true
      val seeded = model.clamp(model.defaultValueMillis)
      if (seeded != model.displayed) {
        model.state.displayed = seeded
        model.displayed = seeded
      }
    }
    if (model.state.reconcile()) {
      model.displayed = model.clamp(model.state.displayed)
    }
    val shown = model.clamp(model.state.displayed)
    if (shown != model.displayed) {
      model.state.displayed = shown
      model.displayed = shown
    }
    // A disabled control keeps no dialog open.
    if (!model.enabled && model.presented) {
      model.setPresented(false)
    }
    if (model.displayed != shownBefore) {
      // The wheels are not painted from `displayed`, and the compact field's text is the date.
      ui.seatTimeDrumsFromModel()
      sizeMayHaveChanged = true
    }
    if (sizeMayHaveChanged) {
      sizeMayHaveChanged = false
      host.noteSizeMayHaveChanged()
    }
  }

  companion object : HybridNativeDatePickerSpec.Companion {
    override fun constructor(): HybridNativeDatePicker {
      val model = DatePickerModel()
      val ui = DatePickerUi(model, AndroidHost.context)
      val host = NitroComposeControlHost(AndroidHost.context, model) { DatePickerContent(ui) }
      host.sizing = NitroControlSizing.INTRINSIC
      return HybridNativeDatePicker(host, ui, ViewState(host, host.measure))
    }
  }
}
