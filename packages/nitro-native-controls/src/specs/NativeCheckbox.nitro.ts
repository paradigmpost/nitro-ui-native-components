import { Android, iOS } from 'nitro-core'
import type { View } from 'nitro-ui-renderer/hybrids'

export * from '#nitro/NativeCheckbox'

/**
 * The platform checkbox: a SwiftUI `Toggle` drawn as a circle, a square or a switch on iOS, and
 * Material 3 `Checkbox` (or `TriStateCheckbox`) on Android. The `Checkbox` component is the API;
 * this is its native view.
 */
@iOS({ language: 'swift', implementation: { className: 'HybridNativeCheckbox' } })
@Android({ language: 'kotlin', implementation: { className: 'HybridNativeCheckbox' } })
export declare class NativeCheckbox extends View {
  public constructor()
  /** Controlled state, or `undefined` for an uncontrolled checkbox. */
  checked: boolean | undefined
  /** Initial state of an uncontrolled checkbox; ignored while `checked` is set. */
  defaultChecked: boolean | undefined
  /** Draws the mixed state. Android only; iOS has no mixed glyph and ignores it. */
  indeterminate: boolean
  /** `circle`, `square` or `switch`. iOS only. */
  iosStyle: string
  /** The last event count JS has fully processed; see `NativeSwitch.mostRecentEventCount`. */
  mostRecentEventCount: number
  /** Text drawn beside the box, which also takes taps. */
  label: string | undefined
  disabled: boolean
  /** `0xRRGGBBAA` colour for the checked state, or `undefined` for the platform default. */
  tintColor: number | undefined
  accessibilityLabel: string | undefined
  /** Called on every user interaction with the state native now shows and native's event count. */
  onCheckedChange: ((checked: boolean, eventCount: number) => void) | undefined
  /** See `NativeSwitch.onNativeSizeChange`. */
  onNativeSizeChange: (() => void) | undefined
}
