import { Android, iOS } from 'nitro-core'
import type { View } from 'nitro-ui-renderer/hybrids'

export * from '#nitro/SliderView'

/**
 * The platform slider: SwiftUI `Slider` on iOS, Material Components' `Slider` on Android. The `Slider`
 * component is the API; this is its native view.
 */
@iOS({ language: 'swift', implementation: { className: 'HybridSliderView' } })
@Android({ language: 'kotlin', implementation: { className: 'HybridSliderView' } })
export declare class SliderView extends View {
  public constructor()
  /** Controlled value, or `undefined` for an uncontrolled slider. */
  value: number | undefined
  /** Initial value of an uncontrolled slider. */
  defaultValue: number | undefined
  /** The last event count JS has fully processed (see `useControlled`). */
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
