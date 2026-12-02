package com.margelo.nitro.nitroui

import com.margelo.nitro.nitroui.core.asFunction
import com.margelo.nitro.core.Callback
import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.facebook.react.uimanager.ThemedReactContext
import com.margelo.nitro.core.NullType
import com.margelo.nitro.nitroui.core.NitroComposeHost
import com.margelo.nitro.nitroui.core.NitroUiControlledValue
import com.margelo.nitro.nitroui.core.NitroUiModel
import com.margelo.nitro.nitroui.core.NitroUiPerf
import com.margelo.nitro.nitroui.core.NitroUiSizing
import com.margelo.nitro.views.RecyclableView
import java.util.concurrent.atomic.AtomicBoolean

// The model and content are in `shared/android/.../TextFieldContent.kt`, in this same package.

private class TextFieldHost(
  context: ThemedReactContext,
  activity: Activity?,
  model: TextFieldModel,
) : NitroComposeHost<TextFieldModel>(context, activity, model) {

  /** The field fills its box (`fillWidth`); centring would leave a gap at the start. */
  override val centersContent: Boolean
    get() = false

  @Composable
  override fun Component(model: TextFieldModel) {
    TextFieldContent(model)
  }
}

class HybridNitroUiTextField(
  reactContext: ThemedReactContext,
) : HybridNitroUiTextFieldSpec(), RecyclableView {

  private val model = TextFieldModel()
  private val host = TextFieldHost(reactContext, reactContext.currentActivity, model)

  override val view: View
    get() = host

  /** The snapshot [nuiTestState] answers from; written on the UI thread. */
  @Volatile
  private var snapshot =
    NitroUiTextFieldTestState(
      "", false, false, 0.0, 0.0, "none", true, false, false, "default", "default",
      "sentences", true, -1.0, "", "", -1.0, SUGGESTIONS_UNKNOWN,
    )

  init {
    host.wantsContentSize = true
    host.sizingPolicy = NitroUiSizing.POLICY_FILL_WIDTH
    declareFallback()
    model.publish = ::publishState
    model.settle = {
      model.applyWrite()
      model.syncText()
      publishState()
    }
  }

  companion object : HybridNitroUiTextFieldSpec.Companion {
    // Must match the component name in the generated view manager.
    private const val SIZING_COMPONENT_NAME = "NitroUiTextField"

    // What the test state reports for `suggestions`.
    private const val SUGGESTIONS_OFFERED = "offered"
    private const val SUGGESTIONS_REFUSED = "refused"
    private const val SUGGESTIONS_UNKNOWN = "unknown"

    // The size before anything is measured, in dp: one line of `bodyLarge`, and the
    // width a field draws at under a parent that gives it none.
    private const val FALLBACK_WIDTH_DP = 200.0
    private const val FALLBACK_HEIGHT_DP = 24.0

    private val fallbackDeclared = AtomicBoolean(false)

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

  override var value: Variant_NullType_String
    get() =
      model.state.js?.let { Variant_NullType_String.Second(it) }
        ?: Variant_NullType_String.First(NullType.NULL)
    set(next) {
      model.state.js = next.asSecondOrNull()
    }

  override var defaultValue: Variant_NullType_String
    get() =
      model.defaultValue?.let { Variant_NullType_String.Second(it) }
        ?: Variant_NullType_String.First(NullType.NULL)
    set(next) {
      val initial = next.asSecondOrNull()
      model.defaultValue = initial
      if (model.state.js != null || model.didApplyDefault || initial == null) {
        return
      }
      model.didApplyDefault = true
      if (initial != model.state.displayed) {
        model.state.displayed = initial
        host.markDirty()
      }
    }

  override var mostRecentEventCount: Double
    get() = model.state.jsEvents.toDouble()
    set(next) {
      model.state.jsEvents = next.toInt()
    }

  override var placeholder: Variant_NullType_String
    get() =
      model.placeholder?.let { Variant_NullType_String.Second(it) }
        ?: Variant_NullType_String.First(NullType.NULL)
    set(next) {
      val sent = next.asSecondOrNull()
      if (sent == model.placeholder) return
      model.placeholder = sent
      host.markDirty()
    }

  override var multiline: Boolean
    get() = model.multiline
    set(next) {
      if (next == model.multiline) return
      model.multiline = next
      host.markDirty()
    }

  override var keyboardType: String
    get() = model.keyboardType
    set(next) {
      if (next == model.keyboardType) return
      model.keyboardType = next
      host.markDirty()
    }

  override var autoCapitalize: String
    get() = model.autoCapitalize
    set(next) {
      if (next == model.autoCapitalize) return
      model.autoCapitalize = next
      host.markDirty()
    }

  override var autoCorrect: Boolean
    get() = model.autoCorrect
    set(next) {
      if (next == model.autoCorrect) return
      model.autoCorrect = next
      host.markDirty()
    }

  override var secureTextEntry: Boolean
    get() = model.secureTextEntry
    set(next) {
      if (next == model.secureTextEntry) return
      model.secureTextEntry = next
      host.markDirty()
    }

  override var maxLength: Variant_NullType_Double
    get() =
      model.maxLength?.let { Variant_NullType_Double.Second(it.toDouble()) }
        ?: Variant_NullType_Double.First(NullType.NULL)
    set(next) {
      // Read only inside an edit; nothing to render.
      val raw = next.asSecondOrNull()
      model.maxLength = if (raw != null && raw.isFinite()) raw.toInt() else null
    }

  override var returnKeyType: String
    get() = model.returnKeyType
    set(next) {
      if (next == model.returnKeyType) return
      model.returnKeyType = next
      host.markDirty()
    }

  override var editable: Boolean
    get() = model.editable
    set(next) {
      if (next == model.editable) return
      model.editable = next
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
      if (label == model.accessibilityLabel) return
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
      if (next == model.sizingKey) return
      model.sizingKey = next
      host.noteSizingKeyChanged()
    }

  override var nuiSizingId: Double
    get() = host.sizingInstanceId.toDouble()
    set(next) {
      host.sizingInstanceId = if (next.isFinite()) next.toLong() else NitroUiSizing.NO_INSTANCE
    }

  override var onValueChange: Callback<(String, Double) -> Unit>? = null
    set(next) {
      field = next
      val nextFunction = next?.asFunction()
      model.onChange = nextFunction
    }

  override var onFocusChange: Callback<(Boolean) -> Unit>? = null
    set(next) {
      field = next
      val nextFunction = next?.asFunction()
      model.onFocusChange = nextFunction
    }

  override var onSubmitEditing: Callback<(String) -> Unit>? = null
    set(next) {
      field = next
      val nextFunction = next?.asFunction()
      model.onSubmit = nextFunction
    }

  // MARK: - Lifecycle

  override fun afterUpdate() {
    // An edit the collector has not reached yet is counted first, so a write that
    // raced it is judged stale - not applied over a keystroke native never reported.
    model.catchUp()
    model.applyWrite()
    model.syncText()
    host.commit()
    publishState()
  }

  /** Decide a pending `value` write: applied, stale, or held back by a composition. */


  override fun prepareForRecycle() {
    host.tag = null
    // Resets the model, which hands the next mount a fresh `TextFieldState`.
    host.prepareForRecycle()
    // Whatever the previous owner's keyboard was handed says nothing about the next one's.
    probedConfig = null
    probedSuggestions = null
    publishState()
  }

  override fun onDropView() {
    model.onChange = null
    model.onFocusChange = null
    model.onSubmit = null
    host.drop()
  }

  /** Write the model's text into the field when they differ, never into a composition. */


  /** Snapshot what the harness reads. UI thread; read from JS through `@Volatile`. */
  private fun publishState() {
    val field = model.textState
    snapshot =
      NitroUiTextFieldTestState(
        field.text.toString(),
        model.focused,
        model.composing,
        model.state.nativeEvents.toDouble(),
        model.state.jsEvents.toDouble(),
        model.lastWrite,
        model.editable,
        model.drawnMultiline,
        model.drawnSecure,
        model.keyboardType,
        model.returnKeyType,
        model.autoCapitalize,
        model.autoCorrect,
        (model.maxLength ?: -1).toDouble(),
        model.placeholder ?: "",
        model.accessibilityLabel ?: "",
        field.selection.start.toDouble(),
        suggestionsReport(),
      )
  }

  /** The keyboard configuration a read-back of what the IME was handed answers for. */
  private fun keyboardConfig(): String =
    "${model.keyboardType}/${model.autoCapitalize}/${model.autoCorrect}/${model.secureApplied}/" +
      model.multiline

  private var probedConfig: String? = null
  private var probedSuggestions: String? = null

  /**
   * What the keyboard in use is told about suggestions: the last read-back while the field is
   * focused, and `unknown` while there is none to read.
   */
  private fun suggestionsReport(): String =
    if (model.focused && probedConfig == keyboardConfig()) {
      probedSuggestions ?: SUGGESTIONS_UNKNOWN
    } else {
      SUGGESTIONS_UNKNOWN
    }

  /**
   * Ask the focused field what it hands the IME, and republish when that is new. Once per keyboard
   * configuration: building an `EditorInfo` closes the connection the keyboard is using, so it is
   * not something to do on every keystroke.
   */
  private fun readBackSuggestions() {
    if (!model.focused) {
      probedConfig = null
      probedSuggestions = null
      return
    }
    val config = keyboardConfig()
    if (probedConfig == config) return
    val info = currentEditorInfo() ?: return
    probedConfig = config
    probedSuggestions =
      if (NitroUiKeyboardNames.suggestionsOf(info.inputType)) {
        SUGGESTIONS_OFFERED
      } else {
        SUGGESTIONS_REFUSED
      }
    publishState()
  }

  /**
   * Compose keeps the input connection on the `AndroidComposeView` under the host. Ask as the IME
   * does: find the descendant that is a text editor, and have it build an `EditorInfo`.
   */
  private fun currentEditorInfo(): EditorInfo? {
    val queue = ArrayDeque<View>()
    queue.add(host)
    while (queue.isNotEmpty()) {
      val candidate = queue.removeFirst()
      if (candidate !== host && candidate.onCheckIsTextEditor()) {
        val info = EditorInfo()
        if (candidate.onCreateInputConnection(info) != null) {
          return info
        }
      }
      if (candidate is ViewGroup) {
        for (index in 0 until candidate.childCount) {
          queue.add(candidate.getChildAt(index))
        }
      }
    }
    return null
  }

  // MARK: - Methods

  // Reads the host's cached size, so it is safe on the JS thread.
  override fun measureContent(): NitroUiSize {
    val size = host.contentSize ?: return NitroUiSize(0.0, 0.0)
    return NitroUiSize(size.width, size.height)
  }

  override fun focus() {
    host.post { model.focusTick += 1 }
  }

  override fun blur() {
    host.post { model.blurTick += 1 }
  }

  /**
   * The last snapshot - JS must not wait for the UI thread - plus one queued read-back of what the
   * keyboard was handed, which only a test asks for.
   */
  override fun nuiTestState(): NitroUiTextFieldTestState {
    requestKeyboardRead()
    return snapshot
  }

  private val keyboardReadQueued = AtomicBoolean(false)

  /** Queue one [readBackSuggestions] on the UI thread, however many reads ask for one. */
  private fun requestKeyboardRead() {
    if (!keyboardReadQueued.compareAndSet(false, true)) {
      return
    }
    host.post {
      keyboardReadQueued.set(false)
      readBackSuggestions()
    }
  }

  /** Android has no public API that opens a composition outside an IME: a no-op. */
  override fun nuiTestSetMarkedText(text: String) {}

  /** iOS-only. */
  override fun nuiTestCancelMarkedText() {}

  /** iOS-only. */
  override fun nuiTestPaste(text: String, at: Double) {}

  override fun nuiTestLifetimeReport(): String = host.lifetimeReport()
}
