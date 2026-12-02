package com.margelo.nitro.nitroui

import com.margelo.nitro.nitroui.core.asFunction
import com.margelo.nitro.core.Callback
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
import com.facebook.react.uimanager.ThemedReactContext
import com.margelo.nitro.core.NullType
import com.margelo.nitro.nitroui.core.NitroComposeHost
import com.margelo.nitro.nitroui.core.NitroUiControlledValue
import com.margelo.nitro.nitroui.core.NitroUiModel
import com.margelo.nitro.nitroui.core.NitroUiPerf
import com.margelo.nitro.nitroui.core.NitroUiSizing
import com.margelo.nitro.views.RecyclableView
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

// The model and content are in `shared/android/.../SliderContent.kt`, in this same package.

private class SliderHost(
  context: ThemedReactContext,
  activity: Activity?,
  model: SliderModel,
) : NitroComposeHost<SliderModel>(context, activity, model) {
  private val systemAccessibility =
    context.getSystemService(AccessibilityManager::class.java)

  // The accessibility test probe turns Compose semantics on with no reader connected, and
  // `AccessibilityManager` throws for an event sent while accessibility is off.
  override fun requestSendAccessibilityEvent(
    child: View,
    event: AccessibilityEvent,
  ): Boolean {
    if (systemAccessibility?.isEnabled != true) {
      return false
    }
    return super.requestSendAccessibilityEvent(child, event)
  }

  override val isHostable: Boolean
    get() = true

  @Composable
  override fun Component(model: SliderModel) {
    SliderContent(model)
  }
}

class HybridNitroUiSlider(
  reactContext: ThemedReactContext,
) : HybridNitroUiSliderSpec(), RecyclableView {

  private val model = SliderModel()
  private val host = SliderHost(reactContext, reactContext.currentActivity, model)

  override val view: View
    get() = host

  init {
    host.wantsContentSize = true
    host.sizingPolicy = NitroUiSizing.POLICY_FILL_WIDTH
    // A backstop: the fallback is normally declared at startup, before any view exists.
    declareFallback()
  }

  companion object : HybridNitroUiSliderSpec.Companion {
    // Must match the component name in the generated view manager.
    private const val SIZING_COMPONENT_NAME = "NitroUiSlider"

    // The size before anything is measured, in dp. Material's `Slider` measures 48 dp tall
    // (its touch target). The width is used only under an unbounded parent, where it is
    // the width the Slider draws at.
    private const val FALLBACK_WIDTH_DP = 328.0
    private const val FALLBACK_HEIGHT_DP = 48.0

    private val fallbackDeclared = AtomicBoolean(false)

    // Called at package init, before Fabric can measure, and again from `init`.
    internal fun declareFallback() {
      if (!fallbackDeclared.compareAndSet(false, true)) {
        return
      }
      NitroUiSizing.setFallback(
        SIZING_COMPONENT_NAME,
        FALLBACK_WIDTH_DP,
        FALLBACK_HEIGHT_DP,
        NitroUiSizing.POLICY_FILL_WIDTH,
      )
    }
  }

  // MARK: - Props
  // Setters only store and mark dirty; everything is applied in `afterUpdate()`.

  override var value: Variant_NullType_Double
    get() =
      model.state.js?.let { Variant_NullType_Double.Second(it) }
        ?: Variant_NullType_Double.First(NullType.NULL)
    set(next) {
      // Not visual by itself: `displayed` follows in `afterUpdate()`, once JS has caught up.
      model.state.js = next.asSecondOrNull()
    }

  override var defaultValue: Variant_NullType_Double
    get() =
      model.defaultValue?.let { Variant_NullType_Double.Second(it) }
        ?: Variant_NullType_Double.First(NullType.NULL)
    set(next) {
      // Stored raw: the range to quantise against may arrive in the same batch, in any order.
      model.defaultValue = next.asSecondOrNull()
    }

  override var mostRecentEventCount: Double
    get() = model.state.jsEvents.toDouble()
    set(next) {
      model.state.jsEvents = next.toInt()
    }

  override var minimumValue: Double
    get() = model.minimumValue
    set(next) {
      if (next == model.minimumValue) {
        return
      }
      model.minimumValue = next
      host.markDirty()
    }

  override var maximumValue: Double
    get() = model.maximumValue
    set(next) {
      if (next == model.maximumValue) {
        return
      }
      model.maximumValue = next
      host.markDirty()
    }

  override var step: Double
    get() = model.step
    set(next) {
      if (next == model.step) {
        return
      }
      model.step = next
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
      // `processColor` passes the ARGB int as a double. `toLong()` keeps the bit pattern;
      // `Double.toInt()` saturates, turning an opaque colour into `Int.MAX_VALUE`.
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
      model.sizingKey = next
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

  override var onSlidingStart: Callback<(Double, Double) -> Unit>? = null
    set(next) {
      field = next
      val nextFunction = next?.asFunction()
      model.onSlidingStart = nextFunction
    }

  override var onSlidingComplete: Callback<(Double, Double) -> Unit>? = null
    set(next) {
      field = next
      val nextFunction = next?.asFunction()
      model.onSlidingComplete = nextFunction
    }

  // MARK: - Lifecycle

  override fun afterUpdate() {
    // Value, range and step can arrive in one batch in any order, so quantise only here.
    model.state.js?.let { js ->
      val quantised = model.quantize(js)
      if (quantised != js) {
        model.state.js = quantised
      }
    }
    if (model.state.js == null && !model.didApplyDefault) {
      model.defaultValue?.let { default ->
        model.didApplyDefault = true
        val seeded = model.quantize(default)
        model.state.displayed = seeded
        model.displayed = seeded
        host.markDirty()
      }
    }
    if (model.state.reconcile()) {
      model.displayed = model.state.displayed
      host.markDirty()
    }
    // A range or step change can leave the shown value outside the range.
    val shown = model.quantize(model.state.displayed)
    if (shown != model.state.displayed) {
      model.state.displayed = shown
      model.displayed = shown
      host.markDirty()
    }
    // Disabling removes the gesture modifiers, which cancels an open drag without any end
    // callback. Close it here, last, so the app hears the value before the end.
    if (!model.enabled && model.dragging) {
      model.endDrag()
    }
    host.commit()
  }

  override fun prepareForRecycle() {
    host.tag = null
    // The host clears the perf id itself, after marking; the model's reset cancels any drag.
    host.prepareForRecycle()
  }

  override fun onDropView() {
    model.cancelDrag()
    model.onChange = null
    model.onSlidingStart = null
    model.onSlidingComplete = null
    host.drop()
  }

  // MARK: - Methods

  // Reads the host's cached size and never calls into Compose, so it is safe on the JS thread.
  override fun measureContent(): NitroUiSliderSize {
    val size = host.contentSize ?: return NitroUiSliderSize(0.0, 0.0)
    return NitroUiSliderSize(size.width, size.height)
  }

  // Test-only. `msPerStep` 0 runs every move in one main-thread turn, so no frame can
  // pass between them; a positive value lets frames pass between moves.
  override fun nuiTestDrag(
    to: Double,
    steps: Double,
    msPerStep: Double,
  ) {
    android.os.Handler(android.os.Looper.getMainLooper()).post {
      runTestDrag(to, maxOf(1, steps.toInt()), maxOf(0.0, msPerStep))
    }
  }

  private fun runTestDrag(
    to: Double,
    steps: Int,
    msPerStep: Double,
  ) {
    // Material does not call `onValueChange` when disabled, so a simulated drag must not either.
    if (!model.enabled) {
      return
    }
    // Every queued step checks this: a test that unmounts mid-drag must not leave the
    // drag running into whatever instance is mounted next.
    val generation = model.dragGeneration
    val current = { model.dragGeneration == generation }
    val from = model.displayed
    val handler = android.os.Handler(android.os.Looper.getMainLooper())
    model.beginDrag()
    for (index in 1..steps) {
      val fraction = index.toDouble() / steps.toDouble()
      val move = {
        if (current()) {
          model.dragTo(from + (to - from) * fraction)
        }
      }
      if (msPerStep > 0.0) {
        handler.postDelayed(move, (msPerStep * index).toLong())
      } else {
        move()
      }
    }
    if (msPerStep > 0.0) {
      // One interval after the last move, so the drag ends after the frames it
      // generated rather than inside one of them.
      handler.postDelayed(
        {
          if (current()) {
            model.endDrag()
          }
        },
        (msPerStep * steps + 50).toLong(),
      )
    } else {
      model.endDrag()
    }
  }

  // Test-only. Performs the `SetProgress` action on the published node with the target the
  // accessibility delegate would compute. No fallback: calling the model directly would
  // not test the path TalkBack takes.
  override fun nuiTestAccessibilityStep(
    direction: Double,
  ) {
    val up = direction >= 0.0
    android.os.Handler(android.os.Looper.getMainLooper()).post {
      runTestAccessibilityStep(up)
    }
  }

  override fun nuiTestAccessibilityStepReport(): String = model.accessibilityStepReport

  override fun nuiTestFramePumpArmed(): Boolean = model.isFramePumpArmed

  // Written on the main thread, read by a Nitro call on any thread.
  @Volatile
  private var pointerStreamReport = "no pointer stream injected yet"

  // Numbers the reports, so a caller can tell a new report from an identical earlier one.
  private var pointerStreamCount = 0

  override fun nuiTestPointerStream(mode: Double) {
    android.os.Handler(android.os.Looper.getMainLooper()).post {
      runTestPointerStream(mode.toInt())
    }
  }

  override fun nuiTestPointerStreamReport(): String = pointerStreamReport

  // Test-only. Dispatches a canned pointer stream through the host view, controlling which
  // main-looper turn each event lands in: a real release can share a batch with a MOVE,
  // which per-event posting can never reproduce.
  private fun runTestPointerStream(mode: Int) {
    val width = host.width
    val height = host.height
    if (width <= 0 || height <= 0) {
      pointerStreamReport =
        "#${++pointerStreamCount} mode=$mode: nothing to touch (${width}x$height)"
      return
    }
    val generation = model.dragGeneration
    val handler = android.os.Handler(android.os.Looper.getMainLooper())
    val downTime = android.os.SystemClock.uptimeMillis()
    val midY = height / 2f
    var dispatched = 0

    // One post is one looper turn. Each turn re-checks the generation, in case the view
    // was recycled.
    val turn: (() -> Unit) -> Unit = { body -> handler.post(Runnable { body() }) }
    val send = { action: Int, xs: FloatArray, pointerIndex: Int ->
      if (model.dragGeneration == generation) {
        // The pointer-array overload, because it identifies each pointer; the second
        // finger is the last entry.
        val properties =
          Array(xs.size) { index ->
            MotionEvent.PointerProperties().apply {
              id = index
              toolType = MotionEvent.TOOL_TYPE_FINGER
            }
          }
        val coordinates =
          Array(xs.size) { index ->
            MotionEvent.PointerCoords().apply {
              x = xs[index]
              y = midY
              size = 1f
              pressure = 1f
            }
          }
        val event =
          MotionEvent.obtain(
            downTime,
            android.os.SystemClock.uptimeMillis(),
            action or (pointerIndex shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
            xs.size,
            properties,
            coordinates,
            0,
            0,
            1f,
            1f,
            0,
            0,
            InputDevice.SOURCE_TOUCHSCREEN,
            0,
          )
        try {
          host.dispatchTouchEvent(event)
          dispatched += 1
        } finally {
          event.recycle()
        }
      }
    }
    val at = { fraction: Double -> width * fraction.toFloat() }
    val finish = {
      pointerStreamReport =
        "#${++pointerStreamCount} mode=$mode: dispatched $dispatched event(s), " +
          "enabled=${model.enabled}"
    }

    when (mode) {
      0 -> {
        turn { send(MotionEvent.ACTION_DOWN, floatArrayOf(at(0.30)), 0) }
        for (step in 1..3) {
          turn { send(MotionEvent.ACTION_MOVE, floatArrayOf(at(0.38 + 0.08 * step)), 0) }
        }
        // The batch: the last MOVE and the release, in one turn, with no message
        // between them for the app to draw a frame in.
        turn {
          send(MotionEvent.ACTION_MOVE, floatArrayOf(at(0.86)), 0)
          send(MotionEvent.ACTION_UP, floatArrayOf(at(0.86)), 0)
          finish()
        }
      }
      1 -> {
        turn { send(MotionEvent.ACTION_DOWN, floatArrayOf(at(0.30)), 0) }
        turn {
          send(MotionEvent.ACTION_CANCEL, floatArrayOf(at(0.30)), 0)
          finish()
        }
      }
      3 -> {
        // The touch slop is crossed in the same batch as the release.
        turn {
          send(MotionEvent.ACTION_DOWN, floatArrayOf(at(0.30)), 0)
          send(MotionEvent.ACTION_MOVE, floatArrayOf(at(0.55)), 0)
          send(MotionEvent.ACTION_UP, floatArrayOf(at(0.55)), 0)
          finish()
        }
      }
      2 -> {
        turn { send(MotionEvent.ACTION_DOWN, floatArrayOf(at(0.30)), 0) }
        turn {
          send(MotionEvent.ACTION_POINTER_DOWN, floatArrayOf(at(0.30), at(0.62)), 1)
        }
        turn {
          send(MotionEvent.ACTION_MOVE, floatArrayOf(at(0.40), at(0.72)), 0)
        }
        turn {
          send(MotionEvent.ACTION_POINTER_UP, floatArrayOf(at(0.40), at(0.72)), 1)
        }
        turn {
          send(MotionEvent.ACTION_MOVE, floatArrayOf(at(0.44)), 0)
          send(MotionEvent.ACTION_UP, floatArrayOf(at(0.44)), 0)
          finish()
        }
      }
      else -> {
        pointerStreamReport = "#${++pointerStreamCount} mode=$mode: no such canned stream"
        return
      }
    }
  }

  private fun runTestAccessibilityStep(up: Boolean) {
    // A hosted control's semantics live in the Host's Compose view, so search from there.
    val compositionOwner = if (host.isHostedByParent) host.parent as? View else null
    val root = findComposeRoot(compositionOwner ?: host)
    if (root == null) {
      reportAccessibilityStep("no Compose root (RootForTest) under the host")
      return
    }
    // Compose builds semantics only while an accessibility service is connected. Must come
    // first: the semantics owner is null until semantics are enabled.
    root.forceAccessibilityForTesting(true)
    // Declared non-null, but null until semantics exist.
    val owner: SemanticsOwner? = root.semanticsOwner
    if (owner == null) {
      reportAccessibilityStep("no SemanticsOwner, even after forcing accessibility on")
      return
    }
    // The merged tree is what a reader sees: `clearAndSetSemantics` hides Material's own node.
    val nodes = owner.getAllSemanticsNodes(mergingEnabled = true)
    val candidates = nodes.filter { it.config.contains(SemanticsActions.SetProgress) }
    val node = candidates.firstOrNull()
    if (node == null) {
      reportAccessibilityStep(
        "no node publishes SetProgress; nodes=" +
          nodes.joinToString(" ") { "#${it.id}[${it.config.joinToString(",") { e -> e.key.name }}]" },
      )
      return
    }
    if (candidates.size > 1) {
      // Inside a Host, two Sliders share one semantics tree and cannot be told apart here.
      reportAccessibilityStep("ambiguous: ${candidates.size} nodes publish SetProgress")
      return
    }
    val nodeDisabled = node.config.contains(SemanticsProperties.Disabled)
    val range = node.config.getOrElseNullable(SemanticsProperties.ProgressBarRangeInfo) { null }
    if (range == null) {
      reportAccessibilityStep(
        "#${node.id} has SetProgress but no range to move along; disabled=$nodeDisabled",
      )
      return
    }
    val action = node.config.getOrElseNullable(SemanticsActions.SetProgress) { null }
    if (action == null) {
      reportAccessibilityStep(
        "#${node.id} lost its action between looking and acting; disabled=$nodeDisabled",
      )
      return
    }
    // The delegate's stride for a scroll: the range over (ticks + 1), or over 20 without ticks.
    val width = range.range.endInclusive - range.range.start
    val stride =
      if (range.steps > 0) {
        width / (range.steps + 1)
      } else {
        width / 20f
      }
    val target = range.current + if (up) stride else -stride
    val from = model.displayed
    action.action?.invoke(target)
    reportAccessibilityStep(
      "performed SetProgress($target) on #${node.id} " +
        "range=${range.range.start}..${range.range.endInclusive}@${range.current} " +
        "$from->${model.displayed} disabled=$nodeDisabled",
    )
  }

  private fun reportAccessibilityStep(report: String) {
    // Numbered, so two identical outcomes still produce different report strings.
    model.accessibilityStepCount += 1
    model.accessibilityStepReport = "#${model.accessibilityStepCount} $report"
  }

  // `AndroidComposeView` is internal; `RootForTest` is the public interface it implements.
  private fun findComposeRoot(root: View): RootForTest? {
    val queue = ArrayDeque<View>()
    queue.add(root)
    while (queue.isNotEmpty()) {
      val node = queue.removeFirst()
      if (node is RootForTest) {
        return node
      }
      if (node is ViewGroup) {
        for (index in 0 until node.childCount) {
          queue.add(node.getChildAt(index))
        }
      }
    }
    return null
  }
}
