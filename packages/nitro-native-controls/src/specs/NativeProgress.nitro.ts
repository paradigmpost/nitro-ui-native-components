import { Android, iOS } from 'nitro-core'
import type { View } from 'nitro-ui-renderer/hybrids'

export * from '#nitro/NativeProgress'

/**
 * The platform progress indicator: SwiftUI `ProgressView` on iOS, Material 3 progress indicators
 * on Android. The `Progress` component is the API; this is its native view.
 */
@iOS({ language: 'swift', implementation: { className: 'HybridNativeProgress' } })
@Android({ language: 'kotlin', implementation: { className: 'HybridNativeProgress' } })
export declare class NativeProgress extends View {
  public constructor()
  /** `'linear'`, `'circular'` or `'loading'`; anything else is `'linear'`. */
  variant: string
  /** `'flat'` or `'wavy'` (Android's Expressive indicators). */
  appearance: string
  /** Android's contained loading indicator. */
  contained: boolean
  /** Progress from 0 to 1, or `undefined` for an indeterminate indicator. */
  value: number | undefined
  /** `0xRRGGBBAA`, or `undefined` for the platform default. */
  tintColor: number | undefined
  trackColor: number | undefined
  accessibilityLabel: string | undefined
  /** Called when the indicator's size changed without a React commit; see `NativeSwitch`. */
  onNativeSizeChange: (() => void) | undefined
}
