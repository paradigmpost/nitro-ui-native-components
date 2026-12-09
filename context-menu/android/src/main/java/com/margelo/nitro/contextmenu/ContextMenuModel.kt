package com.margelo.nitro.contextmenu

import android.view.View
import java.lang.ref.WeakReference

// ContextMenu's model: the rows, the open/close bookkeeping and the pick. The host view detects
// the long press; the [ContextMenuModel.Presenter] (the popup) draws the menu.

/**
 * Process-wide, keyed by the gesture's `downTime`. A parent's `dispatchTouchEvent` runs
 * before its child's, so every ContextMenu on the path claims the same DOWN and the last
 * writer, the deepest, is the one whose timer may open. UI thread only.
 */
internal object ContextMenuGestureSlot {
  private var downTime = -1L
  private var owner: WeakReference<View>? = null

  fun claim(
    downTime: Long,
    view: View,
  ) {
    this.downTime = downTime
    owner = WeakReference(view)
  }

  fun owns(
    downTime: Long,
    view: View,
  ): Boolean = this.downTime == downTime && owner?.get() === view

  fun release(view: View) {
    if (owner?.get() === view) {
      owner = null
      downTime = -1L
    }
  }
}

internal class ContextMenuModel {
  /** What draws the menu: shown on open, dismissed on every close, refreshed while open. */
  interface Presenter {
    /** Show the menu at a point inside the host view, px. */
    fun show(
      x: Int,
      y: Int,
    )

    fun dismiss()

    /** The rows, the title or the enabled state changed while the menu is open. */
    fun refresh()
  }

  var presenter: Presenter? = null

  var entries: List<MenuEntry> = emptyList()

  /** The rows as JS sent them; [entries] is what is drawn from them. */
  var rows: List<MenuRowData> = emptyList()

  /** A file icon that arrives while the menu is open redraws it. */
  val rowIcons = MenuRowIcons { if (expanded) presenter?.refresh() }

  /** Called from `afterUpdate()`, once per change. */
  fun resolveRowIcons(
    artwork: NitroUiIconArtwork,
  ) {
    rowIcons.apply(
      rows
        .filter { row -> row.kind == "action" }
        .map { row -> row.id to row.androidIcon },
      artwork,
    )
  }

  var title: String? = null

  var enabled = true

  var expanded = false
    private set

  var onSelect: ((String) -> Unit)? = null
  var onOpen: (() -> Unit)? = null
  var onClose: (() -> Unit)? = null

  /** Whether a long press would open a menu: enabled, and something to pick. */
  val canOpen: Boolean
    get() = enabled && actionableRowCount > 0

  /** The rows a pick can name: a submenu's or section's children, never their header. */
  val actionableRowCount: Int
    get() {
      var count = 0
      for (entry in entries) {
        when (entry) {
          is MenuEntry.Action -> count += 1
          is MenuEntry.Submenu -> count += entry.item.items.size
          is MenuEntry.Section -> count += entry.item.items.size
        }
      }
      return count
    }

  /**
   * Reports each transition once: every `onOpen` is followed by exactly one `onClose`,
   * however many paths ask for the same close. A close dismisses the popup, whichever path
   * asked for it.
   */
  fun setOpen(open: Boolean) {
    if (expanded == open) {
      return
    }
    expanded = open
    if (open) {
      onOpen?.invoke()
    } else {
      presenter?.dismiss()
      onClose?.invoke()
    }
  }

  /** Open at a point inside the host view, px. */
  fun openAt(
    x: Int,
    y: Int,
  ) {
    if (expanded || !canOpen) {
      return
    }
    setOpen(true)
    try {
      presenter?.show(x, y)
    } catch (error: RuntimeException) {
      // A window that went away under the press (`BadTokenException`): nothing opened.
      setOpen(false)
    }
  }

  /** Reports the pick when the control and the row are enabled, then closes either way. */
  fun applyPick(id: String) {
    if (enabled) {
      for (entry in entries) {
        val candidates: List<MenuActionItem> =
          when (entry) {
            is MenuEntry.Action -> listOf(entry.item)
            is MenuEntry.Submenu -> entry.item.items
            is MenuEntry.Section -> entry.item.items
          }
        val row = candidates.firstOrNull { it.id == id } ?: continue
        if (!row.disabled) {
          onSelect?.invoke(row.id)
        }
        break
      }
    }
    setOpen(false)
  }
}
