import { processColor, registerView, viewPropsSetters, type ColorValue, type SharedViewProps } from 'nitro-ui-renderer'
import { useControlled } from '@nitro-native-controls/core'
import { useRelayout } from '@nitro-native-controls/core'
import { NativeSegmentedControl } from './specs/NativeSegmentedControl.nitro'

/** What {@link SegmentedControlProps.onChange} receives. */
export interface SegmentedControlChange {
  /** Position of the chosen option in `options`. */
  index: number
  /** That option's label, or `''` if `options` no longer has that index. */
  value: string
}

/** Props of {@link SegmentedControl}. */
export interface SegmentedControlProps extends SharedViewProps {
  options: string[]
  /** Pass it to control the selection; leave it `undefined` for an uncontrolled control. */
  selectedIndex?: number
  /** Initial selection of an uncontrolled control. Defaults to `0`. */
  defaultSelectedIndex?: number
  onChange?: (event: SegmentedControlChange) => void
  disabled?: boolean
  tintColor?: ColorValue
  accessibilityLabel?: string
}

interface NativeSegmentedControlProps extends SharedViewProps {
  options: string[]
  selectedIndex?: number
  defaultSelectedIndex?: number
  mostRecentEventCount?: number
  disabled?: boolean
  tintColor?: ColorValue
  accessibilityLabel?: string
  onValueChange?: (index: number, eventCount: number) => void
  onNativeSizeChange?: () => void
}

declare module 'nitro-ui-renderer' {
  interface ViewDefinitionMap {
    NitroNativeSegmentedControl: { view: NativeSegmentedControl; props: NativeSegmentedControlProps }
  }
}

const NativeSegmentedControlHost = registerView('NitroNativeSegmentedControl', () => new NativeSegmentedControl(), {
  ...viewPropsSetters,
  options: (view, options) => { view.options = options ?? [] },
  selectedIndex: (view, index) => { view.selectedIndex = index },
  defaultSelectedIndex: (view, index) => { view.defaultSelectedIndex = index ?? 0 },
  mostRecentEventCount: (view, count) => { view.mostRecentEventCount = count ?? 0 },
  disabled: (view, disabled) => { view.disabled = disabled ?? false },
  tintColor: (view, color) => { view.tintColor = color === undefined ? undefined : processColor(color) },
  accessibilityLabel: (view, label) => { view.accessibilityLabel = label },
  onValueChange: (view, callback) => { view.onValueChange = callback },
  onNativeSizeChange: (view, callback) => { view.onNativeSizeChange = callback },
})

/** The platform segmented control: SwiftUI's segmented `Picker` on iOS, a Material 3 button group on Android. */
export function SegmentedControl({ options, selectedIndex, onChange, ...rest }: SegmentedControlProps) {
  const controlled = useControlled<number>(
    selectedIndex,
    onChange === undefined ? undefined : (index) => onChange({ index, value: options[index] ?? '' }),
  )
  const relayout = useRelayout()
  return (
    <NativeSegmentedControlHost
      {...rest}
      options={options}
      selectedIndex={controlled.value}
      mostRecentEventCount={controlled.mostRecentEventCount}
      onValueChange={controlled.onNativeChange}
      onNativeSizeChange={relayout}
    />
  )
}
