# @nitro-ui-native-components/progress

The platform progress indicator for [NitroUI](https://nitro-ui.com/docs/): SwiftUI's `ProgressView` on iOS, Material 3's progress indicators on Android. It is react-native-nitro-ui's `Progress`, copied out of `nitro-native-controls` into a package of its own.

```sh
bun add @nitro-ui-native-components/progress
```

It needs `nitro-ui-renderer` 0.4.x and React 19. It has native code: add it to the app's `modules` in `app.json`, then run `bun run nitro-ui prepare` and rebuild the native app.

```json
{
  "modules": ["Modules/*", "node_modules/@nitro-ui-native-components/progress"]
}
```

On Android its Kotlin is Jetpack Compose: NitroUI's runtime library must apply the Compose compiler plugin and build against compileSdk 37 (`android/nitro-ui.gradle`).

## Usage

```tsx
import { Progress } from "@nitro-ui-native-components/progress";

<Progress value={0.4} />
<Progress variant="circular" />
<Progress variant="linear" appearance="wavy" value={downloaded / total} tintColor="#6750A4" />
```

## Props

NitroUI's view props (`layout`, `style`, gesture recognizers), and:

| Prop | Type | |
| --- | --- | --- |
| `variant` | `'linear' \| 'circular' \| 'loading'` | `'linear'` (the default) fills the width; `'circular'` and `'loading'` size themselves. iOS draws `'loading'` as a circular `ProgressView`. |
| `appearance` | `'flat' \| 'wavy'` | `'wavy'` draws Material 3 Expressive's wavy indicator on Android. Ignored on iOS. |
| `contained` | `boolean` | Android's contained loading indicator (`variant="loading"`). Ignored on iOS. |
| `value` | `number \| null` | Progress from 0 to 1. Leave it out, or pass `null`, for an indeterminate indicator. |
| `tintColor` | `ColorValue` | The indicator's colour. |
| `trackColor` | `ColorValue` | The track's colour (the container's for a contained loading indicator). Android only. |
| `accessibilityLabel` | `string` | |

An indeterminate indicator animates only while it is in a window.

## Alongside nitro-native-controls

The native code has its own names, so this package and `nitro-native-controls` can be installed together: the Nitro module `NitroProgress` (C++ namespace `progress`, Kotlin package `com.margelo.nitro.progress`), the hybrid view `ProgressIndicatorView`, and the host component `NitroProgressIndicatorView`.

## Specs

`src/specs/ProgressIndicatorView.nitro.ts` is the native view's spec. Its bindings in `nitrogen/generated` are not committed: run `bun run specs` after changing it.

## License

MIT
