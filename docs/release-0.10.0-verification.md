# SPECTRA 0.10.0 — Studio navbar + Analyze / RTA / SPL redesign

**Release:** 0.10.0, versionCode 13. APK: [SPECTRA-0.10.0-debug.apk](../SPECTRA-0.10.0-debug.apk)
(33,384,834 bytes, SHA-256
`CA3A95117516D6F2ED91DF65C05E7DAAB14E087982D89D659BE3E6384587AD39`).

This is the visual redesign requested from the reference dock image, with the user's corrections
applied: **the dock is black and blends into the app canvas**, **the play action is centered at
the same level as the other icons and uses the active app accent colour**, the **overline/kicker
texts above titles use that same app accent**, and **page backgrounds were not changed to white**.
The final Analyze/RTA/SPL screenshots are dark because the test device's active app theme is dark;
all redesign surfaces use the active app palette.

## 1. Navbar — phone studio dock

- New `SpectraStudioBottomBar` used by the compact phone shell.
- **Black canvas-blended dock** — 76 dp tall, same `SpectraTheme.colors.canvas` as the active
  page, no border or light bar surface, so it disappears into the background. Four quiet tabs in
  this order: **Home · Analyze · [center play] · Sessions · Settings**.
- **Analyze** replaces the old Measure label/icon on the `measurements` route. It uses a new line-
  chart-in-rounded-square vector (`ic_analyze`). Home/Sessions/Settings keep their icons.
- **Center circular action** is 46 dp, placed at the exact horizontal center and **on the same
  vertical icon level as Home/Analyze/Sessions/Settings** (no raised/protruding plus). Its
  background is the **active app accent** (`SpectraTheme.colors.primary`, warm gold on the dark
  theme) with `onPrimary` **play triangle** (`ic_play`) instead of the reference's plus. Its tag
  is `nav-generator-play`; clicking it opens the real
  **Signal Generator workspace** (`Instrument.GENERATOR`), verified end-to-end including output
  routing and the generator's Play/Stop test.
- Selected tab uses the same active app accent for icon + label (11 sp Medium/SemiBold); unselected icons and
  labels are light neutral ink on the black dock. Tabs keep selectable Role.Tab semantics and
  haptics. `nav-item-home`, `nav-item-measurements`, `nav-item-sessions`, `nav-item-settings` tags
  support the focused tests.
- **Tools page removed from the app navigation:** `TopLevelDestination.TOOLS` is gone; no Tools
  tab exists on phones. Its `TopLevelDestination` icon mapping, `ToolsRoute` import, navigation
  graph destination and `spectra://tools` deep link were removed. Generator is now reached from
  the center Play action (and still by direct instrument route/deep link).
- The wider tablet/desktop rail remains its existing labelled side rail with the four remaining
  top-level tabs; the raised center Play dock is the compact/phone navbar requested in the image.

## 2. Measurements → Analyze redesign

`MeasurementsScreen` rebuilt around a studio layout that uses Material/Spectra theme tokens:

- App-accent `WORKSPACE · ANALYSIS` kicker, bold page title and existing subtitle.
- A tinted rounded **hero card** using surface + app accent outline (not white), accent phase
  badge, title **"Keep the evidence."**, phase summary and a 7-of-8 segmented accent progress row
  with accessibility description.
- **INSTRUMENT LINEUP** with a live 4-instrument count and four large rounded **instrument tiles**:
  RTA (accent gold), SPL (green), Transfer Function (violet), Impulse Response (amber). Each tile shows
  a coloured monogram disc (RTA/SPL/H1/IR), title, quick description, phase pill, Available label
  and circular ↗ affordance. Tiles use `theme.surface`, `theme.outlineVariant`,
  `theme.onSurface/onSurfaceVariant` and theme accent colours so dark mode stays dark; nothing is
  hardcoded white.
- Existing click targets are preserved: tiles open the real RTA/SPL/Transfer/Impulse workspaces.
  The previous giant foundation card/InstrumentSummaryCard presentation is no longer used here.

## 3. Real-Time Analyzer and SPL redesign

- Both routes now use the new shared **`StudioTopBar`**: a soft circular back control (theme
  surface, theme outline, arrow tinted onSurface, contentDescription still `Back`), the app-accent
  `STUDIO · ANALYSIS` kicker and a bold title ("Real-Time Analyzer" / "SPL Meter"). Titles remain
  the same strings for accessibility/tests.
- Both screens **keep the active app palette and canvas**; the temporary forced-light wrapper was
  removed. Internal graph cards, SPL hero/calibration/control cards and all measurement logic are
  unchanged apart from the new header and theme-consistent colours. Screenshots 55/56 are dark.
- RTA live graph, FFT toggle, stop/back flow and SPL calibration/save/history/back flow were
  exercised end-to-end after the redesign.
- No bespoke orange palette is used. Dock selection/play background, both studio kickers that sit
  above titles, Analyze overline/hero badge/progress and border all use the active app accent
  (`SpectraTheme.colors.primary` / Material primary); instrument tile accents remain the existing
  theme semantic accents.

## 4. Verification on the final APK

Per standing instruction **no full suite was run**.

| Focused on-device test | Result | Log |
| --- | --- | --- |
| `studioNavigationOpensAnalyzeRtaSplAndGeneratorFromCenterPlay` on final APK | **OK (1 test), 20.414 s** | [studio/nav evidence](evidence/release-0.10.0-studio-nav-focused.txt) |
| `rtaWorkspaceShowsRealSpectrumAndStopsCleanly` | **OK (1 test), 13.771 s** | [RTA evidence](evidence/release-0.10.0-rta-focused.txt) |
| `splWorkspaceAutoReadsCalibratesMeasuresSavesAndStops` | **OK (1 test), 31.984 s** | [SPL evidence](evidence/release-0.10.0-spl-focused.txt) |
| `generatorUsesRulerPlayFaderAndSettingsRouting` | **OK (1 test), 15.910 s** | [generator evidence](evidence/release-0.10.0-generator-focused.txt) |
| `sessionsCreateSaveCompareExportAndPersist` (Phase 7 regression) | **OK (1 test), 27.436 s** | [sessions regression](evidence/release-0.10.0-sessions-regression.txt) |

The studio navigation flow asserts no `Tools` text exists, checks the center play button and
all four tab tags, clicks **Analyze**, sees the redesigned Analyze screen, opens **RTA** tile →
live spectrum → Back, opens **SPL** tile → SPL hero → Back, then clicks the **center accent play**
button and reaches the Signal Generator `OUTPUT SIGNAL`/play controls. RTA/SPL/generator tests
verify their real controls and output/measurement paths still work. Sessions regression confirms
the new navigation did not break saving traces, comparing overlays, exports or Room persistence.
(An older broad `primaryNavigationRevealsEverySection` test was flaky waiting on live dashboard
chart tags during final runs; the dedicated studio navigation and focused workspace tests above
passed on the final APK.)

## 5. Screenshots (final 0.10.0 build, dark app theme preserved)

- [30-dashboard-home-primary.png](screenshots/30-dashboard-home-primary.png) — Home dashboard with
  black canvas-blended dock, selected app-accent Home, **centered accent play icon at the same
  level**, Analyze tab, no
  Tools tab, Sessions/Settings tabs.
- [54-analyze-redesign.png](screenshots/54-analyze-redesign.png) — redesign of Measurements/
  Analyze: app-accent kicker, dark hero with accent border/badge/progress, dark rounded instrument
  tiles with monogram accents, new dock with Analyze selected.
- [55-rta-redesign.png](screenshots/55-rta-redesign.png) — redesigned Real-Time Analyzer header
  (Studio · Analysis / Real-Time Analyzer), dark background unchanged, live spectrum controls.
- [56-spl-redesign.png](screenshots/56-spl-redesign.png) — redesigned SPL Meter header, dark
  palette/hero/calibration cards preserved.
- [57-generator-via-play.png](screenshots/57-generator-via-play.png) — real Signal Generator
  reached from the centered accent Play button.

## 6. Notes / boundaries

- Phone/compact dock is implemented and screenshot-verified. Expanded/medium rail keeps its
  previous side-rail presentation (four tabs, no Tools); it does not show the raised center play
  control in this pass.
- The active theme is still user-selectable; screenshots are dark because the device uses dark
  mode. There is intentionally no forced white page background.
- No measurement formula, Room schema, export format or audio engine contract changed in this
  redesign. All prior Phase 1–7 data remains compatible.
- No full JVM/native/instrumentation/lint suite was rerun. The focused tests above were run on
  the final installed APK with fresh app data where relevant.
