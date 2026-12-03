package com.margelo.nitro.nativecontextmenu

import com.margelo.nitro.nativecontrols.NitroComposeControlHost
import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.margelo.nitro.core.Callback
import com.margelo.nitro.nitroui.ContextMenuContent
import com.margelo.nitro.nitroui.ContextMenuGestureSlot
import com.margelo.nitro.nitroui.ContextMenuModel
import com.margelo.nitro.nitroui.MenuRowData
import com.margelo.nitro.nitroui.NitroUiAppIconArtwork
import com.margelo.nitro.nitroui.core.NitroUiTheme
import com.margelo.nitro.nitroui.core.asFunction
import com.margelo.nitro.nitroui.parseMenuRows
import com.margelo.nitro.renderer.AndroidHost
import com.margelo.nitro.renderer.NativeView
import com.margelo.nitro.renderer.NitroViewGroup
import com.margelo.nitro.renderer.ViewOperations
import com.margelo.nitro.renderer.ViewState
import kotlin.math.hypot

/**
 * The container: a [NitroViewGroup], so NitroUI lays the children out in it as usual, that opens
 * the menu on a long press at the finger. The menu's compose host is an extra child at 0,0 with no
 * size: the popup anchors to the press point inside it and draws in a window of its own.
 */
internal class NitroContextMenuViewGroup(
  context: Context,
  private val model: ContextMenuModel,
) : NitroViewGroup(context) {
  private val composeView = ComposeView(context)
  private val composeHolder = WindowGuardLayout(context, composeView)
  private val longPressTimeout = ViewConfiguration.getLongPressTimeout().toLong()
  private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
  private var pending = false
  private var tookOver = false
  private var downX = 0f
  private var downY = 0f
  private var downTime = -1L
  private val fire = Runnable { onLongPressTimeout() }

  init {
    composeView.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
    composeView.setContent { NitroUiTheme { ContextMenuContent(model) } }
    // The rows are in the popup's own window; the host adds no node of its own.
    composeView.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    // NitroViewGroup measures and places each child from the ViewState in its tag. This one is
    // not in NitroUI's tree: its state is never bound and keeps a 0 x 0 frame at the origin.
    composeHolder.tag = ViewState(composeHolder)
    addView(composeHolder)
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

/**
 * Holds a `ComposeView` and skips measuring and laying it out until it has a window: a
 * `ComposeView` measured before then throws ("Cannot locate windowRecomposer"), and Android's
 * measure pass reaches it before NitroUI attaches the tree.
 */
internal class WindowGuardLayout(context: Context, private val content: View) : FrameLayout(context) {
  init {
    addView(content, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
  }

  override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
    if (!content.isAttachedToWindow) {
      setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.getSize(heightMeasureSpec))
      return
    }
    super.onMeasure(widthMeasureSpec, heightMeasureSpec)
  }

  override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
    if (!content.isAttachedToWindow) return
    super.onLayout(changed, left, top, right, bottom)
  }
}

/** The ContextMenu in NitroUI: react-native-nitro-ui's Material 3 context menu around NitroUI children. */
class HybridNativeContextMenu private constructor(
  private val model: ContextMenuModel,
  private val group: NitroContextMenuViewGroup,
  override val nativeState: ViewState,
) : HybridNativeContextMenuSpec(), NativeView, ViewOperations by nativeState {
  init {
    nativeState.bind(this)
  }

  private val iconArtwork = NitroUiAppIconArtwork(AndroidHost.context)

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
    }

  override var title: String?
    get() = model.title
    set(next) {
      model.title = next
    }

  override var disabled: Boolean
    get() = !model.enabled
    set(next) {
      model.enabled = !next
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
    // A disabled or empty menu keeps nothing open.
    if (model.expanded && !model.canOpen) model.setOpen(false)
  }

  companion object : HybridNativeContextMenuSpec.Companion {
    override fun constructor(): HybridNativeContextMenu {
      val model = ContextMenuModel()
      val group = NitroContextMenuViewGroup(AndroidHost.context, model)
      return HybridNativeContextMenu(model, group, ViewState(group))
    }
  }
}
