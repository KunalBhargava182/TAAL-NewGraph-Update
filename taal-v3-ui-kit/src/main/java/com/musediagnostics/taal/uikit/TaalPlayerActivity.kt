package com.musediagnostics.taal.uikit

import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.musediagnostics.taal.uikit.share.RecordingDisplayName
import java.io.File

/**
 * Opens one saved recording on the review screen: whole recording on the PcgScale grid, Clean
 * Graph, playback, and "Analyze Heart Sounds" (Heart and Custom recordings).
 *
 * Same entry point as the March 21, 2026 SDK:
 * ```kotlin
 * startActivity(TaalPlayerActivity.getIntent(context = this, filePath = savedFilteredWavPath))
 * ```
 * Pass a `_filtered.wav` (e.g. [TaalRecorderActivity.RESULT_FILE_PATH]). Heart-sound analysis
 * needs its `_raw.wav` companion next to it (the UI kit always saves both).
 */
class TaalPlayerActivity : TaalHostActivity() {

    companion object {
        // Same name AND value as the March 21, 2026 SDK.
        const val EXTRA_FILE_PATH = "filePath"

        /** March 21, 2026 signature, unchanged. */
        fun getIntent(context: Context, filePath: String): Intent =
            getIntent(context, filePath, TaalUiOptions())

        /** v3: open a recording with any [TaalUiOptions]. */
        @JvmStatic
        fun getIntent(context: Context, filePath: String, options: TaalUiOptions): Intent {
            require(filePath.isNotBlank()) { "filePath must not be blank" }
            return TaalUiConfig.putInto(Intent(context, TaalPlayerActivity::class.java), options)
                .putExtra(EXTRA_FILE_PATH, filePath)
        }
    }

    override val startDestinationId: Int get() = R.id.pcgScaleReviewFragment

    override fun startDestinationArgs(): Bundle {
        val filePath = intent.getStringExtra(EXTRA_FILE_PATH).orEmpty()
        return Bundle().apply {
            putString("filePath", filePath)
            putString("filterName", RecordingDisplayName.extractFilterName(File(filePath).nameWithoutExtension))
        }
    }
}
