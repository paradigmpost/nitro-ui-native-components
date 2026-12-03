import { processColor, registerView, viewPropsSetters, type ColorValue, type SharedViewProps } from 'nitro-ui-renderer'
import { useMenuRows, type MenuGroup } from '@nitro-native-controls/core'
import { useRelayout } from '@nitro-native-controls/core'
import { NativeMenu, type NativeMenuRow } from './specs/NativeMenu.nitro'

export type { MenuAction, MenuGroup, MenuSection, MenuSubmenu } from '@nitro-native-controls/core'

export type MenuVariant = 'filled' | 'tonal' | 'outlined' | 'elevated' | 'text'
export type MenuSize = 'small' | 'medium' | 'large'

/** Props of {@link Menu}. */
export interface MenuProps extends SharedViewProps {
  /** The button's label. */
  title: string
  /** The rows the menu lists. */
  group: MenuGroup
  /** Defaults to `'filled'`. */
  variant?: MenuVariant
  /** Defaults to `'medium'`. */
  size?: MenuSize
  disabled?: boolean
  /** An SF Symbol on the button. iOS only. */
  systemImage?: string
  /** A drawable name or an image URL on the button. Android only. */
  androidIcon?: string
  tintColor?: ColorValue
  /** Called with the picked row's `id`. */
  onSelect?: (id: string) => void
  onOpen?: () => void
  onClose?: () => void
  /** With one, the button runs it and a second segment opens the menu. */
  primaryAction?: () => void
  accessibilityLabel?: string
}

interface NativeMenuProps extends SharedViewProps {
  title: string
  variant?: string
  size?: string
  disabled?: boolean
  rows: NativeMenuRow[]
  tintColor?: ColorValue
  systemImage?: string
  androidIcon?: string
  hasPrimaryAction?: boolean
  accessibilityLabel?: string
  onSelect?: (id: string) => void
  onOpen?: () => void
  onClose?: () => void
  primaryAction?: () => void
  onNativeSizeChange?: () => void
}

declare module 'nitro-ui-renderer' {
  interface ViewDefinitionMap {
    NitroNativeMenu: { view: NativeMenu; props: NativeMenuProps }
  }
}

const NativeMenuHost = registerView('NitroNativeMenu', () => new NativeMenu(), {
  ...viewPropsSetters,
  title: (view, title) => { view.title = title ?? '' },
  variant: (view, variant) => { view.variant = variant ?? 'filled' },
  size: (view, size) => { view.size = size ?? 'medium' },
  disabled: (view, disabled) => { view.disabled = disabled ?? false },
  rows: (view, rows) => { view.rows = rows ?? [] },
  tintColor: (view, color) => { view.tintColor = color === undefined ? undefined : processColor(color) },
  systemImage: (view, name) => { view.systemImage = name },
  androidIcon: (view, name) => { view.androidIcon = name },
  hasPrimaryAction: (view, has) => { view.hasPrimaryAction = has ?? false },
  accessibilityLabel: (view, label) => { view.accessibilityLabel = label },
  onSelect: (view, callback) => { view.onSelect = callback },
  onOpen: (view, callback) => { view.onOpen = callback },
  onClose: (view, callback) => { view.onClose = callback },
  primaryAction: (view, callback) => { view.primaryAction = callback },
  onNativeSizeChange: (view, callback) => { view.onNativeSizeChange = callback },
})

/**
 * A button that opens a list of actions: SwiftUI `Menu` on iOS, a Material 3 button with a
 * `DropdownMenu` on Android. It has no value: `onSelect` reports the picked row's `id`.
 */
export function Menu({ group, primaryAction, ...rest }: MenuProps) {
  const rows = useMenuRows(group)
  const relayout = useRelayout()
  return (
    <NativeMenuHost
      {...rest}
      rows={rows}
      hasPrimaryAction={primaryAction !== undefined}
      primaryAction={primaryAction}
      onNativeSizeChange={relayout}
    />
  )
}
