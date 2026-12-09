package com.margelo.nitro.dialog

import com.margelo.nitro.core.Callback
import com.margelo.nitro.dialog.core.asFunction
import com.margelo.nitro.renderer.AndroidHost
import com.margelo.nitro.renderer.NativeView
import com.margelo.nitro.renderer.ViewOperations
import com.margelo.nitro.renderer.ViewState

/**
 * The Dialog in NitroUI: a Material 3 alert dialog or confirmation bottom sheet (Material
 * Components views), presented from a 0 x 0 NitroUI view. The dialog draws in a window of its own.
 */
class HybridNativeDialog private constructor(
  private val anchor: DialogAnchorView,
  override val nativeState: ViewState,
) : HybridNativeDialogSpec(), NativeView, ViewOperations by nativeState {
  private val controller = DialogController(anchor)

  init {
    nativeState.bind(this)
  }

  override var variant: String
    get() = controller.variant
    set(next) {
      controller.variant = next
    }

  override var presented: Boolean
    get() = controller.state.js ?: false
    set(next) {
      controller.state.js = next
    }

  override var mostRecentEventCount: Double
    get() = controller.state.jsEvents.toDouble()
    set(next) {
      controller.state.jsEvents = next.toInt()
    }

  override var title: String
    get() = controller.title
    set(next) {
      controller.title = next
    }

  override var message: String?
    get() = controller.message
    set(next) {
      controller.message = next
    }

  override var titleVisibility: String
    get() = controller.titleVisibility
    set(next) {
      controller.titleVisibility = next
    }

  private var rawActions: Array<NativeDialogAction> = emptyArray()
  override var actions: Array<NativeDialogAction>
    get() = rawActions
    set(next) {
      rawActions = next
      controller.actions = next.map { DialogActionData(it.id, it.title, it.role, it.disabled) }
    }

  override var dismissible: Boolean
    get() = controller.dismissible
    set(next) {
      controller.dismissible = next
    }

  private var tintRGBA: Double? = null
  override var tintColor: Double?
    get() = tintRGBA
    set(next) {
      tintRGBA = next
      controller.tintColor = next?.let { ViewState.colorToArgb(it) }
    }

  override var onPresentedChange: Callback<(presented: Boolean, eventCount: Double) -> Unit>? = null
    set(next) {
      field = next
      controller.onPresentedChange = next?.asFunction()
    }

  override var onAction: Callback<(id: String) -> Unit>? = null
    set(next) {
      field = next
      controller.onAction = next?.asFunction()
    }

  override fun afterUpdate() {
    nativeState.afterUpdate()
    // The handshake decides whether React's `presented` wins, including a dismissal JS refused.
    controller.afterUpdate()
  }

  companion object : HybridNativeDialogSpec.Companion {
    override fun constructor(): HybridNativeDialog {
      val anchor = DialogAnchorView(AndroidHost.context)
      return HybridNativeDialog(anchor, ViewState(anchor))
    }
  }
}
