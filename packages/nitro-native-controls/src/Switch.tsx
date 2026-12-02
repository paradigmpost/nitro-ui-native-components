import { useReducer } from 'react'
import { processColor, registerView, viewPropsSetters, type ColorValue, type SharedViewProps } from 'nitro-ui-renderer'
import { useControlled } from './core/useControlled'
import { NativeSwitch } from './specs/NativeSwitch.nitro'

/** Props of {@link Switch}. */
export interface SwitchProps extends SharedViewProps {
  /** Selected state. Pass it to control the switch; leave it `undefined` for an uncontrolled one. */
  value?: boolean
  /** Initial value of an uncontrolled switch. Defaults to `false`. */
  defaultValue?: boolean
  /** Called with the new value after every user interaction. */
  onValueChange?: (value: boolean) => void
  /** Disables interaction. Defaults to `false`. */
  disabled?: boolean
  /** Accent colour of the "on" state: the tint on iOS, the checked track on Android. */
  tintColor?: ColorValue
  accessibilityLabel?: string
}

interface NativeSwitchProps extends SharedViewProps {
  value?: boolean
  defaultValue?: boolean
  mostRecentEventCount?: number
  disabled?: boolean
  tintColor?: ColorValue
  accessibilityLabel?: string
  onValueChange?: (value: boolean, eventCount: number) => void
  onNativeSizeChange?: () => void
}

declare module 'nitro-ui-renderer' {
  interface ViewDefinitionMap {
    NitroNativeSwitch: { view: NativeSwitch; props: NativeSwitchProps }
  }
}

const NativeSwitchHost = registerView('NitroNativeSwitch', () => new NativeSwitch(), {
  ...viewPropsSetters,
  value: (view, value) => { view.value = value },
  defaultValue: (view, defaultValue) => { view.defaultValue = defaultValue },
  mostRecentEventCount: (view, count) => { view.mostRecentEventCount = count ?? 0 },
  disabled: (view, disabled) => { view.disabled = disabled ?? false },
  tintColor: (view, tintColor) => { view.tintColor = tintColor === undefined ? undefined : processColor(tintColor) },
  accessibilityLabel: (view, label) => { view.accessibilityLabel = label },
  onValueChange: (view, onValueChange) => { view.onValueChange = onValueChange },
  onNativeSizeChange: (view, onNativeSizeChange) => { view.onNativeSizeChange = onNativeSizeChange },
})

/**
 * The platform switch: SwiftUI `Toggle` with the `.switch` style on iOS, Material 3 `Switch` on
 * Android. It sizes itself to the control.
 */
export function Switch({ value, defaultValue, onValueChange, disabled, tintColor, accessibilityLabel, ...rest }: SwitchProps) {
  const controlled = useControlled(value, onValueChange)
  // A re-render commits, and a commit runs layout: how native asks for a new layout after its size
  // changed by itself.
  const [, relayout] = useReducer((count: number) => count + 1, 0)
  return (
    <NativeSwitchHost
      {...rest}
      value={controlled.value}
      defaultValue={defaultValue}
      mostRecentEventCount={controlled.mostRecentEventCount}
      disabled={disabled}
      tintColor={tintColor}
      accessibilityLabel={accessibilityLabel}
      onValueChange={controlled.onNativeChange}
      onNativeSizeChange={relayout}
    />
  )
}
