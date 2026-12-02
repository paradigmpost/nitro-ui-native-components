package com.margelo.nitro.nitroui

import android.app.Activity
import android.os.Looper
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import com.margelo.nitro.nitroui.core.NitroUiModel
import com.margelo.nitro.nitroui.core.NitroUiPixelProbes
import com.margelo.nitro.nitroui.core.nitroUiSamplePixels
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

// The Menu's model and Compose content, shared by the React Native and NitroUI hosts.

// A button that opens a list of actions: the same Material 3 button `Button` draws, with
// Material 3 Expressive's menu popup. Must stay in this package (the generated manager's).

internal class MenuModel : NitroUiModel(), MenuWitnessSink {
  var title by mutableStateOf("")

  var variant by mutableStateOf(ButtonVariant.Filled)

  var scale by mutableStateOf(ButtonScale.Medium)

  var enabled by mutableStateOf(true)

  /** ARGB int of the trigger's accent, or `null` for the scheme's own colours. */
  var tintColor by mutableStateOf<Int?>(null)

  /** The SF Symbol name. Stored for the getter; Android draws [androidIcon]. */
  var systemImage by mutableStateOf<String?>(null)

  /** A drawable name or `url:` string. Not observed: composition reads [androidIconContent]. */
  var androidIcon: String? = null

  val iconSlot = NitroUiIconSlot()

  /** What the trigger lays its label next to. Observed, through [iconSlot]. */
  val androidIconContent: NitroUiIconContent
    get() = iconSlot.content

  fun resolveAndroidIcon(
    artwork: NitroUiIconArtwork,
  ) {
    iconSlot.resolve(androidIcon, artwork)
  }

  /** The rows as JS sent them; [entries] is what is drawn from them. */
  var rows: List<MenuRowData> = emptyList()

  /** One icon slot per row, keyed by row id. Fed from `afterUpdate()` by [resolveRowIcons]. */
  val rowIcons = MenuRowIcons()

  /** Only action rows: a submenu or section header is drawn as a group label, with no icon. */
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

  /** Pixel-probe results for the trigger. */
  val triggerProbes = NitroUiPixelProbes()

  /** Pixel-probe results for the open popup's window, where the rows are drawn. */
  val menuProbes = NitroUiPixelProbes()

  /** The open menu's own view, or `null`: the rows are drawn in that window, not this one. */
  val openMenuView: View?
    get() = menuView?.takeIf { expanded }

  var entries by mutableStateOf<List<MenuEntry>>(emptyList())


  /**
   * Whether a `primaryAction` was passed, which chooses the split trigger. A prop of its own
   * because a callback prop is always sent, so its presence cannot be the flag.
   */
  var hasPrimaryAction by mutableStateOf(false)

  /** `accessibilityLabel`, on the trigger - the rows are in a window of their own. */
  var accessibilityLabel by mutableStateOf<String?>(null)

  var expanded by mutableStateOf(false)

  var sizingKey = ""

  var onSelect: ((String) -> Unit)? = null

  /** Android reports this; iOS cannot. */
  var onOpen: (() -> Unit)? = null

  /** Android reports this; iOS cannot. */
  var onClose: (() -> Unit)? = null

  /** Only called through [applyPrimaryAction], which refuses it while disabled. */
  var primaryAction: (() -> Unit)? = null

  // Split-trigger geometry, for the test report. None of it is rendered from.

  /**
   * Whether this mount's composition drew the split trigger: what was composed, not what JS
   * sent ([hasPrimaryAction]).
   */
  private var splitDrawn = false

  /** The leading half's box in the composition's own view, in px, or -1 unread. */
  private var leadingLeft = -1f
  private var leadingTop = -1f
  private var leadingRight = -1f
  private var leadingBottom = -1f

  /** The trailing half's box, same space, same unread marker. */
  private var trailingLeft = -1f
  private var trailingTop = -1f
  private var trailingRight = -1f
  private var trailingBottom = -1f

  // Popup geometry, for the test report. None of it is rendered from.

  /** The anchor's box inside the composition's own view, in px, or -1 unread. */
  private var anchorLeft = -1f
  private var anchorTop = -1f
  private var anchorRight = -1f
  private var anchorBottom = -1f

  /** Where the composition's own view sits on screen, or -1 unread. */
  private var compositionLeft = -1
  private var compositionTop = -1

  /** The open menu's window on screen, or -1 when no menu is composed. */
  private var menuLeft = -1
  private var menuTop = -1
  private var menuRight = -1
  private var menuBottom = -1

  /** How many rows the menu listed at its last recomposition. */
  private var menuRowCount = 0

  /** The popup's semantics tree as last read, `drawn` notation, or `null` unread. */
  @Volatile private var drawn: String? = null

  /** The popup's view, for as long as its composition group is composed. */
  private var menuView: View? = null

  override val livePopups: AtomicInteger
    get() = liveMenus

  override fun menuLeftComposition() {
    setOpen(false)
  }

  private val reportLock = Any()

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
   * The one writer of `expanded` for gestures and rules, so every `onOpen` is followed by
   * exactly one `onClose`, however many paths ask for the same close. [reset] writes
   * `expanded` directly: a recycled control has no mount to report to.
   */
  fun setOpen(
    open: Boolean,
  ) {
    if (expanded == open) {
      return
    }
    expanded = open
    if (open) {
      onOpen?.invoke()
    } else {
      onClose?.invoke()
    }
  }

  /** Record the anchor's box, and close an open menu if that box moved. */
  fun noteAnchorBox(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
  ) {
    val moved = anchorMoved(anchorLeft, anchorTop, left, top)
    anchorLeft = left
    anchorTop = top
    anchorRight = right
    anchorBottom = bottom
    if (moved) {
      dropOpenMenu()
    }
  }

  /** Record where the composition's own view is on screen - px. UI-thread only. */
  fun noteCompositionOrigin(
    left: Int,
    top: Int,
  ) {
    val moved =
      anchorMoved(
        compositionLeft.toFloat(),
        compositionTop.toFloat(),
        left.toFloat(),
        top.toFloat(),
      )
    compositionLeft = left
    compositionTop = top
    if (moved) {
      dropOpenMenu()
    }
  }

  /** A box that moved, as opposed to one read for the first time (-1). */
  private fun anchorMoved(
    wasLeft: Float,
    wasTop: Float,
    left: Float,
    top: Float,
  ): Boolean = wasLeft >= 0f && (wasLeft != left || wasTop != top)

  /** The popup would now point at the wrong place, so it closes. */
  private fun dropOpenMenu() {
    if (menuView != null && expanded) {
      setOpen(false)
    }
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
    menuRowCount = 0
  }

  fun noteMenuRows(rows: Int) {
    menuRowCount = rows
  }

  override fun noteMenuView(view: View?) {
    menuView = view
  }

  override fun noteMenuDrawn(tree: String) {
    drawn = tree
  }

  /** Re-read the open popup's semantics now (`nuiTestMenuProbe`). UI thread. */
  fun refreshDrawn() {
    refreshMenuDrawn(menuView, this)
  }

  /**
   * Re-reads the open menu's window after the composition's view moved: a window moved by
   * the window manager does not re-run its view's `layout()`.
   */
  fun refreshMenuFrame(where: IntArray) {
    val view = menuView ?: return
    view.getLocationOnScreen(where)
    noteMenuFrame(where[0], where[1], where[0] + view.width, where[1] + view.height)
  }

  /**
   * All three rects are screen pixels: the composition-relative box plus the composition's
   * place on screen. Formatted under a lock because it may be read on the JS thread while
   * the UI thread writes. `live` is process-wide.
   */
  fun readMenuReport(): String {
    val open = expanded
    val live = liveMenus.get()
    val boxLeft = anchorLeft
    val boxTop = anchorTop
    val boxRight = anchorRight
    val boxBottom = anchorBottom
    val originLeft = compositionLeft
    val originTop = compositionTop
    val anchored = boxLeft >= 0f && originLeft >= 0
    return synchronized(reportLock) {
      "expanded=${if (open) 1 else 0};live=$live" +
        ";anchor=" +
        if (anchored) {
          "${(boxLeft + originLeft).toInt()},${(boxTop + originTop).toInt()}," +
            "${(boxRight + originLeft).toInt()},${(boxBottom + originTop).toInt()}"
        } else {
          "-1,-1,-1,-1"
        } +
        ";menu=$menuLeft,$menuTop,$menuRight,$menuBottom;rows=$menuRowCount" +
        ";drawn=${drawn ?: "-1"}" +
        // `split=0` with two unread boxes when no split trigger is drawn.
        ";split=${if (splitDrawn) 1 else 0}" +
        ";leading=${halfBox(leadingLeft, leadingTop, leadingRight, leadingBottom)}" +
        ";trailing=${halfBox(trailingLeft, trailingTop, trailingRight, trailingBottom)}" +
        // The colour each row tinted its glyph with, or `-`.
        ";iconTints=${rowIcons.tintsReport()}"
    }
  }

  /** One half's box as screen pixels, or `-1,-1,-1,-1` unread. */
  private fun halfBox(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
  ): String =
    if (left >= 0f && compositionLeft >= 0) {
      "${(left + compositionLeft).toInt()},${(top + compositionTop).toInt()}," +
        "${(right + compositionLeft).toInt()},${(bottom + compositionTop).toInt()}"
    } else {
      "-1,-1,-1,-1"
    }

  /**
   * Reports the pick, then closes. Every press closes the popup; only the report is refused,
   * for a disabled control, a disabled row or an unknown id.
   */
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

  /** The leading half was pressed: runs the app's primary action and never opens the list. */
  fun applyPrimaryAction() {
    if (enabled) {
      primaryAction?.invoke()
    }
  }

  /**
   * The list half's accessibility action: toggles the list. A touch toggles through
   * Material's checked button; the semantics action bypasses it, so it toggles here.
   */
  fun applyListAction() {
    if (enabled) {
      setOpen(!expanded)
    }
  }

  fun noteSplitDrawn(drawn: Boolean) {
    splitDrawn = drawn
  }

  fun noteLeadingBox(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
  ) {
    leadingLeft = left
    leadingTop = top
    leadingRight = right
    leadingBottom = bottom
  }

  fun noteTrailingBox(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
  ) {
    trailingLeft = left
    trailingTop = top
    trailingRight = right
    trailingBottom = bottom
  }

  fun clearSplitBoxes() {
    leadingLeft = -1f
    leadingTop = -1f
    leadingRight = -1f
    leadingBottom = -1f
    trailingLeft = -1f
    trailingTop = -1f
    trailingRight = -1f
    trailingBottom = -1f
  }

  override fun reset() {
    // First: a popup that survived a recycle would be open over the next owner's content.
    expanded = false
    title = ""
    variant = ButtonVariant.Filled
    scale = ButtonScale.Medium
    enabled = true
    tintColor = null
    systemImage = null
    androidIcon = null
    // Also retires any file load the previous owner started.
    iconSlot.reset()
    rowIcons.reset()
    triggerProbes.clear()
    menuProbes.clear()
    entries = emptyList()
    rows = emptyList()
    hasPrimaryAction = false
    accessibilityLabel = null
    // The layout witness too: a recycled control must not report a split trigger its
    // next owner never asked for.
    splitDrawn = false
    clearSplitBoxes()
    clearMenuFrame()
    anchorLeft = -1f
    anchorTop = -1f
    anchorRight = -1f
    anchorBottom = -1f
    compositionLeft = -1
    compositionTop = -1
    menuView = null
    drawn = null
    sizingKey = ""
    onSelect = null
    onOpen = null
    onClose = null
    primaryAction = null
  }

  companion object {
    /**
     * Menus open in this process right now. Process-wide, because a mount dropped mid-menu
     * cannot report its own leak; other mounted controls share it, so tests read its change.
     */
    val liveMenus = AtomicInteger(0)
  }
}

/**
 * The Menu's Compose UI and its state, shared by the React Native and NitroUI hosts.
 */
internal class MenuUi(val model: MenuModel) {

  /** The one entry point for a row press, real or from the test hook. */
  fun choose(id: String) {
    model.applyPick(id)
  }

  @Composable
  fun Content() {
    val entries = model.entries
    val expanded = model.expanded
    val enabled = model.enabled
    // The view that owns this composition: the control's own, or the `<Host>`'s when it
    // is hosted. The popup's geometry is read relative to it.
    val compositionView = LocalView.current
    val screenPoint = remember(compositionView) { IntArray(2) }
    val placedView = remember(compositionView) { placedViewOf(compositionView) }
    DisposableEffect(placedView) {
      val listener =
        View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
          compositionView.getLocationOnScreen(screenPoint)
          model.noteCompositionOrigin(screenPoint[0], screenPoint[1])
          model.refreshMenuFrame(screenPoint)
        }
      compositionView.getLocationOnScreen(screenPoint)
      model.noteCompositionOrigin(screenPoint[0], screenPoint[1])
      placedView.addOnLayoutChangeListener(listener)
      onDispose { placedView.removeOnLayoutChangeListener(listener) }
    }
    val anchorModifier =
      Modifier.onGloballyPositioned { coordinates ->
        // A layout callback, so it costs no recomposition and writes no observed state.
        val box = coordinates.boundsInRoot()
        model.noteAnchorBox(box.left, box.top, box.right, box.bottom)
      }
    val popup: @Composable () -> Unit = {
      // `expanded && enabled`, so a disabled trigger never composes a list, even for one frame.
      NitroUiMenuPopup(
        expanded = expanded && enabled,
        onDismissRequest = {
          // Everything that closes a popup without a choice: outside tap, the
          // system back gesture, the composition going away.
          model.setOpen(false)
        },
        witness = model,
      ) {
        MenuGroups(
          entries = entries,
          menuTitle = null,
          enabled = enabled,
          icons = model.rowIcons,
          onPick = { id -> choose(id) },
          onRowsComposed = model::noteMenuRows,
        )
      }
    }
    if (model.hasPrimaryAction) {
      // Material 3 Expressive's split button: the leading half runs `primaryAction`, the
      // trailing half opens the list.
      MenuSplitButton(model = model, popup = popup, modifier = anchorModifier)
    } else {
      PlainTrigger(model = model, popup = popup, modifier = anchorModifier)
    }
  }

  /** The single-button trigger of a Menu with no `primaryAction`. */
  @Composable
  private fun PlainTrigger(
    model: MenuModel,
    popup: @Composable () -> Unit,
    modifier: Modifier,
  ) {
    val enabled = model.enabled
    // The rows are in a window of their own, so the label belongs on the trigger.
    val spokenLabel = model.accessibilityLabel ?: model.title
    // The trigger and the popup share one `Box`: a Compose `Popup` is positioned against
    // the layout it is composed in, which anchors the list to the button.
    Box {
      val triggerModifier =
        modifier
          // One accessibility node: without the clear, the Material button's own node is a
          // second, nameless focus stop. The clear also drops its click action, so it is
          // restated here; pointer input is untouched.
          .clearAndSetSemantics {
            contentDescription = spokenLabel
            this[SemanticsProperties.Text] = listOf(AnnotatedString(model.title))
            stateDescription = if (model.expanded) "expanded" else "collapsed"
            role = Role.DropdownList
            if (enabled) {
              onClick {
                model.setOpen(true)
                true
              }
            } else {
              disabled()
            }
          }
      NitroUiM3Button(
        title = model.title,
        variant = model.variant,
        scale = model.scale,
        enabled = enabled,
        tint = model.tintColor,
        icon = model.androidIconContent,
        modifier = triggerModifier,
        onClick = { model.setOpen(true) },
      )
      popup()
    }
  }
}

@Composable
internal fun MenuContent(ui: MenuUi) {
  ui.Content()
}
