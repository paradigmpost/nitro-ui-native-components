import { useImperativeHandle, useLayoutEffect, useMemo, useRef, type Ref, type RefObject } from 'react';
import type {
  GestureResponderEvent,
  HostInstance,
  LayoutChangeEvent,
  LayoutRectangle,
  NativeSyntheticEvent,
  NativeTouchEvent,
  NitroView,
} from './types';

/** Keeps the latest value in a ref, so long-lived native callbacks don't capture stale props. */
export function useLatest<T>(value: T): RefObject<T> {
  const ref = useRef(value);
  ref.current = value;
  return ref;
}

export function createSyntheticEvent<T>(
  type: string,
  nativeEvent: T,
  target: HostInstance | null
): NativeSyntheticEvent<T> {
  let defaultPrevented = false;
  let propagationStopped = false;
  return {
    nativeEvent,
    currentTarget: target,
    target,
    timeStamp: Date.now(),
    type,
    bubbles: false,
    cancelable: false,
    get defaultPrevented() {
      return defaultPrevented;
    },
    isTrusted: true,
    eventPhase: 2,
    preventDefault() {
      defaultPrevented = true;
    },
    stopPropagation() {
      propagationStopped = true;
    },
    isDefaultPrevented: () => defaultPrevented,
    isPropagationStopped: () => propagationStopped,
    persist() {},
  };
}

/**
 * A press event for a view. NitroUI's recognizers don't expose the touch point, so the view's
 * centre stands in for it.
 */
export function createPressEvent(
  type: string,
  view: NitroView,
  target: HostInstance | null
): GestureResponderEvent {
  const frame = view.getFrameInWindow();
  const touch: NativeTouchEvent = {
    pageX: frame.x + frame.width / 2,
    pageY: frame.y + frame.height / 2,
    locationX: frame.width / 2,
    locationY: frame.height / 2,
    timestamp: Date.now(),
    identifier: '0',
    target: '0',
    touches: [],
    changedTouches: [],
  };
  touch.changedTouches.push(touch);
  return createSyntheticEvent(type, touch, target);
}

function createHostInstance(nativeRef: RefObject<NitroView | null>): HostInstance {
  return {
    measure(callback) {
      const view = nativeRef.current;
      if (!view) return;
      const frame = view.getFrame();
      const window = view.getFrameInWindow();
      callback(frame.x, frame.y, frame.width, frame.height, window.x, window.y);
    },
    measureInWindow(callback) {
      const view = nativeRef.current;
      if (!view) return;
      const window = view.getFrameInWindow();
      callback(window.x, window.y, window.width, window.height);
    },
    focus() {},
    blur() {},
    get nativeView() {
      return nativeRef.current;
    },
  };
}

interface HostBehaviour {
  ref: Ref<HostInstance> | undefined;
  onLayout: ((event: LayoutChangeEvent) => void) | undefined;
  hidden: boolean;
}

/**
 * Wires a NitroUI view to the React Native behaviour every host component shares:
 * - a ref exposing `measure()` and `measureInWindow()`;
 * - `onLayout`, called from a layout effect. NitroUI solves layout synchronously before React's
 *   layout effects run, so the frame read here is final for this commit;
 * - `display: 'none'`, through `setHidden()`.
 *
 * Returns the ref to put on the NitroUI view, and the instance handed to event handlers.
 */
export function useHostInstance({ ref, onLayout, hidden }: HostBehaviour) {
  const nativeRef = useRef<NitroView | null>(null);
  const instance = useMemo(() => createHostInstance(nativeRef), []);
  useImperativeHandle(ref, () => instance, [instance]);

  const onLayoutRef = useLatest(onLayout);
  const lastLayout = useRef<LayoutRectangle | null>(null);
  // No dependency list: a frame can change on any commit that reaches this component.
  // A parent resizing without re-rendering this component is missed; see the README.
  useLayoutEffect(() => {
    const view = nativeRef.current;
    if (!view || !onLayoutRef.current) return;
    const frame = view.getFrame();
    const last = lastLayout.current;
    if (
      last &&
      last.x === frame.x &&
      last.y === frame.y &&
      last.width === frame.width &&
      last.height === frame.height
    ) {
      return;
    }
    const layout = { x: frame.x, y: frame.y, width: frame.width, height: frame.height };
    lastLayout.current = layout;
    onLayoutRef.current(createSyntheticEvent('layout', { layout }, instance));
  });

  const wasHidden = useRef(false);
  useLayoutEffect(() => {
    if (hidden === wasHidden.current) return;
    wasHidden.current = hidden;
    nativeRef.current?.setHidden(hidden);
  }, [hidden]);

  return { nativeRef, instance };
}
