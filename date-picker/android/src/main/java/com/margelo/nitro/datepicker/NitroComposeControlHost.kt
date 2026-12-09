package com.margelo.nitro.datepicker

import android.content.Context
import android.view.View
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.margelo.nitro.datepicker.core.NitroUiModel
import com.margelo.nitro.datepicker.core.NitroUiTheme
import com.margelo.nitro.renderer.LayoutNode
import kotlin.math.ceil

/** How a control decides its size; see the iOS `NitroControlSizing`. */
enum class NitroControlSizing {
  INTRINSIC,
  FILL_WIDTH,
}

/**
 * Hosts one component's Compose content inside a NitroUI view, and measures it for NitroUI's
 * layout. The model and content are shared with react-native-nitro-ui (`shared/android`).
 *
 * A `ComposeView` has no composition until it is attached to a window, so a measure before then
 * cannot know the size. It answers with the last size it knew, and once attached it measures
 * again and, if the size moved, asks for a new layout through [onSizeChange].
 */
class NitroComposeControlHost<M : NitroUiModel>(
  context: Context,
  val model: M,
  content: @Composable (M) -> Unit,
) : FrameLayout(context) {
  var sizing = NitroControlSizing.INTRINSIC

  /** Marks the layout node dirty. Set by the owning view once its node exists. */
  var markLayoutDirty: () -> Unit = {}

  /** Asks JS for another commit, which runs layout again. Set from the view's JS callback. */
  var onSizeChange: (() -> Unit)? = null

  /** Called when the host enters or leaves a window, for content that animates only on screen. */
  var onWindowChange: ((Boolean) -> Unit)? = null

  private val composeView = ComposeView(context)
  private var lastWidthDp = 0f
  private var lastHeightDp = 0f
  private var measuredBeforeWindow = false
  private var lastOfferedWidth = 0f
  private var lastOfferedMode = 0
  private var sizeCheckPending = false

  init {
    composeView.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
    composeView.setContent { NitroUiTheme { content(model) } }
    addView(composeView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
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
    if (!composeView.isAttachedToWindow) {
      measuredBeforeWindow = true
      return Pair(clamp(lastWidthDp, width, widthMode), clamp(lastHeightDp, height, heightMode))
    }
    val density = resources.displayMetrics.density
    val widthSpec =
      if (sizing == NitroControlSizing.FILL_WIDTH && widthMode != 0) {
        View.MeasureSpec.makeMeasureSpec(ceil(width * density).toInt(), View.MeasureSpec.EXACTLY)
      } else {
        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
      }
    val heightSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
    composeView.measure(widthSpec, heightSpec)
    lastWidthDp = composeView.measuredWidth / density
    lastHeightDp = composeView.measuredHeight / density
    return Pair(clamp(lastWidthDp, width, widthMode), clamp(lastHeightDp, height, heightMode))
  }

  /**
   * Called after a prop batch. Compose applies the new state at its next frame, so a size the batch
   * changed is only measurable after that frame: check then, and ask for a new layout if it moved.
   */
  fun noteSizeMayHaveChanged() {
    if (sizeCheckPending || !composeView.isAttachedToWindow) return
    sizeCheckPending = true
    postOnAnimation {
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
  }

  /**
   * Compose asks for a layout when its content may be another size, as a multiline field's is while
   * it is typed in. Nothing else would tell NitroUI's layout, so check the size after the frame.
   * `FrameLayout`'s constructor calls this before this class's fields exist; it isn't attached then.
   */
  override fun requestLayout() {
    super.requestLayout()
    if (isAttachedToWindow) noteSizeMayHaveChanged()
  }

  override fun onDetachedFromWindow() {
    onWindowChange?.invoke(false)
    super.onDetachedFromWindow()
  }

  override fun onAttachedToWindow() {
    super.onAttachedToWindow()
    onWindowChange?.invoke(true)
    if (!measuredBeforeWindow) return
    measuredBeforeWindow = false
    // The composition exists from here; measure on the next frame, when it has content.
    post {
      val before = Pair(lastWidthDp, lastHeightDp)
      measureContent(lastOfferedWidth, lastOfferedMode, 0f, 0)
      if (Pair(lastWidthDp, lastHeightDp) != before) {
        markLayoutDirty()
        onSizeChange?.invoke()
      }
    }
  }

  // A `ComposeView` throws when it is measured before it has a window ("Cannot locate
  // windowRecomposer"), and Android measures this view before NitroUI attaches it. NitroUI's layout
  // decides this view's size anyway, so the Android pass only needs the frame.
  override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
    if (!composeView.isAttachedToWindow) {
      setMeasuredDimension(
        View.MeasureSpec.getSize(widthMeasureSpec),
        View.MeasureSpec.getSize(heightMeasureSpec),
      )
      return
    }
    super.onMeasure(widthMeasureSpec, heightMeasureSpec)
  }

  override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
    // NitroUI sets this view's frame; the content fills it.
    if (!composeView.isAttachedToWindow) return
    val width = right - left
    val height = bottom - top
    composeView.measure(
      View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
      View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
    )
    composeView.layout(0, 0, width, height)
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
