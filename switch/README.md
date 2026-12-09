# @nitro-ui-native-components/switch

The platform switch for [NitroUI](https://nitro-ui.com/docs/): a SwiftUI `Toggle` with the `.switch` style on iOS, Material Components' Material 3 `MaterialSwitch` (an Android View, no Jetpack Compose) on Android. It sizes itself to the control.

```sh
bun add @nitro-ui-native-components/switch
```

It needs `nitro-ui-renderer` 0.4.x and React 19. It has native code: add it to the app's `modules` in `app.json`, then run `bun run nitro-ui prepare` and rebuild the native app.

```json
{
  "modules": ["Modules/*", "node_modules/@nitro-ui-native-components/switch"]
}
```

## Usage

```tsx
import { Switch } from "@nitro-ui-native-components/switch";

const [on, setOn] = useState(false);

<Switch value={on} onValueChange={setOn} tintColor="#34c759" accessibilityLabel="Wi-Fi" />
```

| Prop | Type | |
| --- | --- | --- |
| `value` | `boolean` | Controlled value. Leave it `undefined` for an uncontrolled switch. |
| `defaultValue` | `boolean` | Initial value of an uncontrolled switch. Defaults to `false`. |
| `onValueChange` | `(value: boolean) => void` | Called with the new value after every user interaction. |
| `disabled` | `boolean` | Disables interaction. Defaults to `false`. |
| `tintColor` | `ColorValue` | Colour of the "on" state: the tint on iOS, the checked track on Android. |
| `accessibilityLabel` | `string` | Read by VoiceOver and TalkBack. |

It also takes NitroUI's shared view props (`layout`, `style`, gesture recognizers).

A controlled switch shows the user's change at once, without waiting for React. Native reports each change with an event count, and accepts a `value` from React only once React has seen all of its events, so a change React rejects (by not updating `value`) reverts.

## Origin

Copied from `nitro-native-controls` in react-native-nitro-ui (its `Switch`, the native views and the shared model and content they use), under its own Nitro module (`NitroSwitch`, `com.margelo.nitro.nitroswitch`) and hybrid object (`SwitchView`), so both packages can be installed together. The Android side is rewritten: nitro-native-controls hosts a Jetpack Compose `Switch`, this package a `MaterialSwitch`, themed Material 3 Expressive over dynamic colour, as the Compose version was.

## License

MIT
