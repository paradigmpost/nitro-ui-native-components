import { View as NitroView } from 'nitro-ui-renderer';
import { useCallback, useMemo, useRef, type ComponentType, type ReactNode, type Ref } from 'react';
import { normalizeHitSlop, splitForHitSlop } from './hitSlop';
import { createSyntheticEvent, useHostInstance, useLatest } from './instance';
import { resolveInteraction } from './interaction';
import { PressScope, usePressDepth, usePressRecognizer } from './press';
import type {
  HostInstance,
  HostViewProps,
  LayoutChangeEvent,
  LayoutRectangle,
  LayoutViewComponentProps,
  NitroGestureRecognizers,
  NitroLayoutProps,
  NitroStyleProps,
  PressableProps,
  PressableStateCallbackType,
} from './types';

/**
 * React Native's `Pressable` on NitroUI: a NitroUI `View` with a press recognizer (see press.tsx),
 * styled with NitroUI's `layout` and `style`, either of which can be a function of `{ pressed }`.
 * Nested pressables resolve like React Native's: only the deepest one under the finger acts. Its
 * ref gives `measure()` and `measureInWindow()`, and it takes `onLayout`, `hitSlop`, `hidden` and
 * `pointerEvents`. With `onLayout` and a `layoutView`, it draws that view, which reports its frame.
 */
export function Pressable(props: PressableProps) {
  const {
    children,
    layout,
    style,
    onPress,
    onPressIn,
    onPressOut,
    onLongPress,
    delayLongPress,
    disabled,
    android_ripple: _ripple,
    android_disableSound: _sound,
    unstable_pressDelay: _pressDelay,
    gestureRecognizers,
    hitSlop,
    ref,
    onLayout,
    hidden,
    pointerEvents,
    isUserInteractionEnabled,
    layoutView,
  } = props;
  const instance = useRef<HostInstance | null>(null);
  const handlers = useLatest({ onPress, onPressIn, onPressOut, onLongPress, delayLongPress });
  const depth = usePressDepth();
  const { recognizer, tap, pressed } = usePressRecognizer({
    enabled: true,
    disabled: disabled === true,
    depth,
    handlers,
    instance,
  });

  const recognizers = useMemo(
    () => [...(gestureRecognizers ?? []), recognizer!, ...(tap ? [tap] : [])],
    [gestureRecognizers, recognizer, tap]
  );
  const setRef = useCallback(
    (node: HostInstance | null) => {
      instance.current = node;
      if (typeof ref === 'function') return ref(node);
      if (ref) ref.current = node;
    },
    [ref]
  );

  const state: PressableStateCallbackType = { pressed };
  const resolvedLayout = typeof layout === 'function' ? layout(state) : layout;
  const resolvedStyle = typeof style === 'function' ? style(state) : style;
  const content = (
    <PressScope depth={depth}>{typeof children === 'function' ? children(state) : children}</PressScope>
  );
  const view = {
    ref: setRef,
    onLayout,
    hidden,
    pointerEvents,
    isUserInteractionEnabled,
    host: onLayout ? layoutView : undefined,
  };
  const slop = normalizeHitSlop(hitSlop);

  if (!slop) {
    return (
      <PressableView {...view} layout={resolvedLayout} style={resolvedStyle} gestureRecognizers={recognizers}>
        {content}
      </PressableView>
    );
  }
  // The recognizer goes on a wrapper enlarged by the slop; see hitSlop.ts. The ref, props, style
  // and the rest of the layout stay on the visible view.
  const { outer, inner } = splitForHitSlop(resolvedLayout, slop);
  return (
    <NitroView layout={outer} gestureRecognizers={recognizers}>
      <PressableView {...view} layout={inner} style={resolvedStyle}>
        {content}
      </PressableView>
    </NitroView>
  );
}

/** For type positions, like React Native's `Pressable`: `React.ComponentRef<typeof Pressable>`. */
export type Pressable = HostInstance;

/**
 * The NitroUI view a Pressable draws, with React Native's ref, `onLayout`, `hidden` and
 * `pointerEvents`. With a `host` (a layout view), the host reports frames for `onLayout`, instead
 * of a layout effect reading the frame after each commit.
 */
function PressableView(props: {
  host: ComponentType<LayoutViewComponentProps> | undefined;
  ref: Ref<HostInstance>;
  onLayout: ((event: LayoutChangeEvent) => void) | undefined;
  hidden: boolean | undefined;
  pointerEvents: HostViewProps['pointerEvents'];
  isUserInteractionEnabled: boolean | undefined;
  layout: NitroLayoutProps | undefined;
  style: NitroStyleProps | undefined;
  gestureRecognizers?: NitroGestureRecognizers;
  children: ReactNode;
}) {
  const { host: Host } = props;
  const { nativeRef, instance } = useHostInstance({
    ref: props.ref,
    onLayout: Host ? undefined : props.onLayout,
    hidden: props.hidden === true,
  });
  const onLayout = useLatest(props.onLayout);
  const report = useCallback(
    (event: { nativeEvent: { layout: LayoutRectangle } }) => {
      onLayout.current?.(createSyntheticEvent('layout', { layout: event.nativeEvent.layout }, instance));
    },
    [onLayout, instance]
  );
  const interaction = resolveInteraction(props.isUserInteractionEnabled, props.pointerEvents);
  if (Host) {
    return (
      <Host
        ref={nativeRef as never}
        layout={props.layout}
        style={props.style}
        gestureRecognizers={props.gestureRecognizers}
        isUserInteractionEnabled={interaction}
        onLayout={report}
      >
        {props.children}
      </Host>
    );
  }
  return (
    <NitroView
      ref={nativeRef as never}
      layout={props.layout}
      style={props.style}
      gestureRecognizers={props.gestureRecognizers}
      isUserInteractionEnabled={interaction}
    >
      {props.children}
    </NitroView>
  );
}
