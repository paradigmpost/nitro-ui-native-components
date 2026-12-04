// `onLayout` on NitroUI, whose views have no layout events. Two paths, one per kind of view:
//
// - Native (the good path): a view that reports its own frames, such as
//   @nitro-ui-native-components/layout-view's `LayoutView`, whose Swift and Kotlin `setFrame`
//   call back each time NitroUI's layout engine applies a new frame. It sees every change,
//   including a parent or sibling resizing the view with no React commit reaching it.
// - Read (the fallback): any other NitroUI view. NitroUI solves layout synchronously before React
//   runs layout effects, so a layout effect reads a final frame. Each view reads its own after it
//   renders, and every commit and root resize queues one microtask that re-reads all of them, so
//   a view moved by a commit elsewhere reports it too. A change with neither (a TextInput growing
//   as the user types) is seen at the next commit.
//
// Both report through `useLayoutEvents`, which calls `onLayout` only for a frame it hasn't reported.
import { useCallback, useLayoutEffect, useRef } from 'react';
import { createSyntheticEvent } from './instance';
import type { HostInstance, LayoutChangeEvent, LayoutRectangle } from './types';

type Check = () => void;

const checks = new Set<Check>();
let scheduled = false;

function checkAll() {
  scheduled = false;
  for (const check of [...checks]) check();
}

/**
 * Re-reads the frame of every view on the read path, in a microtask. Views call it after each
 * commit; call it when the root resizes (NitroUI re-solves a resized root in a microtask queued
 * before this one).
 */
export function scheduleLayoutCheck(): void {
  if (scheduled || checks.size === 0) return;
  scheduled = true;
  queueMicrotask(checkAll);
}

/** The frame a NitroUI view has. */
interface Framed {
  getFrame?(): LayoutRectangle;
}

/**
 * Calls `onLayout` for a view's frames. With `native`, the view reports them itself: pass the
 * returned function as its frame callback (`LayoutView`'s `onLayout`). Otherwise the frame is read
 * from `view` after each render and each layout check. `target` is the event's target.
 */
export function useLayoutEvents(
  view: { readonly current: Framed | null },
  onLayout: ((event: LayoutChangeEvent) => void) | undefined,
  target: () => unknown,
  native: boolean
): (event: { nativeEvent: { layout: LayoutRectangle } }) => void {
  const state = useRef<{ onLayout: typeof onLayout; target: typeof target; last: LayoutRectangle | null }>({
    onLayout,
    target,
    last: null,
  });
  // Set during render, as useLatest does: a child LayoutView reports its first frame from its own
  // layout effect, which runs before this component's. Frames reported are forgotten when
  // onLayout goes away, so a new one gets the current frame.
  state.current.onLayout = onLayout;
  state.current.target = target;
  if (!onLayout) state.current.last = null;

  const report = useCallback((frame: LayoutRectangle) => {
    const { onLayout, target, last } = state.current;
    if (!onLayout) return;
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
    state.current.last = layout;
    onLayout(createSyntheticEvent('layout', { layout }, target() as HostInstance | null));
  }, []);
  const read = useCallback(() => {
    const frame = view.current?.getFrame?.();
    if (frame) report(frame);
  }, [view, report]);

  const reads = !native && onLayout !== undefined;
  // No dependency list: a frame can change on any commit that reaches this component. Every
  // view's commit, read or not, schedules a check of the reading views, so one moved by a commit
  // elsewhere reports it.
  useLayoutEffect(() => {
    if (reads) read();
    scheduleLayoutCheck();
  });
  useLayoutEffect(() => {
    if (!reads) return;
    checks.add(read);
    return () => {
      checks.delete(read);
    };
  }, [reads, read]);
  return useCallback((event) => report(event.nativeEvent.layout), [report]);
}
