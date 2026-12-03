import { Android, iOS } from 'nitro-core'
import type { View } from 'nitro-ui-renderer/hybrids'

export * from '#nitro/NativeMenu'

/** One row of a menu, flattened: a child names its submenu or section in `parentId`. */
export interface NativeMenuRow {
  id: string
  /** `action`, `submenu` or `section`. */
  kind: string
  title: string
  parentId: string | undefined
  disabled: boolean
  destructive: boolean
  /** An SF Symbol name. iOS only. */
  systemImage: string | undefined
  /** A drawable name or an image URL. Android only. */
  androidIcon: string | undefined
  subtitle: string | undefined
  /** `undefined` draws no check mark; `false` leaves room for one. */
  checked: boolean | undefined
}

/**
 * A button that opens a menu: SwiftUI `Menu` on iOS, a Material 3 button with a `DropdownMenu`
 * on Android. The `Menu` component is the API; this is its native view.
 */
@iOS({ language: 'swift', implementation: { className: 'HybridNativeMenu' } })
@Android({ language: 'kotlin', implementation: { className: 'HybridNativeMenu' } })
export declare class NativeMenu extends View {
  public constructor()
  title: string
  /** A button variant: `filled`, `tonal`, `outlined`, `text`, ... */
  variant: string
  /** A button size: `small`, `medium` or `large`. */
  size: string
  disabled: boolean
  rows: NativeMenuRow[]
  /** `0xRRGGBBAA` accent colour, or `undefined` for the platform default. */
  tintColor: number | undefined
  systemImage: string | undefined
  androidIcon: string | undefined
  /** With a primary action, the button runs it and a second segment opens the menu. */
  hasPrimaryAction: boolean
  accessibilityLabel: string | undefined
  onSelect: ((id: string) => void) | undefined
  onOpen: (() => void) | undefined
  onClose: (() => void) | undefined
  primaryAction: (() => void) | undefined
  /** See `NativeSwitch.onNativeSizeChange`. */
  onNativeSizeChange: (() => void) | undefined
}
