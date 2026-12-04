# @nitro-ui-native-components/pressable

React Native's `Pressable` for [NitroUI](https://nitro-ui.com/docs/) apps: a NitroUI `View` that handles presses the way React Native's does.

```sh
bun add @nitro-ui-native-components/pressable
```

It needs `nitro-ui-core` and `nitro-ui-renderer` 0.3.0 or later, and React 19. It's TypeScript only, with no native code, so there's nothing to link.

## Usage

```tsx
import { Pressable } from "@nitro-ui-native-components/pressable";
import { Text } from "nitro-ui-renderer";

<Pressable
  onPress={() => console.log("pressed")}
  onLongPress={() => console.log("long press")}
  hitSlop={8}
  layout={{ padding: 12 }}
  style={({ pressed }) => ({ background: pressed ? "#ddd" : "#fff", cornerRadius: 8 })}
>
  <Text>Press me</Text>
</Pressable>
```

`layout` and `style` are NitroUI's props, not React Native's `style`. Either one, and `children`, can be a function of `{ pressed }`.

## What it supports

- `onPress`, `onPressIn`, `onPressOut`, `onLongPress` (`delayLongPress`, default 500 ms) and `disabled`, with React Native's press events.
- **Nested pressables:** only the deepest one under the finger acts, as on React Native.
- **Inside scroll views:** on iOS, press-in waits 130 ms (as React Native's `ScrollView` does), so a touch that starts on a pressable can still scroll. On Android, a scrolling parent cancels the press.
- `hitSlop`, `pointerEvents`, `hidden` and `onLayout`.
- `layoutView`: a view that reports its own frame, such as `@nitro-ui-native-components/layout-view`'s `LayoutView`. With `onLayout`, the Pressable draws it instead of NitroUI's `View`, so `onLayout` also fires when a parent or sibling resizes it without a React commit reaching it. Without one, the frame is read after each React commit and each root resize, so a change with neither (a `TextInput` growing as you type) is seen at the next commit.
- A ref with `measure()` and `measureInWindow()`.

`android_ripple`, `android_disableSound` and `unstable_pressDelay` are accepted for compatibility and ignored. React Native's accessibility props are typed, but don't reach the native view yet: NitroUI has no accessibility API for views.

## For library authors

The building blocks are exported too, for libraries that make their own React Native–style views on NitroUI:
- `usePressRecognizer` and `PressScope`: press handling with nested-press arbitration.
- `useHostInstance`: the ref instance, `hidden` and `onLayout`. Pass `native: true` for a view that reports its own frames, and give it the returned `onFrame`.
- `useLayoutEvents` and `scheduleLayoutCheck`: `onLayout` on its own (layout.ts). Call `scheduleLayoutCheck()` when the root resizes, so views whose frame is read re-read it.
- `normalizeHitSlop` and `splitForHitSlop`.
- `resolveInteraction`: `pointerEvents`.
- React Native's prop and event types (`PressableProps`, `GestureResponderEvent`, `LayoutChangeEvent`, …).

[nitro-ui-css](https://www.npmjs.com/package/nitro-ui-css) uses this package for `className` and `active:` on NitroUI.

## License

MIT
