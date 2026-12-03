package com.margelo.nitro.nativepicker

import com.margelo.nitro.nativecontrols.NitroComposeControlHost
import com.margelo.nitro.nativecontrols.NitroControlSizing
import com.margelo.nitro.core.Callback
import com.margelo.nitro.core.callAndForget
import com.margelo.nitro.nitroui.PickerContent
import com.margelo.nitro.nitroui.PickerModel
import com.margelo.nitro.nitroui.PickerUi
import com.margelo.nitro.nitroui.core.asFunction
import com.margelo.nitro.renderer.AndroidHost
import com.margelo.nitro.renderer.NativeView
import com.margelo.nitro.renderer.ViewOperations
import com.margelo.nitro.renderer.ViewState

/**
 * The Picker in NitroUI: react-native-nitro-ui's Material 3 dropdown, wheel and radio group in a
 * NitroUI view. The dropdown opens in a popup window of its own.
 */
class HybridNativePicker private constructor(
  private val host: NitroComposeControlHost<PickerModel>,
  private val ui: PickerUi,
  override val nativeState: ViewState,
) : HybridNativePickerSpec(), NativeView, ViewOperations by nativeState {
  init {
    nativeState.bind(this)
    host.markLayoutDirty = { nativeState.layoutNode.markDirty() }
    // A pick shows another title, possibly with no commit to follow (an uncontrolled picker).
    ui.onSelectionApplied = { host.noteSizeMayHaveChanged() }
  }

  private val model: PickerModel
    get() = host.model

  private var sizeMayHaveChanged = false

  override var options: Array<String>
    get() = model.options
    set(next) {
      if (next.contentEquals(model.options)) return
      model.options = next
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

  override var variant: String
    get() = model.variant
    set(next) {
      val resolved = PickerModel.resolvedVariant(next)
      if (resolved == model.variant) return
      model.variant = resolved
      host.sizing = if (PickerModel.isWheel(resolved)) NitroControlSizing.FILL_WIDTH else NitroControlSizing.INTRINSIC
      sizeMayHaveChanged = true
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
      if (next) model.expanded = false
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
    val shownBefore = model.displayed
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
    // The wheel is not painted from `displayed`, so it has to be told.
    ui.noteWheelBatch()
    if (model.displayed != shownBefore) {
      ui.syncWheelRow(model.displayed)
      sizeMayHaveChanged = true
    }
    // The size-report hold is react-native-nitro-ui's sizing cache; there is none here.
    model.pickStamp = null
    if (sizeMayHaveChanged) {
      sizeMayHaveChanged = false
      host.noteSizeMayHaveChanged()
    }
  }

  companion object : HybridNativePickerSpec.Companion {
    override fun constructor(): HybridNativePicker {
      val model = PickerModel()
      val ui = PickerUi(model)
      val host = NitroComposeControlHost(AndroidHost.context, model) { PickerContent(ui) }
      host.sizing = NitroControlSizing.INTRINSIC
      return HybridNativePicker(host, ui, ViewState(host, host.measure))
    }
  }
}
