# TAAL Digital Stethoscope SDK v3.0.0: Integration Guide

| | |
|---|---|
| **Version** | 3.0.0 (taal-core.aar + taal-ui-kit.aar) |
| **Date** | 22 December 2026 |
| **Replaces** | The TAAL SDK of 21 March 2026 (and the older surr-core / surr-ui-kit) |

This guide is complete on its own: everything you need is written here, so you never have to
open or decompile the AAR files. If anything is missing or does not work as written, stop and
contact the MUSE Diagnostics team so the guide can be fixed.

---

## Contents

1. What is new in v3
2. Which section do I need?
3. Requirements
4. Upgrade from the March 21, 2026 SDK
5. Upgrade from surr-core / surr-ui-kit
6. New integration (first time)
7. Pre-built screens (taal-ui-kit)
8. Choosing what the screens show (TaalUiOptions)
9. What the screens do
10. Audio engine reference (taal-core)
11. Recording files and storage
12. Code shrinking (R8 / ProGuard)
13. Troubleshooting
14. Limitations
15. Version history

---

## 1. What is new in v3

| Area | v3 |
|---|---|
| Recorder graph | New time-true graph: 1 large box = 1 second, 1 small box = 0.2 s. Height adjusts by itself. No zoom |
| Filters | Heart, Lungs, Bowel, Pregnancy, Full Body and Custom (your own Low/High Hz) |
| Listen before recording | Speaker button: hear the stethoscope live to find the right spot, nothing is saved |
| Clean Graph | Removes clicks and noise from the **drawn** waveform only; the sound and files never change. Uses the right settings for each filter |
| Analyze Heart Sounds | Heart-sound segmentation report (heart rate, cycles, systole), works offline on the phone. Heart and Custom recordings |
| Share | One share button: the WAV file plus a PNG picture of the whole graph |
| Saved Recordings | New screen you can open directly (`TaalSavedRecordingsActivity`) |
| Options | Every feature is on by default; switch any of them off with `TaalUiOptions` |
| Fixes | Default filter really applied, recording-time setting really used, filtered WAV always finished correctly, `reset()` fully resets |
| Compatibility | Same packages, classes, methods, extras and result as the March 21 SDK. Old code compiles unchanged |

---

## 2. Which section do I need?

| You use today | Read |
|---|---|
| The March 21, 2026 SDK (`com.musediagnostics.taal...`) | Section 4, then 7 to 9 for the new features |
| surr-core / surr-ui-kit (`in.museinc.android.surr_core...`) | Section 5, then section 4 |
| Nothing yet | Section 6, then 7 to 10 |

---

## 3. Requirements

| Item | Value |
|---|---|
| Android | **8.0 or newer (minSdk 26)**. The March SDK allowed 7.0 (24) |
| compileSdk | 34 or newer |
| Java / Kotlin target | Any of 1.8, 11 or 17 (all three tested) |
| Language | Kotlin or Java |
| Hardware | TAAL stethoscope connected by USB (OTG) |
| Repositories | `google()`, `mavenCentral()`, JitPack (for MPAndroidChart) |

---

## 4. Upgrade from the March 21, 2026 SDK

Your code does **not** change. Do these 4 things:

**Step 1. Replace both AAR files** in `app/libs/` with the v3 files (keep the same names):
`taal-core.aar` and `taal-ui-kit.aar`. Always replace both together.

**Step 2. Raise minSdk to 26** in `app/build.gradle.kts`:

```kotlin
android {
    defaultConfig {
        minSdk = 26
    }
}
```

**Step 3. Add the new dependency lines** next to the ones you already have:

```kotlin
dependencies {
    // ... your existing TAAL lines stay as they are ...

    // New in v3
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.29.0") // Analyze Heart Sounds
    implementation("androidx.cardview:cardview:1.0.0")
    implementation("androidx.viewpager2:viewpager2:1.0.0")
    implementation("androidx.databinding:viewbinding:8.8.1")
}
```

AAR files do not bring their own dependencies with them, so these lines are required. Without
them the app crashes when a TAAL screen opens (see section 13).

**Step 4. Rebuild and test.** Your manifest entries, imports, `getIntent(...)` calls, result
handling and recorder/player code all stay exactly the same.

### What your users will notice after upgrading

| Before (March 21) | After (v3) |
|---|---|
| Scrolling 10-second graph, zoom, height locked after 2 s | Time-true graph (1 s boxes), height adjusts by itself, no zoom |
| 5 filter chips + no Custom | 6 filter buttons including Custom |
| Pre-amp default 5 dB | Still 5 dB when you call the old `getIntent(...)`; 10 dB with `TaalUiOptions` |
| `recordingTimeSeconds` was ignored (always 300 s) | Recording stops at `recordingTimeSeconds` |
| Save dialog | Save screen with a name field (date and time pre-filled) |
| Share: audio only | Share: WAV + graph PNG (can be switched back to audio only) |
| No heart analysis | "Analyze Heart Sounds" on Heart and Custom recordings |
| Old saved recordings | Still listed and playable (shown as Heart recordings) |

---

## 5. Upgrade from surr-core / surr-ui-kit

The SDK was renamed in March 2026. Change your imports and calls as below, then do all of
section 4.

| surr-core (old) | v3 |
|---|---|
| `surr-core.aar`, `surr-UI-Kit.aar` | `taal-core.aar`, `taal-ui-kit.aar` |
| `in.museinc.android.surr_core.recorder.TaalRecorder` | `com.musediagnostics.taal.TaalRecorder` |
| `in.museinc.android.surr_core.recorder.PreFilter` | `com.musediagnostics.taal.PreFilter` |
| `in.museinc.android.surr_core.recorder.TaalRecorderState` | `com.musediagnostics.taal.core.RecorderState` |
| `in.museinc.android.surr_core.player.TaalPlayer` | `com.musediagnostics.taal.TaalPlayer` |
| `in.museinc.android.surr_core.utils.SurrUtils` | `com.musediagnostics.taal.utils.SurrUtils` |
| `in.museinc.android.surr_core.utils.TaalConnectionBroadcastReceiver` | `com.musediagnostics.taal.utils.TaalConnectionBroadcastReceiver` |
| `in.museinc.android.surr_core.exceptions.*` | `com.musediagnostics.taal.TaalDisconnectedException`, `TaalNotAvailableForUseException`, `InvalidFileNameException` |
| `setPreFilteredAudioFilePath(...)` | `setFilteredAudioFilePath(...)` |
| `in.museinc.android.surr_ui.RecorderActivity` | `com.musediagnostics.taal.uikit.TaalRecorderActivity` |
| `in.museinc.android.surr_ui.PlayerActivity` | `com.musediagnostics.taal.uikit.TaalPlayerActivity` |

Other differences from surr-core:

| Area | surr-core | v3 |
|---|---|---|
| Pre-amp range | 0 to 10 dB | 0 to 30 dB |
| Files per recording | one raw `.wav` | two: `_raw.wav` and `_filtered.wav` (section 11) |
| `TaalPlayer.setPreFilter` | not available | available |
| Screen orientation | not locked | portrait (the full-screen heart chart turns landscape) |

Replace the old activity entries in your manifest with the ones in section 6, step 4.

---

## 6. New integration (first time)

**Step 1. Add the AAR files.** Copy `taal-core.aar` and `taal-ui-kit.aar` into `app/libs/`.

**Step 2. Repositories** (`settings.gradle.kts`):

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") } // MPAndroidChart
    }
}
```

**Step 3. Dependencies** (`app/build.gradle.kts`):

```kotlin
android {
    compileSdk = 34
    defaultConfig {
        minSdk = 26
    }
}

dependencies {
    implementation(files("libs/taal-core.aar"))
    implementation(files("libs/taal-ui-kit.aar"))

    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.cardview:cardview:1.0.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.viewpager2:viewpager2:1.0.0")
    implementation("androidx.navigation:navigation-fragment-ktx:2.7.6")
    implementation("androidx.navigation:navigation-ui-ktx:2.7.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.7.0")
    implementation("androidx.lifecycle:lifecycle-livedata-ktx:2.7.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("androidx.databinding:viewbinding:8.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.7.3")
    implementation("com.github.PhilJay:MPAndroidChart:v3.1.0")             // waveform
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.29.0") // heart analysis
}
```

**Step 4. Manifest** (`AndroidManifest.xml`). Permissions and the SDK screens are added
automatically. If you want to declare the screens yourself (as the March guide showed), this
still works:

```xml
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:tools="http://schemas.android.com/tools">

    <uses-permission android:name="android.permission.RECORD_AUDIO" />
    <uses-permission android:name="android.permission.USB_PERMISSION" />
    <uses-feature android:name="android.hardware.usb.host" android:required="false" />

    <application ...>
        <activity
            android:name="com.musediagnostics.taal.uikit.TaalRecorderActivity"
            android:exported="false"
            tools:replace="android:exported" />
        <activity
            android:name="com.musediagnostics.taal.uikit.TaalPlayerActivity"
            android:exported="false"
            tools:replace="android:exported" />
    </application>
</manifest>
```

You do not need to declare `TaalSavedRecordingsActivity` or a FileProvider; the SDK brings its
own (authority `<your package>.taaluikit.fileprovider`, which cannot clash with yours).

---

## 7. Pre-built screens (taal-ui-kit)

### 7.1 Recorder (same call as March 21)

```kotlin
import com.musediagnostics.taal.uikit.TaalRecorderActivity

private val recorderLauncher = registerForActivityResult(
    ActivityResultContracts.StartActivityForResult()
) { result ->
    if (result.resultCode == RESULT_OK) {
        val filePath = result.data?.getStringExtra(TaalRecorderActivity.RESULT_FILE_PATH)
        // filePath = absolute path to the saved _filtered.wav file
    }
}

recorderLauncher.launch(
    TaalRecorderActivity.getIntent(
        context = this,
        preFilter = "HEART",        // HEART | LUNGS | BOWEL | PREGNANCY | FULL_BODY | CUSTOM
        preAmplification = 5,       // 0 to 30 dB, default 5
        recordingTimeSeconds = 300  // 1 to 300, default 300; the recording stops here
    )
)
```

Java:

```java
Intent intent = TaalRecorderActivity.Companion.getIntent(this, "HEART", 5, 300);
```

| Result | When | Data |
|---|---|---|
| `RESULT_OK` | At least one recording was saved | `RESULT_FILE_PATH` (`"filePath"`): absolute path of the last saved `_filtered.wav` |
| `RESULT_CANCELED` | Nothing saved (back, discard) | none |

### 7.2 Recorder with v3 options

```kotlin
import com.musediagnostics.taal.uikit.TaalUiOptions

recorderLauncher.launch(
    TaalRecorderActivity.getIntent(
        this,
        TaalUiOptions(
            preFilter = "LUNGS",
            recordingTimeSeconds = 60,
            listenButton = false,
            filters = listOf("HEART", "LUNGS")
        )
    )
)
```

Java:

```java
TaalUiOptions options = new TaalUiOptions.Builder()
        .preFilter("HEART")
        .listenButton(true)
        .filters(Arrays.asList("HEART", "PREGNANCY", "CUSTOM"))
        .build();
Intent intent = TaalRecorderActivity.getIntent(this, options);
```

### 7.3 Player / review of one recording (same call as March 21)

```kotlin
import com.musediagnostics.taal.uikit.TaalPlayerActivity

startActivity(TaalPlayerActivity.getIntent(context = this, filePath = savedFilteredWavPath))

// v3: with options
startActivity(TaalPlayerActivity.getIntent(this, savedFilteredWavPath, TaalUiOptions(heartSoundAnalysis = false)))
```

Pass a `_filtered.wav` (for example the `RESULT_FILE_PATH` above). "Analyze Heart Sounds"
needs its `_raw.wav` next to it; the SDK always saves both. A blank path throws
`IllegalArgumentException`.

### 7.4 Saved Recordings list (new)

```kotlin
import com.musediagnostics.taal.uikit.TaalSavedRecordingsActivity

startActivity(TaalSavedRecordingsActivity.getIntent(this))
// or with options: TaalSavedRecordingsActivity.getIntent(this, TaalUiOptions(shareWithGraph = false))
```

### 7.5 Helpers (new): `TaalUiKit`

| Member | What it does |
|---|---|
| `TaalUiKit.VERSION` | `"3.0.0"` |
| `TaalUiKit.fileProviderAuthority(context)` | The SDK's own FileProvider authority |
| `suspend TaalUiKit.exportGraphPng(context, wavFile, outputPng): Boolean` | PNG of the whole recording on the graph (the same picture the share button sends) |
| `suspend TaalUiKit.exportGraphPdf(context, wavFile, outputPdf): Boolean` | The same graph as an A4 PDF |

The two export functions are `suspend` functions: call them from a coroutine.

---

## 8. Choosing what the screens show (TaalUiOptions)

Every feature is ON by default. Pass only what you want to change.

| Option | Default | What it does |
|---|---|---|
| `preFilter` | `"HEART"` | Filter selected when the recorder opens: `HEART`, `LUNGS`, `BOWEL`, `PREGNANCY`, `FULL_BODY`, `CUSTOM`. Unknown names fall back to `HEART` |
| `preAmplification` | `10` | Pre-amp (dB) when the recorder opens, 0 to 30 |
| `recordingTimeSeconds` | `300` | The recording stops by itself after this many seconds, 1 to 300 |
| `publicFolderName` | `"Taal Saved Audios"` | Saved recordings are also copied to the phone's `Music/<name>/` folder |
| `heartSoundAnalysis` | `true` | Show "Analyze Heart Sounds" (only ever on Heart and Custom recordings) |
| `listenButton` | `true` | Show the speaker button that plays the live sound before recording |
| `cleanGraph` | `true` | Clean up the drawn waveform. `false` shows the plain waveform and hides the Clean Graph switch |
| `shareWithGraph` | `true` | Share sends WAV + graph PNG. `false` sends the WAV only |
| `filters` | all 6 | Which filter buttons are shown, e.g. `listOf("HEART", "LUNGS")`. If it does not contain `preFilter`, the first one is selected |

Values out of range are clamped (pre-amp 0 to 30, time 1 to 300). The options apply to every
screen of that flow (recorder, review, save, saved list, analysis).

---

## 9. What the screens do

### 9.1 Recorder

| Part | Behaviour |
|---|---|
| Graph | 1 large box = 1 s, 1 small box = 0.2 s, 4 seconds visible. Height adjusts by itself (the trace fills about 60%). No zoom |
| Filter buttons | Heart, Lungs, Bowel, Pregnancy, Full Body, Custom. Locked while recording |
| Custom | Low Cut / High Cut boxes and a range slider; blank, zero or reversed values are refused |
| Pre-amp slider | 0 to 30 dB. Changes loudness only; the graph shows the true sound level |
| BPM | Heart rate under the graph, for Heart, Pregnancy and Custom. Hidden for Lungs, Bowel and Full Body |
| Speaker (listen) button | Plays the live stethoscope sound with the selected filter and pre-amp, without recording. Filters are locked while it is on. It switches off by itself after 2 minutes, when you press Record, leave the screen, unplug the device, or a call comes in. Use headphones to avoid echo |
| Placement guide ("i") | Pictures of where to place the stethoscope for the selected filter |
| Device icon | Teal when the TAAL device is connected, grey when not |
| Record / Stop | Stop (or the time limit) opens the Review screen |
| Folder button | Opens Saved Recordings |

The sound filters (applied to what you hear and to the `_filtered.wav`):

| Filter | Range |
|---|---|
| Heart | 20 to 250 Hz |
| Lungs | 100 to 600 Hz |
| Bowel | 100 to 600 Hz |
| Pregnancy | 20 to 250 Hz |
| Full Body | 20 to 600 Hz |
| Custom | your Low / High values |

### 9.2 Clean Graph (display only)

Clean Graph changes **only the drawn waveform**. What you hear and the saved files never change.
It is on by default on the recorder and on the Review screens (switch "Clean Graph ON/OFF").

| Filter | Clean Graph |
|---|---|
| Heart, Pregnancy, Custom | 20 to 500 Hz, mains-hum removal (50/100/150 Hz), click removal, heart-tuned noise reduction |
| Lungs | 100 to 1000 Hz, click removal |
| Bowel | 50 to 1000 Hz, click removal |
| Full Body | 20 to 1000 Hz, click removal |

### 9.3 Review, Save and Saved Recordings

| Screen | Behaviour |
|---|---|
| Review (after recording) | Whole recording on the graph, play/pause, pre-amp, Clean Graph switch, Save / Discard |
| Save | Name field (date and time pre-filled). Saves both files and copies them to `Music/<publicFolderName>/` |
| Saved Recordings | Newest first, filter icon, length and date. Play, Share, Delete |
| Review (saved recording) | Same as above without Save/Discard, plus "Analyze Heart Sounds" for Heart and Custom recordings |
| Share | WAV + PNG of the whole graph (5-second rows). With `shareWithGraph = false`, the WAV only |

### 9.4 Analyze Heart Sounds

Runs a heart-sound segmentation model on the phone (no internet) on the `_raw.wav`. Shows heart
rate, number of cycles, duration and average systole, and a chart that can be opened full
screen (landscape). Offered only for Heart and Custom recordings, and only when
`heartSoundAnalysis` is on.

---

## 10. Audio engine reference (taal-core)

Use these only if you build your own screens. Everything in this section works exactly as in
the March 21 SDK, with the v3 additions marked **(v3)**.

### 10.1 TaalRecorder

```kotlin
val taalRecorder = TaalRecorder(context)
taalRecorder.setRawAudioFilePath("${context.filesDir}/recording_1_raw.wav")          // required
taalRecorder.setFilteredAudioFilePath("${context.filesDir}/recording_1_filtered.wav") // recommended
taalRecorder.setRecordingTime(300)        // seconds, 1 to 300 (default 30)
taalRecorder.setPreFilter(PreFilter.HEART)
taalRecorder.setPreAmplification(5)       // 0 to 30 dB
taalRecorder.start()                      // throws TaalDisconnectedException if no device
taalRecorder.stop()
taalRecorder.reset()
```

| Method | Notes |
|---|---|
| `setRawAudioFilePath(path)` | Must end in `.wav`. Unprocessed audio |
| `setFilteredAudioFilePath(path)` | Must end in `.wav`. Filter + pre-amp applied, written live |
| `setRecordingTime(seconds)` | 1 to 300 (v3 limit). Recording stops by itself after this time |
| `setPreFilter(PreFilter)` | `HEART` (default), `LUNGS`, `BOWEL`, `PREGNANCY`, `FULL_BODY` |
| `setCustomBandpass(lowHz, highHz)` **(v3)** | Your own range instead of a preset |
| `setPreAmplification(db: Int)` | 0 to 30 dB. Can be changed while recording |
| `setPlayback(enabled)` | Deprecated: it never had any effect. Still compiles |
| `start()`, `stop()`, `reset()`, `getState()` | `getState()` returns `RecorderState.INITIAL`, `RECORDING` or `STOPPED` |
| `onInfoListener`, `onLiveStreamListener` | See below |

Setters (except pre-amp) throw `IllegalStateException` while recording.

```kotlin
taalRecorder.onInfoListener = object : TaalRecorder.OnInfoListener {
    override fun onStateChange(state: RecorderState) { }
    override fun onProgressUpdate(sampleRate: Int, bufferSize: Int, timeStamp: Double, data: FloatArray) {
        // IO thread. data = filtered samples, -1.0 to +1.0
    }
    // (v3) optional, all have empty defaults:
    override fun onRawProgressUpdate(data: FloatArray) { }            // unfiltered samples, IO thread
    override fun onDeviceDisconnected() { }                           // main thread, recording already stopped
    override fun onSilentRecordingDetected(isFirstSinceConnect: Boolean) { } // main thread
}

taalRecorder.onLiveStreamListener = object : TaalRecorder.OnLiveStreamListener {
    override fun onNewStream(stream: ByteArray) { } // 16-bit PCM of the filtered audio, IO thread
}
```

Java code that implements only `onStateChange` and `onProgressUpdate` (as in March) still
compiles: the new methods have default bodies.

### 10.2 TaalPlayer

```kotlin
val taalPlayer = TaalPlayer(context)
taalPlayer.setDataSource(filePath)          // throws InvalidFileNameException if missing / not .wav
if (!filePath.contains("_filtered")) {
    taalPlayer.setPreFilter(PreFilter.HEART) // only for _raw.wav files
}
taalPlayer.setPreAmplification(0f)          // 0 to 30 dB
taalPlayer.setLooping(false)
taalPlayer.onPlaybackProgress = { seconds, data -> }
taalPlayer.onPlaybackComplete = { }         // main thread, natural end only
taalPlayer.prepare()
taalPlayer.start()
taalPlayer.stop()
taalPlayer.release()                        // always call when done
```

| Method | Notes |
|---|---|
| `setCustomBandpass(lowHz, highHz)` **(v3)** | Your own range for playback of a raw file |
| `setGraphicEQ(AudioFilterEngine.GraphicEQState(band20Hz, band50Hz, band100Hz, band200Hz, band600Hz))` | 5-band EQ in dB (use about -12 to +12) |

Do not call `setPreFilter` on a `_filtered.wav`: it already has the filter in it.

### 10.3 Connection

```kotlin
val status = SurrUtils.isTaalDeviceConnected(context)
// CONNECTED, NOT_CONNECTED, DEVICE_DOES_NOT_SUPPORT_OTG, INVALID_TAAL_CONNECTED

val receiver = TaalConnectionBroadcastReceiver(object : TaalConnectionBroadcastReceiver.TaalConnectionListener {
    override fun onTaalConnect() { }
    override fun onTaalDisconnect() { }
})
receiver.register(context)    // onStart
receiver.unregister(context)  // onStop
```

The receiver fires for any USB device being plugged in or out; check `isTaalDeviceConnected`
to be sure it is the TAAL device.

### 10.4 Other utilities (unchanged)

| Utility | Members |
|---|---|
| `SurrUtils` | `readSampleRate(path)`, `getFloatBuffer(path)` |
| `com.musediagnostics.taal.uikit.util.WavCropper` | `getDurationSeconds(path)`, `getWaveformData(path, maxPoints)`, `cropWav(in, out, startSec, endSec)` |
| `com.musediagnostics.taal.uikit.dsp.HeartBpmCalculator` | `addSamples(data)`, `computeBpm()`, `lastBpm`, `reset()` |
| `com.musediagnostics.taal.BuildConfig.SDK_VERSION` **(v3)** | `"3.0.0"` |

### 10.5 Exceptions

| Exception | When |
|---|---|
| `TaalDisconnectedException` | `TaalRecorder.start()` with no TAAL device connected |
| `TaalNotAvailableForUseException` | The device is in use by another app |
| `InvalidFileNameException` | `TaalPlayer.setDataSource()` with a missing or non-`.wav` file |
| `IllegalArgumentException` | A file path that does not end in `.wav`; a blank path to `TaalPlayerActivity` |
| `IllegalStateException` | Setters while recording, `start()` twice or without a raw path, `TaalPlayer.start()` without a data source |

---

## 11. Recording files and storage

| Item | Value |
|---|---|
| Format | WAV, 16-bit PCM, mono, 44,100 Hz |
| Files per recording | `_raw.wav` (unprocessed) and `_filtered.wav` (filter + pre-amp) |
| Saved by the pre-built screens | `filesDir/saved/{FILTER}_{name}_filtered.wav` and `_raw.wav`, e.g. `LUNGS_Visit1_filtered.wav` |
| March 21 recordings | `filesDir/saved/{name}_filtered.wav`. Still listed and playable, treated as Heart |
| Public copy | `Music/<publicFolderName>/` (default "Taal Saved Audios"). On Android 8 and 9 it asks for storage permission; if refused, the app copy is still saved |
| Result path | Always the `_filtered.wav` |

---

## 12. Code shrinking (R8 / ProGuard)

Nothing to add. The AARs carry their own keep rules, and a minified release build of your app
works as is.

---

## 13. Troubleshooting

| Problem | Fix |
|---|---|
| `NoClassDefFoundError: androidx/viewbinding/ViewBindings` when a TAAL screen opens | Add `implementation("androidx.databinding:viewbinding:8.8.1")` (section 4, step 3) |
| Crash or "unavailable" when tapping Analyze Heart Sounds | Add `implementation("com.microsoft.onnxruntime:onnxruntime-android:1.29.0")` |
| `uses-sdk:minSdkVersion 24 cannot be smaller than version 26` | Set `minSdk = 26` |
| `Could not find com.github.PhilJay:MPAndroidChart` | Add the JitPack repository (section 6, step 2) |
| Manifest merger error about `exported` | Keep `tools:replace="android:exported"` on the two activity entries |
| `Duplicate class com.musediagnostics.taal...` | An old and a new AAR are both in the project. Remove the old files |
| "TAAL device not connected" | Check the cable/OTG and `SurrUtils.isTaalDeviceConnected()` |
| Recording captures the wrong microphone | Unplug wired headphones with a microphone; use Bluetooth headphones |

---

## 14. Limitations

1. USB OTG must be supported and enabled on the phone.
2. Wired headphones with a microphone take priority over the TAAL device; use Bluetooth headphones.
3. All TAAL screens are portrait; only the full-screen heart chart turns landscape.
4. WAV only (16-bit PCM, mono).
5. Heart-sound analysis works on Heart and Custom recordings only.
6. WhatsApp may convert shared WAV files to its own audio format; send as a document to keep the original.

---

## 15. Version history

| Version | Date | Notes |
|---|---|---|
| 3.0.0 | 22 Dec 2026 | New screens, all filters, listen button, Clean Graph, heart analysis, share PNG, options; drop-in for March 21 |
| (March) | 21 Mar 2026 | Renamed from surr-core; two-file recording; 0 to 30 dB |

---

*This document and the information in it are confidential to and the property of MUSE
Diagnostics.*
