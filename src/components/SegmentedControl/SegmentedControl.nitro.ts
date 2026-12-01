import { Android, Apple, type HybridView } from 'react-native-nitro-modules';

/** @internal In platform units (iOS points, Android dp). */
export interface NitroUiSegmentedControlSize {
  width: number;
  height: number;
}

/**
 * @internal Exported for this repo's apps and tests; not semver surface.
 *
 * No prop is optional: Fabric sends `null` for a removed prop, which crashes
 * an optional one (nitro#1184). Callbacks are the exception: Nitro only
 * accepts a callback prop typed as a function, never `fn | null`.
 */
@Apple({
  language: 'swift',
  implementation: { className: 'HybridNitroUiSegmentedControl' },
})
@Android({
  language: 'kotlin',
  implementation: { className: 'HybridNitroUiSegmentedControl' },
})
export declare class NitroUiSegmentedControl extends HybridView {
  options: string[];
  /**
   * Index into `options`, or `null` while uncontrolled. Clamped in
   * `afterUpdate()`, because props in one batch arrive in no fixed order.
   */
  selectedIndex: number | null;
  defaultSelectedIndex: number;
  /** Native ignores a `selectedIndex` sent with a count behind its own. */
  mostRecentEventCount: number;
  disabled: boolean;
  /**
   * A `processColor` ARGB int, or `null` for the platform default. Android
   * only: a segmented SwiftUI `Picker` ignores `.tint()`.
   */
  tintColor: number | null;
  testID: string | null;
  accessibilityLabel: string | null;
  nuiPerfId: number | null;
  /**
   * Not called for a tap on the selected segment: Android suppresses it to
   * match SwiftUI's `Picker`.
   */
  onValueChange?: (index: number, eventCount: number) => void;
  /**
   * The size-affecting props of this instance, serialised by the JS wrapper: `""`
   * for a Switch, `"bordered|large|Save"` for a Button. Instances with the same
   * component and key share one cached size, so the key must cover exactly the
   * props that change the size. It never repeats the component name or anything
   * the environment decides (text size, density), which native tracks itself.
   *
   * Never optional (nitro#1184): `""` is a real configuration, not "unset".
   */
  nuiSizingKey: string;
  /**
   * Stable id of this mounted instance, from `useSizingId()`. Native reports its
   * measured size against it. It must come from that hook: the engine is
   * process-global and keyed by this number alone, so a per-component counter
   * would collide.
   *
   * `0` means sizing is off for this view, which is what a recycled or
   * not-yet-mounted native view holds.
   */
  nuiSizingId: number;
  /** Reads a cached size; safe to call from the JS thread. */
  measureContent(): NitroUiSegmentedControlSize;

  /**
   * @internal Test-only: looks for `color` (a `processColor` ARGB int) among
   * the pixels drawn. Returns at once; poll `nuiTestPixelReport`.
   */
  nuiTestPixelProbe(color: number): void;

  /**
   * @internal Test-only: the last probe's answer, as `n=<count> size=<w>x<h>
   * want=#RRGGBB hits=<n> mean=#RRGGBB closest=#RRGGBB`, where `n` counts the
   * probes answered. Empty before the first probe; `no pixels` / `no image`
   * when nothing was drawn. The control is composited over mid grey first,
   * because the iOS 26 selection fill is translucent.
   */
  nuiTestPixelReport(): string;

  /**
   * @internal Test-only: the segment actually drawn, as `displayed=<index>`,
   * or `displayed=none` before the control has drawn.
   */
  nuiTestDisplayedIndex(): string;
}

export * from '#nitro/NitroUiSegmentedControl';
