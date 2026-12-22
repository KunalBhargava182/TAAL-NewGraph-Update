# SUPERMASTER_TAAL_V3_UI_KIT.md: `taal-v3-ui-kit` Module Reference

**Read this before touching `taal-v3-ui-kit`.** Written 2026-12-22 on `TaalV3Branch`, by the
session that built the module. Verified against source, the release AAR (`javap`) and a device run.

---

## 1. Overview

| | |
|---|---|
| Gradle module | `:taal-v3-ui-kit` (`TaalV3Branch` only) |
| Ships as | `taal-ui-kit.aar`, version **3.0.0** (`TaalUiKit.VERSION`), in `dist/taal-sdk-3.0.0/` |
| Namespace / package | `com.musediagnostics.taal.uikit` (SAME as the old `:taal-ui-kit` on purpose) |
| Depends on | `api(project(":taal-v3-core"))`, MPAndroidChart (`api`), androidx (see `build.gradle.kts`) |
| minSdk / compileSdk | 26 / 34, Java/Kotlin 17, `-Xjvm-default=all`, viewBinding |
| Resource prefix | `tuk_` (`resourcePrefix`). Exception: style `Theme.TaalUiKit` (March name, kept) |
| Release | obfuscated; internals in `com.musediagnostics.o.v3uikit` |
| Build | `./gradlew :taal-v3-ui-kit:assembleRelease` → `build/outputs/aar/taal-v3-ui-kit-release.aar` (~1.4 MB) |

**What it is:** the TAAL v3 screens as a **drop-in upgrade of the March 21, 2026
`taal-ui-kit.aar`**: same `TaalRecorderActivity` / `TaalPlayerActivity`, same `getIntent(...)`
signatures and defaults, same extras (`"preFilter"`, `"preAmplification"`,
`"recordingTimeSeconds"`, `"filePath"`) and result (`RESULT_FILE_PATH = "filePath"`). Screens
are the v3 `app` PcgScale flow. Keep-list: `docs/taal-v3/TAAL_V3_SDK_COMPATIBILITY.md`.

**Built from:** the stemz UI kit (`taal-stemz-ui-kit`, StemzAppBranch) for the SDK structure
(host activity, nav graph, config through the intent, prefixed resources, tests), then the v3
`app` behaviour ported in. The in-repo apps keep using the old `:taal-ui-kit`.

---

## 2. Public API

| Class | Members |
|---|---|
| `TaalRecorderActivity` | `getIntent(context, preFilter = "HEART", preAmplification = 5, recordingTimeSeconds = 300)` (March, unchanged, no `@JvmStatic`, Java: `Companion.getIntent`); `@JvmStatic getIntent(context, options: TaalUiOptions)`; `EXTRA_PRE_FILTER`, `EXTRA_PRE_AMPLIFICATION`, `EXTRA_RECORDING_TIME_SECONDS`, `RESULT_FILE_PATH`; `storeResult`, `finishWithResult`, `discardAndFinish` (March, kept) |
| `TaalPlayerActivity` | `getIntent(context, filePath)` (March); `@JvmStatic getIntent(context, filePath, options)`; `EXTRA_FILE_PATH = "filePath"`. Blank path → `IllegalArgumentException` |
| `TaalSavedRecordingsActivity` (new) | `@JvmStatic @JvmOverloads getIntent(context, options = TaalUiOptions())` |
| `TaalUiOptions` (new) | data class, all ON by default: `preFilter "HEART"`, `preAmplification 10`, `recordingTimeSeconds 300`, `publicFolderName "Taal Saved Audios"`, `heartSoundAnalysis`, `listenButton`, `cleanGraph`, `shareWithGraph`, `filters` (all 6). `Builder` for Java |
| `TaalUiKit` (new) | `VERSION`, `fileProviderAuthority()`, `suspend exportGraphPng()`, `suspend exportGraphPdf()` |
| `TaalHostActivity` | abstract base of the 3 activities (internal constructor) |
| `util.WavCropper`, `dsp.HeartBpmCalculator` | March utilities, copied from `:taal-ui-kit`, kept |
| `graph.PcgScaleEcgPaperView`, `graph.PcgScaleWaveformView`, `segmentation.PcgSegmentationView` | reusable views |

`TaalUiConfig` (internal) turns the intent into settings for every screen (`TaalUiConfig.from(activity)`):
clamps pre-amp 0 to 30, time 1 to 300, unknown filter → HEART, `filters` filtered to the 6 names,
`preFilter` not in `filters` → first allowed.

---

## 3. Screens (`res/navigation/tuk_nav_taal.xml`)

| Screen | v3 behaviour (vs the stemz UI kit it came from) |
|---|---|
| `recording/PcgScaleRecordingFragment` | Layout = v3 `app` recorder layout with `tuk_` resources. 6 filter buttons (`filterHeart/Lungs/Bowel/Pregnancy/Info(=FULL_BODY)/Custom`, shown per `filters`); listen button ported from stemz-app `e4c4be4` (hidden if `listenButton = false`); live Clean Graph `liveForFilter(filter)` (none if `cleanGraph = false`); BPM `INVISIBLE` for LUNGS/BOWEL/FULL_BODY; stop at `recordingTimeSeconds` (`autoStopJob`, recorder ceiling +5 s, max 300); `startRecording(isRetry)`; placement dialog per filter |
| `player/PcgScalePlayerFragment` | Clean Graph `forFilter(filterName)`; `cleanGraph = false` → original trace, toggle row hidden |
| `player/PcgScaleReviewFragment` | same Clean Graph rules; Analyze only if `heartSoundAnalysis` AND file prefix HEART or CUSTOM (`ANALYZE_FILTERS`) AND `_raw.wav` exists |
| `player/SaveRecordingFragment` | `{FILTER}_{name}_filtered.wav` + `_raw.wav` in `filesDir/saved/`, copy to `Music/<publicFolderName>/`, `TaalHostActivity.onRecordingSaved()` sets RESULT_OK |
| `player/SavedRecordingsFragment` | one share button: `shareWithGraph` → WAV + PNG (`GraphShareBundler`), else WAV only (`.share_tmp/`, clean name); icons per filter |
| `segmentation/*` | from stemz UI kit (report, full-screen landscape chart with orientation restore, PDF exporter) |

`share/RecordingDisplayName`: prefixes `FULL_BODY, PREGNANCY, CUSTOM, LUNGS, BOWEL, HEART`
(longest first); **no prefix (March 21 recordings) → HEART**. `share/GraphShareBundler`,
`GraphShareExporter` (PNG + PDF writers), `ShareRequest` are the v3 `app` versions (WAV + PNG).
Placement images: `tuk_placement_*.webp` (converted from the app PNGs, 12 to 323 KB each).

---

## 4. Tests and verification

- `./gradlew :taal-v3-ui-kit:testDebugUnitTest`: green (`RecordingDisplayNameTest` incl. March
  unprefixed names, `ShareRequestTest` WAV + PNG, `PcgStripLayoutTest`).
- javap check vs the March `taal-ui-kit.aar`: 0 missing members (activities now extend
  `TaalHostActivity`, which extends `AppCompatActivity`).
- `docs/taal-v3/compat-client/`: a March-guide client builds with March and v3 AARs (debug +
  minified release; v3 also with client Java 1.8 / 11 / 17) and ran on SM-A065F + TAAL_PRO
  (recorder from the old `getIntent`, Lungs recording saved, `RESULT_OK` + `filePath`, player).
- **Found during that run:** clients must add `androidx.databinding:viewbinding:8.8.1`, otherwise
  `NoClassDefFoundError: androidx/viewbinding/ViewBindings` when a screen opens. In the guide.

---

## 5. Known issues / gotchas

- Same namespace as `:taal-ui-kit`: never both in one app.
- Clients using the `.aar` file must add: onnxruntime-android 1.29.0, cardview, viewpager2, viewbinding 8.8.1 (plus the March list). See the v3 guide §4.
- Player/Review label under the play button reads "Stop Recording" while playing (inherited from the app/stemz kit, cosmetic).
- Recorder title reads "PCG Scale Recorder" (same as the v3 app).

---

## 6. Changelog

| Date | Change | Notes |
|---|---|---|
| 2026-12-22 | Module created (TAAL v3 SDK 3.0.0) | From the stemz UI kit + v3 `app` features (6 filters, listen, per-filter Clean Graph, BPM rule, Analyze Heart/Custom, WAV + PNG share, options). March 21 API kept. Guide: `dist/taal-sdk-3.0.0/TAAL_SDK_V3_INTEGRATION_GUIDE.{md,docx,pdf}`. Core: see `SUPERMASTER_TAAL_V3_CORE.md` |
