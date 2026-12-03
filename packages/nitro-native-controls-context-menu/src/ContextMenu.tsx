import type { ReactNode } from 'react'
import { registerView, viewPropsSetters, type SharedViewProps } from 'nitro-ui-renderer'
import { useMenuRows, type MenuGroup } from '@nitro-native-controls/core'
import { NativeContextMenu } from './specs/NativeContextMenu.nitro'
import type { NativeMenuRow } from './specs/NativeContextMenu.nitro'

/** Props of {@link ContextMenu}. */
export interface ContextMenuProps extends SharedViewProps {
  /** The rows the menu lists. */
  group: MenuGroup
  /** A title above the rows. */
  title?: string
  disabled?: boolean
  /** The corner radius of the lifted preview on iOS; defaults to the view's own. */
  previewCornerRadius?: number
  /** Called with the picked row's `id`. */
  onSelect?: (id: string) => void
  onOpen?: () => void
  onClose?: () => void
  children?: ReactNode
}

interface NativeContextMenuProps extends SharedViewProps {
  rows: NativeMenuRow[]
  title?: string
  disabled?: boolean
  previewCornerRadius?: number
  onSelect?: (id: string) => void
  onOpen?: () => void
  onClose?: () => void
  children?: ReactNode
}

declare module 'nitro-ui-renderer' {
  interface ViewDefinitionMap {
    NitroNativeContextMenu: { view: NativeContextMenu; props: NativeContextMenuProps }
  }
}

const NativeContextMenuHost = registerView('NitroNativeContextMenu', () => new NativeContextMenu(), {
  ...viewPropsSetters,
  rows: (view, rows) => { view.rows = rows ?? [] },
  title: (view, title) => { view.title = title === '' ? undefined : title },
  disabled: (view, disabled) => { view.disabled = disabled ?? false },
  previewCornerRadius: (view, radius) => { view.previewCornerRadius = radius },
  onSelect: (view, callback) => { view.onSelect = callback },
  onOpen: (view, callback) => { view.onOpen = callback },
  onClose: (view, callback) => { view.onClose = callback },
})

/**
 * Wraps its children; a long press on them opens a menu: UIKit's context menu on iOS, a Material 3
 * menu at the finger on Android. A press the menu takes over is cancelled for the children.
 */
export function ContextMenu({ group, children, ...rest }: ContextMenuProps) {
  const rows = useMenuRows(group)
  return (
    <NativeContextMenuHost {...rest} rows={rows}>
      {children}
    </NativeContextMenuHost>
  )
}
