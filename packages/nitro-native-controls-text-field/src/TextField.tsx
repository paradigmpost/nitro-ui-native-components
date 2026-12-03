import type { Ref } from 'react'
import { processColor, registerView, viewPropsSetters, type ColorValue, type SharedViewProps } from 'nitro-ui-renderer'
import { Platform } from 'nitro-ui-core'
import { useControlled } from '@nitro-native-controls/core'
import { useRelayout } from '@nitro-native-controls/core'
import { NativeTextField } from './specs/NativeTextField.nitro'

export type TextFieldKeyboardType = 'default' | 'email-address' | 'number-pad' | 'decimal-pad' | 'phone-pad' | 'url'
export type TextFieldAutoCapitalize = 'none' | 'sentences' | 'words' | 'characters'
export type TextFieldReturnKeyType = 'default' | 'done' | 'go' | 'next' | 'search' | 'send'
/** React Native's `enterKeyHint`, an alias for `returnKeyType`. */
export type TextFieldEnterKeyHint = 'enter' | 'done' | 'go' | 'next' | 'previous' | 'search' | 'send'
export type TextFieldSubmitBehavior = 'submit' | 'blurAndSubmit' | 'newline'
/** NitroUI `Text`'s weights, plus React Native's names and numbers, which map to the nearest. */
export type TextFieldFontWeight =
  | 'regular' | 'medium' | 'semibold' | 'bold' | 'normal'
  | '100' | '200' | '300' | '400' | '500' | '600' | '700' | '800' | '900'
  | 100 | 200 | 300 | 400 | 500 | 600 | 700 | 800 | 900

// React Native's autofill names. iOS takes `textContentType`, Android `autoComplete`; as in React
// Native, either one is enough, and it's translated for the other platform.
const CONTENT_TYPE_OF_AUTOCOMPLETE: Record<string, string> = {
  email: 'emailAddress',
  password: 'password',
  'new-password': 'newPassword',
  username: 'username',
  'username-new': 'username',
  name: 'name',
  'given-name': 'givenName',
  'family-name': 'familyName',
  'middle-name': 'middleName',
  'name-prefix': 'namePrefix',
  'name-suffix': 'nameSuffix',
  nickname: 'nickname',
  tel: 'telephoneNumber',
  'tel-device': 'telephoneNumber',
  'sms-otp': 'oneTimeCode',
  'one-time-code': 'oneTimeCode',
  'postal-code': 'postalCode',
  'street-address': 'fullStreetAddress',
  'address-line1': 'streetAddressLine1',
  'address-line2': 'streetAddressLine2',
  'address-line-1': 'streetAddressLine1',
  'address-line-2': 'streetAddressLine2',
  country: 'countryName',
  organization: 'organizationName',
  'organization-title': 'jobTitle',
  'cc-number': 'creditCardNumber',
  url: 'URL',
}
const AUTOCOMPLETE_OF_CONTENT_TYPE: Record<string, string> = Object.fromEntries(
  Object.entries(CONTENT_TYPE_OF_AUTOCOMPLETE).reverse().map(([autoComplete, contentType]) => [contentType, autoComplete]),
)

const WEIGHTS: Record<string, string> = {
  regular: 'regular', normal: 'regular', medium: 'medium', semibold: 'semibold', bold: 'bold',
  100: 'regular', 200: 'regular', 300: 'regular', 400: 'regular', 500: 'medium', 600: 'semibold', 700: 'bold', 800: 'bold', 900: 'bold',
}
const ALIGN: Record<string, string> = { left: 'start', start: 'start', center: 'center', right: 'end', end: 'end', justify: 'start' }
const RETURN_KEY_OF_ENTER_HINT: Record<TextFieldEnterKeyHint, TextFieldReturnKeyType> = {
  enter: 'default', done: 'done', go: 'go', next: 'next', previous: 'default', search: 'search', send: 'send',
}

/** What a `ref` on {@link TextField} gives. */
export interface TextFieldRef {
  focus(): void
  blur(): void
}

/** Props of {@link TextField}. */
export interface TextFieldProps extends SharedViewProps {
  /** Text. Pass it to control the field; leave it `undefined` for an uncontrolled one. */
  value?: string
  /** Initial text of an uncontrolled field. */
  defaultValue?: string
  /** Called with the new text after every user edit. */
  onChangeText?: (text: string) => void
  onFocus?: () => void
  onBlur?: () => void
  /** Called when the return key is pressed, with the field's text. */
  onSubmitEditing?: (text: string) => void
  placeholder?: string
  /** Grows with its text instead of scrolling one line. Defaults to `false`. */
  multiline?: boolean
  keyboardType?: TextFieldKeyboardType
  autoCapitalize?: TextFieldAutoCapitalize
  /** Defaults to `true`. */
  autoCorrect?: boolean
  secureTextEntry?: boolean
  maxLength?: number
  returnKeyType?: TextFieldReturnKeyType
  /** Defaults to `true`. */
  editable?: boolean
  accessibilityLabel?: string
  /** Text colour. Defaults to the platform's label colour. */
  color?: ColorValue
  placeholderTextColor?: ColorValue
  /** In points, like NitroUI's `Text`. Defaults to the platform's body size. Follows the system text size. */
  fontSize?: number
  fontWeight?: TextFieldFontWeight
  /** `left`/`right` become `start`/`end`. */
  textAlign?: 'left' | 'right' | 'start' | 'end' | 'center' | 'justify'
  /** iOS autofill, React Native's names. Also used on Android when `autoComplete` isn't given. */
  textContentType?: string
  /** Android autofill, React Native's names. Also used on iOS when `textContentType` isn't given. */
  autoComplete?: string
  /** Defaults to `blurAndSubmit` for a single line and `newline` for multiline, as in React Native. */
  submitBehavior?: TextFieldSubmitBehavior
  /** @deprecated React Native's older form of `submitBehavior`. */
  blurOnSubmit?: boolean
  /** An alias for `returnKeyType`. */
  enterKeyHint?: TextFieldEnterKeyHint
  ref?: Ref<TextFieldRef>
}

interface NativeTextFieldProps extends SharedViewProps {
  value?: string
  defaultValue?: string
  mostRecentEventCount?: number
  placeholder?: string
  multiline?: boolean
  keyboardType?: string
  autoCapitalize?: string
  autoCorrect?: boolean
  secureTextEntry?: boolean
  maxLength?: number
  returnKeyType?: string
  editable?: boolean
  accessibilityLabel?: string
  textColor?: ColorValue
  placeholderTextColor?: ColorValue
  fontSize?: number
  fontWeight?: string
  textAlign?: string
  textContentType?: string
  autoComplete?: string
  submitBehavior?: string
  onValueChange?: (value: string, eventCount: number) => void
  onFocusChange?: (focused: boolean) => void
  onSubmitEditing?: (text: string) => void
  onNativeSizeChange?: () => void
}

declare module 'nitro-ui-renderer' {
  interface ViewDefinitionMap {
    NitroNativeTextField: { view: NativeTextField; props: NativeTextFieldProps }
  }
}

const NativeTextFieldHost = registerView('NitroNativeTextField', () => new NativeTextField(), {
  ...viewPropsSetters,
  value: (view, value) => { view.value = value },
  defaultValue: (view, defaultValue) => { view.defaultValue = defaultValue },
  mostRecentEventCount: (view, count) => { view.mostRecentEventCount = count ?? 0 },
  placeholder: (view, placeholder) => { view.placeholder = placeholder },
  multiline: (view, multiline) => { view.multiline = multiline ?? false },
  keyboardType: (view, keyboardType) => { view.keyboardType = keyboardType ?? 'default' },
  autoCapitalize: (view, autoCapitalize) => { view.autoCapitalize = autoCapitalize ?? 'sentences' },
  autoCorrect: (view, autoCorrect) => { view.autoCorrect = autoCorrect ?? true },
  secureTextEntry: (view, secure) => { view.secureTextEntry = secure ?? false },
  maxLength: (view, maxLength) => { view.maxLength = maxLength },
  returnKeyType: (view, returnKeyType) => { view.returnKeyType = returnKeyType ?? 'default' },
  editable: (view, editable) => { view.editable = editable ?? true },
  accessibilityLabel: (view, label) => { view.accessibilityLabel = label },
  textColor: (view, color) => { view.textColor = color === undefined ? undefined : processColor(color) },
  placeholderTextColor: (view, color) => { view.placeholderTextColor = color === undefined ? undefined : processColor(color) },
  fontSize: (view, fontSize) => { view.fontSize = fontSize },
  fontWeight: (view, fontWeight) => { view.fontWeight = fontWeight },
  textAlign: (view, textAlign) => { view.textAlign = textAlign },
  textContentType: (view, textContentType) => { view.textContentType = textContentType },
  autoComplete: (view, autoComplete) => { view.autoComplete = autoComplete },
  submitBehavior: (view, submitBehavior) => { view.submitBehavior = submitBehavior ?? 'blurAndSubmit' },
  onValueChange: (view, onValueChange) => { view.onValueChange = onValueChange },
  onFocusChange: (view, onFocusChange) => { view.onFocusChange = onFocusChange },
  onSubmitEditing: (view, onSubmitEditing) => { view.onSubmitEditing = onSubmitEditing },
  onNativeSizeChange: (view, onNativeSizeChange) => { view.onNativeSizeChange = onNativeSizeChange },
})

/**
 * A platform text field, like React Native's `TextInput`: UIKit's on iOS, Compose's
 * `BasicTextField` on Android. It fills the width it is given and is as tall as its text. It has
 * no border or background of its own; text colour, size, weight and alignment are props.
 */
export function TextField({
  value,
  defaultValue,
  onChangeText,
  onFocus,
  onBlur,
  onSubmitEditing,
  placeholder,
  multiline,
  keyboardType,
  autoCapitalize,
  autoCorrect,
  secureTextEntry,
  maxLength,
  returnKeyType,
  editable,
  accessibilityLabel,
  color,
  placeholderTextColor,
  fontSize,
  fontWeight,
  textAlign,
  textContentType,
  autoComplete,
  submitBehavior,
  blurOnSubmit,
  enterKeyHint,
  ref,
  ...rest
}: TextFieldProps) {
  const controlled = useControlled(value, onChangeText)
  const relayout = useRelayout()
  const onFocusChange = (focused: boolean) => (focused ? onFocus?.() : onBlur?.())
  const submit =
    submitBehavior ??
    (blurOnSubmit === undefined
      ? multiline ? 'newline' : 'blurAndSubmit'
      : blurOnSubmit ? 'blurAndSubmit' : multiline ? 'newline' : 'submit')
  const autofill =
    Platform.OS === 'ios'
      ? (textContentType ?? (autoComplete === undefined ? undefined : CONTENT_TYPE_OF_AUTOCOMPLETE[autoComplete]))
      : (autoComplete ?? (textContentType === undefined ? undefined : AUTOCOMPLETE_OF_CONTENT_TYPE[textContentType]))
  return (
    <NativeTextFieldHost
      {...rest}
      ref={ref as Ref<NativeTextField>}
      value={controlled.value}
      defaultValue={defaultValue}
      mostRecentEventCount={controlled.mostRecentEventCount}
      placeholder={placeholder}
      multiline={multiline}
      keyboardType={keyboardType}
      autoCapitalize={autoCapitalize}
      autoCorrect={autoCorrect}
      secureTextEntry={secureTextEntry}
      maxLength={maxLength}
      returnKeyType={returnKeyType ?? (enterKeyHint === undefined ? undefined : RETURN_KEY_OF_ENTER_HINT[enterKeyHint])}
      editable={editable}
      accessibilityLabel={accessibilityLabel}
      textColor={color}
      placeholderTextColor={placeholderTextColor}
      fontSize={fontSize}
      fontWeight={fontWeight === undefined ? undefined : WEIGHTS[String(fontWeight)]}
      textAlign={textAlign === undefined ? undefined : ALIGN[textAlign]}
      textContentType={Platform.OS === 'ios' ? autofill : undefined}
      autoComplete={Platform.OS === 'ios' ? undefined : autofill}
      submitBehavior={submit}
      onValueChange={controlled.onNativeChange}
      onFocusChange={onFocusChange}
      onSubmitEditing={onSubmitEditing}
      onNativeSizeChange={relayout}
    />
  )
}
