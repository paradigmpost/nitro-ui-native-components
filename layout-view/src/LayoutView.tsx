import { registerView, viewPropsSetters, type ViewProps } from 'nitro-ui-renderer'
import { useCallback, useLayoutEffect, useRef, type Ref } from 'react'
import { LayoutView as NativeLayoutView } from './fork/specs/ContainerView.nitro'
import { applyStyleProps, containerStylePropSetters } from './fork/StylePropSetters'

/** A view's frame in points, relative to its parent, as React Native's `LayoutRectangle`. */
export interface LayoutRectangle {
  x: number
  y: number
  width: number
  height: number
}

/** The event `onLayout` gets: React Native's `LayoutChangeEvent`, without its synthetic-event methods. */
export interface LayoutChangeEvent {
  nativeEvent: { layout: LayoutRectangle }
  target: NativeLayoutView | null
  currentTarget: NativeLayoutView | null
  timeStamp: number
  type: 'layout'
}

/** Props of {@link LayoutView}. */
export type LayoutViewProps = ViewProps & {
  /**
   * Called once the view is laid out, and again whenever its frame changes, as React Native's
   * `onLayout`. It runs after the layout pass, never during a render.
   */
  onLayout?: ((event: LayoutChangeEvent) => void) | undefined
  ref?: Ref<NativeLayoutView> | undefined
}

type FrameChange = (x: number, y: number, width: number, height: number) => void

declare module 'nitro-ui-renderer' {
  interface ViewDefinitionMap {
    LayoutView: { view: NativeLayoutView; props: ViewProps & { onFrameChange?: FrameChange | undefined } }
  }
}

/**
 * The host component: NitroUI's `View`, forked (components/View.ts registers it the same way), plus
 * `onFrameChange`, which the native view calls with each frame NitroUI's layout applies. Its type is
 * the string `'LayoutView'`. `@nitro-ui-native-components/layout-view/renderer` exports it as `View`.
 */
export const LayoutViewHost = registerView('LayoutView', () => new NativeLayoutView(), {
  ...viewPropsSetters,
  style: (view, style, previousStyle) => {
    applyStyleProps(view, style, previousStyle, containerStylePropSetters)
  },
  onFrameChange: (view, onFrameChange) => {
    view.onFrameChange = onFrameChange
  },
})

function assignRef<T>(ref: Ref<T> | undefined, value: T | null) {
  if (typeof ref === 'function') ref(value)
  else if (ref) ref.current = value
}

/**
 * A NitroUI view with React Native's `onLayout`. Its native view reports every frame NitroUI's
 * layout engine applies to it, including changes no React commit caused: a parent or sibling
 * resizing, the root rotating, a TextInput growing.
 *
 * It takes NitroUI's `View` props (`layout`, `style`, gestures, children) and draws what NitroUI's
 * `View` draws.
 */
export function LayoutView({ onLayout, ref, ...rest }: LayoutViewProps) {
  const node = useRef<NativeLayoutView | null>(null)
  const handler = useRef(onLayout)
  const last = useRef<LayoutRectangle | null>(null)

  const report = useCallback((x: number, y: number, width: number, height: number) => {
    const previous = last.current
    if (previous && previous.x === x && previous.y === y && previous.width === width && previous.height === height) {
      return
    }
    const layout = { x, y, width, height }
    last.current = layout
    handler.current?.({
      nativeEvent: { layout },
      target: node.current,
      currentTarget: node.current,
      timeStamp: Date.now(),
      type: 'layout',
    })
  }, [])

  const listening = onLayout !== undefined
  useLayoutEffect(() => {
    handler.current = onLayout
  })
  // A frame applied before onLayout was given doesn't come again until it changes, so read it now.
  // NitroUI solves layout before layout effects run, so the frame is current.
  useLayoutEffect(() => {
    if (!listening) {
      last.current = null
      return
    }
    const view = node.current
    if (!view) return
    const frame = view.getFrame()
    report(frame.x, frame.y, frame.width, frame.height)
  }, [listening, report])

  const setRef = useCallback(
    (view: NativeLayoutView | null) => {
      node.current = view
      assignRef(ref, view)
    },
    [ref],
  )

  return <LayoutViewHost {...rest} ref={setRef} onFrameChange={listening ? report : undefined} />
}
