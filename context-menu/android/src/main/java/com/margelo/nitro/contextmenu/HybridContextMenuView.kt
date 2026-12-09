package com.margelo.nitro.contextmenu

import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.margelo.nitro.core.Callback
import com.margelo.nitro.renderer.AndroidHost
import com.margelo.nitro.renderer.NativeView
import com.margelo.nitro.renderer.NitroViewGroup
import com.margelo.nitro.renderer.ViewOperations
import com.margelo.nitro.renderer.ViewState
import kotlin.math.hypot

/**
 * The container: a [NitroViewGroup], so NitroUI lays the children out in it as usual, that opens
 * the menu on a long press at the finger. The popup anchors to [anchor], an extra child with no
 * size that [ContextMenuPopup] moves to the press point; the menu draws in a window of its own.
 */
internal class NitroContextMenuViewGroup(
  context: Context,
  private val model: ContextMenuModel,
) : NitroViewGroup(context) {
  private val anchor = View(context)
  private val longPressTimeout = ViewConfiguration.getLongPressTimeout().toLong()
  private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
  private var pending = false
  private var tookOver = false
  private var downX = 0f
  private var downY = 0f
  private var downTime = -1L
  private val fire = Runnable { onLongPressTimeout() }

  init {
    // The rows are in the popup's own window; the anchor adds no node of its own.
    anchor.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    // NitroViewGroup measures and places each child from the ViewState in its tag. This one is
    // not in NitroUI's tree: its state is never bound and keeps a 0 x 0 frame at the origin.
    anchor.tag = ViewState(anchor)
    addView(anchor)
    model.presenter = ContextMenuPopup(anchor, model)
    // Reached through accessibility only: the touch path below opens the menu itself.
    setOnLongClickListener {
      if (!model.canOpen) return@setOnLongClickListener false
      model.openAt(width / 2, height / 2)
      true
    }
  }

  override fun dispatchTouchEvent(event: MotionEvent): Boolean {
    when (event.actionMasked) {
      MotionEvent.ACTION_DOWN -> {
        tookOver = false
        if (model.canOpen) {
          // The deepest ContextMenu on the path claims the press last, and only it opens.
          ContextMenuGestureSlot.claim(event.downTime, this)
          pending = true
          downX = event.x
          downY = event.y
          downTime = event.downTime
          postDelayed(fire, longPressTimeout)
        }
      }
      MotionEvent.ACTION_MOVE ->
        if (pending && hypot(event.x - downX, event.y - downY) > touchSlop) disarm()
      MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> disarm()
    }
    if (tookOver) {
      // The menu has the gesture: the children were cancelled when it opened.
      if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
        tookOver = false
      }
      return true
    }
    val handled = super.dispatchTouchEvent(event)
    // Keep the stream while a long press may still open the menu, or the lift would never arrive.
    return handled || (event.actionMasked == MotionEvent.ACTION_DOWN && pending)
  }

  private fun disarm() {
    if (!pending) return
    pending = false
    removeCallbacks(fire)
    ContextMenuGestureSlot.release(this)
  }

  private fun onLongPressTimeout() {
    if (!pending) return
    pending = false
    val owns = ContextMenuGestureSlot.owns(downTime, this)
    ContextMenuGestureSlot.release(this)
    if (!owns || !model.canOpen || !isAttachedToWindow) return
    tookOver = true
    // The press under the finger must not complete as a tap.
    val now = SystemClock.uptimeMillis()
    val cancel = MotionEvent.obtain(downTime, now, MotionEvent.ACTION_CANCEL, downX, downY, 0)
    super.dispatchTouchEvent(cancel)
    cancel.recycle()
    performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
    model.openAt(downX.toInt(), downY.toInt())
  }

  override fun onDetachedFromWindow() {
    disarm()
    // A menu taken off screen closes, and reports it.
    model.setOpen(false)
    super.onDetachedFromWindow()
  }
}

/** The ContextMenu in NitroUI: a Material 3 popup menu around NitroUI children. */
class HybridContextMenuView private constructor(
  private val model: ContextMenuModel,
  private val group: NitroContextMenuViewGroup,
  override val nativeState: ViewState,
) : HybridContextMenuViewSpec(), NativeView, ViewOperations by nativeState {
  init {
    nativeState.bind(this)
  }

  private val iconArtwork = NitroUiAppIconArtwork(AndroidHost.context)

  /** Set when what the open menu shows changed; `afterUpdate()` redraws it once. */
  private var menuDirty = false

  private var rawRows: Array<NativeMenuRow> = emptyArray()
  override var rows: Array<NativeMenuRow>
    get() = rawRows
    set(next) {
      if (next.contentEquals(rawRows)) return
      rawRows = next
      model.rows =
        next.map { row ->
          MenuRowData(
            id = row.id,
            kind = row.kind,
            title = row.title,
            parentId = row.parentId,
            disabled = row.disabled,
            destructive = row.destructive,
            systemImage = row.systemImage,
            androidIcon = row.androidIcon,
            subtitle = row.subtitle,
            checked = row.checked,
          )
        }
      model.entries = parseMenuRows(model.rows)
      menuDirty = true
    }

  override var title: String?
    get() = model.title
    set(next) {
      if (next == model.title) return
      model.title = next
      menuDirty = true
    }

  override var disabled: Boolean
    get() = !model.enabled
    set(next) {
      if (next == !model.enabled) return
      model.enabled = !next
      menuDirty = true
    }

  /** iOS only; stored for the getter. */
  override var previewCornerRadius: Double? = null

  override var onSelect: Callback<(id: String) -> Unit>? = null
    set(next) {
      field = next
      model.onSelect = next?.asFunction()
    }

  override var onOpen: Callback<() -> Unit>? = null
    set(next) {
      field = next
      model.onOpen = next?.asFunction()
    }

  override var onClose: Callback<() -> Unit>? = null
    set(next) {
      field = next
      model.onClose = next?.asFunction()
    }

  override fun afterUpdate() {
    nativeState.afterUpdate()
    model.resolveRowIcons(iconArtwork)
    if (model.expanded) {
      // A disabled or empty menu keeps nothing open.
      if (!model.canOpen) {
        model.setOpen(false)
      } else if (menuDirty) {
        model.presenter?.refresh()
      }
    }
    menuDirty = false
  }

  companion object : HybridContextMenuViewSpec.Companion {
    override fun constructor(): HybridContextMenuView {
      val model = ContextMenuModel()
      val group = NitroContextMenuViewGroup(AndroidHost.context, model)
      return HybridContextMenuView(model, group, ViewState(group))
    }
  }
}
