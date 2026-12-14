# Editor interaction checks

The optional `:benchmark` module runs in a separate process. Enable it with `-PuiBenchmark=true`. Normal builds exclude the module and the host benchmark variant. The measurement target uses release optimizations, a local debug signature and shell profiling. Keep it on a dedicated test device.

## Set up

Use one unlocked portrait phone at default font scale. Start with the standard host, complete onboarding in English or Chinese, dismiss permission prompts and leave the empty home screen visible. Keep the same device, display settings, fixture and compilation mode across comparisons.

Build and install a performance target and the instrumentation APK from the repository root.

```sh
./gradlew --no-configuration-cache -PuiBenchmark=true -PallowDebugSignedRelease=true \
  :app:assembleStandardBenchmark :benchmark:assembleBenchmark
adb install -r -t app/build/outputs/apk/standard/benchmark/app-standard-benchmark.apk
adb install -r -t benchmark/build/outputs/apk/benchmark/benchmark-benchmark.apk
adb shell am start -W com.webtoapp/.ui.MainActivity
```

For behavior checks only, the same instrumentation APK can drive an existing `standardDebug` build. The scenarios enter a new Web draft, change its toolbar, check that the editor remains interactive after cancelling the confirmation and discard the test draft. They also reverse a partial edge drag and try returning again. Run with three-button navigation, then with gesture navigation. Repeat with in-app animation disabled.

```sh
adb shell am instrument -w -e class com.webtoapp.benchmark.EditorBackTest \
  com.webtoapp.benchmark/androidx.test.runner.AndroidJUnitRunner
```

Check the instrumentation summary for four passing tests, including search dismissal and recovery from a validation error. A shell exit code alone cannot establish success.

The controls test drags off Save to cancel, enters a mixed-language app name, toggles the toolbar through both the label and thumb, verifies that the row has one checkable node and discards the draft. Keep the same empty home screen fixture.

```sh
adb shell am instrument -w -e class com.webtoapp.benchmark.EditorControlsTest \
  com.webtoapp.benchmark/androidx.test.runner.AndroidJUnitRunner
```

## Check editor search and disclosure

Start on the home screen with a fresh Web draft available and use English or Chinese. The tests open a new draft, select the custom DoH URL after a failed save and verify that DNS stays off and Cloudflare stays selected. A second save must reveal the validation error again. Another draft exercises the APK export drawer, including closing, reopening and cancelling a search. Run with animations enabled, then repeat with animations and descriptions disabled.

```sh
adb shell am instrument -w -e class com.webtoapp.benchmark.EditorSettingsTest \
  com.webtoapp.benchmark/androidx.test.runner.AndroidJUnitRunner
```

For a keyboard check, type `DoH URL` and press Search. With a single match the editor should reveal the field. Repeat with `DNS` and confirm the keyboard closes while matching results remain on screen.

## Check home navigation

For this scenario populate a dedicated device with at least 20 uniquely named Web projects, including some with custom icons. Use a portrait phone and start at the top of the unfiltered list. For an additional gesture check, set `iconProject` to the name of a visible project with a custom icon. The test opens it, reverses an edge swipe, verifies the editor and swipes back again. The test scrolls, checks that four rapid layout toggles preserve the list and the visible project, switches to the grid and back, opens the first visible project's editor and verifies that the same project remains visible on return. It skips devices without the explicit fixture argument.

```sh
adb shell am instrument -w -e populatedHome true -e iconProject Atlas -e class com.webtoapp.benchmark.HomeMotionTest \
  com.webtoapp.benchmark/androidx.test.runner.AndroidJUnitRunner
```

## Check overlays

Use the empty home fixture in English or Chinese. The checks switch the sort order and restore it, drag the creation sheet away, then exercise a rapid double tap and a template dialog. One Back press after dismissing the dialog must return from the editor to Home.

```sh
adb shell am instrument -w -e class com.webtoapp.benchmark.OverlayTest \
  com.webtoapp.benchmark/androidx.test.runner.AndroidJUnitRunner
```

Window blur is enabled for comparisons in debug and benchmark builds. Public release builds retain the standard scrim pending device measurements. Run the same journey with each launch on the same device.

```sh
adb shell am start -S -W -n com.webtoapp/.ui.MainActivity --ez com.webtoapp.debug.blurOverlays false
adb shell am start -S -W -n com.webtoapp/.ui.MainActivity --ez com.webtoapp.debug.blurOverlays true
```

On API 31 or newer, use `adb shell wm disable-blur` without arguments to inspect window blur support. On a supported device with animations enabled, open Create App and slowly drag the sheet down. Check that only the background softens and that the effect recedes during the drag. Dismiss and reopen the sheet, select Web and open Save as template. The dialog content should remain sharp. Repeat with app animations disabled and check that the scrim stays visible without blur. Use a dedicated test device for comparisons.

## Check build and download progress

Use the standard debug app and its Android test APK on a dedicated device. [RuntimeProgressTest](../app/src/androidTest/java/com/webtoapp/ui/screens/RuntimeProgressTest.kt) feeds controlled states into the runtime screen without downloading archives. It checks the accessibility tree for actual fractions and the availability of pause, resume and cancel. The optional hold duration makes each state visible for recording.

```sh
./gradlew :app:assembleStandardDebug :app:assembleStandardDebugAndroidTest
adb install -r app/build/outputs/apk/standard/debug/app-standard-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/standard/debug/app-standard-debug-androidTest.apk
adb shell am instrument -w -e progressHoldMillis 1500 -e class com.webtoapp.ui.screens.RuntimeProgressTest \
  com.webtoapp.test/androidx.test.runner.AndroidJUnitRunner
```

Repeat with app animations disabled. Check that the controls stay aligned across pause and resume. Separately build a local Web project. Verify that the output actions appear immediately on success and that a failed build offers a retry. The controlled download fixture does not measure network throughput or frame timing.

## Collect the host Baseline Profile

Use a dedicated API 33+ device or emulator. Set `ANDROID_SERIAL` when more than one device is connected. Keep the host data intact between installs so onboarding stays complete. Start on the empty home screen in English or Chinese. The collection target keeps original class names and disables resource shrinking for this build only.

```sh
./gradlew --no-configuration-cache -PuiBenchmark=true -PcollectUiProfile=true -PallowDebugSignedRelease=true \
  :app:assembleStandardBenchmark :benchmark:assembleBenchmark
adb install -r -t app/build/outputs/apk/standard/benchmark/app-standard-benchmark.apk
adb install -r -t benchmark/build/outputs/apk/benchmark/benchmark-benchmark.apk
adb shell am instrument -w -e collectUiProfile true \
  -e additionalTestOutputDir /sdcard/Android/media/com.webtoapp.benchmark/profile \
  -e class com.webtoapp.benchmark.EditorProfile \
  com.webtoapp.benchmark/androidx.test.runner.AndroidJUnitRunner
mkdir -p benchmark/build/collected
adb pull /sdcard/Android/media/com.webtoapp.benchmark/profile/. benchmark/build/collected/
```

Require one completed test and a newly written profile. The journey covers startup, creating a Web draft, changing a toolbar setting, cancelling and discarding, searching settings and revealing APK export options. Only rules owned by `com.webtoapp` are collected. Inspect the generated baseline text for readable application classes and methods before replacing `app/src/main/baseline-prof.txt`. Keep the raw output and collection logs. A collection run alone gives no timing evidence.

If the collector reaches its iteration limit without convergence, repeat the instrumentation and pull steps using a fresh remote folder and a separate local folder named `collected2`. Keep only complete rules shared by both runs, including the same flags. Check for startup, home and editor coverage before copying the candidate.

```sh
export LC_ALL=C
sort -u benchmark/build/collected/*-baseline-prof.txt > benchmark/build/first.txt
sort -u benchmark/build/collected2/*-baseline-prof.txt > benchmark/build/second.txt
comm -12 benchmark/build/first.txt benchmark/build/second.txt > benchmark/build/shared.txt
grep -c 'Lcom/webtoapp/ui/MainActivity;' benchmark/build/shared.txt
grep -c 'Lcom/webtoapp/ui/screens/HomeScreenKt;' benchmark/build/shared.txt
grep -c 'Lcom/webtoapp/ui/screens/CreateAppScreenKt;' benchmark/build/shared.txt
```

Rebuild and install both APKs with the Set up commands above, omitting `-PcollectUiProfile`. Check the optimized APK for `assets/dexopt/baseline.prof` and `baseline.profm`. Verify installation with the receiver and inspect the result code. Code 1 indicates a successful installation.

```sh
adb shell am broadcast -a androidx.profileinstaller.action.INSTALL_PROFILE \
  -n com.webtoapp/androidx.profileinstaller.ProfileInstallReceiver
```

## Measure startup, frames and blur

Use the same optimized target and instrumentation APK for both arms. On an emulator run only a dry run for journey validation. Discard all emulator timings.

```sh
adb shell am instrument -w -e androidx.benchmark.dryRunMode.enable true \
  -e class com.webtoapp.benchmark.EditorBenchmark \
  com.webtoapp.benchmark/androidx.test.runner.AndroidJUnitRunner
```

On an unlocked dedicated physical phone, complete onboarding, turn off battery saver and use default animation speed. Record the device configuration and APK hash. Run each comparison separately with the same fixture, refresh mode and thermal starting conditions.

```sh
python3 benchmark/measure.py "$ANDROID_SERIAL" profile
python3 benchmark/measure.py "$ANDROID_SERIAL" blur
```

Each comparison alternates the order of the two arms over three rounds with ten iterations per scenario. The profile comparison runs cold startup, the creation sheet, entry and return, and search with export disclosure, using `CompilationMode.None` and `Partial(BaselineProfileMode.Require)`. Both arms use the standard scrim. The blur comparison uses the installed profile for both arms and measures the same creation sheet with blur off and on. Verify that the window actually requests blur on that device before treating the comparison as valid. Use a device supporting system window blur on API 31 or later.

The runner saves the device state, instrumentation output, benchmark JSON and Perfetto traces under `benchmark/build/measurements/`. Check thermal throttling and actual frame intervals in traces. Report frame duration and, on API 31+, frame overrun P95 and P99 separately by scenario. Keep recordings separate. Require an increase of at most 1 ms in P95 overrun and 0.5 percentage points in missed frames before considering a release blur change. A ten-minute sustained load check and a blind visual comparison are separate requirements. The public target retains its scrim until the device evidence is available.
