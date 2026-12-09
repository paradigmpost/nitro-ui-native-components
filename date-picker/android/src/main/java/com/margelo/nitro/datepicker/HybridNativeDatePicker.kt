package com.margelo.nitro.datepicker

import com.margelo.nitro.core.Callback
import com.margelo.nitro.core.callAndForget
import com.margelo.nitro.datepicker.core.asFunction
import com.margelo.nitro.renderer.AndroidHost
import com.margelo.nitro.renderer.NativeView
import com.margelo.nitro.renderer.ViewOperations
import com.margelo.nitro.renderer.ViewState

/**
 * The DatePicker in NitroUI, in Android views: a Material outlined button that opens Material's
 * date and time dialogs (`compact`), or the platform calendar, clock or number wheels in place
 * (`inline`, `wheel`). See [DatePickerUi]. The dialogs close when the view leaves its window.
 */
class HybridNativeDatePicker private constructor(
  private val host: NitroViewControlHost,
  private val model: DatePickerModel,
  private val ui: DatePickerUi,
  override val nativeState: ViewState,
) : HybridNativeDatePickerSpec(), NativeView, ViewOperations by nativeState {
  init {
    nativeState.bind(this)
    host.markLayoutDirty = { nativeState.layoutNode.markDirty() }
    model.presentationHandler = { next -> if (next) ui.presentation.present() else ui.presentation.dismiss() }
    // A pick moves the compact field's text, and the clock or wheels a refused pick would leave.
    model.onDisplayedChange = { ui.sync() }
    // A picker taken off screen keeps no dialog open.
    host.onWindowChange = { inWindow -> if (!inWindow) model.setPresented(false) }
  }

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
    ui.sync()
    if (sizeMayHaveChanged) {
      sizeMayHaveChanged = false
      host.noteSizeMayHaveChanged()
    }
  }

  companion object : HybridNativeDatePickerSpec.Companion {
    override fun constructor(): HybridNativeDatePicker {
      val model = DatePickerModel()
      val host = NitroViewControlHost(AndroidHost.context)
      val ui = DatePickerUi(model, AndroidHost.context, host)
      host.sizing = NitroControlSizing.INTRINSIC
      return HybridNativeDatePicker(host, model, ui, ViewState(host, host.measure))
    }
  }
}
