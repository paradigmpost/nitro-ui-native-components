# Handoff

Notes for whoever picks this up. The [README](README.md) has the findings. This file covers how far they can be trusted, what was not checked, and where to look.

## How the findings were produced

- Nothing was built or run. No NitroUI app, no react-native-nitro-ui build, no device. Everything comes from reading source:
  - react-native-nitro-ui `v0.9.2` (`589733b6`, the submodule) and its `docs/DESIGN.md`;
  - [margelo/nitro-ui](https://github.com/margelo/nitro-ui) at `5a77853` (its 0.2.0 packages): `nitro-ui-renderer`, `nitro-ui-glass`, `nitro-ui-runtime`, `nitro-ui-cli` and `nitro-ui-layout`;
  - NativewindUI's Nativewind v5 PR (#222) at `c9aec69`.
- The two scans in `scan/` produce every count in the README.

## How solid each claim is

**Checked in source:**

- NitroUI view shape (`view`, `layoutNode`, `parentReference`, `gestureRecognizers`, child methods) and spec syntax (decorated class extending `View`), from `nitro-ui-glass`'s specs, Swift and generated `HybridNativeLiquidGlassViewSpec.swift`. React Native Nitro's shape is from react-native-nitro-ui's generated `HybridNitroUiSwitchSpec.swift`.
- `LayoutNode.init(measure:)` is `internal` on iOS (`nitro-ui-renderer/Sources/NitroUIRenderer/LayoutNode.swift`). `NLSetMeasureCallback` is in NitroLayout's public C header. `ViewState(view, measure)` and `LayoutNode.Measure` are public on Android.
- Layout runs from JS: `NitroRendererHostConfig.ts`, `performLayout` → `nitroLayout.NLSolve`, scheduled by `requestLayout` in a microtask. `RootLayoutContext` isn't exported, and the renderer's `exports` map only allows `.` and `./hybrids`.
- Setters then `view.afterUpdate()` per commit (`NitroRendererHostConfig.ts` around line 400).
- Module Kotlin is compiled into the runtime library through `apply(from = android/nitro-ui.gradle | android/build.gradle)` (`nitro-ui-runtime/android/build.gradle.kts`). The runtime's compileSdk is 36, its Kotlin is 2.2.0, and it has no Compose plugin. `NitroActivity` extends `AppCompatActivity`.
- react-native-nitro-ui's Android build applies the Compose compiler plugin and needs compileSdk 37 (`android/build.gradle`).
- In all 16 components with SwiftUI content, the content shares a file with the Hybrid View class (`scan/inventory.mjs`, `swiftUIContent`).
- iOS React Native lookups: `NSClassFromString("RCTSurfaceTouchHandler")` in BottomSheet and ContextMenu, and `RCTViewComponentView` in ContextMenu.
- `MaskedView`: iOS sets the first child as `view.mask` (`HybridMaskedView.swift`); Android composites with `PorterDuff.Mode.DST_IN` (`MaskedViewGroup.kt`).
- `TextField`'s props, from `src/components/TextField/TextField.nitro.ts`. `Dialog` has no text input (`Dialog.nitro.ts`).

**Assumed, not checked:**

- That synchronous measurement in the measure callback is safe with SwiftUI, and gives the same sizes as react-native-nitro-ui's reports:
  - iOS: `UIHostingController.sizeThatFits(in:)`;
  - Android: measuring the `AbstractComposeView` before it has a window. React Native's host refuses to measure a detached Compose view (DESIGN 3.2), and NitroUI may measure before attach too.
- That a Nitro 1.0 HybridView can own a `UIHostingController` and attach it to the nearest view controller (`needsContainment`) inside NitroUI's view controllers. The responder-chain walk should find NitroUI's `CustomViewController`.
- That presenting from a separate window (`NitroUiPresentation`) works under NitroUI's window scene setup.
- That the event-count handshake needs no change. NitroUI calls JS from native synchronously on the main thread, so events and writes no longer interleave across threads.
- That Compose works in NitroUI's view tree: lifecycle owners come from `AppCompatActivity`, but NitroUI's fragments and view recycling weren't read for composition-disposal hazards.
- The effort sizes (S, M, L, and 1 to 2 weeks for the shared host) are guesses.
- The Apple documentation note about masks on `UIVisualEffectView` ancestors is from memory and wasn't re-read.
- The `nativewindui.mjs` prop comparison is by name only. A prop with another name may still be covered, and spreads (`{...props}`) are invisible.

## Revisited on devices: the Switch spike

The fork's `feat/nitro-ui` branch (on top of the Nitro 1.0 port, see
[nitro_v1_upstream_handoff.md](nitro_v1_upstream_handoff.md)) hosts react-native-nitro-ui's Switch
in NitroUI. The model and SwiftUI/Compose content moved to `shared/`, which the React Native
library still compiles. `packages/nitro-native-controls` is the NitroUI package. It was tested in
NitroUI 0.2.1's own example app, as a workspace package (`scripts/sync-to-nitro-ui.sh`), with a
Controls screen as the start screen.

- iOS: MacBook, Xcode 27.0, simulator `nitro-ui-agent` (iPhone 16, iOS 27.0).
- Android: Linux, emulator `nitro-ui-agent` (Pixel 6, Android 16), on port 5580.

**Verified:**

- **Synchronous measurement works on iOS.** `UIHostingController.sizeThatFits(in:)` runs inside
  NitroUI's layout pass, through the public `NLSetMeasureCallback`. It gives 61×28 pt, the native
  iOS 26+ switch size, with no sizing engine, cache or fallback.
- **On Android, the Compose content measures to 52×48 dp.** That's the size react-native-nitro-ui
  declares for its switch.
- **The event-count handshake needs no change.** Real taps (XCUITest on iOS, `adb input` on
  Android) flip a controlled switch, and JS sees each change. A switch whose handler rejects every
  change reverts, uncontrolled switches toggle, and a disabled one ignores the tap. Tint, disabled
  style and `accessibilityLabel` apply on both platforms.
- **Compose works in NitroUI's Android view tree.** The lifecycle owners from its activity are
  enough, and Material 3 Expressive with dynamic colour renders.
- **Relayout without the unexported `requestLayout` works.** A JS commit runs NitroUI's layout
  (`resetAfterCommit`). So native can ask for one through a callback (`onNativeSizeChange`), and
  the wrapper re-renders. That costs one React render.

**Disproven, and handled:**

- **A `ComposeView` can't be measured before it has a window** ("Cannot locate
  windowRecomposer"), and Android's own measure pass reaches it before NitroUI attaches it. The
  NitroUI host measures it only once attached. Before then it answers with the last size it knew,
  then measures on attach and asks for a new layout.

**Still assumed:**

- Containment (`needsContainment`) and presenting from a separate window under NitroUI's window
  scenes: the Switch uses neither. Dialog, Menu and Picker will test them.
- Composition disposal when NitroUI recycles or moves views: the Switch screen is static.

**Found and fixed: the Android first-frame stall.** It was first seen once with the Switch alone.
With all four controls on screen, every launch stalled: the window stayed `DRAW_PENDING`, nothing
drew and touches went nowhere, with an idle main thread and no error. The cause is NitroUI's
splash-screen check (`HybridWindow.shouldKeepSplashScreen`). It holds the splash screen while any
view in the tree has `isLayoutRequested` set, and it walks into Compose's internals. There,
`AndroidComposeView` adds a 1×1 helper `View` that it never lays out, so the flag never clears and
the splash screen never goes. The NitroUI Compose patch (commit 1, below) now ignores a requested
view whose parent is settled: a request always propagates to the root, so no traversal would reach it. Before the patch,
the Controls screen stalled on 5 of 5 launches; with it, 0 of 5. The Home screen, which has no
Compose, never stalled. Every NitroUI app that hosts Compose would hit this, so the fix belongs with enabling
Compose.

## Progress, Slider and SegmentedControl

Same pattern as the Switch: the shared model and content are in `shared/`, and the NitroUI views are
in `packages/nitro-native-controls`. SegmentedControl draws with Button's label styles and shapes,
so Button's model and content moved to `shared/` too, along with the icon helpers. Shared Kotlin
now finds drawables itself instead of using React Native's `ResourceDrawableIdHelper`.

**Verified on Android** (emulator, `adb input` taps):

- The linear Progress fills the offered width. Circular determinate and indeterminate indicators
  draw, and tint applies.
- Tapping the Slider at 0.75 sets the controlled value to 0.75 (on its 0.25 steps), and the Progress
  bound to it follows. The disabled Slider draws disabled at its `defaultValue`.
- Tapping a segment selects it, and JS sees the index.
- **A size change from a prop works.** Swapping the second SegmentedControl's options for a longer
  label widens it, and the red bars on either side still touch it. Compose applies new state only at
  its next frame, so the host measures again after that frame
  (`NitroComposeControlHost.noteSizeMayHaveChanged`). If the size moved, it marks the layout node
  dirty and asks JS for a commit.

**Verified on iOS** (Mac simulator, XCUITest probes with real taps, typing and drags, in
`nitro-ui/example/NitroNativeControlsProbe.swift`):

- Progress draws at 25% and follows the Slider. Dragging the Slider's thumb sets 0.75, on its 0.25
  steps. The disabled Slider is disabled at 0.5.
- Picking "Long labels" sets segment 2. The second SegmentedControl widens from 64 to 340 pt and
  stays between its bars.

**NitroUI patch for Compose** (local branch `local/compose-runtime` in `../nitro-ui`, three
commits, 11 files). It was first written on `v0.2.1`, which is kept as `local/compose-runtime-0.2.1`.
For NitroUI 0.3.0 the same commits are cherry-picked, unchanged, onto `feat/letter-spacing`
(NitroUI `main` plus a `letterSpacing` prop on `Text`, meant for upstream). 0.3.0 needed nothing
more: no other module builds against compileSdk 36. The branches are also pushed to the Mac's bare
repo, `mac` in `../nitro-ui`.

1. The runtime library applies the Compose compiler plugin and builds with compileSdk 37. The
   example app and the CLI's starter template get the plugin version and compileSdk 37. The
   splash-screen check stops waiting on views no traversal will reach (the first-frame stall above).
2. AGP 9.2.1 and Gradle 9.4.1 (React Native 0.88's versions), because Compose 1.12 and Material 3
   1.5 require AGP 9.1 or newer. NitroUI's Gradle plugin moves to the same AGP. Its
   `gradle.properties` get `android.builtInKotlin=false` and `android.newDsl=false`, as React
   Native's do.
3. The runtime script reaches its source sets through AGP's DSL interface: under AGP 9 the indexed
   accessor casts to a type AGP no longer returns.

The alternative is older Compose and Material 3, which needs no NitroUI change but would draw the
controls differently from react-native-nitro-ui.

## Checkbox, TextField, Picker, DatePicker, Menu, ContextMenu and Dialog

All 11 playground components now run in NitroUI's example app on Android, with real input.
`nitro-ui/example/ControlsScreen.tsx` has a row for each. The red bars on
either side of a control show its measured box.

**What sharing took, beyond moving files.** Where a React Native host class held UI or logic, the
logic moved into a shared class the host delegates to: `PickerUi`, `DatePickerUi` and `MenuUi`
(Compose state and composables), and `ContextMenuController` and `DialogController` (UIKit
interaction and presentation). Generated Nitro types stay out of shared code. Menu rows and dialog
actions are read into `MenuRowData` and `DialogActionData`, and each host maps its own generated
type into them. Shared Kotlin finds the library's drawables by name: in NitroUI it compiles into the
runtime library, whose `R` is in another package. The React Native library still compiles, and its
221 Android unit tests pass.

**Verified on Android:**

- **Checkbox:** a controlled checkbox reports to JS; the uncontrolled one toggles; the disabled one
  ignores taps. A label that grows when checked widens the control.
- **TextField:** `focus()` through a ref opens the keyboard. Typing reaches JS, return submits and
  blurs, and `maxLength` cuts at 5. A multiline field grows line by line while typing, with no
  React commit behind it. On Android this works because Compose's `requestLayout` on the host now
  triggers the post-frame size check. `autoCorrect={false}` reaches the IME as `NO_SUGGESTIONS`.
- **Picker:** the dropdown opens in a popup window anchored to the field, and a pick reaches JS.
  The radio group and the wheel work.
- **DatePicker:** a pick on the inline calendar reaches JS. The compact date and time fields open
  Material's dialogs in their own windows, and OK reports the new instant.
- **Menu:** opens in a popup with plain rows, a checked submenu group and a destructive section.
  `onOpen`, `onClose` and `onSelect` reach JS. The split button runs its primary action, and its
  chevron opens the menu.
- **ContextMenu:** a container NitroUI lays the children out in. A tap on a child still counts. A
  long press opens the menu at the finger, and the child's press is cancelled. A pick reaches JS.
- **AlertDialog and ConfirmationDialog:** each opens in its own window. A choice reports the action,
  then the close. The back gesture closes it without reporting an action.

**Verified on iOS** (the same probes):

- **Checkbox:** the controlled checkbox reports to JS. The uncontrolled square one toggles, and the
  disabled one doesn't. The growing label widens the control from 74 to 295 pt.
- **TextField:** the ref's `focus()` raises the keyboard. Typing "hello" and return reaches JS,
  submits and blurs. `maxLength` keeps "abcde". The multiline field grows from 22 to 88 pt over four
  lines, and the field under it moves down. This works through `requestRelayout`, with no commit
  behind the size change.
- **Picker:** the menu opens with the three options, and the current one is selected. A pick
  reaches JS, and the picker widens from 97 to 226 pt for the longer title.
- **DatePicker:** the compact field opens its popover from the containing view controller. Picking
  the 24th reaches JS. **This settles the containment assumption on iOS.**
- **Menu:** opens with its rows and SF Symbols, and a pick reaches JS.
- **ContextMenu:** a long press opens UIKit's menu (`onOpen`), and the card's tap isn't counted. A
  pick reaches JS, then the close.
- **AlertDialog and ConfirmationDialog:** each opens in a window of its own above the app's.
  "Discard" and "Mail" report the action, then the close.
- **The inline DatePicker** ends above the heading under it (calendar bottom at 421.7 pt, heading
  at 454.3 pt).

**Found on iOS and fixed:**

- **The inline DatePicker was measured short** and drew about 70 pt over the controls below it. A
  graphical `DatePicker` settles at another height once it is laid out in its box and in a window,
  and NitroUI has no way to notice. `NitroControlHost` now measures again on the next turn after a
  new box or a window. If the size moved, it asks for a layout, as react-native-nitro-ui's host does
  after `layoutSubviews`.
- **The confirmation sheet opened off screen.** The dialog's anchor was `position: 'absolute'` with
  no insets, which puts it at the parent's origin: here, the top of a scrolled list. On iOS 27 an
  action sheet with a source is presented as a popover pointing at that source. The anchor is now a
  0×0 view in flow, where the dialog is declared.

**Not verified on iOS:** the radio and wheel Pickers, which render but have no probe, and
DatePicker's wheel variant.

**Test-harness lessons** (all handled in the probe and `verify-ios.sh`):

- SwiftUI's slider doesn't jump to a tapped point; drag its thumb.
- An adjustable element is reported to XCUITest as `Other`, not `Slider`, as in
  react-native-nitro-ui's own tests.
- NitroUI's floating tab bar takes taps meant for content under it. `reveal()` scrolls targets
  clear of it.
- A focused field keeps the keyboard up into the next test, so each probe relaunches the app.
- `xcodebuild` can stay up after a test has reported, re-resolving the package graph indefinitely.
  The script ends it once the result line is in.

**To rerun on the Mac** (after `git push mac feat/nitro-ui` on Linux). The script syncs the package
into the NitroUI checkout, restarts its dev server and builds the app. It then runs each named probe
from react-native-nitro-ui's UI-test target:

```sh
cd ~/git/paradigmpost/react-native-nitro-ui && git fetch && git reset --hard origin/feat/nitro-ui
nitro-ui/scripts/verify-ios.sh ~/git/paradigmpost/nitro-ui 5EE8FEDF-6A67-41EC-8163-2D987541A740 \
  testSwitch testProgressSliderSegments testCheckbox testTextField testPicker testPresentations
```

It restarts the dev server every time on purpose. A server started before a spec was added serves
a bundle that imports the missing module. On Android that shows as "'import' statement requires
module mode"; on iOS the screen stays black with "1 Error".

**Assumptions this settled:**

- **Presenting from NitroUI works on Android.** Compose popups and dialogs take the host's window
  token and draw in windows of their own, as they do under React Native.
- **NitroUI tells a removed view nothing.** Its `View` spec has no teardown call. So presentations
  close when their host leaves the window: `onWindowChange` on both hosts, and on Android the
  composition is disposed on detach.
- **Containers work.** A `NitroViewGroup` subclass takes children from NitroUI. Each child's tag
  must hold a `ViewState`, so the menu's Compose host carries an unbound one with a 0×0 frame.

## TextField: look, autofill and submit behaviour

`f235a606` and `7554316b` in the submodule. These props are added to this package, not to NitroUI.

**The new props:**
- **Look:** `color`, `placeholderTextColor`, `fontSize`, `fontWeight` and `textAlign`. They use NitroUI `Text`'s units and weights: points on iOS, sp on Android; `regular`, `medium`, `semibold` and `bold`, with React Native's numeric weights mapped to the nearest. Font size follows the system text size.
- **Autofill:** `textContentType` on iOS and `autoComplete` on Android, with React Native's names. As in React Native, either one is enough; the JS side translates it for the other platform.
- **Return key:** `submitBehavior` (`submit`, `blurAndSubmit`, `newline`), plus `blurOnSubmit` and `enterKeyHint` as React Native's aliases.

**Details:**
- The shared model fields default to `nil`/`null`, so the React Native library behaves as before.
- On Android, the field's decorator now fills its width, and a single line's inner text is aligned as a whole. Compose's single-line field is only as wide as its text, so `textAlign` alone did nothing.
- Custom font families, `clearButtonMode` and `selectionColor` are not covered.

**Verified:**
- **Android emulator** (adb typing, `dumpsys input_method`):
  - The look applies to the text and the placeholder.
  - The email keyboard and the Send action come from `enterKeyHint`, and the field registers for autofill.
  - `submit` reports the text and keeps focus.
  - A multiline field with `blurAndSubmit` gets a Done key; Done submits and gives up focus.
- **iOS simulator:** a new probe, `testStyledTextField`:
  - `submit` keeps the keyboard up;
  - the multiline field submits on return without inserting a newline, and dismisses the keyboard;
  - screenshots show the look (`/tmp/probe-styled-*.png` on the Mac).
- **The React Native library:**
  - 221/221 Android unit tests pass.
  - Its iOS example, which hosts the probe, builds with the changed shared Swift.

**To run the iOS probe:** the Mac has no `node` on SSH's `PATH`; use asdf's.

```sh
export PATH=$HOME/.bun/bin:/opt/homebrew/bin:$HOME/.asdf/shims:$PATH NODE_BINARY=$HOME/.asdf/shims/node
PROBE_TEST=testStyledTextField nitro-ui/scripts/run-ui-probe.sh 5EE8FEDF-6A67-41EC-8163-2D987541A740
```

The probe needs the example app to start on the Controls screen. In the Mac's `nitro-ui` checkout, nitro-ui-css's prototype makes its own screen the start route, so switch `initialRouteName` back to `Controls` first.

## Open questions

- Will Margelo accept the three NitroUI changes: a public measure init, exported `requestLayout`, and Compose plus compileSdk 37 for modules? Without the third, Android needs older Compose and Material 3, which changes the controls.
- Would react-native-nitro-ui's maintainer take the content and host split (plan option 3)? The repo's AGENTS.md and DESIGN.md describe a strict, test-heavy process, so a split would need their harness to stay green.
- Is `Host` (one shared Compose composition on Android) worth porting? NitroUI's per-view cost on Android is unmeasured.
- BottomSheet: port it, or use `nitro-ui-navigation`'s sheet presentation? The second avoids an L-sized port.
- `Alert.prompt`: neither react-native-nitro-ui's `Dialog` nor NitroUI has a text-input alert.

## Where to look

**react-native-nitro-ui (`v0.9.2`):**
- `docs/DESIGN.md`: sections 3.2 (hosting), 3.3 (props), 3.5 (handshake), 3.6 (sizing) and 3.9 (children and presentation).
- `ios/core/NitroSwiftUIHost.swift`: `measureFittingSize()` and `fittingSizeProposal` are what a NitroUI measure callback would call. `attachToContainerIfNeeded()` handles containment.
- `android/src/main/java/com/margelo/nitro/nitroui/core/NitroComposeHost.kt` (950 lines): composition strategy, measure guards and sizing listeners.
- `cpp/NitroUiSizingEngine.cpp`, `cpp/NitroUiIntrinsic.hpp` and `scripts/patch-nitrogen.mjs`: everything that NitroUI's synchronous layout makes unnecessary.
- `ios/components/Switch/HybridNitroUiSwitch.swift`: the reference component, with model, content and Hybrid View in one file.

**NitroUI (`5a77853`):**
- `packages/nitro-ui-glass/`: the template for a NitroUI view package (`Package.swift`, specs, Swift, Kotlin, `registerView`).
- `packages/nitro-ui-renderer/Sources/NitroUIRenderer/Components/HybridLabel.swift`: a self-measuring view.
- `packages/nitro-ui-renderer/src/components/TextInput/TextInput.tsx`: how a view asks for relayout.
- `packages/nitro-ui-cli/src/nativeModules.ts`: the `bare` and `nitro-core` checks.
- `packages/nitro-ui-cli/skills/nitro-ui-native-code/SKILL.md`: Margelo's own guide to writing NitroUI views.

## NitroUI 0.3.0

`nitro-native-controls` now targets NitroUI 0.3.0 (`932b7258` in the submodule). 0.3.0 pins the
same `nitro-core`/`nitrogen` nightly and React 19.3.0 as 0.2.1. It was checked on the Android
emulator against `local/compose-runtime`: the controls screen renders and the Compose controls draw.

## One package per control (2026-12-03)

`nitro-native-controls` is split, as rn-primitives publishes its primitives: twelve packages under
`packages/nitro-native-controls-*` in the submodule, each its own Nitro module. The scripts and the
example screen moved to `nitro-ui/` at the submodule's root (`nitro-ui/scripts/sync-to-nitro-ui.sh`
copies every package in and adds each to the example app).

- `@nitro-native-controls/core` (module `NitroNativeControls`): the JS hooks (`useControlled`,
  `useRelayout`, the menu rows), the Android host (`NitroComposeControlHost`), the shared Kotlin
  several controls use (icons and drawables, Button's content, the menu rows, Picker's content) and
  the drawables, and `setMaterialTheme` (react-native-nitro-ui's, ported; its spec gives the module
  the hybrid object Nitrogen requires). `host/apple/NitroControlHost.swift` is here but not
  compiled by the core.
- `@nitro-native-controls/<control>` (module `NitroNative<Control>`, namespace `native<control>`):
  checkbox, context-menu, date-picker, dialog, menu, picker, progress, segmented-control, slider,
  switch, text-field. Each has its spec, Hybrid View (Swift and Kotlin) and component.
- **iOS:** every control's module compiles its own copy of the host and `shared/apple/core`, linked
  in through `apple/`, plus the shared SwiftUI content it uses (Menu also compiles Button's;
  ContextMenu Menu's and Button's). Separate Swift modules keep the copies apart, and the core holds
  no process-wide state (each control owns its presentation counter), so no shared Swift had to
  become public, which would have changed the React Native library's sources.
- **Android:** NitroUI compiles every module's Kotlin into one runtime library, so shared Kotlin is
  compiled once: the core's `android/shared` links it, and each control's `android/shared` links
  only the files that control alone uses. The Hybrid Views import the host from
  `com.margelo.nitro.nativecontrols`.
- A Nitro module can't use another's types, so ContextMenu's spec declares the same `NativeMenuRow`
  struct as Menu's, and its Swift converts its own rows to the shared `MenuRowData`.
- The links (`apple/*`, `android/shared*`) point into `shared/` and the core; the sync copies their
  targets (`rsync -L`), and publishing would need to do the same.

Checked on 2026-12-03:
- iOS simulator (`nitro-ui-agent`, iOS 27): built with all twelve modules; NativewindUI's playground
  (nitro-ui-css) showed toggle, slider, picker, date picker, segmented control, progress, text
  fields, the context menu (opened by a long press) and an alert.
- Android emulator (`nitro-ui-agent`, Android 16): built with no duplicate classes; the same routes,
  and the context menu opened.

`@nitro-native-controls/pressable` (`packages/nitro-native-controls-pressable`, JS only, no Nitro
module) is React Native's Pressable on NitroUI, moved from `@nitro-primitives/host` with what it is
built from: press handling (the iOS press-in delay and tap recognizer, nested-press arbitration), the
ref instance (`measure()`), `onLayout`, `hitSlop`, `pointerEvents` and the view-level types. Host's
View, Text and Image build on it; the primitives, nitro-ui-css's `react-native` shim and our
react-native-css fork use its Pressable directly. Its press and hitSlop tests are in `test/` (run
from a checkout with Rolldown, e.g. nitro-primitives' `pnpm test:host`). Checked on 2026-12-03 on
the iOS simulator and the Android emulator: the playground's buttons, checkbox and dropdown menu.
