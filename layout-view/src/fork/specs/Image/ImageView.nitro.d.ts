// Stand-in for NitroUI's specs/Image/ImageView.nitro, which isn't public. The copied
// StylePropSetters' image setters (unused here) need only this much of it. A .d.ts, so nitrogen
// doesn't take it for a spec.
import type { View } from 'nitro-ui-renderer/hybrids'

export type DropShadowOptions = {
  offsetX: number
  offsetY: number
  standardDeviation: number
  color: number
}

export interface ImageView extends View {
  setDropShadows(shadows: DropShadowOptions[]): void
  setTintColor(color?: number): void
}
