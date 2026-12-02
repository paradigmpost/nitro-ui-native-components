package com.margelo.nitro.nitroui

import com.margelo.nitro.nitroui.core.asFunction
import com.margelo.nitro.core.Callback
import android.app.Activity
import android.os.Looper
import android.view.View
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonShapes
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.facebook.react.uimanager.ThemedReactContext
import com.margelo.nitro.core.NullType
import com.margelo.nitro.nitroui.core.NitroComposeHost
import com.margelo.nitro.nitroui.core.NitroUiModel
import com.margelo.nitro.nitroui.core.NitroUiPerf
import com.margelo.nitro.nitroui.core.NitroUiSizing
import com.margelo.nitro.nitroui.core.nitroUiSamplePixels
import com.margelo.nitro.views.RecyclableView
import java.util.concurrent.atomic.AtomicBoolean

// The model and content are in `shared/android/.../ButtonContent.kt`, in this same package.

private class ButtonHost(
  context: ThemedReactContext,
  activity: Activity?,
  model: ButtonModel,
) : NitroComposeHost<ButtonModel>(context, activity, model) {

  // A `<Host>` may compose this control. The tap then reaches the Material `clickable`
  // through the Host's composition; RN never sees the touch.
  override val isHostable: Boolean
    get() = true

  @Composable
  override fun Component(model: ButtonModel) {
    ButtonContent(model)
  }
}

class HybridNitroUiButton(
  reactContext: ThemedReactContext,
) : HybridNitroUiButtonSpec(), RecyclableView {

  private val model = ButtonModel()
  private val host = ButtonHost(reactContext, reactContext.currentActivity, model)

  private val iconArtwork = NitroUiAppIconArtwork(reactContext)

  override val view: View
    get() = host

  init {
    host.wantsContentSize = true
    host.sizingPolicy = NitroUiSizing.POLICY_INTRINSIC
    // A backstop: the fallback is normally declared at startup, before any view exists.
    declareFallback()
  }

  companion object : HybridNitroUiButtonSpec.Companion {
    // Must match the component name in the generated C++ and view manager.
    private const val SIZING_COMPONENT_NAME = "NitroUiButton"

    // The size before anything is measured, in dp: a medium filled button with a
    // five-letter title. The engine keeps one fallback per component.
    private const val FALLBACK_WIDTH_DP = 75.1
    private const val FALLBACK_HEIGHT_DP = 48.0

    private val fallbackDeclared = AtomicBoolean(false)

    // Called at package init, because Fabric can measure before this class is first
    // instantiated, and again from `init`. The two calls can be on different threads.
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

  override var title: String
    get() = model.title
    set(next) {
      if (next == model.title) {
        return
      }
      model.title = next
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

  override var shape: String
    get() = model.shape.wireName
    set(next) {
      val resolved = ButtonShape.from(next)
      if (resolved == model.shape) {
        return
      }
      model.shape = resolved
      // A corner is not a layout input, which is why `shape` is not in the sizing key.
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

  override var systemImage: Variant_NullType_String
    get() =
      model.systemImage?.let { Variant_NullType_String.Second(it) }
        ?: Variant_NullType_String.First(NullType.NULL)
    set(next) {
      // Stored, never rendered, so nothing is marked dirty.
      model.systemImage = next.asSecondOrNull()
    }

  // Stores and marks dirty only. Resolving takes a lock or starts a network read, so it
  // happens once per commit in [afterUpdate].
  override var androidIcon: Variant_NullType_String
    get() =
      model.androidIcon?.let { Variant_NullType_String.Second(it) }
        ?: Variant_NullType_String.First(NullType.NULL)
    set(next) {
      val name = next.asSecondOrNull()
      if (name == model.androidIcon) {
        return
      }
      model.androidIcon = name
      host.markDirty()
    }

  override var testID: Variant_NullType_String
    get() =
      (host.tag as String?)?.let { Variant_NullType_String.Second(it) }
        ?: Variant_NullType_String.First(NullType.NULL)
    // Same as RN's own `BaseViewManager.setTestID`: the tag is what
    // `findNodeByName`/testID matchers read on Android.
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
      // A new key may measure the same size as the old one, which the host's dedupe would
      // drop. Guarded, because React re-sends an unchanged key on every render.
      host.noteSizingKeyChanged()
    }

  override var nuiSizingId: Double
    get() = host.sizingInstanceId.toDouble()
    set(next) {
      host.sizingInstanceId =
        if (next.isFinite()) next.toLong() else NitroUiSizing.NO_INSTANCE
    }

  override var onPress: Callback<() -> Unit>? = null
    set(next) {
      field = next
      val nextFunction = next?.asFunction()
      model.onPress = nextFunction
    }

  // MARK: - Lifecycle

  override fun afterUpdate() {
    model.resolveAndroidIcon(iconArtwork)
    host.commit()
  }

  override fun prepareForRecycle() {
    host.tag = null
    // The perf and sizing ids are cleared by the host, which needs them first.
    host.prepareForRecycle()
  }

  override fun onDropView() {
    model.onPress = null
    host.drop()
  }

  // MARK: - Methods

  // Reads the host's cached size and never calls into Compose, so it is safe on the JS thread.
  override fun measureContent(): NitroUiButtonSize {
    val size = host.contentSize ?: return NitroUiButtonSize(0.0, 0.0)
    return NitroUiButtonSize(size.width, size.height)
  }

  // Posted: reading pixels needs the UI thread, and a Nitro method may not block for it.
  override fun nuiTestPixelProbe(color: Double) {
    val run = { model.publishPixelReport(host.nitroUiSamplePixels(color)) }
    if (Looper.myLooper() == Looper.getMainLooper()) {
      run()
    } else {
      host.post { run() }
    }
  }

  override fun nuiTestPixelReport(): String = model.readPixelReport()
}
