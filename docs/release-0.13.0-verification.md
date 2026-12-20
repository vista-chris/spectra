# SPECTRA 0.13.0 — equal Play glow, fuller descriptions, app-wide Reveal motion

**Release:** 0.13.0, versionCode 18. Signed release APK:
[releases/SPECTRA-0.13.0-release.apk](../releases/SPECTRA-0.13.0-release.apk) (also root
`SPECTRA-0.13.0-release.apk`). Size **28,847,747 bytes**, SHA-256
`C5E6FC3B694C293DEFEF504DB0E0252FDD2E9EF0C474197799C629ADB84B919B`.
`apksigner` verifies APK Signature Scheme v2; installed release flags
`[ HAS_CODE ALLOW_CLEAR_USER_DATA ]` (not debuggable); same SPECTRA release certificate SHA-256
`8d84148b15da4f19562fae746b1d46903197e227f75c798ba8d54118e13c41d1` as 0.12.0.

## Changes

### 1. Glow now completely equal around the Play button
- Removed the offset platform `.shadow()` and the drawBehind glow on the 66 dp button (both could
  be clipped/biased toward the bottom).
- The button is now centered inside a **90 dp circular halo container** (exactly 12 dp beyond the
  66 dp button on every side). The container is fully inside its measured slot so no side is
  clipped. A single radial gradient uses the app accent only with **color stops 0.70 → 24% alpha,
  0.86 → 11%, 1.0 → transparent**. This produces one symmetric soft halo, equal on all sides.
- Button remains 66 dp, centered, same vertical icon level and same app accent colour.

### 2. Longer instrument descriptions
The four Analyze rows now show the complete, specific two-sentence descriptions (13 sp / 19 sp
line height, onSurfaceVariant) instead of the short 3–6 word subtitles:

- **Real-Time Analyzer** — “See the shape of a room in real time. FFT analysis, fractional-octave
  bands, peak hold and markers share one focused graph.”
- **SPL Meter** — “Read sound pressure with explicit context. Z/A/C weighting, Fast/Slow/Peak,
  Leq and saved runs sit beside a clear calibration record.”
- **Transfer Function** — “Compare what goes in with what comes back. Magnitude, phase, coherence
  and delay reveal how a system behaves across frequency.”
- **Impulse Response** — “Understand arrival and decay. Inspect the impulse response,
  energy-time curve, reflections and RT60 from a captured measurement.”

Titles remain 18 sp Medium; rows stay flat/cardless with accent arrows.

### 3. Settings-style entrance animation on every page
The Settings page's own `Reveal` (fade 0→1 over 200 ms ease-out, upward settle 10→0 dp over
260 ms, 32 ms stagger capped at index 5, skipped under reduced motion) is now the app-wide page
entrance vocabulary:

- New `RevealingLazyListScope` delegates the `SpectraPage` `LazyColumn` DSL and wraps every entry
  **after the static header/top bar** in the same `Reveal` with its ordinal stagger. Layout keys,
  item counts, scroll behavior and widths are preserved.
- **Auto-enabled on:** Analyze/Measurements, Real-Time Analyzer, SPL Meter, Signal Generator,
  Sessions (library, empty state & detail), Transfer Function, Impulse Response. Top bars/headers
  remain still; the content beneath settles in section by section like Settings.
- **Home dashboard:** its module area is now wrapped in the same `Reveal(index=0)` while the dock
  and the top live toggle row stay anchored. Real-time chart data is not animated (only the
  container arrival).
- **Already animated screens keep their existing explicit Reveal and opt out of the automatic
  wrapper** to avoid double motion: Settings, Audio I/O Devices and Instrument Overview.
- `Reveal` already observes `SpectraTheme.motion.reduceMotion`, so the complete page entrance is
  skipped for users who disable animations.

## Verification on final 0.13.0

Focused debug instrumentation on the same sources (per standing instruction **no full suite**):

| Test | Result |
| --- | --- |
| `studioNavigationOpensAnalyzeRtaSplAndGeneratorFromCenterPlay` | **OK (1 test), 23.972 s** — new longer descriptions render; pages open with reveal; Play reaches generator |
| `rtaWorkspaceShowsRealSpectrumAndStopsCleanly` | **OK (1 test), 14.609 s** |
| `splWorkspaceAutoReadsCalibratesMeasuresSavesAndStops` | **OK (1 test), 34.602 s** |
| `generatorUsesRulerPlayFaderAndSettingsRouting` | **OK (1 test), 17.882 s** |
| `sessionsCreateSaveCompareExportAndPersist` | **OK (1 test), 27.325 s** |

Logs: [studio](evidence/release-0.13.0-studio-focused.txt),
[RTA](evidence/release-0.13.0-rta-focused.txt), [SPL](evidence/release-0.13.0-spl-focused.txt),
[generator](evidence/release-0.13.0-generator-focused.txt),
[Sessions](evidence/release-0.13.0-sessions-regression.txt). The SPL test now scrolls the SPL top
bar/Back control back into view before clicking it (test-only robustness fix after the scroll
position left the Back icon offscreen; manual release flow confirmed the back navigation works).

**Signed release smoke on device:** installed `0.13.0` (versionCode 18, non-debuggable) replacing
the debug build; launched fresh Home; Analyze UI dump found all four complete descriptions plus
titles; tapping Play opened the real Signal Generator (`Signal Generator`, `OUTPUT SIGNAL`).
Final release app data cleared, RECORD_AUDIO granted, test APK absent, phone left on launcher.
Details: [release smoke summary](evidence/release-0.13.0-targeted-summary.txt).

## Screenshots

- [54-analyze-redesign.png](screenshots/54-analyze-redesign.png) — **signed 0.13.0 release**:
  longer descriptions on every row and the equal accent glow around Play.
- [30-dashboard-home-primary.png](screenshots/30-dashboard-home-primary.png) /
  [43-dashboard-segmented-top.png](screenshots/43-dashboard-segmented-top.png) — signed release
  Home with the symmetric glow.
- [55-rta-redesign.png](screenshots/55-rta-redesign.png),
  [56-spl-redesign.png](screenshots/56-spl-redesign.png) — 0.13.0 debug captures of cardless
  RTA/SPL after reveal settled.
- [58-play-ripple-transition.png](screenshots/58-play-ripple-transition.png) — existing transient
  ripple frame from the 0.12/0.13 animation test.

## Git / signing

Pushed to <https://github.com/vista-chris/spectra> on `main` with tag `v0.13.0`; release binary is
tracked under `releases/`. Release signing key and `keystore.properties` remain local/ignored.
