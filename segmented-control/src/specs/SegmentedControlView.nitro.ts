import { Android, iOS } from 'nitro-core'
import type { View } from 'nitro-ui-renderer/hybrids'

export * from '#nitro/SegmentedControlView'

/**
 * The platform segmented control: SwiftUI `Picker` with the `.segmented` style on iOS, a Material 3
 * connected button group on Android. The `SegmentedControl` component is the API.
 *
 * Copied from nitro-native-controls' `NativeSegmentedControl`, under its own name so both packages
 * can be installed in one app.
 */
@iOS({ language: 'swift', implementation: { className: 'HybridSegmentedControlView' } })
@Android({ language: 'kotlin', implementation: { className: 'HybridSegmentedControlView' } })
export declare class SegmentedControlView extends View {
  public constructor()
  options: string[]
  /** Controlled index, or `undefined` for an uncontrolled control. */
  selectedIndex: number | undefined
  /** Initial index of an uncontrolled control. */
  defaultSelectedIndex: number
  /**
   * The last event count JS has fully processed. Native ignores a `selectedIndex` older than its
   * own count, so a controlled control never shows a stale value (see `useControlled`).
   */
  mostRecentEventCount: number
  disabled: boolean
  tintColor: number | undefined
  accessibilityLabel: string | undefined
  onValueChange: ((index: number, eventCount: number) => void) | undefined
  onNativeSizeChange: (() => void) | undefined
}
