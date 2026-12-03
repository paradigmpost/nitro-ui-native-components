// How a view's interaction props become NitroUI's: `pointerEvents` as `isUserInteractionEnabled`,
// and a component's own recognizers merged with the ones it was given.
import { useMemo } from 'react';
import { warnOnce } from './dev';
import type { NitroGestureRecognizers } from './types';

type PointerEvents = 'auto' | 'none' | 'box-none' | 'box-only' | undefined;

export function resolveInteraction(
  explicit: boolean | undefined,
  pointerEvents: PointerEvents
): boolean | undefined {
  if (explicit !== undefined) return explicit;
  if (pointerEvents === 'none') return false;
  if (pointerEvents === 'box-none' || pointerEvents === 'box-only') {
    warnOnce(
      `pointerEvents:${pointerEvents}`,
      `pointerEvents="${pointerEvents}" is not supported on NitroUI and behaves like "auto".`
    );
  }
  return undefined;
}

export function useMergedRecognizers(
  given: NitroGestureRecognizers | undefined,
  ...own: (NitroGestureRecognizers[number] | undefined)[]
): NitroGestureRecognizers | undefined {
  return useMemo(() => {
    const list = [...(given ?? []), ...own.filter((r) => r !== undefined)];
    return list.length > 0 ? list : undefined;
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [given, ...own]);
}
