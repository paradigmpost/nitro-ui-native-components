import { Android, iOS } from 'nitro-core'
import type { View } from 'nitro-ui-renderer/hybrids'

export * from '#nitro/SwitchView'

/**
 * The platform switch: SwiftUI `Toggle` with the `.switch` style on iOS, Material Components'
 * Material 3 `MaterialSwitch` on Android. The `Switch` component is the API; this is its native view.
 */
@iOS({ language: 'swift', implementation: { className: 'HybridSwitchView' } })
@Android({ language: 'kotlin', implementation: { className: 'HybridSwitchView' } })
export declare class SwitchView extends View {
  public constructor()
  /** Controlled value, or `undefined` for an uncontrolled switch. */
  value: boolean | undefined
  /** Initial value of an uncontrolled switch; ignored while `value` is set. */
  defaultValue: boolean | undefined
  /**
   * The last event count JS has fully processed. Native accepts a `value` write only once it has
   * seen this many of its own events.
   */
  mostRecentEventCount: number
  disabled: boolean
  /** `0xRRGGBBAA` colour for the "on" state, or `undefined` for the platform default. */
  tintColor: number | undefined
  accessibilityLabel: string | undefined
  /** Called on every user interaction with the value native now shows and native's event count. */
  onValueChange: ((value: boolean, eventCount: number) => void) | undefined
  /**
   * Called when the control's size changed without a React commit, so its layout node is dirty
   * and layout must run again. A commit runs layout.
   */
  onNativeSizeChange: (() => void) | undefined
}
