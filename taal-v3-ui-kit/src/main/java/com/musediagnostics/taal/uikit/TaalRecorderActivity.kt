package com.musediagnostics.taal.uikit

import android.app.Activity
import android.content.Context
import android.content.Intent

/**
 * Pre-built TAAL v3 recording flow: Recorder (live PcgScale graph, filters, pre-amp, BPM,
 * listen-before-recording) → Review (Clean Graph, playback, Save/Discard) → name & save →
 * Saved Recordings (play / share / delete) → Review → Analyze Heart Sounds.
 *
 * Same entry point and result as the March 21, 2026 SDK:
 * ```kotlin
 * private val recorderLauncher = registerForActivityResult(
 *     ActivityResultContracts.StartActivityForResult()
 * ) { result ->
 *     if (result.resultCode == RESULT_OK) {
 *         val filePath = result.data?.getStringExtra(TaalRecorderActivity.RESULT_FILE_PATH)
 *     }
 * }
 * recorderLauncher.launch(TaalRecorderActivity.getIntent(context = this, preFilter = "HEART"))
 * // v3: change anything with options (every feature is ON by default)
 * recorderLauncher.launch(TaalRecorderActivity.getIntent(this, TaalUiOptions(listenButton = false)))
 * ```
 *
 * Result: RESULT_OK with [RESULT_FILE_PATH] (absolute path of the last saved `_filtered.wav`)
 * if a recording was saved, otherwise RESULT_CANCELED.
 */
class TaalRecorderActivity : TaalHostActivity() {

    companion object {
        // Same names AND values as the March 21, 2026 SDK.
        const val EXTRA_PRE_FILTER = TaalUiConfig.EXTRA_PRE_FILTER
        const val EXTRA_PRE_AMPLIFICATION = TaalUiConfig.EXTRA_PRE_AMPLIFICATION
        const val EXTRA_RECORDING_TIME_SECONDS = TaalUiConfig.EXTRA_RECORDING_TIME_SECONDS
        const val RESULT_FILE_PATH = "filePath"

        /**
         * March 21, 2026 signature, unchanged (same defaults: HEART, 5 dB, 300 s).
         *
         * @param preFilter "HEART", "LUNGS", "BOWEL", "PREGNANCY", "FULL_BODY" (v3 also "CUSTOM").
         * @param preAmplification pre-amp in dB, 0 to 30.
         * @param recordingTimeSeconds recording stops by itself after this many seconds, 1 to 300.
         */
        fun getIntent(
            context: Context,
            preFilter: String = "HEART",
            preAmplification: Int = 5,
            recordingTimeSeconds: Int = 300
        ): Intent = getIntent(
            context,
            TaalUiOptions(
                preFilter = preFilter,
                preAmplification = preAmplification,
                recordingTimeSeconds = recordingTimeSeconds
            )
        )

        /** v3: open the recorder with any [TaalUiOptions] (every feature ON by default). */
        @JvmStatic
        fun getIntent(context: Context, options: TaalUiOptions): Intent =
            TaalUiConfig.putInto(Intent(context, TaalRecorderActivity::class.java), options)
    }

    override val startDestinationId: Int get() = R.id.pcgScaleRecordingFragment

    /**
     * March 21 API, kept. Sets RESULT_OK + [RESULT_FILE_PATH] without finishing, so the user can
     * keep browsing; the result is delivered when the activity closes.
     */
    fun storeResult(filePath: String) {
        setResult(Activity.RESULT_OK, Intent().putExtra(RESULT_FILE_PATH, filePath))
    }

    /** March 21 API, kept. Sets RESULT_OK + [RESULT_FILE_PATH] and closes the recorder. */
    fun finishWithResult(filePath: String) {
        storeResult(filePath)
        finish()
    }

    /** March 21 API, kept. Sets RESULT_CANCELED and closes the recorder. */
    fun discardAndFinish() {
        setResult(Activity.RESULT_CANCELED)
        finish()
    }
}
