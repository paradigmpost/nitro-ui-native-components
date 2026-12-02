package com.margelo.nitro.nitroui

import com.margelo.nitro.nitroui.core.asFunction
import com.margelo.nitro.core.Callback
import android.app.Activity
import android.content.Context
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.margelo.nitro.core.NullType
import com.margelo.nitro.nitroui.core.NitroUiModel
import com.margelo.nitro.nitroui.core.NitroUiPixelProbes
import com.margelo.nitro.nitroui.core.nitroUiSamplePixels
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.hypot
import kotlin.math.roundToInt

// ContextMenu's model and Compose menu, shared by the React Native and NitroUI hosts. Each host
// owns the view that holds the children and detects the long press.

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

  /**
   * Takes the slot back for an ancestor when the descendant that claimed it on this DOWN let
   * go because it was not a touch target. A slot another view still holds stays its.
   */
  fun claimIfFree(
    downTime: Long,
    view: View,
  ) {
    if (this.downTime != downTime || owner?.get() == null) claim(downTime, view)
  }
}

internal class ContextMenuModel : NitroUiModel(), MenuWitnessSink {
  var entries by mutableStateOf<List<MenuEntry>>(emptyList())

  /** The rows as JS sent them; [entries] is what is drawn from them. */
  var rows: List<MenuRowData> = emptyList()

  val rowIcons = MenuRowIcons()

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

  /** Pixel-probe results for the open popup's window. */
  val menuProbes = NitroUiPixelProbes()

  /** The open menu's own view, or `null`: the rows live in that window, not this one. */
  val openMenuView: View?
    get() = menuView?.takeIf { expanded }

  var title by mutableStateOf<String?>(null)

  var enabled by mutableStateOf(true)

  var expanded by mutableStateOf(false)

  /** The press point inside the wrapper, px. Read only in the anchor's `offset {}`. */
  var pressX by mutableIntStateOf(0)
  var pressY by mutableIntStateOf(0)

  var onSelect: ((String) -> Unit)? = null
  var onOpen: (() -> Unit)? = null
  var onClose: (() -> Unit)? = null

  /**
   * Runs on every close, before the app's `onClose`, so no close path can leave the
   * wrapper's pre-draw listener on the window. Installed once and never reset.
   */
  var afterClose: (() -> Unit)? = null

  /** Counters, for the report. UI thread. */
  var opens = 0
  var closes = 0
  var selects = 0

  // --- Popup geometry, for the report. None of it is rendered from. ---
  private var menuView: View? = null
  private var menuLeft = -1
  private var menuTop = -1
  private var menuRight = -1
  private var menuBottom = -1
  private var menuRowCount = -1

  /** The popup's semantics tree as last read, `drawn` notation, or `null` unread. */
  @Volatile var drawn: String? = null
    private set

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
   * however many paths ask for the same close.
   */
  fun setOpen(open: Boolean) {
    if (expanded == open) {
      return
    }
    expanded = open
    if (open) {
      opens += 1
      onOpen?.invoke()
    } else {
      closes += 1
      afterClose?.invoke()
      onClose?.invoke()
    }
  }

  /** Open at a point inside the wrapper, px. The point is written before `expanded`. */
  fun openAt(
    x: Int,
    y: Int,
  ) {
    if (expanded || !canOpen) {
      return
    }
    pressX = x
    pressY = y
    setOpen(true)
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
          selects += 1
          onSelect?.invoke(row.id)
        }
        break
      }
    }
    setOpen(false)
  }

  // MARK: MenuWitnessSink

  override val livePopups: AtomicInteger
    get() = liveMenus

  override fun noteMenuView(view: View?) {
    menuView = view
  }

  override fun noteMenuFrame(
    left: Int,
    top: Int,
    right: Int,
    bottom: Int,
  ) {
    menuLeft = left
    menuTop = top
    menuRight = right
    menuBottom = bottom
  }

  override fun clearMenuFrame() {
    menuLeft = -1
    menuTop = -1
    menuRight = -1
    menuBottom = -1
    menuRowCount = -1
  }

  override fun menuLeftComposition() {
    setOpen(false)
  }

  override fun noteMenuDrawn(tree: String) {
    drawn = tree
  }

  /** Re-read the open popup's semantics now (`nuiTestMenuProbe`). UI thread. */
  fun refreshDrawn() {
    refreshMenuDrawn(menuView, this)
  }

  fun noteMenuRows(rows: Int) {
    menuRowCount = rows
  }

  /** Set by the first test report read. Until then no report or anchor witness is built. */
  @Volatile var reportsWanted = false

  /** Where Compose last placed the anchor, window px, and how often: test witness. */
  @Volatile var anchorPlaced = "-1"
    private set
  private var anchorPlacements = 0

  fun noteAnchor(x: Int, y: Int) {
    anchorPlacements += 1
    anchorPlaced = "$x,$y,$anchorPlacements"
  }

  /** `l,t,r,b` of the open popup's window, screen px, or `-1`. */
  val menuFrame: String
    get() = if (menuLeft < 0) "-1" else "$menuLeft,$menuTop,$menuRight,$menuBottom"

  /** The rows the open popup composed, else the model's own count. */
  val reportedRows: Int
    get() = if (menuRowCount >= 0) menuRowCount else actionableRowCount

  override fun reset() {
    // First: a recycled view must never come back open.
    expanded = false
    entries = emptyList()
    rows = emptyList()
    // A recycled wrapper must not draw its previous owner's icons.
    rowIcons.reset()
    menuProbes.clear()
    title = null
    enabled = true
    pressX = 0
    pressY = 0
    onSelect = null
    onOpen = null
    onClose = null
    opens = 0
    closes = 0
    selects = 0
    menuView = null
    drawn = null
    clearMenuFrame()
    anchorPlaced = "-1"
    anchorPlacements = 0
    reportsWanted = false
  }

  companion object {
    /** Popups composed in this process right now. Process-wide, so a later mount can see a leak. */
    val liveMenus = AtomicInteger(0)
  }
}

/** The menu, anchored at the press point inside a 0 x 0 host. */
@Composable
internal fun ContextMenuContent(model: ContextMenuModel) {
  // The anchor is a point. Its offset is read in the placement lambda only, so a new
  // press point costs a placement and no recomposition.
  Box(
    Modifier.offset { IntOffset(model.pressX, model.pressY) }.size(0.dp).onGloballyPositioned {
      // A test witness: nothing reads it until a harness asks for a report.
      if (model.reportsWanted) {
        val at = it.positionInWindow()
        model.noteAnchor(at.x.roundToInt(), at.y.roundToInt())
      }
    },
  ) {
    NitroUiMenuPopup(
      expanded = model.expanded,
      // Outside tap and the back gesture.
      onDismissRequest = { model.setOpen(false) },
      witness = model,
    ) {
      MenuGroups(
        entries = model.entries,
        menuTitle = model.title,
        enabled = model.enabled,
        icons = model.rowIcons,
        onPick = { id -> model.applyPick(id) },
        onRowsComposed = model::noteMenuRows,
      )
    }
  }
}
