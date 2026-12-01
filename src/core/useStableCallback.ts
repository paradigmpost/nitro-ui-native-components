import { useInsertionEffect, useMemo, useRef } from 'react';

type AnyFunction = (...args: any[]) => unknown;

/**
 * A callback prop as Nitro takes it: the function itself, which Nitro sends to
 * native by identity.
 */
export type NitroCallbackProp<Fn> = Fn;

/**
 * A callback prop whose identity never changes. Nitro diffs props by identity,
 * so an inline function in JSX would re-send and re-apply the prop on every
 * render.
 *
 * It is a function even without a handler, and then does nothing. An optional
 * Nitro prop takes `undefined` but not `null`, and React Native sends `null` for
 * a prop that disappears, so the prop is never left out.
 *
 * Native never re-invokes a callback prop that is already installed, which is
 * why `hybridRef` fires once, at mount.
 */
export function useStableCallback<Fn extends AnyFunction>(
  fn: Fn | undefined | null
): NitroCallbackProp<Fn> {
  const ref = useRef<Fn | undefined | null>(fn);
  // Written in an insertion effect, not during render: it is concurrent-safe
  // and runs before any layout effect can call the handler.
  useInsertionEffect(() => {
    ref.current = fn;
  });
  return useMemo(
    () =>
      ((...args: Parameters<Fn>) =>
        ref.current?.(...(args as any))) as unknown as Fn,
    []
  );
}
