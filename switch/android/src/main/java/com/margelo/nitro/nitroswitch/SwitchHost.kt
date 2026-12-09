package com.margelo.nitro.nitroswitch

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import com.google.android.material.R as MaterialR
import com.google.android.material.materialswitch.MaterialSwitch
import com.margelo.nitro.renderer.LayoutNode

/**
 * Hosts a Material 3 [MaterialSwitch] inside a NitroUI view, and measures it for NitroUI's layout.
 *
 * The switch is themed with Material 3 Expressive over dynamic colour (Android 12+) or the default
 * schemes, light or dark with the system, as the Compose version's theme was. It is a child of
 * this frame, not the NitroUI view itself, because NitroUI gives its view a background drawable of
 * its own, and the switch's background is its press ripple.
 */
class SwitchHost(context: Context) : FrameLayout(context) {
  val control = MaterialSwitch(ContextThemeWrapper(context, MaterialR.style.Theme_Material3Expressive_DynamicColors_DayNight))

  /** Marks the layout node dirty. Set by the owning view once its node exists. */
  var markLayoutDirty: () -> Unit = {}

  /** Asks JS for another commit, which runs layout again. Set from the view's JS callback. */
  var onSizeChange: (() -> Unit)? = null

  /** The theme's track colours, for every state a tint leaves alone. */
  private val defaultTrackTint: ColorStateList? = control.trackTintList

  private var lastWidthDp = 0f
  private var lastHeightDp = 0f

  init {
    // The switch's own size, at the top start of the frame NitroUI gives it.
    addView(control, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START))
  }

  /**
   * The colour of the checked, enabled track, the closest analogue of iOS `.tint()`, or `null` for
   * the theme's. Other states keep the theme's colours, as Compose's
   * `SwitchDefaults.colors(checkedTrackColor = …)` does.
   */
  fun setCheckedTrackColor(argb: Int?) {
    val defaults = defaultTrackTint
    if (argb == null || defaults == null) {
      control.trackTintList = if (argb == null) defaults else ColorStateList.valueOf(argb)
      return
    }
    val enabled = android.R.attr.state_enabled
    val checked = android.R.attr.state_checked
    val states =
      arrayOf(
        intArrayOf(enabled, checked),
        intArrayOf(-enabled, checked),
        intArrayOf(enabled, -checked),
        intArrayOf(-enabled, -checked),
      )
    val colors =
      intArrayOf(
        argb,
        defaults.getColorForState(states[1], defaults.defaultColor),
        defaults.getColorForState(states[2], defaults.defaultColor),
        defaults.getColorForState(states[3], defaults.defaultColor),
      )
    control.trackTintList = ColorStateList(states, colors)
  }

  /** NitroUI's measure callback: widths and heights in dp, modes 0 undefined, 1 exactly, 2 at most. */
  val measure =
    LayoutNode.Measure { width, widthMode, height, heightMode ->
      measureControl()
      pack(clamp(lastWidthDp, width, widthMode), clamp(lastHeightDp, height, heightMode))
    }

  /** A view can be measured before it has a window, so the size is always the switch's own. */
  private fun measureControl() {
    val unspecified = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
    control.measure(unspecified, unspecified)
    val density = resources.displayMetrics.density
    lastWidthDp = control.measuredWidth / density
    lastHeightDp = control.measuredHeight / density
  }

  /**
   * A configuration change (density, touch target size) can resize the switch without a React
   * commit: measure again, and ask for a layout if the size moved.
   */
  override fun onConfigurationChanged(newConfig: Configuration?) {
    super.onConfigurationChanged(newConfig)
    val before = Pair(lastWidthDp, lastHeightDp)
    measureControl()
    if (Pair(lastWidthDp, lastHeightDp) != before) {
      markLayoutDirty()
      onSizeChange?.invoke()
    }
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
