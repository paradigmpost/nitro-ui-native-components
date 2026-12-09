package com.margelo.nitro.picker

import com.margelo.nitro.core.Callback
import com.margelo.nitro.core.callAndForget
import com.margelo.nitro.renderer.AndroidHost
import com.margelo.nitro.renderer.NativeView
import com.margelo.nitro.renderer.ViewOperations
import com.margelo.nitro.renderer.ViewState

/**
 * The Picker in NitroUI, in Android views: Material's exposed dropdown menu, a `NumberPicker`
 * wheel, or a radio group. Props land on the model; `afterUpdate` reconciles the selection and
 * shows the batch once.
 */
class HybridNativePicker private constructor(
  private val host: PickerHostView,
  override val nativeState: ViewState,
) : HybridNativePickerSpec(), NativeView, ViewOperations by nativeState {
  init {
    nativeState.bind(this)
    host.markLayoutDirty = { nativeState.layoutNode.markDirty() }
  }

  private val model: PickerModel
    get() = host.model

  /** The views must be built again (variant or tint), at the end of the batch. */
  private var needsRebuild = true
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
      host.sizing = if (PickerModel.isWheel(resolved)) PickerSizing.FILL_WIDTH else PickerSizing.INTRINSIC
      needsRebuild = true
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
      if (next) host.dismiss()
    }

  private var tintRGBA: Double? = null
  override var tintColor: Double?
    get() = tintRGBA
    set(next) {
      if (next == tintRGBA) return
      tintRGBA = next
      model.tintColor = next?.let { ViewState.colorToArgb(it) }
      // The views take the theme's colours when built; a tint that goes away must give them back.
      needsRebuild = true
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
    if (model.displayed != shownBefore) sizeMayHaveChanged = true
    if (needsRebuild) {
      needsRebuild = false
      host.rebuild()
      sizeMayHaveChanged = true
    } else {
      host.update()
    }
    if (sizeMayHaveChanged) {
      sizeMayHaveChanged = false
      // This commit's layout measures again; the check after it catches what settles later.
      host.markLayoutDirty()
      host.noteSizeMayHaveChanged()
    }
  }

  companion object : HybridNativePickerSpec.Companion {
    override fun constructor(): HybridNativePicker {
      val host = PickerHostView(AndroidHost.context)
      return HybridNativePicker(host, ViewState(host, host.measure))
    }
  }
}
