# SUPERMASTER_TAAL_V3_UI_KIT.md: `taal-v3-ui-kit` Module Reference

**Read this before touching `taal-v3-ui-kit`.** Written 2026-12-22 on `TaalV3Branch`, by the
session that built the module. Verified against source, the release AAR (`javap`) and a device run.

---


> ## ⚠️ VERY IMPORTANT: v3 IS THE REAL TAAL APP NOW
> **TAAL v3 (app version 3.0.0 + SDK 3.0.0) is the real, current TAAL app. Its code lives on the `TaalV3Branch` branch.**
> Always build, fix and release the TAAL app and the TAAL SDK from `TaalV3Branch`. Other branches (`AppBranch`, `main`, `StemzAppBranch`) are older or separate work: do not release the TAAL app from them.
> **Official GitHub repo for TAAL v3:** `KunalBhargava182/TAAL-NewGraph-Update` (git remote `newrepo`), branch `TaalV3Branch`. Push v3 work there. (A copy of `TaalV3Branch` was also pushed once to `KunalBhargava182/TaalApp-Information-Feature` on 2026-12-24 by mistake; that repo is not the v3 home.)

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
- Recorder title reads "PCG Scale Recorder" (same as the v3 app).
- Edge-to-edge: `TaalHostActivity.applySystemBarInsets()` pads the nav host by systemBars + displayCutout (bottom = max with IME) and sets light status/nav bar icons. Required for client targetSdk 35+ on Android 15/16; on target 34 the insets reach the view as 0, so nothing changes. Don't remove it.
- `TaalHostActivity` must set the nav graph on EVERY onCreate (the full-screen chart rotates and recreates the activity). It also re-applies the saved RESULT_FILE_PATH after recreation.
- Never cache `binding.*` views in `by lazy` in a fragment: the view is rebuilt when coming back from another screen.
- `testReleaseUnitTest` fails with NoClassDefFoundError because release classes are obfuscated; run `testDebugUnitTest`.
- Report Back (`SegmentationReportFragment.goToSavedRecordings()`): pop to Saved Recordings only if it is on the back stack, else plain Back. `TaalPlayerActivity` starts at the review screen with no Saved Recordings behind it; navigating to it made a Back loop.
- Review screen back arrow: `navigateUp()` returns false on the first screen of `TaalPlayerActivity`, so finish the activity.
- `TaalHostActivity` sets `window.navigationBarColor = WHITE` on API 27+: on client target 34 the bar is system-drawn and stayed black under the dark nav icons. Target 35+ ignores it.

### Release package (what clients get)

- Send only `taal-core.aar`, `taal-ui-kit.aar` and `TAAL_SDK_Integration_Guide_v3.0.0.pdf` (guide §7). Sent 2026-12-24 via the Drive folder "TAAL-SDK_v3" as `taal-core.zip`, `taal-ui-kit.zip` (each holds the AAR), the PDF and `Taal-App.apk` (link not stored in the repo). The `.md` and `.docx` in `dist/taal-sdk-3.0.0/` are the editable sources.
- Rebuild the guide after any `.md` change: DOCX + HTML with the July-style builder, PDF from the HTML with Edge headless. Check no em dashes and no personal names, paths or tool names in the text or metadata (author is "MUSE Diagnostics").
- Guide-only tester rule: the guide must be complete on its own (no AAR decompiling). Gaps are tracked in `docs/taal-v3/TAAL_V3_GUIDE_GAPS.md`.
- Accepted, not bugs (product decisions, do not fix without asking): unplug discards the partial recording; Delete keeps the Music copy; live BPM jumps with noise, Pregnancy max 150; Heart placement image typos (owner will replace); average systolic interval can look too long on noisy recordings (S1/S2 paired by index in taal-v3-core); icon "grey" is #333333; guide does not mention Back blocked while recording or Back after the report; after Save, Back goes Saved Recordings > recorder > client (no direct return, to be decided).

---

## 6. Changelog

| Date | Change | Notes |
|---|---|---|
| 2026-12-22 | Module created (TAAL v3 SDK 3.0.0) | From the stemz UI kit + v3 `app` features (6 filters, listen, per-filter Clean Graph, BPM rule, Analyze Heart/Custom, WAV + PNG share, options). March 21 API kept. Guide: `dist/taal-sdk-3.0.0/TAAL_SDK_V3_INTEGRATION_GUIDE.{md,docx,pdf}` (replaced 2026-12-24). Core: see `SUPERMASTER_TAAL_V3_CORE.md` |
| 2026-12-24 | System bar insets in `TaalHostActivity` | Fixes screens drawn under status/nav bar when the client targets SDK 35+ (found by the guide-only tester on Android 16). Verified on SM-A065F at target 34 and 36. Guide replaced by `TAAL_SDK_Integration_Guide_v3.0.0.{md,docx,pdf}` (July 2.0.0 layout + version history) |
| 2026-12-24 | Tester bug fixes | Nav graph set on every create (crash after full-screen chart, X button), result kept across rotation, report reuses result, `filterButtons` getter (filters option lost), device icon reads real state, "Stop Playing" label, full-screen ignores cut-out padding. See docs/taal-v3/TAAL_V3_GUIDE_GAPS.md round 2 |
| 2026-12-24 | Recorder keeps last-used filter, Custom range and pre-amp | `PcgScaleRecordingViewModel.userSettingsInitialized`: options are only starting values; after first show the fragment restores the VM values on view rebuild and onResume. Guide 12.5, 14, 15 and Version History updated |
| 2026-12-24 | Custom range validation | Text watchers store the typed value unclamped so the pre-record check refuses 0 Hz and > 24,000 Hz (was silently 1 Hz). Full device check passed (see TAAL_V3_GUIDE_GAPS.md) |
| 2026-12-24 | Player Back loop, Player arrow, target 34 nav bar | Rebuild tester round: report Back pops to Saved Recordings only if it is on the stack, else plain Back (TaalPlayerActivity looped Saved Recordings/report). Review screen arrow finishes the activity when it is the first screen. `TaalHostActivity` sets a white navigation bar on API 27+ (target 34 showed dark buttons on black). Guide 8.5 and 12.4 notes added |
| 2026-12-24 | Guide edits + release package | Version History 3.0.0 row shortened; "Before You Start" removed; §3.2 step 3 and §8 step 3 dependency lists commented "From 2.0.0" / "New in 3.0.0" / standard libraries (2.0.0 list taken from the July guide); §7 folder structure is only the 2 AARs + the PDF. Privacy scan of MD/DOCX/PDF text and metadata clean. Tester round 4 (update check): 11/11 pass on target 36 and 34 |
