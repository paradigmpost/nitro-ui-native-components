package com.margelo.nitro.nitroui

import com.margelo.nitro.nitroui.core.asFunction
import com.margelo.nitro.core.Callback
import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.facebook.react.uimanager.ThemedReactContext
import com.margelo.nitro.core.NullType
import com.margelo.nitro.nitroui.core.NitroComposeHost
import com.margelo.nitro.nitroui.core.NitroUiControlledValue
import com.margelo.nitro.nitroui.core.NitroUiModel
import com.margelo.nitro.nitroui.core.NitroUiPerf
import com.margelo.nitro.nitroui.core.toRgbHex
import com.margelo.nitro.views.RecyclableView
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import kotlin.math.sqrt

// The model and windows are in `shared/android/.../DialogContent.kt`, in this same package.

private class DialogHost(
  context: ThemedReactContext,
  activity: Activity?,
  model: DialogModel,
) : NitroComposeHost<DialogModel>(context, activity, model) {
  private val mainHandler = Handler(Looper.getMainLooper())

  /** Bumped per mount, so a deferred check from a dropped mount stands down. */
  var mountGeneration = 0

  init {
    // The anchor is not an accessibility element: the window is.
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
  }

  override val isHostable: Boolean
    get() = true

  @Composable
  override fun Component(model: DialogModel) {
    DialogContent(model, isHostedByParent)
  }

  // A Compose dialog window survives its host's detach (a screen push), so close it. One
  // turn later, so an unmount's `onDropView` or an immediate re-attach gets there first.
  override fun onDetachedFromWindow() {
    super.onDetachedFromWindow()
    if (!model.presented) {
      return
    }
    val generation = mountGeneration
    mainHandler.post {
      if (generation != mountGeneration || isAttachedToWindow) {
        return@post
      }
      model.closedByWindowLoss()
      markDirty()
      commit()
    }
  }
}

class HybridNitroUiDialog(
  reactContext: ThemedReactContext,
) : HybridNitroUiDialogSpec(), RecyclableView {
  companion object : HybridNitroUiDialogSpec.Companion

  private val model = DialogModel()

  private val mainHandler = Handler(Looper.getMainLooper())
  private val host = DialogHost(reactContext, reactContext.currentActivity, model)

  override val view: View
    get() = host

  // MARK: - Props
  // Setters only store and mark dirty; everything is applied in `afterUpdate()`.

  override var variant: String
    get() = model.variant
    set(next) {
      if (next != model.variant) {
        model.variant = next
        host.markDirty()
      }
    }

  override var presented: Boolean
    get() = model.state.js ?: false
    set(next) {
      model.state.js = next
    }

  override var mostRecentEventCount: Double
    get() = model.state.jsEvents.toDouble()
    set(next) {
      model.state.jsEvents = next.toInt()
    }

  override var title: String
    get() = model.title
    set(next) {
      if (next != model.title) {
        model.title = next
        host.markDirty()
      }
    }

  override var message: Variant_NullType_String
    get() = model.message?.let { Variant_NullType_String.Second(it) } ?: Variant_NullType_String.First(NullType.NULL)
    set(next) {
      val value = next.asSecondOrNull()
      if (value != model.message) {
        model.message = value
        host.markDirty()
      }
    }

  override var titleVisibility: String
    get() = model.titleVisibility
    set(next) {
      if (next != model.titleVisibility) {
        model.titleVisibility = next
        host.markDirty()
      }
    }

  /** Kept for the getter: the model holds them as [DialogActionData]. */
  private var rawActions: Array<NitroUiDialogAction> = emptyArray()

  override var actions: Array<NitroUiDialogAction>
    get() = rawActions
    set(next) {
      rawActions = next
      val list = next.map { DialogActionData(it.id, it.title, it.role, it.disabled) }
      if (list != model.actions) {
        model.actions = list
        host.markDirty()
      }
    }

  override var dismissible: Boolean
    get() = model.dismissible
    set(next) {
      if (next != model.dismissible) {
        model.dismissible = next
        host.markDirty()
      }
    }

  override var tintColor: Variant_NullType_Double
    get() =
      model.tintColor?.let { Variant_NullType_Double.Second(it.toDouble()) }
        ?: Variant_NullType_Double.First(NullType.NULL)
    set(next) {
      // `processColor` passes the ARGB int as a double; `toLong()` keeps the bit pattern.
      val value = next.asSecondOrNull()?.toLong()?.toInt()
      if (value != model.tintColor) {
        model.tintColor = value
        host.markDirty()
      }
    }

  override var testID: Variant_NullType_String
    get() = model.testID?.let { Variant_NullType_String.Second(it) } ?: Variant_NullType_String.First(NullType.NULL)
    set(next) {
      val value = next.asSecondOrNull()
      host.tag = value
      if (value != model.testID) {
        model.testID = value
        host.markDirty()
      }
    }

  override var nuiPerfId: Variant_NullType_Double
    get() =
      if (host.perfInstanceId == NitroUiPerf.NO_INSTANCE) {
        Variant_NullType_Double.First(NullType.NULL)
      } else {
        Variant_NullType_Double.Second(host.perfInstanceId.toDouble())
      }
    set(next) {
      host.perfInstanceId = next.asSecondOrNull()?.toInt() ?: NitroUiPerf.NO_INSTANCE
    }

  override var onPresentedChange: Callback<(presented: Boolean, eventCount: Double) -> Unit>? = null
    set(next) {
      field = next
      val nextFunction = next?.asFunction()
      model.onPresentedChange = nextFunction
    }

  override var onAction: Callback<(id: String) -> Unit>? = null
    set(next) {
      field = next
      val nextFunction = next?.asFunction()
      model.onAction = nextFunction
    }

  // MARK: - Lifecycle

  override fun afterUpdate() {
    // A dismissal that JS refused presents the dialog again.
    model.state.reconcile()
    if (model.applyDisplayed()) {
      host.markDirty()
    }
    host.commit()
  }

  override fun prepareForRecycle() {
    host.tag = null
    host.mountGeneration += 1
    host.prepareForRecycle()
  }

  override fun onDropView() {
    host.mountGeneration += 1
    model.onPresentedChange = null
    model.onAction = null
    // Disposing the composition takes the window down; make the state agree.
    model.state.displayed = false
    model.applyDisplayed()
    model.closing = false
    host.drop()
  }

  // MARK: - Methods

  // A lock-free read of volatiles: never waits for the UI thread.
  override fun nuiTestStateReport(): String = model.readReport(host.lifetimeReport().replace(' ', ';'))

  // [PROBE_ROWS_ID] is not an action: it asks for one read of the confirmation sheet's rows.
  override fun nuiTestPerformAction(id: String) {
    if (id == PROBE_ROWS_ID) {
      runOnUi {
        model.armRowProbe()
        host.applyModelWrites()
      }
      return
    }
    runOnUi {
      model.performAction(id)
      host.applyModelWrites()
    }
  }

  override fun nuiTestDismiss() {
    runOnUi {
      model.userDismissed()
      host.applyModelWrites()
    }
  }

  private inline fun runOnUi(crossinline action: () -> Unit) {
    if (Looper.myLooper() == Looper.getMainLooper()) {
      action()
      return
    }
    mainHandler.post { action() }
  }
}
