# SPECTRA 0.5.2 — Live Dashboard

Release `0.5.2` builds on the graph-first `0.5.1` live main page with SPL frequency weighting in
the settings row and a screen-awake guarantee while the dashboard is visible. The dashboard is
**borderless and cardless**: RTA, SPL and Spectro are drawn directly on the shared canvas so the
graphs blend into the page background. The previous flat SPECTRA dark surface language is kept,
but the interactive accent now comes from **CamLink's warm gold** rather than the earlier blue.

![SPECTRA 0.5.1 live dashboard](screenshots/25-dashboard-live-all.png)

## Page structure (top to bottom)

There is **no dashboard header section** — no SPECTRA brand row, no LIVE status pill and no
`LIVE ANALYSIS` overline. The page starts with the controls.

1. **Four equally aligned top actions:** `RTA`, `SPL`, `SPECTRO`, `PAUSE` (or `RESUME`). Each uses
   the same weight, height (40 dp), icon size, overline style and centre alignment. RTA/SPL/Spectro
   are visibility toggles. **0.6.1 restyles this top row as a rounded segmented control matching
   the generator:** a filled `surfaceVariant` outer pill with a hairline border, 3 dp inset and
   equal-width segments. Enabled modules (RTA / SPL / SPECTRO) get the selected dark surface pill
   with a border and white label; disabled modules are neutral grey with no pill. `PAUSE` / `RESUME`
   sits immediately to the right of `SPECTRO` as the fourth equal-width action segment with a
   neutral label. Icons were removed from this row for the cleaner attached segmented style.
2. **BANDS / AVG / WEIGHT settings row**, placed above SPL in three equal-width columns. Each
   control is **centered horizontally inside its third**, so the visual gaps between the three are
   equal. Labels, selected values and chevrons all use the same `onSurfaceVariant` colour; the
   controls are quiet, text-only dropdowns with no card or border.
   - **BANDS** — **`1/1`, `1/3`, `1/6` octave only** (1/12 and 1/24 removed in 0.6.1). Selection is stored in the existing
     persisted RTA settings and applied to both the RTA and the Spectro.
   - **AVG** — `NONE`, `FAST`, `SLOW`. These map to the existing no-averaging (0 ms), 0.5 s and
     2 s exponential power-averaging settings. Fresh data defaults to **NONE** for the responsive
     dashboard; the full RTA workspace offers the same three labels.
   - **WEIGHT** — the SPL **frequency weighting**: `Z`, `A`, `C` (fresh default **A**). It is the
     third equal-column control, next to BANDS and AVG. The dropdown shows `Z-WEIGHTED`,
     `A-WEIGHTED` and `C-WEIGHTED`; selecting one persists `preferences.spl.weighting` via
     `MainViewModel.updateSplSettings` and the live SPL value/descriptor immediately use the
     weighted native detector (e.g. `WEIGHT C` with `SPL C FAST`). This is frequency weighting;
     SPL time weighting (Fast/Slow) remains in the full SPL workspace. The whole three-control
     row stays visible whenever any dashboard module is shown, so SPL weighting remains reachable
     even when RTA is hidden.
3. **Horizontal SPL meter** — one compact strip instead of the former semicircular gauge. The
   title/open action sit on the section header, then a large numeric value, weighting/time
   descriptor and MAX. Beneath them is a thin **straight horizontal** green → yellow → red line
   with a white knob at the current value. No `ESTIMATE` text/badge appears next to SPL. A valid
   Phase 3 calibration still shows the small `CALIBRATED` word; otherwise the reading is the
   uncalibrated phone-mic estimate (see below).
4. **Spectro waterfall** — full-width graph directly on the background. Frequency runs
   20 Hz–20 kHz left→right on the same log mapping and pixel insets as RTA; the tick labels remain
   `31, 63, 125, 250, 500, 1k, 2k, 4k, 8k, 16k Hz`. New FFT frames enter as horizontal rows at the
   bottom and older rows move **upwards**. History is bounded to 72 frames. The field is smoothly
   interpolated in frequency and time, spans the whole **20 Hz–20 kHz** data/axis range, and fades
   softly in a small outermost margin at 20 Hz and 20 kHz. The header reads
   `N FRAMES · 20 Hz–20 kHz`. No synthetic data is drawn.
5. **RTA graph** — full-width live fractional-octave bars directly on the background, with a
   20 Hz–20 kHz log axis and the same `31…16k` labels as Spectro. Peak marker uses the same level
   colour as its bar. No card or plot well surrounds either graph. `OPEN` actions (RTA and SPL)
   are background-less accent text with an external-link/redirect icon in front: `↗ OPEN`.

Each graph is an `OPEN` destination for its full workspace. The old Home quick cards and
dashboard cards are gone; cards still exist in the other workspaces — the no-card rule here is
for the dashboard.

## Accent and audio colour

The app accent follows the CamLink review: warm gold `#F5B85C` (`SpectraAccent`) with supporting
`#E2A84A` / `#FFD596`. Dark-theme primary buttons use dark ink on gold; the light theme uses a
deeper gold for contrast. The launcher mark, app theme primary/containers/surface tint and
`spectra_accent` resource use the same family. The bottom navigation selection, `OPEN` icon/text,
enabled top controls and the Pause/Resume action use accent gold.

Measured audio data keeps the separate green / yellow / red traffic-light palette:
`#22C55E` / `#FACC15` / `#EF4444`. It is shared by the SPL meter (arc line and numeric value),
RTA bars/peak pip, and Spectro intensity. RTA presentation thresholds are −36 dBFS (yellow
begins) and −12 dBFS (red begins). These are visual mappings, not calibrated SPL or safety limits.
Settings labels/values are deliberately neutral grey (`onSurfaceVariant`), not gold.

## SPL behavior

- `DashboardSpl.from(reading, splSettings, splCalibration)` uses the weighted detector selected
  in saved SPL settings. A valid Phase 3 calibration gives `CALIBRATED`; otherwise a fixed
  **+120.0 dB phone-mic estimate** is shown. That estimate is never saved as calibration and the
  full SPL workspace still shows em dashes / `UNCALIBRATED` and refuses numeric dB SPL and runs
  until calibrated.
- **The visible `ESTIMATE` badge was removed at the user's request.** The uncalibrated status is
  still disclosed in the gauge's accessibility content description (`uncalibrated phone microphone
  estimate`), in this reference and in the verification record. Treat the unbadged dashboard
  number as an estimate, not a calibrated measurement.
- The meter scale is 30–120 dB with green/yellow/red presentation bands starting at 85/105 dB;
  the large value takes its band colour. The line itself shows all three colour regions.
- No frame/floor → em dash and waiting text; no fake numeric value.

## RTA: banding, averaging and touch cursor

### Banding and averaging

The BANDS and AVG dropdowns update `UserPreferences.rta` through
`MainViewModel.updateRtaSettings`; both are persisted, so opening the full RTA workspace sees the
same banding/averaging. Fresh-install default averaging is **None** (`RtaAveraging.OFF`), both in
`RtaSettings.Default` and in `UserPreferencesRepository.readRtaSettings`, so a missing DataStore
file does not fall back to 0.5 s. `FAST` = 0.5 s and `SLOW` = 2 s.

**1/6-octave representation.** For the 1/6 band fraction the dashboard's local RTA
configuration requests the maximum supported **16K FFT** (the saved workspace FFT setting is not
changed). At the default 8K FFT many fine bands were narrower than one bin and were omitted
natively; this makes the dashboard graphs resolve far more bands. The native analyzer still
omits bands genuinely narrower than one FFT bin rather than fabricating them. The RTA bars no
longer force a 2 dp minimum width: gap and bar width scale with the band cell, with a hairline
minimum, so 1/6 draws as distinct bars rather than overlapping blocks. The RTA header shows weighting and
peak; the chosen banding is shown by the BANDS control.

**Averaging / responsiveness.** Dashboard SPL values are coalesced to at most one UI update per
120 ms and the high-cadence RTA/SPL flows are collected directly rather than through duplicate
route-level state. The Spectrogram is upsampled bilinearly and its surface is reused. The default
None averaging follows every FFT frame; Fast/Slow add the normal exponential smoothing. Full RTA
workspace averaging, peak hold and other settings remain functional.

### Touch-only crosshair

Touching the RTA graph activates one shared **cursor** state:

- **While pressed/dragged:** the RTA header shows `CURSOR <frequency> · <level> dBFS` at the nearest
  measured band. The RTA canvas draws a **thin vertical frequency selector** (0.75 dp) at that
  frequency and a **thin horizontal dBFS selector** (0.75 dp) at that level, with a small marker.
  The same vertical frequency selector is drawn on the **Spectro** graph at the same frequency,
  with the graphs' axes/labels aligned so the line is continuous between them. **Spectro gets
  only the vertical line** (not the horizontal dBFS line). The line is accent gold.
- **On finger-up or gesture-cancel:** the state is cleared. No cursor line remains, the header
  returns to weighting/PEAK, and no stale cursor persists after release. Its `rememberSaveable`
  value survives configuration changes only while set; it is cleared on release and when RTA is
  hidden, and is never written to DataStore. The cursor is a live touch affordance, not a saved
  marker.
- Horizontal drag scrubs frequency while held. Taps also place the cursor for the duration of the
  press. The geometry uses the same 20 Hz–20 kHz log mapping (`RtaMath.frequencyToFraction`) as the
  axis labels. Cursor state lives with `DashboardModules` so both graph canvases consume it.

## Spectrogram math and rendering

`feature/dashboard/SpectrogramMath.kt` is pure Kotlin and unit-tested:

- **Range:** 20 Hz–20 kHz on a log axis. Frequency bands follow the selected fractional-octave
  banding: `bandRows(fraction)` returns 10 / 30 / 60 for the offered 1/1 / 1/3 / 1/6 resolutions
  (rounded from `log2(1000) × fraction`). Each frame is sampled from the tone-calibrated
  `RtaSpectrum.spectrumDb` using the strongest finite bin in each band with a nearest-bin
  fallback; bands above Nyquist are floor. `SpectrogramHistory.bandFraction`/`rowCount` carries
  the selected geometry; changing banding starts a fresh history instead of mixing row widths.
- **History:** `append()` adds one frame per real FFT and keeps the newest 72 frames. A banding
  change resets history. `rowAgeFromNewest` maps newest to bottom; the Canvas draws newest at the
  bottom, older upward. The waterfall is in-memory display state only (not recorded).
- **Smooth rendering:** `smoothPixels(history,width,height)` bilinearly interpolates across
  adjacent frequency bands and adjacent time frames into a 256×144 ARGB buffer. The chart draws
  that buffer with filtering; one Bitmap/ImageBitmap is reused to avoid allocating a native
  bitmap per frame. The edge alpha is smoothly ramped in the outer 2.5 % on each side.
- **Colour:** `intensity()` maps −105…−25 dB to [0,1]; `argbFor()` interpolates deep green →
  green `#22C55E` → yellow `#FACC15` → red `#EF4444` only. No blue/cyan/violet data hues.
- **Shared labels:** Spectro and RTA both use the same horizontal plot insets (27 dp left, 4 dp
  right), RTA frequency ticks and 20 Hz–20 kHz log mapping. Spectro's tick labels are therefore
  directly under RTA's; the header range is `20 Hz–20 kHz` while the labels stay at the familiar
  31…16k positions.

## Auto-start, pause and lifecycle

The lifecycle wiring from 0.5.0 is unchanged:

- **Screen awake on the dashboard.** `LiveDashboardRoute` adds
  `WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON` to the current Activity window in a
  `DisposableEffect` when the dashboard composes, and clears it on dispose (unless it was already
  set before entering). The screen therefore does not time out while the user watches any live
  dashboard state; navigating to another workspace restores the normal system timeout. This is a
  window flag, not a background service and not a persistent setting; the user's power button still
  works.

- `SpectraApp` uses `LifecycleEventEffect(ON_START)`: when the Activity is visible and
  `RECORD_AUDIO` is granted, it calls `viewModel.startMonitoring()` automatically. A missing
  permission triggers the normal Android request dialog once per Activity instance via
  `LaunchedEffect(Unit)`; after Allow the input starts with no dashboard Start tap.
- `MainActivity.onStop` calls `onAppBackgrounded()`, stopping input and generator. Returning to
  the app triggers `ON_START` and auto-resumes the input. Input is foreground-only; there is no
  background service.
- Pause/Resume in the top row calls the same `stopMonitoring()`/`startMonitoring()` paths. Pausing
  freezes the last visible real frames; no synthetic frames are generated.
- The dashboard no longer shows a LIVE status word or pill. Pause button changing to RESUME is the
  visible paused cue, along with frozen plots. The full RTA/SPL workspaces retain their own
  existing status indicators.

## Layout

- **Phone portrait:** controls row, three-column settings row, compact horizontal SPL strip, then
  Spectro and RTA each weighted to share the remaining height. No card padding or card gaps are spent; the
  two graphs consume most of the screen.
- **Wide (`maxWidth ≥ 720 dp`):** two columns — left has settings above SPL and RTA; right has
  Spectro full height. Settings are still above SPL.
- **Short (`maxHeight < 560 dp`, landscape phone):** the instrument column scrolls; controls stay
  anchored. Fixed panel heights are 218 dp for each graph and SPL is intrinsic.
- Module toggles hide only their own panel; the shared input keeps running. Hiding RTA clears
  the cursor state. If all modules are hidden, a plain message says so and the input continues.

## Persistence and models

- `DashboardSettings(rtaEnabled, splEnabled, spectroEnabled)` — defaults all true; keys
  `dashboard_rta_enabled`, `dashboard_spl_enabled`, `dashboard_spectro_enabled`.
- Existing `RtaSettings` keys now carry banding and None/Fast/Slow averaging; no new DataStore
  file. `UserPreferencesRepository.readRtaSettings` defaults averaging to
  `RtaSettings.Default.averaging` (None).
- SPL frequency weighting lives in the existing `SplSettings.weighting` key
  (`spl_weighting`: `Z`, `A`, `C`) via `UserPreferencesRepository.updateSplSettings`; fresh default
  remains A. The dashboard WEIGHT control is the same persisted value shown/edited by the full
  SPL workspace.
- `DashboardSpl.from(frame, settings, calibration)` and `DashboardSplValue` (value, max,
  descriptor, calibrated/estimate, fraction).
- `SpectrogramHistory(columns, bandFraction)`, `SpectrogramMath` as above.

## Verification and limits

See [release-0.5.2-verification.md](release-0.5.2-verification.md). Summary: native 31 cases /
4 suites, JVM **73/73**, Android lint **0 errors**, instrumentation **5/5 pass** (113.833 s,
including the new WEIGHT selection and KEEP_SCREEN_ON assertions) on the final 0.5.2 APK, plus
final-APK manual fresh/widescreen captures and a `dumpsys window` KEEP_SCREEN_ON capture.

Limits: the unbadged SPL value without calibration is still an **ESTIMATE** at the fixed +120 dB
phone-mic reference, not a calibrated SPL measurement, and the gauge colour bands are
presentation-only. No external acoustic calibrator/hardware was used. Fine-band RTA is limited at
the lowest frequencies by the 16K FFT bin spacing; missing native bands are not invented. The
spectrogram is an in-memory 72-frame display of real FFT-derived bands, not a recording or a
calibrated acoustic analyzer; rotation/process loss resets it. Wide capture is simulated tablet
width on the same physical phone. The full workspaces still use their own card-based layouts and
the old Phase 4 footer/status behaviour. The 0.5.2 measurement focus is correctness and touch
responsiveness; no claim of a specific FPS benchmark is made.
