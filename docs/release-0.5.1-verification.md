# SPECTRA 0.5.1 verification — graph-first Live Dashboard refinement

**Release:** `0.5.1` (versionCode 6) — refinement of the 0.5.0 live dashboard on the Phase 4
engine foundation  
**Verified:** 2026-12-19  
**Device:** Xiaomi 24117RN76G, Android 16 / API 36, 1080×2400 @ 450 dpi  
**Deliverable:** [`SPECTRA-live-dashboard-0.5.1-debug.apk`](../SPECTRA-live-dashboard-0.5.1-debug.apk)
— 33,119,825 bytes  
**SHA-256:** `54C46CAE2D74C551023EEC3C8D79AD55B67CF77926E6D27F9F3D1E902DADEC31`

This release implements the requested dashboard redesign on top of the real 0.5.0 live dashboard:

- **No cards on the dashboard; graphs blend with the background.** SPL, Spectro and RTA are
  borderless, transparent-canvas panels drawn directly on the page. The graph plot wells/cards are
  gone; grid and axis colours derive from the Material theme so they remain legible without a
  contrasting plot background.
- **SPL meter is one horizontal line.** The semicircular gauge is replaced by a compact straight
  horizontal green/yellow/red line with value knob, large value, weighting/time descriptor and
  MAX. This returns the vertical space to Spectro/RTA.
- **Top area simplified.** The entire brand/status header section was removed. RTA, SPL, SPECTRO
  and Pause/Resume are now four **equally weighted, centre-aligned actions** (same 40 dp height
  and typography); Pause sits immediately after SPECTRO. RTA/SPL/Spectro show only accent icon +
  text when enabled (neutral when off) with no background/border; their height decreased from
  48 dp to 40 dp. No `LIVE` word or live-status pill appears anywhere on the dashboard; the
  header overline was removed. `PAUSED` text was removed too; the Pause action changing to
  `RESUME` and frozen plots are the cue.
- **Background-less OPEN actions with redirect icon.** RTA/SPL `OPEN` is accent text preceded by
  a drawn external-link/redirect glyph, no pill background and no border.
- **CamLink-like accent.** App primary accent moved from blue to warm gold `#F5B85C` (sampled
  from the installed CamLink app), with `#E2A84A` / `#FFD596` supports, matching launcher mark,
  app theme primary/containers/surface tint and `spectra_accent`. Interactive chrome uses this
  gold; the green/yellow/red audio palette is retained exclusively for measured audio data.
- **No visible `ESTIMATE` next to SPL.** The badge is removed. The estimate itself and the +120 dB
  disclosure remain in code/accessibility/full workspace as before (see limitations).
- **Banding and averaging controls above SPL.** A quiet `BANDS 1/3 OCT ▾   AVG NONE ▾` row sits
  above SPL. Values/labels/chevrons share the same `onSurfaceVariant` colour. BANDS offers
  1/1, 1/3, 1/6, 1/12, 1/24 and persists to the existing RTA settings. AVG offers **NONE, FAST,
  SLOW** (0 ms, 0.5 s, 2 s exponential power averaging); fresh data now defaults to **NONE** in
  both `RtaSettings.Default` and the repository fallback. Labels `Off/0.5 s/2 s` became
  `None/Fast/Slow` everywhere, including the full RTA workspace.
- **Fine bands represented better and reflected in Spectro.** For 1/6, 1/12 and 1/24 the
  dashboard RTA uses the maximum supported 16K FFT locally (saved workspace FFT is untouched), so
  native fine bands are resolved. RTA bar gap/width now scales with each band cell (no forced 2 dp
  minimum overlap), keeping 1/6 and 1/24 bars distinct. Spectro band count follows the chosen
  fractional octave: 10 / 30 / 60 / 120 / 239 rows for 1/1 / 1/3 / 1/6 / 1/12 / 1/24, sampled
  from the live FFT line; a banding change starts a fresh history instead of mixing geometries.
- **Spectro spans 20 Hz–20 kHz and fades at the edges.** Both graphs use the same 20 Hz–20 kHz log
  axis, plot insets and tick positions; labels stay at 31…16k. Spectro header now reads
  `N FRAMES · 20 Hz–20 kHz`. The image spans the full axis and feathers to transparent in a
  small outer 2.5 % margin, instead of ending abruptly at the former 31.5/16k limits.
- **Smoother Spectro.** Bilinear interpolation across both frequency bands and adjacent time
  frames, rendered into a reusable 256×144 bitmap with filtering; no blocky discrete-cell draw.
- **RTA touch crosshair (touch-only).** While pressed/dragging on the RTA, the header shows
  `CURSOR <freq> · <level> dBFS`; RTA draws a thin **0.75 dp vertical frequency line** and
  **0.75 dp horizontal dBFS line** with a small level marker. The **vertical frequency line is
  also drawn on Spectro** at the same x; per clarification, Spectro gets only the vertical line.
  On finger-up/cancel the cursor state is cleared, no line remains, and the header returns to
  weighting/PEAK. Horizontal drag scrubs the frequency. Cursor state is remembered only in the
  composition (not written to DataStore), and is cleared on release or when RTA is hidden.
- **Responsiveness.** The high-cadence RTA/SPL flows are collected directly rather than kept as
  duplicate route-level Compose state; SPL numeric UI updates are coalesced to ~120 ms; the
  Spectrogram bitmap is reused; default averaging is None to follow every FFT frame; fine
  banding uses a longer FFT (fewer frames but more resolved bands, an explicit accuracy trade).

## Final automated results

| Check | Result |
| --- | --- |
| Native CTest | **4/4 executables, 31 cases pass** (`spectra_core_tests` 7, `spectra_rta_tests` 10, `spectra_spl_tests` 7, `spectra_generator_tests` 7). No native DSP code changed after version 0.5.1; suites pass. |
| JVM unit tests | **73/73 pass, 0 failures/errors** — model 29, core audio 3, app 41. |
| Android lint | **0 errors**. Warnings: 33 `GradleDependency` + 28 `UnusedResources` + 6 `AndroidGradlePluginVersion` = 67 advisories. |
| Build | `:app:assembleDebug` and `:app:assembleDebugAndroidTest` succeeded on the final source. |
| On-device instrumentation | **OK (5 tests), 110.801 s** on the exact final APK, fresh data, unlocked awake phone. |

New/updated JVM coverage: `SpectrogramMathTest` now has 9 tests (added dynamic fractional-octave
row counts 10/30/60/120/239, banding-change history reset, full 20–20k range and edge fade);
`RtaSettingsTest` asserts the None-averaging default. Existing DashboardModelTest (6),
DashboardAudioColorsTest (2), RTA/SPL/Generator tests remain green. Evidence:
[`release-0.5.1-build-jvm-lint.txt`](evidence/release-0.5.1-build-jvm-lint.txt),
[`release-0.5.1-host-tests.txt`](evidence/release-0.5.1-host-tests.txt).

### On-device instrumentation (final run)

[`release-0.5.1-instrumented-tests.txt`](evidence/release-0.5.1-instrumented-tests.txt)

```text
com.spectra.app.Phase1SmokeTest:.....
Time: 110.801

OK (5 tests)
```

1. **Primary navigation** — auto-live dashboard reaches four top actions and all three chart
   tags without a Start tap; asserts exact `LIVE` text does not exist; navigation through
   Measure/Tools/Sessions/Settings and existing workspaces remains functional.
2. **Dashboard** — fresh data shows no `ESTIMATE` text; waits for `MAX`, 72 frames and the live
   charts; captures 25; toggles Spectro, SPL and RTA off/on independently (26–28) and confirms
   other panels survive; Pause → `RESUME` visible and `PAUSE` absent, frozen plots capture 29;
   Resume → `PAUSE` visible; touches RTA (`down(center)`) and asserts `CURSOR` becomes present,
   then `up()` and asserts cursor is released (`!CURSOR`). Opens BANDS dropdown, selects
   1/6 and captures 36, selects 1/24 and captures 36b (dense RTA bars and new Spectro band set),
   restores 1/3; opens AVG dropdown (37), selects FAST and sees `FAST` (38), restores NONE and
   sees `NONE`.
3. **RTA workspace** — opens via background-less `OPEN RTA`; live 1/3-octave, live FFT view,
   Stop input and Back to paused dashboard all pass with existing Phase 2 behavior. Fine banding
   16K override is dashboard-local; the saved workspace FFT is restored as configured.
4. **SPL workspace** — opens via `OPEN SPL`; already live uncalibrated, calibrates from live
   reference, CALIBRATED reading, C-weighted Slow, saves run, clears calibration, Stop input and
   Back pass. Existing Phase 3 calibration/run logic is intact.
5. **Generator workspace** — input is independently auto-running; Generator idle → −60 dBFS RMS
   numeric level → explicit Built-in speaker → Start → real OOB output stream facts → live
   1→2 kHz edit → Stop → White noise selection pass. Existing Phase 4 behavior intact.

The instrumentation helpers retry Compose condition reads while the live dashboard is
continuously receiving real audio frames (Compose's idling resource may report busy transiently).
These retries affect test synchronization only, not app behavior; the final run is a single fresh
full-suite pass.

### Final-APK manual captures

[`release-0.5.1-device-dashboard.txt`](evidence/release-0.5.1-device-dashboard.txt) contains
visible UI text from final-APK launches.

- **Fresh phone:** `pm clear`; `RECORD_AUDIO` granted via adb for the capture; launch
  `MainActivity`; no taps; ~12 s later capture 25 shows:
  `RTA | SPL | SPECTRO | PAUSE | BANDS | 1/3 OCT | AVG | NONE | SPL | OPEN | 50.7 | SPL A FAST |
  MAX 92.4 | SPECTRO | 72 FRAMES · 20 Hz–20 kHz | RTA | Z · PEAK 63 Hz | OPEN | Home | Measure |
  Tools | Sessions | Settings`.
  There is no header section, no `LIVE`, no `ESTIMATE`, no card surfaces; AVG default NONE.
- **Simulated tablet width** (wm size 1600x2400, density 240, portrait fixed; same phone):
  capture 31 shows Phase 4 · Realtime Analysis rail with `v0.5.1`, four equal top actions,
  BANDS/AVG above SPL, borderless two-column SPL/RTA + Spectro, 20–20k axis, smooth fading field.
- **Cursor activation/release** is verified by the on-device test's `performTouchInput` steps on
  the exact final APK (assert present while pointer down; assert absent after `up()`). The
  shared crosshair line is drawn by the same cursor state in both canvases: RTA vertical+horizontal
  dBFS lines, Spectro vertical only. There is deliberately no saved screenshot of a held finger
  state since test capture cannot stop mid-gesture without perturbing the Compose clock; the
  assertion is the authoritative verification.
- **Automatic microphone consent / foreground auto-resume:** manually verified in the 0.5.0
  cycle (revoked permission → Android consent dialog automatically → Allow → live dashboard with
  no Start tap; Home → relaunch auto-starts). The permission/lifecycle code is unchanged in
  0.5.1, and the 0.5.1 instrumentation test with `GrantPermissionRule` again confirms fresh launch
  is live with no tap. `LIVE` removal applies to the dashboard; full RTA/SPL workspaces retain
  their own status wording.

## Reproduce

```powershell
.\gradlew.bat :core:model:test :core:audio:testDebugUnitTest :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest
.\gradlew.bat :app:lintDebug
# Native suites
ctest --test-dir .validation/dsp-host --output-on-failure -V
# Instrumentation (phone unlocked/awake; fresh data)
adb install -r -t SPECTRA-live-dashboard-0.5.1-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell pm clear com.spectra.app
adb shell am instrument -w -e class com.spectra.app.Phase1SmokeTest `
  com.spectra.app.test/androidx.test.runner.AndroidJUnitRunner
```

## Limitations / honest notes

- **Unbadged SPL is still an estimate without calibration.** The visible `ESTIMATE` text was
  removed per design request, but the value remains the fixed +120 dB phone-mic estimate, is
  described as such in accessibility text, is never saved as calibration, and the full SPL
  workspace still requires calibration for numeric dB SPL/runs. Gauge and RTA/Spectro colour
  thresholds are presentation-only. No external acoustic calibrator/hardware was used.
- **Fine banding has a resolution floor.** 16K FFT is the maximum supported native window; at
  1/24 the lowest bands below roughly 100 Hz are still narrower than one FFT bin and are omitted
  by the native analyzer rather than invented. At 1/6 and finer the dashboard receives fewer
  frames per second because the 16K FFT window is longer (accuracy versus latency). The saved
  full-workspace FFT setting is not changed by the dashboard; opening the full RTA view uses the
  saved FFT and its existing omitted-band behavior.
- **Spectrogram is display state.** 72-frame in-memory waterfall of real FFT-derived bands;
  changing banding clears it; no recording, persistence or calibrated acoustic claim. Smoothing
  is bilinear visual interpolation, not extra measured resolution.
- **No measured FPS/Jank benchmark** is claimed for the responsiveness changes; they reduce
  recomposition and smoothing allocations, default averaging to None, and the final test suite
  passes. Actual audio frame cadence is set by the native hop/FFT size.
- **Device coverage:** one Xiaomi Android 16 phone; wide layout is simulated tablet width on the
  same phone. No other OEM/ABI validation. Screen-rotation lock was used for captures. Test
  retries are synchronization-only; the physical phone was rebooted during the long verification
  session and unlocked by the user; the final run was made awake/unlocked.
- 28 unused-resource warnings are retired Home/dashboard labels; no correctness lint errors.
- Historical 0.5.0 APK/evidence may remain in the workspace root as older artifacts; the
  deliverable for this verification is `SPECTRA-live-dashboard-0.5.1-debug.apk` with the SHA-256
  above. Phase 4 engine/native generators are unchanged except the version string.
