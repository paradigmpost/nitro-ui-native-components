package com.margelo.nitro.progress

import com.margelo.nitro.core.Callback
import com.margelo.nitro.core.callAndForget
import com.margelo.nitro.renderer.AndroidHost
import com.margelo.nitro.renderer.NativeView
import com.margelo.nitro.renderer.ViewOperations
import com.margelo.nitro.renderer.ViewState

/** The Progress in NitroUI: a Material Components progress indicator in a NitroUI view. */
class HybridProgressIndicatorView private constructor(
  private val host: ProgressIndicatorHost,
  override val nativeState: ViewState,
) : HybridProgressIndicatorViewSpec(), NativeView, ViewOperations by nativeState {
  init {
    nativeState.bind(this)
    host.markLayoutDirty = { nativeState.layoutNode.markDirty() }
  }

  override var variant: String
    get() = host.variant
    set(next) {
      host.variant =
        when (next) {
          ProgressIndicatorHost.VARIANT_CIRCULAR, ProgressIndicatorHost.VARIANT_LOADING -> next
          else -> ProgressIndicatorHost.VARIANT_LINEAR
        }
    }

  override var appearance: String
    get() = host.appearance
    set(next) {
      host.appearance =
        if (next == ProgressIndicatorHost.APPEARANCE_WAVY) next else ProgressIndicatorHost.APPEARANCE_FLAT
    }

  override var contained: Boolean
    get() = host.contained
    set(next) {
      host.contained = next
    }

  override var value: Double?
    get() = host.value
    set(next) {
      host.value = next
    }

  private var tintRGBA: Double? = null
  override var tintColor: Double?
    get() = tintRGBA
    set(next) {
      tintRGBA = next
      host.tintColor = next?.let { ViewState.colorToArgb(it) }
    }

  private var trackRGBA: Double? = null
  override var trackColor: Double?
    get() = trackRGBA
    set(next) {
      trackRGBA = next
      host.trackColor = next?.let { ViewState.colorToArgb(it) }
    }

  override var accessibilityLabel: String?
    get() = host.accessibilityLabel
    set(next) {
      host.accessibilityLabel = next
    }

  override var onNativeSizeChange: Callback<() -> Unit>? = null
    set(next) {
      field = next
      host.onSizeChange = next?.let { callback -> { callback.callAndForget() } }
    }

  override fun afterUpdate() {
    nativeState.afterUpdate()
    // The commit runs layout next, so a rebuilt indicator only needs its node marked dirty.
    if (host.sync()) host.markLayoutDirty()
  }

  companion object : HybridProgressIndicatorViewSpec.Companion {
    override fun constructor(): HybridProgressIndicatorView {
      val host = ProgressIndicatorHost(AndroidHost.context)
      return HybridProgressIndicatorView(host, ViewState(host, host.measure))
    }
  }
}
