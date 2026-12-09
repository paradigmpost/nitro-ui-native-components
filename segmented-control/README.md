# @nitro-ui-native-components/segmented-control

The platform segmented control for [NitroUI](https://nitro-ui.com/docs/): SwiftUI's segmented `Picker` on iOS, a Material 3 connected button group on Android. It is react-native-nitro-ui's `SegmentedControl`, copied out of `nitro-native-controls` into its own package. On Android it is built from plain views (Material Components' `MaterialButtonToggleGroup` of outlined `MaterialButton`s), not Jetpack Compose.

```sh
bun add @nitro-ui-native-components/segmented-control
```

It needs `nitro-ui-renderer` 0.4.x and React 19. It has native code: add it to the app's `modules` in `app.json`, then run `bun run nitro-ui prepare` and rebuild the native app.

```json
{
  "modules": ["Modules/*", "node_modules/@nitro-ui-native-components/segmented-control"]
}
```

## Usage

```tsx
import { SegmentedControl } from "@nitro-ui-native-components/segmented-control";

const [index, setIndex] = useState(0);

<SegmentedControl
  options={["Day", "Week", "Month"]}
  selectedIndex={index}
  onChange={({ index, value }) => setIndex(index)}
/>
```

| Prop | Type | |
| --- | --- | --- |
| `options` | `string[]` | The segment labels. |
| `selectedIndex` | `number` | Pass it to control the selection; leave it `undefined` for an uncontrolled control. |
| `defaultSelectedIndex` | `number` | Initial selection of an uncontrolled control. Defaults to `0`. |
| `onChange` | `(event: SegmentedControlChange) => void` | Called with `{ index, value }` when the user picks another segment. A tap on the selected segment calls nothing. |
| `disabled` | `boolean` | |
| `tintColor` | `ColorValue` | The selected segment's colour. |
| `accessibilityLabel` | `string` | A label for the group as a whole. |

It also takes NitroUI's view props (`layout`, `style`, gesture recognizers). The control sizes itself to its labels; an index outside `options` is clamped into it.

A controlled control shows the user's choice at once, before React has seen it, and reverts if React keeps the old `selectedIndex`: native and JS keep an event count, and native ignores a `selectedIndex` older than its own latest change.

## Alongside nitro-native-controls

The package uses its own names throughout, so it can be installed with `nitro-native-controls`: the Nitro module `NitroSegmentedControl` (Kotlin package `com.margelo.nitro.segmentedcontrol`, C++ namespace `segmentedcontrol`), the hybrid object `SegmentedControlView`, and the host component `'SegmentedControlView'`.

## Regenerating the specs

Nitrogen's output (`nitrogen/generated/`) is not committed. After changing `src/specs/`, run `bun run specs`, then `bun run typecheck`.

## License

MIT
