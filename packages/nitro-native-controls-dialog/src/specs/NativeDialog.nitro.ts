import { Android, iOS } from 'nitro-core'
import type { View } from 'nitro-ui-renderer/hybrids'

export * from '#nitro/NativeDialog'

/** One button of a dialog. */
export interface NativeDialogAction {
  id: string
  title: string
  /** `default`, `cancel` or `destructive`. */
  role: string
  disabled: boolean
}

/**
 * An alert or a confirmation dialog: UIKit's `UIAlertController` in a window of its own on iOS, a
 * Material 3 `AlertDialog` or bottom sheet on Android. Its view is a 0 x 0 anchor. The
 * `AlertDialog` and `ConfirmationDialog` components are the API; this is their native view.
 */
@iOS({ language: 'swift', implementation: { className: 'HybridNativeDialog' } })
@Android({ language: 'kotlin', implementation: { className: 'HybridNativeDialog' } })
export declare class NativeDialog extends View {
  public constructor()
  /** `alert` or `confirmation`. */
  variant: string
  /** Whether the dialog is up, behind the event-count handshake. */
  presented: boolean
  /** The last event count JS has fully processed; see `NativeSwitch.mostRecentEventCount`. */
  mostRecentEventCount: number
  title: string
  message: string | undefined
  /** `automatic`, `visible` or `hidden`: whether a confirmation dialog shows its title. */
  titleVisibility: string
  actions: NativeDialogAction[]
  /** Whether a tap outside or the back gesture closes it. */
  dismissible: boolean
  /** `0xRRGGBBAA` accent colour, or `undefined` for the platform default. */
  tintColor: number | undefined
  /** Called when the user closes the dialog, with `false` and native's event count. */
  onPresentedChange: ((presented: boolean, eventCount: number) => void) | undefined
  /** Called with the id of the action the user chose, before the dialog reports it closed. */
  onAction: ((id: string) => void) | undefined
}
