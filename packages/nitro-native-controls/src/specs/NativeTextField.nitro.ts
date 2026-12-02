import { Android, iOS } from 'nitro-core'
import type { View } from 'nitro-ui-renderer/hybrids'

export * from '#nitro/NativeTextField'

/**
 * An unstyled platform text field, like React Native's `TextInput`: `UITextField` (or `UITextView`
 * when multiline) on iOS, Compose `BasicTextField` on Android. The `TextField` component is the API; this is its native view.
 */
@iOS({ language: 'swift', implementation: { className: 'HybridNativeTextField' } })
@Android({ language: 'kotlin', implementation: { className: 'HybridNativeTextField' } })
export declare class NativeTextField extends View {
  public constructor()
  /** Controlled text, or `undefined` for an uncontrolled field. */
  value: string | undefined
  /** Initial text of an uncontrolled field; ignored while `value` is set. */
  defaultValue: string | undefined
  /** The last event count JS has fully processed; see `NativeSwitch.mostRecentEventCount`. */
  mostRecentEventCount: number
  placeholder: string | undefined
  /** Grows with its text instead of scrolling one line. */
  multiline: boolean
  /** `default`, `email-address`, `number-pad`, `decimal-pad`, `phone-pad` or `url`. */
  keyboardType: string
  /** `none`, `sentences`, `words` or `characters`. */
  autoCapitalize: string
  autoCorrect: boolean
  secureTextEntry: boolean
  /** The most UTF-16 code units the field accepts, or `undefined` for no limit. */
  maxLength: number | undefined
  /** `default`, `done`, `go`, `next`, `search` or `send`. */
  returnKeyType: string
  editable: boolean
  accessibilityLabel: string | undefined
  /** Called on every user edit with the text native now shows and native's event count. */
  onValueChange: ((value: string, eventCount: number) => void) | undefined
  onFocusChange: ((focused: boolean) => void) | undefined
  /** Called when the return key is pressed, with the field's text. */
  onSubmitEditing: ((text: string) => void) | undefined
  /** See `NativeSwitch.onNativeSizeChange`. A multiline field grows as it is typed in. */
  onNativeSizeChange: (() => void) | undefined
  /** Takes focus, which shows the keyboard. */
  focus(): void
  /** Gives up focus, which hides the keyboard. */
  blur(): void
}
