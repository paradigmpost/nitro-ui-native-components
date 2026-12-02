@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.margelo.nitro.nitroui

import android.content.Context
import com.margelo.nitro.nitroui.core.asFunction
import com.margelo.nitro.core.Callback
import android.app.Activity
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.TextPaint
import android.view.View
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ScrollField
import androidx.compose.material3.ScrollFieldColors
import androidx.compose.material3.ScrollFieldState
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TimePickerState
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberScrollFieldState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.facebook.react.uimanager.ThemedReactContext
import com.margelo.nitro.core.NullType
import com.margelo.nitro.nitroui.core.NitroComposeHost
import com.margelo.nitro.nitroui.core.NuiWheelRow
import com.margelo.nitro.nitroui.core.nuiOwnVerticalDrags
import com.margelo.nitro.nitroui.core.nuiReportAtWheelRest
import com.margelo.nitro.nitroui.core.nuiWheelColors
import com.margelo.nitro.nitroui.core.NitroUiControlledValue
import com.margelo.nitro.nitroui.core.NitroUiModel
import com.margelo.nitro.nitroui.core.NitroUiPerf
import com.margelo.nitro.nitroui.core.NitroUiSizing
import com.margelo.nitro.views.RecyclableView
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

// The model and content are in `shared/android/.../DatePickerContent.kt`, in this same package.

private class DatePickerHost(
  context: ThemedReactContext,
  activity: Activity?,
  model: DatePickerModel,
) : NitroComposeHost<DatePickerModel>(context, activity, model) {
  /** A `<Host>` may compose this control: whichever composition shows a dialog closes it. */
  override val isHostable: Boolean
    get() = true

  val ui = DatePickerUi(model, context)

  @Composable
  override fun Component(model: DatePickerModel) {
    DatePickerContent(ui)
  }
}

class HybridNitroUiDatePicker(
  reactContext: ThemedReactContext,
) : HybridNitroUiDatePickerSpec(), RecyclableView {
  private val model = DatePickerModel()

  private val mainHandler = Handler(Looper.getMainLooper())
  private val host = DatePickerHost(reactContext, reactContext.currentActivity, model)

  override val view: View
    get() = host

  init {
    host.wantsContentSize = true
    // `compact`, the default, is intrinsic; the `variant` setter changes the policy.
    host.sizingPolicy = NitroUiSizing.POLICY_INTRINSIC
    // A backstop: fallbacks are normally declared at package init.
    declareFallback()
  }

  companion object : HybridNitroUiDatePickerSpec.Companion {
    /** Must match the name in the generated C++ and in the generated manager's `getName()`. */
    private const val SIZING_COMPONENT_NAME = "NitroUiDatePicker"

    /**
     * The size used before anything has been measured, in dp: a `compact` `date` field. The
     * height is Material's 48 dp minimum touch target. Fallbacks are keyed by component, so
     * the other configurations are corrected after their first measure.
     */
    private const val FALLBACK_WIDTH_DP = 131.0
    private const val FALLBACK_HEIGHT_DP = 48.0

    private val fallbackDeclared = AtomicBoolean(false)

    /**
     * One JNI call per process. Called at package init, because Fabric can measure before this
     * class is first instantiated, and from `init` as a backstop, on a different thread.
     */
    internal fun declareFallback() {
      if (!fallbackDeclared.compareAndSet(false, true)) {
        return
      }
      NitroUiSizing.setFallback(
        SIZING_COMPONENT_NAME,
        FALLBACK_WIDTH_DP,
        FALLBACK_HEIGHT_DP,
        NitroUiSizing.POLICY_INTRINSIC,
      )
    }
  }

  // MARK: - Props
  // Setters only store and mark dirty; everything is applied in `afterUpdate()`.

  override var valueMillis: Variant_NullType_Double
    get() =
      model.state.js?.let {
        // The clamped instant, not the number React sent.
        Variant_NullType_Double.Second(model.clamp(it))
      } ?: Variant_NullType_Double.First(NullType.NULL)
    set(next) {
      // `afterUpdate()` applies it: the bounds may arrive later in the same batch.
      model.state.js = next.asSecondOrNull()
    }

  override var defaultValueMillis: Double
    get() = model.defaultValueMillis
    set(next) {
      // Stored raw: it has to be clamped against bounds that may arrive after it.
      model.defaultValueMillis = next
    }

  override var mostRecentEventCount: Double
    get() = model.state.jsEvents.toDouble()
    set(next) {
      model.state.jsEvents = next.toInt()
    }

  override var mode: String
    get() = model.mode
    set(next) {
      if (next == model.mode) {
        return
      }
      model.mode = next
      // Changes the size; Compose's own measure pass reports it.
      host.markDirty()
    }

  override var variant: String
    get() = model.variant
    set(next) {
      if (next == model.variant) {
        return
      }
      model.variant = next
      host.markDirty()
      // The sizing policy follows the variant: the field is intrinsic, the pickers fill the width.
      host.sizingPolicy =
        if (next == "compact") {
          NitroUiSizing.POLICY_INTRINSIC
        } else {
          NitroUiSizing.POLICY_FILL_WIDTH
        }
    }

  override var minimumMillis: Variant_NullType_Double
    get() =
      model.minimum?.let { Variant_NullType_Double.Second(it) }
        ?: Variant_NullType_Double.First(NullType.NULL)
    set(next) {
      val raw = next.asSecondOrNull()
      if (raw == model.minimum) {
        return
      }
      // Can move the displayed instant, which `afterUpdate()` applies. Not a size change.
      model.minimum = raw
      host.markDirty()
    }

  override var maximumMillis: Variant_NullType_Double
    get() =
      model.maximum?.let { Variant_NullType_Double.Second(it) }
        ?: Variant_NullType_Double.First(NullType.NULL)
    set(next) {
      val raw = next.asSecondOrNull()
      if (raw == model.maximum) {
        return
      }
      model.maximum = raw
      host.markDirty()
    }

  override var disabled: Boolean
    get() = !model.enabled
    set(next) {
      val enabled = !next
      if (enabled == model.enabled) {
        return
      }
      model.enabled = enabled
      host.markDirty()
    }

  override var tintColor: Variant_NullType_Double
    get() =
      model.tintColor?.let { Variant_NullType_Double.Second(it.toDouble()) }
        ?: Variant_NullType_Double.First(NullType.NULL)
    set(next) {
      val raw = next.asSecondOrNull()
      // `processColor` hands back the ARGB int as a double. `toLong()` keeps the bit pattern;
      // `Double.toInt()` saturates, so an opaque colour would become `Int.MAX_VALUE`.
      val argb = if (raw != null && raw.isFinite()) raw.toLong().toInt() else null
      if (argb == model.tintColor) {
        return
      }
      model.tintColor = argb
      host.markDirty()
    }

  override var testID: Variant_NullType_String
    get() =
      (host.tag as String?)?.let { Variant_NullType_String.Second(it) }
        ?: Variant_NullType_String.First(NullType.NULL)
    // The view tag is what testID matchers read.
    set(next) {
      host.tag = next.asSecondOrNull()
    }

  override var accessibilityLabel: Variant_NullType_String
    get() =
      model.accessibilityLabel?.let { Variant_NullType_String.Second(it) }
        ?: Variant_NullType_String.First(NullType.NULL)
    set(next) {
      val label = next.asSecondOrNull()
      if (label == model.accessibilityLabel) {
        return
      }
      // The label is on the control's semantics node, so a change needs a commit.
      model.accessibilityLabel = label
      host.markDirty()
    }

  override var nuiPerfId: Variant_NullType_Double
    get() =
      if (host.perfInstanceId == NitroUiPerf.NO_INSTANCE) {
        Variant_NullType_Double.First(NullType.NULL)
      } else {
        Variant_NullType_Double.Second(host.perfInstanceId.toDouble())
      }
    set(next) {
      val raw = next.asSecondOrNull()
      host.perfInstanceId = if (raw != null && raw.isFinite()) raw.toInt() else NitroUiPerf.NO_INSTANCE
    }

  override var nuiSizingKey: String
    get() = model.sizingKey
    set(next) {
      if (next == model.sizingKey) {
        return
      }
      model.sizingKey = next
      // A new key needs a fresh measure and a report, even if the size is unchanged.
      host.noteSizingKeyChanged()
    }

  override var nuiSizingId: Double
    get() = host.sizingInstanceId.toDouble()
    set(next) {
      host.sizingInstanceId = if (next.isFinite()) next.toLong() else NitroUiSizing.NO_INSTANCE
    }

  override var onValueChange: Callback<(Double, Double) -> Unit>? = null
    set(next) {
      field = next
      val nextFunction = next?.asFunction()
      model.onChange = nextFunction
    }

  // MARK: - Lifecycle

  override fun afterUpdate() {
    val minimum = model.minimum
    val maximum = model.maximum
    // Only a batch that moves the shown instant may move the time wheels.
    val shownBefore = model.displayed
    // The props of one batch arrive in any order, so they are interpreted here.
    model.state.js?.let { js ->
      val clamped = model.clamp(js)
      if (clamped != js) {
        model.state.js = clamped
      }
    }
    if (model.state.js == null && !model.didApplyDefault) {
      model.didApplyDefault = true
      val seeded = model.clamp(model.defaultValueMillis)
      if (seeded != model.displayed) {
        model.state.displayed = seeded
        model.displayed = seeded
        host.markDirty()
      }
    }
    // The handshake decides whether React's instant wins over what the user just picked.
    if (model.state.reconcile()) {
      model.displayed = model.clamp(model.state.displayed)
      host.markDirty()
    }
    // Bounds that arrived after the displayed instant can leave it outside them.
    val shown = model.clamp(model.state.displayed)
    if (shown != model.displayed) {
      model.state.displayed = shown
      model.displayed = shown
      host.markDirty()
    }
    // A disabled control keeps no dialog open. Done here because the `disabled` setter
    // only changes `enabled`, and no prop carries the open flag.
    if (!model.enabled && model.presented) {
      model.setPresented(false)
    }
    // The wheels are not painted from `displayed`, so they have to be told.
    if (model.displayed != shownBefore) {
      host.ui.seatTimeDrumsFromModel()
    }
    // A batch can move the displayed instant with no rendered change; keep the report current.
    model.publishReport()
    host.commit()
  }

  override fun prepareForRecycle() {
    host.tag = null
    // The wheel states belonged to the composition that is ending.
    host.ui.timeHourDrum = null
    host.ui.timeMinuteDrum = null
    host.ui.timePeriodDrum = null
    host.ui.timeActive = null
    host.ui.timeDrumScope = null
    host.ui.timePushed = null
    // Reset the policy here: the `variant` setter returns early when the next mount asks
    // for the default variant, which the model reset below restores.
    host.sizingPolicy = NitroUiSizing.POLICY_INTRINSIC
    // Resets the model, which closes an open dialog, and releases the sizing instance.
    host.prepareForRecycle()
  }

  override fun onDropView() {
    model.onChange = null
    host.ui.timeHourDrum = null
    host.ui.timeMinuteDrum = null
    host.ui.timePeriodDrum = null
    host.ui.timeActive = null
    host.ui.timeDrumScope = null
    host.ui.timePushed = null
    // `drop()` disposes the composition, and a `Dialog` it composed closes with it.
    model.setPresented(false)
    host.drop()
  }

  // MARK: - Methods

  /** The size Compose measured, from the host's cache. Safe on the JS thread. */
  override fun measureContent(): NitroUiDatePickerSize {
    val size = host.contentSize ?: return NitroUiDatePickerSize(0.0, 0.0)
    return NitroUiDatePickerSize(size.width, size.height)
  }

  /** Test-only: one selection through the real interaction path. */
  override fun nuiTestSelect(
    year: Double,
    month: Double,
    day: Double,
    hour: Double,
    minute: Double,
  ) {
    // The model is UI-thread state: run inline when already there, post otherwise. Never
    // wait: JS must not block on the UI thread.
    runOnUi {
      val target = model.resolveTestSelection(year, month, day, hour, minute)
      // The time wheel has nothing to press: the hook asks for a roll, and the rest at
      // its end emits.
      if (model.mode == "time" && model.variant == "wheel" && model.enabled) {
        val pair = timeOfDayOf(model, target)
        timeWheelRequestSerial += 1
        model.timeWheelRequest = TimeWheelRequest(pair.first, pair.second, timeWheelRequestSerial)
      } else {
        model.applyUserSelection(target)
      }
    }
  }

  private var timeWheelRequestSerial = 0

  /** Open the `compact` field's dialog, through the same entry point the press uses. */
  override fun nuiTestPresent() {
    runOnUi { performTestPresent() }
  }

  /** Safe from any thread. */
  override fun nuiTestStateReport(): String = model.readReport()

  /** Run [action] on this view's UI thread, now if already there, queued otherwise. */
  private inline fun runOnUi(crossinline action: () -> Unit) {
    if (Looper.myLooper() == Looper.getMainLooper()) {
      action()
      return
    }
    mainHandler.post { action() }
  }

  private fun performTestPresent() {
    // Only an enabled `compact` field has a dialog to open.
    if (!model.enabled || model.variant != "compact") {
      return
    }
    model.setPresented(true)
  }
}
