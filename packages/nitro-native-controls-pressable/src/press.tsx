// Press handling for Pressable, Text's onPress and views that claim touches.
//
// React Native gives a touch to the deepest component that wants it (the responder system), so a
// menu item inside menu content inside a full-screen overlay is the only one to see the press.
// On NitroUI each of these is a native recognizer, and nested recognizers can all begin for the
// same touch. This module restores React Native's rule in JS: recognizers that begin for the same
// touch are resolved together, and only the deepest one acts.
import { Platform } from 'nitro-ui-core';
import { LongPressGestureRecognizer, TapGestureRecognizer } from 'nitro-ui-renderer';
import {
  createContext,
  useContext,
  useLayoutEffect,
  useMemo,
  useState,
  type ReactNode,
  type RefObject,
} from 'react';
import { attachPress, type PressHandlers } from './pressSession';
import type { HostInstance } from './types';

// ---------------------------------------------------------------------------
// Depth: how many press-handling components enclose this one, in React's tree. Portaled content
// is re-rendered at its PortalHost, but everything a single touch can reach inside it (overlay,
// content, item) is nested the same way, so the order between them is kept.

const PressDepth = createContext(0);

export function usePressDepth(): number {
  return useContext(PressDepth) + 1;
}

export function PressScope({ depth, children }: { depth: number; children?: ReactNode }) {
  return <PressDepth.Provider value={depth}>{children}</PressDepth.Provider>;
}

// ---------------------------------------------------------------------------

export type { PressHandlers };

/**
 * A long-press recognizer that reports every state change: `Began` is press-in, `Ended` is release,
 * and `Cancelled`/`Failed` mean the touch moved too far or a scroll view took it. A press is
 * press-in, then press-out and press on release (no press if a long press fired). With no handlers,
 * it only claims touches from shallower recognizers.
 *
 * On Android the long press begins at touch-down (minimum duration 0): a scrolling parent
 * intercepts the touch and cancels it. On iOS a recognizer that has begun makes the enclosing scroll
 * view's pan fail, so a touch that starts on a pressable could never scroll. There the long press
 * waits PRESS_IN_DELAY (React Native's ScrollView delays press-in by the same 130ms), so a touch that
 * moves first scrolls instead, and a tap recognizer takes touches released before then.
 *
 * Returns undefined recognizers while `enabled` is false, so nothing is attached.
 */
const PRESS_IN_DELAY = 0.13;

export function usePressRecognizer({
  enabled,
  disabled,
  depth,
  handlers,
  instance,
}: {
  enabled: boolean;
  disabled: boolean;
  depth: number;
  handlers: RefObject<PressHandlers>;
  instance: RefObject<HostInstance | null>;
}): { recognizer: LongPressGestureRecognizer | undefined; tap: TapGestureRecognizer | undefined; pressed: boolean } {
  const [pressed, setPressed] = useState(false);
  // Created only while enabled: most Views never claim touches and shouldn't allocate one.
  const recognizer = useMemo(() => {
    if (!enabled) return undefined;
    const longPress = new LongPressGestureRecognizer();
    longPress.minimumPressDuration = Platform.OS === 'ios' ? PRESS_IN_DELAY : 0;
    return longPress;
  }, [enabled]);
  const tap = useMemo(() => (enabled && Platform.OS === 'ios' ? new TapGestureRecognizer() : undefined), [enabled]);
  const depthRef = useLatestValue(depth);

  // Attach in a layout effect and detach on cleanup, so the native recognizer never holds a
  // closure from an unmounted component.
  useLayoutEffect(() => {
    if (!recognizer) return;
    const detach = attachPress(
      recognizer,
      {
        getDepth: () => depthRef.current,
        getHandlers: () => handlers.current,
        getInstance: () => instance.current,
        setPressed,
      },
      tap
    );
    return () => {
      detach();
      setPressed(false);
    };
  }, [recognizer, tap, handlers, instance, depthRef]);

  useLayoutEffect(() => {
    if (!recognizer) return;
    recognizer.isEnabled = !disabled;
    if (tap) tap.isEnabled = !disabled;
    if (disabled) setPressed(false);
  }, [recognizer, tap, disabled]);

  return { recognizer, tap, pressed };
}

function useLatestValue<T>(value: T): RefObject<T> {
  const [ref] = useState(() => ({ current: value }));
  ref.current = value;
  return ref;
}
