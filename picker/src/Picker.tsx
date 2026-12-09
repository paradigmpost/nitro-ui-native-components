import { processColor, registerView, viewPropsSetters, type ColorValue, type SharedViewProps } from 'nitro-ui-renderer'
import { useControlled } from './core/useControlled'
import { useRelayout } from './core/useRelayout'
import { NativePicker } from './specs/NativePicker.nitro'

/** How the options are shown: a menu (the default), a wheel, or radio rows. */
export type PickerVariant = 'menu' | 'wheel' | 'radio'

/** What {@link PickerProps.onChange} receives. */
export interface PickerChange {
  /** Position of the chosen option in `options`. */
  index: number
  /** That option's label, or `''` if `options` no longer has that index. */
  value: string
}

/** Props of {@link Picker}. */
export interface PickerProps extends SharedViewProps {
  options: string[]
  /** Pass it to control the selection; leave it `undefined` for an uncontrolled picker. */
  selectedIndex?: number
  /** Initial selection of an uncontrolled picker. Defaults to `0`. */
  defaultSelectedIndex?: number
  onChange?: (event: PickerChange) => void
  /** Defaults to `'menu'`. */
  variant?: PickerVariant
  /** Names the picker; also the accessibility label unless one is given. */
  label?: string
  disabled?: boolean
  tintColor?: ColorValue
  accessibilityLabel?: string
}

interface NativePickerProps extends SharedViewProps {
  options: string[]
  selectedIndex?: number
  defaultSelectedIndex?: number
  mostRecentEventCount?: number
  variant?: string
  label?: string
  disabled?: boolean
  tintColor?: ColorValue
  accessibilityLabel?: string
  onValueChange?: (index: number, eventCount: number) => void
  onNativeSizeChange?: () => void
}

// Registered under its own name, so it doesn't replace nitro-native-controls' `NitroNativePicker`
// when both are installed.
declare module 'nitro-ui-renderer' {
  interface ViewDefinitionMap {
    NitroUiNativeComponentsPicker: { view: NativePicker; props: NativePickerProps }
  }
}

const NativePickerHost = registerView('NitroUiNativeComponentsPicker', () => new NativePicker(), {
  ...viewPropsSetters,
  options: (view, options) => { view.options = options ?? [] },
  selectedIndex: (view, index) => { view.selectedIndex = index },
  defaultSelectedIndex: (view, index) => { view.defaultSelectedIndex = index ?? 0 },
  mostRecentEventCount: (view, count) => { view.mostRecentEventCount = count ?? 0 },
  variant: (view, variant) => { view.variant = variant ?? 'menu' },
  label: (view, label) => { view.label = label === '' ? undefined : label },
  disabled: (view, disabled) => { view.disabled = disabled ?? false },
  tintColor: (view, color) => { view.tintColor = color === undefined ? undefined : processColor(color) },
  accessibilityLabel: (view, label) => { view.accessibilityLabel = label },
  onValueChange: (view, callback) => { view.onValueChange = callback },
  onNativeSizeChange: (view, callback) => { view.onNativeSizeChange = callback },
})

/**
 * Picks one of a list of options: SwiftUI's `Picker` on iOS, and on Android a Material 3 dropdown,
 * a wheel or a radio group. The menu sizes itself to the chosen option; the wheel fills its width.
 */
export function Picker({ options, selectedIndex, onChange, ...rest }: PickerProps) {
  const controlled = useControlled<number>(
    selectedIndex,
    onChange === undefined ? undefined : (index) => onChange({ index, value: options[index] ?? '' }),
  )
  const relayout = useRelayout()
  return (
    <NativePickerHost
      {...rest}
      options={options}
      selectedIndex={controlled.value}
      mostRecentEventCount={controlled.mostRecentEventCount}
      onValueChange={controlled.onNativeChange}
      onNativeSizeChange={relayout}
    />
  )
}
