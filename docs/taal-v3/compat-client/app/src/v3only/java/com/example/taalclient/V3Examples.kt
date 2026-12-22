package com.example.taalclient

import android.content.Context
import android.content.Intent
import com.musediagnostics.taal.BuildConfig as TaalCoreBuildConfig
import com.musediagnostics.taal.uikit.TaalPlayerActivity
import com.musediagnostics.taal.uikit.TaalRecorderActivity
import com.musediagnostics.taal.uikit.TaalSavedRecordingsActivity
import com.musediagnostics.taal.uikit.TaalUiKit
import com.musediagnostics.taal.uikit.TaalUiOptions
import java.io.File

/** The v3-only examples from the TAAL v3 integration guide (compiled against the v3 AARs only). */
object V3Examples {
    fun recorderWithOptions(context: Context): Intent =
        TaalRecorderActivity.getIntent(
            context,
            TaalUiOptions(
                preFilter = "LUNGS",
                preAmplification = 10,
                recordingTimeSeconds = 60,
                publicFolderName = "My Clinic Recordings",
                heartSoundAnalysis = true,
                listenButton = false,
                cleanGraph = true,
                shareWithGraph = false,
                filters = listOf("HEART", "LUNGS")
            )
        )

    fun player(context: Context, path: String): Intent =
        TaalPlayerActivity.getIntent(context, path, TaalUiOptions(heartSoundAnalysis = false))

    fun savedList(context: Context): Intent = TaalSavedRecordingsActivity.getIntent(context)

    suspend fun exportPng(context: Context, wav: File, png: File): Boolean =
        TaalUiKit.exportGraphPng(context, wav, png)

    fun versions(): String = TaalUiKit.VERSION + "/" + TaalCoreBuildConfig.SDK_VERSION
}
