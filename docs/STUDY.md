# nitro-ui-native-components

A feasibility study: what would it take to run [react-native-nitro-ui](https://github.com/dannyhw/react-native-nitro-ui) on [NitroUI](https://github.com/margelo/nitro-ui), so NativewindUI on NitroUI can use real platform controls (switch, slider, pickers, menus, dialogs) instead of the React Native packages it uses today?

**Summary.** The controls themselves carry over. Each one is a SwiftUI view (iOS) or a Compose composable (Android) driven by a plain model object. The layers around them don't:
- the Nitro 0.37 specs and the 54,000 lines of code Nitrogen generates from them;
- the React Native view managers;
- the C++ engine that pushes sizes into Fabric.

NitroUI makes the sizing problem much smaller. It lays out on the main thread from JS, so a control can be measured synchronously in a `LayoutNode` callback. react-native-nitro-ui's whole sizing engine (C++ cache, declared fallbacks, post-processing of generated code) exists only because Fabric lays out off the main thread, and it can be dropped.

Three NitroUI-side gaps need small upstream changes:
1. A public measure callback on iOS (`LayoutNode.init(measure:)` is `internal`).
2. A public `requestLayout` for when a control changes size by itself.
3. A way for a module to use Compose on Android: the compiler plugin, and compileSdk 37 instead of 36.

Since every SwiftUI component keeps its content in the same file as its React Native-bound Hybrid View, the code can't be shared as-is. The realistic path is a fork of the components NativewindUI needs, and a proposal upstream to split the content from the host.

Findings are as of 2026-12-01, against react-native-nitro-ui `v0.9.2` (`589733b6`, the [submodule](react-native-nitro-ui/)) and NitroUI 0.2.0 ([margelo/nitro-ui](https://github.com/margelo/nitro-ui) at `5a77853`). The NativewindUI side uses the [Nativewind v5 PR](https://github.com/ronintechnologies/nativewindui/pull/222) at `c9aec69`, as in [nitro-ui-css](../nitro-ui-css). Nothing was built or run on a device. See [HANDOFF.md](HANDOFF.md) for how solid each claim is.

## How react-native-nitro-ui is built

From its [design document](react-native-nitro-ui/docs/DESIGN.md), checked against the source:

- **One Nitro Hybrid View per control.** The view owns one host, created once:
  - iOS: `NitroSwiftUIHost`, a `UIView` owning one `UIHostingController`.
  - Android: `NitroComposeHost`, a `FrameLayout` with one `AbstractComposeView`.

  The host renders a fixed SwiftUI `Content` struct or composable from a per-instance model (`NitroUiModel`).
- **Props are batched.** Setters write the model and mark it dirty, and `afterUpdate()` commits once.
- **Controlled values use an event-count handshake** (`useControlled` / `NitroUiControlledValue`), because JS runs on another thread and a user edit can cross a React write.
- **Sizing goes through a C++ engine.** Fabric measures off the main thread, and SwiftUI and Compose can only be measured on it. So native reports sizes into a process-wide C++ cache (`cpp/NitroUiSizingEngine.cpp`, 993 lines), and layout reads it. `scripts/patch-nitrogen.mjs` (794 lines) rewrites the generated shadow nodes to read that cache. Each control registers a declared fallback size for the first frame.
- **Children need React Native view managers.** Components that hold children (`BottomSheet`, `Popover`, `ContextMenu`, `Form`) have hand-written Android `ViewGroupManager`s and patched iOS mounting.

## What a NitroUI view is

From `nitro-ui-glass` (a NitroUI view package outside the renderer), the renderer's own components and the `nitro-ui-native-code` skill:

- **Spec.** A decorated class that extends the renderer's native `View`: `@iOS({ language: 'swift', ... }) export declare class X extends View { ... }`. React Native Nitro uses an interface instead: `HybridView<Props, Methods>`. Nitrogen 1.0 (the alpha NitroUI pins) generates a Swift protocol that inherits `HybridViewSpec_base` from `NitroUIRenderer`, so the implementation owns:
  - `view`, `layoutNode`, `parentReference` and `gestureRecognizers`;
  - `appendChild`, `insertBefore` and `removeChild`.
- **React side.** `registerView('Name', () => new X(), { ...viewPropsSetters, prop: (view, value) => ... })`. NitroUI calls the changed props' setters, then `view.afterUpdate()`, once per commit, which matches react-native-nitro-ui's batching. A removed prop arrives as `undefined`, so the `T | null` workaround (D7) isn't needed.
- **Layout.** NitroUI solves layout in JS, on the UI thread, after each commit (`performLayout` → `NLSolve`). A view that sizes itself supplies a measure callback, which runs synchronously on the main thread:
  - **iOS:** `HybridLabel` does this with `LayoutNode(measure:)`, but that initializer is `internal`. A package outside the renderer gets only `LayoutNode()`. It can still call the C function `NLSetMeasureCallback(layoutNode.ref, …)`, since the renderer re-exports `NitroLayout` publicly.
  - **Android:** `ViewState(view, measure)` and `LayoutNode.Measure` are public.
- **Size changes from native.** If a control changes size by itself (text size, a picker's selection), the view must mark its node dirty and ask JS to lay out again. `TextInput` does this through `RootLayoutContext`, which isn't exported. The package `exports` map only allows `.` and `./hybrids`, so a third-party view can't reach it.
- **Packaging.** A module needs a `nitro.json` with `"environment": "bare"` and a SwiftPM `Package.swift` that depends on `nitro-core` and `nitro-ui-renderer`, both pinned to the SDK's `nitro-core` (1.0.0-alpha nightly 137).
  - **iOS:** the target is iOS 16.
  - **Android:** a module's Kotlin is compiled into NitroUI's single runtime library. Its `android/build.gradle` (or `nitro-ui.gradle`) is applied into that project with `apply(from=)`.

## What carries over

| react-native-nitro-ui | On NitroUI | Port |
|---|---|---|
| SwiftUI `Content` + `NitroUiModel` | Same, inside a NitroUI view | Reuse as is |
| Compose composable + model | Same, inside a NitroUI view | Reuse; build setup changes (below) |
| `NitroSwiftUIHost` / `NitroComposeHost` (450 / 950 lines) | A host that fills a NitroUI view | Adapt: drop sizing reports and React Native measure guards, keep hosting and containment |
| Nitro 0.37 specs (`HybridView<P, M>`, `T \| null` props, `nuiSizing*` props) | Nitro 1.0 class specs extending `View` | Rewrite each spec; regenerate |
| Generated code (505 files, 53,799 lines) and `patch-nitrogen.mjs` | Regenerated by NitroUI's CLI | Drop |
| C++ sizing engine, `IntrinsicShadowNode`, declared fallbacks (1,969 lines of C++) | Synchronous measure callback calling `sizeThatFits` / Compose measure | Drop; replaced by about one function per policy |
| Event-count handshake | Still correct. NitroUI calls JS synchronously on the main thread, so it's rarely exercised. | Keep |
| Android view managers, `ThemedReactContext` (94 uses), React Native `ViewGroup`s | `AndroidHost.context`, `NitroViewGroup` / `ViewState` | Mechanical edit; children rewritten on NitroUI's child API |
| iOS lookups of `RCTSurfaceTouchHandler` / `RCTViewComponentView` (BottomSheet, ContextMenu) | Not needed: NitroUI children are UIKit views with their own gesture recognizers | Remove; re-check touch handling |
| JS wrappers' `getHostComponent` (22) and `react-native` imports (`Platform` 5, `StyleSheet` 3, `View` 3, `useWindowDimensions` 2, `ScrollView` 1) | `registerView`; `nitro-ui-core` `Platform`; NitroUI `View`; `Screen` | Rewrite wrappers; most props stay |
| Podspec, Gradle library with the Compose plugin, compileSdk 37 | SwiftPM; Kotlin compiled into NitroUI's runtime library at compileSdk 36 | iOS: write `Package.swift`. Android: blocked on Compose setup (below) |

On Android, react-native-nitro-ui applies `org.jetbrains.kotlin.plugin.compose` and needs compileSdk 37 for Material 3 1.5 and Compose 1.12. NitroUI's runtime library has no Compose compiler plugin and compiles against SDK 36. Both sides are on Kotlin 2.2.0, which the Compose plugin must match. A module's Gradle script is applied into that library, so enabling Compose there changes NitroUI's own build. The clean fix is a NitroUI option to enable Compose and raise compileSdk. The workaround is older Compose and Material 3 releases that accept SDK 36, which changes the controls. Neither was tried.

## The components

From [`scan/inventory.mjs`](scan/inventory.mjs). The counts exclude test-only props (`nuiTest*`, `nuiPerf*`). "Needs" is in addition to a spec rewrite and a `registerView` wrapper, which every component needs. Effort is a guess, for one platform pair, after the shared host work:
- **S:** reuse the content, write the spec, wrapper and measure function. About a day.
- **M:** also presents a surface, so containment and presentation need checking on NitroUI. About 2 to 3 days.
- **L:** also hosts React children or has React Native-specific touch or view-manager code. A week or more.

| Component | Props | Callbacks | Methods | Swift | Kotlin | Sizing | Needs | Effort |
|---|---|---|---|---|---|---|---|---|
| Switch | 7 | 1 | 1 | 277 | 326 | intrinsic | measure | S |
| Progress | 8 | 0 | 1 | 367 | 543 | fillWidth | measure | S |
| Slider | 10 | 3 | 1 | 905 | 1,141 | fillWidth | measure | S |
| SegmentedControl | 8 | 1 | 1 | 453 | 629 | intrinsic | measure | S |
| Checkbox | 10 | 1 | 1 | 579 | 581 | intrinsic | measure | S |
| Button | 10 | 1 | 1 | 368 | 1,785 | intrinsic | measure | S |
| Chip | 10 | 2 | 1 | 375 | 575 | intrinsic | measure | S |
| IconButton | 13 | 2 | 1 | 600 | 975 | intrinsic | measure | S |
| Stepper | 9 | 1 | 1 | 660 | 662 | intrinsic | measure | S |
| ListItem | 11 | 1 | 1 | 900 | 775 | fillWidth | measure | S |
| SearchField | 11 | 3 | 3 | 514 | 667 | fillWidth | measure | S |
| TextField | 14 | 3 | 3 | 1,086 | 779 | fillWidth | measure | S |
| Picker | 10 | 1 | 1 | 404 | 1,231 | intrinsic | measure, presents | M |
| DatePicker | 11 | 1 | 1 | 859 | 1,718 | intrinsic | measure, presents | M |
| Menu | 11 | 4 | 1 | 711 | 1,717 | intrinsic | measure, presents | M |
| ButtonGroup | 14 | 2 | 1 | 822 | 1,056 | fillWidth | measure, presents | M |
| Dialog | 10 | 2 | 0 | 550 | 846 | box | presents | M |
| Tooltip | 7 | 2 | 0 | 640 | 522 | box | presents, Android React Native code | M |
| ContextMenu | 4 | 3 | 0 | 578 | 948 | box | children, iOS and Android React Native code | L |
| Popover | 4 | 2 | 0 | 794 | 953 | box | children, presents, Android React Native code | L |
| BottomSheet | 9 | 4 | 0 | 975 | 965 | box | children, presents, iOS and Android React Native code | L |
| Form (3 views) | 7 | 7 | 0 | 2,313 | 1,729 | box | children, Android React Native code | L |

Totals: 22 components, 24 Hybrid Views, 15,730 lines of Swift and 21,123 of Kotlin in component files. Shared code adds 1,042 lines of Swift, 2,936 of Kotlin and 1,969 of C++. Most of the Kotlin is Compose content (1,062 Compose markers in component files), which carries over.

The shared host work comes first and is the larger part, probably 1 to 2 weeks for both platforms:
- a NitroUI version of each host;
- the measure function per sizing policy (`intrinsic` proposes an unbounded size, `fillWidth` the box's width);
- `requestLayout` on size changes;
- the Android Compose build;
- the `Package.swift`.

## What NativewindUI would use

From [`scan/nativewindui.mjs`](scan/nativewindui.mjs), over the playground and `packages/core/src` (snippets excluded). Each NativewindUI component wraps one React Native package in one or two files, so a swap is local:

| react-native-nitro-ui | Replaces | NativewindUI files | Effort | Notes |
|---|---|---|---|---|
| Switch | RN `Switch` | `Toggle.tsx` | S | Uses `trackColor`/`thumbColor`; react-native-nitro-ui has `tintColor` only |
| Progress | RN `ActivityIndicator` | `ActivityIndicator.tsx` | S | `color` → `tintColor` |
| Slider | `@react-native-community/slider` | `Slider.tsx` | S | Track and thumb colours have different names |
| SegmentedControl | `@react-native-segmented-control/segmented-control` | `SegmentedControl.ios.tsx` | S | `values`/`selectedIndex`/`onChange` map directly. iOS ignores `tintColor` (react-native-nitro-ui D-table). |
| Checkbox | `@rn-primitives/checkbox` | `Checkbox.tsx` | S | `checked`/`onCheckedChange` match |
| Picker | `@react-native-picker/picker` | `Picker.tsx` | M | Android `mode` and dropdown icon colours have no equivalent |
| DatePicker | `@react-native-community/datetimepicker`, `DateTimePickerAndroid.open` | `DatePicker.tsx`, `DatePicker.android.tsx` | M | Android opens a dialog imperatively; react-native-nitro-ui's Android picker is a Material dialog too |
| Menu | `@expo/ui/swift-ui` `Menu`/`Button`/`Toggle`/`Section`, `@rn-primitives/dropdown-menu` | `DropdownMenu.ios.tsx`, `DropdownMenu.tsx`, `ContextMenu.ios.tsx` | M | Items become typed data (D29), not child elements |
| ContextMenu | `@expo/ui/swift-ui` `ContextMenu`, `@rn-primitives/context-menu` | `ContextMenu.ios.tsx`, `ContextMenu.tsx` | L | Hosts React children; previews need React Native touch-handling replaced |
| Dialog | RN `Alert`, `@expo/react-native-action-sheet`, `@rn-primitives/alert-dialog` | `Alert.ios.tsx`, `Alert.tsx`, `ActionSheet.tsx`, `ActivityView.tsx` | M | `AlertDialog` and `ConfirmationDialog`. **No text field, so `Alert.prompt` isn't covered.** |
| TextField | RN `TextInput` | 9 files (forms, search, chat) | S | See below |
| BottomSheet | `@gorhom/bottom-sheet` | `Sheet.tsx`, root `_layout.tsx` | L | `nitro-ui-navigation` already has native sheets (`sheetAllowedDetents`); prefer those |

**`TextField` and NitroUI's `TextInput` gap.** NitroUI's own `TextInput` lacks most of what NativewindUI's forms need (see [nitro-ui-css](../nitro-ui-css)). react-native-nitro-ui's `TextField` has:
- `keyboardType`, `secureTextEntry` and `returnKeyType`;
- `autoCapitalize`, `autoCorrect`, `maxLength` and `editable`;
- `onFocusChange` and `onSubmitEditing`.

It has no autofill (`textContentType`/`autoComplete`), no placeholder colour and no text font or colour props. So porting `TextField` (S) would cover most of that gap without patching NitroUI. Autofill and text styling would still need adding, in the fork or upstream.

**Suggested order for NativewindUI:** Switch, Progress, Slider and SegmentedControl first: small, one NativewindUI file each, and together they prove the shared host on both platforms. Then TextField, Picker, DatePicker, Menu and Dialog. Last, ContextMenu, and BottomSheet only if `nitro-ui-navigation`'s sheets fall short. Popover, Tooltip, Form, ListItem, Chip, IconButton, Stepper and ButtonGroup aren't needed by NativewindUI today.

## Blur

NativewindUI uses `expo-blur` in `Card.tsx`, `Toolbar.tsx` (both through `styled(BlurView)`) and `chat-ios.tsx`, passing only `intensity`. react-native-nitro-ui has no blur. There are three NitroUI options:

- **`MaskedView`** (`nitro-ui-renderer`) can't make a blur. It applies an alpha mask to its own children:
  - iOS: the first child becomes the container's `UIView.mask`;
  - Android: a `DST_IN` layer composites the first child over the rest.

  It never samples what's behind the view, which a backdrop blur needs. It could shape a blur, for example fading a blur out with a gradient mask. On iOS, though, Apple documents that a mask on an ancestor of a `UIVisualEffectView` makes the effect render incorrectly, so the mask would have to go on the effect view itself (not checked).
- **`nitro-ui-glass`** already wraps `UIVisualEffectView` on iOS, but with `UIGlassEffect` (iOS 26 Liquid Glass). On Android it's a plain view. A blur view is the same pattern with a `UIBlurEffect`, plus a `UIViewPropertyAnimator` fraction for `intensity`, which is how `expo-blur` does it.
- **[`nitro-blur`](https://github.com/lauridskern/nitroverse)'s `BlurEffectView`** has the iOS effect code and an Android GPU blur, but as a React Native Hybrid View. Its views would need the same NitroUI wrapping as react-native-nitro-ui's.

`expo-blur` on Android only blurs when `experimentalBlurMethod` is set, which NativewindUI doesn't set. So on Android, NativewindUI's blur is already a translucent tint, which a NitroUI `View` with a translucent background reproduces. Only iOS needs a native view. That's a small new view in the `nitro-ui-glass` pattern, less work than porting `nitro-blur`.

## Plan

Three ways to do it:

1. **Fork** the components NativewindUI needs into a NitroUI package (this repository could become it). Copy each content file, write new specs, a NitroUI host and wrappers. This is the fastest start, but every upstream fix has to be carried by hand.
2. **Adapter package** that compiles upstream's Swift and Kotlin unchanged. This isn't possible today: in all 16 SwiftUI components, the content shares a file with the Nitro 0.37 Hybrid View class, which won't compile against Nitro 1.0. The Android files mix the content with `ThemedReactContext` constructors in the same way.
3. **Upstream split.** Propose to react-native-nitro-ui that each component's model and content move to their own files, and that the host's sizing sits behind a small protocol (report-to-engine for Fabric, measure-callback for NitroUI). A NitroUI package could then compile the shared files by path from SwiftPM and Gradle. The library's rules ("Host the real control", "Yoga owns layout") don't conflict with this, but the maintainer's interest is unknown.

Recommendation: start with 1 for Switch, Progress, Slider and SegmentedControl, to prove the host, measure callback and Android Compose build on a device. Meanwhile raise the three NitroUI gaps with Margelo, and 3 with react-native-nitro-ui's maintainer. If 3 lands, the fork becomes an adapter.

NitroUI changes to ask for:
1. Make `LayoutNode.init(measure:)` public on iOS (the C API works around it).
2. Export `requestLayout` (`RootLayoutContext`) from `nitro-ui-renderer`.
3. Let a module enable Compose and raise compileSdk on Android.

## Reproducing

```sh
git submodule update --init
npm install            # typescript, for parsing specs
scan/run.sh <nativewindui checkout> out
```

[`scan/run.sh`](scan/run.sh) runs both scans and writes `out/inventory.md`, `out/inventory.json`, `out/nativewindui.md` and `out/nativewindui.json`. The NativewindUI checkout can be `../nitro-ui-css/nativewindui` (private; PR #222 at `c9aec69`).

- [`scan/inventory.mjs`](scan/inventory.mjs) `<react-native-nitro-ui> <out>` parses each component's `*.nitro.ts` with the TypeScript compiler and lists its Swift and Kotlin files. With comments removed, it counts references to React Native, the sizing engine, the hosts, presentation, SwiftUI and Compose.
- [`scan/nativewindui.mjs`](scan/nativewindui.mjs) `<nativewindui> <react-native-nitro-ui> <out>` maps NativewindUI's imports to react-native-nitro-ui components. It counts JSX props and call options, and splits props by whether the wrapper has one with the same name. Props passed through a `{...props}` spread aren't seen.
