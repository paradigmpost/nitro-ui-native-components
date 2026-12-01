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
