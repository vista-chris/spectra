# SPECTRA 0.6.1 — dashboard top, Settings spacing, Audio I/O and band cleanup

**Release:** 0.6.1, versionCode 9. APK: [SPECTRA-0.6.1-debug.apk](../SPECTRA-0.6.1-debug.apk)
(32,688,237 bytes, SHA-256
`C027A78740DE3E5891AF32891C47CBEF1473AF6CD7BF695B0A6ED281824590A2`).

## What changed

- **Dashboard top section matches the attached segmented control.** `DashboardModuleToggles` now
  uses the generator `SpectraSegmentedControl` visual language: filled `surfaceVariant` rounded
  outer container (14 dp shape), hairline border, 3 dp inset and four equal-width segments.
  Enabled RTA / SPL / SPECTRO segments use the selected dark surface pill + outline + white text;
  disabled modules are neutrally grey with no pill. PAUSE / RESUME is the fourth equal action
  segment (neutral text). Icons were removed from this row to mirror the attached text-only
  selector. Module toggles still expose Role.Switch semantics and unchanged test tags; the pause
  action keeps `dashboard-live-toggle`.
- **BANDS / AVG / WEIGHT are aligned equally.** Each of the three equal-weight columns now centers
  its control (`contentAlignment = Alignment.Center`) instead of left-aligning inside the column,
  giving equal horizontal gaps above SPL on phone, wide and short layouts.
- **Audio I/O removed from Tools.** The Tools page no longer shows the duplicate Audio I/O summary
  card or accepts a devices callback. Audio I/O remains reachable in **Settings → Audio → Audio
  I/O**; Settings already owned the monitor summary/action, so this makes it the single entry.
  Tools now contains the Signal Generator card and routing note only. Copy was updated to point
  to Settings for the microphone, generator output route and Audio I/O.
- **Settings redesigned like the Signal Generator page.** Removed all `SpectraCard` surfaces,
  backgrounds, borders and in-card hairlines from Appearance, Interaction, Audio, Microphone,
  Signal Generator output and About/Diagnostics. Content now sits flat on the page background
  with the same overline + title/body hierarchy as the generator.
- **Settings section spacing improved** (follow-up request: sections were too close). Each
  section label and its content are now grouped into one `SettingsSection` with a 10 dp
  label→content gap and **24 dp internal bottom padding**, in addition to the page's 16 dp item
  spacing: about **40 dp between section groups**. Internal groups inside Interaction and Audio
  use 18 dp gaps. The screenshot 44 confirms the final rhythm.
- **Removed 1/12 and 1/24 OCT bands.** `RtaBandResolution` now contains only ONE / THIRD / SIXTH
  (`1/1`, `1/3`, `1/6`). Both the dashboard BANDS dropdown and RTA workspace band segmented control
  list only these three. Removed `rta_band_1_12` / `rta_band_1_24` strings, capability-list text,
  label cases and the obsolete 36b (1/24) screenshot. Existing DataStore values named `TWELFTH`
  or `TWENTY_FOURTH` safely fall back to THIRD via the repository's `parseEnum` fallback. The
  dashboard 1/6 local-16K-FFT behavior is unchanged; 1/12 and 1/24 are no longer offered or
  deep-link resolvable. The native analyzer is intentionally left intact; this is an app/model/
  UI scope removal.

## Targeted verification on final 0.6.1

Per instruction, **no full JVM/native/instrumentation suite was run**. Only the touched paths were
tested. Device: Xiaomi 24117RN76G, Android 16/API 36, serial `or5heaskjnmvqkqc`, 1080×2400 @450 dpi.

| Check | Result | Evidence |
| --- | --- | --- |
| Updated `RtaSettingsTest` (enum band list is exactly 1,3,6) | PASS | [model unit log](evidence/release-0.6.1-bandmodel-unit-focused.txt) |
| `primaryNavigationRevealsEverySection` + `dashboardAutoStartsAllGraphsTogglesThemIndependentlyAndPauses` | **OK (2 tests), 72.473 s** | [dashboard/navigation log](evidence/release-0.6.1-dashboard-navigation-focused.txt) |
| `microphoneSettingsPreferTopAndSwitchInput` after cardless Settings + spacing | **OK (1 test), 9.734 s** | [microphone log](evidence/release-0.6.1-microphone-focused.txt) |
| `generatorUsesRulerPlayFaderAndSettingsRouting` after cardless Settings + spacing | **OK (1 test), 17.826 s** | [generator log](evidence/release-0.6.1-generator-focused.txt) |
| `rtaWorkspaceShowsRealSpectrumAndStopsCleanly` after fine-band removal | **OK (1 test), 21.042 s** | [RTA log](evidence/release-0.6.1-rta-focused.txt) |

The navigation/dashboard pair additionally asserted:
- `Audio I/O` is not present on Tools; `Audio I/O` is present in Settings after scrolling to AUDIO.
- The dashboard banding dropdown has tag `dashboard-rta-band-6`, and **no tags**
  `dashboard-rta-band-12` or `dashboard-rta-band-24`; selecting 1/6 still updates `1/6 OCT` and
  restoring 1/3 still works.
- All three module toggles and Pause→RESUME→PAUSE still work through the new segmented top;
  cursor, averaging, weighting and banding checks continue to pass.

The first microphone rerun after the cardless change exposed that its test clicked a selector
without scrolling it fully into view. The test now calls `performScrollTo()` before the same
click (and the generator's Settings route selector does the same); both passed on the final APK.
The final spacing change was followed by the microphone and generator reruns above.

## Screenshots (final 0.6.1)

- [43-dashboard-segmented-top.png](screenshots/43-dashboard-segmented-top.png) — rounded dashboard
  top segmented control and centered BANDS/AVG/WEIGHT above SPL.
- [25-dashboard-live-all.png](screenshots/25-dashboard-live-all.png) — full dashboard after top
  redesign.
- [44-settings-cardless.png](screenshots/44-settings-cardless.png) / [05-settings.png](screenshots/05-settings.png)
  — cardless Settings with final generous section spacing.
- [03-tools.png](screenshots/03-tools.png) — Tools with Audio I/O card removed.
- [41-settings-generator-output-selector.png](screenshots/41-settings-generator-output-selector.png),
  [42-settings-microphone-selector.png](screenshots/42-settings-microphone-selector.png) —
  cardless Settings form selectors after spacing.
- [35-dashboard-rta-banding-menu.png](screenshots/35-dashboard-rta-banding-menu.png) — only
  1/1, 1/3, 1/6; old 36b 1/24 screenshot removed.
- [21-generator-idle.png](screenshots/21-generator-idle.png), [22-generator-live-sine.png](screenshots/22-generator-live-sine.png),
  [23-generator-stopped.png](screenshots/23-generator-stopped.png) — generator unchanged visually
  and re-verified on this build.

## Limitations / notes

- No full suite, lint, or native host test rerun; only compile (`:app:assembleDebug`,
  `:app:assembleDebugAndroidTest`) and the focused tests listed above.
- The tablet capture 31 is retained from 0.5.2 and was not refreshed for the 0.6.1 top style.
- 1/12 and 1/24 native computation still exists as a library capability, but nothing in the app
  model, dashboard or RTA workspace offers or accepts it. Old saved settings resolve to 1/3.
- No physical acoustic calibration, external hardware or forced device disconnection was used.
