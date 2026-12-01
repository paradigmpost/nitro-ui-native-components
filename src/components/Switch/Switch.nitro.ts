import { Android, Apple, type HybridView } from 'react-native-nitro-modules';

/**
 * A size in platform units (iOS points / Android density-independent pixels).
 *
 * @internal Only reachable through a Hybrid View, which is not public.
 */
export interface NitroUiSize {
  width: number;
  height: number;
}

/**
 * The Hybrid View behind the `Switch` wrapper.
 *
 * @internal Not public and not semver surface: exported for this repo's example,
 * tests and benchmarks, and for the typed `hybridRef` handle.
 *
 * No prop is optional: a removed prop arrives as `null`, which crashes an
 * optional one (nitro#1184). The wrapper always sends every prop.
 */
@Apple({
  language: 'swift',
  implementation: { className: 'HybridNitroUiSwitch' },
})
@Android({
  language: 'kotlin',
  implementation: { className: 'HybridNitroUiSwitch' },
})
export declare class NitroUiSwitch extends HybridView {
  /** Controlled value, or `null` for an uncontrolled Switch. */
  value: boolean | null;
  /** Initial value of an uncontrolled Switch; ignored while `value` is set. */
  defaultValue: boolean | null;
  /**
   * The last event count JS has fully processed. Native accepts a `value` write
   * only once it has seen this many of its own events.
   */
  mostRecentEventCount: number;
  disabled: boolean;
  /** `processColor` output (ARGB) for the "on" accent, or `null` for the platform default. */
  tintColor: number | null;
  testID: string | null;
  accessibilityLabel: string | null;
  /** Benchmark instance id for perf marks; `null` disables marks for this view. */
  nuiPerfId: number | null;
  /** Test-only: the control's width in platform units, so a test can resize it through a prop. */
  nuiTestWidth: number | null;
  /**
   * Called on every user interaction with the value native now displays and
   * native's event count.
   *
   * Callbacks are the exception to the no-optional rule: Nitro only unwraps a
   * callback prop whose type is a plain function, so `fn | null` throws at mount.
   * The wrapper always sends a callback.
   */
  onValueChange?: (value: boolean, eventCount: number) => void;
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
  /**
   * The size of the hosted control as of the last layout. It returns a cached
   * value, so it is safe to call from the JS thread.
   */
  measureContent(): NitroUiSize;

  /**
   * Test-only: the Android guards this view has armed for a composition of its
   * own, as `<ever>|live:<live>`. `ever` lists what this mount armed at any point
   * (`strategy`, `preDraw`), `live` what is installed now. A control composed by a
   * `<Host>` answers `|live:`, and so does every Switch on iOS.
   */
  nuiTestArmedGuards(): string;

  /**
   * Test-only: `drops=<n> recycles=<m>`, how many mounts of this object have
   * ended and how many of those entered the platform's view pool. The counters
   * survive recycling, so a non-zero answer proves the pool handed the instance
   * back.
   *
   * @internal Not app API.
   */
  nuiTestLifetimeReport(): string;
}

export * from '#nitro/NitroUiSwitch';
