import { Android, iOS } from 'nitro-core'
import type { View } from 'nitro-ui-renderer/hybrids'

export * from '#nitro/NativePicker'

/**
 * The platform picker: SwiftUI `Picker` on iOS (a menu, a wheel or inline rows), and on Android a
 * Material 3 exposed dropdown menu, a wheel or a radio group. The `Picker` component is the API;
 * this is its native view.
 */
@iOS({ language: 'swift', implementation: { className: 'HybridNativePicker' } })
@Android({ language: 'kotlin', implementation: { className: 'HybridNativePicker' } })
export declare class NativePicker extends View {
  public constructor()
  options: string[]
  /** Controlled selection, or `undefined` for an uncontrolled picker. */
  selectedIndex: number | undefined
  /** Initial selection of an uncontrolled picker; ignored while `selectedIndex` is set. */
  defaultSelectedIndex: number
  /** The last event count JS has fully processed; see `NativeSwitch.mostRecentEventCount`. */
  mostRecentEventCount: number
  /** `menu`, `wheel` or `radio`. */
  variant: string
  /** Names the picker: the dropdown's label on Android, the menu's title on iOS. */
  label: string | undefined
  disabled: boolean
  /** `0xRRGGBBAA` accent colour, or `undefined` for the platform default. */
  tintColor: number | undefined
  accessibilityLabel: string | undefined
  /** Called on every user pick with the index native now shows and native's event count. */
  onValueChange: ((index: number, eventCount: number) => void) | undefined
  /** See `NativeSwitch.onNativeSizeChange`. A pick changes the menu's title, so its width. */
  onNativeSizeChange: (() => void) | undefined
}
