package com.margelo.nitro.layoutview

import com.margelo.nitro.renderer.NitroViewGroup
import com.margelo.nitro.renderer.ViewState
import com.margelo.nitro.renderer.BoxShadowOptions as RendererBoxShadowOptions
import com.margelo.nitro.renderer.LinearGradientOptions as RendererLinearGradientOptions
import com.margelo.nitro.renderer.Point as RendererPoint

// LayoutView's spec generates its own copies of NitroUI's gradient and shadow types, in this
// package. These take them where the copied HybridView passes them to NitroUI, which wants its own;
// as extensions, they are picked over NitroUI's members only for this package's types.

internal fun ViewState.setBackgroundGradient(gradient: LinearGradientOptions) {
  setBackgroundGradient(
    RendererLinearGradientOptions(
      gradient.colors,
      gradient.locations,
      gradient.start?.let { RendererPoint(it.x, it.y) },
      gradient.end?.let { RendererPoint(it.x, it.y) },
    ),
  )
}

internal fun NitroViewGroup.setBoxShadows(shadows: Array<BoxShadowOptions>, useRenderEffectForOutsets: Boolean) {
  setBoxShadows(
    shadows.map {
      RendererBoxShadowOptions(it.offsetX, it.offsetY, it.blurRadius, it.spreadDistance, it.color, it.inset)
    }.toTypedArray(),
    useRenderEffectForOutsets,
  )
}
