import { Android, iOS } from 'nitro-core'
import type { View } from 'nitro-ui-renderer/hybrids'

export * from '#nitro/NativeDatePicker'

/**
 * The platform date and time picker: SwiftUI `DatePicker` on iOS (the compact variant opens a
 * popover), and Material 3's pickers on Android (the compact variant opens a dialog). The
 * `DatePicker` component is the API; this is its native view.
 */
@iOS({ language: 'swift', implementation: { className: 'HybridNativeDatePicker' } })
@Android({ language: 'kotlin', implementation: { className: 'HybridNativeDatePicker' } })
export declare class NativeDatePicker extends View {
  public constructor()
  /** Controlled instant in epoch milliseconds, or `undefined` for an uncontrolled picker. */
  valueMillis: number | undefined
  /** Initial instant of an uncontrolled picker; ignored while `valueMillis` is set. */
  defaultValueMillis: number
  /** The last event count JS has fully processed; see `NativeSwitch.mostRecentEventCount`. */
  mostRecentEventCount: number
  /** `date`, `time` or `datetime`. */
  mode: string
  /** `compact`, `inline` or `wheel`. */
  variant: string
  minimumMillis: number | undefined
  maximumMillis: number | undefined
  disabled: boolean
  /** `0xRRGGBBAA` accent colour, or `undefined` for the platform default. */
  tintColor: number | undefined
  accessibilityLabel: string | undefined
  /** Called on every user pick with the instant native now shows and native's event count. */
  onValueChange: ((millis: number, eventCount: number) => void) | undefined
  /** See `NativeSwitch.onNativeSizeChange`. */
  onNativeSizeChange: (() => void) | undefined
}
