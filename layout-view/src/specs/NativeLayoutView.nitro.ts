import { Android, iOS } from 'nitro-core'
import type { View } from 'nitro-ui-renderer/hybrids'

export * from '#nitro/NativeLayoutView'

/**
 * A plain NitroUI view that reports its frame. NitroUI's layout engine calls `setFrame` only when a
 * view's frame or insets change, after every layout pass (a React commit, a root resize, a
 * TextInput growing), so `onFrameChange` follows every change, including ones with no commit.
 * The `LayoutView` component is the API; this is its native view.
 */
@iOS({ language: 'swift', implementation: { className: 'HybridNativeLayoutView' } })
@Android({ language: 'kotlin', implementation: { className: 'HybridNativeLayoutView' } })
export declare class NativeLayoutView extends View {
  public constructor()
  /** Called after each frame NitroUI applies, in points, relative to the parent. */
  onFrameChange: ((x: number, y: number, width: number, height: number) => void) | undefined
}
