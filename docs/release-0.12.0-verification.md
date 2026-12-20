# SPECTRA 0.12.0 — short descriptions, softer Play glow, signed release

**Release:** 0.12.0, versionCode 17. Signed release APK:
[SPECTRA-0.12.0-release.apk](https://github.com/vista-chris/spectra/blob/main/releases/SPECTRA-0.12.0-release.apk)
(local: [SPECTRA-0.12.0-release.apk](../SPECTRA-0.12.0-release.apk)).
Release APK size: **28,847,747 bytes**, SHA-256
`1C348773C02D3C96C30F89607FCACB5833DA8D75AF0D161385272F70C955E937`.

## Changes

- **Measurements/Analyze rows:** kept the reduced **18 sp** titles and added a short secondary
  description under each title at 13 sp/18 sp, onSurfaceVariant:
  - Real-Time Analyzer — *Real-time spectrum analysis*
  - SPL Meter — *Sound pressure level*
  - Transfer Function — *Magnitude, phase and coherence*
  - Impulse Response — *Impulse response and decay*
  (Reused the existing accurate `quick_*` strings; no long marketing copy returned.)
- **Play glow reduced:** the 66 dp centered accent Play button keeps its size/position and accent
  colour, but the glow is now much quieter: radial glow radius reduced from 94% to **70%** of the
  button size, opacity from 52%/22% to **28%/10%**, shadow elevation from 18 dp to **10 dp**, and
  accent ambient/spot shadow alpha reduced from 85%/95% to **48%/56%**. Still present, no longer a
  large halo.
- Cardless Analyze/RTA/SPL pages, dock, and 300 ms play-origin ripple transition are otherwise
  unchanged from 0.11.x.

## Release build and signing

- Built with **`:app:assembleRelease`**. Release output is non-debuggable:
  installed `pkgFlags=[ HAS_CODE ALLOW_CLEAR_USER_DATA ]`, `versionName=0.12.0`,
  `versionCode=17`.
- `app/build.gradle.kts` now reads release signing from an ignored local `keystore.properties` and
  a generated local release key at `.tooling/release/spectra-release.jks`. **Neither the keystore
  nor its passwords are committed to GitHub.** Keep `.tooling/release` and the root
  `keystore.properties` safe: future APK updates must be signed with the same key.
- `apksigner verify --verbose --print-certs` says **Verifies**, APK Signature Scheme v2 true,
  signer DN `CN=SPECTRA, OU=Release, O=SPECTRA, L=Nairobi, C=KE`, certificate SHA-256
  `8d84148b15da4f19562fae746b1d46903197e227f75c798ba8d54118e13c41d1`. Full log:
  [apksigner evidence](evidence/release-0.12.0-apksigner.txt).
- The signed release replaced the debug install on the Xiaomi (MIUI USB-install prompt accepted).
  The release APK is committed under `releases/` so the GitHub checkout includes the runnable app;
  debug APKs remain ignored.

## Verification

- **Debug instrumentation on the same 0.12.0 sources (focused; no full suite):**
  - `studioNavigationOpensAnalyzeRtaSplAndGeneratorFromCenterPlay`: **OK (1 test), 28.932 s**
    [log](evidence/release-0.12.0-studio-focused.txt)
  - `playRippleTransitionAppearsWhileOpeningGenerator`: **OK (1 test), 5.133 s**
    [log](evidence/release-0.12.0-ripple-focused.txt)
- **Signed release smoke on device:** release installed and launched; fresh Home live; Analyze UI
  hierarchy contained **all eight** expected title/description strings; tapping the center Play
  opened the real Signal Generator (`Signal Generator`, `OUTPUT SIGNAL`, `1 kHz sine` found).
  Details: [release smoke summary](evidence/release-0.12.0-targeted-summary.txt).
- Release app data was cleared, RECORD_AUDIO granted, app left installed and phone on launcher;
  test APK is absent. RTA/SPL/generator/session focused regressions passed on 0.11.0/0.11.1 and
  were not rerun because this change only affects row subtitles, glow strength and signing config.

## Screenshots (0.12.0)

- [54-analyze-redesign.png](screenshots/54-analyze-redesign.png) — **signed release** caption:
  smaller titles with four short descriptions; subtle accent glow on Play.
- [30-dashboard-home-primary.png](screenshots/30-dashboard-home-primary.png) — **signed release**
  Home with quieter glow.
- [57-generator-via-play.png](screenshots/57-generator-via-play.png) — signed release Signal
  Generator opened from Play.
- [55-rta-redesign.png](screenshots/55-rta-redesign.png),
  [56-spl-redesign.png](screenshots/56-spl-redesign.png) — cardless pages (debug captures of same
  UI sources).
- [58-play-ripple-transition.png](screenshots/58-play-ripple-transition.png) — mid-transition
  ripple frame from the debug instrumentation (transient test evidence).

## Repository

Pushed to <https://github.com/vista-chris/spectra> on `main` (with release tag `v0.12.0`). The
remote previously contained only an initial `LICENSE`; that MIT license is retained alongside the
imported source, docs, screenshots and signed release artifact. Signing secrets and local
validation/tooling directories are ignored.
