# Handoff: react-native-nitro-ui on Nitro 1.0 (for upstream)

The port of [react-native-nitro-ui](https://github.com/dannyhw/react-native-nitro-ui) from Nitro
0.37 to Nitro 1.0, meant as a pull request to its maintainer. It lives on the submodule's branch
`chore/nitro-v1`, 13 commits on top of upstream `main` at `8e3efcc0` (not on the `v0.9.2` tag the
feasibility study read). Nothing is pushed to GitHub. A copy is on the MacBook (see "Where the
code is").

The work was done against `nitrogen` and `react-native-nitro-modules`
`1.0.0-alpha.nightly.138.g43e09c161101` (Nitro's `v1` branch), the day before 1.0 was due to be
stable.

## What changed

**Specs and codegen**

- All 25 `*.nitro.ts` files are 1.0 specs: `@Apple(...)` / `@Android(...)` on an
  `export declare class X extends HybridView` (or `HybridObject`), plus
  `export * from '#nitro/X'`. The old `Props`/`Methods` interfaces are folded into the class.
  The `NitroUiIntrinsicProps` mixin is inlined, because a declared class can extend only
  `HybridView`.
- `nitro.json` uses the 1.0 schema. Native classes are named by the decorators, not by
  `autolinking`. `package.json` maps `#nitro/*` to `nitrogen/generated/shared/javascript/*.cjs`.
- `NitroUiCore` and `NitroUiMaterialTheme` gained `constructor()` and are made with `new`
  (1.0 has no `createHybridObject`).
- Fabric names are namespaced now (`nitroui.NitroUiSwitch`). The sizing engine strips the
  prefix in one place (`NitroUiSizingEngine::specNameOf`). Swift, Kotlin, the harness and the
  tests keep using the bare names.
- `Form`'s internal `nuiContentOffsetY` is `number`, not `number | null`. The wrapper always
  sent a number, and a Swift variant can't be read from C++ without a compiler round trip.
- Decorators need `parserOpts: { plugins: ['decorators'] }` in Babel (library, example). An app
  that compiles the library's source needs the same. Nitro's own example does this.

**JS**

- The wrappers render the components nitrogen generates (`NitroUiSwitchComponent`, ...). The
  hand-kept `*Config.ts` view configs and `viewConfigs.test.ts` are gone.
- 1.0 passes callbacks as plain functions, not `{ f }`. Optional props accept `undefined` but
  not `null`, and React Native sends `null` for a removed prop. So `useStableCallback` always
  returns one stable function, a no-op without a handler.

**C++** (`cpp/`)

- Props hold platform types now (`swift::String` on Apple, JNI refs on Android).
  `NitroUiIntrinsic.hpp` reads the sizing key from either. The Apple overload is a template,
  because the patched component header includes it before the module's Swift header. The
  key-changed check compares prop identity.
- `NitroUiPropsCompat.hpp` and that part of `patch-nitrogen.mjs` are gone; 1.0 fixes it
  upstream.
- `Promise` is a value type; generated structs have no default constructor.

**Android**

- Callback props are `Callback<...>?`; `core/NitroUiCallbacks.kt` adapts each to the lambda the
  control already stores.
- Every implementation has `companion object : HybridXSpec.Companion`.
- The hand-written view managers no longer call `beforeUpdate`/`afterUpdate`: 1.0's state updater
  does, in JNI. Their names are namespaced.

**iOS**

- Built through SwiftPM: a `Package.swift` whose generated section nitrogen keeps up to date.
  The podspec is a stub React Native's CLI uses for discovery. `package.json` has
  `swiftpmConfig`.
- `cpp/core` (the header-only `NitroUiSizing` / `NitroUiPerf` the Swift hosts call) is its own
  target, `NitroUiNative`, so Swift can import it. The two Objective-C files moved to
  `cpp/apple/`, since a Swift target can't hold them.
- Callback props are `(any Callback<...>)?`; `core/NitroUiCallbacks.swift` adapts them. The views'
  initializers throw, as the spec base's does.
- **The Swift target builds in Swift 5 language mode.** nitrogen defaults to Swift 6, whose strict
  concurrency checking reports 116 errors in the views. Moving them is separate work: it touches
  threading that the device tests guard.
- The example left CocoaPods (`npx react-native spm add --deintegrate`) and targets iOS 16,
  Nitro 1.0's floor. A comment-only `ios/Podfile` stays for CLI discovery, as in Nitro's example.
  The README's requirements table says iOS 16.
- `@react-native-community/slider` and `@react-native-harness/ui` ship no `Package.swift`. The
  output of `react-native spm scaffold` is kept as bun patches. The slider's scaffold also needed
  `-DFOLLY_CFG_NO_COROUTINES=1 -DFOLLY_HAVE_CLOCK_GETTIME=1` (React Native's CocoaPods helper
  passes them, its scaffolder doesn't) and two imports by module path. Worth reporting to React
  Native.
- A library-level `react-native.config.js` declares `componentDescriptors: []` for Android.
  Without it the CLI's scan of the package root, which holds the example, follows SwiftPM's
  `example/ios/build/generated/autolinking/libs/NitroUi` link back to the root and never ends.
  The CLI computes this from the library's own config, so an app-level override doesn't help.

**Tooling**

- `patch-nitrogen.mjs` patches both platforms' component headers (1.0 generates one per platform)
  and matches the module-prefixed Objective-C class. Its tests use fixtures from raw 1.0 output.
- `nitrogen-check.mjs` regenerates inside a temp copy of the package: nitrogen 1.0 refuses to
  write `#nitro/*` modules outside the package that maps them.
- The registry no longer writes `nitro.json` or view configs. It checks each spec's decorators
  against the component manifest (`checkSpecDecorators`), and nitrogen's `hybrid-classes.json`
  for undeclared classes.
- `app-stamp` reads the Apple class list from `hybrid-classes.json`.
- builder-bob: the `module` target uses the repo's Babel config (`configFile: true`) and
  `esm: false`. A nested `{"type":"module"}` package.json would hide the `#nitro/*` imports. The
  `custom` target no longer cleans `nitrogen/`, which raced with the type build.
- The bench probe module (`bench/modules/bench-probe`) is a 1.0 spec too.

## What is verified

| Where | What |
| --- | --- |
| Linux | Library Jest: 27 suites, 245 tests pass. Tooling vitest: 80 files, 2,035 tests pass. |
| Linux | `nitrogen:check` (no drift, 734 files; goes red on a hand edit), `registry:check`, `autolinking:check`, `readme:check`, `format`, `prepare` pass. |
| Linux | Android: `:react-native-nitro-ui:assembleDebug` (Kotlin and C++, arm64) and the bench probe build. |
| MacBook (macOS 27.0, Xcode 27.0) | The example builds for the simulator through SwiftPM with no errors. |
| MacBook, simulator iPhone 16 / iOS 27.0 | The app launches and renders the Switch screen: SwiftUI toggles at their sizes, tint and disabled styles applied. The only JS warning is React Native's `SafeAreaView` deprecation, which the example already had. |

**Not checked:** any interaction (taps, typing, controlled values), the other screens, Android on
a device or emulator, upstream's harness, real-input and bench gates, a release build.

## What is open

1. **Upstream's CocoaPods tooling** has no SwiftPM replacement: `lock:check`
   (`sync-example-lock.mjs`, fails now), `pod-install.mjs`, the iOS path of `build-app.mjs`, the
   doctor's CocoaPods check and the release preflight. This is the maintainer's design to choose.
2. **`publint`** fails: the output is ESM in a CommonJS package. `"type": "module"` would fix it
   but breaks `eslint-rules/*.js` and `scripts/harness-run-state.js`, which are CommonJS.
3. **`api-extractor`** fails: nitrogen's generated `.d.cts` files point at the `.ts` specs.
4. **Swift 6** language mode for the views (see iOS above).
5. **After Nitro 1.0 is released:** move `nitrogen` and `react-native-nitro-modules` (library,
   example, bench, bench-probe) from the alpha nightly to `^1.0.0`, regenerate, run
   `nitrogen:check`.
6. **Docs:** `docs/DESIGN.md` and `docs/upstream.md` still describe 0.37. Several spec comments
   cite `nitro#1184` for the `T | null` rule, which 1.0's optional props partly change.
7. **Upstream's process** (AGENTS.md): their gates on both platforms, red proofs for new tests,
   and a task report. Commits follow their rule of not mentioning AI.
8. `typecheck` and `bench:typecheck` call `bun check`, which needs bun 1.4. The machines here have
   1.3.14, so they were run as plain `tsc` instead.

## Where the code is

- Linux: `react-native-nitro-ui/` (the submodule), branch `chore/nitro-v1`.
- MacBook: bare repo `~/git/paradigmpost/react-native-nitro-ui.git` (the submodule's `mac`
  remote) and its clone `~/git/paradigmpost/react-native-nitro-ui`. Push to `mac`, then
  `git fetch && git reset --hard origin/<branch>` in the clone.
- The upstream PR comes from the fork once `origin` is the fork and `upstream` is
  `dannyhw/react-native-nitro-ui`.

## Reproducing the iOS build on the MacBook

```sh
export LANG=en_US.UTF-8 LC_ALL=en_US.UTF-8   # pod deintegrate fails without it over SSH
export PATH=$HOME/.asdf/shims:$HOME/.bun/bin:/opt/homebrew/bin:$PATH
cd ~/git/paradigmpost/react-native-nitro-ui
bun install
cd example && npx react-native spm   # refreshes SwiftPM autolinking
cd ios && xcodebuild -project NitroUiExample.xcodeproj -scheme NitroUiExample \
  -configuration Debug -destination "id=<UDID of nitro-ui-agent>" \
  -derivedDataPath build/dd build
```

- If an `spm` command fails with `ENAMETOOLONG`, delete `example/ios/build` and run it again.
- Watchman on that Mac already watches the whole home directory, so Metro waits on that crawl.
  Run Metro with a wrapper config outside the repo that sets `resolver.useWatchman: false`.
- The dedicated simulator is `nitro-ui-agent` (iPhone 16, iOS 27.0).
