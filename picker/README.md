# @nitro-ui-native-components/picker

A [NitroUI](https://nitro-ui.com/docs/) picker: one of a list of options, chosen from a menu, a wheel or radio rows. It is SwiftUI's `Picker` on iOS. On Android it is built from plain Android views: Material's exposed dropdown menu (a read-only `TextInputLayout` around a `MaterialAutoCompleteTextView`), a `NumberPicker` wheel, or a column of `MaterialRadioButton` rows. Copied from react-native-nitro-ui's `nitro-native-controls`, as a package of its own.

```sh
bun add @nitro-ui-native-components/picker
```

It needs `nitro-ui-renderer` 0.4.x and React 19. It has native code: add it to the app's `modules` in `app.json`, then run `bun run nitro-ui prepare` and rebuild the native app.

```json
{
  "modules": ["Modules/*", "node_modules/@nitro-ui-native-components/picker"]
}
```

## Usage

```tsx
import { Picker } from "@nitro-ui-native-components/picker";

const [index, setIndex] = useState(0);

<Picker
  label="Size"
  options={["Small", "Medium", "Large"]}
  selectedIndex={index}
  onChange={({ index }) => setIndex(index)}
/>
```

## Props

| Prop | Type | |
| --- | --- | --- |
| `options` | `string[]` | The choices, in order. Two may have the same label. |
| `selectedIndex` | `number` | Controls the selection. Leave it `undefined` for an uncontrolled picker. |
| `defaultSelectedIndex` | `number` | The first selection of an uncontrolled picker. Defaults to `0`. |
| `onChange` | `({ index, value }) => void` | Called on every pick by the user, with the option's index and label. |
| `variant` | `'menu' \| 'wheel' \| 'radio'` | Defaults to `'menu'`. iOS has no radio picker: `'radio'` shows the menu there. |
| `label` | `string` | The dropdown's label on Android; on iOS (where neither style draws one) the accessibility label. |
| `disabled` | `boolean` | |
| `tintColor` | `ColorValue` | The accent colour. |
| `accessibilityLabel` | `string` | Wins over `label`. |

It also takes NitroUI's view props (`layout`, `style`). An index outside `options` is clamped to it.

The selection is controlled without lag: native shows a pick at once and reports it with an event count, which the component echoes back. A `selectedIndex` older than the last pick is ignored, and a pick that JS rejects (by not changing `selectedIndex`) is reverted.

## Android differences from the Compose version

- The wheel is a `NumberPicker`. Its tint (Android 10+) colours every row, not only the chosen one, and its rows use the platform's text size.
- The menu's popup marks the chosen row with a check and Material's secondary container colour.
- Colours come from Material 3 (dynamic colour on Android 12+), light or dark with the system, as before. The Expressive motion scheme and the test witnesses of react-native-nitro-ui's harness aren't carried over.

## Sizing

The menu and the radio group take their own size: the menu is as wide as the chosen option (at least 280dp on Android, Material's text field minimum), so a pick can change its width. The wheel fills the width it is given. When the size changes with no React commit (an uncontrolled pick), native asks the component to render again so NitroUI's layout measures it.

## Native code

`ios/` is a copy of `nitro-native-controls`' Picker and the shared SwiftUI pieces it uses. `android/` started as a copy of its Jetpack Compose version and is now imperative Android views, with no Compose dependency and no Gradle script of its own: NitroUI's runtime already has Material Components. Both are renamed so this package and nitro-native-controls can be installed together: the Nitro module is `NitroPicker` (C++ namespace `picker`, Kotlin package `com.margelo.nitro.picker`), and the host component is `NitroUiNativeComponentsPicker`. Nitrogen's output (`nitrogen/generated`) isn't committed; run `bun run specs` to regenerate it.

## License

MIT
