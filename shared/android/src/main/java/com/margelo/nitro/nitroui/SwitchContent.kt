package com.margelo.nitro.nitroui

import androidx.compose.foundation.layout.width
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.margelo.nitro.nitroui.core.NitroUiControlledValue
import com.margelo.nitro.nitroui.core.NitroUiModel

// The Switch's model and Material 3 content, shared by the React Native and NitroUI hosts.

internal class SwitchModel : NitroUiModel() {
  var displayed by mutableStateOf(false)

  var enabled by mutableStateOf(true)

  /** ARGB `processColor` int of the checked track, or `null` for the scheme's. */
  var checkedTrackColor by mutableStateOf<Int?>(null)

  var accessibilityLabel by mutableStateOf<String?>(null)

  var sizingKey = ""

  /** Test-only control width in dp. Observed, so a change recomposes. */
  var testWidth by mutableStateOf<Double?>(null)

  /** Event-count handshake. Not observed: it drives [displayed], never renders. */
  val state = NitroUiControlledValue<Boolean>(false)

  var defaultValue: Boolean? = null
  var didApplyDefault = false
  var onChange: ((Boolean, Double) -> Unit)? = null

  override fun reset() {
    displayed = false
    enabled = true
    checkedTrackColor = null
    sizingKey = ""
    accessibilityLabel = null
    state.displayed = false
    state.js = null
    state.nativeEvents = 0
    state.jsEvents = 0
    defaultValue = null
    didApplyDefault = false
    onChange = null
    testWidth = null
  }
}

/**
 * Switch colours per (colour scheme, tint). Process-wide because every hosted control is
 * its own composition, and `SwitchDefaults.colors(checkedTrackColor = …)` builds a new
 * object per call. The caller fills a miss, because building colours is a composable call.
 */
private object SwitchColorsCache {
  // A cap, so an app that derives a colour per list row cannot grow this without bound.
  private const val MAX_TINTED_ENTRIES = 8

  private var scheme: ColorScheme? = null
  private var untinted: SwitchColors? = null
  private var tinted: HashMap<Int, SwitchColors>? = null

  // Synchronized because a second window can compose against another `Choreographer`.
  @Synchronized
  fun get(
    scheme: ColorScheme,
    tint: Int?,
  ): SwitchColors? {
    adopt(scheme)
    return if (tint == null) untinted else tinted?.get(tint)
  }

  @Synchronized
  fun put(
    scheme: ColorScheme,
    tint: Int?,
    colors: SwitchColors,
  ) {
    adopt(scheme)
    if (tint == null) {
      untinted = colors
      return
    }
    val entries = tinted ?: HashMap<Int, SwitchColors>().also { tinted = it }
    if (entries.size >= MAX_TINTED_ENTRIES) {
      entries.clear()
    }
    entries[tint] = colors
  }

  // Call with the lock held.
  private fun adopt(scheme: ColorScheme) {
    if (this.scheme === scheme) {
      return
    }
    this.scheme = scheme
    untinted = null
    tinted?.clear()
  }
}

@Composable
private fun switchColors(tint: Int?): SwitchColors {
  val scheme = MaterialTheme.colorScheme
  SwitchColorsCache.get(scheme, tint)?.let { cached -> return cached }
  val built =
    if (tint != null) {
      // The checked track is the closest analogue of iOS `.tint()`.
      SwitchDefaults.colors(checkedTrackColor = ComposeColor(tint))
    } else {
      SwitchDefaults.colors()
    }
  SwitchColorsCache.put(scheme, tint, built)
  return built
}

@Composable
internal fun SwitchContent(model: SwitchModel) {
  val tint = model.checkedTrackColor
  val label = model.accessibilityLabel
  // The label goes on the control, the node TalkBack focuses. On the host view it
  // would add a second, empty focus stop.
  val labelModifier =
    if (label != null) Modifier.semantics { contentDescription = label } else Modifier
  // Test-only: a wider intrinsic size, so a test can watch a re-measure.
  val widthModifier =
    model.testWidth?.let { Modifier.width(it.dp) } ?: Modifier
  Switch(
    modifier = labelModifier.then(widthModifier),
    checked = model.displayed,
    onCheckedChange = { requested ->
      // Optimistic: show the new value before React has seen the event.
      val eventCount = model.state.user(requested)
      model.displayed = requested
      model.onChange?.invoke(requested, eventCount.toDouble())
    },
    enabled = model.enabled,
    colors = switchColors(tint),
  )
}
