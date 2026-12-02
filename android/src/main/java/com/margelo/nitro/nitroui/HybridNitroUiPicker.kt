package com.margelo.nitro.nitroui

import com.margelo.nitro.nitroui.core.asFunction
import com.margelo.nitro.core.Callback
import android.app.Activity
import android.os.Looper
import android.view.View
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonColors
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.ScrollField
import androidx.compose.material3.ScrollFieldColors
import androidx.compose.material3.ScrollFieldDefaults
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.ScrollFieldState
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.rememberScrollFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.lerp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.facebook.react.uimanager.ThemedReactContext
import com.margelo.nitro.core.NullType
import com.margelo.nitro.nitroui.core.NitroComposeHost
import com.margelo.nitro.nitroui.core.NitroUiControlledValue
import com.margelo.nitro.nitroui.core.NitroUiModel
import com.margelo.nitro.nitroui.core.NitroUiPerf
import com.margelo.nitro.nitroui.core.NitroUiSizing
import com.margelo.nitro.nitroui.core.NuiWheelRow
import com.margelo.nitro.nitroui.core.nuiOwnVerticalDrags
import com.margelo.nitro.nitroui.core.nuiReportAtWheelRest
import com.margelo.nitro.nitroui.core.nuiWheelColors
import com.margelo.nitro.views.RecyclableView
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

// The model and content are in `shared/android/.../PickerContent.kt`, in this same package.

private class PickerHost(
  context: ThemedReactContext,
  activity: Activity?,
  model: PickerModel,
) : NitroComposeHost<PickerModel>(context, activity, model) {
  override val isHostable: Boolean
    get() = true

  val ui = PickerUi(model).also { it.onSelectionApplied = { holdSizingReports() } }

  @Composable
  override fun Component(model: PickerModel) {
    PickerContent(ui)
  }
}

class HybridNitroUiPicker(
  reactContext: ThemedReactContext,
) : HybridNitroUiPickerSpec(), RecyclableView {

  private val model = PickerModel()
  private val host = PickerHost(reactContext, reactContext.currentActivity, model)

  override val view: View
    get() = host

  init {
    host.wantsContentSize = true
    host.sizingPolicy = NitroUiSizing.POLICY_INTRINSIC
    // A backstop: fallbacks are normally declared at package init.
    declareFallback()
  }

  companion object : HybridNitroUiPickerSpec.Companion {
    /** Must match the name in the generated C++ and in the generated manager's `getName()`. */
    private const val SIZING_COMPONENT_NAME = "NitroUiPicker"

    /**
     * The size used before anything has been measured, in dp: the `menu` variant's, which is
     * Material's minimum text-field width (280 dp) by 56 dp. Fallbacks are keyed by component,
     * so a labelled field, a radio group and a wheel are corrected after their first measure.
     */
    private const val FALLBACK_WIDTH_DP = 280.0
    private const val FALLBACK_HEIGHT_DP = 56.0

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

  override var options: Array<String>
    get() = model.options
    set(next) {
      // Compared by content: React re-sends an equal array on every render.
      if (next.contentEquals(model.options)) {
        return
      }
      model.options = next
      // The titles decide the anchor's width; Compose's own measure pass reports the new size.
      host.markDirty()
    }

  override var selectedIndex: Variant_NullType_Double
    get() =
      model.state.js?.let {
        Variant_NullType_Double.Second(model.clampToDouble(it))
      } ?: Variant_NullType_Double.First(NullType.NULL)
    set(next) {
      // `afterUpdate()` applies it: the index only means something once `options` is known.
      model.state.js = next.asSecondOrNull()
    }

  override var defaultSelectedIndex: Double
    get() = model.defaultSelectedIndex
    set(next) {
      // Stored raw: `options` may arrive after it in the same batch.
      model.defaultSelectedIndex = next
    }

  override var mostRecentEventCount: Double
    get() = model.state.jsEvents.toDouble()
    set(next) {
      model.state.jsEvents = next.toInt()
    }

  override var variant: String
    get() = model.variant
    set(next) {
      // Anything but the three names behaves as `'menu'`.
      val resolved = PickerModel.resolvedVariant(next)
      if (resolved == model.variant) {
        return
      }
      model.variant = resolved
      // The sizing policy follows the variant: a wheel is a pager with no intrinsic width,
      // so it fills the box's width; the menu and the radio group are intrinsic.
      host.sizingPolicy =
        if (resolved == "wheel") {
          NitroUiSizing.POLICY_FILL_WIDTH
        } else {
          NitroUiSizing.POLICY_INTRINSIC
        }
      host.markDirty()
    }

  override var label: Variant_NullType_String
    get() =
      model.label?.let { Variant_NullType_String.Second(it) }
        ?: Variant_NullType_String.First(NullType.NULL)
    set(next) {
      val text = next.asSecondOrNull()
      if (text == model.label) {
        return
      }
      model.label = text
      // The floating label is part of the field's size; Compose's next measure reports it.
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
      if (!enabled) {
        // A disabled control shows no list. `onExpandedChange` stops firing for a disabled
        // anchor, so an open popup would otherwise ignore the taps that should dismiss it.
        model.expanded = false
      }
      // Repaints only: a disabled control is the same size.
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
      val text = next.asSecondOrNull()
      if (text == model.accessibilityLabel) {
        return
      }
      // The label is on the anchor's semantics node, so a change needs a commit.
      model.accessibilityLabel = text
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
    val optionCount = model.options.size
    // Only a batch that moves the shown index may move the wheel.
    val shownBefore = model.displayed
    // The props of one batch arrive in any order, so they are interpreted here.
    model.state.js?.let { js ->
      val clamped = model.clampToDouble(js)
      if (clamped != js) {
        model.state.js = clamped
      }
    }
    if (model.state.js == null && !model.didApplyDefault && optionCount > 0) {
      model.didApplyDefault = true
      val seeded = model.clamp(model.defaultSelectedIndex)
      if (seeded != model.displayed) {
        model.state.displayed = seeded.toDouble()
        model.displayed = seeded
        host.markDirty()
      }
    }
    // The handshake decides whether React's index wins over what the user just chose.
    if (model.state.reconcile()) {
      model.displayed = model.clamp(model.state.displayed)
      host.markDirty()
    }
    // A list that shrank can leave the shown index past the end.
    val shown = model.clamp(model.state.displayed)
    if (shown != model.displayed) {
      model.state.displayed = shown.toDouble()
      model.displayed = shown
      host.markDirty()
    }
    // The wheel is not painted from `displayed`, so it has to be told. Other batches
    // must not interrupt a roll in progress.
    host.ui.noteWheelBatch()
    if (model.displayed != shownBefore) {
      host.ui.syncWheelRow(model.displayed)
    }
    // Release the hold only to a batch that has seen the pick: an earlier batch's key predates
    // it and would file one title's size under another's. The held size is filed only if what
    // the pick painted is still what is shown.
    val stamped = model.pickStamp
    val caughtUp = model.state.jsEvents >= model.state.nativeEvents
    if (stamped == null || caughtUp) {
      model.pickStamp = null
      host.releaseSizingReports(model.pickIsStillShown(stamped))
    }
    host.commit()
  }

  override fun prepareForRecycle() {
    // The wheel's state belonged to the composition that is ending.
    host.ui.wheelState = null
    host.ui.wheelActive = null
    host.ui.clearWheelWitness()
    host.tag = null
    // The policy is host state, not model state: reset it to the default variant's.
    host.sizingPolicy = NitroUiSizing.POLICY_INTRINSIC
    // Resets the model and releases the sizing instance; the composition does not survive.
    host.prepareForRecycle()
  }

  override fun onDropView() {
    host.ui.wheelState = null
    host.ui.wheelActive = null
    model.onChange = null
    // Disposes the composition, which dismisses an open popup with it.
    host.drop()
  }

  // MARK: - Methods

  /** The size Compose measured, from the host's cache. Safe on the JS thread. */
  override fun measureContent(): NitroUiPickerSize {
    val size = host.contentSize ?: return NitroUiPickerSize(0.0, 0.0)
    return NitroUiPickerSize(size.width, size.height)
  }

  /**
   * Test-only: picks [index] by the path a real pick takes. The model is UI-thread state,
   * so this posts when called from another thread and never waits.
   */
  override fun nuiTestSelect(index: Double) {
    val run = {
      // A wheel has no row to press: the hook asks for a roll, and the rest at its end emits.
      if (PickerModel.isWheel(model.variant)) {
        host.ui.requestWheelScroll(model.clamp(index))
      } else {
        host.ui.choose(model.clamp(index))
      }
      // A real press runs inside Compose's input handling, which applies the snapshot
      // writes. A plain post does not, so apply them here.
      host.applyModelWrites()
    }
    if (Looper.myLooper() == Looper.getMainLooper()) {
      run()
    } else {
      host.post { run() }
    }
  }

  /**
   * Test-only. Reads a locked snapshot, so it is safe on the JS thread. The wheel's counters
   * are appended as named trailing fields.
   */
  override fun nuiTestMenuReport(): String {
    MenuDrawnWitness.wanted = true
    return (
      model.readMenuReport() +
        ";batches=" +
        host.ui.wheelBatches +
        ";sawRolling=" +
        (if (host.ui.wheelBatchSawRolling) 1 else 0) +
        ";seats=" +
        host.ui.wheelSeatWrites +
        ";refusals=" +
        host.ui.wheelSeatRefusals +
        ";row=" +
        host.ui.wheelRow
      )
  }
}
