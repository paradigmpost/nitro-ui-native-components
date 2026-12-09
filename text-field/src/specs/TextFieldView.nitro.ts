import { Android, iOS } from 'nitro-core'
import type { View } from 'nitro-ui-renderer/hybrids'

export * from '#nitro/TextFieldView'

/**
 * An unstyled platform text field, like React Native's `TextInput`: `UITextField` (or `UITextView`
 * when multiline) on iOS, Compose `BasicTextField` on Android. The `TextField` component is the API; this is its native view.
 */
@iOS({ language: 'swift', implementation: { className: 'HybridTextFieldView' } })
@Android({ language: 'kotlin', implementation: { className: 'HybridTextFieldView' } })
export declare class TextFieldView extends View {
  public constructor()
  /** Controlled text, or `undefined` for an uncontrolled field. */
  value: string | undefined
  /** Initial text of an uncontrolled field; ignored while `value` is set. */
  defaultValue: string | undefined
  /**
   * The last event count JS has fully processed. Native accepts a `value` write only once it has
   * seen this many of its own events.
   */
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
  /** Text colour as `0xRRGGBBAA`, or `undefined` for the platform's label colour. */
  textColor: number | undefined
  /** Placeholder colour as `0xRRGGBBAA`, or `undefined` for the platform's. */
  placeholderTextColor: number | undefined
  /** In points (sp on Android), like NitroUI's `Text`; `undefined` for the platform's body size. Follows the system text size. */
  fontSize: number | undefined
  /** `regular`, `medium`, `semibold` or `bold`, NitroUI `Text`'s weights; `undefined` for regular. */
  fontWeight: string | undefined
  /** `start`, `center` or `end`. */
  textAlign: string | undefined
  /** iOS autofill: a React Native `textContentType` name (`username`, `password`, `emailAddress`, `oneTimeCode`, …). Android ignores it. */
  textContentType: string | undefined
  /** Android autofill: a React Native `autoComplete` name (`email`, `password`, `username`, `sms-otp`, …). iOS ignores it. */
  autoComplete: string | undefined
  /** What return does: `submit` (report it, keep focus), `blurAndSubmit` (report it, then give focus up) or `newline` (multiline only: insert a line). */
  submitBehavior: string
  /** Called on every user edit with the text native now shows and native's event count. */
  onValueChange: ((value: string, eventCount: number) => void) | undefined
  onFocusChange: ((focused: boolean) => void) | undefined
  /** Called when the return key is pressed, with the field's text. */
  onSubmitEditing: ((text: string) => void) | undefined
  /**
   * Called when the field's size changed without a React commit, so its layout node is dirty and
   * layout must run again. A commit runs layout. A multiline field grows as it is typed in.
   */
  onNativeSizeChange: (() => void) | undefined
  /** Takes focus, which shows the keyboard. */
  focus(): void
  /** Gives up focus, which hides the keyboard. */
  blur(): void
}
