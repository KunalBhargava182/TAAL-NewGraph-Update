# SUPERMASTER_TAAL_V3_CORE.md: `taal-v3-core` Module Reference

**Read this before touching `taal-v3-core`.** Written 2026-12-22 on `TaalV3Branch`, by the
session that built the module. Verified against source and the release AAR (`javap`).

---


> ## ⚠️ VERY IMPORTANT: v3 IS THE REAL TAAL APP NOW
> **TAAL v3 (app version 3.0.0 + SDK 3.0.0) is the real, current TAAL app. Its code lives on the `TaalV3Branch` branch.**
> Always build, fix and release the TAAL app and the TAAL SDK from `TaalV3Branch`. Other branches (`AppBranch`, `main`, `StemzAppBranch`) are older or separate work: do not release the TAAL app from them.
> **Official GitHub repo for TAAL v3:** `KunalBhargava182/TAAL-NewGraph-Update` (git remote `newrepo`), branch `TaalV3Branch`. Push v3 work there. (A copy of `TaalV3Branch` was also pushed once to `KunalBhargava182/TaalApp-Information-Feature` on 2026-12-24 by mistake; that repo is not the v3 home.)

## 1. Overview

| | |
|---|---|
| Gradle module | `:taal-v3-core` (`settings.gradle.kts`, `TaalV3Branch` only) |
| Ships as | `taal-core.aar`, version **3.0.0** (`BuildConfig.SDK_VERSION`), in `dist/taal-sdk-3.0.0/` |
| Namespace / package | `com.musediagnostics.taal` (SAME as the old `:taal-core` on purpose) |
| minSdk / compileSdk | 26 / 34 (26 because ONNX Runtime needs it; March SDK was 24) |
| Java / Kotlin | 17, `-Xjvm-default=all` |
| Release | `isMinifyEnabled = true`, `proguard-rules.pro` keeps the public API |
| Build | `./gradlew :taal-v3-core:assembleRelease` → `build/outputs/aar/taal-v3-core-release.aar` (~476 KB) |

**What it is:** the TAAL v3 audio engine, built as a **drop-in upgrade of the March 21, 2026
`taal-core.aar`** (commit `2cec7597`, byte-identical to the repo-root `taal-core.aar`). Same
package, classes and signatures, so a client swaps the AAR and their code still compiles. Full
keep-list: `docs/taal-v3/TAAL_V3_SDK_COMPATIBILITY.md`.

**Standalone copy:** the in-repo apps (`app`, `stemz-app`, `lungs-app`, `visualizertaal-app`) and
`:taal-ui-kit` keep depending on the old `:taal-core`. Nothing here can break them. The two
modules share a namespace/package, which is fine as long as no single app includes both.

Consumer: `:taal-v3-ui-kit` (`api(project(":taal-v3-core"))`).

---

## 2. Where every file came from

| Package / path | Files | Source | Changes |
|---|---|---|---|
| `com.musediagnostics.taal` | `TaalRecorder.kt` | `:taal-core` (TaalV3Branch) | stemz SDK fixes, see §3 |
| same | `TaalPlayer.kt` | `:taal-core` | none |
| `.core` | `TaalAudioCapture.kt` (+ `RecorderState`) | `:taal-core` | none |
| `.dsp` | `AudioFilterEngine.kt`, `AudioDownsampler.kt`, `HeartResampler.kt` | `:taal-core` | none (all 5 presets + NONE, no hum stage) |
| `.dsp` | `PcgDisplayFilter.kt` (+ `PcgLiveDisplayFilter`, `BiquadCoeffs`, `BiquadState`, `PcgClickRemover`), `PcgSpectralGate.kt` | v3 `app` `ecg/pcgscale/` | package only. Includes `Params.forFilter()` / `liveForFilter()` (per-filter Clean Graph) |
| `.graph` | `PcgTimeScale.kt`, `PcgAmplitudeScale.kt` | v3 `app` `ecg/pcgscale/` | package only |
| `.util` | `PcgWavDecoder.kt` | `taal-stemz-core` | package only |
| `.utils` | `SurrUtils.kt`, `TaalConnectionBroadcastReceiver.kt` | `:taal-core` | none |
| `.segmentation` | `TaalCardiacSegmentation.kt` | `taal-stemz-core` | package only |
| `src/main/kotlin/com/purnacardio/signal/pcg/**` | segmentation algorithm + `android/TcnSegmenterRunner` | `taal-stemz-core` (= `taal-segmentation-core` + `taal-segmentation`, identical apart from line endings) | none |
| `assets/` | `tcn_c200_cardiac_seg.onnx` | `taal-stemz-core` | none, `noCompress += "onnx"` |

`HeartBpmCalculator` is NOT here: the March SDK had it in the ui-kit
(`com.musediagnostics.taal.uikit.dsp`), so v3 keeps it there.

---

## 3. `TaalRecorder` changes vs `:taal-core`

`src/main/java/com/musediagnostics/taal/TaalRecorder.kt`
- `init` sets the engine to `PreFilter.HEART` (old: field said HEART, engine ran NONE 20 to 2000 Hz until `setPreFilter()`).
- `onStateChange(STOPPED)` calls `finalizeFilteredFile()` (old: the time limit left a broken filtered WAV header). Idempotent with `stop()`.
- `reset()` resets the engine (HEART, 0 dB) too.
- `setRecordingTime()` clamps 1 to 300 (`MAX_RECORDING_TIME_SECONDS`); `DEFAULT_RECORDING_TIME_SECONDS = 30` (same as March).
- `setPlayback()` is `@Deprecated` (never did anything) but kept.
- `PreFilter` unchanged: `HEART, LUNGS, BOWEL, PREGNANCY, FULL_BODY`.

`OnInfoListener`: March had 2 abstract methods; v3 adds `onRawProgressUpdate`,
`onDeviceDisconnected`, `onSilentRecordingDetected` with bodies. `-Xjvm-default=all` makes them
real Java `default` methods (verified with `javap`), so Java clients implementing only the 2
old methods still compile (verified in `docs/taal-v3/compat-client/`).

---

## 4. Obfuscation (`proguard-rules.pro`, `consumer-rules.pro`)

- Keeps `public protected *` of every class under `com.musediagnostics.taal.**` except
  `com.musediagnostics.taal.uikit.**` and `dsp.PcgSpectralGate` (internal stage, renamed).
- Keeps all enums, `SegmentationResult`, `S1Result`, `pcg.viz.**`, `ai.onnxruntime.**`.
- Renamed internals go to `com.musediagnostics.o.v3core` (11 classes in the 3.0.0 AAR).
- Strips `Log.v/d/i`.
- Consumer rules keep the same public API in the client's own R8 build.

---

## 5. Tests

`./gradlew :taal-v3-core:testDebugUnitTest`: **93 tests, 0 failures** (2026-12-22).
- `V3CompatibilityTest`: March enum values/order, PreFilter Hz ranges, exception messages,
  GraphicEQState, Clean Graph per-filter params, `SDK_VERSION == "3.0.0"`.
- Copied: `dsp/PcgDisplayFilterTest`, `PcgSpectralGateTest`, `util/PcgWavDecoderTest`
  (stemz SDK), `graph/PcgAmplitudeScaleTest`, `PcgTimeScaleTest` (v3 app), and the
  `com.purnacardio` segmentation tests.

API check against the March AAR (2026-12-22): `javap -public -constants` of every March public
class compared with the v3 release AAR: **0 missing members**.

---

## 6. Known issues / gotchas

- Same namespace as `:taal-core`: never put both modules (or both AARs) in one app ("Duplicate class").
- A client using the `.aar` file must add `onnxruntime-android:1.29.0` itself (AARs carry no dependency metadata).
- `MAX_FREQUENCY_HZ = 2000` in `TaalAudioCapture` is still not enforced (inherited, see `SUPERMASTER_TAAL_CORE.md` §9).
- `TaalConnectionBroadcastReceiver` fires for any USB device (inherited).

---

## 7. Changelog

| Date | Change | Notes |
|---|---|---|
| 2026-12-22 | Module created (TAAL v3 SDK, version 3.0.0) | Engine from `:taal-core` + stemz recorder fixes, Clean Graph/graph maths from the v3 `app`, segmentation + model from `taal-stemz-core`. 93 unit tests green; javap API check vs March 21 AAR: 0 missing. Client compatibility test: `docs/taal-v3/compat-client/`. Consumer: `:taal-v3-ui-kit` (see its SUPERMASTER) |
| 2026-12-24 | Released as `taal-core.aar` 3.0.0, no code change after the first build | Same file through all tester rounds (476,208 bytes, `dist/taal-sdk-3.0.0/`). Known, accepted: `systolicIntervalsMs` pairs S1/S2 by index, so a missed or extra sound on a noisy recording shifts later pairs and the average can exceed one beat (owner decided: no change for now). Release summary: root `SUPERMASTER.md` §9 |
