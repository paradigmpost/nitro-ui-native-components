import { Android, iOS } from 'nitro-core'
import type { View } from 'nitro-ui-renderer/hybrids'

export * from '#nitro/NativeSegmentedControl'

/**
 * The platform segmented control: SwiftUI `Picker` with the `.segmented` style on iOS, a Material 3
 * connected button group on Android. The `SegmentedControl` component is the API.
 */
@iOS({ language: 'swift', implementation: { className: 'HybridNativeSegmentedControl' } })
@Android({ language: 'kotlin', implementation: { className: 'HybridNativeSegmentedControl' } })
export declare class NativeSegmentedControl extends View {
  public constructor()
  options: string[]
  /** Controlled index, or `undefined` for an uncontrolled control. */
  selectedIndex: number | undefined
  /** Initial index of an uncontrolled control. */
  defaultSelectedIndex: number
  /** The last event count JS has fully processed; see `NativeSwitch`. */
  mostRecentEventCount: number
  disabled: boolean
  tintColor: number | undefined
  accessibilityLabel: string | undefined
  onValueChange: ((index: number, eventCount: number) => void) | undefined
  onNativeSizeChange: (() => void) | undefined
}
