package com.margelo.nitro.nativeswitch

import com.margelo.nitro.nativecontrols.NitroComposeControlHost
import com.margelo.nitro.nativecontrols.NitroControlSizing
import com.margelo.nitro.core.Callback
import com.margelo.nitro.core.callAndForget
import com.margelo.nitro.nitroui.SwitchContent
import com.margelo.nitro.nitroui.SwitchModel
import com.margelo.nitro.renderer.AndroidHost
import com.margelo.nitro.renderer.NativeView
import com.margelo.nitro.renderer.ViewOperations
import com.margelo.nitro.renderer.ViewState

/**
 * The Switch in NitroUI: react-native-nitro-ui's Material 3 `Switch` (`SwitchContent`, shared) in a
 * NitroUI view.
 */
class HybridNativeSwitch private constructor(
  private val host: NitroComposeControlHost<SwitchModel>,
  override val nativeState: ViewState,
) : HybridNativeSwitchSpec(), NativeView, ViewOperations by nativeState {
  init {
    nativeState.bind(this)
    host.markLayoutDirty = { nativeState.layoutNode.markDirty() }
  }

  private val model: SwitchModel
    get() = host.model

  // Setters store; the event-count handshake is settled in `afterUpdate()`.

  override var value: Boolean?
    get() = model.state.js
    set(next) {
      model.state.js = next
    }

  override var defaultValue: Boolean?
    get() = model.defaultValue
    set(next) {
      model.defaultValue = next
      if (model.state.js != null || model.didApplyDefault || next == null) return
      model.didApplyDefault = true
      if (next != model.state.displayed) {
        model.state.displayed = next
        model.displayed = next
      }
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
      // NitroUI colours are 0xRRGGBBAA; the shared content takes ARGB.
      model.checkedTrackColor = next?.let { ViewState.colorToArgb(it) }
    }

  override var accessibilityLabel: String?
    get() = model.accessibilityLabel
    set(next) {
      model.accessibilityLabel = next
    }

  override var onValueChange: Callback<(value: Boolean, eventCount: Double) -> Unit>? = null
    set(next) {
      field = next
      model.onChange = next?.let { callback -> { value, count -> callback.callAndForget(value, count) } }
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
    if (model.state.reconcile()) {
      model.displayed = model.state.displayed
    }
  }

  companion object : HybridNativeSwitchSpec.Companion {
    override fun constructor(): HybridNativeSwitch {
      val host = NitroComposeControlHost(AndroidHost.context, SwitchModel()) { model -> SwitchContent(model) }
      host.sizing = NitroControlSizing.INTRINSIC
      return HybridNativeSwitch(host, ViewState(host, host.measure))
    }
  }
}
