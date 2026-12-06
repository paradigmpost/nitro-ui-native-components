import { Android, iOS } from 'nitro-core'
import type { Point } from './Gestures/PanGestureRecognizer.nitro'
import type { View } from './View.nitro'

export * from '#nitro/LayoutView'

/** Color stops and direction for a container's linear gradient background. */
export type LinearGradientOptions = {
  /** At least two colors as unsigned 32-bit 0xRRGGBBAA sRGB numbers. */
  colors: number[]
  /** Nondecreasing positions from zero to one, one per color. Defaults to even spacing. */
  locations?: number[]
  /** Start in normalized view coordinates. Defaults to top center (0.5, 0). */
  start?: Point
  /** End in normalized view coordinates. Defaults to bottom center (0.5, 1). */
  end?: Point
}

/** Resolved box shadow in logical units, with a packed 0xRRGGBBAA color. */
export type BoxShadowOptions = {
  offsetX: number
  offsetY: number
  blurRadius: number
  spreadDistance: number
  color: number
  inset: boolean
}

/** The native container created by {@linkcode Application.createView}. */
@Android({ language: 'kotlin', implementation: { className: 'HybridView' } })
@iOS({ language: 'swift', implementation: { className: 'HybridContainerView' } })
export declare class LayoutView extends View {
  public constructor()

  /** LayoutView: called with each frame NitroUI's layout applies, relative to the parent. */
  onFrameChange: ((x: number, y: number, width: number, height: number) => void) | undefined

  /**
   * Replaces the background with a linear gradient behind the children and border.
   * Use {@linkcode View.setBackgroundColor} to replace or remove it.
   * @throws If the colors, locations, or endpoints are invalid.
   */
  setBackgroundGradient(gradient: LinearGradientOptions): void

  /**
   * Replaces all box shadows. The first is frontmost. Pass an empty array to clear.
   * Set `renderEffectOnAndroid` to use the previous Android outset renderer for this view.
   */
  setBoxShadows(shadows: BoxShadowOptions[], renderEffectOnAndroid?: boolean): void
}

export type { LayoutView as ContainerView }
