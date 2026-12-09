# @nitro-ui-native-components/slider

The platform slider for [NitroUI](https://nitro-ui.com/docs/): SwiftUI's `Slider` on iOS, Material Components' `Slider` (a plain Android view, themed Material 3) on Android. It is `react-native-nitro-ui`'s Slider, copied out of `nitro-native-controls` into a package of its own; its Android side uses Android views rather than Jetpack Compose, so it needs no Compose setup.

```sh
bun add @nitro-ui-native-components/slider
```

It needs `nitro-ui-renderer` 0.4.x and React 19. It has native code: add it to the app's `modules` in `app.json`, then run `bun run nitro-ui prepare` and rebuild the native app.

```json
{
  "modules": ["Modules/*", "node_modules/@nitro-ui-native-components/slider"]
}
```

## Usage

```tsx
import { Slider } from "@nitro-ui-native-components/slider";

const [value, setValue] = useState(0.5);

<Slider
  value={value}
  onValueChange={setValue}
  minimumValue={0}
  maximumValue={1}
  step={0.1}
/>
```

The slider fills the width its layout gives it.

| Prop | |
| --- | --- |
| `value` | Controls the slider. Leave it `undefined` for an uncontrolled one. |
| `defaultValue` | Initial value of an uncontrolled slider. Defaults to `minimumValue`. |
| `minimumValue`, `maximumValue` | The range. Default `0` and `1`. |
| `step` | The increment. `0`, the default, is continuous. The maximum is always reachable, even off the step grid. |
| `disabled` | |
| `tintColor` | The thumb and filled track. |
| `accessibilityLabel` | |
| `onValueChange(value)` | Every value the user drags through, at most once per frame. |
| `onSlidingStart(value)` | A drag (or touch) starts, with the value it starts from. |
| `onSlidingComplete(value)` | A drag ends, with the value it settled on. |

It also takes NitroUI's view props (`layout`, `style`, ...).

A controlled slider shows a drag at once and does not wait for React: native ignores a `value` older than the last change it reported, and reverts to `value` when React rejects a change.

## Alongside nitro-native-controls

The package registers its own host component (`SliderView`), Nitro module (`NitroSlider`), Kotlin package (`com.margelo.nitro.slider`) and Swift module, so it can be installed next to `nitro-native-controls`.

## License

MIT
