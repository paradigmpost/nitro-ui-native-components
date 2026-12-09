package com.margelo.nitro.progress

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.ProgressBar
import androidx.appcompat.R as AppCompatR
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.view.ViewCompat
import com.google.android.material.R as MaterialR
import com.google.android.material.color.MaterialColors
import com.google.android.material.loadingindicator.LoadingIndicator
import com.google.android.material.progressindicator.BaseProgressIndicator
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.margelo.nitro.renderer.LayoutNode
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Hosts one Material Components progress indicator in a NitroUI view, and measures it for
 * NitroUI's layout:
 * - `'linear'`: [LinearProgressIndicator], filling the width it is given;
 * - `'circular'`: [CircularProgressIndicator], at its own size;
 * - `'loading'`: [LoadingIndicator], at its own size, in its tonal container when [contained].
 *
 * `appearance = 'wavy'` gives the linear and circular indicators Material 3 Expressive's wave.
 * Props are stored by the setters and applied together by [sync], once per commit.
 */
class ProgressIndicatorHost(context: Context) : FrameLayout(context) {
  var variant = VARIANT_LINEAR
    set(next) {
      if (field != next) {
        field = next
        dirty = true
      }
    }

  var appearance = APPEARANCE_FLAT
    set(next) {
      if (field != next) {
        field = next
        dirty = true
      }
    }

  var contained = false
    set(next) {
      if (field != next) {
        field = next
        dirty = true
      }
    }

  /** The fraction React sent, unclamped, or `null` for indeterminate. Clamped in [drawnValue]. */
  var value: Double? = null
    set(next) {
      if (field != next) {
        field = next
        dirty = true
      }
    }

  /** ARGB colour of the indicator, or `null` for the theme's. */
  var tintColor: Int? = null
    set(next) {
      if (field != next) {
        field = next
        dirty = true
      }
    }

  /** ARGB colour of the track (a contained loading indicator's container), or `null` for the theme's. */
  var trackColor: Int? = null
    set(next) {
      if (field != next) {
        field = next
        dirty = true
      }
    }

  var accessibilityLabel: String? = null
    set(next) {
      if (field != next) {
        field = next
        dirty = true
      }
    }

  /** Marks the layout node dirty. Set by the owning view once its node exists. */
  var markLayoutDirty: () -> Unit = {}

  /** Asks JS for another commit, which runs layout again. Set from the view's JS callback. */
  var onSizeChange: (() -> Unit)? = null

  /** Whether the shape is a self-sized square: a ring or a loading indicator. */
  val isIntrinsicShape: Boolean
    get() = variant == VARIANT_CIRCULAR || variant == VARIANT_LOADING

  private var dirty = true
  private var inWindow = false
  private var themedContext = themed(context)
  private var uiMode = context.resources.configuration.uiMode

  /** The indicator shown, and the configuration it was built for. */
  private var indicator: View? = null
  private var builtShape: Shape? = null

  // The theme's colours for the built indicator, for a colour prop that goes back to `undefined`.
  private var defaultIndicatorColors = IntArray(0)
  private var defaultTrackColor = 0

  private var lastOfferedWidth = 0f
  private var lastOfferedWidthMode = 0
  private var lastOfferedHeight = 0f
  private var lastOfferedHeightMode = 0
  private var lastWidthDp = 0f
  private var lastHeightDp = 0f
  private var hasMeasured = false

  private data class Shape(val variant: String, val wavy: Boolean, val contained: Boolean)

  init {
    // One accessibility node for the control, as the Compose version's `clearAndSetSemantics`.
    importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    accessibilityDelegate =
      object : AccessibilityDelegate() {
        override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
          super.onInitializeAccessibilityNodeInfo(host, info)
          info.className = ProgressBar::class.java.name
          val drawn = drawnValue
          if (drawn != null) {
            // `obtain`, not the constructor, which is API 30+.
            @Suppress("DEPRECATION")
            info.rangeInfo =
              AccessibilityNodeInfo.RangeInfo.obtain(
                AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_FLOAT,
                0f,
                1f,
                drawn.toFloat(),
              )
          }
        }
      }
    sync()
  }

  /**
   * The fraction to draw, clamped to 0..1 (`NaN` reads as 0), or `null` for indeterminate.
   * Off-window an indeterminate indicator is drawn as an empty determinate one: the same size,
   * and no animation.
   */
  private val drawnValue: Double?
    get() {
      val sent = value
      if (sent != null) {
        return if (sent.isFinite()) sent.coerceIn(0.0, 1.0) else 0.0
      }
      return if (inWindow) null else 0.0
    }

  private val drawsWavy: Boolean
    get() = appearance == APPEARANCE_WAVY && variant != VARIANT_LOADING

  /**
   * Applies the stored props to the indicator, rebuilding it if its kind changed. Returns whether
   * its size may have changed.
   */
  fun sync(): Boolean {
    if (!dirty) return false
    dirty = false
    val shape = Shape(variant, drawsWavy, contained && variant == VARIANT_LOADING)
    val rebuilt = shape != builtShape
    if (rebuilt) build(shape)
    applyColors()
    applyValue()
    contentDescription = accessibilityLabel
    return rebuilt
  }

  private fun build(shape: Shape) {
    indicator?.let(::removeView)
    val next: View =
      when (shape.variant) {
        VARIANT_LOADING -> LoadingIndicator(themedContext)
        VARIANT_CIRCULAR ->
          CircularProgressIndicator(themedContext).apply {
            // Compose draws the ring without an inset.
            indicatorInset = 0
            if (shape.wavy) {
              // Widget.Material3Expressive.CircularProgressIndicator.Wavy's tokens.
              indicatorSize = dp(48f)
              waveAmplitude = dp(1.6f)
              setWavelength(dp(15f))
            }
          }
        else ->
          LinearProgressIndicator(themedContext).apply {
            if (shape.wavy) {
              // Widget.Material3Expressive.LinearProgressIndicator.Wavy's tokens.
              waveAmplitude = dp(3f)
              wavelengthDeterminate = dp(40f)
              wavelengthIndeterminate = dp(20f)
            }
          }
      }
    next.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    when (next) {
      is BaseProgressIndicator<*> -> {
        next.max = PROGRESS_MAX
        defaultIndicatorColors = next.indicatorColor.copyOf()
        defaultTrackColor = next.trackColor
      }
      is LoadingIndicator -> {
        // `Widget.Material3.LoadingIndicator(.Contained)`'s colours.
        defaultIndicatorColors =
          intArrayOf(
            MaterialColors.getColor(
              next,
              if (shape.contained) MaterialR.attr.colorOnPrimaryContainer else AppCompatR.attr.colorPrimary,
            )
          )
        defaultTrackColor =
          if (shape.contained) MaterialColors.getColor(next, MaterialR.attr.colorPrimaryContainer) else 0
      }
    }
    addView(next, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    indicator = next
    builtShape = shape
  }

  private fun applyColors() {
    val indicatorColors = tintColor?.let { intArrayOf(it) } ?: defaultIndicatorColors
    when (val view = indicator) {
      is BaseProgressIndicator<*> -> {
        if (!view.indicatorColor.contentEquals(indicatorColors)) view.setIndicatorColor(*indicatorColors)
        // As Compose's defaults: a flat indeterminate ring has no track.
        val flatIndeterminateRing =
          view is CircularProgressIndicator && builtShape?.wavy == false && drawnValue == null
        val track = trackColor ?: if (flatIndeterminateRing) Color.TRANSPARENT else defaultTrackColor
        if (view.trackColor != track) view.trackColor = track
      }
      is LoadingIndicator -> {
        if (!view.indicatorColor.contentEquals(indicatorColors)) view.setIndicatorColor(*indicatorColors)
        // On this shape `trackColor` paints the container behind the indicator, as in Compose.
        val container = if (builtShape?.contained == true) trackColor ?: defaultTrackColor else 0
        if (view.containerColor != container) view.containerColor = container
      }
    }
  }

  private fun applyValue() {
    val drawn = drawnValue
    val view = indicator
    if (view is BaseProgressIndicator<*>) {
      if (drawn == null) {
        if (!view.isIndeterminate) view.isIndeterminate = true
      } else {
        if (view.isIndeterminate) view.isIndeterminate = false
        view.setProgressCompat((drawn * PROGRESS_MAX).roundToInt(), false)
      }
      if (builtShape?.wavy == true) {
        // Compose's wave moves one wavelength a second; off-window it stops.
        val speed = if (inWindow) view.wavelengthDeterminate else 0
        if (view.waveSpeed != speed) view.waveSpeed = speed
      }
    }
    // Material's loading indicator has no determinate form: it always animates, while it is
    // shown, and the value reaches accessibility only.
    ViewCompat.setStateDescription(this, drawn?.let(::percent))
  }

  /** NitroUI's measure callback: widths and heights in dp, modes 0 undefined, 1 exactly, 2 at most. */
  val measure =
    LayoutNode.Measure { width, widthMode, height, heightMode ->
      val size = measureContent(width, widthMode, height, heightMode)
      pack(size.first, size.second)
    }

  private fun measureContent(width: Float, widthMode: Int, height: Float, heightMode: Int): Pair<Float, Float> {
    sync()
    lastOfferedWidth = width
    lastOfferedWidthMode = widthMode
    lastOfferedHeight = height
    lastOfferedHeightMode = heightMode
    hasMeasured = true
    val view = indicator ?: return Pair(0f, 0f)
    val density = resources.displayMetrics.density
    val widthSpec =
      if (isIntrinsicShape) {
        MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
      } else {
        // A bar takes the width it is given; unbounded, Compose's default 240dp.
        val widthDp = if (widthMode != 0) width else LINEAR_DEFAULT_WIDTH_DP
        MeasureSpec.makeMeasureSpec(ceil(widthDp * density).toInt(), MeasureSpec.EXACTLY)
      }
    view.measure(widthSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
    lastWidthDp = view.measuredWidth / density
    lastHeightDp = view.measuredHeight / density
    return Pair(clamp(lastWidthDp, width, widthMode), clamp(lastHeightDp, height, heightMode))
  }

  /** Measures again with the last constraints and asks for a layout if the size moved. */
  private fun recheckSize() {
    if (!hasMeasured) return
    val before = Pair(lastWidthDp, lastHeightDp)
    measureContent(lastOfferedWidth, lastOfferedWidthMode, lastOfferedHeight, lastOfferedHeightMode)
    if (Pair(lastWidthDp, lastHeightDp) != before) {
      markLayoutDirty()
      onSizeChange?.invoke()
    }
  }

  override fun onAttachedToWindow() {
    super.onAttachedToWindow()
    inWindow = true
    dirty = true
    sync()
  }

  override fun onDetachedFromWindow() {
    inWindow = false
    dirty = true
    sync()
    super.onDetachedFromWindow()
  }

  /** A light/dark switch outside a recreate: the theme's colours are resolved at build time. */
  override fun onConfigurationChanged(newConfig: Configuration) {
    super.onConfigurationChanged(newConfig)
    if (newConfig.uiMode == uiMode) return
    uiMode = newConfig.uiMode
    themedContext = themed(context)
    builtShape = null
    dirty = true
    sync()
    recheckSize()
  }

  // NitroUI's layout decides this view's size; the Android pass only needs the frame.
  override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
    val width = MeasureSpec.getSize(widthMeasureSpec)
    val height = MeasureSpec.getSize(heightMeasureSpec)
    setMeasuredDimension(width, height)
    indicator?.measure(
      MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
      MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY),
    )
  }

  override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
    // NitroUI sets this view's frame; the indicator fills it.
    val view = indicator ?: return
    val width = right - left
    val height = bottom - top
    if (view.measuredWidth != width || view.measuredHeight != height) {
      view.measure(
        MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
        MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY),
      )
    }
    view.layout(0, 0, width, height)
  }

  private fun dp(value: Float): Int = (value * resources.displayMetrics.density).roundToInt()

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

  companion object {
    const val VARIANT_LINEAR = "linear"
    const val VARIANT_CIRCULAR = "circular"
    const val VARIANT_LOADING = "loading"

    const val APPEARANCE_FLAT = "flat"
    const val APPEARANCE_WAVY = "wavy"

    private const val PROGRESS_MAX = 10_000
    private const val LINEAR_DEFAULT_WIDTH_DP = 240f

    /** Material 3 Expressive over dynamic colour (Android 12+) or the baseline scheme, light or dark. */
    private fun themed(context: Context): Context =
      ContextThemeWrapper(context, MaterialR.style.Theme_Material3Expressive_DynamicColors_DayNight_NoActionBar)

    /** The value as an accessibility percentage: `0.0...1.0` to `"0%"..."100%"`. */
    fun percent(value: Double): String = "${(value.coerceIn(0.0, 1.0) * 100).roundToInt()}%"
  }
}
