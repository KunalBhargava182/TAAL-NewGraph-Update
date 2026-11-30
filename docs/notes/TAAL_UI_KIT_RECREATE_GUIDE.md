# TAAL UI Recreation Guide — Build Your Own Recording/Playback Screens on `taal-core`

## Purpose

`taal-ui-kit.aar` is MUSE Diagnostics' pre-built UI layer for the TAAL digital stethoscope: a
ready-made record → review → save → browse flow with its own Activities and Navigation graph.
Some integrators don't want that AAR at all — they have their own app architecture, their own
navigation, their own design language, and just want **the exact same recording/playback
behavior and UI** wired into their own screens, using only `taal-core` (the pure audio engine).

This document is that recipe. Every screen's exact logic — state machine, filter handling,
waveform rendering math, BPM calculation, save mechanism, file conventions — is described here
in enough detail (with real, working code) that you can rebuild it in your own app as your own
custom screens, and it will look and behave identically to the shipped `taal-ui-kit` SDK.

Verified directly against `taal-ui-kit` and `taal-core` source on the `main` branch of the TAAL
Android monorepo (2026-09-24). This module has had zero commits changing it since a 2026-09-08
line-by-line source audit, so this document reflects the current, real behavior — not a stale
snapshot.

---

## 1. Architecture Overview

`taal-core` (package `com.musediagnostics.taal`) gives you:

- `TaalRecorder` — captures from the TAAL USB stethoscope, applies DSP filtering + pre-amp in
  real time, writes both a raw and a filtered WAV file to disk, and streams live float sample
  buffers to your UI for waveform/BPM display.
- `TaalPlayer` — plays back a WAV file, applying the same DSP filter/pre-amp chain, streaming
  live buffers back to your UI for waveform/progress display.
- `PreFilter` enum (`HEART, LUNGS, BOWEL, PREGNANCY, FULL_BODY`) — preset bandpass filters.
- `SurrUtils.isTaalDeviceConnected(context)` — a rigorous USB-Audio-class connection check.
- `TaalConnectionBroadcastReceiver` — notifies you of **future** USB attach/detach events only.

Everything in this document — the Recording screen, Player/Save screen, and Saved Recordings
list — is UI you build yourself on top of those primitives. `taal-ui-kit` itself has zero
dependencies beyond `taal-core` plus standard AndroidX/Material/MPAndroidChart libraries
(`taal-ui-kit/build.gradle.kts:48`) — there is nothing "special" inside the AAR that isn't
reproducible with public APIs.

### Two integration points you must adapt

The original code (documented faithfully below) assumes MUSE's own `TaalRecorderActivity` +
`TaalPlayerActivity` + Jetpack Navigation graph. When you rebuild this as your own screens, two
points need to change — they're called out inline everywhere they matter:

- **① Initial values.** The original reads `preFilter` / `preAmplification` from the hosting
  Activity's intent extras (`TaalRecorderActivity.EXTRA_PRE_FILTER`,
  `EXTRA_PRE_AMPLIFICATION`). Replace with however your own screen receives its initial config
  — fragment arguments, a ViewModel injected by your DI, a constructor parameter, whatever your
  app already uses.
- **② Screen transitions.** The original calls `findNavController().navigate(...)` between four
  fragments (Recording → Player → SaveRecording → SavedRecordings, plus back-navigation).
  Replace every one of these with your own navigation call (your own Nav graph, a plain
  `FragmentTransaction`, `startActivity`, Compose navigation — your choice). Each call site is
  marked `// ② YOUR NAVIGATION HERE` below.

Everything else — the `taal-core` wiring, the waveform math, the BPM calculation, the filter
logic, the save mechanism — has zero dependency on MUSE's Activities and can be reproduced
verbatim.

---

## 2. Dependencies

```kotlin
// your module's build.gradle.kts
android {
    buildFeatures {
        viewBinding = true   // or use findViewById / Compose — the logic below doesn't require ViewBinding specifically
    }
}

dependencies {
    implementation(project(":taal-core"))   // or files("libs/taal-core.aar")

    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")   // Slider, RangeSlider, MaterialCardView, MaterialAlertDialogBuilder
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.recyclerview:recyclerview:1.3.2")               // only if you build the Saved Recordings list
    implementation("androidx.navigation:navigation-fragment-ktx:2.7.6")      // only if you keep Jetpack Navigation — optional
    implementation("androidx.navigation:navigation-ui-ktx:2.7.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.7.0")
    implementation("androidx.lifecycle:lifecycle-livedata-ktx:2.7.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.7.3")

    implementation("com.github.PhilJay:MPAndroidChart:v3.1.0")   // waveform LineChart — swappable, see note below
}
```

```kotlin
// settings.gradle.kts — required for MPAndroidChart (it's distributed via JitPack, not Maven Central)
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}
```

If you don't want MPAndroidChart, every chart call in this doc is isolated to
`setupWaveformChart()` / `updateWaveform()` / `loadFullWaveform()` — swap those for your own
charting/Canvas code and leave the rest of the logic untouched. The actual chart *data* you feed
it (X = seconds, Y = normalized sample amplitude in `[-1, 1]`) is charting-library-agnostic.

---

## 3. Permissions & Manifest

```xml
<uses-permission android:name="android.permission.RECORD_AUDIO" />
<uses-permission android:name="android.permission.USB_PERMISSION" />
<uses-permission
    android:name="android.permission.WRITE_EXTERNAL_STORAGE"
    android:maxSdkVersion="28" />

<uses-feature
    android:name="android.hardware.usb.host"
    android:required="false" />
```

- `RECORD_AUDIO` is a dangerous permission — must be requested at runtime (Android 6+), or
  the recorder crashes with an uncaught `SecurityException` the instant it starts.
- `WRITE_EXTERNAL_STORAGE` is only needed on API 24–28 for the legacy public-storage save path
  (see §6.3) — on API 29+ (scoped storage / MediaStore) it's not required at all.
- If you want a shareable saved file (like the original's Share button, §7), declare your own
  `FileProvider` pointing at wherever you save recordings:

```xml
<provider
    android:name="androidx.core.content.FileProvider"
    android:authorities="${applicationId}.yourapp.fileprovider"
    android:exported="false"
    android:grantUriPermissions="true">
    <meta-data
        android:name="android.support.FILE_PROVIDER_PATHS"
        android:resource="@xml/your_file_paths" />
</provider>
```
```xml
<!-- res/xml/your_file_paths.xml -->
<paths>
    <files-path name="saved_recordings" path="saved/" />
</paths>
```

Both original SDK screens are **locked to portrait orientation** — this is a deliberate design
constraint (the waveform/UI layout assumes portrait); carry it over unless you have a specific
reason to support landscape.

---

## 4. Screen 1 — Recording

### 4.1 State machine

Three states, backed by a `ViewModel`:

```kotlin
enum class RecordingUiState { IDLE, RECORDING, STOPPED }

class RecordingViewModel : ViewModel() {
    private val _uiState = MutableLiveData(RecordingUiState.IDLE)
    val uiState: LiveData<RecordingUiState> = _uiState

    private val _timerSeconds = MutableLiveData(0)
    val timerSeconds: LiveData<Int> = _timerSeconds

    private val _currentFilter = MutableLiveData("HEART")
    val currentFilter: LiveData<String> = _currentFilter

    private val _bpm = MutableLiveData(0)
    val bpm: LiveData<Int> = _bpm

    private val _preAmpDb = MutableLiveData(5)
    val preAmpDb: LiveData<Int> = _preAmpDb

    var currentRecordingPath: String = ""     // raw WAV temp path
    var currentFilteredPath: String = ""       // filtered WAV temp path
    var customLowCut: Float? = null            // only used when filter == "CUSTOM"
    var customHighCut: Float? = null

    fun setUiState(state: RecordingUiState) { _uiState.value = state }
    fun updateTimer(seconds: Int) { _timerSeconds.value = seconds }
    fun setFilter(filter: String) { _currentFilter.value = filter }
    fun setBpm(bpm: Int) { _bpm.value = bpm }

    // Pre-amp range is 0–30 dB, not 0–20 — this matches taal-core's own
    // TaalRecorder.setPreAmplification() clamp exactly.
    fun setPreAmp(db: Int) { _preAmpDb.value = db.coerceIn(0, 30) }

    fun formatTimer(seconds: Int): String {
        val clamped = seconds.coerceAtLeast(0)
        val hours = clamped / 3600
        val minutes = (clamped % 3600) / 60
        val secs = clamped % 60
        return String.format("%02d:%02d:%02d", hours, minutes, secs)
    }
}
```

`IDLE` → tap record → `RECORDING` → tap stop → the fragment immediately navigates to the Player
screen instead of rendering a distinct "STOPPED" UI state in place.

### 4.2 Filters — 5 presets + CUSTOM bandpass

Six filter options total: **HEART, LUNGS, BOWEL, PREGNANCY, FULL_BODY** (the `PreFilter` enum
in `taal-core`) plus a sixth **CUSTOM** option that is *not* part of `PreFilter` — it calls a
separate `TaalRecorder.setCustomBandpass(lowHz, highHz)` API instead.

Selecting CUSTOM reveals a range panel: a Material `RangeSlider` (0–24000 Hz) plus two
`TextInputEditText` fields for Low Cut / High Cut, two-way bound:

```kotlin
private fun setupCustomRangePanel() {
    val initLow  = viewModel.customLowCut  ?: 20f
    val initHigh = viewModel.customHighCut ?: 10000f
    viewModel.customLowCut  = initLow
    viewModel.customHighCut = initHigh

    customRangeSlider.values = listOf(initLow.coerceIn(0f, 24000f), initHigh.coerceIn(0f, 24000f))
    customLowCutInput.setText(initLow.toInt().toString())
    customHighCutInput.setText(initHigh.toInt().toString())

    var isUpdating = false
    customRangeSlider.addOnChangeListener { _, _, _ ->
        if (isUpdating) return@addOnChangeListener
        isUpdating = true
        val vals = customRangeSlider.values
        customLowCutInput.setText(vals[0].toInt().toString())
        customHighCutInput.setText(vals[1].toInt().toString())
        viewModel.customLowCut  = vals[0]
        viewModel.customHighCut = vals[1]
        isUpdating = false
    }
    // customLowCutInput / customHighCutInput each get a TextWatcher that mirrors typed
    // values back into the RangeSlider (clamped to 1..24000, keeping low < high) —
    // see taal-ui-kit RecordingFragment.kt:251-281 for the exact two-way sync logic.
}
```

Validation before starting a CUSTOM recording (blank/zero/inverted range) shows a
`MaterialAlertDialogBuilder` error and blocks the start:

```kotlin
val message = when {
    lowText.isNullOrEmpty() && highText.isNullOrEmpty() ->
        "Low Cut and High Cut cannot be blank.\nPlease enter valid frequency values."
    lowText.isNullOrEmpty() -> "Low Cut cannot be blank."
    highText.isNullOrEmpty() -> "High Cut cannot be blank."
    low == null || low <= 0f -> "Low Cut cannot be 0 Hz. Please enter a frequency greater than 0 Hz."
    high == null || high <= 0f -> "High Cut cannot be 0 Hz. Please enter a frequency greater than 0 Hz."
    low >= high -> "Low Cut (${low.toInt()} Hz) must be less than High Cut (${high.toInt()} Hz)."
    else -> null
}
```

**Mutual exclusivity rule**: call either `setPreFilter(PreFilter.valueOf(filterName))` OR
`setCustomBandpass(low, high)` on the `TaalRecorder` — never both. The last call wins if you do,
so just branch on whether the selected filter is `"CUSTOM"`.

### 4.3 Pre-amp slider

A single Material `Slider`, 0–30 dB, step 1, default 5:

```xml
<com.google.android.material.slider.Slider
    android:id="@+id/ampSlider"
    android:stepSize="1"
    android:value="5"
    android:valueFrom="0"
    android:valueTo="30" />
```

There is **no secondary numeric dB entry panel** — just the slider + a `"$db dB"` label. Wired
straight to the live recorder:

```kotlin
ampSlider.addOnChangeListener { _, value, _ ->
    val db = value.toInt()
    viewModel.setPreAmp(db)
    ampLabel.text = "$db dB"
    taalRecorder?.setPreAmplification(db)   // live-adjustable during recording
}
```

Important quirk to carry over deliberately or not: the original **force-resets pre-amp to 5 dB
on every `onResume()`** —

```kotlin
override fun onResume() {
    super.onResume()
    checkDeviceConnectionStatus()
    if (taalRecorder == null) resetToIdle()
    viewModel.setPreAmp(5)
    ampSlider.value = 5f
    ampLabel.text = "5 dB"
}
```

### 4.4 Waveform rendering — the exact algorithm

This is the trickiest part to reproduce faithfully. Constants:

```kotlin
private const val WINDOW_SECONDS = 10f          // chart shows a rolling 10-second window
private const val INPUT_SAMPLE_RATE = 44100f
private const val DOWNSAMPLE_STEP = 44          // ~1002 points/sec plotted (44100/44)
private const val WARMUP_MS = 2000L             // 2s warmup before Y-axis scale locks
private const val HEADROOM = 1.5f               // Y-axis peak = observed peak * 1.5
private const val MIN_PEAK = 0.02f              // floor, so a near-silent signal isn't over-zoomed
```

Chart setup (MPAndroidChart `LineChart`): X axis hidden, left Y axis hidden and initially
`[-1, 1]`, touch disabled, fixed 10s visible window (`setVisibleXRangeMaximum/Minimum`).

Per audio buffer callback:

```kotlin
private fun updateWaveform(timestamp: Double, data: FloatArray) {
    // 1. Track peak amplitude of this buffer
    var bufferPeak = 0f
    for (sample in data) { val abs = Math.abs(sample); if (abs > bufferPeak) bufferPeak = abs }

    // 2. Downsample: keep every 44th sample as a chart Entry
    for (i in data.indices step DOWNSAMPLE_STEP) {
        val currentX = totalSamplesProcessed.toFloat() / INPUT_SAMPLE_RATE
        waveformEntries.add(Entry(currentX, data[i]))
        totalSamplesProcessed += DOWNSAMPLE_STEP
    }
    val latestX = totalSamplesProcessed.toFloat() / INPUT_SAMPLE_RATE

    // 3. Page-based memory cleanup — keep only the current + previous 10s page
    val currentPage = (latestX / WINDOW_SECONDS).toInt()
    val minXToKeep = (currentPage - 1) * WINDOW_SECONDS
    if (minXToKeep > 0) {
        val it = waveformEntries.iterator()
        while (it.hasNext()) { if (it.next().x < minXToKeep) it.remove() else break }
    }

    // 4. Warmup: lock the Y-axis scale once, after WARMUP_MS of recording
    val now = System.currentTimeMillis()
    if (!warmupDone) {
        if (bufferPeak > warmupPeak) warmupPeak = bufferPeak
        if (lastPeakUpdateTime == 0L) lastPeakUpdateTime = now
        if (now - lastPeakUpdateTime >= WARMUP_MS) {
            warmupDone = true
            peakAmplitude = (warmupPeak * HEADROOM).coerceIn(MIN_PEAK, 1.0f)
            chart.axisLeft.axisMinimum = -peakAmplitude
            chart.axisLeft.axisMaximum = peakAmplitude
        }
    }

    // 5. Reuse the LineDataSet in place (avoid replacing chart.data — prevents blank frames)
    val snapshot = ArrayList(waveformEntries.toList())
    val ds = waveformDataSet
    if (ds == null || chart.data == null) {
        waveformDataSet = LineDataSet(snapshot, "Waveform").apply {
            setDrawCircles(false); setDrawValues(false); lineWidth = 1.5f
            mode = LineDataSet.Mode.LINEAR; setDrawHighlightIndicators(false)
        }
        chart.data = LineData(waveformDataSet)
    } else {
        ds.values = snapshot
        chart.data?.notifyDataChanged()
    }
    chart.notifyDataSetChanged()
    chart.setVisibleXRangeMaximum(WINDOW_SECONDS)
    chart.setVisibleXRangeMinimum(WINDOW_SECONDS)
    chart.moveViewToX(currentPage * WINDOW_SECONDS)   // snap camera to current page start
    chart.invalidate()
}
```

**Pre-amp is undone before drawing**, so the graph always shows the acoustic signal level, not
the amplified capture:

```kotlin
val preAmpDb = viewModel.preAmpDb.value ?: 5
val preAmpGain = Math.pow(10.0, preAmpDb / 20.0).toFloat()
val displayData = if (preAmpGain > 1.001f) {
    FloatArray(data.size) { i -> data[i] / preAmpGain }
} else data
```

### 4.5 Wiring to `TaalRecorder`

```kotlin
val ts = System.currentTimeMillis()
val rawFilePath = "${context.filesDir}/recording_${ts}_raw.wav"
val filteredFilePath = "${context.filesDir}/recording_${ts}_filtered.wav"

taalRecorder = TaalRecorder(context).apply {
    setRawAudioFilePath(rawFilePath)
    setFilteredAudioFilePath(filteredFilePath)
    setRecordingTime(300)                              // see Known Limitations §11 — this is hard-coded, not a caller-supplied value in the original
    setPlayback(false)
    setPreAmplification(viewModel.preAmpDb.value ?: 5)
    if (filterName == "CUSTOM") {
        setCustomBandpass(viewModel.customLowCut!!.toDouble(), viewModel.customHighCut!!.toDouble())
    } else {
        setPreFilter(PreFilter.valueOf(filterName))
    }

    onInfoListener = object : TaalRecorder.OnInfoListener {
        override fun onStateChange(state: RecorderState) {
            when (state) {
                RecorderState.RECORDING -> viewModel.setUiState(RecordingUiState.RECORDING)
                RecorderState.STOPPED -> viewModel.setUiState(RecordingUiState.STOPPED)
                else -> {}
            }
        }
        override fun onDeviceDisconnected() {
            // Delete both partial temp files and reset to IDLE — see §4.7
        }
        override fun onSilentRecordingDetected(isFirstSinceConnect: Boolean) {
            // See §4.8 — cold-start dialog
        }
        override fun onProgressUpdate(sampleRate: Int, bufferSize: Int, timeStamp: Double, data: FloatArray) {
            // Feed BPM calculator (§8), feed waveform (§4.4), update timer
        }
    }
}
taalRecorder?.start()
```

`TaalRecorder.start()` throws `TaalDisconnectedException` synchronously if no USB audio device
is attached — the original wraps `startRecording()` in a try/catch and shows a generic
`MaterialAlertDialogBuilder("Recording Error", e.message)` dialog rather than pre-checking
connection status before calling `start()`. If you want a friendlier, pre-emptive check, call
`SurrUtils.isTaalDeviceConnected(context)` yourself right before starting — see §9 for why that
must always be a **fresh** call, never a cached boolean.

### 4.6 Device connection icon

The original's top-bar device icon does **not** use `SurrUtils.isTaalDeviceConnected()`. It uses
a simpler raw check — "is any USB device attached at all" — via two paths:

```kotlin
// (a) TaalConnectionBroadcastReceiver — fires only on FUTURE attach/detach events
connectionReceiver = TaalConnectionBroadcastReceiver(object : TaalConnectionBroadcastReceiver.TaalConnectionListener {
    override fun onTaalConnect() { deviceIcon.setColorFilter(Color.parseColor("#128CB2")) }   // teal = connected
    override fun onTaalDisconnect() { deviceIcon.setColorFilter(Color.parseColor("#333333")) } // dark grey = disconnected
})
connectionReceiver?.register(context)   // register in onViewCreated

// (b) An active poll on onResume(), to catch a device already connected before the receiver registered
private fun checkDeviceConnectionStatus() {
    val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
    val color = if (usbManager.deviceList.isNotEmpty()) "#128CB2" else "#333333"
    deviceIcon.setColorFilter(Color.parseColor(color))
}
```

Unregister the receiver in `onDestroyView`/`onStop`. If you want stricter "is this actually a
TAAL / USB-Audio device" detection rather than "is any USB device attached", use
`SurrUtils.isTaalDeviceConnected(context)` instead of the raw `deviceList.isNotEmpty()` check —
it filters specifically for `UsbConstants.USB_CLASS_AUDIO` at the device or interface level.

### 4.7 Device-disconnect handling

```kotlin
override fun onDeviceDisconnected() {
    stopAudioMonitor()
    taalRecorder = null
    // Discard the partial recording — device disconnected mid-capture
    File(viewModel.currentRecordingPath).delete()
    File(viewModel.currentFilteredPath).delete()
    Toast.makeText(context, "Device disconnected. Please connect the device.", Toast.LENGTH_LONG).show()
    resetToIdle()
}
```

### 4.8 Cold-start silent-recording dialog

```kotlin
override fun onSilentRecordingDetected(isFirstSinceConnect: Boolean) {
    if (!isFirstSinceConnect) return   // only shown once per physical USB connection — the
                                        // "not-first" variant proved unreliable/false-positive
                                        // in testing and was intentionally dropped
    // Anchored to the Activity window, not the fragment view, because by the time this
    // fires the recording has already ended and the user may already be on the Player screen.
    AlertDialog.Builder(activity)
        .setTitle("Ready to Capture")
        .setMessage("Your TAAL device has been detected and is now ready. Please discard this recording and start a new one.")
        .setPositiveButton("OK", null)
        .setCancelable(false)
        .show()
}
```

This fires from `taal-core` when a completed recording's peak (measured on the **filtered,
pre-amplified** signal — deliberately not the raw signal, to avoid false positives on quiet
valid recordings) never exceeded `0.01f`.

### 4.9 Live audio monitoring (optional passthrough)

The original also plays back what's being recorded live, through a second `AudioTrack`, so the
user hears themselves in real time:

```kotlin
private fun startAudioMonitor() {
    val minBuf = AudioTrack.getMinBufferSize(44100, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
    audioTrack = AudioTrack(AudioManager.STREAM_MUSIC, 44100, AudioFormat.CHANNEL_OUT_MONO,
        AudioFormat.ENCODING_PCM_16BIT, minBuf * 2, AudioTrack.MODE_STREAM).apply { play() }
}
// inside onProgressUpdate: convert each Float [-1,1] sample to Short and audioTrack.write(...)
```
Stop and release it (`stopAudioMonitor()`) when recording stops or the device disconnects. This
is optional UX — omit it if you don't want live monitoring.

---

## 5. Screen 2 — Player + Save

### 5.1 PlayerFragment

Receives (① adapt however your screen gets these): `filePath`, `rawFilePath`, `isNewRecording`
(bool), `filterName`.

**Save/Discard bar visibility is gated purely on `isNewRecording`** — visible only when arriving
straight from a fresh recording; hidden when arriving from the Saved Recordings list or any
"just review an existing file" entry point.

**Full waveform load** — reads the whole WAV file's bytes, manually parses 16-bit little-endian
PCM starting at byte 44 (skips the header directly, no library needed), downsamples to ≤3000
points for chart performance:

```kotlin
private fun loadFullWaveform(filePath: String) {
    val bytes = File(filePath).readBytes()
    val totalSamples = (bytes.size - 44) / 2
    val sampleStep = maxOf(1, totalSamples / 3000)
    val entries = ArrayList<Entry>()
    var sampleIndex = 0
    for (i in 44 until bytes.size - 1 step sampleStep * 2) {
        val low = bytes[i].toInt() and 0xFF
        val high = bytes[i + 1].toInt() shl 8
        val sample = (high or low).toShort().toFloat() / 32768f
        entries.add(Entry(sampleIndex.toFloat() / 44100f, sample))
        sampleIndex += sampleStep
    }
    // -> LineDataSet(entries), chart.setVisibleXRangeMaximum(4f) — a 4-second visible window
    //    with pinch/drag enabled (setScaleEnabled/isDragEnabled = true) to scroll through it.
}
```

**Double-filter avoidance** — files from the normal recording flow are already `_filtered.wav`
(DSP baked in during recording), so playback must skip re-applying a preset filter:

```kotlin
player = TaalPlayer(context).apply {
    setDataSource(filePath)
    if (!File(filePath).name.contains("_filtered")) {
        setPreFilter(try { PreFilter.valueOf(filterName) } catch (_: Exception) { PreFilter.HEART })
    }
    // never call setPreFilter() on an already-_filtered.wav file
}
```

**Pre-amp slider on this screen too** (0–30 dB, same widget pattern as Recording) — but it is
**independent state**: it's wired straight to `player.setPreAmplification(db)` for live playback
gain, with no shared ViewModel/value between the Recording screen's pre-amp and this one. Both
simply default to 5 dB in their own XML.

**Playback progress / centering**:

```kotlin
player?.onPlaybackProgress = { timestamp, _ ->
    timerText.text = String.format("%02d:%02d", timestamp.toInt() / 60, timestamp.toInt() % 60)
    val halfRange = chart.visibleXRange / 2f
    val centerX = if (timestamp.toFloat() < halfRange) halfRange else timestamp.toFloat()
    chart.centerViewTo(centerX, 0f, YAxis.AxisDependency.LEFT)   // follow the playhead once past half-range
}
player?.onPlaybackComplete = {
    isPlaying = false
    // reset play icon, re-center chart to visibleXRange / 2
}
```

**Discard**:

```kotlin
private fun confirmDiscard(filePath: String, rawFilePath: String) {
    MaterialAlertDialogBuilder(context)
        .setTitle("Discard Recording?")
        .setMessage("This recording will be permanently deleted.")
        .setPositiveButton("Discard") { _, _ ->
            File(filePath).delete()
            if (rawFilePath.isNotEmpty()) File(rawFilePath).delete()
            // ② YOUR NAVIGATION HERE — original falls back to "finish with RESULT_CANCELED"
            //    if hosted in TaalRecorderActivity, else just navigates up.
        }
        .setNegativeButton("Keep") { d, _ -> d.dismiss() }
        .show()
}
```

Always release the player on teardown: `player?.stop(); player?.release()` in `onDestroyView`.

### 5.2 SaveRecordingFragment — exact save mechanism

Receives `filePath` (filtered temp path), `rawFilePath`, `filterName`.

1. Pre-fills the filename input with `yyyyMMdd_HHmmss` (current timestamp).
2. On Save: sanitize the user's name — `Regex("[/\\\\:*?\"<>|]")` → `_` — then build
   `fullSaveName = "${filterName}_${safeName}"`. **Every saved file is prefixed by its filter
   name** — this convention is what the Saved Recordings list later parses to recover the filter.
3. **Internal save always runs first**, on `Dispatchers.IO`, and always succeeds independent of
   any OS permission:
   ```kotlin
   val savedDir = File(context.filesDir, "saved").also { it.mkdirs() }
   moveFile(File(filteredTempPath), File(savedDir, "${fullSaveName}_filtered.wav"))
   moveFile(File(rawTempPath),      File(savedDir, "${fullSaveName}_raw.wav"))
   // moveFile: renameTo() first, falling back to copyTo(overwrite=true) + delete()
   ```
4. **Separately**, attempt a public Music-folder copy, branching by API level:
   ```kotlin
   if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
       // MediaStore insert, RELATIVE_PATH = "Music/Taal Saved Audios", MIME_TYPE = "audio/wav",
       // IS_PENDING=1 -> write via resolver.openOutputStream(uri) -> IS_PENDING=0.
       // No runtime permission needed (scoped storage).
   } else {
       // Direct write to Environment.getExternalStoragePublicDirectory(DIRECTORY_MUSIC)/Taal Saved Audios/
       // Requires WRITE_EXTERNAL_STORAGE, requested via ActivityResultContracts.RequestPermission()
       // if not already granted; the actual copy is deferred into the permission-result callback.
   }
   ```
   **Both branches wrap failures in a silent catch** — a failed public copy is non-fatal, because
   the internal `filesDir/saved/` copy from step 3 is already complete by the time this runs.
5. On success, notify your host of the saved file path (② adapt — original calls
   `TaalRecorderActivity.storeResult(finalPath)`) and navigate to the Saved Recordings screen,
   popping Player + SaveRecording off the back stack but keeping Recording as the new bottom.

The layout has an unused "filter chip" TextView that the original explicitly hides
(`binding.filterChip.visibility = View.GONE`) and never shows — deliberately omit that view
entirely in your rebuild rather than reproducing dead UI.

---

## 6. Screen 3 — Saved Recordings List

```kotlin
private fun loadRecordings() {
    val savedDir = File(context.filesDir, "saved")
    val files = savedDir.listFiles { f -> f.name.endsWith("_filtered.wav") }
        ?.sortedByDescending { it.lastModified() } ?: emptyList()
    // raw files are hidden from the list — only *_filtered.wav is shown, one row per recording
}
```
Reload both in `onViewCreated` and `onResume` (so the list refreshes after returning from
Player/Save).

**Filter-name parsing convention** — filenames are `"{FILTER}_{userInput}_filtered.wav"`, parsed
against a hard-coded known-filter list:
```kotlin
val known = listOf("FULL_BODY", "PREGNANCY", "CUSTOM", "LUNGS", "BOWEL", "HEART")
val filterName = known.firstOrNull { fileNameWithoutExtension.startsWith("${it}_") } ?: "HEART"
```
(Order matters only in that `"FULL_BODY"` must be checked as a whole token — using
`startsWith("${it}_")` avoids `"BOWEL"` false-matching `"BOWEL_LUNGS_..."`-style names, so keep
the underscore in the match.) If you add a new filter option later, this list must be updated
wherever you duplicate it — the original has this exact same list independently duplicated in
both the fragment and its adapter; consider centralizing it in your rebuild.

**Share** — via your own `FileProvider` (§3):
```kotlin
val uri = FileProvider.getUriForFile(context, "${context.packageName}.yourapp.fileprovider", file)
val intent = Intent(Intent.ACTION_SEND).apply {
    type = "audio/wav"
    putExtra(Intent.EXTRA_STREAM, uri)
    putExtra(Intent.EXTRA_SUBJECT, file.nameWithoutExtension)
    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}
startActivity(Intent.createChooser(intent, file.nameWithoutExtension))
```
Only the filtered file is shared, never the raw file.

**Delete** — deletes the filtered file and its sibling raw file (derived by string-replacing
`"_filtered.wav"` → `"_raw.wav"`), then reloads the list.

**Duration** — computed inline rather than via any shared util: `(file.length() - 44) / 2 / 44100`
seconds (44-byte WAV header, 16-bit mono PCM @ 44100 Hz).

---

## 7. `taal-core` API Reference (as actually used above)

```kotlin
class TaalRecorder(context: Context) {
    fun setRawAudioFilePath(path: String)        // must end in ".wav"; throws otherwise
    fun setFilteredAudioFilePath(path: String)   // must end in ".wav"
    fun setRecordingTime(seconds: Int)           // coerced to >= 1
    fun setPlayback(enabled: Boolean)
    fun setPreFilter(filter: PreFilter)          // mutually exclusive with setCustomBandpass — last call wins
    fun setCustomBandpass(lowCut: Double, highCut: Double)
    fun setPreAmplification(db: Int)             // coerced to 0..30, live-adjustable during recording
    fun start()                                  // throws TaalDisconnectedException if no USB audio device attached
    fun stop()
    fun reset()
    fun getState(): RecorderState                // INITIAL | RECORDING | STOPPED

    interface OnInfoListener {
        fun onStateChange(state: RecorderState)
        fun onProgressUpdate(sampleRate: Int, bufferSize: Int, timeStamp: Double, data: FloatArray)
        fun onRawProgressUpdate(data: FloatArray) {}       // pre-filter/pre-amp tap, default no-op
        fun onDeviceDisconnected() {}                       // fires mid-recording; already stopped/finalized by the time this fires
        fun onSilentRecordingDetected(isFirstSinceConnect: Boolean) {}
    }
}

enum class PreFilter { HEART, LUNGS, BOWEL, PREGNANCY, FULL_BODY }

class TaalPlayer(context: Context) {
    fun setDataSource(filePath: String)          // throws InvalidFileNameException if missing/not .wav; reads WAV header sample rate automatically (44100 default, also supports 8000Hz files)
    fun setLooping(loop: Boolean)
    fun setPreFilter(filter: PreFilter)
    fun setCustomBandpass(lowCut: Double, highCut: Double)
    fun setPreAmplification(db: Float)           // live-adjustable during playback
    fun prepare()
    fun start()
    fun stop()
    fun release()                                // always call when done, to free the AudioTrack
    fun reset()
    var onPlaybackProgress: ((Double, FloatArray) -> Unit)?
    var onPlaybackComplete: (() -> Unit)?
}

object SurrUtils {
    fun isTaalDeviceConnected(context: Context): ConnectionStatus
    // ConnectionStatus: CONNECTED | NOT_CONNECTED | DEVICE_DOES_NOT_SUPPORT_OTG | INVALID_TAAL_CONNECTED
    // Filters specifically for USB_CLASS_AUDIO at device or interface level — stricter than a raw deviceList check.
}

class TaalConnectionBroadcastReceiver(listener: TaalConnectionListener) : BroadcastReceiver() {
    fun register(context: Context)     // call in onViewCreated/onStart
    fun unregister(context: Context)   // MUST call in onDestroyView/onStop
    interface TaalConnectionListener { fun onTaalConnect(); fun onTaalDisconnect() }
    // Only fires for FUTURE attach/detach — a device already connected before register() is missed.
    // Never rely on a cached "isConnected" boolean set only from this callback — always re-check
    // fresh (e.g. via SurrUtils.isTaalDeviceConnected()) at the moment you actually need the answer.
}
```

---

## 8. BPM Calculation (`HeartBpmCalculator`)

Autocorrelation-based heart-rate estimator over the filtered/amplified PCG signal. Designed so
`addSamples()` (fast, buffer copy only) runs on the audio callback thread, and `computeBpm()`
(heavier) runs on a background coroutine scope.

```kotlin
class HeartBpmCalculator(private val sampleRate: Int = 44100) {
    private val analysisRate = 1000                              // downsampled analysis rate
    private val downsampleFactor = sampleRate / analysisRate      // 44 for 44100Hz input
    private val bufferDurationSec = 4.0
    private val bufferSize = (analysisRate * bufferDurationSec).toInt()   // 4000-sample ring buffer

    fun addSamples(data: FloatArray): Boolean {
        // Accumulates abs(sample) into a running average, writes one averaged-envelope
        // value into the ring buffer every `downsampleFactor` input samples.
        // Returns true (time to compute) only when: not already computing,
        // >= 5000ms since the last compute, and >= 3 seconds of data collected.
    }

    fun computeBpm(): Int {
        // Extracts up to bufferSize samples in correct temporal order, then:
        // 1. Normalize by max value (bail if max < 0.0001f)
        // 2. 30-sample moving-average smoothing
        // 3. Autocorrelate over lag range [0.4s, 1.5s] i.e. a 40–150 BPM search window
        // 4. Take the lag with peak correlation; normalize against total signal energy
        // 5. Reject if normalizedCorr < 0.3 or bestLag == 0
        // 6. Clamp final result to 40..200 BPM, else return 0
    }

    fun reset()   // zero the buffer + all counters — call at the start of every new recording
}
```
Call `reset()` both when returning to idle and at the start of each new recording. See the full
source for the exact autocorrelation loop (`taal-ui-kit/src/main/java/.../dsp/HeartBpmCalculator.kt`)
if you need byte-for-byte reproduction — the above is the complete algorithm structure.

---

## 9. WAV Utilities

16-bit mono PCM @ 44100 Hz, 44-byte header throughout this whole flow.

```kotlin
object WavCropper {
    private const val WAV_HEADER_SIZE = 44
    private const val SAMPLE_RATE = 44100
    private const val BITS_PER_SAMPLE = 16
    private const val CHANNELS = 1

    fun getDurationSeconds(filePath: String): Float   // (fileLength - 44) / 2 / 44100
    fun getWaveformData(filePath: String, maxPoints: Int = 1000): FloatArray  // streamed, doesn't load whole file
    fun cropWav(inputPath: String, outputPath: String, startSeconds: Float, endSeconds: Float): Boolean
    // writes a fresh 44-byte RIFF/WAVE/fmt/data header for the cropped output
}
```
Note the original has **two independent WAV-parsing code paths** that are not unified:
`PlayerFragment.loadFullWaveform()` reads the entire file into memory (`readBytes()`), while
`WavCropper.getWaveformData()` streams via `FileInputStream` + `skip()`. Either approach works;
streaming is more memory-efficient for very long recordings.

---

## 10. Connection-Check Pattern (a real integration gotcha, worth carrying over)

If your rebuild adds any pre-flight "is the device connected?" check before starting a
recording (the original taal-ui-kit screen doesn't pre-check — see §4.5 — but many host apps
that integrate around this SDK do, and get this wrong): **never cache the connected/disconnected
state from `TaalConnectionBroadcastReceiver` and read it later.** The receiver only fires on
*future* attach/detach events — if the TAAL device was already plugged in before your receiver
registered, you'll never get a callback, and a cached boolean stays `false` forever even with
the device physically connected. Always re-check fresh at the moment you need the answer:

```kotlin
val status = SurrUtils.isTaalDeviceConnected(context)
if (status != SurrUtils.ConnectionStatus.CONNECTED) {
    // show "please connect device" — checked fresh, not from a stored flag
}
```

---

## 11. Known Limitations / Gotchas to Carry Over (or Fix, Your Choice)

- **`recordingTimeSeconds` is effectively a no-op in the original.** `RecordingFragment` hard-codes
  `setRecordingTime(300)` regardless of any caller-supplied value. If you want a configurable max
  recording length in your rebuild, actually thread your config value into `setRecordingTime(...)`
  — don't copy the hard-code.
- **Pre-amp is NOT shared between the Recording and Player screens.** Each screen's slider is
  independent state, defaulting to 5 dB; adjusting one has no effect on the other. This appears
  intentional (recording gain vs. playback gain are conceptually different knobs), not a bug.
- **Pre-amp resets to 5 dB on every `onResume()` of the Recording screen** — a deliberate
  "always start fresh" convention, not a bug; keep or drop it as you prefer.
- Both screens are portrait-locked by design.
- `RECORD_AUDIO` must be requested at runtime; a device connection must be re-checked fresh at
  the moment you act on it (§10), never from a receiver-set cached flag.
- Always unregister `TaalConnectionBroadcastReceiver` in `onStop`/`onDestroy`, and always call
  `taalPlayer.release()` when done with playback, to free the underlying `AudioTrack`.
- Never call `setPreFilter()` on a file whose name indicates it's already `_filtered.wav` —
  it was DSP-processed once already during recording.
- `setPreFilter()` and `setCustomBandpass()` are mutually exclusive on both `TaalRecorder` and
  `TaalPlayer` — whichever you call last wins if you call both.

---

## 12. What This Guide Deliberately Excludes

This recreates the `taal-ui-kit` SDK's own scope — the standalone record → review → save →
browse loop, with the CUSTOM/bandpass filter — and nothing more. Three features that exist in
MUSE's own full `app` module are **not** part of `taal-ui-kit` and are intentionally left out of
this guide:

- **No Equalizer / graphic EQ screen.** (`taal-core`'s `TaalPlayer.setGraphicEQ()` exists as an
  API, but no UI for it is documented here — that's an `app`-only screen.)
- **No PCG heart-sound segmentation feature** (report screen, full-screen chart, PDF export).
- **No database / patient-record linking.** Recordings are plain files under `filesDir/saved/`
  with filename-encoded metadata (filter-name prefix), not database rows. This is a deliberate
  "DB-free, standalone SDK" design choice — add your own persistence layer around these files if
  your app needs patient/record linkage.

If you need any of those three, they're separate scopes beyond what this document — or the
`taal-ui-kit` SDK it's based on — covers.
