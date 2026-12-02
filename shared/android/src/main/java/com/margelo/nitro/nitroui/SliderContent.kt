package com.margelo.nitro.nitroui

import android.app.Activity
import android.view.Choreographer
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.gestures.GestureCancellationException
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.util.fastAny
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import com.margelo.nitro.nitroui.core.NitroUiControlledValue
import com.margelo.nitro.nitroui.core.NitroUiModel
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

// The Slider's model and Compose content, shared by the React Native and NitroUI hosts.

// The Slider component: Material 3 `Slider` with the drag owned natively. Must stay in
// this package, which the generated view manager imports with a wildcard.

/**
 * The frame ticker a drag uses, so at most one `onValueChange` is emitted per frame. An
 * interface so that JVM tests can drive a drag without a `Choreographer`.
 */
internal interface NitroUiFramePump {
  /** Ask for the next frame. Calling it twice is one callback, not two. */
  fun start(
    onFrame: () -> Unit,
  )

  /** Stop asking. After this, [isArmed] is false and no callback is outstanding. */
  fun stop()

  /** Whether [start] has run without a [stop]. Readable from any thread. */
  val isArmed: Boolean
}

/** A `Choreographer` frame callback is one-shot, so a drag re-posts it on every sample. */
internal class ChoreographerFramePump : NitroUiFramePump {
  private val frameCallback = Choreographer.FrameCallback { onFrame?.invoke() }

  private var onFrame: (() -> Unit)? = null

  @Volatile private var armed = false

  override val isArmed: Boolean
    get() = armed

  override fun start(
    onFrame: () -> Unit,
  ) {
    this.onFrame = onFrame
    armed = true
    Choreographer.getInstance().postFrameCallback(frameCallback)
  }

  override fun stop() {
    armed = false
    Choreographer.getInstance().removeFrameCallback(frameCallback)
  }
}

internal class SliderModel(
  private val pump: NitroUiFramePump = ChoreographerFramePump(),
) : NitroUiModel() {
  var displayed by mutableStateOf(0.0)

  var enabled by mutableStateOf(true)

  /** ARGB `processColor` int of the thumb and filled track, or `null` for the scheme's. */
  var tintColor by mutableStateOf<Int?>(null)

  var accessibilityLabel by mutableStateOf<String?>(null)

  var minimumValue by mutableStateOf(0.0)
  var maximumValue by mutableStateOf(1.0)
  var step by mutableStateOf(0.0)

  var sizingKey = ""

  /** Event-count handshake. Not observed: it drives [displayed], never renders. */
  val state = NitroUiControlledValue<Double>(0.0)

  var defaultValue: Double? = null
  var didApplyDefault = false

  var onChange: ((Double, Double) -> Unit)? = null
  var onSlidingStart: ((Double, Double) -> Unit)? = null
  var onSlidingComplete: ((Double, Double) -> Unit)? = null

  // The un-emitted drag sample lives in `state.unreported`, so a React write cannot
  // overtake it.

  var dragging = false

  /**
   * Bumped when a drag is abandoned, so work queued for it (the test drag's posted moves)
   * can tell that it is stale and stop.
   */
  var dragGeneration = 0
    private set

  /** Made once: [dragTo] hands it to the pump on every sample. */
  private val onFrame: () -> Unit = { deliverUnreported() }

  fun quantize(raw: Double): Double =
    NitroUiSliderValue.quantize(raw, minimumValue, maximumValue, step)

  /**
   * The `steps` to give Material: stops between the endpoints, so n whole steps is n - 1.
   * 0 (continuous) when the range does not end on a step; [quantize] then applies the step.
   */
  fun steppedTicks(): Int {
    val division = NitroUiSliderValue.division(minimumValue, maximumValue, step) ?: return 0
    if (!division.endsOnStep || division.wholeSteps < 1) {
      return 0
    }
    return maxOf(0, division.wholeSteps.toInt() - 1)
  }

  fun stepped(
    from: Double,
    up: Boolean,
  ): Double = NitroUiSliderValue.stepped(from, up, minimumValue, maximumValue, step)

  /**
   * A screen reader's adjust action. Only the direction is taken from [target], against
   * [publishedProgress]: the semantics node can be a frame behind [displayed]. The
   * destination is [stepped], because Material's stride of a twentieth of the range can
   * quantise back to the start. Emits start, change and complete; returns whether it moved.
   */
  fun accessibilityStepToward(
    target: Double,
    publishedProgress: Double = displayed,
  ): Boolean {
    if (!enabled) {
      return false
    }
    val from = displayed
    val shown = asPublishedProgress(publishedProgress)
    val up =
      when {
        target > shown -> true
        target < shown -> false
        else -> return false
      }
    val to = stepped(from, up)
    if (to == from) {
      return false
    }
    if (dragging) {
      // A finger already owns the open drag. Make this a sample of it: a second begin/end
      // pair would report a complete while the thumb is still held.
      dragTo(to)
      return true
    }
    beginDrag()
    dragTo(to)
    endDrag()
    return true
  }

  // The semantics node publishes progress as a `Float`, and the reader's target is computed
  // from that. Compare in the same space: 0.3 through a `Float` is 0.30000001, which
  // against the `Double` 0.3 would read as a step up.
  private fun asPublishedProgress(
    displayed: Double,
  ): Double = displayed.toFloat().toDouble()

  val isFramePumpArmed: Boolean
    get() = pump.isArmed

  // Written on the UI thread by the test probe and read from JS, hence `@Volatile`.
  @Volatile var accessibilityStepReport: String = ""

  var accessibilityStepCount = 0

  /**
   * Opens a drag and reports the value it began from. Called on touch-down, and by [dragTo]
   * for a value that arrives without a touch (a keyboard step).
   */
  fun beginDrag() {
    if (dragging) {
      return
    }
    dragging = true
    startFramePump()
    onSlidingStart?.invoke(displayed, state.nativeEvents.toDouble())
  }

  /** Displays the quantised value at once; the change is emitted on the next frame. */
  fun dragTo(raw: Double) {
    if (!dragging) {
      beginDrag()
    }
    val value = quantize(raw)
    displayed = value
    state.unreported = value
    startFramePump()
  }

  /**
   * Ends the drag and delivers the final value. Idempotent: Material's
   * `onValueChangeFinished` and the press watcher can both call it for one gesture.
   */
  fun endDrag() {
    if (!dragging) {
      return
    }
    deliverUnreported()
    dragging = false
    stopFramePump()
    onSlidingComplete?.invoke(displayed, state.nativeEvents.toDouble())
  }

  /** Abandons a drag without reporting it: the view is being recycled or dropped. */
  fun cancelDrag() {
    state.unreported = null
    dragging = false
    stopFramePump()
    dragGeneration++
  }

  private fun startFramePump() {
    pump.start(onFrame)
  }

  private fun stopFramePump() {
    pump.stop()
  }

  // The frame tick: one event for everything since the last one. Writes no observed state
  // ([displayed] was written at sample time), so no apply notification is needed.
  private fun deliverUnreported() {
    val value = state.unreported ?: return
    state.unreported = null
    // `user()` increments the event count JS echoes back, so call it once per emitted event.
    val eventCount = state.user(value)
    onChange?.invoke(value, eventCount.toDouble())
  }

  override fun reset() {
    cancelDrag()
    displayed = 0.0
    enabled = true
    tintColor = null
    accessibilityLabel = null
    minimumValue = 0.0
    maximumValue = 1.0
    step = 0.0
    sizingKey = ""
    state.displayed = 0.0
    state.js = null
    state.unreported = null
    state.nativeEvents = 0
    state.jsEvents = 0
    defaultValue = null
    didApplyDefault = false
    onChange = null
    onSlidingStart = null
    onSlidingComplete = null
  }
}

/**
 * Slider colours per (colour scheme, tint). Process-wide because every hosted control is
 * its own composition, and `SliderDefaults.colors(...)` builds a new object per call.
 */
private object SliderColorsCache {
  private const val MAX_TINTED_ENTRIES = 8

  private var scheme: ColorScheme? = null
  private var untinted: SliderColors? = null
  private var tinted: HashMap<Int, SliderColors>? = null

  @Synchronized
  fun get(
    scheme: ColorScheme,
    tint: Int?,
  ): SliderColors? {
    adopt(scheme)
    return if (tint == null) untinted else tinted?.get(tint)
  }

  @Synchronized
  fun put(
    scheme: ColorScheme,
    tint: Int?,
    colors: SliderColors,
  ) {
    adopt(scheme)
    if (tint == null) {
      untinted = colors
      return
    }
    val entries = tinted ?: HashMap<Int, SliderColors>().also { tinted = it }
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
private fun sliderColors(tint: Int?): SliderColors {
  val scheme = MaterialTheme.colorScheme
  SliderColorsCache.get(scheme, tint)?.let { cached -> return cached }
  val built =
    if (tint != null) {
      // The thumb and filled track are the closest analogue of iOS `.tint()`.
      SliderDefaults.colors(
        thumbColor = ComposeColor(tint),
        activeTrackColor = ComposeColor(tint),
      )
    } else {
      SliderDefaults.colors()
    }
  SliderColorsCache.put(scheme, tint, built)
  return built
}


@Composable
private fun SliderTrack(
  model: SliderModel,
  enabled: Boolean,
  colors: SliderColors,
) {
  val displayed = model.displayed
  val label = model.accessibilityLabel
  val range = trackRange(model.minimumValue, model.maximumValue)
  val ticks = model.steppedTicks()
  // One `SliderState` per (steps, range): `rememberSliderState` never re-keys, so it would
  // keep the old track after a `step` or range change. Created here, not inside the `Box`,
  // because the press watcher on the `Box`'s modifier reads it.
  val sliderState = remember(ticks, range) { SliderState(displayed.toFloat(), ticks, range) }
  sliderState.value = displayed.toFloat()
  // One accessibility node whose progress action is native's. Material's own `setProgress`
  // would be a second node with a different rule. Material publishes no progress range,
  // and the accessibility delegate needs one to compute a scroll target, so it is stated.
  Box(
    modifier =
      Modifier.sliderPressWatcher(
        model = model,
        state = sliderState,
        enabled = enabled,
      )
        .clearAndSetSemantics {
          if (label != null) {
            contentDescription = label
          }
          progressBarRangeInfo = ProgressBarRangeInfo(displayed.toFloat(), range, ticks)
          // Compare against the progress this node published: a press can arrive before
          // Compose republishes it.
          setProgress { target ->
            model.accessibilityStepToward(target.toDouble(), publishedProgress = displayed)
          }
          // The clear also removed Material's `disabled()`, so restate it.
          if (!enabled) {
            disabled()
          }
        },
  ) {
    Slider(
      state = sliderState,
      onValueChange = { position -> model.dragTo(position.toDouble()) },
      enabled = enabled,
      // Material calls this after the last value of a gesture it took, tap or drag.
      onValueChangeFinished = { model.endDrag() },
      colors = colors,
    )
  }
}

/**
 * Reports a gesture for every touch, including one that never moves the thumb: Material
 * has no drag-start callback and calls `onValueChange` only when the value changes. The
 * down is read on the Initial pass, before Material handles it; the up on the Final pass.
 * Nothing is consumed.
 */
@Composable
private fun Modifier.sliderPressWatcher(
  model: SliderModel,
  state: SliderState,
  enabled: Boolean,
): Modifier {
  if (!enabled) {
    // Material removes its own gesture modifiers when disabled. Removing this one mid-drag
    // cancels the loop below, so `afterUpdate` closes that drag.
    return this
  }
  // [SliderTrack] makes a new `SliderState` when the step or range changes; read the
  // current one.
  val latestState = rememberUpdatedState(state)
  val scope = rememberCoroutineScope()
  // `model` never changes for the life of the view, so the block is installed once.
  return this.pointerInput(model) {
    awaitEachGesture {
      try {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        model.beginDrag()
        var pointersDown = true
        while (pointersDown) {
          val event = awaitPointerEvent(PointerEventPass.Final)
          // Until every pointer is up: a second finger joining and leaving does not end
          // the gesture.
          pointersDown = event.changes.fastAny { change -> change.pressed }
        }
        // Material queues drag events and applies them after this pointer pass, so the last
        // value may not have been applied yet. A drag Material took is ended by its own
        // `onValueChangeFinished`. Otherwise the end is dispatched (not `.immediate`) so it
        // lands behind anything Material has queued; `endDrag` is idempotent.
        if (!latestState.value.isDragging) {
          scope.launch(Dispatchers.Main) { model.endDrag() }
        }
      } catch (taken: GestureCancellationException) {
        // A takeover by a parent or an `ACTION_CANCEL` arrives as a release and is handled
        // above. This is a cancellation from inside pointer input: close the reported
        // gesture, and rethrow because `awaitEachGesture` recovers the stream.
        model.endDrag()
        throw taken
      }
    }
  }
}

/** A valid, non-empty range: Material divides by its width, and an empty one gives NaN. */
private fun trackRange(
  minimum: Double,
  maximum: Double,
): ClosedFloatingPointRange<Float> {
  if (!minimum.isFinite() || !maximum.isFinite()) {
    return 0f..1f
  }
  val low = minOf(minimum, maximum).toFloat()
  val high = maxOf(minimum, maximum).toFloat()
  if (!low.isFinite() || !high.isFinite()) {
    return 0f..1f
  }
  if (high > low) {
    return low..high
  }
  val widened = low + 1f
  return if (widened.isFinite()) low..widened else 0f..1f
}

@Composable
internal fun SliderContent(model: SliderModel) {
  // The dragged value is read only inside [SliderTrack], so a drag frame recomposes
  // just that composable.
  SliderTrack(
    model = model,
    enabled = model.enabled,
    colors = sliderColors(model.tintColor),
  )
}
