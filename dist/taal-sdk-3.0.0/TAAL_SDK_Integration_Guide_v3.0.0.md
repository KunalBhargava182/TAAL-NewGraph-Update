<!--COVER
title: TAAL Digital Stethoscope SDK
subtitle: Integration Guide for Android
modules: taal-core + taal-ui-kit
version: 3.0.0
date: December 2026
-->

# TAAL Digital Stethoscope SDK: Integration Guide for Android

**taal-core + taal-ui-kit** | **Version 3.0.0** | **Date: December 2026**

## Version History

| Version | Date | Description |
|---|---|---|
| **3.0.0** | December 2026 | Major release, drop-in upgrade of 2.0.0 (same packages, classes, methods, extras and result). New time-true recorder graph (1 large box = 1 second), no zoom. All six filters including Custom on one screen. Listen (speaker) button to hear the stethoscope before recording. Clean Graph for a clearer drawn waveform. Analyze Heart Sounds (on-phone heart-sound segmentation report). Share sends the WAV plus a PNG of the graph. |
| 2.0.0 | March 2026 (Updated July 2026) | Major release. New taal-core.aar and taal-ui-kit.aar. Package rename from in.museinc.android.surr_core to com.musediagnostics.taal. Pre-amp extended to 0-30 dB. Dual file output (raw + filtered). BPM calculation. setPreFilter added to TaalPlayer. Max recording time 300 seconds. Portrait-only orientation enforced. Update: added custom bandpass filter (setCustomBandpass). Added on-screen acoustic placement diagrams. Saved recordings also copied to device storage, with Play/Share/Delete actions on the saved recordings list. Improved recording reliability on tablet devices. |
| 1.0.2 | Oct 29, 2021 | UI-Kit TAAL Player loop fix. UI changes. Background operation stopped on screen exit. |
| 1.0.1 | Oct 04, 2021 | Added Custom pre filter. Added detailed error messages. Bug/issue fixing. |
| 1.0.0 | Sep 08, 2021 | First edition (surr-core + surr-ui-kit). |

## 1. Introduction

The MUSE Diagnostics TAAL SDK for Android provides complete functionality to record, process, analyse and play back audio from the TAAL digital stethoscope device. It is designed for Android developers integrating stethoscope functionality into clinical applications.

The SDK ships as two .aar files:

- **taal-core.aar**: audio engine with no UI (recording, filtering, playback, device detection)
- **taal-ui-kit.aar**: ready-made recording, review, saved recordings, sharing and heart-analysis screens (uses taal-core)

Version 3.0.0 replaces 2.0.0 file for file. Code written for 2.0.0 compiles and runs unchanged.

## 2. SDK Types

### 2.1 taal-core

Provides recording and playback functionality with no pre-built UI. Use this when you want full control over your own interface.

**Package:** `com.musediagnostics.taal`

### 2.2 taal-ui-kit

Provides pre-built screens for recording, review, saving, the saved recordings list, sharing and heart-sound analysis. Depends on taal-core. Most apps only need this part.

**Package:** `com.musediagnostics.taal.uikit`

## 3. What's New in 3.0.0 (Changes from 2.0.0)

**IMPORTANT:** Read this section if your app already uses SDK 2.0.0 (March or July 2026 files).

### 3.1 Summary of Changes

| Area | 2.0.0 | 3.0.0 |
|---|---|---|
| Minimum Android | 7.0 (API 24) | **8.0 (API 26)** |
| Target SDK | 34 | 34 to 37 tested. Screens handle edge-to-edge themselves |
| Recorder graph | Scrolling 10 s graph, zoom, height locked after 2 s | Time-true graph: 1 large box = 1 s, 1 small box = 0.2 s, 4 s visible. Height adjusts by itself. No zoom |
| Filters | Heart, Lungs, Bowel, Pregnancy, Full Body, Custom | Same six, as icon buttons. Choose which ones appear with `TaalUiOptions.filters` |
| Listen before recording | Not available | Speaker button plays the live stethoscope sound so the user can find the right spot. Nothing is saved |
| BPM | Heart filter | Shown for Heart, Pregnancy and Custom. Hidden for Lungs, Bowel and Full Body |
| Clean Graph | Not available | Cleans the drawn waveform only (sound and files never change). On by default, switch on the review screen |
| Analyze Heart Sounds | Not available | On-phone heart-sound segmentation report for Heart and Custom recordings |
| `recordingTimeSeconds` | Accepted but ignored (always 300 s) | Used: the recording stops at this time |
| Save | Save dialog | Save screen with a name field (date and time pre-filled) |
| Share | WAV only | WAV + PNG picture of the whole graph (can be set back to WAV only) |
| Saved recordings | Reached only from the recorder | Also opens directly: `TaalSavedRecordingsActivity` |
| Options | Three launch values | `TaalUiOptions`: every feature on by default, each can be switched off |
| Saved file names | `{name}_filtered.wav` | `{FILTER}_{name}_filtered.wav`. Older files still listed and played (shown as Heart) |
| Public folder | `Music/Taal Saved Audios/` | Same (name can be changed with `TaalUiOptions`) |
| Dependencies | 2.0.0 list | 2.0.0 list + **4 new lines** (section 3.2, step 3) |

### 3.2 Upgrade from 2.0.0 in 4 Steps

Your code does not change.

**Step 1: Replace both AAR files** in `app/libs/` with the 3.0.0 files. Keep the same file names (`taal-core.aar`, `taal-ui-kit.aar`). Always replace both together.

**Step 2: Raise minSdk to 26** in `app/build.gradle.kts`:

```kotlin
android {
    defaultConfig {
        minSdk = 26   // was 24
    }
}
```

**Step 3: Add the four new dependency lines** next to the ones you already have:

The full list after the upgrade. Lines marked "From 2.0.0" are already in your project from the 2.0.0 guide; only the lines marked "New in 3.0.0" have to be added.

```kotlin
dependencies {
    // ===== TAAL SDK AAR files (from 2.0.0, unchanged: replace the files, keep these lines) =====
    implementation(files("libs/taal-core.aar"))
    implementation(files("libs/taal-ui-kit.aar"))

    // ===== taal-core requirements =====
    // From 2.0.0
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.7.3")
    // New in 3.0.0
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.29.0") // Analyze Heart Sounds

    // ===== taal-ui-kit requirements =====
    // From 2.0.0
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.navigation:navigation-fragment-ktx:2.7.6")
    implementation("androidx.navigation:navigation-ui-ktx:2.7.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.7.0")
    implementation("androidx.lifecycle:lifecycle-livedata-ktx:2.7.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("com.google.android.material:material:1.11.0")
    implementation("com.github.PhilJay:MPAndroidChart:v3.1.0") // Waveform chart
    // New in 3.0.0
    implementation("androidx.cardview:cardview:1.0.0")
    implementation("androidx.viewpager2:viewpager2:1.0.0")
    implementation("androidx.databinding:viewbinding:8.8.1") // Required: TAAL screens crash without it

    // ===== Standard Android libraries =====
    // Already in every new Android Studio project. Add them only if your project does not have them.
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
}
```

AAR files do not bring their own dependencies, so these lines are required. Without `viewbinding` the app crashes as soon as a TAAL screen opens.

**Step 4: Rebuild and test.** Your manifest, imports, `getIntent(...)` calls, result handling and recorder/player code all stay the same.

### 3.3 Corrections to the 2.0.0 Guide

| 2.0.0 guide said | Correct for 3.0.0 |
|---|---|
| UI-Kit Styling: override the `suk_...` colours | Those colour names were never used by the 2.0.0 screens, so overriding them had no effect. Colour customisation is not supported in 3.0.0 (section 20) |
| Custom filter cannot be pre-selected at launch | `preFilter = "CUSTOM"` is accepted in 3.0.0 |
| `recordingTimeSeconds` is the max duration | True in 3.0.0. In 2.0.0 the screen ignored it and always allowed 300 s |
| You must declare the SDK activities and permissions in your manifest | Not needed. They are added to your app automatically. Declaring them as in 2.0.0 still works (section 8, step 4) |

## 4. Migration from surr-core / surr-ui-kit

**IMPORTANT:** This section is required reading if you previously used surr-core.aar or surr-ui.aar. Do this section first, then section 3.2.

### 4.1 AAR File Rename

| Old File | New File |
|---|---|
| surr-core.aar | taal-core.aar |
| surr-UI-Kit.aar | taal-ui-kit.aar |

### 4.2 Package Name Changes

Replace every old import with the new one:

| Old Package (surr-core) | New Package (taal-core) |
|---|---|
| `in.museinc.android.surr_core.recorder.TaalRecorder` | `com.musediagnostics.taal.TaalRecorder` |
| `in.museinc.android.surr_core.recorder.PreFilter` | `com.musediagnostics.taal.PreFilter` |
| `in.museinc.android.surr_core.recorder.TaalRecorderState` | `com.musediagnostics.taal.core.RecorderState` |
| `in.museinc.android.surr_core.player.TaalPlayer` | `com.musediagnostics.taal.TaalPlayer` |
| `in.museinc.android.surr_core.utils.SurrUtils` | `com.musediagnostics.taal.utils.SurrUtils` |
| `in.museinc.android.surr_core.utils.TaalConnectionBroadcastReceiver` | `com.musediagnostics.taal.utils.TaalConnectionBroadcastReceiver` |
| `in.museinc.android.surr_core.exceptions.*` | `com.musediagnostics.taal.TaalDisconnectedException`, `com.musediagnostics.taal.TaalNotAvailableForUseException`, `com.musediagnostics.taal.InvalidFileNameException` |

### 4.3 API Changes

| Area | Old (surr-core) | New (taal-core 3.0.0) |
|---|---|---|
| Pre-amp range | 0-10 dB | 0-30 dB |
| Filtered file method | `setPreFilteredAudioFilePath()` | `setFilteredAudioFilePath()` |
| Player filter | No `setPreFilter()` on TaalPlayer | `setPreFilter(PreFilter)` added |
| File output | Single raw .wav | Two files: `_raw.wav` + `_filtered.wav` |
| Screen orientation | Not locked | Portrait (only the full-screen heart chart turns landscape) |
| RecorderState enum | `TaalRecorderState` | `RecorderState` |
| Max recording time | Not specified | 300 seconds (5 minutes) |
| Minimum Android | 7.0 (API 24) | 8.0 (API 26) |

### 4.4 Manifest Changes

Remove the old activity declarations. The new screens are added to your app automatically, so nothing else is required:

```xml
<!-- REMOVE these old declarations -->
<activity android:name="in.museinc.android.surr_ui.RecorderActivity" ... />
<activity android:name="in.museinc.android.surr_ui.PlayerActivity" ... />
```

## 5. Features

- Record audio from the TAAL USB stethoscope device
- Six filters: Heart, Lungs, Bowel, Pregnancy, Full Body and Custom (your own low/high cut-off in Hz)
- Pre-amplification control (0-30 dB)
- Time-true live graph: 1 large box = 1 second, 1 small box = 0.2 s, height adjusts by itself, no zoom (new)
- Listen (speaker) button: hear the live stethoscope sound before recording (new)
- BPM for Heart, Pregnancy and Custom
- Clean Graph: clearer drawn waveform, sound and files unchanged (new)
- Analyze Heart Sounds: heart rate, cycles and systole report, works offline on the phone (new)
- Dual file output: raw .wav + filtered .wav written at the same time
- Save screen with a name field (new)
- Saved Recordings list with Play, Share and Delete, can be opened directly (new)
- Share the WAV together with a PNG picture of the graph (new)
- Copy of every saved recording in the phone's `Music/Taal Saved Audios/` folder
- On-screen stethoscope placement diagrams for each filter ("i" button)
- USB device connection and disconnection detection
- Every UI feature can be switched off with `TaalUiOptions` (new)
- Works with apps targeting Android 15 and 16 (edge-to-edge) (new)

## 6. Specifications

| Item | Description |
|---|---|
| **Development Environment** | Android Studio Hedgehog or later |
| **Minimum SDK API** | API 26 (Android 8.0) |
| **compileSdk** | 34 or higher |
| **Target SDK** | 34 to 37 tested (37 on Android 16) |
| **Java / Kotlin target** | 1.8, 11 or 17 (all tested) |
| **Development Language** | Kotlin or Java |
| **Supported Interfaces** | USB (OTG-compatible Android devices) |
| **Audio Format** | WAV, 16-bit PCM, Mono, 44,100 Hz |
| **Pre-amp Range** | 0-30 dB |
| **Custom Filter Range** | 1 Hz - 24,000 Hz (user-defined low/high cut-off) |
| **Max Recording Time** | 300 seconds (5 minutes) per recording |
| **SDK Version** | 3.0.0 |

## 7. Folder Structure

```
TAAL SDK 3.0.0
├── Library
│   ├── taal-core.aar
│   └── taal-ui-kit.aar
└── Documents
    └── TAAL_SDK_Integration_Guide_v3.0.0.pdf
```

## 8. Setup & Installation

The TAAL SDK is built and designed to be used with Android Studio. Follow these steps for a new integration. If you are upgrading from 2.0.0, section 3.2 is enough.

### Step 1: Add AAR Files

1. Create the `app/libs/` folder inside your app module.
2. Copy both AAR files into `app/libs/`: `taal-core.aar` and `taal-ui-kit.aar`.

### Step 2: Configure Repositories (settings.gradle.kts)

The UI-Kit uses MPAndroidChart, which is hosted on JitPack:

```kotlin
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") } // Required for MPAndroidChart
    }
}
```

### Step 3: Add Dependencies (app/build.gradle.kts)

Use exactly this list. If your project template already has some of these libraries with newer versions, keeping the newer versions is fine.

```kotlin
android {
    compileSdk = 34          // 34 or higher
    defaultConfig {
        minSdk = 26          // Must be 26 or higher
        targetSdk = 34       // 34 to 37
    }
}

dependencies {
    // ===== TAAL SDK AAR files =====
    implementation(files("libs/taal-core.aar"))
    implementation(files("libs/taal-ui-kit.aar"))

    // ===== taal-core requirements =====
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.7.3")
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.29.0") // New in 3.0.0: Analyze Heart Sounds

    // ===== taal-ui-kit requirements =====
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.navigation:navigation-fragment-ktx:2.7.6")
    implementation("androidx.navigation:navigation-ui-ktx:2.7.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.7.0")
    implementation("androidx.lifecycle:lifecycle-livedata-ktx:2.7.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("com.google.android.material:material:1.11.0")
    implementation("com.github.PhilJay:MPAndroidChart:v3.1.0") // Waveform chart
    implementation("androidx.cardview:cardview:1.0.0")          // New in 3.0.0
    implementation("androidx.viewpager2:viewpager2:1.0.0")      // New in 3.0.0
    implementation("androidx.databinding:viewbinding:8.8.1")    // New in 3.0.0, required: TAAL screens crash without it

    // ===== Standard Android libraries (already in every new Android Studio project) =====
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
}
```

### Step 4: AndroidManifest.xml

Nothing is required. The SDK adds these to your app automatically when it is built:

| Added automatically | Why |
|---|---|
| `android.permission.RECORD_AUDIO` | Recording from the TAAL device |
| `android.permission.USB_PERMISSION` | TAAL USB device |
| `android.permission.WRITE_EXTERNAL_STORAGE` (Android 8 and 9 only) | Copy to `Music/Taal Saved Audios/` |
| `android.hardware.usb.host` (not required) | USB OTG |
| `TaalRecorderActivity`, `TaalPlayerActivity`, `TaalSavedRecordingsActivity` | The SDK screens (not exported) |
| A FileProvider (authority `<your applicationId>.taaluikit.fileprovider`) | Sharing. Cannot clash with your own FileProvider |

If your 2.0.0 manifest already declares the two SDK activities like this, keep it; it still works:

```xml
<activity
    android:name="com.musediagnostics.taal.uikit.TaalRecorderActivity"
    android:exported="false"
    tools:replace="android:exported" />
<activity
    android:name="com.musediagnostics.taal.uikit.TaalPlayerActivity"
    android:exported="false"
    tools:replace="android:exported" />
```

### Step 5: Runtime Permissions

| Permission | Pre-built screens (taal-ui-kit) | Your own screens (taal-core only) |
|---|---|---|
| Microphone (RECORD_AUDIO) | The recorder asks the user itself when it opens. Nothing to do. If the user refuses, the recorder shows "Audio permission required" and stays open; your app gets `RESULT_CANCELED` when it closes | You must ask for it yourself before calling `TaalRecorder.start()` |
| USB | No prompt is needed. The TAAL device is a USB audio device | Same |
| Storage (Android 8 and 9 only) | Asked the first time a recording is saved. If refused, the recording is still saved inside the app | Not used by taal-core |

### Step 6: Android 15 and 16 (targetSdk 35 to 37)

Apps that target API 35 or higher are drawn edge-to-edge (behind the status bar and the navigation bar) on Android 15 and 16. All TAAL screens add the right space for the system bars themselves, so nothing is needed for them. Your own screens are your responsibility, as for any app.

## 9. SDK Reference: TaalRecorder

TaalRecorder is the core class for recording audio from the TAAL device. Use it only if you build your own recording screen; the pre-built recorder (section 12) already uses it.

**Import:**

```kotlin
import com.musediagnostics.taal.TaalRecorder
import com.musediagnostics.taal.PreFilter
import com.musediagnostics.taal.core.RecorderState
import com.musediagnostics.taal.TaalDisconnectedException
```

### 9.1 State Diagram

```
INITIAL ──► start() ──► RECORDING ──► stop() ──► STOPPED
   ▲                                                │
   └──────────────────── reset() ───────────────────┘

Configuration methods valid in INITIAL state:
  setRawAudioFilePath(filePath)
  setFilteredAudioFilePath(filePath)
  setRecordingTime(timeInSeconds)
  setPreFilter(preFilter)
  setCustomBandpass(lowCut, highCut)
  setPreAmplification(preAmpInDB)      (also allowed while recording)
```

`setPreFilter()` and `setCustomBandpass()` set the same filter. Call only one of them; the last one called wins.

### 9.2 Common Usage

```kotlin
val taalRecorder = TaalRecorder(context)

// Required: raw audio output path
taalRecorder.setRawAudioFilePath("${context.filesDir}/recording_1_raw.wav")

// Recommended: filtered audio output path (written in real time)
taalRecorder.setFilteredAudioFilePath("${context.filesDir}/recording_1_filtered.wav")

taalRecorder.setRecordingTime(300)          // seconds, 1 to 300 (default 30)
taalRecorder.setPreFilter(PreFilter.HEART)  // default HEART
taalRecorder.setPreAmplification(5)         // 0 to 30 dB

// Alternative to setPreFilter(): your own frequency range in Hz.
// taalRecorder.setCustomBandpass(20.0, 1000.0)

try {
    taalRecorder.start()
} catch (e: TaalDisconnectedException) {
    // Ask the user to connect the TAAL device
}

// ... recording in progress ...

taalRecorder.stop()
taalRecorder.reset()
```

### 9.3 Public Methods

| Method Name | Valid States | Description |
|---|---|---|
| `setRawAudioFilePath(path: String)` | INITIAL | Output path for the raw (unfiltered) WAV. Must end in `.wav` |
| `setFilteredAudioFilePath(path: String)` | INITIAL | Output path for the filtered WAV, written in real time. Must end in `.wav` |
| `setRecordingTime(seconds: Int)` | INITIAL | Recording stops by itself after this time. 1 to 300, default 30 |
| `setPreFilter(filter: PreFilter)` | INITIAL | `HEART` (default), `LUNGS`, `BOWEL`, `PREGNANCY`, `FULL_BODY` |
| `setCustomBandpass(lowCut: Double, highCut: Double)` | INITIAL | Your own range in Hz. lowCut is raised to at least 1 Hz, highCut lowered to at most 24,000 Hz. If highCut is not above lowCut the call is ignored |
| `setPreAmplification(db: Int)` | Any | 0 to 30 dB. Can be changed while recording |
| `setPlayback(enabled: Boolean)` | INITIAL | Deprecated. It never had any effect. Still compiles |
| `getState()` | Any | `RecorderState.INITIAL`, `RECORDING` or `STOPPED` |
| `onInfoListener` | Any | State and progress callbacks (9.4) |
| `onLiveStreamListener` | Any | Byte stream of the filtered audio (9.5) |
| `start()` | INITIAL | Starts recording. Throws `TaalDisconnectedException` if no TAAL device is connected |
| `stop()` | RECORDING | Stops recording and finishes both files |
| `reset()` | INITIAL, STOPPED | Back to INITIAL. Clears all paths and settings |

### 9.4 OnInfoListener: State and Progress Updates

```kotlin
taalRecorder.onInfoListener = object : TaalRecorder.OnInfoListener {
    override fun onStateChange(state: RecorderState) {
        when (state) {
            RecorderState.RECORDING -> { /* recording started */ }
            RecorderState.STOPPED -> { /* recording finished */ }
            else -> {}
        }
    }

    override fun onProgressUpdate(
        sampleRate: Int,
        bufferSize: Int,
        timeStamp: Double,   // elapsed recording time in seconds
        data: FloatArray     // filtered samples, -1.0 to +1.0
    ) {
        // Called on a background thread: switch to the main thread for UI updates
    }

    // New in 3.0.0, optional (they have empty default bodies):
    override fun onRawProgressUpdate(data: FloatArray) { }                   // unfiltered samples, background thread
    override fun onDeviceDisconnected() { }                                  // main thread, recording already stopped
    override fun onSilentRecordingDetected(isFirstSinceConnect: Boolean) { } // main thread
}
```

Java code that implements only `onStateChange` and `onProgressUpdate` (as in 2.0.0) still compiles.

### 9.5 OnLiveStreamListener: Raw Byte Stream

```kotlin
taalRecorder.onLiveStreamListener = object : TaalRecorder.OnLiveStreamListener {
    override fun onNewStream(stream: ByteArray) {
        // 16-bit PCM bytes of the filtered audio, background thread
    }
}
```

## 10. SDK Reference: TaalPlayer

TaalPlayer plays back WAV recordings with real-time filtering.

**Import:**

```kotlin
import com.musediagnostics.taal.TaalPlayer
import com.musediagnostics.taal.PreFilter
import com.musediagnostics.taal.InvalidFileNameException
import com.musediagnostics.taal.dsp.AudioFilterEngine // only for setGraphicEQ()
```

### 10.1 Common Usage

```kotlin
val taalPlayer = TaalPlayer(context)
taalPlayer.setDataSource(filePath)   // throws InvalidFileNameException if missing or not .wav

// Only for _raw.wav files. A _filtered.wav already has the filter in it.
if (!filePath.contains("_filtered")) {
    taalPlayer.setPreFilter(PreFilter.HEART)
}

taalPlayer.setPreAmplification(0f)   // 0 to 30 dB, default 0
taalPlayer.setLooping(false)
taalPlayer.onPlaybackProgress = { timestamp, data -> /* seconds, filtered samples */ }
taalPlayer.onPlaybackComplete = { /* main thread, natural end only */ }

taalPlayer.prepare()
taalPlayer.start()
// ...
taalPlayer.stop()
taalPlayer.release()                 // always call when done
```

### 10.2 Public Methods

| Method | Description |
|---|---|
| `setDataSource(filePath: String)` | WAV file to play. Throws `InvalidFileNameException` if it does not exist or is not `.wav` |
| `setPreFilter(filter: PreFilter)` | Filter during playback. Only for raw files |
| `setCustomBandpass(lowCut: Double, highCut: Double)` | Your own range during playback. Only for raw files |
| `setPreAmplification(db: Float)` | Playback gain, 0 to 30 dB |
| `setGraphicEQ(eqState: AudioFilterEngine.GraphicEQState)` | 5-band EQ in dB: `GraphicEQState(band20Hz, band50Hz, band100Hz, band200Hz, band600Hz)`, use about -12 to +12 |
| `setLooping(loop: Boolean)` | Loop playback. Default false |
| `prepare()` | Must be called before `start()` |
| `start()`, `stop()` | Start and stop playback |
| `release()` | Frees the audio output. Always call when done |
| `reset()` | `release()` and clears the data source |

## 11. Device Connection

### 11.1 Check the Connection

`SurrUtils.isTaalDeviceConnected(context)` returns a `SurrUtils.ConnectionStatus` value. Call it when your screen opens, because the broadcast receiver (11.2) only reports plug and unplug events that happen after it is registered.

| `SurrUtils.ConnectionStatus` value | Meaning |
|---|---|
| `CONNECTED` | A TAAL device is connected and ready |
| `NOT_CONNECTED` | No TAAL device found |
| `DEVICE_DOES_NOT_SUPPORT_OTG` | This phone cannot use USB OTG |
| `INVALID_TAAL_CONNECTED` | A USB device is connected but it is not a valid TAAL device |

Kotlin:

```kotlin
import com.musediagnostics.taal.utils.SurrUtils

val status: SurrUtils.ConnectionStatus = SurrUtils.isTaalDeviceConnected(context)
if (status == SurrUtils.ConnectionStatus.CONNECTED) {
    // ready to record
}
```

Java (`SurrUtils` is a Kotlin object, so Java calls it through `INSTANCE`):

```java
import com.musediagnostics.taal.utils.SurrUtils;

SurrUtils.ConnectionStatus status = SurrUtils.INSTANCE.isTaalDeviceConnected(context);
if (status == SurrUtils.ConnectionStatus.CONNECTED) {
    // ready to record
}
```

### 11.2 Live Plug and Unplug Events

Register in `onStart` and always unregister in `onStop`. The receiver fires for any USB device, so check `isTaalDeviceConnected` again inside the callbacks.

```kotlin
import com.musediagnostics.taal.utils.SurrUtils
import com.musediagnostics.taal.utils.TaalConnectionBroadcastReceiver

class MainActivity : AppCompatActivity() {

    private val receiver = TaalConnectionBroadcastReceiver(
        object : TaalConnectionBroadcastReceiver.TaalConnectionListener {
            override fun onTaalConnect() { showStatus() }
            override fun onTaalDisconnect() { showStatus() }
        }
    )

    override fun onStart() {
        super.onStart()
        receiver.register(this)
        showStatus()
    }

    override fun onStop() {
        receiver.unregister(this)
        super.onStop()
    }

    private fun showStatus() {
        val connected = SurrUtils.isTaalDeviceConnected(this) == SurrUtils.ConnectionStatus.CONNECTED
        // update your UI
    }
}
```

## 12. SDK Reference: TaalRecorderActivity (UI-Kit)

TaalRecorderActivity opens the complete recording flow: recorder, review, save and the saved recordings list.

**Import:**

```kotlin
import androidx.activity.result.contract.ActivityResultContracts
import com.musediagnostics.taal.uikit.TaalRecorderActivity
import com.musediagnostics.taal.uikit.TaalUiOptions // only for 12.2
```

### 12.1 Launch the Recorder (same call as 2.0.0)

```kotlin
private val recorderLauncher = registerForActivityResult(
    ActivityResultContracts.StartActivityForResult()
) { result ->
    if (result.resultCode == RESULT_OK) {
        val filePath = result.data?.getStringExtra(TaalRecorderActivity.RESULT_FILE_PATH)
        // filePath = absolute path to the saved _filtered.wav file
    }
}

// Launch the recorder
recorderLauncher.launch(
    TaalRecorderActivity.getIntent(
        context = this,
        preFilter = "HEART",         // HEART | LUNGS | BOWEL | PREGNANCY | FULL_BODY | CUSTOM
        preAmplification = 5,        // 0-30 dB, default 5
        recordingTimeSeconds = 300   // 1-300, default 300. The recording stops here
    )
)
```

### 12.2 Launch the Recorder with Options (new)

```kotlin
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

All options are listed in section 15.

### 12.3 Calling from Java

The two `getIntent` functions are called differently from Java. Both are correct:

| Call | Java | Why |
|---|---|---|
| 2.0.0 call (12.1) | `TaalRecorderActivity.Companion.getIntent(this, "HEART", 5, 300)` | Kept exactly as in 2.0.0 for compatibility, so it goes through `Companion` and all four values must be given |
| Options call (12.2) | `TaalRecorderActivity.getIntent(this, options)` | New in 3.0.0, a normal static method |

```java
import com.musediagnostics.taal.uikit.TaalRecorderActivity;
import com.musediagnostics.taal.uikit.TaalUiOptions;
import java.util.Arrays;

// 2.0.0 call
Intent intent = TaalRecorderActivity.Companion.getIntent(this, "HEART", 5, 300);

// Options call
TaalUiOptions options = new TaalUiOptions.Builder()
        .preFilter("HEART")
        .listenButton(true)
        .filters(Arrays.asList("HEART", "PREGNANCY", "CUSTOM"))
        .build();
Intent intent2 = TaalRecorderActivity.getIntent(this, options);
```

### 12.4 Activity Result

| Result Code | Meaning | Extra |
|---|---|---|
| `RESULT_OK` | At least one recording was saved | `RESULT_FILE_PATH` (value `"filePath"`): absolute path of the last saved `_filtered.wav` |
| `RESULT_CANCELED` | Nothing saved (back, discard, microphone refused) | No extra |

The user can delete a recording later in Saved Recordings. Check that the file in `RESULT_FILE_PATH` still exists before you use it, for example `File(filePath).exists()`.

### 12.5 The Recorder Screen

| Part | What it does |
|---|---|
| "i" button (top left) | Stethoscope placement pictures for the selected filter, swipeable |
| Device icon (top right) | Teal when the TAAL device is connected, grey when not |
| Timer | Elapsed recording time |
| Filter buttons | Heart, Lungs, Bowel, Pregnancy, Full Body, Custom (icons). Locked while recording or listening |
| Pre-amp slider | 0-30 dB. Changes loudness only. Locked while recording |
| Graph | 1 large box = 1 s, 1 small box = 0.2 s, 4 s visible. Height adjusts by itself. No zoom |
| BPM | Heart rate under the graph for Heart, Pregnancy and Custom |
| Speaker button | Listen to the live sound without recording (12.6) |
| Record button | Start and stop. Stop, or the time limit, opens the review screen |
| Folder button (bottom bar) | Opens Saved Recordings |
| TAAL unplugged while recording | The recording stops, the part recorded so far is discarded, and a message asks the user to connect the device |
| Coming back to the recorder | The filter, Custom range and pre-amp the user last chose are kept (for example after Saved Recordings or after the app was in the background) |

### 12.6 Listen (Speaker) Button

Plays the live stethoscope sound, with the selected filter and pre-amp, so the user can find the best spot before recording. Nothing is saved. It turns off by itself after 2 minutes, when Record is pressed, when the screen is left, when the device is unplugged or when a call comes in. Use headphones to avoid echo. Hide it with `TaalUiOptions(listenButton = false)`.

### 12.7 Filters and Custom Filter

| Filter | Sound range (what you hear and the `_filtered.wav`) |
|---|---|
| Heart | 20-250 Hz |
| Lungs | 100-600 Hz |
| Bowel | 100-600 Hz |
| Pregnancy | 20-250 Hz |
| Full Body | 20-600 Hz |
| Custom | The user's Low Cut / High Cut |

Selecting Custom shows a range slider (0-24,000 Hz, starting at 20-10,000 Hz) and two Hz fields (Low Cut, High Cut). Recording is blocked with a message if a field is blank, 0 Hz, above 24,000 Hz, or Low Cut is not below High Cut, so the lowest usable Low Cut is 1 Hz.

### 12.8 Review and Save

After Stop, the review screen shows the whole recording on the graph with play/pause, a playback volume slider and the Clean Graph switch, plus Save and Discard. Save opens a screen with a name field (date and time pre-filled), saves both files and copies them to the public folder. The user then lands on Saved Recordings.

## 13. SDK Reference: TaalPlayerActivity (UI-Kit)

Opens one recording: graph, play/pause, playback volume slider, Clean Graph switch and, for Heart and Custom recordings, Analyze Heart Sounds.

The slider on the review and player screens is an extra playback boost (0-30 dB, starts at 5 dB). The recording's own pre-amp is already in the `_filtered.wav`, so this slider does not show the recording's pre-amp and is not set by `TaalUiOptions`.

**Import:**

```kotlin
import com.musediagnostics.taal.uikit.TaalPlayerActivity
```

### 13.1 Launch the Player

```kotlin
// Same call as 2.0.0
startActivity(
    TaalPlayerActivity.getIntent(
        context = this,
        filePath = "/path/to/recording_filtered.wav"
    )
)

// New: with options
startActivity(TaalPlayerActivity.getIntent(this, filePath, TaalUiOptions(heartSoundAnalysis = false)))
```

Java: `TaalPlayerActivity.Companion.getIntent(this, filePath)` for the 2.0.0 call, `TaalPlayerActivity.getIntent(this, filePath, options)` for the options call (same reason as 12.3).

Pass the `_filtered.wav` path returned in `RESULT_FILE_PATH`. Analyze Heart Sounds also needs the matching `_raw.wav` in the same folder; the SDK always saves both. A blank path throws `IllegalArgumentException`.

## 14. SDK Reference: TaalSavedRecordingsActivity (UI-Kit, new)

Opens the Saved Recordings list directly.

```kotlin
import com.musediagnostics.taal.uikit.TaalSavedRecordingsActivity

startActivity(TaalSavedRecordingsActivity.getIntent(this))
// or with options
startActivity(TaalSavedRecordingsActivity.getIntent(this, TaalUiOptions(shareWithGraph = false)))
```

Java: `TaalSavedRecordingsActivity.getIntent(this)` or `TaalSavedRecordingsActivity.getIntent(this, options)`.

| Item | What it does |
|---|---|
| List | Newest first. Filter icon, name, length and date |
| Play | Opens the recording (as section 13) |
| Share | WAV + PNG of the whole graph through the phone's share sheet. With `shareWithGraph = false`, WAV only |
| Delete | Deletes both files in the app after a confirmation. The copy in `Music/Taal Saved Audios/` is kept |

## 15. TaalUiOptions (new)

Every feature is ON by default. Pass only what you want to change. The options apply to every screen of that flow.

**Import:** `import com.musediagnostics.taal.uikit.TaalUiOptions`

| Option | Default | What it does |
|---|---|---|
| `preFilter` | `"HEART"` | Filter selected when the recorder opens: `HEART`, `LUNGS`, `BOWEL`, `PREGNANCY`, `FULL_BODY`, `CUSTOM`. Unknown names fall back to `HEART` |
| `preAmplification` | `10` | Pre-amp in dB when the recorder opens, 0-30 |
| `recordingTimeSeconds` | `300` | The recording stops by itself after this many seconds, 1-300 |
| `publicFolderName` | `"Taal Saved Audios"` | Name of the public copy folder inside `Music/` |
| `heartSoundAnalysis` | `true` | Show Analyze Heart Sounds (only ever on Heart and Custom recordings) |
| `listenButton` | `true` | Show the speaker button on the recorder |
| `cleanGraph` | `true` | Clean Graph on. `false` shows the plain waveform and hides the switch |
| `shareWithGraph` | `true` | Share sends WAV + PNG. `false` sends the WAV only |
| `filters` | all six | Which filter buttons are shown, for example `listOf("HEART", "LUNGS")`. If it does not contain `preFilter`, the first one is selected |

Values outside the range are corrected (pre-amp 0-30, time 1-300). The 2.0.0 call (12.1) uses pre-amp 5; `TaalUiOptions` uses 10 unless you set it. `preFilter` and `preAmplification` are the starting values: once the user changes them, the recorder keeps the user's choice until it is closed. `preAmplification` is the recorder's pre-amp only; the playback slider on the review and player screens always starts at 5 dB (section 13).

Java uses the builder: `new TaalUiOptions.Builder().preFilter("LUNGS").cleanGraph(false).build()`. Builder methods have the same names as the options.

## 16. Clean Graph and Analyze Heart Sounds

### 16.1 Clean Graph

Clean Graph changes only the drawn waveform. What the user hears and the saved files never change. It is on by default on the recorder and on the review screens.

| Filter | Clean Graph |
|---|---|
| Heart, Pregnancy, Custom | 20-500 Hz, mains-hum removal (50/100/150 Hz), click removal, heart-tuned noise reduction |
| Lungs | 100-1000 Hz, click removal |
| Bowel | 50-1000 Hz, click removal |
| Full Body | 20-1000 Hz, click removal |

### 16.2 Analyze Heart Sounds

Runs a heart-sound segmentation model on the phone, with no internet, on the `_raw.wav`. Shows heart rate, number of cycles, duration and average systole, with a chart that can be opened full screen (landscape). Offered only for Heart and Custom recordings and only when `heartSoundAnalysis` is on. The button is not shown for other filters.

## 17. Dual File Output and Storage

Every recording produces two files at the same time:

| File | Suffix | Content | Use |
|---|---|---|---|
| **Raw file** | `_raw.wav` | Unfiltered audio from the TAAL device | Archive, reprocessing, heart analysis |
| **Filtered file** | `_filtered.wav` | Filter + pre-amp applied in real time | Playback and graph |

### 17.1 File Paths (Core SDK)

You choose the paths:

```kotlin
val ts = System.currentTimeMillis()
taalRecorder.setRawAudioFilePath("${context.filesDir}/recording_${ts}_raw.wav")
taalRecorder.setFilteredAudioFilePath("${context.filesDir}/recording_${ts}_filtered.wav")
```

### 17.2 File Paths (UI-Kit)

| Item | Value |
|---|---|
| App folder | `filesDir/saved/` |
| File names (3.0.0) | `{FILTER}_{name}_filtered.wav` and `{FILTER}_{name}_raw.wav`, for example `LUNGS_Visit1_filtered.wav` |
| File names (2.0.0) | `{name}_filtered.wav`. Still listed and playable, treated as Heart |
| Public copy | `Music/Taal Saved Audios/` (or your `publicFolderName`). Visible in the file manager and on a PC |
| `RESULT_FILE_PATH` | Always the `_filtered.wav` in the app folder |

## 18. Exceptions

| Exception | When Thrown |
|---|---|
| `TaalDisconnectedException` | `TaalRecorder.start()` with no TAAL device connected |
| `TaalNotAvailableForUseException` | The TAAL device is in use by another app |
| `InvalidFileNameException` | `TaalPlayer.setDataSource()` with a missing or non-`.wav` file |
| `IllegalArgumentException` | A file path that does not end in `.wav`; a blank path to `TaalPlayerActivity` |
| `IllegalStateException` | Setters (except pre-amp) while recording; `start()` twice or without a raw path; `TaalPlayer.start()` without a data source |

All three TAAL exceptions are in the package `com.musediagnostics.taal`.

## 19. Miscellaneous Utilities

| Utility | Import | Members |
|---|---|---|
| SurrUtils | `com.musediagnostics.taal.utils.SurrUtils` | `isTaalDeviceConnected(context)`, `readSampleRate(filePath)`, `getFloatBuffer(filePath)` |
| WavCropper | `com.musediagnostics.taal.uikit.util.WavCropper` | `getDurationSeconds(filePath)`, `getWaveformData(filePath, maxPoints)`, `cropWav(inputPath, outputPath, startSeconds, endSeconds)` |
| HeartBpmCalculator | `com.musediagnostics.taal.uikit.dsp.HeartBpmCalculator` | `addSamples(data)`, `computeBpm()`, `lastBpm`, `reset()` |
| TaalUiKit (new) | `com.musediagnostics.taal.uikit.TaalUiKit` | `VERSION` (`"3.0.0"`), `fileProviderAuthority(context)`, `exportGraphPng(context, wavFile, outputPng)`, `exportGraphPdf(context, wavFile, outputPdf)` |
| SDK version (new) | `com.musediagnostics.taal.BuildConfig` | `SDK_VERSION` (`"3.0.0"`) |

`exportGraphPng` and `exportGraphPdf` are `suspend` functions (call them from a coroutine). They return `true` on success.

## 20. UI-Kit Styling

Colour customisation is not supported in 3.0.0. The screens use the TAAL colours.

The `suk_...` colour list in the 2.0.0 guide had no effect in 2.0.0 either; you can delete those entries from your `colors.xml`. They do no harm if you keep them.

## 21. Code Shrinking (R8 / ProGuard)

Nothing to add. Both AARs carry their own keep rules, and a minified release build of your app works as it is.

## 22. Troubleshooting

| Problem | Fix |
|---|---|
| `NoClassDefFoundError: androidx/viewbinding/ViewBindings` when a TAAL screen opens | Add `implementation("androidx.databinding:viewbinding:8.8.1")` |
| Crash or "unavailable" on Analyze Heart Sounds | Add `implementation("com.microsoft.onnxruntime:onnxruntime-android:1.29.0")` |
| `minSdkVersion 24 cannot be smaller than version 26` | Set `minSdk = 26` |
| `Could not find com.github.PhilJay:MPAndroidChart` | Add the JitPack repository (section 8, step 2) |
| Manifest merger error about `exported` | Keep `tools:replace="android:exported"` on your activity entries, or remove the entries (they are not needed) |
| `Duplicate class com.musediagnostics.taal...` | Old and new AARs are both in the project. Keep only the 3.0.0 files |
| TAAL screen under the status bar or navigation bar | You are using a 2.0.0 AAR. 3.0.0 handles this |
| "TAAL device not connected" | Check the cable and OTG, then `SurrUtils.isTaalDeviceConnected()` |
| Recording captures the wrong microphone | Unplug wired headphones with a microphone; use Bluetooth headphones |

## 23. Technical Limitations

1. **AUX headphones conflict:** Android gives wired headphone microphones priority over USB. With wired headphones with a microphone connected, recording uses the headphone microphone. Use Bluetooth headphones.
2. **OTG required:** the TAAL device connects by USB. OTG must be supported and enabled on the phone.
3. **Portrait only:** all TAAL screens are portrait. Only the full-screen heart chart turns landscape.
4. **WAV only:** 16-bit PCM, mono, 44,100 Hz. Other formats throw `InvalidFileNameException`.
5. **Filtered file header:** the `_filtered.wav` header is finished just after recording stops. The file plays immediately; strict tools may show a wrong length for 1-2 seconds.
6. **Custom range:** `setCustomBandpass()` ignores an invalid range without an error. Check lowCut < highCut in your own UI.
7. **Heart analysis:** Heart and Custom recordings only.
8. **WhatsApp:** may convert a shared WAV to its own audio format. Send it as a document to keep the original.

## 24. Best Practices to Connect TAAL to Android

1. Charge the TAAL device before use. A low battery can make the USB connection unstable.
2. TAAL has a USB-A port. For phones with USB-C use a USB-C to USB-A OTG adapter. For phones with micro-USB use an OTG converter. Make sure OTG is enabled on the phone.
3. Do not use wired headphones with a microphone while recording. Use Bluetooth headphones.
4. Always call `release()` on TaalPlayer when your screen is destroyed.
5. Always unregister `TaalConnectionBroadcastReceiver` in `onStop`.
6. Check the connection when your screen opens with `SurrUtils.isTaalDeviceConnected(context)`.
7. Do not call `setPreFilter()` on `_filtered.wav` files. The filter is already in the file.
8. Keep pre-amplification moderate (5-15 dB) in most clinics. Above 20 dB the signal may clip in noisy rooms.
9. Wrap `taalRecorder.start()` in try-catch for `TaalDisconnectedException` and show a clear "connect the TAAL device" message.

*This document and the information contained herein are confidential to and the property of MUSE Diagnostics. Unauthorized access, copying and replication are prohibited. This document must not be copied in whole or part by any means, without the written authorization of MUSE Diagnostics.*
