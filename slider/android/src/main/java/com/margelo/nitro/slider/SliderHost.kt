package com.margelo.nitro.slider

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.os.Bundle
import android.view.ContextThemeWrapper
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.SeekBar
import com.google.android.material.color.DynamicColors
import com.google.android.material.slider.LabelFormatter
import com.google.android.material.slider.Slider
import com.margelo.nitro.renderer.LayoutNode
import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToLong

/**
 * The Slider's native view: a Material Components `Slider` in a frame NitroUI lays out.
 *
 * The frame is the control's one accessibility node, as the Compose version's
 * `clearAndSetSemantics` made it: the Material slider's own virtual node is hidden, because
 * its adjust actions would step by a fraction of the range and report no start or end.
 */
internal class SliderHost(
  context: Context,
  val model: SliderModel,
) : FrameLayout(context) {
  /** Marks the layout node dirty. Set by the owning view once its node exists. */
  var markLayoutDirty: () -> Unit = {}

  /** Asks JS for another commit, which runs layout again. Set from the view's JS callback. */
  var onSizeChange: (() -> Unit)? = null

  private var slider: Slider
  private var defaultThumbTint: ColorStateList
  private var defaultActiveTrackTint: ColorStateList

  /** The tint the slider shows, so an unchanged prop does not rebuild colour lists. */
  private var appliedTint: Int? = null

  /** While true, the slider's change callbacks are this view's own writes, not the user's. */
  private var applying = false

  /** A touch sequence is in progress on this view. */
  private var touching = false

  private var nightMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
  private var lastMeasuredHeightPx = 0
  private var accessibilityEventPending = false

  init {
    importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    slider = makeSlider()
    defaultThumbTint = slider.thumbTintList
    defaultActiveTrackTint = slider.trackActiveTintList
    addView(slider, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    model.onDisplayedChange = {
      sync()
      announceValue()
    }
    sync()
  }

  /**
   * A Material slider needs a Material 3 theme, which the host app's may not be. Day or night
   * follows the configuration, and Android 12+ takes the wallpaper's dynamic colours, as the
   * Compose version's theme did.
   */
  private fun makeSlider(): Slider {
    val themed =
      DynamicColors.wrapContextIfAvailable(
        ContextThemeWrapper(context, com.google.android.material.R.style.Theme_Material3_DayNight_NoActionBar),
      )
    return Slider(themed).apply {
      // Compose's Material 3 slider shows no value bubble.
      labelBehavior = LabelFormatter.LABEL_GONE
      // The host is the accessibility node; see the class comment.
      importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
      addOnChangeListener { _, value, fromUser ->
        if (fromUser && !applying) model.dragTo(value.toDouble())
      }
      addOnSliderTouchListener(
        object : Slider.OnSliderTouchListener {
          override fun onStartTrackingTouch(slider: Slider) {
            model.beginDrag()
          }

          override fun onStopTrackingTouch(slider: Slider) {
            model.endDrag()
          }
        },
      )
    }
  }

  // MARK: - Showing the model

  /** Shows the model: range, step, value, enabled and tint. Cheap when nothing changed. */
  fun sync() {
    val (from, to) = trackRange(model.minimumValue, model.maximumValue)
    val value = model.displayed.toFloat().coerceIn(from, to)
    var stepSize = if (model.isStepped) model.step.toFloat() else 0f
    // Material throws at draw time for a value or range off its step grid, by its own float
    // rounding. Where it would disagree with the double maths, draw continuously instead: the
    // value is quantised here either way.
    if (stepSize > 0f && !(landsOnStep(to, from, stepSize) && landsOnStep(value, from, stepSize))) {
      stepSize = 0f
    }
    applying = true
    try {
      if (slider.valueFrom != from) slider.valueFrom = from
      if (slider.valueTo != to) slider.valueTo = to
      if (slider.stepSize != stepSize) slider.stepSize = stepSize
      if (slider.value != value) slider.value = value
      if (slider.isEnabled != model.enabled) slider.isEnabled = model.enabled
    } finally {
      applying = false
    }
    val tint = model.tintColor
    if (tint != appliedTint) {
      appliedTint = tint
      applyTint(tint)
    }
  }

  /** The thumb and filled track: the closest analogue of iOS `.tint()`, as in the Compose version. */
  private fun applyTint(tint: Int?) {
    if (tint == null) {
      slider.thumbTintList = defaultThumbTint
      slider.trackActiveTintList = defaultActiveTrackTint
      return
    }
    slider.thumbTintList = tinted(defaultThumbTint, tint)
    slider.trackActiveTintList = tinted(defaultActiveTrackTint, tint)
  }

  /** [tint] when enabled; the theme's disabled colour otherwise, as Compose's `SliderDefaults`. */
  private fun tinted(
    theme: ColorStateList,
    tint: Int,
  ): ColorStateList {
    val disabledState = intArrayOf(-android.R.attr.state_enabled)
    val disabled = theme.getColorForState(disabledState, theme.defaultColor)
    return ColorStateList(arrayOf(disabledState, intArrayOf()), intArrayOf(disabled, tint))
  }

  // MARK: - Touches and keys

  /**
   * Reports a gesture for every touch, including one that never moves the thumb, and one a
   * scrolling parent takes over: the slider reports neither. Nothing is consumed here.
   */
  override fun dispatchTouchEvent(event: MotionEvent): Boolean {
    if (event.actionMasked == MotionEvent.ACTION_DOWN) {
      touching = true
      if (model.enabled) model.beginDrag()
    }
    val handled = super.dispatchTouchEvent(event)
    when (event.actionMasked) {
      // Until every pointer is up: a second finger joining and leaving does not end it.
      MotionEvent.ACTION_UP,
      MotionEvent.ACTION_CANCEL -> {
        touching = false
        // The slider has applied the last value by now; `endDrag` is idempotent.
        model.endDrag()
      }
    }
    return handled
  }

  /** The slider steps on arrow keys with no start or end; close the step on key up. */
  override fun dispatchKeyEvent(event: KeyEvent): Boolean {
    val handled = super.dispatchKeyEvent(event)
    if (event.action == KeyEvent.ACTION_UP && model.dragging && !touching) {
      model.endDrag()
    }
    return handled
  }

  // MARK: - Accessibility

  override fun getAccessibilityClassName(): CharSequence = SeekBar::class.java.name

  /** Under touch exploration, hover goes to this node, not to the hidden slider's virtual one. */
  override fun onInterceptHoverEvent(event: MotionEvent): Boolean {
    val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
    return manager?.isTouchExplorationEnabled == true || super.onInterceptHoverEvent(event)
  }

  @Suppress("DEPRECATION")
  override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
    super.onInitializeAccessibilityNodeInfo(info)
    val (from, to) = trackRange(model.minimumValue, model.maximumValue)
    val current = model.displayed.toFloat().coerceIn(from, to)
    info.rangeInfo = AccessibilityNodeInfo.RangeInfo.obtain(AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_FLOAT, from, to, current)
    info.contentDescription = model.accessibilityLabel
    info.isEnabled = model.enabled
    info.isFocusable = true
    if (model.enabled) {
      info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS)
      if (current < to) info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD)
      if (current > from) info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD)
    }
  }

  override fun performAccessibilityAction(
    action: Int,
    arguments: Bundle?,
  ): Boolean {
    when (action) {
      AccessibilityNodeInfo.ACTION_SCROLL_FORWARD -> return model.accessibilityStep(up = true)
      AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD -> return model.accessibilityStep(up = false)
      android.R.id.accessibilityActionSetProgress -> {
        val key = AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE
        if (arguments == null || !arguments.containsKey(key)) return false
        return model.accessibilityStepToward(arguments.getFloat(key).toDouble())
      }
    }
    return super.performAccessibilityAction(action, arguments)
  }

  /** Tells a screen reader the value moved, once per frame at most, as `ProgressBar` does. */
  private fun announceValue() {
    val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
    if (manager?.isEnabled != true || accessibilityEventPending || !isAttachedToWindow) return
    accessibilityEventPending = true
    postOnAnimation {
      accessibilityEventPending = false
      sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_SELECTED)
    }
  }

  // MARK: - Lifecycle

  override fun onDetachedFromWindow() {
    // No more touches will arrive to close an open drag; close it while the app still listens.
    model.endDrag()
    super.onDetachedFromWindow()
  }

  /**
   * The slider's colours come from the theme it was built with, so a day/night switch the
   * activity handles itself builds it again. Its height can change with the configuration too.
   */
  override fun onConfigurationChanged(newConfig: Configuration) {
    super.onConfigurationChanged(newConfig)
    val night = newConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK
    if (night != nightMode) {
      nightMode = night
      model.endDrag()
      removeView(slider)
      slider = makeSlider()
      defaultThumbTint = slider.thumbTintList
      defaultActiveTrackTint = slider.trackActiveTintList
      // The new slider shows the theme's colours, so `sync` applies a set tint again.
      appliedTint = null
      addView(slider, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
      sync()
    }
    post { checkHeight() }
  }

  private fun checkHeight() {
    if (width <= 0) return
    val before = lastMeasuredHeightPx
    slider.measure(
      View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
      View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
    )
    lastMeasuredHeightPx = slider.measuredHeight
    if (lastMeasuredHeightPx != before) {
      markLayoutDirty()
      onSizeChange?.invoke()
    }
  }

  // MARK: - Layout

  /**
   * NitroUI's measure callback: widths and heights in dp, modes 0 undefined, 1 exactly, 2 at
   * most. The slider takes the width it is offered and the height Material gives it.
   */
  val measure =
    LayoutNode.Measure { width, widthMode, height, heightMode ->
      val density = resources.displayMetrics.density
      val widthSpec =
        if (widthMode != 0) {
          View.MeasureSpec.makeMeasureSpec(ceil(width * density).toInt(), View.MeasureSpec.EXACTLY)
        } else {
          View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        }
      slider.measure(widthSpec, View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
      lastMeasuredHeightPx = slider.measuredHeight
      val measuredWidth = if (widthMode != 0) width else slider.measuredWidth / density
      val measuredHeight = slider.measuredHeight / density
      pack(clamp(measuredWidth, width, widthMode), clamp(measuredHeight, height, heightMode))
    }

  override fun onMeasure(
    widthMeasureSpec: Int,
    heightMeasureSpec: Int,
  ) {
    // NitroUI decides this view's size; the slider gets its width and its own height.
    val width = MeasureSpec.getSize(widthMeasureSpec)
    slider.measure(
      MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
      MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
    )
    val height =
      if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) {
        slider.measuredHeight
      } else {
        MeasureSpec.getSize(heightMeasureSpec)
      }
    setMeasuredDimension(width, height)
  }

  override fun onLayout(
    changed: Boolean,
    left: Int,
    top: Int,
    right: Int,
    bottom: Int,
  ) {
    // Material draws its track at the middle of its own height, so centre it in the frame.
    val width = right - left
    val height = bottom - top
    val sliderHeight = slider.measuredHeight
    val y = ((height - sliderHeight) / 2).coerceAtLeast(0)
    slider.layout(0, y, width, y + sliderHeight)
  }

  private fun clamp(
    value: Float,
    limit: Float,
    mode: Int,
  ): Float =
    when (mode) {
      1 -> limit
      2 -> minOf(value, limit)
      else -> value
    }

  private fun pack(
    width: Float,
    height: Float,
  ): Long {
    val widthBits = width.toRawBits().toLong()
    val heightBits = height.toRawBits().toLong() and 0xffffffffL
    return (widthBits shl 32) or heightBits
  }

  companion object {
    /** Material's tolerance for "on the step grid". */
    private const val MATERIAL_STEP_THRESHOLD = 0.0001

    /**
     * Whether Material's `Slider` takes [value] as on the grid from [from] in [step]s. The same
     * arithmetic as its `valueLandsOnTick`, which throws when this is false.
     */
    fun landsOnStep(
      value: Float,
      from: Float,
      step: Float,
    ): Boolean {
      val offset = BigDecimal(value.toString()).subtract(BigDecimal(from.toString()), MathContext.DECIMAL64).toDouble()
      val steps = BigDecimal(offset.toString()).divide(BigDecimal(step.toString()), MathContext.DECIMAL64).toDouble()
      if (!steps.isFinite()) return false
      return abs(steps.roundToLong() - steps) < MATERIAL_STEP_THRESHOLD
    }

    /** A valid, non-empty range: Material throws unless `valueFrom < valueTo`. */
    fun trackRange(
      minimum: Double,
      maximum: Double,
    ): Pair<Float, Float> {
      if (!minimum.isFinite() || !maximum.isFinite()) {
        return Pair(0f, 1f)
      }
      val low = minOf(minimum, maximum).toFloat()
      val high = maxOf(minimum, maximum).toFloat()
      if (!low.isFinite() || !high.isFinite()) {
        return Pair(0f, 1f)
      }
      if (high > low) {
        return Pair(low, high)
      }
      val widened = low + 1f
      return if (widened.isFinite() && widened > low) Pair(low, widened) else Pair(0f, 1f)
    }
  }
}
