# @nitro-ui-native-components/text-field

A platform text field for [NitroUI](https://nitro-ui.com/docs/), like React Native's `TextInput`: `UITextField` (or `UITextView` when multiline) on iOS, an `EditText` on Android. It fills the width it is given and is as tall as its text. It has no border or background of its own; text colour, size, weight and alignment are props.

It is react-native-nitro-ui's `TextField`, copied from `nitro-native-controls` into a package of its own. Its native module (`NitroTextField`, Kotlin package `com.margelo.nitro.textfield`) and host component (`TextFieldView`) are named apart from `nitro-native-controls`, so both can be installed.

```sh
bun add @nitro-ui-native-components/text-field
```

It needs `nitro-ui-renderer` and `nitro-ui-core` 0.4.x and React 19. It has native code: add it to the app's `modules` in `app.json`, then run `bun run nitro-ui prepare` and rebuild the native app.

```json
{
  "modules": ["Modules/*", "node_modules/@nitro-ui-native-components/text-field"]
}
```

## Usage

```tsx
import { TextField, type TextFieldRef } from "@nitro-ui-native-components/text-field";

const ref = useRef<TextFieldRef>(null);
const [text, setText] = useState("");

<TextField
  ref={ref}
  value={text}
  onChangeText={setText}
  placeholder="Email"
  keyboardType="email-address"
  autoCapitalize="none"
  autoComplete="email"
  returnKeyType="next"
  onSubmitEditing={() => next.current?.focus()}
/>
```

`value` makes the field controlled; leave it out (with an optional `defaultValue`) for an uncontrolled one. A controlled field shows each edit at once and reverts if React keeps the old `value`.

Props: `value`, `defaultValue`, `onChangeText`, `onFocus`, `onBlur`, `onSubmitEditing`, `placeholder`, `multiline`, `keyboardType` (`default`, `email-address`, `number-pad`, `decimal-pad`, `phone-pad`, `url`), `autoCapitalize` (`none`, `sentences`, `words`, `characters`), `autoCorrect`, `secureTextEntry`, `maxLength`, `returnKeyType` (`default`, `done`, `go`, `next`, `search`, `send`) or its alias `enterKeyHint`, `submitBehavior` (`submit`, `blurAndSubmit`, `newline`) or the older `blurOnSubmit`, `editable`, `accessibilityLabel`, `color`, `placeholderTextColor`, `fontSize`, `fontWeight`, `textAlign`, `textContentType` (iOS autofill) and `autoComplete` (Android autofill), plus NitroUI's view props (`layout`, `style`, gesture recognizers).

A `ref` gives `focus()` and `blur()`.

## Native code

- `src/specs/TextFieldView.nitro.ts`: the Nitro spec. Nitrogen generates the bindings into `nitrogen/generated` (not committed): run `bun run specs` after changing it.
- `ios/`: `HybridTextFieldView`, the shared UIKit field (`ios/TextField`) and the SwiftUI host that measures it for NitroUI's layout (`ios/core`).
- `android/`: `HybridTextFieldView` and its `EditText` (`NitroTextFieldEditText`), plain Android views with no Compose, in `com.margelo.nitro.textfield`. It needs nothing beyond NitroUI's runtime, so there is no `nitro-ui.gradle`.

## License

MIT
