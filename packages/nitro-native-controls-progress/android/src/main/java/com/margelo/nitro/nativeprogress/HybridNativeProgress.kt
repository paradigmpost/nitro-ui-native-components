package com.margelo.nitro.nativeprogress

import com.margelo.nitro.nativecontrols.NitroComposeControlHost
import com.margelo.nitro.nativecontrols.NitroControlSizing
import com.margelo.nitro.core.Callback
import com.margelo.nitro.core.callAndForget
import com.margelo.nitro.nitroui.ProgressContent
import com.margelo.nitro.nitroui.ProgressModel
import com.margelo.nitro.renderer.AndroidHost
import com.margelo.nitro.renderer.NativeView
import com.margelo.nitro.renderer.ViewOperations
import com.margelo.nitro.renderer.ViewState

/** The Progress in NitroUI: react-native-nitro-ui's Material 3 indicators in a NitroUI view. */
class HybridNativeProgress private constructor(
  private val host: NitroComposeControlHost<ProgressModel>,
  override val nativeState: ViewState,
) : HybridNativeProgressSpec(), NativeView, ViewOperations by nativeState {
  init {
    nativeState.bind(this)
    host.markLayoutDirty = { nativeState.layoutNode.markDirty() }
    // The indicator animates only while it is on screen.
    host.onWindowChange = { inWindow ->
      host.model.inWindow = inWindow
      if (!inWindow) host.model.refreshAnimationReport()
    }
  }

  private val model: ProgressModel
    get() = host.model

  private var sizeMayHaveChanged = false

  override var variant: String
    get() = model.variant
    set(next) {
      val normalized =
        when (next) {
          ProgressModel.VARIANT_CIRCULAR, ProgressModel.VARIANT_LOADING -> next
          else -> ProgressModel.VARIANT_LINEAR
        }
      if (normalized == model.variant) return
      model.variant = normalized
      host.sizing = if (model.isIntrinsicShape) NitroControlSizing.INTRINSIC else NitroControlSizing.FILL_WIDTH
      sizeMayHaveChanged = true
    }

  override var appearance: String
    get() = model.appearance
    set(next) {
      model.appearance = if (next == ProgressModel.APPEARANCE_WAVY) next else ProgressModel.APPEARANCE_FLAT
    }

  override var contained: Boolean
    get() = model.contained
    set(next) {
      if (next == model.contained) return
      model.contained = next
      sizeMayHaveChanged = true
    }

  override var value: Double?
    get() = model.value
    set(next) {
      model.value = next
    }

  private var tintRGBA: Double? = null
  override var tintColor: Double?
    get() = tintRGBA
    set(next) {
      tintRGBA = next
      model.tintColor = next?.let { ViewState.colorToArgb(it) }
    }

  private var trackRGBA: Double? = null
  override var trackColor: Double?
    get() = trackRGBA
    set(next) {
      trackRGBA = next
      model.trackColor = next?.let { ViewState.colorToArgb(it) }
    }

  override var accessibilityLabel: String?
    get() = model.accessibilityLabel
    set(next) {
      model.accessibilityLabel = next
    }

  override var onNativeSizeChange: Callback<() -> Unit>? = null
    set(next) {
      field = next
      host.onSizeChange = next?.let { callback -> { callback.callAndForget() } }
    }

  override fun afterUpdate() {
    nativeState.afterUpdate()
    if (sizeMayHaveChanged) {
      sizeMayHaveChanged = false
      host.noteSizeMayHaveChanged()
    }
  }

  companion object : HybridNativeProgressSpec.Companion {
    override fun constructor(): HybridNativeProgress {
      val host = NitroComposeControlHost(AndroidHost.context, ProgressModel()) { model -> ProgressContent(model) }
      // The default variant is linear: a bar takes the width it is given.
      host.sizing = NitroControlSizing.FILL_WIDTH
      return HybridNativeProgress(host, ViewState(host, host.measure))
    }
  }
}
