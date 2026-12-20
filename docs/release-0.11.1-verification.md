# SPECTRA 0.11.1 — smaller instrument rows + accent Play glow

**Release:** 0.11.1, versionCode 16. APK: [SPECTRA-0.11.1-debug.apk](../SPECTRA-0.11.1-debug.apk)
(33,326,405 bytes, SHA-256
`9ABAE32761012FE7627951BEAD913524DA75446F996CA3366E4FD9E188F8F707`).

## Changes

- **Measurements / Analyze instrument rows:** title text reduced from **21 sp to 18 sp**
  (`lineHeight 24 sp`, Medium weight); matching trailing accent arrows reduced to `titleMedium`.
  Page title/overline and the cardless four-row layout are unchanged.
- **Play button accent shadow:** the centered **66 dp** app-accent Play button in the studio dock
  now has a stronger accent-coloured shadow plus an explicit soft radial accent glow drawn behind
  the circle (radial gradient from accent 52% → 22% → transparent over ~62 dp radius, elevation
  18 dp, accent ambient/spot shadow). Sized/positioned exactly as before so it remains centered
  and level with the other icons; it blends into the canvas background. No new colour token.

## Verification on final 0.11.1 APK

Per standing instruction **no full suite was run**.

| Test | Result | Evidence |
| --- | --- | --- |
| `studioNavigationOpensAnalyzeRtaSplAndGeneratorFromCenterPlay` | **OK (1 test), 15.231 s** | [studio log](evidence/release-0.11.1-studio-focused.txt) |
| `playRippleTransitionAppearsWhileOpeningGenerator` | **OK (1 test), 4.995 s** | [ripple log](evidence/release-0.11.1-ripple-focused.txt) |

Final screenshots were recaptured on 0.11.1: [54-analyze-redesign.png](screenshots/54-analyze-redesign.png)
shows the smaller row text and accent glow; [30-dashboard-home-primary.png](screenshots/30-dashboard-home-primary.png)
shows the glow on Home; [58-play-ripple-transition.png](screenshots/58-play-ripple-transition.png)
shows the mid-transition ripple/glow frame. Earlier focused RTA/SPL/generator/sessions tests passed
on 0.11.0 and were not rerun because 0.11.1 only changes row typography and the Play glow/shadow.
Final APK installed on the device; test APK removed, app data cleared and phone left on Home.
