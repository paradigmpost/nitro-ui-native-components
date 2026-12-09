package com.margelo.nitro.picker

import android.content.Context
import android.content.res.Configuration
import android.view.View
import android.widget.FrameLayout
import com.margelo.nitro.renderer.LayoutNode
import kotlin.math.ceil

/** How the picker decides its size: its own (menu, radio), or the offered width (wheel). */
internal enum class PickerSizing {
  INTRINSIC,
  FILL_WIDTH,
}

/**
 * The Picker's NitroUI view: hosts the current variant's Android views, measures them for
 * NitroUI's layout, and applies picks. NitroUI sets this view's frame; the content fills it.
 */
internal class PickerHostView(context: Context) : FrameLayout(context) {
  val model = PickerModel()

  var sizing = PickerSizing.INTRINSIC

  /** Marks the layout node dirty. Set by the owning view once its node exists. */
  var markLayoutDirty: () -> Unit = {}

  /** Asks JS for another commit, which runs layout again. Set from the view's JS callback. */
  var onSizeChange: (() -> Unit)? = null

  private var themed: Context = pickerThemedContext(context)
  private var night = nightMode(context.resources.configuration)
  private var content: PickerContent? = null

  private var lastOfferedWidth = 0f
  private var lastOfferedMode = 0
  private var lastWidthDp = 0f
  private var lastHeightDp = 0f
  private var sizeCheckPending = false

  private val screenPoint = IntArray(2)
  private var screenLeft = Int.MIN_VALUE
  private var screenTop = Int.MIN_VALUE

  init {
    // A popup positions itself once; close it when the field moves rather than leave it
    // pointing where the field was.
    addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
      getLocationOnScreen(screenPoint)
      val moved = screenLeft != Int.MIN_VALUE && (screenPoint[0] != screenLeft || screenPoint[1] != screenTop)
      screenLeft = screenPoint[0]
      screenTop = screenPoint[1]
      if (moved) content?.dismiss()
    }
  }

  /** Builds the variant's views again, from the theme: for a new variant, tint or scheme. */
  fun rebuild() {
    content?.dismiss()
    removeAllViews()
    val next = PickerContent.create(themed, model, ::choose)
    content = next
    addView(next.view, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    next.update(model)
  }

  /** Shows the model in the current views. */
  fun update() {
    content?.update(model) ?: rebuild()
  }

  fun dismiss() {
    content?.dismiss()
  }

  /**
   * The one entry point for a pick: a row press, or the wheel coming to rest. The views show the
   * model afterwards either way, so a refused pick puts them back on the model's row. A pick
   * shows another title, so possibly another size, with no commit to follow (uncontrolled).
   */
  private fun choose(index: Int) {
    model.applyUserSelection(index)
    content?.update(model)
    noteSizeMayHaveChanged()
  }

  /** NitroUI's measure callback: widths and heights in dp, modes 0 undefined, 1 exactly, 2 at most. */
  val measure =
    LayoutNode.Measure { width, widthMode, height, heightMode ->
      lastOfferedWidth = width
      lastOfferedMode = widthMode
      measureContent(width, widthMode)
      pack(clamp(lastWidthDp, width, widthMode), clamp(lastHeightDp, height, heightMode))
    }

  private fun measureContent(width: Float, widthMode: Int) {
    val view = content?.view
    if (view == null) {
      lastWidthDp = 0f
      lastHeightDp = 0f
      return
    }
    val density = resources.displayMetrics.density
    val widthSpec =
      if (sizing == PickerSizing.FILL_WIDTH && widthMode != 0) {
        MeasureSpec.makeMeasureSpec(ceil(width * density).toInt(), MeasureSpec.EXACTLY)
      } else {
        MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
      }
    view.measure(widthSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
    lastWidthDp = view.measuredWidth / density
    lastHeightDp = view.measuredHeight / density
  }

  /**
   * The size may have changed outside NitroUI's layout (a pick, a view that asked for a new
   * layout). Measure again after the current pass with the last constraints, and if the answer
   * moved, mark the node dirty and ask JS for a commit. A size that holds asks for nothing.
   */
  fun noteSizeMayHaveChanged() {
    if (sizeCheckPending || !isAttachedToWindow) return
    sizeCheckPending = true
    post {
      sizeCheckPending = false
      val before = Pair(lastWidthDp, lastHeightDp)
      measureContent(lastOfferedWidth, lastOfferedMode)
      if (Pair(lastWidthDp, lastHeightDp) != before) {
        markLayoutDirty()
        onSizeChange?.invoke()
      }
    }
  }

  /**
   * A child asks for a layout when it may be another size. Nothing else would tell NitroUI's
   * layout, so check. `FrameLayout`'s constructor calls this before this class's fields exist;
   * it isn't attached then.
   */
  override fun requestLayout() {
    super.requestLayout()
    if (isAttachedToWindow) noteSizeMayHaveChanged()
  }

  override fun onAttachedToWindow() {
    super.onAttachedToWindow()
    noteSizeMayHaveChanged()
  }

  /** The views took their colours from the theme when built: a day/night switch rebuilds them. */
  override fun onConfigurationChanged(newConfig: Configuration) {
    super.onConfigurationChanged(newConfig)
    val nextNight = nightMode(newConfig)
    if (nextNight == night) return
    night = nextNight
    themed = pickerThemedContext(context)
    if (content != null) {
      rebuild()
      noteSizeMayHaveChanged()
    }
  }

  // NitroUI measures this view with its frame, exactly; the content fills it.
  override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
    val width = MeasureSpec.getSize(widthMeasureSpec)
    val height = MeasureSpec.getSize(heightMeasureSpec)
    content?.view?.measure(
      MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
      MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY),
    )
    setMeasuredDimension(width, height)
  }

  override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
    content?.view?.layout(0, 0, right - left, bottom - top)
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
