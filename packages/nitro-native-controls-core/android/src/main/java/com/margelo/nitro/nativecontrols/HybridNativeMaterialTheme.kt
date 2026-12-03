package com.margelo.nitro.nativecontrols

import com.margelo.nitro.nitroui.core.NitroUiMaterialTheme

/**
 * Stateless: every instance reads and writes the process-wide [NitroUiMaterialTheme], as
 * react-native-nitro-ui's `HybridNitroUiMaterialTheme` does. Called on the JS thread; the write is
 * snapshot state and needs no hop to the UI thread.
 */
class HybridNativeMaterialTheme : HybridNativeMaterialThemeSpec() {
  override var expressive: Boolean
    get() = NitroUiMaterialTheme.expressive
    set(value) {
      NitroUiMaterialTheme.expressive = value
    }

  override fun composedReport(): String = NitroUiMaterialTheme.report()

  companion object : HybridNativeMaterialThemeSpec.Companion {
    override fun constructor(): HybridNativeMaterialTheme = HybridNativeMaterialTheme()
  }
}
