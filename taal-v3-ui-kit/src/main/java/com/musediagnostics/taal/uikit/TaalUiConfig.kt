package com.musediagnostics.taal.uikit

import android.app.Activity
import android.content.Intent

/**
 * The cleaned-up [TaalUiOptions] every screen reads from its host activity's intent ([from]),
 * so options set once at launch apply to the whole flow.
 *
 * The first three extras use the March 21, 2026 names and values ("preFilter",
 * "preAmplification", "recordingTimeSeconds"), so an intent built the old way still works.
 */
internal data class TaalUiConfig(
    val preFilter: String,
    val preAmplificationDb: Int,
    val recordingTimeSeconds: Int,
    val publicFolderName: String,
    val heartSoundAnalysisEnabled: Boolean,
    val listenButtonEnabled: Boolean,
    val cleanGraphEnabled: Boolean,
    val shareWithGraphEnabled: Boolean,
    val filters: List<String>
) {
    companion object {
        // March 21 extras (values must never change).
        const val EXTRA_PRE_FILTER = "preFilter"
        const val EXTRA_PRE_AMPLIFICATION = "preAmplification"
        const val EXTRA_RECORDING_TIME_SECONDS = "recordingTimeSeconds"
        // v3 extras.
        private const val P = "com.musediagnostics.taal.uikit."
        const val EXTRA_PUBLIC_FOLDER_NAME = P + "PUBLIC_FOLDER_NAME"
        const val EXTRA_HEART_SOUND_ANALYSIS = P + "HEART_SOUND_ANALYSIS"
        const val EXTRA_LISTEN_BUTTON = P + "LISTEN_BUTTON"
        const val EXTRA_CLEAN_GRAPH = P + "CLEAN_GRAPH"
        const val EXTRA_SHARE_WITH_GRAPH = P + "SHARE_WITH_GRAPH"
        const val EXTRA_FILTERS = P + "FILTERS"

        val DEFAULT = fromOptions(TaalUiOptions())

        fun fromOptions(o: TaalUiOptions): TaalUiConfig {
            val filters = o.filters.map { it.uppercase() }.filter { it in TaalUiOptions.ALL_FILTERS }.distinct()
                .ifEmpty { TaalUiOptions.ALL_FILTERS }
            val pre = o.preFilter.uppercase().takeIf { it in TaalUiOptions.ALL_FILTERS } ?: "HEART"
            return TaalUiConfig(
                preFilter = if (pre in filters) pre else filters.first(),
                preAmplificationDb = o.preAmplification.coerceIn(0, 30),
                recordingTimeSeconds = o.recordingTimeSeconds.coerceIn(1, 300),
                publicFolderName = o.publicFolderName.takeIf { it.isNotBlank() }
                    ?: TaalUiOptions.DEFAULT_PUBLIC_FOLDER_NAME,
                heartSoundAnalysisEnabled = o.heartSoundAnalysis,
                listenButtonEnabled = o.listenButton,
                cleanGraphEnabled = o.cleanGraph,
                shareWithGraphEnabled = o.shareWithGraph,
                filters = filters
            )
        }

        fun putInto(intent: Intent, o: TaalUiOptions): Intent = intent.apply {
            putExtra(EXTRA_PRE_FILTER, o.preFilter)
            putExtra(EXTRA_PRE_AMPLIFICATION, o.preAmplification)
            putExtra(EXTRA_RECORDING_TIME_SECONDS, o.recordingTimeSeconds)
            putExtra(EXTRA_PUBLIC_FOLDER_NAME, o.publicFolderName)
            putExtra(EXTRA_HEART_SOUND_ANALYSIS, o.heartSoundAnalysis)
            putExtra(EXTRA_LISTEN_BUTTON, o.listenButton)
            putExtra(EXTRA_CLEAN_GRAPH, o.cleanGraph)
            putExtra(EXTRA_SHARE_WITH_GRAPH, o.shareWithGraph)
            putStringArrayListExtra(EXTRA_FILTERS, ArrayList(o.filters))
        }

        fun from(activity: Activity?): TaalUiConfig {
            val i = activity?.intent ?: return DEFAULT
            val d = TaalUiOptions()
            return fromOptions(
                TaalUiOptions(
                    preFilter = i.getStringExtra(EXTRA_PRE_FILTER) ?: d.preFilter,
                    preAmplification = i.getIntExtra(EXTRA_PRE_AMPLIFICATION, d.preAmplification),
                    recordingTimeSeconds = i.getIntExtra(EXTRA_RECORDING_TIME_SECONDS, d.recordingTimeSeconds),
                    publicFolderName = i.getStringExtra(EXTRA_PUBLIC_FOLDER_NAME) ?: d.publicFolderName,
                    heartSoundAnalysis = i.getBooleanExtra(EXTRA_HEART_SOUND_ANALYSIS, d.heartSoundAnalysis),
                    listenButton = i.getBooleanExtra(EXTRA_LISTEN_BUTTON, d.listenButton),
                    cleanGraph = i.getBooleanExtra(EXTRA_CLEAN_GRAPH, d.cleanGraph),
                    shareWithGraph = i.getBooleanExtra(EXTRA_SHARE_WITH_GRAPH, d.shareWithGraph),
                    filters = i.getStringArrayListExtra(EXTRA_FILTERS) ?: d.filters
                )
            )
        }
    }
}
