package com.margelo.nitro.segmentedcontrol

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.lang.ref.WeakReference

// The Material theme every control composes under, shared by the React Native and NitroUI hosts.

/**
 * Material 3 Expressive over dynamic colour (Android 12+) or the default schemes. The
 * baseline opt-out only swaps the motion scheme: a separate theme call site would be a
 * different group, so switching would dispose and rebuild every control's composition.
 */
@Composable
fun NitroUiTheme(content: @Composable () -> Unit) {
  val dark = isSystemInDarkTheme()
  val context = LocalContext.current
  MaterialExpressiveTheme(
    colorScheme = NitroUiColorSchemes.forContext(context, dark),
    motionScheme = if (NitroUiMaterialTheme.expressive) MotionScheme.expressive() else MotionScheme.standard(),
    // Passed explicitly so the baseline opt-out keeps a root `MaterialTheme`'s shapes and type.
    shapes = NitroUiBaselineShapes,
    typography = NitroUiBaselineTypography,
  ) {
    // Read by the test harness.
    remember { NitroUiMaterialTheme.noteContentCreated() }
    NitroUiMaterialTheme.noteComposed(
      MaterialTheme.motionScheme,
      dark,
      MaterialTheme.colorScheme.onSurfaceVariant,
      MaterialTheme.colorScheme.primary,
    )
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

  /** The referent, or null once it has been collected. For tests of the contract. */
  val held: T?
    get() = reference.get()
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

  fun invalidate() {
    entry = null
  }
}
