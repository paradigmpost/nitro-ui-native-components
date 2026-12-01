import { Android, Apple, type HybridView } from 'react-native-nitro-modules';

/** In platform units (iOS points, Android dp). @internal */
export interface NitroUiButtonSize {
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
  implementation: { className: 'HybridNitroUiButton' },
})
@Android({
  language: 'kotlin',
  implementation: { className: 'HybridNitroUiButton' },
})
export declare class NitroUiButton extends HybridView {
  /** Also the default accessibility label. */
  title: string;
  /** 'filled' | 'tonal' | 'outlined' | 'text' | 'elevated'. */
  variant: string;
  /** 'small' | 'medium' | 'large'. */
  size: string;
  /** 'round' | 'square'. iOS has no square button: it uses an 8pt radius. */
  shape: string;
  disabled: boolean;
  /** A `processColor` ARGB int, or `null` for the platform default. */
  tintColor: number | null;
  /** Leading SF Symbol name. iOS only. */
  systemImage: string | null;
  /** Leading drawable, by Android resource name. Android only. */
  androidIcon: string | null;
  testID: string | null;
  /** `null` uses `title`. */
  accessibilityLabel: string | null;
  /** Instance id for perf marks; `null` disables them for this view. */
  nuiPerfId: number | null;
  onPress?: () => void;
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
  measureContent(): NitroUiButtonSize;

  /**
   * Test-only: samples the drawn pixels for `color` on the UI thread and
   * stores the answer for `nuiTestPixelReport()`. iOS has nothing to sample.
   * @internal
   */
  nuiTestPixelProbe(color: number): void;

  /**
   * Test-only: the last probe's result, empty before the first probe. Android:
   * `n=<probes> size=<w>x<h> want=#<RRGGBB> hits=<n> mean=#<RRGGBB>
   * closest=#<RRGGBB>`. iOS: `n=<probes> no pixels`.
   * @internal
   */
  nuiTestPixelReport(): string;
}

export * from '#nitro/NitroUiButton';
