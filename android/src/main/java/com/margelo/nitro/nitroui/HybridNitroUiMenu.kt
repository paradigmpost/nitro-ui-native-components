package com.margelo.nitro.nitroui

import com.margelo.nitro.nitroui.core.asFunction
import com.margelo.nitro.core.Callback
import android.app.Activity
import android.os.Looper
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import com.facebook.react.uimanager.ThemedReactContext
import com.margelo.nitro.core.NullType
import com.margelo.nitro.nitroui.core.NitroComposeHost
import com.margelo.nitro.nitroui.core.NitroUiModel
import com.margelo.nitro.nitroui.core.NitroUiPerf
import com.margelo.nitro.nitroui.core.NitroUiPixelProbes
import com.margelo.nitro.nitroui.core.NitroUiSizing
import com.margelo.nitro.nitroui.core.nitroUiSamplePixels
import com.margelo.nitro.views.RecyclableView
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

// The model and content are in `shared/android/.../MenuContent.kt`, in this same package.

private class MenuHost(
  context: ThemedReactContext,
  activity: Activity?,
  model: MenuModel,
) : NitroComposeHost<MenuModel>(context, activity, model) {
  override val isHostable: Boolean
    get() = true

  val ui = MenuUi(model)

  @Composable
  override fun Component(model: MenuModel) {
    MenuContent(ui)
  }
}

class HybridNitroUiMenu(
  reactContext: ThemedReactContext,
) : HybridNitroUiMenuSpec(), RecyclableView {

  private val model = MenuModel()
  private val host = MenuHost(reactContext, reactContext.currentActivity, model)

  /** Resolves icons against the app's resources. Held, so a prop commit allocates nothing. */
  private val iconArtwork = NitroUiAppIconArtwork(reactContext)

  override val view: View
    get() = host

  init {
    host.wantsContentSize = true
    host.sizingPolicy = NitroUiSizing.POLICY_INTRINSIC
    // A backstop: fallbacks are normally declared at package init.
    declareFallback()
  }

  companion object : HybridNitroUiMenuSpec.Companion {
    /** Must match the name in the generated C++ and in the generated manager's `getName()`. */
    private const val SIZING_COMPONENT_NAME = "NitroUiMenu"

    /**
     * The size used before anything has been measured, in dp: a medium button with a short
     * title. The height is deliberately not one this control measures (48 or 56), so a
     * correction that failed would be visible.
     */
    private const val FALLBACK_WIDTH_DP = 75.1
    private const val FALLBACK_HEIGHT_DP = 52.0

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
  // Setters only store and mark dirty; everything observable is applied by Compose's
  // own recomposition once `afterUpdate()` commits the batch.

  override var title: String
    get() = model.title
    set(next) {
      if (next == model.title) {
        return
      }
      model.title = next
      // The label decides the width; Compose's own measure pass reports the new size.
      host.markDirty()
    }

  override var variant: String
    get() = model.variant.wireName
    set(next) {
      val resolved = ButtonVariant.from(next)
      if (resolved == model.variant) {
        return
      }
      model.variant = resolved
      host.markDirty()
    }

  override var size: String
    get() = model.scale.wireName
    set(next) {
      val resolved = ButtonScale.from(next)
      if (resolved == model.scale) {
        return
      }
      model.scale = resolved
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
        // A disabled Menu shows no list. Closed through `setOpen` so the app hears `onClose`.
        model.setOpen(false)
      }
      // Repaints only: a disabled control is the same size.
      host.markDirty()
    }

  /** Kept only for the getter: the model holds the parsed entries. */
  private var rawRows: Array<NitroUiMenuRow> = emptyArray()

  override var rows: Array<NitroUiMenuRow>
    get() = rawRows
    set(next) {
      // Compared by content: React re-sends an equal array, and it must not recompose.
      if (next.contentEquals(rawRows)) {
        return
      }
      rawRows = next
      model.rows = next.map { it.toMenuRowData() }
      model.entries = parseMenuRows(model.rows)
      // The list is a window: it never changes the trigger's size.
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

  override var systemImage: Variant_NullType_String
    get() =
      model.systemImage?.let { Variant_NullType_String.Second(it) }
        ?: Variant_NullType_String.First(NullType.NULL)
    set(next) {
      // Stored, never drawn: nothing observes it, so no `markDirty()`.
      model.systemImage = next.asSecondOrNull()
    }

  override var androidIcon: Variant_NullType_String
    get() =
      model.androidIcon?.let { Variant_NullType_String.Second(it) }
        ?: Variant_NullType_String.First(NullType.NULL)
    set(next) {
      val name = next.asSecondOrNull()
      if (name == model.androidIcon) {
        return
      }
      // Stored only: `afterUpdate()` resolves it.
      model.androidIcon = name
    }

  override var hasPrimaryAction: Boolean
    get() = model.hasPrimaryAction
    set(next) {
      if (next == model.hasPrimaryAction) {
        return
      }
      // Chooses the trigger's layout, which changes its width; Compose's measure reports it.
      model.hasPrimaryAction = next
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
      // The label is on the trigger's semantics node, so a change needs a commit.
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
      host.perfInstanceId =
        if (raw != null && raw.isFinite()) raw.toInt() else NitroUiPerf.NO_INSTANCE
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
      host.sizingInstanceId =
        if (next.isFinite()) next.toLong() else NitroUiSizing.NO_INSTANCE
    }

  override var onSelect: Callback<(id: String) -> Unit>? = null
    set(next) {
      field = next
      val nextFunction = next?.asFunction()
      model.onSelect = nextFunction
    }

  override var onOpen: Callback<() -> Unit>? = null
    set(next) {
      field = next
      val nextFunction = next?.asFunction()
      model.onOpen = nextFunction
    }

  override var onClose: Callback<() -> Unit>? = null
    set(next) {
      field = next
      val nextFunction = next?.asFunction()
      model.onClose = nextFunction
    }

  override var primaryAction: Callback<() -> Unit>? = null
    set(next) {
      field = next
      model.primaryAction = next?.asFunction()
    }

  // MARK: - Lifecycle

  override fun afterUpdate() {
    // Icons are resolved here, once per batch, not in a setter: a lookup can take a lock
    // or open a socket. A resource is drawn in this commit; a file reserves its slot.
    model.resolveAndroidIcon(iconArtwork)
    model.resolveRowIcons(iconArtwork)
    // No controlled value to reconcile: one commit per turn is the whole update path.
    host.commit()
  }

  override fun prepareForRecycle() {
    host.tag = null
    // Resets the model, `expanded` first. The sizing policy never changes, so it is not reset.
    host.prepareForRecycle()
  }

  override fun onDropView() {
    model.onSelect = null
    model.onOpen = null
    model.onClose = null
    model.primaryAction = null
    // Disposes the composition, which dismisses an open popup with it.
    host.drop()
  }

  /** Samples the trigger's pixels on the UI thread. */
  override fun nuiTestPixelProbe(color: Double) {
    val run = { model.triggerProbes.publish(host.nitroUiSamplePixels(color)) }
    if (Looper.myLooper() == Looper.getMainLooper()) {
      run()
    } else {
      host.post { run() }
    }
  }

  override fun nuiTestPixelReport(): String = model.triggerProbes.read()

  /** Samples the open menu's window on the UI thread, or refuses when none is composed. */
  override fun nuiTestMenuPixelProbe(color: Double) {
    val run = {
      val view = model.openMenuView
      if (view == null) {
        model.menuProbes.refuse("no popup")
      } else {
        model.menuProbes.publish(view.nitroUiSamplePixels(color))
      }
    }
    if (Looper.myLooper() == Looper.getMainLooper()) {
      run()
    } else {
      host.post { run() }
    }
  }

  override fun nuiTestMenuPixelReport(): String = model.menuProbes.read()

  // MARK: - Methods

  /** The size Compose measured, from the host's cache. Safe on the JS thread. */
  override fun measureContent(): NitroUiMenuSize {
    val size = host.contentSize ?: return NitroUiMenuSize(0.0, 0.0)
    return NitroUiMenuSize(size.width, size.height)
  }

  /**
   * Test-only: presses a row by the path a real press takes. The model is UI-thread state,
   * so this posts when called from another thread and never waits.
   */
  override fun nuiTestSelectRow(id: String) {
    val run = {
      host.ui.choose(id)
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

  /** Test-only. Reads a locked snapshot, so it is safe on the JS thread. */
  override fun nuiTestMenuReport(): String {
    MenuDrawnWitness.wanted = true
    return model.readMenuReport()
  }

  /** Re-reads the open popup's semantics tree on the UI thread. */
  override fun nuiTestMenuProbe() {
    MenuDrawnWitness.wanted = true
    if (Looper.myLooper() == Looper.getMainLooper()) {
      model.refreshDrawn()
    } else {
      host.post { model.refreshDrawn() }
    }
  }
}
