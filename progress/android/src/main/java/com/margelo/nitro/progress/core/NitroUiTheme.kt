package com.margelo.nitro.progress.core

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import java.lang.ref.WeakReference

// The Material theme every control composes under, shared by the React Native and NitroUI hosts.

/**
 * Material 3 Expressive over dynamic colour (Android 12+) or the default schemes. Copied from
 * react-native-nitro-ui without its baseline opt-out and test read-outs.
 */
@Composable
fun NitroUiTheme(content: @Composable () -> Unit) {
  val dark = isSystemInDarkTheme()
  val context = LocalContext.current
  MaterialExpressiveTheme(
    colorScheme = NitroUiColorSchemes.forContext(context, dark),
    motionScheme = MotionScheme.expressive(),
    shapes = NitroUiBaselineShapes,
    typography = NitroUiBaselineTypography,
  ) {
    content()
  }
}

private val NitroUiBaselineShapes = Shapes()
private val NitroUiBaselineTypography = Typography()

/**
 * A cache key held weakly and compared by identity. The key is a `Context` whose base is the
 * `Activity`, so a strong reference from a process-wide cache would leak a destroyed one.
 */
internal class WeakKey<T : Any>(value: T) {
  private val reference = WeakReference(value)

  fun matches(candidate: T): Boolean = reference.get() === candidate
}

/**
 * One colour scheme for the process. Every hosted control is its own composition, so a
 * `remember` would build the dynamic scheme (about 50 resource reads) once per control.
 * A wallpaper change that arrives without a configuration change keeps the old scheme.
 */
internal object NitroUiColorSchemes {
  private class Entry(
    val contextKey: WeakKey<Context>,
    val dark: Boolean,
    val uiMode: Int,
    val scheme: ColorScheme,
  )

  @Volatile private var entry: Entry? = null

  fun forContext(
    context: Context,
    dark: Boolean,
  ): ColorScheme {
    val uiMode = context.resources.configuration.uiMode
    entry?.let {
      if (it.contextKey.matches(context) && it.dark == dark && it.uiMode == uiMode) {
        return it.scheme
      }
    }
    val built =
      when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
          if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)

        dark -> darkColorScheme()
        else -> lightColorScheme()
      }
    entry = Entry(WeakKey(context), dark, uiMode, built)
    return built
  }
}
