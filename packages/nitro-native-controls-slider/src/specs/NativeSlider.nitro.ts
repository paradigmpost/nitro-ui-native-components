import { Android, iOS } from 'nitro-core'
import type { View } from 'nitro-ui-renderer/hybrids'

export * from '#nitro/NativeSlider'

/**
 * The platform slider: SwiftUI `Slider` on iOS, Material 3 `Slider` on Android. The `Slider`
 * component is the API; this is its native view.
 */
@iOS({ language: 'swift', implementation: { className: 'HybridNativeSlider' } })
@Android({ language: 'kotlin', implementation: { className: 'HybridNativeSlider' } })
export declare class NativeSlider extends View {
  public constructor()
  /** Controlled value, or `undefined` for an uncontrolled slider. */
  value: number | undefined
  /** Initial value of an uncontrolled slider. */
  defaultValue: number | undefined
  /** The last event count JS has fully processed; see `NativeSwitch`. */
  mostRecentEventCount: number
  minimumValue: number
  maximumValue: number
  /** `0` for a continuous slider. */
  step: number
  disabled: boolean
  tintColor: number | undefined
  accessibilityLabel: string | undefined
  onValueChange: ((value: number, eventCount: number) => void) | undefined
  onSlidingStart: ((value: number, eventCount: number) => void) | undefined
  onSlidingComplete: ((value: number, eventCount: number) => void) | undefined
  onNativeSizeChange: (() => void) | undefined
}
