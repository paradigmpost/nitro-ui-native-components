// The press state machine and the arbitration between nested recognizers, kept free of React so
// it can be tested without a renderer (scripts/press-test.mjs). See press.tsx for the why.
import { GestureRecognizerState, type LongPressGestureRecognizer, type TapGestureRecognizer } from 'nitro-ui-renderer';
import { createPressEvent } from './instance';
import type { GestureResponderEvent, HostInstance, NitroView } from './types';

const DEFAULT_LONG_PRESS_DELAY = 500;
const TAP_PRESSED_MS = 100;

export interface PressHandlers {
  onPressIn?: ((event: GestureResponderEvent) => void) | null;
  onPressOut?: ((event: GestureResponderEvent) => void) | null;
  onPress?: ((event: GestureResponderEvent) => void) | null;
  onLongPress?: ((event: GestureResponderEvent) => void) | null;
  delayLongPress?: number | null;
}

// ---------------------------------------------------------------------------
// Arbitration. Recognizers that begin before the group resolves belong to the same touch. The
// group resolves on the next macrotask, after every native callback for the touch-down has run
// (a microtask could run between two of them).

interface Candidate {
  depth: number;
  won(): void;
  lost(): void;
}

let group: Candidate[] = [];
let timer: ReturnType<typeof setTimeout> | undefined;

function resolveGroup() {
  if (timer !== undefined) clearTimeout(timer);
  timer = undefined;
  const candidates = group;
  group = [];
  let winner: Candidate | undefined;
  for (const candidate of candidates) {
    if (!winner || candidate.depth > winner.depth) winner = candidate;
  }
  for (const candidate of candidates) {
    if (candidate === winner) candidate.won();
    else candidate.lost();
  }
}

function join(candidate: Candidate) {
  group.push(candidate);
  timer ??= setTimeout(resolveGroup, 0);
}

/** Resolves a pending group now, so a press that ends before it resolved still has an outcome. */
function settle() {
  if (timer !== undefined) resolveGroup();
}

export interface PressSessionOptions {
  getDepth(): number;
  getHandlers(): PressHandlers;
  getInstance(): HostInstance | null;
  setPressed(pressed: boolean): void;
}

/**
 * Drives press handlers from a recognizer's state changes. Returns a function that detaches it.
 * With `tap`, the long press is expected to begin only after a hold (see press.tsx): a touch released
 * before that is a tap, which runs the whole press (press-in, press-out, press) at once.
 */
export function attachPress(
  recognizer: LongPressGestureRecognizer,
  options: PressSessionOptions,
  tap?: TapGestureRecognizer
): () => void {
  const { getDepth, getHandlers, getInstance, setPressed } = options;
  let longPressTimer: ReturnType<typeof setTimeout> | undefined;
  // 'pending' until the touch's group resolves, then 'won' or 'lost'.
  let status: 'idle' | 'pending' | 'won' | 'lost' = 'idle';
  let longPressed = false;
  let view: NitroView | undefined;
  const event = (type: string) => createPressEvent(type, view!, getInstance());
  const clearTimer = () => {
    if (longPressTimer !== undefined) clearTimeout(longPressTimer);
    longPressTimer = undefined;
  };

  if (tap) {
    tap.onTap = (_r: TapGestureRecognizer, attachedTo: NitroView) => {
      // A tap only comes when the long press never began, so no session is open
      view = attachedTo;
      join({
        depth: getDepth(),
        won() {
          const h = getHandlers();
          setPressed(true);
          h.onPressIn?.(event('pressIn'));
          h.onPressOut?.(event('pressOut'));
          h.onPress?.(event('press'));
          // Long enough for the pressed style to show
          setTimeout(() => setPressed(false), TAP_PRESSED_MS);
        },
        lost() {},
      });
    };
  }

  recognizer.onLongPress = (r: LongPressGestureRecognizer, attachedTo: NitroView) => {
    view = attachedTo;
    switch (r.state) {
      case GestureRecognizerState.Began: {
        status = 'pending';
        longPressed = false;
        join({
          depth: getDepth(),
          won() {
            if (status !== 'pending') return;
            status = 'won';
            const h = getHandlers();
            setPressed(true);
            h.onPressIn?.(event('pressIn'));
            if (h.onLongPress) {
              longPressTimer = setTimeout(() => {
                longPressTimer = undefined;
                if (status !== 'won') return;
                longPressed = true;
                getHandlers().onLongPress?.(event('longPress'));
              }, h.delayLongPress ?? DEFAULT_LONG_PRESS_DELAY);
            }
          },
          lost() {
            if (status === 'pending') status = 'lost';
          },
        });
        break;
      }
      case GestureRecognizerState.Ended:
      case GestureRecognizerState.Cancelled:
      case GestureRecognizerState.Failed: {
        settle();
        clearTimer();
        const wasWon = status === 'won';
        status = 'idle';
        if (!wasWon) break;
        const h = getHandlers();
        setPressed(false);
        h.onPressOut?.(event('pressOut'));
        if (r.state === GestureRecognizerState.Ended && !longPressed) h.onPress?.(event('press'));
        break;
      }
    }
  };
  return () => {
    clearTimer();
    status = 'idle';
    recognizer.onLongPress = undefined;
    if (tap) tap.onTap = undefined;
  };
}
