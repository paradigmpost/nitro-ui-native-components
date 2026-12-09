package com.margelo.nitro.progress

import android.app.Activity
import android.view.View
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LoadingIndicatorDefaults
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.margelo.nitro.progress.core.NitroUiModel
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

// The Progress's model and Compose content, shared by the React Native and NitroUI hosts.

// Material 3's linear, circular, wavy and loading progress indicators. Must stay in this
// package: the generated manager finds the implementation through a wildcard import of it.

internal class ProgressModel : NitroUiModel() {
  /** `'linear'`, `'circular'` or `'loading'`. */
  var variant by mutableStateOf(VARIANT_LINEAR)

  /** `'flat'` or `'wavy'`. The loading shape has no wavy form, so drawing code asks [drawsWavy]. */
  var appearance by mutableStateOf(APPEARANCE_FLAT)

  /** Whether a `'loading'` indicator is drawn inside Material's tonal container. */
  var contained by mutableStateOf(false)

  /** The fraction React sent, unclamped, or `null` for indeterminate. Clamped in [drawnValue]. */
  var value by mutableStateOf<Double?>(null)

  /** ARGB `processColor` int of the indicator, or `null` for the scheme's. */
  var tintColor by mutableStateOf<Int?>(null)

  /** ARGB int of the track, or `null` for the scheme's. */
  var trackColor by mutableStateOf<Int?>(null)

  var accessibilityLabel by mutableStateOf<String?>(null)

  /**
   * Whether the host is attached to a window. An indeterminate indicator animates from the
   * composition, which outlives a detach, so off-window it must not be drawn indeterminate.
   */
  var inWindow by mutableStateOf(false)

  /** Stored for the getter only: the sizing engine reads the key from Fabric state. */
  var sizingKey = ""

  /** Guards the two mirrors below: written on the UI thread, read on the JS thread. */
  private val mirrorLock = Any()

  private var drawnReport = "displayed=none"

  private var animating = false

  /**
   * The fraction to draw, clamped to 0..1 (`NaN` reads as 0), or `null` for indeterminate.
   * Off-window an indeterminate indicator is drawn as an empty determinate one: the same
   * size, and no animation.
   */
  val drawnValue: Double?
    get() {
      val sent = value
      if (sent != null) {
        return if (sent.isFinite()) sent.coerceIn(0.0, 1.0) else 0.0
      }
      return if (inWindow) null else 0.0
    }

  /** Called from the composable, so the report is what was drawn, not what was sent. */
  fun recordDrawn(drawn: Double?) {
    synchronized(mirrorLock) {
      drawnReport = drawn?.let { "displayed=$it" } ?: "displayed=indeterminate"
      animating = inWindow && (drawn == null || drawsWavy)
    }
  }

  /** Refreshes the report from outside the composable (a detach, a recycle). */
  fun refreshAnimationReport() {
    recordDrawn(drawnValue)
  }

  /** Thread-safe. */
  val displayedReport: String
    get() = synchronized(mirrorLock) { drawnReport }

  /**
   * Thread-safe. Material's determinate wavy indicators animate too, so a wavy configuration
   * counts while it is in the window, with or without a value.
   */
  val isAnimating: Boolean
    get() = synchronized(mirrorLock) { animating }

  /** Whether the shape is a self-sized square: a ring or a loading indicator. */
  val isIntrinsicShape: Boolean
    get() = variant == VARIANT_CIRCULAR || variant == VARIANT_LOADING

  /** The `'loading'` shape has no wavy form in Material 3. */
  val drawsWavy: Boolean
    get() = appearance == APPEARANCE_WAVY && variant != VARIANT_LOADING

  val drawsContainer: Boolean
    get() = contained && variant == VARIANT_LOADING

  /**
   * `null` leaves Material's own wave speed. Material's determinate wave keeps animating
   * while its speed is above zero, so off-window the speed is forced to zero.
   */
  val waveSpeed: Dp?
    get() = if (inWindow) null else 0.dp

  override fun reset() {
    variant = VARIANT_LINEAR
    appearance = APPEARANCE_FLAT
    contained = false
    value = null
    tintColor = null
    trackColor = null
    accessibilityLabel = null
    inWindow = false
    sizingKey = ""
    synchronized(mirrorLock) {
      drawnReport = "displayed=none"
      animating = false
    }
  }

  companion object {
    const val VARIANT_LINEAR = "linear"
    const val VARIANT_CIRCULAR = "circular"
    const val VARIANT_LOADING = "loading"

    const val APPEARANCE_FLAT = "flat"
    const val APPEARANCE_WAVY = "wavy"

    /** The value as an accessibility percentage: `0.0...1.0` to `"0%"..."100%"`. */
    fun percent(value: Double): String {
      return "${(value.coerceIn(0.0, 1.0) * 100).roundToInt()}%"
    }
  }
}


/**
 * Reads [ProgressModel.drawnValue] in the smallest composable that needs it, so a `value`
 * written every frame invalidates this group and nothing above it.
 */
@Composable
internal fun ProgressContent(model: ProgressModel) {
  val drawn = model.drawnValue
  model.recordDrawn(drawn)

  val tint = model.tintColor
  val track = model.trackColor
  val label = model.accessibilityLabel
  val loading = model.variant == ProgressModel.VARIANT_LOADING
  val circular = model.variant == ProgressModel.VARIANT_CIRCULAR
  val wavy = model.drawsWavy
  val contained = model.drawsContainer

  // One accessibility node for the control. `clearAndSetSemantics` also removes the
  // semantics the wavy and loading indicators install themselves.
  val semantics =
    Modifier.clearAndSetSemantics {
      if (label != null) {
        contentDescription = label
      }
      progressBarRangeInfo =
        if (drawn == null) {
          ProgressBarRangeInfo.Indeterminate
        } else {
          ProgressBarRangeInfo(drawn.toFloat(), 0f..1f, 0)
        }
    }

  // Material's bar defaults to `size(240.dp, 4.dp)`; `fillMaxWidth` makes it take the
  // box's width instead, and is a no-op under an unbounded constraint.
  val barModifier = semantics.fillMaxWidth()

  when {
    loading -> LoadingShape(model = model, drawn = drawn, tint = tint, track = track, semantics = semantics)

    circular && wavy -> {
      val color = tint?.let { ComposeColor(it) } ?: ProgressIndicatorDefaults.circularColor
      // Wavy indicators use one visible track default for both states.
      val trackTint =
        track?.let { ComposeColor(it) } ?: WavyProgressIndicatorDefaults.trackColor
      // `null` keeps Material's own speed; a value arrives only off-window, where it is zero.
      val speed = model.waveSpeed
      if (drawn == null) {
        CircularWavyProgressIndicator(modifier = semantics, color = color, trackColor = trackTint)
      } else if (speed == null) {
        CircularWavyProgressIndicator(
          progress = { drawn.toFloat() },
          modifier = semantics,
          color = color,
          trackColor = trackTint,
        )
      } else {
        CircularWavyProgressIndicator(
          progress = { drawn.toFloat() },
          modifier = semantics,
          color = color,
          trackColor = trackTint,
          waveSpeed = speed,
        )
      }
    }

    circular -> {
      val color = tint?.let { ComposeColor(it) } ?: ProgressIndicatorDefaults.circularColor
      if (drawn == null) {
        // Material 3 has separate track defaults for the indeterminate and determinate states.
        val trackTint =
          track?.let { ComposeColor(it) }
            ?: ProgressIndicatorDefaults.circularIndeterminateTrackColor
        CircularProgressIndicator(modifier = semantics, color = color, trackColor = trackTint)
      } else {
        val trackTint =
          track?.let { ComposeColor(it) }
            ?: ProgressIndicatorDefaults.circularDeterminateTrackColor
        CircularProgressIndicator(
          progress = { drawn.toFloat() },
          modifier = semantics,
          color = color,
          trackColor = trackTint,
        )
      }
    }

    wavy -> {
      // Material's own amplitude, wavelength and speed, except the off-window zero speed.
      val color = tint?.let { ComposeColor(it) } ?: ProgressIndicatorDefaults.linearColor
      val trackTint =
        track?.let { ComposeColor(it) } ?: WavyProgressIndicatorDefaults.trackColor
      val speed = model.waveSpeed
      if (drawn == null) {
        LinearWavyProgressIndicator(modifier = barModifier, color = color, trackColor = trackTint)
      } else if (speed == null) {
        LinearWavyProgressIndicator(
          progress = { drawn.toFloat() },
          modifier = barModifier,
          color = color,
          trackColor = trackTint,
        )
      } else {
        LinearWavyProgressIndicator(
          progress = { drawn.toFloat() },
          modifier = barModifier,
          color = color,
          trackColor = trackTint,
          waveSpeed = speed,
        )
      }
    }

    else -> {
    val color = tint?.let { ComposeColor(it) } ?: ProgressIndicatorDefaults.linearColor
    val trackTint =
      track?.let { ComposeColor(it) } ?: ProgressIndicatorDefaults.linearTrackColor
    if (drawn == null) {
        LinearProgressIndicator(modifier = barModifier, color = color, trackColor = trackTint)
    } else {
      LinearProgressIndicator(
        progress = { drawn.toFloat() },
          modifier = barModifier,
        color = color,
        trackColor = trackTint,
      )
    }
    }
  }
}

/**
 * The `variant="loading"` shape. The only experimental Material 3 API in this file, so the
 * opt-in is on this function rather than on the file.
 */
@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun LoadingShape(
  model: ProgressModel,
  drawn: Double?,
  tint: Int?,
  track: Int?,
  semantics: Modifier,
) {
  if (model.drawsContainer) {
    val indicator =
      tint?.let { ComposeColor(it) } ?: LoadingIndicatorDefaults.containedIndicatorColor
    // On this shape `trackColor` paints the container behind the indicator.
    val container =
      track?.let { ComposeColor(it) } ?: LoadingIndicatorDefaults.containedContainerColor
    if (drawn == null) {
      ContainedLoadingIndicator(
        modifier = semantics,
        containerColor = container,
        indicatorColor = indicator,
      )
    } else {
      ContainedLoadingIndicator(
        progress = { drawn.toFloat() },
        modifier = semantics,
        containerColor = container,
        indicatorColor = indicator,
      )
    }
  } else {
    val color = tint?.let { ComposeColor(it) } ?: LoadingIndicatorDefaults.indicatorColor
    if (drawn == null) {
      LoadingIndicator(modifier = semantics, color = color)
    } else {
      LoadingIndicator(progress = { drawn.toFloat() }, modifier = semantics, color = color)
    }
  }
}
