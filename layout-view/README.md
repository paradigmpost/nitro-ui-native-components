# @nitro-ui-native-components/layout-view

A [NitroUI](https://nitro-ui.com/docs/) view with React Native's `onLayout`. NitroUI's views have no layout events. `LayoutView`'s native view (Swift and Kotlin) reports every frame NitroUI's layout engine applies to it, so `onLayout` also fires when no React commit caused the change, as on React Native. For example:
- a parent or sibling resizes without re-rendering the view;
- the root rotates or resizes;
- a `TextInput` grows as you type.

```sh
bun add @nitro-ui-native-components/layout-view
```

It needs `nitro-ui-renderer` 0.3.0 or later and React 19. It has native code: add it to the app's `modules` in `app.json`, then run `bun run nitro-ui prepare` and rebuild the native app.

```json
{
  "modules": ["Modules/*", "node_modules/@nitro-ui-native-components/layout-view"]
}
```

## Usage

```tsx
import { LayoutView } from "@nitro-ui-native-components/layout-view";

<LayoutView
  layout={{ flex: 1 }}
  onLayout={(event) => {
    const { x, y, width, height } = event.nativeEvent.layout;
  }}
>
  {children}
</LayoutView>
```

`onLayout` is called once the view is laid out, and again whenever its frame changes. The frame is in points, relative to the parent. It runs after the layout pass, never during a render, and not again for a frame it already reported.

`LayoutView` takes NitroUI's view props (`layout`, `style`, gesture recognizers, children) and a `ref` to its native view.

## Differences from NitroUI's `View`

`style` takes NitroUI's shared view styles: background colours, borders, corner radius, opacity and transforms. It doesn't take `boxShadow` or gradient backgrounds, on either platform. Those are drawn by NitroUI's `ContainerView`, which other packages can't reuse on iOS (its class is `final` and its shadow view `internal`), so `LayoutView` has its own native view: a plain `UIView` on iOS, and NitroUI's own view group on Android.

## How it works

NitroUI's layout engine calls a view's `setFrame` only when its frame (or its insets) changed. `LayoutView`'s native `setFrame` applies the frame, as NitroUI's `View` does, then calls the JS callback with Nitro's `callAndForget`. That schedules the callback on the JS thread after the layout pass.

## License

MIT
