# SPECTRA 0.5.2 verification — SPL frequency weighting + dashboard screen-awake

**Release:** `0.5.2` (versionCode 7) — incremental refinement of the 0.5.1 graph-first dashboard  
**Verified:** 2026-12-20  
**Device:** Xiaomi 24117RN76G, Android 16 / API 36, 1080×2400 @ 450 dpi  
**Deliverable:** [`SPECTRA-live-dashboard-0.5.2-debug.apk`](../SPECTRA-live-dashboard-0.5.2-debug.apk)
— 32,656,365 bytes  
**SHA-256:** `145EFC8152C1B3ED17348A44B08A395394D5E0B00CDBBFB031D164BACEA59495`

## Changes in this release

1. **SPL frequency weighting next to BANDS and AVG.** The dashboard settings row above SPL now
   has three equal-width columns: `BANDS 1/3 OCT ▾`, `AVG NONE ▾`, `WEIGHT A ▾` (fresh defaults).
   `WEIGHT` is the SPL **frequency weighting**, offering Z, A and C (`Z-WEIGHTED`,
   `A-WEIGHTED`, `C-WEIGHTED` in the dropdown). It persists through
   `MainViewModel.updateSplSettings { it.copy(weighting = …) }` to the existing
   `UserPreferencesRepository` SPL weighting key, and the weighted native SPL detector drives the
   live value and descriptor immediately (e.g. selecting C shows `SPL C …`). Selected values,
   labels and chevrons are the same neutral `onSurfaceVariant` grey; the three controls are equal
   columns (left/centre/right) on phone and wide layouts. The row is shown whenever any dashboard
   module is visible, so SPL weighting remains reachable with RTA hidden. Time weighting
   (Fast/Slow) stays in the full SPL workspace.
2. **Keep the screen on while on the dashboard.** `LiveDashboardRoute` sets
   `WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON` on the current Activity window using a
   `DisposableEffect`; on leaving the dashboard the flag is cleared again unless it had already
   been set on entry. It is a window flag only (no background service / persistent setting);
   other screens and the user's power button behave normally.
3. **Version bump.** `versionName 0.5.2`, `versionCode 7`, CMake/version.hpp patch 2,
   engine/footer fallback strings updated; core version test updated to patch 2.

All 0.5.1 graph-first redesign behavior is retained: cardless/transparent graphs, horizontal SPL
line, four equal top actions, no LIVE/ESTIMATE/header, gold accent, None/Fast/Slow averaging,
20 Hz–20 kHz shared axis with labels 31…16k, bilinear Spectro with edge fade, fractional-octave
Spectro rows (10/30/60/120/239), adaptive dense RTA bars with local 16K FFT for 1/6+, and the
touch-only RTA/Spectro cursor. See [live-dashboard.md](live-dashboard.md).

## Final automated results

| Check | Result |
| --- | --- |
| Native CTest | **4/4 executables, 31 cases pass** (`spectra_core_tests`, `spectra_rta_tests`, `spectra_spl_tests`, `spectra_generator_tests`); rebuilt for version 0.5.2. |
| JVM unit tests | **73/73 pass, 0 failures/errors** — model 29, core audio 3, app 41. |
| Android lint | **0 errors**; 67 advisories: 33 `GradleDependency` + 28 `UnusedResources` + 6 `AndroidGradlePluginVersion`. |
| Build | `:app:assembleDebug` and `:app:assembleDebugAndroidTest` succeeded on the final source. |
| On-device instrumentation | **OK (5 tests), 113.833 s** on the exact final APK, fresh data, unlocked awake phone. |

Evidence:
[build/JVM/lint](evidence/release-0.5.2-build-jvm-lint.txt) ·
[native host tests](evidence/release-0.5.2-host-tests.txt) ·
[on-device instrumentation](evidence/release-0.5.2-instrumented-tests.txt) ·
[manual device notes](evidence/release-0.5.2-device-dashboard.txt) ·
[APK digests](evidence/release-0.5.2-apk-sha256.txt).

```text
com.spectra.app.Phase1SmokeTest:.....
Time: 113.833

OK (5 tests)
```

### New assertions in the final on-device run

- **Screen awake:** `primaryNavigationRevealsEverySection` and
  `dashboardAutoStartsAllGraphsTogglesThemIndependentlyAndPauses` wait for the Activity window to
  have `FLAG_KEEP_SCREEN_ON` while the dashboard is visible. After tapping Measure, the primary
  navigation test waits for that flag to clear. A manual final-APK `dumpsys window windows` capture
  while the dashboard was open shows the MainActivity window:
  `fl=KEEP_SCREEN_ON LAYOUT_IN_SCREEN LAYOUT_INSET_DECOR SPLIT_TOUCH HARDWARE_ACCELERATED …`.
- **SPL weighting control:** the dashboard test opens `dashboard-spl-weighting`, captures the
  Z/A/C dropdown (`39-dashboard-spl-weighting-menu.png`), selects C, waits for the live descriptor
  to contain `SPL C ` and captures `40-dashboard-spl-weighting-c.png`; it then selects A and waits
  for `SPL A ` again. The fresh final-APK manual capture shows `WEIGHT A` alongside
  `BANDS 1/3 OCT` and `AVG NONE`.
- All prior dashboard assertions still pass: no LIVE/ESTIMATE text, all modules toggled
  independently, Pause→RESUME→PAUSE, cursor presence/release, BANDS 1/6→1/24→1/3, AVG Fast→None.
- Existing RTA/SPL/Generator workspace regression tests pass; SPL calibration/save/clear and
  Generator live/stop still work.

## Final-APK manual captures (0.5.2)

- [25-dashboard-live-all.png](screenshots/25-dashboard-live-all.png) — clean fresh launch:
  `RTA | SPL | SPECTRO | PAUSE` · `BANDS | 1/3 OCT` · `AVG | NONE` · `WEIGHT | A` · `SPL A FAST` ·
  `MAX` · `72 FRAMES · 20 Hz–20 kHz` · RTA `Z · PEAK …` · no header/LIVE/ESTIMATE.
- [31-dashboard-tablet.png](screenshots/31-dashboard-tablet.png) — simulated tablet width
  (`wm size 1600x2400`, `wm density 240`, portrait fixed): rail footer `v0.5.2`, the three settings
  aligned in columns above SPL in the left column, full-height Spectro right, 72 frames.
- [39-dashboard-spl-weighting-menu.png](screenshots/39-dashboard-spl-weighting-menu.png) and
  [40-dashboard-spl-weighting-c.png](screenshots/40-dashboard-spl-weighting-c.png) — weighting
  menu and C-selected live state from the final on-device instrumentation run.
- Manual visible UI text and the `dumpsys window` flag are recorded in
  [`release-0.5.2-device-dashboard.txt`](evidence/release-0.5.2-device-dashboard.txt).

## Reproduce

```powershell
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest
.\gradlew.bat :core:model:test :core:audio:testDebugUnitTest :app:testDebugUnitTest :app:lintDebug
cmake --build .validation/dsp-host --parallel 4
ctest --test-dir .validation/dsp-host --output-on-failure -V
adb install -r -t SPECTRA-live-dashboard-0.5.2-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell pm clear com.spectra.app
adb shell am instrument -w -e class com.spectra.app.Phase1SmokeTest `
  com.spectra.app.test/androidx.test.runner.AndroidJUnitRunner
```

The test APK install on this Xiaomi/MIUI phone shows the normal MIUI “Install via USB” dialog;
the verification tapped **Install** and kept the phone unlocked/awake. `adb` cannot tap that
dialog for an unattended install without accessibility automation.

## Limitations / honest notes

- Frequency weighting changes the SPL detector reading/descriptor and is persisted; it does not
  add SPL time-weighting controls to the dashboard (Fast/Slow remain in the full workspace) and
  does not change RTA weighting (Z/A/C RTA weighting remains in the full RTA workspace).
- The unbadged SPL value without calibration is still a fixed +120 dB phone-mic estimate at the
  selected frequency weighting, not a calibrated SPL measurement; the full SPL workspace still
  requires calibration for dB SPL/runs. No external calibrator was used.
- `FLAG_KEEP_SCREEN_ON` prevents the normal idle timeout while the dashboard is composed; it
  does not override the power button, battery cutoff, or system/thermal sleep, and leaving the
  dashboard restores the previous window-flag state. It is not a background service.
- All 0.5.1 limitations remain for fine RTA bands (bands narrower than one 16K FFT bin below
  roughly 100 Hz at 1/24 are omitted), Spectro being 72-frame in-memory display state, smoothing
  being visual interpolation, and one-device/Android-16-only verification. Wide layout is
  simulated tablet width on the same phone.
- Tests use retrying Compose condition reads to tolerate the live dashboard's continuous real
  frames; retries are synchronization-only. The screen was kept awake and unlocked for the full
  instrumentation run. Settings are restored, test APK removed and app data left clean after
  verification.
