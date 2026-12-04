// Prop and event types for NitroUI views with React Native's behaviour: refs (`measure`), `onLayout`,
// press, hitSlop and accessibility keep React Native's shapes. Styling is NitroUI's own `layout` and
// `style`. Moved from @nitro-primitives/host, which builds its View, Text and Image on them.
import type { ComponentType, ReactNode, Ref } from 'react';
import type {
  ColorValue,
  LayoutLength,
  StyleProps as NitroStyleProps,
  ViewProps as NitroViewProps,
  ViewSpec,
} from 'nitro-ui-renderer';

export type { ColorValue, LayoutLength, NitroStyleProps };
/** NitroUI's `layout` prop: geometry, flexbox, padding and margins. */
export type NitroLayoutProps = NonNullable<NitroViewProps['layout']>;
export type NitroGestureRecognizers = NonNullable<NitroViewProps['gestureRecognizers']>;
/** The NitroUI view behind a component. */
export type NitroView = ViewSpec;

// ---------------------------------------------------------------------------
// Geometry

export interface LayoutRectangle {
  x: number;
  y: number;
  width: number;
  height: number;
}

export interface ScaledSize {
  width: number;
  height: number;
  scale: number;
  fontScale: number;
}

export interface Insets {
  top?: number;
  left?: number;
  bottom?: number;
  right?: number;
}

// ---------------------------------------------------------------------------
// Events

export interface NativeSyntheticEvent<T> {
  nativeEvent: T;
  currentTarget: HostInstance | null;
  target: HostInstance | null;
  timeStamp: number;
  type: string;
  bubbles: boolean;
  cancelable: boolean;
  defaultPrevented: boolean;
  isTrusted: boolean;
  eventPhase: number;
  preventDefault(): void;
  stopPropagation(): void;
  isDefaultPrevented(): boolean;
  isPropagationStopped(): boolean;
  persist(): void;
}

export interface NativeTouchEvent {
  /** NitroUI's recognizers don't report the touch point. These are the view's centre, in window coordinates. */
  pageX: number;
  pageY: number;
  /** The view's centre, relative to the view. */
  locationX: number;
  locationY: number;
  timestamp: number;
  identifier: string;
  target: string;
  touches: NativeTouchEvent[];
  changedTouches: NativeTouchEvent[];
}

export type GestureResponderEvent = NativeSyntheticEvent<NativeTouchEvent>;
export type LayoutChangeEvent = NativeSyntheticEvent<{ layout: LayoutRectangle }>;
export type AccessibilityActionEvent = NativeSyntheticEvent<{ actionName: string }>;

// ---------------------------------------------------------------------------
// Accessibility. Accepted and ignored: NitroUI 0.3.0 has no accessibility API.

export interface AccessibilityState {
  disabled?: boolean;
  selected?: boolean;
  checked?: boolean | 'mixed';
  busy?: boolean;
  expanded?: boolean;
}

export interface AccessibilityValue {
  min?: number;
  max?: number;
  now?: number;
  text?: string;
}

export interface AccessibilityActionInfo {
  name: string;
  label?: string;
}

export interface AccessibilityProps {
  accessible?: boolean;
  accessibilityLabel?: string;
  accessibilityHint?: string;
  accessibilityRole?: string;
  accessibilityState?: AccessibilityState;
  accessibilityValue?: AccessibilityValue;
  accessibilityActions?: readonly AccessibilityActionInfo[];
  accessibilityViewIsModal?: boolean;
  accessibilityElementsHidden?: boolean;
  accessibilityLiveRegion?: 'none' | 'polite' | 'assertive';
  accessibilityLabelledBy?: string | string[];
  importantForAccessibility?: 'auto' | 'yes' | 'no' | 'no-hide-descendants';
  onAccessibilityAction?: (event: AccessibilityActionEvent) => void;
  onAccessibilityEscape?: () => void;
  onAccessibilityTap?: () => void;
  onMagicTap?: () => void;
  role?: string;
  'aria-label'?: string;
  'aria-labelledby'?: string;
  'aria-busy'?: boolean;
  'aria-checked'?: boolean | 'mixed';
  'aria-disabled'?: boolean;
  'aria-expanded'?: boolean;
  'aria-hidden'?: boolean;
  'aria-modal'?: boolean;
  'aria-selected'?: boolean;
  'aria-valuemax'?: number;
  'aria-valuemin'?: number;
  'aria-valuenow'?: number;
  'aria-valuetext'?: string;
  'aria-live'?: 'polite' | 'assertive' | 'off';
}

// ---------------------------------------------------------------------------
// Components

export type MeasureOnSuccessCallback = (
  x: number,
  y: number,
  width: number,
  height: number,
  pageX: number,
  pageY: number
) => void;

export type MeasureInWindowOnSuccessCallback = (
  x: number,
  y: number,
  width: number,
  height: number
) => void;

/** What a ref to a host component gives you, in place of React Native's host instance. */
export interface HostInstance {
  /** Frame relative to the parent, plus position in the window. Calls back synchronously. */
  measure(callback: MeasureOnSuccessCallback): void;
  /** Frame in window coordinates. Calls back synchronously. */
  measureInWindow(callback: MeasureInWindowOnSuccessCallback): void;
  /** No-op: NitroUI views don't take focus. */
  focus(): void;
  /** No-op: NitroUI views don't take focus. */
  blur(): void;
  /** The NitroUI view, or null before mount and after unmount. */
  readonly nativeView: NitroView | null;
}

interface ResponderProps {
  /**
   * Any handler makes the view claim touches, so a pressable around it (an overlay behind menu
   * content, for example) doesn't receive them; see press.tsx. The handler itself is never called.
   */
  onStartShouldSetResponder?: (event: GestureResponderEvent) => boolean;
}

/** What every host component takes besides its children and `style`. */
export interface HostViewProps extends AccessibilityProps, ResponderProps {
  /** NitroUI's layout: geometry, flexbox, padding and margins. */
  layout?: NitroLayoutProps;
  gestureRecognizers?: NitroGestureRecognizers;
  isUserInteractionEnabled?: boolean;
  /** Called after a commit in which this view's frame changed. See the README for when it can be late. */
  onLayout?: (event: LayoutChangeEvent) => void;
  /** `none` disables interaction for the subtree. `box-none` and `box-only` behave like `auto`. */
  pointerEvents?: 'auto' | 'none' | 'box-none' | 'box-only';
  /** Hides the view with NitroUI's `setHidden()`. It still takes up layout space. */
  hidden?: boolean;
  /**
   * Supported on Pressable, by wrapping it in a slop-sized view (see hitSlop.ts). Ignored on other
   * components: NitroUI has no hit-area extension.
   */
  hitSlop?: Insets | number | null;
  testID?: string;
  nativeID?: string;
  collapsable?: boolean;
  ref?: Ref<HostInstance>;
}

export interface ViewProps extends HostViewProps {
  children?: ReactNode;
  /** NitroUI's drawing props: background, border colour, corner radius, opacity, transforms, shadow. */
  style?: NitroStyleProps;
}

export interface PressableStateCallbackType {
  readonly pressed: boolean;
  readonly hovered?: boolean;
  readonly focused?: boolean;
}

type OrStateFunction<T> = T | ((state: PressableStateCallbackType) => T | undefined);

export interface PressableProps extends Omit<HostViewProps, 'layout'> {
  children?: ReactNode | ((state: PressableStateCallbackType) => ReactNode);
  layout?: OrStateFunction<NitroLayoutProps>;
  style?: OrStateFunction<NitroStyleProps>;
  onPress?: ((event: GestureResponderEvent) => void) | null;
  onPressIn?: ((event: GestureResponderEvent) => void) | null;
  onPressOut?: ((event: GestureResponderEvent) => void) | null;
  onLongPress?: ((event: GestureResponderEvent) => void) | null;
  /** Milliseconds before `onLongPress`. Defaults to 500. */
  delayLongPress?: number | null;
  disabled?: boolean | null;
  android_ripple?: unknown;
  android_disableSound?: boolean | null;
  unstable_pressDelay?: number;
  /**
   * A view that reports its own frame, such as @nitro-ui-native-components/layout-view's
   * `LayoutView`. With `onLayout`, the Pressable draws it in place of NitroUI's `View`, so
   * `onLayout` also fires when a parent or sibling resizes it without re-rendering it.
   */
  layoutView?: ComponentType<LayoutViewComponentProps>;
}

/** What a Pressable passes the `layoutView` it draws. */
export interface LayoutViewComponentProps {
  ref: Ref<never>;
  layout: NitroLayoutProps | undefined;
  style: NitroStyleProps | undefined;
  gestureRecognizers: NitroGestureRecognizers | undefined;
  isUserInteractionEnabled: boolean | undefined;
  onLayout: (event: { nativeEvent: { layout: LayoutRectangle } }) => void;
  children: ReactNode;
}
