package com.margelo.nitro.nativecontrols

import android.content.Context
import android.view.View
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.margelo.nitro.nitroui.core.NitroUiModel
import com.margelo.nitro.nitroui.core.NitroUiTheme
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

  private val composeView = ComposeView(context)
  private var lastWidthDp = 0f
  private var lastHeightDp = 0f
  private var measuredBeforeWindow = false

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

  override fun onAttachedToWindow() {
    super.onAttachedToWindow()
    if (!measuredBeforeWindow) return
    measuredBeforeWindow = false
    // The composition exists from here; measure on the next frame, when it has content.
    post {
      val before = Pair(lastWidthDp, lastHeightDp)
      measureContent(0f, 0, 0f, 0)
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
