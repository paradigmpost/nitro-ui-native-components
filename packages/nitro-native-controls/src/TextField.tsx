import type { Ref } from 'react'
import { registerView, viewPropsSetters, type SharedViewProps } from 'nitro-ui-renderer'
import { useControlled } from './core/useControlled'
import { useRelayout } from './core/useRelayout'
import { NativeTextField } from './specs/NativeTextField.nitro'

export type TextFieldKeyboardType = 'default' | 'email-address' | 'number-pad' | 'decimal-pad' | 'phone-pad' | 'url'
export type TextFieldAutoCapitalize = 'none' | 'sentences' | 'words' | 'characters'
export type TextFieldReturnKeyType = 'default' | 'done' | 'go' | 'next' | 'search' | 'send'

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
  onValueChange: (view, onValueChange) => { view.onValueChange = onValueChange },
  onFocusChange: (view, onFocusChange) => { view.onFocusChange = onFocusChange },
  onSubmitEditing: (view, onSubmitEditing) => { view.onSubmitEditing = onSubmitEditing },
  onNativeSizeChange: (view, onNativeSizeChange) => { view.onNativeSizeChange = onNativeSizeChange },
})

/**
 * An unstyled platform text field, like React Native's `TextInput`: UIKit's on iOS, Compose's
 * `BasicTextField` on Android. It fills the width it is given and is as tall as its text.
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
  ref,
  ...rest
}: TextFieldProps) {
  const controlled = useControlled(value, onChangeText)
  const relayout = useRelayout()
  const onFocusChange = (focused: boolean) => (focused ? onFocus?.() : onBlur?.())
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
      returnKeyType={returnKeyType}
      editable={editable}
      accessibilityLabel={accessibilityLabel}
      onValueChange={controlled.onNativeChange}
      onFocusChange={onFocusChange}
      onSubmitEditing={onSubmitEditing}
      onNativeSizeChange={relayout}
    />
  )
}
