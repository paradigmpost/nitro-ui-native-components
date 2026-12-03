import { Android, iOS } from 'nitro-core'
import type { View } from 'nitro-ui-renderer/hybrids'

export * from '#nitro/NativeContextMenu'

/** One row of a menu, flattened (the same struct as NativeMenu's, in this module): a child names its submenu or section in `parentId`. */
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
 * A view whose children open a menu on a long press: UIKit's context menu interaction on iOS, a
 * Material 3 `DropdownMenu` at the finger on Android. The `ContextMenu` component is the API; this
 * is its native view, and it lays its children out as any NitroUI view does.
 */
@iOS({ language: 'swift', implementation: { className: 'HybridNativeContextMenu' } })
@Android({ language: 'kotlin', implementation: { className: 'HybridNativeContextMenu' } })
export declare class NativeContextMenu extends View {
  public constructor()
  rows: NativeMenuRow[]
  /** A title above the rows. */
  title: string | undefined
  disabled: boolean
  /** The corner radius of the lifted preview on iOS; the view's own radius when `undefined`. */
  previewCornerRadius: number | undefined
  onSelect: ((id: string) => void) | undefined
  onOpen: (() => void) | undefined
  onClose: (() => void) | undefined
}
