import { Android, Apple, type HybridView } from 'react-native-nitro-modules';

/** In platform units (iOS points, Android dp). @internal */
export interface NitroUiIconButtonSize {
  width: number;
  height: number;
}

/**
 * @internal
 *
 * No prop is optional: Fabric sends `null` for a removed prop, which crashes
 * an optional one (nitro#1184). Callbacks are the exception: Nitro only
 * accepts a callback prop typed as a function, never `fn | null`.
 */
@Apple({
  language: 'swift',
  implementation: { className: 'HybridNitroUiIconButton' },
})
@Android({
  language: 'kotlin',
  implementation: { className: 'HybridNitroUiIconButton' },
})
export declare class NitroUiIconButton extends HybridView {
  /** The control's only name: an IconButton has no text. */
  accessibilityLabel: string;
  /** SF Symbol name. iOS only. */
  systemImage: string | null;
  /** A drawable resource name, `res:<name>` or `url:<file>`. Android only. */
  androidIcon: string | null;
  /** 'standard' | 'filled' | 'tonal' | 'outlined'. */
  variant: string;
  /** 'small' | 'medium' | 'large' | 'xlarge' | 'xxlarge'. */
  size: string;
  /** 'narrow' | 'uniform' | 'wide'. Android only; iOS ignores it. */
  width: string;
  /** 'round' | 'square'. */
  shape: string;
  disabled: boolean;
  /** A `processColor` ARGB int, or `null` for the platform default. */
  tintColor: number | null;
  /** `null` for a press button or an uncontrolled toggle. */
  checked: boolean | null;
  /** Ignored while `checked` is set. */
  defaultChecked: boolean | null;
  /** Native accepts a `checked` write once it has sent this many events. */
  mostRecentEventCount: number;
  testID: string | null;
  /** Instance id for perf marks; `null` disables them for this view. */
  nuiPerfId: number | null;
  /** The press form's tap. Never called on the toggle form. */
  onPress?: () => void;
  /** The toggle form's change. JS echoes `eventCount` back. */
  onCheckedChange?: (checked: boolean, eventCount: number) => void;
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
  /** Reads a size cached on the UI thread; safe to call from the JS thread. */
  measureContent(): NitroUiIconButtonSize;

  /** Test-only: presses the control through the path a tap takes. @internal */
  nuiTestPress(): void;

  /**
   * Test-only: reads the accessibility node on the UI thread and stores the
   * answer for `nuiTestStateReport()`. iOS records `a11y=unavailable`.
   * @internal
   */
  nuiTestProbeAccessibility(): void;

  /**
   * Test-only: what the control is showing, as one line -
   * `displayed=<0|1|none>;probes=<n>;a11y=<...>`. `displayed` is `none` until
   * the control has drawn, and always for the press form.
   * @internal
   */
  nuiTestStateReport(): string;

  /**
   * Test-only: samples the drawn pixels for `color` on the UI thread and
   * stores the answer for `nuiTestPixelReport()`. iOS has nothing to sample.
   * @internal
   */
  nuiTestPixelProbe(color: number): void;

  /** Test-only: the last probe's result, in Button's format. @internal */
  nuiTestPixelReport(): string;
}

export * from '#nitro/NitroUiIconButton';
