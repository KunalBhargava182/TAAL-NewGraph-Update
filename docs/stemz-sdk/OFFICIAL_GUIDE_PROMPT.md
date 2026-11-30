I am attaching 3 files. Please build the official client integration guide for our new
**TAAL Stemz SDK 1.0.0**.

- `TAAL_SDK_Integration_Guide_v2.0.0_July_Update.pdf` → **FORMAT REFERENCE** (our previous
  official guide for a different SDK: look, layout, section style, tables, tone).
- `TAAL_SDK_Integration_Guide_v2.0.0_July_Update.md` → a text extraction of that same PDF. Code
  in it is squashed onto single lines only because of the PDF extraction. Do not copy that.
- `STEMZ_SDK_TEST_GUIDE.md` → **CONTENT SOURCE**. A test guide that an independent developer
  used to integrate both SDK files into a new app and test every feature on a real phone. All
  of its code is verified: it compiles and works. This is where the new guide's content comes
  from.

## Step 1 — Read everything first
Read all three files completely before writing anything: every page of the PDF, and every
section and every code block of the test guide. Then reply with a short summary:
- the section structure of the PDF;
- the list of topics and code files you found in the test guide.

Then continue straight to Step 2. Don't wait for me.

## Step 2 — Write the guide in the SAME FORMAT as the v2.0.0 PDF
Copy the PDF's presentation:
- **Cover page:**
  - MUSE Diagnostics logo (reuse it from the PDF if you can extract it, otherwise the text
    "MUSE DIAGNOSTICS");
  - title **"TAAL Stemz SDK"**;
  - subtitle **"Integration Guide for Android"**;
  - *taal-stemz-core + taal-stemz-ui-kit*;
  - **Version: 1.0.0**, Date: September 2026.
- **Every page:** header "MUSE Diagnostics | TAAL Stemz SDK Integration Guide" + "Version
  1.0.0", footer "Confidential — Property of MUSE Diagnostics" + page number.
- **Version History** table: 1.0.0 | September 2026 | First release.
- **Structure:**
  - numbered sections (1., 2., 2.1 …);
  - the same table style (bold shaded header row);
  - Import blocks before each API section;
  - "Public Methods" tables (Method | Valid States | Description);
  - the closing confidentiality paragraph on the last page.
- **Code:** real multi-line, properly indented code blocks in a monospace font with light
  shading. Never squash code onto one line.
- Add a clickable **Table of Contents** after the version history.

## Step 3 — Content (from the test guide), for the stemz team only
The AAR file names stay exactly **`taal-stemz-core.aar`** and **`taal-stemz-ui-kit.aar`**.

Keep the writing short and practical: little prose, lots of working code. Everything the test
guide covers must be in the official guide: TAAL connection, core usage, UI kit usage, and
building your own UI. Suggested sections, adapted from the PDF's order:

1. **Introduction:** what the SDK does, and the two AAR files.
2. **SDK Types:** taal-stemz-core (package `com.musediagnostics.taal.stemz`) and
   taal-stemz-ui-kit (package `com.musediagnostics.taal.stemz.uikit`). Explain that the UI kit
   includes the core.
3. **Features:**
   - Lite/Hard/Custom heart filters, pre-amp 0–30 dB, auto-stop;
   - PcgScale graph (1 large box = 1 s, 1 small box = 0.2 s, auto-scaled Y axis);
   - Clean Graph, live BPM, heart-sound analysis (S1/S2);
   - raw + filtered WAV, saved-recordings list, share .wav + graph PDF;
   - public Music folder copy, and hearing the sound while recording.
4. **Specifications** table (use the Facts Sheet below).
5. **Folder Structure** (use the one in the Facts Sheet).
6. **Setup & Installation**, step by step with the full code from the test guide:
   - AAR placement;
   - settings.gradle.kts with JitPack;
   - app/build.gradle.kts with every dependency, minSdk 26, ABI filters, Java 17 and
     viewBinding;
   - the manifest note;
   - ProGuard/R8: the SDKs ship their own rules;
   - required JDK / Gradle / AGP / Kotlin versions.
7. **TAAL Device Connection:**
   - `SurrUtils.isTaalDeviceConnected()` on launch;
   - `TaalConnectionBroadcastReceiver` register/unregister;
   - `onDeviceDisconnected`;
   - `TaalDisconnectedException` on start;
   - a small complete example (e.g. a device icon that turns teal when connected, as in the
     test guide's recorder).
8. **SDK Reference — TaalRecorder:**
   - state diagram;
   - common usage;
   - Public Methods table;
   - OnInfoListener: every callback, and which thread it runs on;
   - OnLiveStreamListener;
   - auto-stop.
9. **Hearing the sound while recording (live monitor):** the AudioTrack code, plus a ⚠️ warning
   to use a blocking `write()` and never `WRITE_NON_BLOCKING` (it causes noise).
10. **SDK Reference — TaalPlayer:** usage, methods table, progress/complete callbacks, and "do
    not setPreFilter on _filtered.wav".
11. **SDK Reference — PcgScale graph (core):**
    - `PcgTimeScale`, `PcgAmplitudeScale`, `PcgLiveDisplayFilter`, `PcgDisplayFilter` (Clean
      Graph), `PcgWavDecoder`, `HeartBpmCalculator`;
    - the full `PcgGraphView` code from the test guide as the reference implementation of
      drawing the graph yourself.
12. **SDK Reference — Heart-Sound Analysis (core):** `TaalCardiacSegmentation`, the
    `SegmentationOutcome` cases, `SegmentationResult` fields and extensions, converting 2000 Hz
    indices to seconds, drawing S1/S2 markers, and "always analyse the RAW file".
13. **SDK Reference — UI Kit:**
    - TaalRecorderActivity (getIntent with every parameter, the activity-result table, the
      in-screen Custom filter, the placement info, the flow Recorder → Review → Save → Saved
      Recordings);
    - TaalPlayerActivity;
    - TaalSavedRecordingsActivity;
    - Share (wav + pdf);
    - TaalStemzUiKit (VERSION, fileProviderAuthority, exportGraphPdf);
    - PcgSegmentationView.
14. **Integration Options:** a short comparison table, then full code for each:
    - A) UI kit (the test guide's Button 1);
    - B) core with a simple custom screen (Button 2, `CoreDemoActivity` + layout);
    - C) core with your own full UI-kit-style Recorder + Player (Button 3: `CoreRecorderActivity`,
      `CorePlayerActivity`, their layouts, colors, color selectors and every drawable).

    Put long files (layouts, drawables, full activities) in an **Appendix** with clear file
    paths, and link to them from the section.
15. **Dual File Output System:** raw vs filtered, naming, the saved folder, the public Music
    copy.
16. **Exceptions** table (only the ones in the Facts Sheet).
17. **Miscellaneous Utilities:** SurrUtils methods.
18. **Technical Limitations**
19. **Best Practices to Connect TAAL to Android.** Reuse the PDF's hardware advice (battery,
    OTG adapters, no wired headphones with a mic), plus the stemz-specific points.
20. **Troubleshooting / FAQ:** everything in the test guide's FAQ, plus its build problems
    (JDK 22+/25 vs Gradle 8.10.2, the `gradle/gradle-daemon-jvm.properties` file in new
    Android Studio templates, deleting template test folders, JitPack missing → MPAndroidChart
    not found).
21. **Appendix — complete source files** (verbatim from the test guide).

In all code:
- Rename the test project's names to neutral client names: package `com.example.stemzsdktest`
  → `com.yourcompany.yourapp`, app name "Stemz SDK Test" → "Your App". Do this consistently in
  every file (package lines, imports, the manifest, and the ViewBinding class names stay
  matching their layouts).
- Change nothing else in the code.

## Rules — very important
1. **The test guide is the only source of truth for code and API.** The v2.0.0 guide is for
   *format only*. It describes a DIFFERENT SDK (taal-core / taal-ui-kit) whose facts are wrong
   for stemz. **Do NOT carry over any of these from the v2.0.0 guide:**
   - the filters HEART, LUNGS, BOWEL, PREGNANCY, FULL_BODY;
   - minSdk 24; `setPlayback()`; a default recording time of 30 s; `recordingTimeSeconds`;
   - `preFilter` as a String;
   - `WavCropper`; the "UI-Kit Styling" `suk_` colour overrides;
   - "Music/Taal Saved Audios"; `.taaluikit.fileprovider`;
   - manifest `<activity>` declarations with `tools:replace`; `USB_PERMISSION`;
   - `DeviceDoesNotSupportOTGConnection`, `InvalidTaalConnectedException`;
   - the Migration section.
2. Do not invent any class, method, parameter, default value or behaviour. If something you
   want to write is not in the test guide or the Facts Sheet, leave it out or write
   **[TO CONFIRM: …]** and list it at the end of your reply. Don't guess.
3. Copy code **verbatim** from the test guide, applying only the renames above. Don't
   "improve" or shorten it.
4. Leave out test-only material:
   - the "ground rules" about not decompiling;
   - the tester checklists;
   - "what to send back";
   - "first test run" wording (keep the FAQ answers themselves).
5. Tone: professional, client-facing, short sentences, easy for any Android developer.

## Step 4 — Output: 3 files with identical content
- `TAAL_Stemz_SDK_Integration_Guide_v1.0.0.md`
- `TAAL_Stemz_SDK_Integration_Guide_v1.0.0.docx`: real Word headings (so the TOC works),
  styled tables, monospace shaded code blocks, header/footer with page numbers, and the cover
  page.
- `TAAL_Stemz_SDK_Integration_Guide_v1.0.0.pdf`: same look as the v2.0.0 PDF. Code must not be
  cut off at the page edge; wrap long lines.

Then give me:
- the list of every **[TO CONFIRM]** item;
- a check that every code file from the test guide appears in the Appendix.

---

## Facts Sheet (verified against the SDK source — use these exact values)

**Files / packages**
- `taal-stemz-core.aar`, package `com.musediagnostics.taal.stemz`:
  - sub-packages `.core` (RecorderState), `.dsp`, `.graph`, `.util`, `.utils`, `.segmentation`;
  - the analysis result type is `com.purnacardio.signal.pcg.SegmentationResult`.
- `taal-stemz-ui-kit.aar`, package `com.musediagnostics.taal.stemz.uikit`. It needs
  taal-stemz-core.
- AAR files carry no dependency list. The app must add every Maven dependency listed in the
  test guide itself, plus the JitPack repository for MPAndroidChart.

**Specifications**
- Min SDK: API 26 (Android 8.0). Target/compile SDK: 34. Language: Kotlin.
- Tested toolchain: AGP 8.8.1, Kotlin 1.9.20, Gradle 8.10.2, JDK 17 or 21 (not 22+), Java 17
  bytecode.
- CPU (ABI): arm64-v8a, armeabi-v7a.
- Interface: USB (OTG). Audio: WAV, 16-bit PCM, mono, 44,100 Hz.
- Pre-amp: 0–30 dB. Auto-stop: 1–300 s, default 15 s. Custom filter: 1–24,000 Hz.
- Filters:
  - `PreFilter.LITE` = 20–250 Hz (default);
  - `PreFilter.HARD` = 20–200 Hz;
  - Custom via `setCustomBandpass(low, high)`.
- Heart-sound analysis needs ONNX Runtime `com.microsoft.onnxruntime:onnxruntime-android:1.29.0`.
- Both release AARs are obfuscated and include their own consumer R8 rules. The app's
  `isMinifyEnabled = true` works with no extra rules.

**TaalRecorder** (`com.musediagnostics.taal.stemz.TaalRecorder`)
- **Constants:** `DEFAULT_RECORDING_TIME_SECONDS = 15`, `MAX_RECORDING_TIME_SECONDS = 300`.
- **States** (`com.musediagnostics.taal.stemz.core.RecorderState`): INITIAL, RECORDING,
  STOPPED.
- **Methods:**
  - `setRawAudioFilePath(path)`: required; must end in .wav, else IllegalArgumentException.
  - `setFilteredAudioFilePath(path)`: recommended, written in real time; must end in .wav.
  - `setRecordingTime(seconds)`: auto-stop, clamped 1–300, default 15.
  - `setPreFilter(PreFilter.LITE | PreFilter.HARD)`.
  - `setCustomBandpass(lowCut: Double, highCut: Double)`: lowCut clamped ≥ 1, highCut clamped
    ≤ 24,000. If highCut ≤ lowCut the call is silently ignored. Last call of setPreFilter /
    setCustomBandpass wins.
  - `setPreAmplification(db: Int)`: 0–30, clamped; allowed during recording.
  - `start()`: throws TaalDisconnectedException if no TAAL is connected. Throws
    IllegalStateException if already recording or no raw path was set.
  - `stop()`: finalizes both files; no-op if not recording.
  - `reset()`: back to INITIAL, clears paths, restores LITE / 15 s / 0 dB.
  - `getState()`.
  - Every setup method except `setPreAmplification` throws IllegalStateException while
    recording.
- **Properties:** `onInfoListener`, `onLiveStreamListener`.
- **OnInfoListener callbacks:**
  - `onStateChange(state)`;
  - `onProgressUpdate(sampleRate: Int, bufferSize: Int, timeStamp: Double, data: FloatArray)`:
    filtered + pre-amplified samples −1..1, on the SDK's audio thread, so switch to the main
    thread for UI;
  - optional (default empty): `onRawProgressUpdate(data)`, `onDeviceDisconnected()`,
    `onSilentRecordingDetected(isFirstSinceConnect: Boolean)`.
- **OnLiveStreamListener:** `onNewStream(stream: ByteArray)` delivers 16-bit PCM of the filtered
  audio.
- Manual stop, auto-stop and unplug all end in STOPPED. The test guide's code waits ~300 ms after
  STOPPED before reading the files.
- **No built-in live monitor:** play the `onProgressUpdate` samples through your own AudioTrack
  with a blocking write.

**TaalPlayer** (`com.musediagnostics.taal.stemz.TaalPlayer`)
- `setDataSource(path)`: throws `InvalidFileNameException` if the path is not .wav or the file is
  missing.
- `setPreFilter(PreFilter)`: raw files only, never on `_filtered.wav`.
- `setCustomBandpass(low, high)`, `setPreAmplification(db: Float)` (0–30), `setLooping(Boolean)`.
- `prepare()`, `start()`, `stop()`, `release()` (always call it), `reset()`.
- Callbacks: `onPlaybackProgress: ((Double, FloatArray) -> Unit)?` (elapsed seconds, samples) and
  `onPlaybackComplete: (() -> Unit)?`.

**Connection** (`com.musediagnostics.taal.stemz.utils`)
- `SurrUtils.isTaalDeviceConnected(context)` returns `SurrUtils.ConnectionStatus`: CONNECTED,
  NOT_CONNECTED, DEVICE_DOES_NOT_SUPPORT_OTG or INVALID_TAAL_CONNECTED.
- `SurrUtils.readSampleRate(filePath): Int`, `SurrUtils.getFloatBuffer(filePath): List<Float>`.
- `TaalConnectionBroadcastReceiver(listener)` with `onTaalConnect()` / `onTaalDisconnect()`,
  `register(context)` / `unregister(context)`. It only reports plug/unplug events that happen
  after registration, so also check SurrUtils on launch.

**Exceptions** (only these exist)
- `TaalDisconnectedException`: start() with no TAAL connected.
- `TaalNotAvailableForUseException`: the TAAL device is in use by another app.
- `InvalidFileNameException`: TaalPlayer.setDataSource with a non-.wav path or missing file.
- `IllegalArgumentException`: a file path not ending in .wav.
- `IllegalStateException`: setup methods called while recording; start() while recording or
  without a raw path.

**Graph and DSP** (core)
- `graph.PcgTimeScale`:
  - 1 large box = 1 s; 5 small boxes per large box (0.2 s each); `DEFAULT_VISIBLE_SECONDS = 4`;
  - `fromPlotWidth(widthPx, visibleSeconds)`, `secondsToPx`, `pxToSeconds`, `smallSquarePx`,
    `largeSquarePx`, `firstTickIndexVisible`, `tickPositionPx`, `tickTimeSeconds`,
    `isMajorTick`.
- `graph.PcgAmplitudeScale(sampleRate)`:
  - Y axis sized so typical heart-sound peaks fill ~60% of half-height;
  - live use: `addSamples`, `smoothedFullScale`, `reset`, `DEFAULT_INITIAL_FULL_SCALE`;
  - whole file: `PcgAmplitudeScale.computeFullScaleForFile(samples, sampleRate)`.
- `dsp.PcgLiveDisplayFilter(sampleRate).process(data)`: live display cleaning.
- `dsp.PcgDisplayFilter.processOffline(samples, sampleRate)`: "Clean Graph", display only; the
  files and the audio never change.
- `util.PcgWavDecoder.decode(bytes)` returns `DecodedWav?` (samples, sampleRate, durationSecs).
- `dsp.HeartBpmCalculator`: `addSamples(data)` returns true when it is time to compute;
  `computeBpm(): Int`; `reset()`.

**Heart-sound analysis** (`com.musediagnostics.taal.stemz.segmentation`)
- `TaalCardiacSegmentation(context)` is Closeable, so use `.use { }`.
- `suspend fun segmentRawWav(rawWavFile: File)` returns a `SegmentationOutcome`. Always pass the
  RAW wav. The outcomes are:
  - `Ok(result)`;
  - `TooWeak(result)`: low confidence, but a result is still present;
  - `NoHeartSounds`;
  - `Unavailable`.
- `SegmentationResult` fields:
  - `s1PeakSamples2k`, `s2PeakSamples2k`, `s1OnsetSamples2k`, `s2OnsetSamples2k`: sample
    indices at 2000 Hz, so seconds = index / 2000;
  - `numCycles`, `durationSec`, `confidencePerCycle`.
- Extensions: `heartRateBpm: Double?`, `systolicIntervalsMs: List<Double>`,
  `beatTimesSec: List<Double>`, `stateAt(tSeconds)`.

**UI kit** (`com.musediagnostics.taal.stemz.uikit`)
- `TaalRecorderActivity.getIntent(context, preFilter = PreFilter.LITE, preAmplification = 10,
  autoStopSeconds = 15, publicFolderName = "Stemz Recordings", heartSoundAnalysis = true)`:
  - preAmplification is clamped 0–30 and autoStopSeconds 1–300;
  - Custom is chosen in-screen only.
- Activity result:
  - RESULT_OK + `TaalRecorderActivity.RESULT_FILE_PATH`: the absolute path of the last saved
    `_filtered.wav`, if at least one recording was saved;
  - otherwise RESULT_CANCELED.
- Flow: Recorder → Review (Clean Graph, playback, Save/Discard) → name & save → Saved Recordings
  (Play / Share / Delete) → saved review → Analyze Heart Sounds (report + full-screen
  segmentation chart).
- `TaalPlayerActivity.getIntent(context, filePath, heartSoundAnalysis = true)`: filePath is a
  `_filtered.wav`; its `_raw.wav` must sit next to it for the analysis.
- `TaalSavedRecordingsActivity.getIntent(context, heartSoundAnalysis = true)`.
- `TaalStemzUiKit`:
  - `VERSION = "1.0.0"`;
  - `fileProviderAuthority(context)` = `"${packageName}.taalstemz.fileprovider"`;
  - `suspend exportGraphPdf(context, wavFile, outputPdf): Boolean`.
- `segmentation.PcgSegmentationView`: a public chart View with `setRecording(audio: FloatArray,
  sampleRate: Int, result: SegmentationResult?)` and `setWindowSeconds(start, end)`.
- Merged in automatically, so the app declares nothing:
  - the three activities (portrait, their own theme);
  - RECORD_AUDIO, WRITE_EXTERNAL_STORAGE (maxSdkVersion 28), and the USB-host feature;
  - the FileProvider.
- Saved files:
  - app storage: `filesDir/saved/{FILTER}_{name}_filtered.wav` + `_raw.wav`;
  - also copied to `Music/<publicFolderName>/`. Android 10+ needs no permission; Android 8–9
    asks for storage permission at runtime.
- Share sends two files: `<name>.wav` + `<name>.pdf` (the whole recording in 5-second rows on
  the grid).
- UI resources use the `tsuk_` prefix, so they never clash with app resources.

**Folder structure to show**
```
TAAL Stemz SDK 1.0.0
├── Library
│   ├── taal-stemz-core.aar
│   └── taal-stemz-ui-kit.aar
└── Documents
    └── TAAL_Stemz_SDK_Integration_Guide_v1.0.0.pdf
```
