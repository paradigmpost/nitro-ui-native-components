import { Platform } from 'nitro-ui-core'
import { NativeMaterialTheme } from './specs/NativeMaterialTheme.nitro'

/**
 * The Material 3 theme Android controls are drawn with, as in react-native-nitro-ui:
 *
 * - `'expressive'` (the default): Material 3 Expressive, with its spring-based motion.
 * - `'baseline'`: the baseline Material 3 theme, with its standard motion.
 *
 * Both use the same colours: the device's dynamic colours on Android 12+, the default Material 3
 * scheme before that, light or dark with the system.
 */
export type MaterialTheme = 'expressive' | 'baseline'

let native: NativeMaterialTheme | undefined

function materialTheme(): NativeMaterialTheme | undefined {
  if (Platform.OS !== 'android') return undefined
  native ??= new NativeMaterialTheme()
  return native
}

/**
 * Chooses the Material 3 theme every Android control is drawn with. The default is
 * `'expressive'`; pass `'baseline'` for the baseline Material 3 theme.
 *
 * Call it once at startup, before the first screen renders. The choice applies to the whole app:
 * there is no per-control prop. A later call also updates the controls already on screen, and they
 * keep their state. Does nothing on iOS, which has no Material theme.
 */
export function setMaterialTheme(theme: MaterialTheme): void {
  if (theme !== 'expressive' && theme !== 'baseline') {
    throw new Error(`setMaterialTheme: expected 'expressive' or 'baseline', got ${JSON.stringify(theme)}`)
  }
  const target = materialTheme()
  if (target !== undefined) target.expressive = theme === 'expressive'
}

/**
 * Test-only: the setting, how many theme roots composed under each motion scheme, and the colour
 * scheme of the theme root that composed last, or `''` on iOS.
 */
export function materialThemeReport(): string {
  return materialTheme()?.composedReport() ?? ''
}
