# TAAL v3: Feature and Behavior Porting Spec

**Written:** 2026-12-22, on branch `StemzAppBranch`. Copied to `TaalV3Branch` (cut from
`AppBranch`) the same day.

**Plan (decided 2026-12-22): v3 is built in the `app` module FIRST, on `TaalV3Branch`.** The SDK
(core + ui-kit) is made only after `app` is finished and tested. `app` already has most of the
stemz features; §13 lists exactly what was missing in `app` and is being added.
**Purpose:** one place that lists every feature and behavior change in today's `stemz-app`
(the newest, device-tested app) so it can be ported into **TAAL v3**, which will be built as an
SDK (core + ui-kit AARs). TAAL v3 = stemz-app's screens and behavior **plus all the TAAL filters**
from `app` on `AppBranch`.

**Sources this was built from (verify before acting, code wins over this file):**
- `stemz-app/` source on `StemzAppBranch` (latest commit with code: `e4c4be4`, listen preview)
- `app/` source on `AppBranch` (for the full filter set)
- `docs/master/SUPERMASTER_STEMZ_APP.md`, `SUPERMASTER_TAAL_CORE.md`, `SUPERMASTER_TAAL_UI_KIT.md`,
  `SUPERMASTER_TAAL_STEMZ_CORE.md`, `SUPERMASTER_TAAL_STEMZ_UI_KIT.md`
- `docs/sdk-playbook/ANDROID_SDK_PLAYBOOK.md` (how we build core + ui-kit SDKs)

Paths below are short forms:
- `S/` = `stemz-app/src/main/java/com/musediagnostics/taal/app/`
- `SR/` = `stemz-app/src/main/res/`

---

## 1. Quick summary: what TAAL v3 must have

| # | Feature | Source today | Port effort |
|---|---|---|---|
| 1 | Portrait-only app, landscape only for the full-screen segmentation chart | stemz-app | Small |
| 2 | PcgScale recorder: time-true grid, auto-height, no zoom | stemz-app | Copy |
| 3 | **All filters**: Heart, Lungs, Bowel, Pregnancy, Full Body, Custom, with the AppBranch icon-row UI | `app` (AppBranch) | Merge (see §4) |
| 4 | ~~Heart Basic/Hard sub-choice~~ **DROPPED** (decision 2026-12-22) | stemz-app | Do not port |
| 5 | Speaker "listen before recording" button | stemz-app | Copy |
| 6 | Live Clean Graph on the recorder (no toggle), **all filters** | stemz-app | Copy, band must follow the filter (§7) |
| 7 | Clean Graph ON/OFF on Player and Review, **all filters** | stemz-app | Copy, band must follow the filter (§7) |
| 8 | Sample-rate self-correction (Samsung 48 kHz) | stemz-app | Copy |
| 9 | ~~Auto-stop timer~~ **NO auto-stop** (decision 2026-12-22): record until Stop, 300 s ceiling | `app` (AppBranch) | Remove stemz 15 s timer |
| 10 | Pre-amp slider, default 10 dB | stemz-app | Copy |
| 11 | No "Ready to Capture" pop-up; mic permission asked when screen opens | stemz-app | Copy |
| 12 | Save (internal + public Music folder), Saved list, Review, Delete | stemz-app | Copy |
| 13 | Share = WAV + graph PDF (one button) | stemz-app | Copy |
| 14 | Analyze Heart Sounds (segmentation report, PDF, full-screen chart), **Heart and Custom only**, hidden for others | stemz-app + `taal-segmentation` | Copy + filter gate (§9) |
| 15 | Placement guide pop-up (per filter images) | stemz-app / taal-ui-kit | Copy; images for every filter are available (user has them) |
| 16 | BPM on the recorder | stemz-app | Copy; show for Heart and Custom, "--" for others (assumption, see §12) |
| 17 | Bug fixes already made in the stemz SDK | `taal-stemz-core` | Must carry over (see §9) |

---

## 2. App-wide behavior

### 2.1 Screen rotation: portrait only, except the full-screen segmentation chart

| What | How it works today | Where |
|---|---|---|
| Whole app is locked to portrait | `android:screenOrientation="portrait"` on the only Activity | `stemz-app/src/main/AndroidManifest.xml` (MainActivity) |
| Full-screen segmentation chart turns landscape | On open it saves the current orientation, then sets `SCREEN_ORIENTATION_LANDSCAPE`; on close it restores the saved value | `S/ui/segmentation/SegmentationFullScreenFragment.kt:130-158` |
| Saved orientation survives the screen being rebuilt | Kept in the ViewModel (`originalOrientationForFullScreen`), not in the fragment | `S/ui/segmentation/SegmentationViewModel.kt:22` |

**Important:** stemz-app has an orientation-restore **bug fix** in `SegmentationFullScreenFragment.kt`
(found on a Samsung phone) that is NOT in `app`'s copy. Port the **stemz-app** version.

**For the SDK:** each SDK Activity (recorder, player, saved list) must be declared
`screenOrientation="portrait"` in the ui-kit manifest, and the full-screen chart must still be
allowed to switch to landscape and back. The stemz ui-kit already does this; copy its manifest.

### 2.2 Single flow, no login, no patients

The live app is only: Recorder, Player, Save, Saved list, Review, Segmentation report.
Login (splash/OTP/PIN/fingerprint), drawer, patient library, EQ screen, crop, Calibrated,
FullTimeOn and the old Production screens all exist in code but are **unreachable**.
Do NOT port them into v3.

### 2.3 Feature flags (keep this pattern)

Optional features are switched by one constant so they can be turned off with no other change:

| Flag | File | Default |
|---|---|---|
| `SegmentationFeature.ENABLED` | `S/ui/segmentation/SegmentationFeature.kt` | `true` |
| `GraphShareFeature.ENABLED` | `S/ui/graphshare/GraphShareFeature.kt` | `true` |

In the SDK these became config options on `getIntent(...)` (e.g. `heartSoundAnalysis = true`).
Do the same for v3.

---

## 3. Recorder screen (first screen)

File: `S/ui/pcgscale/PcgScaleRecordingFragment.kt`, layout `SR/layout/fragment_pcgscale_recording.xml`.
Title shown: "TAAL Recorder".

### 3.1 Graph

| What | Value | Where |
|---|---|---|
| Time grid | 1 large box = 1 s, 1 small box = 0.2 s | `S/ecg/pcgscale/PcgTimeScale.kt` |
| Visible window | 4 s | `PcgTimeScale` (`DEFAULT_VISIBLE_SECONDS`) |
| Zoom | **Impossible by design**: visible range max and min are locked to the same value; touch off while recording | `S/ecg/pcgscale/PcgScaleWaveformView.kt` |
| Height (Y axis) | Auto: the trace fills about 60% of the height (`TARGET_FILL_FRACTION = 0.60f`), from a median of loud parts per 5 s window | `S/ecg/pcgscale/PcgAmplitudeScale.kt` |
| Grid paper | Custom view drawn behind the chart | `S/ecg/pcgscale/PcgScaleEcgPaperView.kt` |
| Pre-amp hidden from graph | Graph divides out the pre-amp so the trace shows the real sound level (`COMPENSATE_PREAMP_IN_DISPLAY = true`) | `PcgScaleRecordingFragment.kt:151` |
| Trace width | 1.0 dp on recorder (`TRACE_LINE_WIDTH_DP`); AppBranch uses 2.0 dp | `PcgScaleRecordingFragment.kt:154` |
| Live Clean Graph | Live trace is always passed through `PcgLiveDisplayFilter` (no toggle). Display only, never the saved file | `PcgScaleRecordingFragment.kt:125`, `S/ecg/pcgscale/PcgDisplayFilter.kt` |

**Decision (2026-12-22): Clean Graph works for ALL filters.** The live cleaner today is tuned for
**heart** (20 to 500 Hz band). For Lungs/Bowel/Full Body (up to 600 Hz) its band must follow the
selected filter's range, or it would cut part of the signal on the display. See §7.

### 3.2 Sample-rate self-correction

Samsung USB audio often runs at 48 kHz, not 44.1 kHz. If the app assumes 44.1 kHz, every
"1 second" box is really about 1.09 s.
- Starts assuming 44100 (`ASSUMED_SAMPLE_RATE`), then `onSampleRateReported()` fixes the time scale
  and rebuilds the live filter at the real rate.
- Where: `PcgScaleRecordingFragment.kt:762-777` and `:1130-1136`.

### 3.3 Speaker button: listen before recording (added 2026-12-01, commit `e4c4be4`)

Lets the doctor hear the stethoscope live **without recording**, to place it correctly first.

| What | Behavior |
|---|---|
| Button | `listenButton` (MaterialButton, speaker icon), BPM row, right side, just above Record. OFF = outlined #128CB2, ON = filled #128CB2 with white icon. Layout: `fragment_pcgscale_recording.xml:470-500` |
| On tap | `startPreview()` makes a **separate** `TaalRecorder` that writes only a scratch WAV in `cacheDir/preview_listen_*.wav`, plus its own `AudioTrack` that plays the sound |
| Sound | Uses the currently selected filter and pre-amp; moving the pre-amp slider changes the volume live |
| While ON | No graph, no BPM, nothing is saved. Filter buttons are locked |
| Turns itself OFF when | Tap again, Record pressed, app paused (Home / screen off), screen closed, USB unplugged, audio focus lost (e.g. phone call), or after **120 s** (`PREVIEW_MAX_SECONDS`) |
| Record while listening | Preview stops and releases the mic, real recording starts 250 ms later |
| Safety | `previewSession` counter ignores late callbacks from an old preview; `startRecording(isRetry)` retries once after 400 ms if the mic is still busy (`TaalNotAvailableForUseException`) |
| Custom filter check | Refuses to start if the Custom range is blank or invalid ("Fix the Custom filter range first") |
| Must use **blocking** `AudioTrack.write` | Non-blocking write drops samples and sounds like noise |

Tested on device: listen-to-record handoff, Home / screen off, 21 fast taps, 120 s auto-off,
USB unplug while listening, incoming call while listening, no leftover scratch files.

**Not yet in any SDK** (not in `taal-stemz-core` / `taal-stemz-ui-kit` either). v3 is the first SDK to get it.

### 3.4 Pre-amp

- Single slider, 0 to 30 dB, **default 10 dB** on this screen (the older screens default to 5 dB).
- Engine clamp: 0 to 30 dB (`AudioFilterEngine.setPreAmplification`).

### 3.5 Recording rules

| What | Value | Where |
|---|---|---|
| Auto-stop in stemz today | 15 s (`AUTO_STOP_SECONDS = 15`) | `PcgScaleRecordingFragment.kt:163` |
| **v3 decision (2026-12-22)** | **No auto-stop**, same as AppBranch: records until the user taps Stop | `app` |
| Safety ceiling | 300 s (`setRecordingTime(300)`, the SDK clamp max), so a forgotten recording still ends | |
| Files written | Two at once: `_raw.wav` (no processing) and `_filtered.wav` (filter + pre-amp) | `TaalRecorder` |
| "Ready to Capture" pop-up | **Removed** | |
| Mic permission | Asked as soon as the screen opens, not on first tap; does not auto-start recording | |
| After Stop | Goes straight to the Player screen | |

**For v3:** remove the stemz 15 s timer and the stemz SDK's `autoStopSeconds` option. Keep the
time-limit fix in §10 (filtered WAV finalized when the 300 s ceiling ends a recording).

### 3.6 Other recorder UI

- Timer `00:00:00` at the top.
- BPM text under the graph (autocorrelation, every ~5 s, 40 to 200 BPM): `HeartBpmCalculator`.
  v3: show for Heart and Custom, "--" for the other filters (assumption, confirm in §12).
- Device icon top-right: teal when TAAL is connected, grey when not (USB attach/detach receiver).
- Info "i" button: placement guide pop-up (images per filter).
- Folder button at the bottom: opens the Saved list without recording.

---

## 4. Filters (the merge)

### 4.1 What each app has today

| Filter | Range | `app` (AppBranch) PcgScale | `stemz-app` PcgScale | `taal-core` | `taal-stemz-core` |
|---|---|---|---|---|---|
| Heart | 20 to 250 Hz | ✅ | ✅ as **Basic** | ✅ `HEART` | ✅ `LITE` |
| Heart Hard | 20 to 200 Hz | ❌ | ✅ as **Hard** (custom bandpass, local name `HEART_HARD`) | ❌ | ✅ `HARD` |
| Lungs | 100 to 600 Hz | ✅ | ❌ | ✅ | ❌ |
| Bowel | 100 to 600 Hz (same as Lungs) | ✅ | ❌ | ✅ | ❌ |
| Pregnancy | 20 to 250 Hz (same as Heart) | ✅ | ❌ | ✅ | ❌ |
| Full Body | 20 to 600 Hz | ✅ (person icon) | ❌ | ✅ | ❌ |
| Custom | user Low/High Hz | ✅ | ✅ | ✅ (`setCustomBandpass`) | ✅ |
| Hum filter 50/100/150 Hz + 25 Hz rumble | fixed | ❌ | opt-in switch (default off, said to have no real effect) | only on StemzAppBranch's `taal-core` | removed |

Note: Bowel = Lungs and Pregnancy = Heart in Hz today. Only 3 really different bands.

### 4.2 Filter UI

**v3 uses the AppBranch icon row with all filters** (decision 2026-12-22). The stemz Basic/Hard card is dropped.

- `app` (AppBranch): one row of icon buttons: Heart, Lungs, Bowel, Pregnancy, Full Body, Custom
  (`app/.../ui/pcgscale/PcgScaleRecordingFragment.kt:260-266` on AppBranch).
- `stemz-app`: "Heart Filter" card with a Basic / Hard toggle, Custom in the top bar.
- Custom panel (both): Low Cut / High Cut boxes, rejects blank, zero or reversed ranges.

### 4.3 Decision (2026-12-22)

**Basic/Hard is dropped.** v3 filters: Heart (20 to 250), Lungs, Bowel, Pregnancy, Full Body, Custom,
shown as the AppBranch icon row. No `HARD`/`LITE` presets; the core `PreFilter` enum uses the
`taal-core` names (`HEART`, `LUNGS`, `BOWEL`, `PREGNANCY`, `FULL_BODY`) plus `setCustomBandpass`.

### 4.4 Things that depend on the filter

| Feature | Heart | Custom | Lungs / Bowel / Pregnancy / Full Body |
|---|---|---|---|
| BPM | Show | Show | Pregnancy: show. Lungs / Bowel / Full Body: **hidden** |
| Analyze Heart Sounds (segmentation) | **Show** | **Show** | **Hidden** |
| Clean Graph (live + Player/Review) | On, today's settings | On, today's settings | Pregnancy: today's settings. Lungs / Bowel / Full Body: own range (§7) |
| Placement images | `placement_heart_1/2` | `placement_custom_1` | Own images (already in `app/src/main/res/drawable`) |
| Saved file prefix | `HEART_` | `CUSTOM_` | `LUNGS_`, `BOWEL_`, `PREGNANCY_`, `FULL_BODY_` |

The Analyze gate is decided from the **saved file's prefix** (`HEART_` or `CUSTOM_`), so it also
works when opening an old recording from the Saved list.

**Gotcha:** file-name parsing must check longer prefixes first (`FULL_BODY` before anything
shorter). There are 3 copies of this parser in stemz-app; the SDK has one (`RecordingDisplayName`).
Use one parser in v3 with all 6 prefixes. Old stemz files named `HEART_HARD_*` should still be
read as Heart.

---

## 5. Player screen (right after recording)

File: `S/ui/pcgscale/PcgScalePlayerFragment.kt`. Title: "Review Recording".

- Same time-true grid and auto-height, computed over the whole file (`computeFullScaleForFile`).
- Play / pause, graph follows the playhead.
- **Clean Graph** ON/OFF button, **default ON** (see §7).
- Save / Discard bar: Save goes to the name screen, Discard asks to confirm and deletes both temp files.
- EQ button: **removed** from the UI.
- Analyze button: present in code but never visible here (file not saved yet). The stemz SDK
  removed this dead check; do the same in v3.

---

## 6. Save, Saved list, Review

### 6.1 Save (`S/ui/recording/SaveRecordingFragment.kt`)

- Name box pre-filled with date and time.
- Moves both temp files into `filesDir/saved/{FILTER}_{name}_filtered.wav` and `_raw.wav`.
- Also copies to the public Music folder (Android 10+: MediaStore, no permission; Android 9 and
  lower: asks for storage permission). Public copy failing is not an error.
- Then opens the Saved list.
- SDK: public folder name is a config value (`publicFolderName`).

### 6.2 Saved list (`S/ui/library/SavedRecordingsFragment.kt`)

- Shows `*_filtered.wav` files, newest first, filter icon, duration.
- Tap: opens Review. Delete: confirm, deletes filtered and raw files.
- Share: see §8.

### 6.3 Review (`S/ui/pcgscale/PcgScaleReviewFragment.kt`)

- Opens a saved recording. Shows the name the user typed (prefix removed).
- No Save/Discard. Clean Graph toggle, default ON.
- **Analyze Heart Sounds** button (this is the one users actually see).

---

## 7. Clean Graph (display only)

- Changes **only the drawn waveform**, never the sound you hear or the saved file.
- Steps: remove clicks / USB glitches, zero-phase 20 to 500 Hz band, 50/100/150 Hz notches,
  spectral gate that protects heart sounds.
- Files: `S/ecg/pcgscale/PcgDisplayFilter.kt` (`processOffline`, `PcgLiveDisplayFilter`),
  `PcgSpectralGate.kt`.
- Player and Review: one ON/OFF button (`denoiseOnBadge`, label "Clean Graph"), default ON.
  First ON shows a loader, result is cached so later toggles are instant. Height is recomputed
  for whichever version is shown.
- Recorder: always on, no button.
- **v3 (decision 2026-12-22): Clean Graph works for every filter**, live and on Player/Review,
  default ON:

| Filter | Band | Hum notches 50/100/150 | Click removal | Spectral gate (heart-tuned) |
|---|---|---|---|---|
| Heart, Pregnancy, Custom | 20 to 500 Hz (today, unchanged) | On | On | On |
| Lungs | **100 to 1000 Hz** | **Off** | On | **Off** |
| Bowel | **50 to 1000 Hz** | **Off** | On | **Off** |
| Full Body | **20 to 1000 Hz** | **Off** | On | **Off** |

  Why: normal breath sounds are about 100 to 1000 Hz, crackles 200 to 1200 Hz, wheezes about
  100 to 1000 Hz; bowel sounds about 50 to 1500 Hz with most power at 100 to 500 Hz. The
  recording filter (Lungs/Bowel 100 to 600, Full Body 20 to 600) leaves little above ~1000 Hz.
  The spectral gate keeps short heart beats and silences steady sound between them, which would
  erase breathing and gurgles, so it is off for those filters. The user asked for no hum filter
  on these filters.

---

## 8. Share (one button)

**v3 (decision 2026-12-22): one share button that sends the WAV + a PNG of the graph. No PDF, no
second button.** (This differs from stemz-app, which sends WAV + PDF.)

How stemz-app does it today, for reference:
- Saved list share icon sends the WAV **plus a PDF** of the whole recording as stacked rows
  (5 s per row, same grid as the screen, Clean Graph ON). No PNG.
- Files: `S/ui/graphshare/` (`GraphShareBundler`, `GraphShareExporter` PDF-only, A4 landscape,
  `PcgGraphStripRenderer`, `PcgStripLayout`, `PcgWavDecoder`, `RecordingDisplayName`, `ShareRequest`).
- Uses MIME `application/octet-stream` for single WAV so WhatsApp sends it as a document.
- Temp files go to `filesDir/saved/.share_bundle_tmp/` (FileProvider only exposes `saved/`).
- **Canvas gotcha:** `canvas.drawColor()` ignores `translate()`; call `clipRect()` per row or every
  row wipes the previous ones.
- SDK: the stemz ui-kit also exposes `exportGraphPdf(context, wavFile, outputPdf)`.

---

## 9. Analyze Heart Sounds (segmentation)

- Runs `TaalCardiacSegmentation.segmentRawWav()` on the **raw** file (ONNX model, offline, on phone).
- Report screen: BPM, cycles, durations, chart. Full-screen chart opens in **landscape** (§2.1).
- Report PDF exporter exists; its "Download Report" button is hidden but works.
- Needs ONNX Runtime **1.29.0** (16 KB page fix) and `minSdk 26`.
- Files: `S/ui/segmentation/*`, modules `taal-segmentation`, `taal-segmentation-core`.
- **v3 (decision 2026-12-22): Analyze is available for Heart and Custom recordings only.** For
  Lungs, Bowel, Pregnancy and Full Body recordings the Analyze button is **hidden** (Player and
  Review). Gate on the saved file's filter prefix (§4.4). No pop-up.

---

## 10. Fixes already made in the stemz SDK that v3 must keep

From `docs/master/SUPERMASTER_TAAL_STEMZ_CORE.md` and `_UI_KIT.md`:

| Fix | Old problem in `taal-core` |
|---|---|
| Engine filter set at start | `taal-core` said HEART but actually recorded 20 to 2000 Hz until `setPreFilter()` was called |
| Filtered WAV finalized on time-limit stop | `taal-core` left a broken WAV header when the time limit (not `stop()`) ended the recording |
| `reset()` resets the engine too | `taal-core` reset only the Kotlin fields |
| Recording time clamped 1 to 300 s, and actually used | `taal-ui-kit` ignored the `recordingTimeSeconds` extra (hard-coded 300) |
| Placement images listed explicitly | `getIdentifier()` breaks with resource prefixes and shrinking |
| Resource prefix on every SDK resource (`tsuk_`) | Avoids clashes in client apps |
| Own FileProvider authority | Avoids clashes in client apps |
| Removed dead code (`setPlayback`, `TaalSaveDialog`, retired buttons) | |

Also known open issues to fix or carry knowingly:
- Custom filter quirk: blank a Custom field, close the panel, state stays CUSTOM. Not fixed.
- Listen button toast stacks if tapped fast (cosmetic).
- `TaalConnectionBroadcastReceiver` fires for any USB device, not just TAAL.

---

## 11. Suggested SDK shape for TAAL v3

Follow `docs/sdk-playbook/ANDROID_SDK_PLAYBOOK.md`. Start from the stemz SDK modules
(`taal-stemz-core`, `taal-stemz-ui-kit`), since they already contain the PcgScale screens,
Clean Graph, segmentation, share PDF and the fixes in §10. Then add:

1. All filter presets in the core `PreFilter` enum (Heart, Lungs, Bowel, Pregnancy, Full Body)
   plus Custom. Remove `LITE`/`HARD`.
2. The filter icon row in the recorder screen (§4.2, §4.3).
3. The listen-before-recording button (§3.3).
4. Filter-dependent Analyze / BPM (§4.4) and filter-following Clean Graph band (§7).
5. Remove the 15 s auto-stop (§3.5).
6. Config options on `getIntent(...)`: default filter, allowed filters, pre-amp, public folder
   name, heart-sound analysis on/off, listen button on/off.

Leave out: hum filter (decision 2026-12-22, same as the stemz SDK).

Keep: portrait-only Activities, landscape only for the full-screen chart.

---

## 12. Decisions

Answered by the user on 2026-12-22:

| # | Question | Decision |
|---|---|---|
| 1 | Keep Heart Basic/Hard? | **Drop it.** Use the AppBranch filter row with all filters |
| 2 | Clean Graph for Lungs/Bowel/Pregnancy/Full Body? | **Works for all filters** (band follows the filter, §7) |
| 3 | Analyze Heart Sounds for which filters? | **Heart and Custom only.** Hidden for the others |
| 4 | Placement images for all filters? | **User has them** (to be supplied when building) |
| 5 | Auto-stop? | **No auto-stop.** Record until Stop, 300 s ceiling |
| 6 | Hum filter? | **Leave it out** |
| 7 | SDK names, package, version, branch | **Decide later** |

Note: an earlier answer asked for a pop-up "Segmentation works only for the Heart filter" on other
recordings; the later answer chose to **hide** the Analyze button instead. This file follows the
later answer (hidden, no pop-up). Change §9 if the pop-up is wanted.

More answers (2026-12-22, second round, for building in `app`):

| # | Question | Decision |
|---|---|---|
| 8 | Where to build first | **`app` module, branch `TaalV3Branch`** (cut from `AppBranch`). SDK later |
| 9 | Share | **One button: WAV + PNG** |
| 10 | Clean Graph for Lungs / Bowel / Full Body | **Own range** (§7 table), click removal only, no hum notches, no spectral gate. Heart / Pregnancy / Custom unchanged |
| 11 | BPM | **Hidden** for Lungs, Bowel, Full Body |
| 12 | Listen button | **Exactly like stemz** (all filters, 120 s, same off rules) |
| 13 | EQ button on PcgScale Player / Review | **Hidden** (code kept) |

## 13. Work list for `app` (TaalV3Branch)

What `app` already had (no work): all 6 filters + icon row, PcgScale grid / auto height / no zoom,
no auto-stop, mic permission on open, no "Ready" pop-up, 10 dB default, 48 kHz fix, Clean Graph
on Player / Review, Analyze Heart Sounds, portrait lock, placement images for every filter.

| Step | Change |
|---|---|
| 1 | Port stemz fixes: full-screen chart restores portrait correctly; grid stops scrolling where the trace ends |
| 2 | Hide EQ button on PcgScale Player and Review |
| 3 | Share: one button, WAV + PNG |
| 4 | Clean Graph per filter (§7 table) |
| 5 | Live Clean Graph on the recorder, same per-filter rules |
| 6 | Hide BPM for Lungs / Bowel / Full Body |
| 7 | Analyze only for Heart and Custom |
| 8 | Speaker (listen) button, exactly like stemz |
| 9 | Build, install, test, update `SUPERMASTER_APP.md` |

## Changelog

| Date | Change |
|---|---|
| 2026-12-22 | File created from `stemz-app` (StemzAppBranch `51a71c0`) and `app` (AppBranch) source and the SUPERMASTER docs |
| 2026-12-22 | Decisions recorded (§12): Basic/Hard dropped, all filters with AppBranch UI, Clean Graph for all filters, Analyze for Heart + Custom only, no auto-stop, no hum filter, SDK naming later. §1, §3, §4, §7, §9, §11 updated |
| 2026-12-22 | Copied to `TaalV3Branch`. Plan changed to build in `app` first. Second-round decisions (§12 rows 8 to 13), Clean Graph ranges (§7), share = WAV + PNG (§8), BPM hidden for non-heart, work list (§13) |
