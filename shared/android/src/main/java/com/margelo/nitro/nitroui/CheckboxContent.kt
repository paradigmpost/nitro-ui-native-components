package com.margelo.nitro.nitroui

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxColors
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.margelo.nitro.nitroui.core.NitroUiControlledValue
import com.margelo.nitro.nitroui.core.NitroUiModel
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

// The Checkbox's model and Compose content, shared by the React Native and NitroUI hosts.

// Material 3 `Checkbox`, or `TriStateCheckbox` while `indeterminate`. Must stay in this
// package: the generated manager finds the implementation through a wildcard import of it.

internal class CheckboxModel : NitroUiModel() {
  var displayed by mutableStateOf(false)

  var indeterminate by mutableStateOf(false)

  var label by mutableStateOf<String?>(null)

  /** Stored for the getter only: Android always draws Material's checkbox. Not observed. */
  var iosStyle: String = "circle"

  var enabled by mutableStateOf(true)

  /** ARGB int for the checked colour, or `null` for Material 3's own. */
  var tint by mutableStateOf<Int?>(null)

  /** `null` falls back to [label]. */
  var accessibilityLabel by mutableStateOf<String?>(null)

  var sizingKey = ""

  /** Event-count handshake. Not observed: it drives [displayed], never renders. */
  val state = NitroUiControlledValue<Boolean>(false)

  var defaultChecked: Boolean? = null
  var didApplyDefault = false

  var onCheckedChange: ((Boolean, Double) -> Unit)? = null

  /** Test-only read-outs, behind one lock. */
  private val reportLock = Any()
  private var drawn = "none"
  private var probes = 0
  private var merged = "none"
  private var accessibilityReport = "none"

  /**
   * `<dp>,<dp>`: how far the label's middle sits from the row's middle, and how much taller
   * the row is than the text. `none` when no label is drawn.
   */
  private var labelBox = "none"

  /** `mixed` while Material draws the indeterminate dash. */
  fun recordDrawn(value: String) {
    synchronized(reportLock) { drawn = value }
  }

  fun recordMerged(value: String) {
    synchronized(reportLock) { merged = value }
  }

  fun recordAccessibility(report: String) {
    synchronized(reportLock) {
      probes += 1
      accessibilityReport = report
    }
  }

  fun recordLabelBox(value: String) {
    synchronized(reportLock) { labelBox = value }
  }

  /** Safe from any thread. */
  fun stateReport(): String =
    synchronized(reportLock) {
      "displayed=$drawn;probes=$probes;merged=$merged;a11y=$accessibilityReport;labelBox=$labelBox"
    }

  /**
   * A press that toggles. From the indeterminate dash this lands on checked, because the dash
   * is only shown while `displayed` is false.
   */
  fun press() {
    press(!displayed)
  }

  /** A press asking for [requested], as a tap on the box does. Ignored while disabled. */
  fun press(requested: Boolean) {
    if (!enabled) {
      return
    }
    // Optimistic: show the new value before React has seen the event.
    val eventCount = state.user(requested)
    displayed = requested
    onCheckedChange?.invoke(requested, eventCount.toDouble())
  }

  override fun reset() {
    displayed = false
    indeterminate = false
    iosStyle = "circle"
    label = null
    enabled = true
    tint = null
    accessibilityLabel = null
    sizingKey = ""
    state.displayed = false
    state.js = null
    state.nativeEvents = 0
    state.jsEvents = 0
    defaultChecked = null
    didApplyDefault = false
    onCheckedChange = null
    synchronized(reportLock) {
      drawn = "none"
      probes = 0
      merged = "none"
      accessibilityReport = "none"
      labelBox = "none"
    }
  }
}

/** [tint] is an ARGB int, or `null` for the scheme's own colours. */
@Composable
private fun checkboxColors(tint: Int?): CheckboxColors {
  val accent = if (tint != null) ComposeColor(tint) else null
  return if (accent == null) {
    CheckboxDefaults.colors()
  } else {
    CheckboxDefaults.colors(
      checkedColor = accent,
      checkmarkColor = MaterialTheme.colorScheme.onPrimary,
    )
  }
}

@Composable
internal fun CheckboxContent(model: CheckboxModel) {
  // Recorded for tests, in Material's order: the dash is only on screen while the value is
  // off, so `displayed` is read before `indeterminate`.
  model.recordDrawn(
    when {
      model.displayed -> "1"
      model.indeterminate -> "mixed"
      else -> "0"
    },
  )
  val label = model.label
  val name = model.accessibilityLabel ?: label
  val colors = checkboxColors(model.tint)
  val density = LocalDensity.current
  if (label == null) {
    // A bare box: Material's own node is the one a reader acts on, so the name goes on it.
    CheckboxBox(
      model,
      if (name != null) Modifier.semantics { contentDescription = name } else Modifier,
      colors,
      interactive = true,
    )
  } else {
    // One merged node for the row, with the role, state, name and label text, as Material's
    // own labelled checkbox does. A click on the box and label instead would leave a dead gap
    // between them, and Compose will not merge a node whose descendants are actionable.
    Row(
      // `Row` aligns its children to the top by default, and this row is taller than the
      // label because the box asks for a 48 dp touch target.
      verticalAlignment = Alignment.CenterVertically,
      modifier =
        Modifier.semantics(mergeDescendants = true) {
          role = Role.Checkbox
          toggleableState =
            when {
              model.indeterminate && !model.displayed -> ToggleableState.Indeterminate
              model.displayed -> ToggleableState.On
              else -> ToggleableState.Off
            }
          if (name != null) contentDescription = name
        }.clickable(
          enabled = model.enabled,
          role = Role.Checkbox,
          onClick = { model.press() },
        ),
    ) {
      // Presentational: the row already publishes the toggle, so the box's semantics are
      // cleared. The 48 dp touch target comes with the box's own toggleable modifier, so it
      // has to be asked for again.
      CheckboxBox(
        model,
        Modifier.clearAndSetSemantics {}.minimumInteractiveComponentSize(),
        colors,
        interactive = false,
      )
      Spacer(Modifier.width(8.dp))
      // One line, truncated: a narrower `width` shortens the label instead of overflowing.
      Text(
        modifier =
          Modifier.onGloballyPositioned { where ->
            val row = where.parentLayoutCoordinates
            model.recordLabelBox(
              if (row == null) {
                "none"
              } else {
                // In dp, rounded to 1/100.
                val fromMiddle =
                  row.localPositionOf(where, Offset.Zero).y +
                    where.size.height / 2f - row.size.height / 2f
                val room = (row.size.height - where.size.height).toFloat()
                fun dp(value: Float): String =
                  ((with(density) { value.toDp().value } * 100f).roundToInt() / 100f)
                    .toString()
                "${dp(fromMiddle)},${dp(room)}"
              },
            )
          },
        text = label,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.bodyLarge,
      )
    }
  }
}

/**
 * [interactive] decides who owns the tap. A bare box does. A labelled box is handed `null`
 * callbacks, Material 3's way to say "draw it, do not make it actionable", because the row
 * around it carries the toggle.
 */
@Composable
private fun CheckboxBox(
  model: CheckboxModel,
  modifier: Modifier,
  colors: CheckboxColors,
  interactive: Boolean,
) {
  if (model.indeterminate) {
    TriStateCheckbox(
      state =
        when {
          model.displayed -> ToggleableState.On
          else -> ToggleableState.Indeterminate
        },
      onClick = if (interactive) ({ model.press() }) else null,
      modifier = modifier,
      enabled = model.enabled,
      colors = colors,
    )
  } else {
    Checkbox(
      checked = model.displayed,
      onCheckedChange = if (interactive) ({ requested -> model.press(requested) }) else null,
      modifier = modifier,
      enabled = model.enabled,
      colors = colors,
    )
  }
}
