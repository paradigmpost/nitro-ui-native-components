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
the splash screen never goes. NitroUI patch 4 (below) ignores a requested view whose parent is
settled: a request always propagates to the root, so no traversal would reach it. Before the patch,
the Controls screen stalled on 5 of 5 launches; with it, 0 of 5. The Home screen, which has no
Compose, never stalled. Any NitroUI app that hosts Compose would hit this, so it's worth reporting
upstream regardless of this port.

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

**iOS: builds, not yet run.** NitroUI's example builds on the Mac with all four controls (Xcode
27.0). The probe for the new controls (`testProgressSliderSegments` in
`packages/nitro-native-controls/example/NitroNativeControlsProbe.swift`) is committed but hasn't
run: the Mac went offline. Once it's back:

```sh
# on Linux, in react-native-nitro-ui
git push mac feat/nitro-ui
# on the Mac
cd ~/git/paradigmpost/react-native-nitro-ui && git fetch && git reset --hard origin/feat/nitro-ui
packages/nitro-native-controls/scripts/sync-to-nitro-ui.sh ~/git/paradigmpost/nitro-ui
cd ~/git/paradigmpost/nitro-ui && bun run packages/nitro-ui-cli/src/cli.ts ios --root apps/example
# with the dev server running
cd ~/git/paradigmpost/react-native-nitro-ui && \
  PROBE_TEST=testProgressSliderSegments packages/nitro-native-controls/scripts/run-ui-probe.sh 5EE8FEDF-6A67-41EC-8163-2D987541A740
```

**NitroUI patch for Compose** (local branch `local/compose-runtime` in `../nitro-ui`, on `v0.2.1`,
four commits, 11 files):

1. The runtime library applies the Compose compiler plugin and builds with compileSdk 37. The
   example app and the CLI's starter template get the plugin version and compileSdk 37.
2. AGP 9.2.1 and Gradle 9.4.1 (React Native 0.88's versions), because Compose 1.12 and Material 3
   1.5 require AGP 9.1 or newer. NitroUI's Gradle plugin moves to the same AGP. Its
   `gradle.properties` get `android.builtInKotlin=false` and `android.newDsl=false`, as React
   Native's do.
3. The runtime script reaches its source sets through AGP's DSL interface: under AGP 9 the indexed
   accessor casts to a type AGP no longer returns.
4. The splash-screen check skips a requested view under a settled parent; see the first-frame stall
   above. This one isn't about building Compose; it's a NitroUI bug that Compose exposes.

The alternative is older Compose and Material 3, which needs no NitroUI change but would draw the
controls differently from react-native-nitro-ui.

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
