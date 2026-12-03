import { processColor, registerView, viewPropsSetters, type ColorValue, type SharedViewProps } from 'nitro-ui-renderer'
import { useControlled } from '@nitro-native-controls/core'
import { useRelayout } from '@nitro-native-controls/core'
import { NativeSlider } from './specs/NativeSlider.nitro'

/** Props of {@link Slider}. */
export interface SliderProps extends SharedViewProps {
  /** Pass it to control the slider; leave it `undefined` for an uncontrolled one. */
  value?: number
  /** Initial value of an uncontrolled slider. Defaults to `minimumValue`. */
  defaultValue?: number
  /** Defaults to `0`. */
  minimumValue?: number
  /** Defaults to `1`. */
  maximumValue?: number
  /** The value's increment; `0`, the default, is continuous. */
  step?: number
  disabled?: boolean
  tintColor?: ColorValue
  accessibilityLabel?: string
  /** Called with every value the user drags through. */
  onValueChange?: (value: number) => void
  /** Called when a drag starts, with the value it starts from. */
  onSlidingStart?: (value: number) => void
  /** Called when a drag ends, with the value it settled on. */
  onSlidingComplete?: (value: number) => void
}

interface NativeSliderProps extends SharedViewProps {
  value?: number
  defaultValue?: number
  mostRecentEventCount?: number
  minimumValue?: number
  maximumValue?: number
  step?: number
  disabled?: boolean
  tintColor?: ColorValue
  accessibilityLabel?: string
  onValueChange?: (value: number, eventCount: number) => void
  onSlidingStart?: (value: number, eventCount: number) => void
  onSlidingComplete?: (value: number, eventCount: number) => void
  onNativeSizeChange?: () => void
}

declare module 'nitro-ui-renderer' {
  interface ViewDefinitionMap {
    NitroNativeSlider: { view: NativeSlider; props: NativeSliderProps }
  }
}

const NativeSliderHost = registerView('NitroNativeSlider', () => new NativeSlider(), {
  ...viewPropsSetters,
  value: (view, value) => { view.value = value },
  defaultValue: (view, value) => { view.defaultValue = value },
  mostRecentEventCount: (view, count) => { view.mostRecentEventCount = count ?? 0 },
  minimumValue: (view, value) => { view.minimumValue = value ?? 0 },
  maximumValue: (view, value) => { view.maximumValue = value ?? 1 },
  step: (view, value) => { view.step = value ?? 0 },
  disabled: (view, disabled) => { view.disabled = disabled ?? false },
  tintColor: (view, color) => { view.tintColor = color === undefined ? undefined : processColor(color) },
  accessibilityLabel: (view, label) => { view.accessibilityLabel = label },
  onValueChange: (view, callback) => { view.onValueChange = callback },
  onSlidingStart: (view, callback) => { view.onSlidingStart = callback },
  onSlidingComplete: (view, callback) => { view.onSlidingComplete = callback },
  onNativeSizeChange: (view, callback) => { view.onNativeSizeChange = callback },
})

/** The platform slider: SwiftUI `Slider` on iOS, Material 3 on Android. It fills its width. */
export function Slider({ value, defaultValue, minimumValue = 0, onValueChange, onSlidingStart, onSlidingComplete, ...rest }: SliderProps) {
  const controlled = useControlled(value, onValueChange)
  const relayout = useRelayout()
  return (
    <NativeSliderHost
      {...rest}
      minimumValue={minimumValue}
      value={controlled.value}
      defaultValue={defaultValue ?? minimumValue}
      mostRecentEventCount={controlled.mostRecentEventCount}
      onValueChange={controlled.onNativeChange}
      onSlidingStart={onSlidingStart === undefined ? undefined : (next) => onSlidingStart(next)}
      onSlidingComplete={onSlidingComplete === undefined ? undefined : (next) => onSlidingComplete(next)}
      onNativeSizeChange={relayout}
    />
  )
}
