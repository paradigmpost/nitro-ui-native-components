package com.margelo.nitro.nitroswitch

import com.margelo.nitro.core.Callback
import com.margelo.nitro.core.callAndForget
import com.margelo.nitro.renderer.AndroidHost
import com.margelo.nitro.renderer.NativeView
import com.margelo.nitro.renderer.ViewOperations
import com.margelo.nitro.renderer.ViewState

/**
 * The Switch in NitroUI: a Material 3 [com.google.android.material.materialswitch.MaterialSwitch]
 * in a NitroUI view.
 */
class HybridSwitchView private constructor(
  private val host: SwitchHost,
  override val nativeState: ViewState,
) : HybridSwitchViewSpec(), NativeView, ViewOperations by nativeState {
  /** Event-count handshake. It decides what the switch shows. */
  private val state = NitroUiControlledValue(false)
  private var didApplyDefault = false

  /** Set while native writes the switch, so the listener sees only the user's changes. */
  private var applying = false

  private var onChange: ((Boolean, Double) -> Unit)? = null

  init {
    nativeState.bind(this)
    host.markLayoutDirty = { nativeState.layoutNode.markDirty() }
    host.control.setOnCheckedChangeListener { _, requested ->
      if (applying) return@setOnCheckedChangeListener
      // Optimistic: the switch already shows the new value, before React has seen the event.
      val eventCount = state.user(requested)
      onChange?.invoke(requested, eventCount.toDouble())
    }
  }

  /** Shows [state]'s value. The switch animates only once it is laid out in a window. */
  private fun showDisplayed() {
    if (host.control.isChecked == state.displayed) return
    applying = true
    try {
      host.control.isChecked = state.displayed
    } finally {
      applying = false
    }
  }

  // Setters store; the event-count handshake is settled in `afterUpdate()`.

  override var value: Boolean?
    get() = state.js
    set(next) {
      state.js = next
    }

  override var defaultValue: Boolean? = null
    set(next) {
      field = next
      if (state.js != null || didApplyDefault || next == null) return
      didApplyDefault = true
      if (next != state.displayed) {
        state.displayed = next
        showDisplayed()
      }
    }

  override var mostRecentEventCount: Double
    get() = state.jsEvents.toDouble()
    set(next) {
      state.jsEvents = next.toInt()
    }

  override var disabled: Boolean = false
    set(next) {
      field = next
      host.control.isEnabled = !next
    }

  override var tintColor: Double? = null
    set(next) {
      if (next == field) return
      field = next
      // NitroUI colours are 0xRRGGBBAA; Android's are ARGB.
      host.setCheckedTrackColor(next?.let { ViewState.colorToArgb(it) })
    }

  override var accessibilityLabel: String? = null
    set(next) {
      field = next
      // On the switch, the view TalkBack focuses. On the host it would add a second focus stop.
      host.control.contentDescription = next
    }

  override var onValueChange: Callback<(value: Boolean, eventCount: Double) -> Unit>? = null
    set(next) {
      field = next
      onChange = next?.let { callback -> { value, count -> callback.callAndForget(value, count) } }
    }

  override var onNativeSizeChange: Callback<() -> Unit>? = null
    set(next) {
      field = next
      host.onSizeChange = next?.let { callback -> { callback.callAndForget() } }
    }

  override fun afterUpdate() {
    nativeState.afterUpdate()
    // The event-count handshake decides whether React's `value` wins over what the user just did,
    // including a change JS rejected.
    if (state.reconcile()) {
      showDisplayed()
    }
  }

  companion object : HybridSwitchViewSpec.Companion {
    override fun constructor(): HybridSwitchView {
      val host = SwitchHost(AndroidHost.context)
      return HybridSwitchView(host, ViewState(host, host.measure))
    }
  }
}
