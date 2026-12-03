// hitSlop for Pressable. NitroUI has no hit-area extension, so the pressable is wrapped in a view
// padded by the slop, with equal negative margins: layout is unchanged, and the wrapper, which
// carries the recognizer, is larger than what is drawn.
import { warnOnce } from './dev';
import type { Insets, NitroLayoutProps } from './types';

type Edge = 'top' | 'right' | 'bottom' | 'left';
type Slop = Record<Edge, number>;

export function normalizeHitSlop(hitSlop: Insets | number | null | undefined): Slop | undefined {
  if (hitSlop == null) return undefined;
  const slop =
    typeof hitSlop === 'number'
      ? { top: hitSlop, right: hitSlop, bottom: hitSlop, left: hitSlop }
      : { top: hitSlop.top ?? 0, right: hitSlop.right ?? 0, bottom: hitSlop.bottom ?? 0, left: hitSlop.left ?? 0 };
  return slop.top || slop.right || slop.bottom || slop.left ? slop : undefined;
}

// Layout keys that place a view in its parent. They move to the wrapper, so it sits where the pressable did.
const OUTER_KEYS = new Set(['position', 'top', 'right', 'bottom', 'left', 'flex', 'flexGrow', 'flexShrink', 'alignSelf']);
const MARGIN_KEYS = new Set([
  'margin',
  'marginTop',
  'marginRight',
  'marginBottom',
  'marginLeft',
  'marginHorizontal',
  'marginVertical',
]);
const EDGES: readonly Edge[] = ['top', 'right', 'bottom', 'left'];
const SPECIFIC_MARGIN = { top: 'marginTop', right: 'marginRight', bottom: 'marginBottom', left: 'marginLeft' } as const;
const AXIS_MARGIN = { top: 'marginVertical', right: 'marginHorizontal', bottom: 'marginVertical', left: 'marginHorizontal' } as const;
const PADDING = { top: 'paddingTop', right: 'paddingRight', bottom: 'paddingBottom', left: 'paddingLeft' } as const;

/** Splits a pressable's layout into the slop wrapper's and the visible view's. */
export function splitForHitSlop(
  layout: NitroLayoutProps | undefined,
  slop: Slop
): { outer: NitroLayoutProps; inner: NitroLayoutProps } {
  const flat = (layout ?? {}) as Record<string, unknown>;
  const outer: Record<string, unknown> = {};
  const inner: Record<string, unknown> = {};
  for (const key in flat) {
    if (OUTER_KEYS.has(key)) outer[key] = flat[key];
    else if (!MARGIN_KEYS.has(key)) inner[key] = flat[key];
  }
  for (const edge of EDGES) {
    const margin = flat[SPECIFIC_MARGIN[edge]] ?? flat[AXIS_MARGIN[edge]] ?? flat.margin ?? 0;
    if (typeof margin === 'number') {
      outer[SPECIFIC_MARGIN[edge]] = margin - slop[edge];
      outer[PADDING[edge]] = slop[edge];
    } else {
      // An 'auto' or percentage margin can't be offset; keep it and give up the slop on that edge.
      warnOnce(`hitSlop:margin:${String(margin)}`, `hitSlop is ignored on edges with a ${String(margin)} margin.`);
      outer[SPECIFIC_MARGIN[edge]] = margin;
    }
  }
  const percentSize = ['width', 'height'].some((key) => typeof inner[key] === 'string');
  if (percentSize) {
    warnOnce('hitSlop:percent', 'With hitSlop, a percentage width or height is relative to the slop wrapper.');
  }
  return { outer: outer as NitroLayoutProps, inner: inner as NitroLayoutProps };
}
