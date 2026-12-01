import { Android, Apple, type HybridView } from 'react-native-nitro-modules';
import type { NitroUiSize } from '../Switch/Switch.nitro';

/** @internal The native field's state as applied, for tests. */
export interface NitroUiSearchFieldTestState {
  text: string;
  focused: boolean;
  composing: boolean;
  nativeEvents: number;
  /** The `mostRecentEventCount` native has seen. */
  jsEvents: number;
  /** The last `value` write: `applied`, `stale`, `composing` or `none`. */
  lastWrite: string;
  editable: boolean;
  /** `-1` for none. */
  maxLength: number;
  /** `''` for none. */
  placeholder: string;
  /** `''` for none. */
  accessibilityLabel: string;
  returnKeyType: string;
  keyboardType: string;
  autoCapitalize: string;
  autoCorrect: boolean;
  /** Android only, and always `false`: the search bar is held collapsed. */
  expanded: boolean;
  canClear: boolean;
  /**
   * What the keyboard in use is told about suggestions and autocorrections: `'offered'`,
   * `'refused'`, or `'unknown'` before anything has been read. iOS reads the field's own
   * autocorrection trait, so it answers whether or not a keyboard is up. Android reads the
   * `EditorInfo` a focused field hands the IME, once per keyboard configuration, and answers
   * `'unknown'` while the field is not focused or that read-back is still to come.
   */
  suggestions: string;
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
  implementation: { className: 'HybridNitroUiSearchField' },
})
@Android({
  language: 'kotlin',
  implementation: { className: 'HybridNitroUiSearchField' },
})
export declare class NitroUiSearchField extends HybridView {
  /** `null` while uncontrolled: native then keeps the text the user typed. */
  value: string | null;
  defaultValue: string | null;
  /** Native ignores a `value` sent with a count behind its own. */
  mostRecentEventCount: number;
  /** `null` for the platform's own. */
  placeholder: string | null;
  /**
   * In UTF-16 code units (`string.length`), or `null` for no limit. Never
   * splits a grapheme cluster, and is not enforced during an IME composition.
   */
  maxLength: number | null;
  /**
   * `'default' | 'number-pad' | 'decimal-pad' | 'numeric' | 'email-address' |
   * 'phone-pad' | 'url'`. Anything else is `'default'`.
   */
  keyboardType: string;
  /** `'none' | 'sentences' | 'words' | 'characters'`. */
  autoCapitalize: string;
  autoCorrect: boolean;
  /** `false`: the field shows its text and takes no focus and no input. */
  editable: boolean;
  testID: string | null;
  accessibilityLabel: string | null;
  nuiPerfId: number | null;
  /** Called for every user edit, the clear button's included. */
  onValueChange?: (value: string, eventCount: number) => void;
  /**
   * One callback for focus and blur, so its name cannot collide with the base
   * view's own `onFocus` / `onBlur` events.
   */
  onFocusChange?: (focused: boolean) => void;
  /** An empty field never submits, and the field blurs after a submit. */
  onSubmitEditing?: (text: string) => void;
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
  measureContent(): NitroUiSize;
  /** Returns at once; `onFocusChange(true)` says when focus landed. */
  focus(): void;
  blur(): void;
  /** @internal Test-only. Reads a snapshot; never waits for the UI thread. */
  nuiTestState(): NitroUiSearchFieldTestState;
  /** @internal Test-only: runs the control's own clear button. */
  nuiTestClear(): void;
  /** @internal Test-only: presses the keyboard's Search key. */
  nuiTestSubmit(): void;
  /** @internal Test-only: `drops=<n> recycles=<m>` for this native object. */
  nuiTestLifetimeReport(): string;
}

export * from '#nitro/NitroUiSearchField';
