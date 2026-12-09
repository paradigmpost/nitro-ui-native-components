package com.margelo.nitro.dialog

import android.app.Activity
import android.content.Context
import android.view.View
import com.margelo.nitro.dialog.core.NitroUiControlledValue
import com.margelo.nitro.renderer.AndroidHost

// AlertDialog and ConfirmationDialog: one native view behind both. `alert` shows a Material 3
// alert dialog; `confirmation` a modal bottom sheet with one row per action (DialogWindows.kt).

/** One button of a dialog, as the generated action type is read into. */
internal data class DialogActionData(
  val id: String,
  val title: String,
  /** `default`, `cancel` or `destructive`. */
  val role: String,
  val disabled: Boolean,
)

/**
 * The view NitroUI lays out: 0 x 0, nothing to draw, no touches, no accessibility, and one job:
 * say when it gains or loses a window, because a dialog is only shown while it is in one.
 */
internal class DialogAnchorView(context: Context) : View(context) {
  var onWindowChange: ((inWindow: Boolean) -> Unit)? = null

  init {
    isClickable = false
    isFocusable = false
    importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
  }

  override fun onAttachedToWindow() {
    super.onAttachedToWindow()
    onWindowChange?.invoke(true)
  }

  override fun onDetachedFromWindow() {
    onWindowChange?.invoke(false)
    super.onDetachedFromWindow()
  }
}

/**
 * Owns the `presented` handshake and the window on screen. Prop setters store and mark the content
 * dirty; [afterUpdate] applies a whole batch once. Main thread only.
 */
internal class DialogController(private val anchor: DialogAnchorView) {
  var variant = "alert"
    set(next) {
      if (field != next) {
        field = next
        contentDirty = true
      }
    }
  var title = ""
    set(next) {
      if (field != next) {
        field = next
        contentDirty = true
      }
    }
  var message: String? = null
    set(next) {
      if (field != next) {
        field = next
        contentDirty = true
      }
    }
  var titleVisibility = "automatic"
    set(next) {
      if (field != next) {
        field = next
        contentDirty = true
      }
    }
  var actions: List<DialogActionData> = emptyList()
    set(next) {
      if (field != next) {
        field = next
        contentDirty = true
      }
    }
  var dismissible = true
    set(next) {
      if (field != next) {
        field = next
        contentDirty = true
      }
    }
  var tintColor: Int? = null
    set(next) {
      if (field != next) {
        field = next
        contentDirty = true
      }
    }

  val state = NitroUiControlledValue(false)

  var onPresentedChange: ((Boolean, Double) -> Unit)? = null
  var onAction: ((String) -> Unit)? = null

  /** The window on screen for the current presentation, or `null`. One closing may outlive it. */
  private var window: DialogWindow? = null
  private var contentDirty = false

  init {
    anchor.onWindowChange = { inWindow -> windowChanged(inWindow) }
  }

  /** Applies a batch of props: the handshake decides whether React's `presented` wins. */
  fun afterUpdate() {
    state.reconcile()
    sync()
  }

  /** Makes the screen match `state.displayed`, and an open window match the props. */
  private fun sync() {
    var open = window
    if (!state.displayed) {
      // React asked for it to close: animated, and no event, as it was not the user's doing.
      if (open != null) close(open, animated = true)
      contentDirty = false
      return
    }
    if (open != null && open.variant != variant) {
      // The other kind of dialog replaces this one at once.
      close(open, animated = false)
      open = null
    }
    if (open == null) {
      // Opened when the anchor first has a window, if it has none yet.
      if (anchor.isAttachedToWindow) present()
    } else if (contentDirty) {
      open.bind()
    }
    contentDirty = false
  }

  private fun present() {
    val activity = hostActivity() ?: return
    val context = DialogStyle.themed(activity)
    val next = if (variant == "confirmation") ConfirmationSheet(context, this) else AlertWindow(context, this)
    window = next
    next.bind()
    next.show()
  }

  private fun hostActivity(): Activity? {
    val activity =
      try {
        AndroidHost.activity
      } catch (_: IllegalStateException) {
        return null
      }
    return if (activity.isFinishing || activity.isDestroyed) null else activity
  }

  private fun close(open: DialogWindow, animated: Boolean) {
    if (window === open) window = null
    open.close(animated)
  }

  // What the user did. Each takes the window it came from: a closing window can still deliver a
  // tap or a cancel, which must not reach a newer presentation.

  /** Reports the action first, then the close. */
  fun performAction(from: DialogWindow, id: String) {
    if (from !== window || !state.displayed) return
    val action = actions.firstOrNull { it.id == id } ?: return
    if (action.disabled) return
    onAction?.invoke(id)
    userClosed(animated = true)
  }

  /** A close with no action: back, an outside tap or a swipe. */
  fun userDismissed(from: DialogWindow) {
    if (from !== window || !state.displayed || !dismissible) return
    userClosed(animated = true)
  }

  /** The window went away by itself (its Activity went, say): report the close nobody else did. */
  fun windowDismissed(from: DialogWindow) {
    if (from !== window) return
    window = null
    if (state.displayed) reportClosed()
  }

  /** The anchor gained or lost its window. */
  private fun windowChanged(inWindow: Boolean) {
    if (inWindow) {
      sync()
      return
    }
    // A dialog window survives its anchor's detach (a screen push), so close it, a turn later in
    // case the anchor comes straight back (a reparent).
    if (!state.displayed && window == null) return
    anchor.post {
      if (anchor.isAttachedToWindow) return@post
      window?.let { close(it, animated = false) }
      if (state.displayed) reportClosed()
    }
  }

  private fun userClosed(animated: Boolean) {
    window?.let { close(it, animated) }
    reportClosed()
  }

  private fun reportClosed() {
    val count = state.user(false)
    onPresentedChange?.invoke(false, count.toDouble())
  }
}
