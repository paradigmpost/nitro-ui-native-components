package com.margelo.nitro.datepicker

import android.content.Context
import android.view.View
import android.widget.FrameLayout
import com.margelo.nitro.renderer.LayoutNode
import kotlin.math.ceil

/** How a control decides its size; see the iOS `NitroControlSizing`. */
enum class NitroControlSizing {
  /** The content's own size, unbounded. */
  INTRINSIC,

  /** The width layout offers, and the height the content needs at that width. */
  FILL_WIDTH,
}

/**
 * Hosts one control's Android view inside a NitroUI view, and measures it for NitroUI's layout.
 *
 * The host, not the control, is the NitroUI view: NitroUI draws its background and border on the
 * view it owns, which would replace a widget's own background.
 */
class NitroViewControlHost(context: Context) : FrameLayout(context) {
  var sizing = NitroControlSizing.INTRINSIC

  /** Marks the layout node dirty. Set by the owning view once its node exists. */
  var markLayoutDirty: () -> Unit = {}

  /** Asks JS for another commit, which runs layout again. Set from the view's JS callback. */
  var onSizeChange: (() -> Unit)? = null

  /** Called when the host enters (`true`) or leaves (`false`) a window. */
  var onWindowChange: ((Boolean) -> Unit)? = null

  private var content: View? = null
  private var lastWidthDp = 0f
  private var lastHeightDp = 0f
  private var lastOfferedWidth = 0f
  private var lastOfferedMode = 0
  private var sizeCheckPending = false

  /** Replaces the hosted control. The size it implies is measured at the next layout. */
  fun setContent(view: View) {
    if (view === content) return
    content?.let { removeView(it) }
    content = view
    addView(view, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
    markLayoutDirty()
  }

  /** NitroUI's measure callback: widths and heights in dp, modes 0 undefined, 1 exactly, 2 at most. */
  val measure =
    LayoutNode.Measure { width, widthMode, height, heightMode ->
      val size = measureContent(width, widthMode, height, heightMode)
      pack(size.first, size.second)
    }

  private fun measureContent(width: Float, widthMode: Int, height: Float, heightMode: Int): Pair<Float, Float> {
    lastOfferedWidth = width
    lastOfferedMode = widthMode
    val view = content ?: return Pair(clamp(0f, width, widthMode), clamp(0f, height, heightMode))
    val density = resources.displayMetrics.density
    val widthSpec =
      if (sizing == NitroControlSizing.FILL_WIDTH && widthMode != 0) {
        View.MeasureSpec.makeMeasureSpec(ceil(width * density).toInt(), View.MeasureSpec.EXACTLY)
      } else {
        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
      }
    val heightSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
    view.measure(widthSpec, heightSpec)
    lastWidthDp = view.measuredWidth / density
    lastHeightDp = view.measuredHeight / density
    return Pair(clamp(lastWidthDp, width, widthMode), clamp(lastHeightDp, height, heightMode))
  }

  /**
   * A prop batch may have changed the control's size. Views measure synchronously, and the commit
   * that carries the batch runs layout, so marking the node dirty is enough.
   */
  fun noteSizeMayHaveChanged() {
    markLayoutDirty()
  }

  /**
   * A control asks for a layout when its content may be another size (a configuration change, a
   * widget switching views). Nothing else would tell NitroUI's layout, so measure again after the
   * frame and ask for a layout if the size moved. `FrameLayout`'s constructor calls this before
   * this class's fields exist; it isn't attached then.
   */
  override fun requestLayout() {
    super.requestLayout()
    if (isAttachedToWindow) scheduleSizeCheck()
  }

  private fun scheduleSizeCheck() {
    if (sizeCheckPending) return
    sizeCheckPending = true
    post {
      sizeCheckPending = false
      val before = Pair(lastWidthDp, lastHeightDp)
      measureContent(lastOfferedWidth, lastOfferedMode, 0f, 0)
      if (Pair(lastWidthDp, lastHeightDp) != before) {
        markLayoutDirty()
        onSizeChange?.invoke()
      }
    }
  }

  override fun onAttachedToWindow() {
    super.onAttachedToWindow()
    onWindowChange?.invoke(true)
  }

  override fun onDetachedFromWindow() {
    onWindowChange?.invoke(false)
    super.onDetachedFromWindow()
  }

  override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
    // NitroUI sets this view's frame; the content fills it.
    val view = content ?: return
    val width = right - left
    val height = bottom - top
    view.measure(
      View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
      View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
    )
    view.layout(0, 0, width, height)
  }

  private fun clamp(value: Float, limit: Float, mode: Int): Float =
    when (mode) {
      1 -> limit
      2 -> minOf(value, limit)
      else -> value
    }

  private fun pack(width: Float, height: Float): Long {
    val widthBits = width.toRawBits().toLong()
    val heightBits = height.toRawBits().toLong() and 0xffffffffL
    return (widthBits shl 32) or heightBits
  }
}
