# Android Editor (`apps/cesdk_android`)

```bash
cd apps/cesdk_android && ./gradlew build                     # library and examples
cd apps/cesdk_android_showcases && ./gradlew assembleDebug   # showcases and starter kits
./scripts/dev/install-android-sdk.sh                         # SDK essentials, once
./scripts/dev/setup-android-emulator.sh                      # template AVD cesdk-smoke-api34; AVD_NAME overrides it
```

- `**/strings.xml` is generated. Edit the TSVs in `scripts/localization/` instead, such as `mobile-editor.tsv`;
  the pre-commit hook runs `scripts/localization/generate.py` and stages the result.
- Generate Compose icons from SVG, from the repo root, with
  `kotlin scripts/icons/svg_to_compose.main.kts --svg <path> --accessor <AccessorName> --package <package> --icon-name <Name>`.
  Output defaults to `apps/cesdk_android/sources/editor-core/src/main/java`. Never hand-write vector paths, never
  commit the source SVGs, and expose each icon through an `IconPack.<Name>` bridge extension.

## Build

- `UBQ_ANDROID_USE_ARTIFACTS=true` takes the engine from maven.img.ly, at the version that `engine` names in
  `gradle/libs.versions.toml`. It fails when the editor uses engine API newer than that version. The default composite
  build compiles the engine from `bindings/android`. In `apps/cesdk_android_showcases` the flag also takes the editor
  and the plugins from maven, at the `imgly` version, so a local editor change does not reach the app.
- In a git worktree, never symlink `_builds/cesdk` from another worktree. `build.py` deletes a CMake cache that another
  checkout configured and configures the tree again, so each worktree's build rebuilds the shared tree.
- Locally the smoke-tests app reads its license from `license` in `local.properties`, and CI sets
  `CESDK_APP_STORE_LICENSE`. Without a license the engine draws a watermark, so a local Dropshots run of
  `ShowcasesTest` can differ from its references. Look at the diff image before you blame the change.
- `connectedDebugAndroidTest` uninstalls the app when it ends. For a manual `adb` check afterwards, install the APK
  again, or pass `-Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true`.

## Tests

- `sources/editor/src/componentTest` compiles into the Robolectric `test` of `sources/editor` and into the
  smoke-tests app's `androidTest`. Robolectric-only code goes in `sources/editor/src/test`, or behind
  `ComponentTestRuntime`, whose Robolectric and device copies keep the same API. Otherwise the device build breaks.
- Robolectric cannot load a font file, and the test JVM reads strings from JNI `NewStringUTF` as modified UTF-8. So a
  componentTest leaves out rows that draw in their own font, and text with emoji. Test those in the smoke-tests app's
  `androidTest`.
- In a Robolectric test, a scroll of a `LazyColumn` of `LazyRow`s keeps prefetching rows without end. Give the sheet a
  tall `requiredHeight`, and assert without a scroll (`ShapeLibraryTest`).
- A popup or snackbar of the editor that is still open when a test ends keeps the next test's composition from going
  idle. Call `removeEditor()` of `EditorLifecycleTestRule` in `@After`.
- Send a timeline event with `timelineEventsHandler().handleEvent` inside `onUiThread`. The handler runs on the
  caller's thread, and on a device the test thread is not the main thread.
- While the engine draws every frame, such as during playback, in crop mode or for a pending block, the main looper
  never idles, so a step that waits for idle times out. Pass `awaitIdle = false` to `send()` of
  `EditorLifecycleTestRule`, or end that state first.
- A test that moves focus from one text field to another runs the click and `mainClock.advanceTimeByFrame()` in one
  `runOnUiThread`. Otherwise the test clock recomposes after the old field stops, and the keyboard hides
  (`CaptionsSheetEditor`).
