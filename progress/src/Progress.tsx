import { processColor, registerView, viewPropsSetters, type ColorValue, type SharedViewProps } from 'nitro-ui-renderer'
import { useRelayout } from './core/useRelayout'
import { ProgressIndicatorView } from './specs/ProgressIndicatorView.nitro'

export type ProgressVariant = 'linear' | 'circular' | 'loading'
export type ProgressAppearance = 'flat' | 'wavy'

/** Props of {@link Progress}. */
export interface ProgressProps extends SharedViewProps {
  /** `'linear'` (the default) fills the width; `'circular'` and `'loading'` size themselves. */
  variant?: ProgressVariant
  /** `'wavy'` draws Material 3 Expressive's wavy indicator on Android. Defaults to `'flat'`. */
  appearance?: ProgressAppearance
  /** Android's contained loading indicator. */
  contained?: boolean
  /** Progress from 0 to 1. Leave it out, or pass `null`, for an indeterminate indicator. */
  value?: number | null
  tintColor?: ColorValue
  trackColor?: ColorValue
  accessibilityLabel?: string
}

interface NativeProgressProps extends SharedViewProps {
  variant?: string
  appearance?: string
  contained?: boolean
  value?: number
  tintColor?: ColorValue
  trackColor?: ColorValue
  accessibilityLabel?: string
  onNativeSizeChange?: () => void
}

declare module 'nitro-ui-renderer' {
  interface ViewDefinitionMap {
    NitroProgressIndicatorView: { view: ProgressIndicatorView; props: NativeProgressProps }
  }
}

const NativeProgressHost = registerView('NitroProgressIndicatorView', () => new ProgressIndicatorView(), {
  ...viewPropsSetters,
  variant: (view, variant) => { view.variant = variant ?? 'linear' },
  appearance: (view, appearance) => { view.appearance = appearance ?? 'flat' },
  contained: (view, contained) => { view.contained = contained ?? false },
  value: (view, value) => { view.value = value },
  tintColor: (view, color) => { view.tintColor = color === undefined ? undefined : processColor(color) },
  trackColor: (view, color) => { view.trackColor = color === undefined ? undefined : processColor(color) },
  accessibilityLabel: (view, label) => { view.accessibilityLabel = label },
  onNativeSizeChange: (view, onNativeSizeChange) => { view.onNativeSizeChange = onNativeSizeChange },
})

/** The platform progress indicator: SwiftUI `ProgressView` on iOS, Material 3 on Android. */
export function Progress({ value, ...rest }: ProgressProps) {
  const relayout = useRelayout()
  return <NativeProgressHost {...rest} value={value ?? undefined} onNativeSizeChange={relayout} />
}
