package com.musediagnostics.taal.uikit

/**
 * Everything a client can change about the v3 screens. **Every feature is ON by default**; pass
 * an options object only to change something. Used with the `getIntent(context, options)`
 * overloads of [TaalRecorderActivity], [TaalPlayerActivity] and [TaalSavedRecordingsActivity].
 *
 * Kotlin:
 * ```kotlin
 * TaalRecorderActivity.getIntent(this, TaalUiOptions(preFilter = "LUNGS", listenButton = false))
 * ```
 * Java:
 * ```java
 * TaalUiOptions options = new TaalUiOptions.Builder().preFilter("LUNGS").listenButton(false).build();
 * TaalRecorderActivity.Companion.getIntent(this, options);
 * ```
 *
 * @property preFilter filter selected when the recorder opens: "HEART", "LUNGS", "BOWEL",
 *   "PREGNANCY", "FULL_BODY" or "CUSTOM". Unknown names fall back to "HEART".
 * @property preAmplification pre-amp (dB) when the recorder opens, 0 to 30.
 * @property recordingTimeSeconds a recording stops by itself after this many seconds, 1 to 300.
 * @property publicFolderName saved recordings are also copied to the phone's
 *   `Music/<publicFolderName>/` folder.
 * @property heartSoundAnalysis show "Analyze Heart Sounds" (only ever for Heart and Custom recordings).
 * @property listenButton show the speaker button that plays the live sound before recording.
 * @property cleanGraph clean up the drawn waveform (display only; the sound and files never change).
 * @property shareWithGraph the share button sends the WAV plus a PNG of the graph; false = WAV only.
 * @property filters which filter buttons are shown, in this order. Must contain [preFilter];
 *   empty or unknown entries fall back to all filters.
 */
data class TaalUiOptions @JvmOverloads constructor(
    val preFilter: String = "HEART",
    val preAmplification: Int = DEFAULT_PRE_AMPLIFICATION_DB,
    val recordingTimeSeconds: Int = DEFAULT_RECORDING_TIME_SECONDS,
    val publicFolderName: String = DEFAULT_PUBLIC_FOLDER_NAME,
    val heartSoundAnalysis: Boolean = true,
    val listenButton: Boolean = true,
    val cleanGraph: Boolean = true,
    val shareWithGraph: Boolean = true,
    val filters: List<String> = ALL_FILTERS
) {
    companion object {
        const val DEFAULT_PRE_AMPLIFICATION_DB = 10
        const val DEFAULT_RECORDING_TIME_SECONDS = 300
        const val DEFAULT_PUBLIC_FOLDER_NAME = "Taal Saved Audios"

        /** All filter buttons, in screen order. */
        @JvmField
        val ALL_FILTERS: List<String> = listOf("HEART", "LUNGS", "BOWEL", "PREGNANCY", "FULL_BODY", "CUSTOM")
    }

    /** Java-friendly builder; every setter is optional. */
    class Builder {
        private var o = TaalUiOptions()
        fun preFilter(value: String) = apply { o = o.copy(preFilter = value) }
        fun preAmplification(value: Int) = apply { o = o.copy(preAmplification = value) }
        fun recordingTimeSeconds(value: Int) = apply { o = o.copy(recordingTimeSeconds = value) }
        fun publicFolderName(value: String) = apply { o = o.copy(publicFolderName = value) }
        fun heartSoundAnalysis(value: Boolean) = apply { o = o.copy(heartSoundAnalysis = value) }
        fun listenButton(value: Boolean) = apply { o = o.copy(listenButton = value) }
        fun cleanGraph(value: Boolean) = apply { o = o.copy(cleanGraph = value) }
        fun shareWithGraph(value: Boolean) = apply { o = o.copy(shareWithGraph = value) }
        fun filters(value: List<String>) = apply { o = o.copy(filters = value) }
        fun build(): TaalUiOptions = o
    }
}
