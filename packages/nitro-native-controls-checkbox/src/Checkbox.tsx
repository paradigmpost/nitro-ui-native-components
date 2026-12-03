import { processColor, registerView, viewPropsSetters, type ColorValue, type SharedViewProps } from 'nitro-ui-renderer'
import { useControlled } from '@nitro-native-controls/core'
import { useRelayout } from '@nitro-native-controls/core'
import { NativeCheckbox } from './specs/NativeCheckbox.nitro'

/** How the checkbox is drawn on iOS, which has no checkbox control of its own. */
export type CheckboxIosStyle = 'circle' | 'square' | 'switch'

/** Props of {@link Checkbox}. */
export interface CheckboxProps extends SharedViewProps {
  /** Checked state. Pass it to control the checkbox; leave it `undefined` for an uncontrolled one. */
  checked?: boolean
  /** Initial state of an uncontrolled checkbox. Defaults to `false`. */
  defaultChecked?: boolean
  /** Called with the new state after every user interaction. */
  onCheckedChange?: (checked: boolean) => void
  /** Draws the mixed state on Android. A tap still reports `checked: true`. Defaults to `false`. */
  indeterminate?: boolean
  /** Text beside the box. It takes taps too, and is the accessibility label unless one is given. */
  label?: string
  /** Defaults to `'circle'`. */
  iosStyle?: CheckboxIosStyle
  /** Disables interaction. Defaults to `false`. */
  disabled?: boolean
  /** Accent colour of the checked state. */
  tintColor?: ColorValue
  accessibilityLabel?: string
}

interface NativeCheckboxProps extends SharedViewProps {
  checked?: boolean
  defaultChecked?: boolean
  indeterminate?: boolean
  iosStyle?: string
  mostRecentEventCount?: number
  label?: string
  disabled?: boolean
  tintColor?: ColorValue
  accessibilityLabel?: string
  onCheckedChange?: (checked: boolean, eventCount: number) => void
  onNativeSizeChange?: () => void
}

declare module 'nitro-ui-renderer' {
  interface ViewDefinitionMap {
    NitroNativeCheckbox: { view: NativeCheckbox; props: NativeCheckboxProps }
  }
}

const NativeCheckboxHost = registerView('NitroNativeCheckbox', () => new NativeCheckbox(), {
  ...viewPropsSetters,
  checked: (view, checked) => { view.checked = checked },
  defaultChecked: (view, defaultChecked) => { view.defaultChecked = defaultChecked },
  indeterminate: (view, indeterminate) => { view.indeterminate = indeterminate ?? false },
  iosStyle: (view, iosStyle) => { view.iosStyle = iosStyle ?? 'circle' },
  mostRecentEventCount: (view, count) => { view.mostRecentEventCount = count ?? 0 },
  label: (view, label) => { view.label = label === '' ? undefined : label },
  disabled: (view, disabled) => { view.disabled = disabled ?? false },
  tintColor: (view, tintColor) => { view.tintColor = tintColor === undefined ? undefined : processColor(tintColor) },
  accessibilityLabel: (view, label) => { view.accessibilityLabel = label },
  onCheckedChange: (view, onCheckedChange) => { view.onCheckedChange = onCheckedChange },
  onNativeSizeChange: (view, onNativeSizeChange) => { view.onNativeSizeChange = onNativeSizeChange },
})

/**
 * A checkbox with an optional label: Material 3 on Android, and on iOS a SwiftUI toggle drawn as
 * a circle, a square or a switch. It sizes itself to its content.
 */
export function Checkbox({
  checked,
  defaultChecked,
  onCheckedChange,
  indeterminate,
  label,
  iosStyle,
  disabled,
  tintColor,
  accessibilityLabel,
  ...rest
}: CheckboxProps) {
  const controlled = useControlled(checked, onCheckedChange)
  const relayout = useRelayout()
  return (
    <NativeCheckboxHost
      {...rest}
      checked={controlled.value}
      defaultChecked={defaultChecked}
      indeterminate={indeterminate}
      iosStyle={iosStyle}
      mostRecentEventCount={controlled.mostRecentEventCount}
      label={label}
      disabled={disabled}
      tintColor={tintColor}
      accessibilityLabel={accessibilityLabel}
      onCheckedChange={controlled.onNativeChange}
      onNativeSizeChange={relayout}
    />
  )
}
