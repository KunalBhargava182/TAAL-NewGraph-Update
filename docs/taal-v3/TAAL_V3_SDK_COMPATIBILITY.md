# TAAL v3 SDK: Compatibility List (Step 1)

**Written:** 2026-12-22, branch `TaalV3Branch`.
**Goal:** TAAL v3 (`taal-core.aar` + `taal-ui-kit.aar`, version 3.0.0) is a drop-in upgrade for
clients on the **March 21, 2026** SDK. This file lists everything those clients can use today and
how v3 keeps it.

**Source of truth for "March 21":** commit `2cec7597` ("Update SDKs (21 March 2026)"). The root
`taal-core.aar` / `taal-ui-kit.aar` in the repo are byte-identical to that release (git blob
`e06ff5e` / `a8c862c`). Public API below was read from the AARs with `javap -public`, and usage
from the guide shipped with them (`TAAL_SDK_Integration_Guide.md` in that commit).

Rule for v3: **every item marked KEEP must exist with the same package, name and signature, and
work.** New things are only added. Items marked DROP were never documented for clients.

---

## 1. taal-core public API (March 21)

### `com.musediagnostics.taal.TaalRecorder` (KEEP all)
| Member | v3 |
|---|---|
| `TaalRecorder(Context)` | KEEP |
| `var onInfoListener: OnInfoListener?` | KEEP |
| `var onLiveStreamListener: OnLiveStreamListener?` | KEEP |
| `setRawAudioFilePath(String)` | KEEP (`.wav` check, case-insensitive) |
| `setFilteredAudioFilePath(String)` | KEEP |
| `setRecordingTime(Int)` | KEEP, now clamped 1 to 300 s |
| `setPlayback(Boolean)` | KEEP, `@Deprecated` (it never did anything) |
| `setPreFilter(PreFilter)` | KEEP |
| `setPreAmplification(Int)` | KEEP, 0 to 30 dB |
| `start()`, `stop()`, `reset()`, `getState(): RecorderState` | KEEP (with stemz fixes: real default filter, WAV finalized on time limit, reset resets the engine) |
| new in v3 | `setCustomBandpass(low, high)` (already in current source) |

### `TaalRecorder.OnInfoListener` (KEEP)
- March: 2 abstract methods `onStateChange(RecorderState)`, `onProgressUpdate(Int, Int, Double, FloatArray)`.
- v3 adds `onRawProgressUpdate`, `onDeviceDisconnected`, `onSilentRecordingDetected` **with default bodies**.
- **Must compile with `-Xjvm-default=all`** so the new methods are real Java default methods.
  Without it, a Java client implementing the interface would fail to compile (missing methods).

### `TaalRecorder.OnLiveStreamListener` (KEEP)
- `onNewStream(ByteArray)`.

### `com.musediagnostics.taal.TaalPlayer` (KEEP all)
| Member | v3 |
|---|---|
| `TaalPlayer(Context)` | KEEP |
| `var onPlaybackProgress: ((Double, FloatArray) -> Unit)?` | KEEP |
| `var onPlaybackComplete: (() -> Unit)?` | KEEP |
| `setDataSource(String)` (throws `InvalidFileNameException`) | KEEP |
| `setLooping(Boolean)`, `setPreFilter(PreFilter)`, `setGraphicEQ(GraphicEQState)`, `setPreAmplification(Float)` | KEEP |
| `prepare()`, `start()`, `stop()`, `release()`, `reset()` | KEEP |
| new in v3 | `setCustomBandpass(low, high)` |

### Enums and exceptions (KEEP)
| Type | Values / note |
|---|---|
| `com.musediagnostics.taal.PreFilter` | `HEART, LUNGS, BOWEL, PREGNANCY, FULL_BODY` + `toDspFilter()`. No new values (order unchanged) |
| `com.musediagnostics.taal.core.RecorderState` | `INITIAL, RECORDING, STOPPED` |
| `com.musediagnostics.taal.TaalDisconnectedException` | KEEP |
| `com.musediagnostics.taal.TaalNotAvailableForUseException` | KEEP |
| `com.musediagnostics.taal.InvalidFileNameException` | KEEP |

### `com.musediagnostics.taal.dsp.AudioFilterEngine` (KEEP, not documented but public)
| Member | v3 |
|---|---|
| `AudioFilterEngine(sampleRate: Int = 44100)` | KEEP |
| `setPresetFilter(PresetFilter)`, `setGraphicEQ(GraphicEQState)`, `setPreAmplification(Float)`, `processBlock(FloatArray)` | KEEP |
| `GraphicEQState(band20Hz, band50Hz, band100Hz, band200Hz, band600Hz)` data class | KEEP (used by `TaalPlayer.setGraphicEQ`) |
| `PresetFilter` `HEART, LUNGS, BOWEL, PREGNANCY, FULL_BODY, NONE` + `lowCut`, `highCut` | KEEP |
| Hum/rumble stage (StemzAppBranch only) | not added (decision: no hum filter) |

### `com.musediagnostics.taal.core.TaalAudioCapture` (KEEP, not documented but public)
- `SAMPLE_RATE`, `CHANNEL_CONFIG`, `AUDIO_FORMAT`, `MAX_FREQUENCY_HZ`, constructor,
  `onAudioData`, `onStateChange`, `startRecording(File, Int)`, `stopRecording()`,
  `checkUsbConnection()`. Keep as is (cheap, avoids any break).

### Utilities (KEEP, documented in guide §8.6 and §14)
| Type | Members |
|---|---|
| `com.musediagnostics.taal.utils.SurrUtils` | `isTaalDeviceConnected(Context): ConnectionStatus`, `readSampleRate(String)`, `getFloatBuffer(String)`; `ConnectionStatus` `CONNECTED, NOT_CONNECTED, DEVICE_DOES_NOT_SUPPORT_OTG, INVALID_TAAL_CONNECTED` |
| `com.musediagnostics.taal.utils.TaalConnectionBroadcastReceiver` | `(TaalConnectionListener)`, `register(Context)`, `unregister(Context)`; listener `onTaalConnect()`, `onTaalDisconnect()` |

---

## 2. taal-ui-kit public API (March 21)

### `com.musediagnostics.taal.uikit.TaalRecorderActivity` (KEEP)
| Member | v3 |
|---|---|
| `getIntent(context, preFilter: String = "HEART", preAmplification: Int = 5, recordingTimeSeconds: Int = 300)` | KEEP exactly this overload. Add a NEW overload / builder for the v3 switches (old calls unchanged) |
| `EXTRA_PRE_FILTER`, `EXTRA_PRE_AMPLIFICATION`, `EXTRA_RECORDING_TIME_SECONDS`, `RESULT_FILE_PATH` (= `"filePath"`) | KEEP same names and string values |
| Result: `RESULT_OK` + `RESULT_FILE_PATH` (path to `_filtered.wav`), `RESULT_CANCELED` on discard/back | KEEP |
| `storeResult`, `finishWithResult`, `discardAndFinish` (public) | KEEP (harmless) |
| `recordingTimeSeconds` | March ignored it (hard-coded 300). v3 really uses it. No auto-stop otherwise |
| `preAmplification` default 5 | KEEP 5 for the old overload, so old calls behave the same (v3 app uses 10; new overload defaults 10) |

### `com.musediagnostics.taal.uikit.TaalPlayerActivity` (KEEP)
- `getIntent(context, filePath)`, `EXTRA_FILE_PATH`. Opens the v3 Review screen.

### Documented utility (KEEP)
| Type | Members |
|---|---|
| `com.musediagnostics.taal.uikit.util.WavCropper` | `getDurationSeconds(String)`, `getWaveformData(String, Int = 1000)`, `cropWav(in, out, start, end)` |

### Public but never documented (decision per item)
| Type | v3 |
|---|---|
| `uikit.dsp.HeartBpmCalculator` | KEEP (cheap, may be used) |
| `uikit.recording.RecordingFragment`, `RecordingViewModel`, `RecordingUiState`, `uikit.player.PlayerFragment`, `SavedRecordingsFragment`, `TaalSaveDialog`, view-binding classes | DROP (internal screens, replaced by v3 screens; never in the guide) |

---

## 3. Manifest, resources, files

| Item | March 21 | v3 |
|---|---|---|
| Activities | `TaalRecorderActivity`, `TaalPlayerActivity`, `exported="true"` in the AAR; clients override with `tools:replace="android:exported"` | KEEP class names so client manifests still match. New `TaalSavedRecordingsActivity` added by the AAR (no client action) |
| Orientation | portrait, locked | KEEP; full-screen segmentation chart turns landscape and restores portrait |
| Permissions | `RECORD_AUDIO`, `USB_PERMISSION`, `usb.host` not required | KEEP |
| Theme | `@style/Theme.TaalUiKit` | KEEP the name (client themes may reference it) |
| Saved files | `filesDir/saved/{name}_filtered.wav` + `{name}_raw.wav` (**no filter prefix**) | v3 writes `{FILTER}_{name}_...` like the app, and ALSO lists and opens old unprefixed files, treated as HEART (§6 A) |
| Public copy | none in March (Music folder copy came later) | NEW: copy to Music/"Taal Saved Audios" (switchable) |
| FileProvider | none in March ui-kit | NEW, own authority so it can't clash with the client's |

---

## 4. Things an upgrading client MUST change (cannot be avoided)

| Change | Why |
|---|---|
| `minSdk` 24 → **26** | Analyze Heart Sounds (ONNX Runtime) needs 26 (decided) |
| Add 4 dependency lines: `com.microsoft.onnxruntime:onnxruntime-android:1.29.0`, `androidx.cardview:cardview:1.0.0`, `androidx.viewpager2:viewpager2:1.0.0`, `androidx.databinding:viewbinding:8.8.1` | Local `.aar` files do not bring their dependencies with them; clients list them by hand, as the March guide already asked. viewbinding was found missing in the device test (`NoClassDefFoundError: androidx/viewbinding/ViewBindings`) |
| Replace both AAR files together | core and ui-kit must be the same version |

Everything else (imports, method calls, manifest entries, result handling) stays the same.

---

## 5. surr-core clients (3 to 4, older than March)

They must change imports exactly as in the March guide §3 (that table is reused in the v3 guide):

| surr-core | v3 (same as March) |
|---|---|
| `in.museinc.android.surr_core.recorder.TaalRecorder` | `com.musediagnostics.taal.TaalRecorder` |
| `in.museinc.android.surr_core.recorder.PreFilter` | `com.musediagnostics.taal.PreFilter` |
| `in.museinc.android.surr_core.recorder.TaalRecorderState` | `com.musediagnostics.taal.core.RecorderState` |
| `in.museinc.android.surr_core.player.TaalPlayer` | `com.musediagnostics.taal.TaalPlayer` |
| `in.museinc.android.surr_core.utils.SurrUtils` | `com.musediagnostics.taal.utils.SurrUtils` |
| `in.museinc.android.surr_core.utils.TaalConnectionBroadcastReceiver` | `com.musediagnostics.taal.utils.TaalConnectionBroadcastReceiver` |
| `in.museinc.android.surr_core.exceptions.*` | `com.musediagnostics.taal.TaalDisconnectedException` etc. |
| `setPreFilteredAudioFilePath()` | `setFilteredAudioFilePath()` |
| `surr_ui.RecorderActivity` / `PlayerActivity` | `uikit.TaalRecorderActivity` / `TaalPlayerActivity` |
| AARs `surr-core.aar` / `surr-UI-Kit.aar` | `taal-core.aar` / `taal-ui-kit.aar` |
| Pre-amp 0–10 dB, one `.wav` file | 0–30 dB, two files (`_raw` + `_filtered`) |

Note: the surr-core SDK itself is not in this repo, so this mapping is taken from the March guide,
not checked against surr-core code.

---

## 6. Decisions on open points (2026-12-22)

- **A. Old recordings without a filter prefix** (`{name}_filtered.wav` from March clients):
  **treated as HEART** (heart icon, heart Clean Graph, Analyze shown). The March SDK defaulted to Heart.
- **B. Obfuscation:** everything in §1 and §2 marked KEEP stays readable; all other code is hidden.

---

## 7. Verification results (2026-12-22, steps 2 to 6 done)

| Check | Result |
|---|---|
| `javap -public -constants` of every March public class vs the v3 release AARs | 0 missing members, same constant values |
| `OnInfoListener` new methods | real Java `default` methods |
| Client written from the March guide (`docs/taal-v3/compat-client/`) | builds with March AARs and with v3 AARs, no code change (debug + minified release) |
| Same client, Java target 1.8 / 11 / 17 | all build with v3 |
| Device run (SM-A065F + TAAL_PRO) | SurrUtils CONNECTED, core start/stop, recorder via old `getIntent`, Lungs recording saved, `RESULT_OK` + `filePath`, player via old `getIntent` |
| In-repo apps + old SDKs | `:app`, `:stemz-app`, `:lungs-app`, `:visualizertaal-app`, `:taal-core`, `:taal-ui-kit` all still build |
