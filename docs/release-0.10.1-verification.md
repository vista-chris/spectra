# SPECTRA 0.10.1 — restored page designs, retained studio dock with 66 dp center play

**Release:** 0.10.1, versionCode 14. APK: [SPECTRA-0.10.1-debug.apk](../SPECTRA-0.10.1-debug.apk)
(33,326,397 bytes, SHA-256
`12452F9B8DCB4588361FCDDC6CAAC7F067821AF5771135F3FA7F21DA9633C2C5`).

## What changed

- **Reverted the three recent page redesigns to their previous designs (0.9.0):**
  - **Measurements / Analyze:** restored `SpectraPageHeader` + `PhaseFoundationCard` +
    `InstrumentSummaryCard` list with `Reveal`; removed the studio hero, custom instrument tiles,
    studio kicker/overline and custom monogram cards.
  - **Real-Time Analyzer:** restored `SpectraTopAppBar` and its previous title/header; graph,
    controls and footer layout are the prior design.
  - **SPL Meter:** restored `SpectraTopAppBar` and its previous header/hero/calibration layout.
  - Deleted the temporary `StudioUi.kt` (`StudioTopBar`, `StudioOverline`, custom accent token)
    and removed the temporary light studio theme helper. No forced white backgrounds exist.
- **Kept the requested studio navbar** on compact phones:
  - Home · Analyze · center Play · Sessions · Settings; **Tools page remains removed**.
  - Dock background = `SpectraTheme.colors.canvas`, **black in dark mode**, no border or light
    rounded bar, so the navbar **blends into the page background**.
  - Selection and the play circle use the **active app accent colour** (`SpectraTheme.colors.primary`,
    warm gold on the dark device theme) — the bespoke orange was removed.
  - **Play button retains its previous 66 dp size**, centered horizontally and at the same
    vertical icon level as the other tabs (bar height adjusted to 82 dp so it fits without
    protruding); play triangle icon 27 dp; tapping opens the real Signal Generator workspace.
- Text/overline palette above page titles from the studio redesign is gone with that redesign;
  previous pages keep their original neutral section labels/top bars.

## Verification on final installed APK

Per standing instruction **no full suite was run**.

| Focused on-device test | Result | Evidence |
| --- | --- | --- |
| `studioNavigationOpensAnalyzeRtaSplAndGeneratorFromCenterPlay` | **OK (1 test), 14.947 s** | [studio nav log](evidence/release-0.10.1-studio-nav-focused.txt) |

This final test confirms: Tools absent; center play + tabs present; Analyze opens the restored
Measurements design (previous hero/list); Real-Time Analyzer opens from its restored card and
shows live spectrum; SPL Meter opens from its restored card and shows the prior screen; center
**66 dp app-accent play button** opens the real Signal Generator (`OUTPUT SIGNAL` and generator
play control). Final screenshots were taken on this build.

Prior focused RTA, SPL, generator and Sessions tests had passed on the 0.10.0 build; the
subsequent change restored those pages' previous, already-tested implementations and only kept
the studio dock, so they were not rerun in full for 0.10.1.

## Final screenshots

- [30-dashboard-home-primary.png](screenshots/30-dashboard-home-primary.png),
  [43-dashboard-segmented-top.png](screenshots/43-dashboard-segmented-top.png) — Home with
  canvas-blended black dock, app-accent selected Home, **66 dp** centered Play at icon level, no
  Tools tab.
- [54-analyze-redesign.png](screenshots/54-analyze-redesign.png) — previous Measurements design
  restored (legacy hero + summary cards) with the new dock.
- [55-rta-redesign.png](screenshots/55-rta-redesign.png) — previous RTA header (SpectraTopAppBar,
  no Studio kicker) and prior content layout.
- [56-spl-redesign.png](screenshots/56-spl-redesign.png) — previous SPL header/layout restored.
- [57-generator-via-play.png](screenshots/57-generator-via-play.png) — real Signal Generator
  opened from the centered 66 dp app-accent Play button.

## Boundaries

- Phone/compact dock only shows the center Play action; expanded/medium rail remains the existing
  four-tab side rail (no Tools).
- No measurement/DSP/Room/export logic was changed by this revert; only presentation and the
  dock/size/colour corrections. Data from 0.9.0/0.10.0 remains compatible.
- No full suite or lint run for 0.10.1.
