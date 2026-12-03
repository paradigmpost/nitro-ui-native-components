import { useState } from 'react'
import { processColor, registerView, viewPropsSetters, type ColorValue, type SharedViewProps } from 'nitro-ui-renderer'
import { useControlled } from '@nitro-native-controls/core'
import { useRelayout } from '@nitro-native-controls/core'
import { NativeDatePicker } from './specs/NativeDatePicker.nitro'

export type DatePickerMode = 'date' | 'time' | 'datetime'
/** `compact` shows a field that opens the picker; `inline` and `wheel` show it in place. */
export type DatePickerVariant = 'compact' | 'inline' | 'wheel'

/** Props of {@link DatePicker}. */
export interface DatePickerProps extends SharedViewProps {
  /** Pass it to control the picker; leave it `undefined` for an uncontrolled one. */
  value?: Date
  /** Initial value of an uncontrolled picker. Defaults to when it mounted. */
  defaultValue?: Date
  onChange?: (date: Date) => void
  /** Defaults to `'date'`. */
  mode?: DatePickerMode
  /** Defaults to `'compact'`. */
  variant?: DatePickerVariant
  minimumDate?: Date
  maximumDate?: Date
  disabled?: boolean
  tintColor?: ColorValue
  accessibilityLabel?: string
}

interface NativeDatePickerProps extends SharedViewProps {
  valueMillis?: number
  defaultValueMillis?: number
  mostRecentEventCount?: number
  mode?: string
  variant?: string
  minimumMillis?: number
  maximumMillis?: number
  disabled?: boolean
  tintColor?: ColorValue
  accessibilityLabel?: string
  onValueChange?: (millis: number, eventCount: number) => void
  onNativeSizeChange?: () => void
}

declare module 'nitro-ui-renderer' {
  interface ViewDefinitionMap {
    NitroNativeDatePicker: { view: NativeDatePicker; props: NativeDatePickerProps }
  }
}

const NativeDatePickerHost = registerView('NitroNativeDatePicker', () => new NativeDatePicker(), {
  ...viewPropsSetters,
  valueMillis: (view, millis) => { view.valueMillis = millis },
  defaultValueMillis: (view, millis) => { view.defaultValueMillis = millis ?? 0 },
  mostRecentEventCount: (view, count) => { view.mostRecentEventCount = count ?? 0 },
  mode: (view, mode) => { view.mode = mode ?? 'date' },
  variant: (view, variant) => { view.variant = variant ?? 'compact' },
  minimumMillis: (view, millis) => { view.minimumMillis = millis },
  maximumMillis: (view, millis) => { view.maximumMillis = millis },
  disabled: (view, disabled) => { view.disabled = disabled ?? false },
  tintColor: (view, color) => { view.tintColor = color === undefined ? undefined : processColor(color) },
  accessibilityLabel: (view, label) => { view.accessibilityLabel = label },
  onValueChange: (view, callback) => { view.onValueChange = callback },
  onNativeSizeChange: (view, callback) => { view.onNativeSizeChange = callback },
})

function millisOf(date: Date | undefined): number | undefined {
  if (date === undefined) return undefined
  const millis = date.getTime()
  return Number.isFinite(millis) ? millis : undefined
}

function clampMillis(millis: number | undefined, minimum: number | undefined, maximum: number | undefined) {
  if (millis === undefined) return undefined
  if (minimum !== undefined && millis < minimum) return minimum
  if (maximum !== undefined && millis > maximum) return maximum
  return millis
}

/**
 * The platform date and time picker: SwiftUI's `DatePicker` on iOS, Material 3's date and time
 * pickers on Android. The compact variant sizes itself to its field and opens the picker in a
 * popover (iOS) or a dialog (Android); the others fill their width.
 */
export function DatePicker({
  value,
  defaultValue,
  onChange,
  mode,
  variant,
  minimumDate,
  maximumDate,
  ...rest
}: DatePickerProps) {
  const resolvedMode = mode === 'time' || mode === 'datetime' ? mode : 'date'
  const resolvedVariant = variant === 'inline' || variant === 'wheel' ? variant : 'compact'
  const minimumMillis = millisOf(minimumDate)
  const maximumMillis = millisOf(maximumDate)
  // `Date.now()` in the render body would change the prop on every render.
  const [mountedAt] = useState(() => Date.now())
  const controlled = useControlled<number>(
    clampMillis(millisOf(value), minimumMillis, maximumMillis),
    onChange === undefined ? undefined : (millis) => onChange(new Date(millis)),
  )
  const relayout = useRelayout()
  return (
    <NativeDatePickerHost
      {...rest}
      // Another variant is another control: remount rather than reconfigure.
      key={resolvedVariant}
      valueMillis={controlled.value}
      defaultValueMillis={clampMillis(millisOf(defaultValue), minimumMillis, maximumMillis) ?? mountedAt}
      mostRecentEventCount={controlled.mostRecentEventCount}
      mode={resolvedMode}
      variant={resolvedVariant}
      minimumMillis={minimumMillis}
      maximumMillis={maximumMillis}
      onValueChange={controlled.onNativeChange}
      onNativeSizeChange={relayout}
    />
  )
}
