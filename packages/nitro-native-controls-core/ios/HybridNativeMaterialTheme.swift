// iOS has no Material theme: this only keeps the setting, so reading it back gives what was set.

internal import NitroModules

final class HybridNativeMaterialTheme: HybridNativeMaterialThemeSpec {
  var expressive = true

  func composedReport() throws -> String { "" }
}
