# @nitro-ui-native-components/date-picker

The platform date and time picker for [NitroUI](https://nitro-ui.com/docs/): SwiftUI's `DatePicker` on iOS, Material's date and time pickers on Android. It is react-native-nitro-ui's `DatePicker`, copied out of `nitro-native-controls` into a package of its own.

```sh
bun add @nitro-ui-native-components/date-picker
```

It needs `nitro-ui-renderer` 0.4.x and React 19. It has native code: add it to the app's `modules` in `app.json`, then run `bun run nitro-ui prepare` and rebuild the native app.

```json
{
  "modules": ["Modules/*", "node_modules/@nitro-ui-native-components/date-picker"]
}
```

## Usage

```tsx
import { DatePicker } from "@nitro-ui-native-components/date-picker";

const [date, setDate] = useState(() => new Date());

<DatePicker value={date} onChange={setDate} mode="datetime" />
```

| Prop | Type | |
| --- | --- | --- |
| `value` | `Date` | Controls the picker. Leave it `undefined` for an uncontrolled one. |
| `defaultValue` | `Date` | Initial value of an uncontrolled picker. Defaults to when it mounted. |
| `onChange` | `(date: Date) => void` | Called on every pick. |
| `mode` | `'date' \| 'time' \| 'datetime'` | Defaults to `'date'`. |
| `variant` | `'compact' \| 'inline' \| 'wheel'` | Defaults to `'compact'`. `compact` shows a field that opens the picker; `inline` and `wheel` show it in place. |
| `minimumDate`, `maximumDate` | `Date` | Bounds. A value outside them is clamped. |
| `disabled` | `boolean` | |
| `tintColor` | `ColorValue` | Accent colour. |
| `accessibilityLabel` | `string` | |

It also takes NitroUI's view props (`layout`, `style`, ...). The compact variant sizes itself to its field, wide enough for any value of its mode; the others fill their width.

A controlled picker shows a pick at once, before React has seen it. If `onChange` does not move `value`, the picker goes back to `value`.

## Native code

The native view is the Nitro spec `NativeDatePicker` (`src/specs`), in its own Nitro module (`NitroDatePicker`, C++ namespace and Kotlin package `datepicker`), registered with NitroUI as the host component `NitroDatePicker`. Nothing in it is shared with `nitro-native-controls`, so both can be installed.

On Android it is built from Android views, without Jetpack Compose: a Material outlined button that opens `MaterialDatePicker` and `MaterialTimePicker` (`compact`), the platform `DatePicker` calendar and `TimePicker` clock (`inline`), and `NumberPicker` wheels (`wheel` with `mode="time"`; other modes show the calendar). The dialogs are fragments of the NitroUI activity, so its theme must be a Material 3 (`Theme.Material3.*`) theme. `tintColor` reaches the field, the dialogs' buttons and selected day, and the wheels (Android 10+); Android's calendar and clock widgets take colours only from the theme.

Nitrogen's output (`nitrogen/generated`) is not committed: run `bun run specs` after changing the spec, and before building.

## License

MIT
