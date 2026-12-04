package com.margelo.nitro.layoutview

import com.margelo.nitro.core.Callback
import com.margelo.nitro.core.callAndForget
import com.margelo.nitro.renderer.AndroidHost
import com.margelo.nitro.renderer.Frame
import com.margelo.nitro.renderer.NativeView
import com.margelo.nitro.renderer.NitroViewGroup
import com.margelo.nitro.renderer.ViewOperations
import com.margelo.nitro.renderer.ViewState

// LayoutView on Android: NitroUI's own view state and view group, with `setFrame` also reporting
// the frame to JS. NitroUI's layout engine calls `setFrame` only when the frame or insets changed.
class HybridNativeLayoutView
private constructor(
  override val nativeState: ViewState,
) : HybridNativeLayoutViewSpec(), NativeView, ViewOperations by nativeState {
  override var onFrameChange: Callback<(x: Double, y: Double, width: Double, height: Double) -> Unit>? = null

  init {
    nativeState.bind(this)
  }

  override fun setFrame(frame: Frame) {
    nativeState.setFrame(frame)
    // Runs on the JS dispatcher after the current layout pass, not inside it
    onFrameChange?.callAndForget(frame.x, frame.y, frame.width, frame.height)
  }

  companion object : HybridNativeLayoutViewSpec.Companion {
    override fun constructor(): HybridNativeLayoutView {
      val view = NitroViewGroup(AndroidHost.context)
      return HybridNativeLayoutView(ViewState(view))
    }
  }
}
