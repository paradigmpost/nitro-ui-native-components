package com.margelo.nitro.slider

import android.view.Choreographer
import com.margelo.nitro.slider.core.NitroUiControlledValue
import com.margelo.nitro.slider.core.NitroUiModel

// The Slider's state and drag rules. [SliderHost] draws it with a Material Components `Slider`.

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
    // Remove first: a callback posted twice would run twice in one frame.
    Choreographer.getInstance().removeFrameCallback(frameCallback)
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
  /** Called whenever [displayed] changes, so the view moves its thumb. */
  var onDisplayedChange: (() -> Unit)? = null

  /** The value on screen. A drag writes it at sample time, before it is emitted. */
  var displayed = 0.0
    set(value) {
      if (field == value) return
      field = value
      onDisplayedChange?.invoke()
    }

  var enabled = true

  /** ARGB `processColor` int of the thumb and filled track, or `null` for the theme's. */
  var tintColor: Int? = null

  var accessibilityLabel: String? = null

  var minimumValue = 0.0
  var maximumValue = 1.0
  var step = 0.0

  /** Event-count handshake. It drives [displayed]. */
  val state = NitroUiControlledValue<Double>(0.0)

  var defaultValue: Double? = null
  var didApplyDefault = false

  var onChange: ((Double, Double) -> Unit)? = null
  var onSlidingStart: ((Double, Double) -> Unit)? = null
  var onSlidingComplete: ((Double, Double) -> Unit)? = null

  // The un-emitted drag sample lives in `state.unreported`, so a React write cannot
  // overtake it.

  var dragging = false

  /** Made once: [dragTo] hands it to the pump on every sample. */
  private val onFrame: () -> Unit = { deliverUnreported() }

  fun quantize(raw: Double): Double =
    NitroUiSliderValue.quantize(raw, minimumValue, maximumValue, step)

  /**
   * Whether the platform slider can draw this range's steps itself: only when the range ends on
   * a step. Otherwise it stays continuous and [quantize] applies the step.
   */
  val isStepped: Boolean
    get() {
      val division = NitroUiSliderValue.division(minimumValue, maximumValue, step) ?: return false
      return division.endsOnStep && division.wholeSteps >= 1
    }

  fun stepped(
    from: Double,
    up: Boolean,
  ): Double = NitroUiSliderValue.stepped(from, up, minimumValue, maximumValue, step)

  /**
   * A screen reader's set-progress action. Only the direction is taken from [target]: the
   * destination is [stepped], because a stride of a fraction of the range can quantise back to
   * the start. Returns whether it moved.
   */
  fun accessibilityStepToward(target: Double): Boolean {
    // Compare in the `Float` space the node published its progress in: 0.3 through a `Float`
    // is 0.30000001, which against the `Double` 0.3 would read as a step up.
    val shown = displayed.toFloat().toDouble()
    val up =
      when {
        target > shown -> true
        target < shown -> false
        else -> return false
      }
    return accessibilityStep(up)
  }

  /**
   * A screen reader's scroll (adjust) action: the next legal value up or down. Emits start,
   * change and complete; returns whether it moved.
   */
  fun accessibilityStep(up: Boolean): Boolean {
    if (!enabled) {
      return false
    }
    val from = displayed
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

  val isFramePumpArmed: Boolean
    get() = pump.isArmed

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
   * Ends the drag and delivers the final value. Idempotent: the slider's stop-tracking callback
   * and the host's touch watcher can both call it for one gesture.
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
  }

  private fun startFramePump() {
    pump.start(onFrame)
  }

  private fun stopFramePump() {
    pump.stop()
  }

  // The frame tick: one event for everything since the last one. [displayed] was written at
  // sample time, so nothing is redrawn here.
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
