package com.margelo.nitro.nativedialog

import com.margelo.nitro.nativecontrols.NitroComposeControlHost
import com.margelo.nitro.core.Callback
import com.margelo.nitro.nitroui.DialogActionData
import com.margelo.nitro.nitroui.DialogContent
import com.margelo.nitro.nitroui.DialogModel
import com.margelo.nitro.nitroui.core.asFunction
import com.margelo.nitro.renderer.AndroidHost
import com.margelo.nitro.renderer.NativeView
import com.margelo.nitro.renderer.ViewOperations
import com.margelo.nitro.renderer.ViewState

/**
 * The Dialog in NitroUI: react-native-nitro-ui's Material 3 `AlertDialog` and confirmation sheet,
 * composed from a 0 x 0 NitroUI view. The dialog draws in a window of its own.
 */
class HybridNativeDialog private constructor(
  private val host: NitroComposeControlHost<DialogModel>,
  override val nativeState: ViewState,
) : HybridNativeDialogSpec(), NativeView, ViewOperations by nativeState {
  init {
    nativeState.bind(this)
    host.markLayoutDirty = { nativeState.layoutNode.markDirty() }
    // A Compose dialog window survives its host's detach (a screen push), so close it, a turn
    // later in case the host comes straight back.
    host.onWindowChange = { inWindow ->
      if (!inWindow && model.presented) {
        host.post { if (!host.isAttachedToWindow) model.closedByWindowLoss() }
      }
    }
  }

  private val model: DialogModel
    get() = host.model

  override var variant: String
    get() = model.variant
    set(next) {
      model.variant = next
    }

  override var presented: Boolean
    get() = model.state.js ?: false
    set(next) {
      model.state.js = next
    }

  override var mostRecentEventCount: Double
    get() = model.state.jsEvents.toDouble()
    set(next) {
      model.state.jsEvents = next.toInt()
    }

  override var title: String
    get() = model.title
    set(next) {
      model.title = next
    }

  override var message: String?
    get() = model.message
    set(next) {
      model.message = next
    }

  override var titleVisibility: String
    get() = model.titleVisibility
    set(next) {
      model.titleVisibility = next
    }

  private var rawActions: Array<NativeDialogAction> = emptyArray()
  override var actions: Array<NativeDialogAction>
    get() = rawActions
    set(next) {
      rawActions = next
      val list = next.map { DialogActionData(it.id, it.title, it.role, it.disabled) }
      if (list != model.actions) model.actions = list
    }

  override var dismissible: Boolean
    get() = model.dismissible
    set(next) {
      model.dismissible = next
    }

  private var tintRGBA: Double? = null
  override var tintColor: Double?
    get() = tintRGBA
    set(next) {
      tintRGBA = next
      model.tintColor = next?.let { ViewState.colorToArgb(it) }
    }

  override var onPresentedChange: Callback<(presented: Boolean, eventCount: Double) -> Unit>? = null
    set(next) {
      field = next
      model.onPresentedChange = next?.asFunction()
    }

  override var onAction: Callback<(id: String) -> Unit>? = null
    set(next) {
      field = next
      model.onAction = next?.asFunction()
    }

  override fun afterUpdate() {
    nativeState.afterUpdate()
    // The handshake decides whether React's `presented` wins, including a dismissal JS refused.
    model.state.reconcile()
    model.applyDisplayed()
  }

  companion object : HybridNativeDialogSpec.Companion {
    override fun constructor(): HybridNativeDialog {
      val host = NitroComposeControlHost(AndroidHost.context, DialogModel()) { model -> DialogContent(model, hosted = false) }
      return HybridNativeDialog(host, ViewState(host, host.measure))
    }
  }
}
