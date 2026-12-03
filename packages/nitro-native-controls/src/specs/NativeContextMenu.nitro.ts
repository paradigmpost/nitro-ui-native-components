import { Android, iOS } from 'nitro-core'
import type { View } from 'nitro-ui-renderer/hybrids'
import type { NativeMenuRow } from './NativeMenu.nitro'

export * from '#nitro/NativeContextMenu'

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
