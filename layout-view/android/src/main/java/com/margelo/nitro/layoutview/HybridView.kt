package com.margelo.nitro.layoutview

import com.margelo.nitro.core.Callback
import com.margelo.nitro.core.callAndForget
import com.margelo.nitro.renderer.*

class HybridView(override val nativeState: ViewState) :
  HybridLayoutViewSpec(), NativeView, ViewOperations by nativeState {
  override var onFrameChange: Callback<(x: Double, y: Double, width: Double, height: Double) -> Unit>? = null

  override fun setFrame(frame: Frame) {
    nativeState.setFrame(frame)
    onFrameChange?.callAndForget(frame.x, frame.y, frame.width, frame.height)
  }

  init {
    nativeState.bind(this)
  }

  override fun setBackgroundGradient(gradient: LinearGradientOptions) {
    nativeState.setBackgroundGradient(gradient)
  }

  override fun setBoxShadows(shadows: Array<BoxShadowOptions>, renderEffectOnAndroid: Boolean?) {
    val container = nativeState.view as NitroViewGroup
    container.setBoxShadows(shadows, renderEffectOnAndroid == true)
  }

  companion object : HybridLayoutViewSpec.Companion {
    override fun constructor() = HybridView(ViewState(NitroViewGroup(AndroidHost.context)))
  }
}
