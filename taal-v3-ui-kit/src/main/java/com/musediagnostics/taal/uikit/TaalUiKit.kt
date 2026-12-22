package com.musediagnostics.taal.uikit

import android.content.Context
import com.musediagnostics.taal.dsp.PcgDisplayFilter
import com.musediagnostics.taal.graph.PcgAmplitudeScale
import com.musediagnostics.taal.util.PcgWavDecoder
import com.musediagnostics.taal.uikit.share.GraphShareExporter
import com.musediagnostics.taal.uikit.share.RecordingDisplayName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** New in v3: version info and helpers for clients who build their own screens. */
object TaalUiKit {

    /** Version of taal-ui-kit (and of the matching taal-core). */
    const val VERSION = "3.0.0"

    /**
     * FileProvider authority the UI kit uses for sharing (declared in the UI kit's own manifest,
     * scoped under `saved/` in the app's files dir). Separate from any provider the client
     * app declares, so the two never clash.
     */
    @JvmStatic
    fun fileProviderAuthority(context: Context): String = "${context.packageName}.taaluikit.fileprovider"

    /**
     * Writes a PNG of the whole recording on the PcgScale grid (1 large box = 1 s, 1 small box =
     * 0.2 s, stacked 5-second rows, Clean Graph ON with the recording's filter settings,
     * auto-scaled Y axis): the same picture the Saved Recordings share button attaches.
     * Runs on background dispatchers; call from a coroutine.
     *
     * @return true if the PNG was written.
     */
    @JvmStatic
    suspend fun exportGraphPng(context: Context, wavFile: File, outputPng: File): Boolean =
        export(context, wavFile, outputPng, png = true)

    /** Same graph as [exportGraphPng], as an A4-landscape PDF. */
    @JvmStatic
    suspend fun exportGraphPdf(context: Context, wavFile: File, outputPdf: File): Boolean =
        export(context, wavFile, outputPdf, png = false)

    private suspend fun export(context: Context, wavFile: File, output: File, png: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            val decoded = try {
                PcgWavDecoder.decode(wavFile.readBytes())
            } catch (_: Exception) {
                null
            } ?: return@withContext false

            val filter = RecordingDisplayName.extractFilterName(wavFile.nameWithoutExtension)
            val cleaned = try {
                PcgDisplayFilter.processOffline(
                    decoded.samples, decoded.sampleRate, PcgDisplayFilter.Params.forFilter(filter)
                )
            } catch (_: Exception) {
                decoded.samples
            }
            val fullScale = PcgAmplitudeScale.computeFullScaleForFile(cleaned, decoded.sampleRate)
            val title = RecordingDisplayName.displayName(wavFile.nameWithoutExtension)
            val subtitle = "${decoded.durationSecs.toInt()}s · Clean Graph ON"
            try {
                output.parentFile?.mkdirs()
                output.outputStream().use { out ->
                    val ctx = context.applicationContext
                    if (png) GraphShareExporter.writePng(ctx, cleaned, decoded.sampleRate, fullScale, decoded.durationSecs, title, subtitle, out)
                    else GraphShareExporter.writePdf(ctx, cleaned, decoded.sampleRate, fullScale, decoded.durationSecs, title, subtitle, out)
                }
                true
            } catch (_: Exception) {
                false
            }
        }
}
