package com.margelo.nitro.segmentedcontrol

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.os.Build
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.graphics.ColorUtils
import androidx.core.widget.TextViewCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.color.MaterialColors
import com.google.android.material.shape.AbsoluteCornerSize
import com.google.android.material.shape.RelativeCornerSize
import com.google.android.material.shape.ShapeAppearanceModel
import com.google.android.material.shape.StateListCornerSize
import com.margelo.nitro.renderer.LayoutNode
import com.google.android.material.R as MaterialR

/**
 * The SegmentedControl's Android view: Material 3's single-choice connected button group (a
 * `MaterialButtonToggleGroup` of outlined `MaterialButton`s) inside a NitroUI view, measured for
 * NitroUI's layout.
 *
 * The row is as wide as its labels. A row that does not fit the frame NitroUI gives it shares the
 * width out equally, but a segment never grows past its label, so no label is truncated that fits.
 */
internal class SegmentedControlHost(context: Context) : FrameLayout(context) {
  val model = SegmentedControlModel()

  /** Marks the layout node dirty. Set by the owning view once its node exists. */
  var markLayoutDirty: () -> Unit = {}

  /** Asks JS for another commit, which runs layout again. Set from the view's JS callback. */
  var onSizeChange: (() -> Unit)? = null

  private var themed = themedContext(context)
  private val density = resources.displayMetrics.density
  private val segmentHeight = px(MIN_TOUCH_TARGET_DP)
  private val group = MaterialButtonToggleGroup(themed)
  private var colors = SegmentColors.resolve(themed)

  /** Set while props are applied, so a programmatic check is not reported as the user's. */
  private var applying = false
  private var lastUiMode = resources.configuration.uiMode
  private var lastWidthDp = 0f
  private var lastHeightDp = 0f
  private var lastOfferedWidth = 0f
  private var lastOfferedMode = 0

  init {
    group.setSingleSelection(true)
    // A tap on the selected segment changes nothing and reports nothing.
    group.setSelectionRequired(true)
    group.orientation = LinearLayout.HORIZONTAL
    configureConnected(themed)
    group.addOnButtonCheckedListener { _, checkedId, isChecked ->
      if (applying || !isChecked) return@addOnButtonCheckedListener
      val index = indexOfButton(checkedId)
      if (index < 0 || index == model.displayed) return@addOnButtonCheckedListener
      // Optimistic: the group has already painted the new segment before React sees the event.
      val eventCount = model.state.user(index.toDouble())
      model.displayed = index
      model.onChange?.invoke(index.toDouble(), eventCount.toDouble())
    }
    addView(group, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
  }

  // MARK: - Props

  private var renderedOptions = emptyArray<String>()
  private var renderedTint: Int? = null
  private var hasRendered = false

  /** Applies the model to the views. Called after each prop batch. */
  fun render() {
    applying = true
    try {
      val options = model.options
      if (options.size != renderedOptions.size) {
        rebuildButtons(options)
      } else if (!options.contentEquals(renderedOptions)) {
        options.forEachIndexed { index, text -> buttonAt(index)?.text = text }
      }
      renderedOptions = options.copyOf()
      if (model.tintColor != renderedTint || !hasRendered) {
        renderedTint = model.tintColor
        for (index in 0 until group.childCount) buttonAt(index)?.let(::applyColors)
      }
      if (group.isEnabled != model.enabled) group.isEnabled = model.enabled
      group.contentDescription = model.accessibilityLabel
      buttonAt(model.displayed)?.let { button ->
        if (group.checkedButtonId != button.id) group.check(button.id)
      }
      if (!hasRendered) {
        hasRendered = true
        // The first state must not animate in.
        group.jumpDrawablesToCurrentState()
      }
    } finally {
      applying = false
    }
  }

  private fun rebuildButtons(options: Array<String>) {
    group.removeAllViews()
    for (text in options) {
      group.addView(makeButton(text), LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, segmentHeight))
    }
  }

  private fun makeButton(text: String): MaterialButton {
    val button = MaterialButton(themed, null, MaterialR.attr.materialButtonOutlinedStyle)
    button.id = View.generateViewId()
    button.text = text
    button.isAllCaps = false
    button.maxLines = 1
    button.isSingleLine = true
    button.ellipsize = TextUtils.TruncateAt.END
    button.gravity = Gravity.CENTER
    resolveResource(themed, MaterialR.attr.textAppearanceLabelLarge)?.let {
      TextViewCompat.setTextAppearance(button, it)
    }
    // The container fills the 48 dp touch target, as the Compose segment's did.
    button.insetTop = 0
    button.insetBottom = 0
    button.minHeight = segmentHeight
    button.minimumHeight = segmentHeight
    button.minWidth = 0
    button.minimumWidth = 0
    val horizontal = px(SEGMENT_HORIZONTAL_PADDING_DP)
    button.setPadding(horizontal, 0, horizontal, 0)
    button.strokeWidth = px(BORDER_WIDTH_DP)
    // The resting shape: fully round. The group replaces the inner corners with its connected
    // (and, pressed or checked, morphing) inner corner size; a lone segment keeps the round shape.
    button.shapeAppearanceModel = ShapeAppearanceModel.builder().setAllCornerSizes(RelativeCornerSize(0.5f)).build()
    applyColors(button)
    return button
  }

  /** `tintColor` replaces the selected segment's container and border; everything else is the theme's. */
  private fun applyColors(button: MaterialButton) {
    val tint = model.tintColor
    val activeContainer = tint ?: colors.activeContainer
    val activeBorder = tint ?: colors.border
    button.backgroundTintList = checkedList(activeContainer, colors.inactiveContainer)
    button.setTextColor(checkedList(colors.activeContent, colors.inactiveContent))
    button.strokeColor = checkedList(activeBorder, colors.border)
    button.rippleColor =
      ColorStateList(
        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
        intArrayOf(
          ColorUtils.setAlphaComponent(colors.activeContent, RIPPLE_ALPHA),
          ColorUtils.setAlphaComponent(colors.inactiveContent, RIPPLE_ALPHA),
        ),
      )
  }

  private fun configureConnected(context: Context) {
    val attributes =
      context.obtainStyledAttributes(
        null,
        MaterialR.styleable.MaterialButtonGroup,
        0,
        MaterialR.style.Widget_Material3Expressive_MaterialButtonGroup_Connected,
      )
    try {
      group.spacing = attributes.getDimensionPixelSize(MaterialR.styleable.MaterialButtonGroup_android_spacing, px(CONNECTED_SPACING_DP))
      group.innerCornerSizeStateList =
        StateListCornerSize.create(
          context,
          attributes,
          MaterialR.styleable.MaterialButtonGroup_innerCornerSize,
          AbsoluteCornerSize(px(INNER_CORNER_DP).toFloat()),
        )
    } finally {
      attributes.recycle()
    }
  }

  private fun buttonAt(index: Int): MaterialButton? = group.getChildAt(index) as? MaterialButton

  private fun indexOfButton(id: Int): Int {
    for (index in 0 until group.childCount) if (group.getChildAt(index).id == id) return index
    return -1
  }

  // MARK: - Theme

  /** A light/dark switch that does not recreate the activity: colour the segments again. */
  override fun onConfigurationChanged(newConfig: Configuration) {
    super.onConfigurationChanged(newConfig)
    val uiMode = newConfig.uiMode
    if (uiMode != lastUiMode) {
      lastUiMode = uiMode
      themed = themedContext(context)
      colors = SegmentColors.resolve(themed)
      for (index in 0 until group.childCount) buttonAt(index)?.let(::applyColors)
    }
    // A font scale change resizes the labels without a React commit.
    recheckSize()
  }

  // MARK: - Measuring

  /** NitroUI's measure callback: widths and heights in dp, modes 0 undefined, 1 exactly, 2 at most. */
  val measure =
    LayoutNode.Measure { width, widthMode, height, heightMode ->
      lastOfferedWidth = width
      lastOfferedMode = widthMode
      val (naturalWidth, naturalHeight) = measureNatural()
      lastWidthDp = naturalWidth / density
      lastHeightDp = naturalHeight / density
      pack(clamp(lastWidthDp, width, widthMode), clamp(lastHeightDp, height, heightMode))
    }

  /** A prop batch changed the labels; the commit carrying it runs layout, which measures again. */
  fun noteSizeMayHaveChanged() {
    markLayoutDirty()
  }

  private fun recheckSize() {
    post {
      val before = Pair(lastWidthDp, lastHeightDp)
      val (naturalWidth, naturalHeight) = measureNatural()
      lastWidthDp = naturalWidth / density
      lastHeightDp = naturalHeight / density
      if (Pair(lastWidthDp, lastHeightDp) != before) {
        markLayoutDirty()
        onSizeChange?.invoke()
      }
    }
  }

  /** Each segment at its label's width, the connected gaps between them; in pixels. */
  private fun measureNatural(): Pair<Int, Int> {
    val count = group.childCount
    if (count == 0) return Pair(0, 0)
    val unspecified = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
    val exactHeight = MeasureSpec.makeMeasureSpec(segmentHeight, MeasureSpec.EXACTLY)
    var width = group.spacing * (count - 1)
    for (index in 0 until count) {
      val child = group.getChildAt(index)
      child.measure(unspecified, exactHeight)
      width += child.measuredWidth
    }
    return Pair(width, segmentHeight)
  }

  // NitroUI's layout decides this view's size, so the Android pass only needs the frame.
  override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
    setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.getSize(heightMeasureSpec))
  }

  override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
    val width = right - left
    val height = bottom - top
    fitSegments(width)
    group.measure(
      MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
      MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY),
    )
    // The row starts at the leading edge, as the Compose row placed its items.
    val rowWidth = minOf(group.measuredWidth, width)
    val x = if (layoutDirection == View.LAYOUT_DIRECTION_RTL) width - rowWidth else 0
    group.layout(x, 0, x + rowWidth, height)
  }

  /**
   * Gives each segment its label's width, or, when the labels do not fit in [width], an equal share
   * of it, never more than the label needs.
   */
  private fun fitSegments(width: Int) {
    val count = group.childCount
    if (count == 0) return
    val (natural, _) = measureNatural()
    val gaps = group.spacing * (count - 1)
    val share = if (natural > width) ((width - gaps) / count).coerceAtLeast(0) else -1
    var used = 0
    for (index in 0 until count) {
      val child = group.getChildAt(index)
      val trailing = if (index < count - 1) group.spacing else 0
      val room = (width - used - trailing).coerceAtLeast(0)
      val wanted =
        if (share < 0) {
          ViewGroup.LayoutParams.WRAP_CONTENT
        } else {
          minOf(child.measuredWidth, share, room)
        }
      val params = child.layoutParams
      if (params.width != wanted) {
        params.width = wanted
        child.layoutParams = params
      }
      used += (if (wanted >= 0) wanted else child.measuredWidth) + group.spacing
    }
  }

  private fun px(dp: Int): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp.toFloat(), resources.displayMetrics).toInt()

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

  private companion object {
    /** Material 3's minimum interactive size; the segments are this tall, as Compose's were. */
    const val MIN_TOUCH_TARGET_DP = 48

    /** Material 3 Expressive's small button leading and trailing space. */
    const val SEGMENT_HORIZONTAL_PADDING_DP = 16
    const val BORDER_WIDTH_DP = 1
    const val CONNECTED_SPACING_DP = 2
    const val INNER_CORNER_DP = 8
    const val RIPPLE_ALPHA = (0.10f * 255).toInt()

    /** Material 3 over dynamic colour (Android 12+) or the baseline scheme, light or dark with the configuration. */
    fun themedContext(base: Context): Context {
      val theme =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          MaterialR.style.Theme_Material3_DynamicColors_DayNight
        } else {
          MaterialR.style.Theme_Material3_DayNight
        }
      return ContextThemeWrapper(base, theme)
    }

    fun resolveResource(context: Context, attr: Int): Int? {
      val value = TypedValue()
      return if (context.theme.resolveAttribute(attr, value, true) && value.resourceId != 0) value.resourceId else null
    }

    fun checkedList(checked: Int, unchecked: Int): ColorStateList =
      ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(checked, unchecked))
  }
}

/**
 * Material 3's segmented button colours (`SegmentedButtonDefaults.colors()`), from the theme. As in
 * the Compose version, a disabled control keeps them: it only stops answering taps.
 */
private class SegmentColors(
  val activeContainer: Int,
  val activeContent: Int,
  val inactiveContainer: Int,
  val inactiveContent: Int,
  val border: Int,
) {
  companion object {
    fun resolve(context: Context) =
      SegmentColors(
        activeContainer = MaterialColors.getColor(context, MaterialR.attr.colorSecondaryContainer, 0),
        activeContent = MaterialColors.getColor(context, MaterialR.attr.colorOnSecondaryContainer, 0),
        inactiveContainer = MaterialColors.getColor(context, MaterialR.attr.colorSurface, 0),
        inactiveContent = MaterialColors.getColor(context, MaterialR.attr.colorOnSurface, 0),
        border = MaterialColors.getColor(context, MaterialR.attr.colorOutline, 0),
      )
  }
}
