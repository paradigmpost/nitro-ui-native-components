import { Android, iOS, type HybridObject } from 'nitro-core'

export * from '#nitro/NativeMaterialTheme'

/**
 * The Material 3 theme every Android control is drawn with, process-wide: react-native-nitro-ui's
 * `NitroUiMaterialTheme`. iOS has no Material theme, so its implementation only keeps the setting.
 */
@iOS({ language: 'swift', implementation: { className: 'HybridNativeMaterialTheme' } })
@Android({ language: 'kotlin', implementation: { className: 'HybridNativeMaterialTheme' } })
export declare class NativeMaterialTheme extends HybridObject {
  public constructor()
  /** Material 3 Expressive (the default) rather than the baseline theme. */
  expressive: boolean
  /** Test-only: what the theme roots composed with, or `''` on iOS. */
  composedReport(): string
}
