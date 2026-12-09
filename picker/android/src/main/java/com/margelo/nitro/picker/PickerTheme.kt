package com.margelo.nitro.picker

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.util.TypedValue
import android.view.ContextThemeWrapper
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.PathParser
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.MaterialColors

/**
 * The theme the Picker's views are built in: Material 3, light or dark with the system, over
 * dynamic colour where the device has it (Android 12+), as the Compose version's theme was.
 * The app's own theme isn't relied on, so the Material widgets work under any of them.
 */
internal fun pickerThemedContext(base: Context): Context =
  DynamicColors.wrapContextIfAvailable(
    ContextThemeWrapper(base, com.google.android.material.R.style.Theme_Material3_DayNight_NoActionBar)
  )

/** The night bits of [configuration], which decide the light or dark scheme. */
internal fun nightMode(configuration: Configuration): Int =
  configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK

/** A colour attribute of [context]'s theme, or [fallback] when the theme has none. */
internal fun themeColor(context: Context, attribute: Int, fallback: Int): Int =
  MaterialColors.getColor(context, attribute, fallback)

/** A text appearance attribute of [context]'s theme as a style resource, or `0`. */
internal fun themeTextAppearance(context: Context, attribute: Int): Int {
  val value = TypedValue()
  return if (context.theme.resolveAttribute(attribute, value, true)) value.resourceId else 0
}

/** Material's disabled content colour: [color] at 38%. */
internal fun disabledColor(color: Int): Int = ColorUtils.setAlphaComponent(color, (0.38f * 255).toInt())

internal fun Context.dp(value: Float): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

private val ENABLED = intArrayOf(android.R.attr.state_enabled)
private val DISABLED = intArrayOf(-android.R.attr.state_enabled)
private val FOCUSED = intArrayOf(android.R.attr.state_focused)
private val ANY = intArrayOf()

/** [tint] when focused and enabled, [disabled] when disabled, [rest] otherwise. */
internal fun focusedColors(tint: Int, rest: Int, disabled: Int): ColorStateList =
  ColorStateList(arrayOf(DISABLED, FOCUSED, ANY), intArrayOf(disabled, tint, rest))

/** [color] while enabled, [disabled] otherwise. */
internal fun enabledColors(color: Int, disabled: Int): ColorStateList =
  ColorStateList(arrayOf(DISABLED, ANY), intArrayOf(disabled, color))

/** A radio button's colours: [tint] when checked, [rest] unchecked, [disabled] either way. */
internal fun radioColors(tint: Int, rest: Int, disabled: Int): ColorStateList =
  ColorStateList(arrayOf(DISABLED, intArrayOf(android.R.attr.state_enabled, android.R.attr.state_checked), ENABLED),
    intArrayOf(disabled, tint, rest))

/**
 * Material's "check" icon (the one the Compose version drew from `nitroui_check.xml`), drawn
 * from its path so this package ships no resources. Coloured with [color].
 */
internal class PickerCheckDrawable(private val sizePx: Int, color: Int) : Drawable() {
  private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.FILL
    this.color = color
  }
  private val source: Path = PathParser.createPathFromPathData(CHECK_PATH)
  private val path = Path()
  private val matrix = Matrix()

  override fun onBoundsChange(bounds: android.graphics.Rect) {
    matrix.setScale(bounds.width() / VIEWPORT, bounds.height() / VIEWPORT)
    matrix.postTranslate(bounds.left.toFloat(), bounds.top.toFloat())
    source.transform(matrix, path)
  }

  override fun draw(canvas: Canvas) {
    canvas.drawPath(path, paint)
  }

  override fun setAlpha(alpha: Int) {
    paint.alpha = alpha
    invalidateSelf()
  }

  override fun setColorFilter(colorFilter: ColorFilter?) {
    paint.colorFilter = colorFilter
    invalidateSelf()
  }

  @Deprecated("Deprecated in Java")
  override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

  override fun getIntrinsicWidth(): Int = sizePx

  override fun getIntrinsicHeight(): Int = sizePx

  private companion object {
    const val VIEWPORT = 960f
    const val CHECK_PATH = "M382,720L154,492L211,435L382,606L749,239L806,296L382,720Z"
  }
}
