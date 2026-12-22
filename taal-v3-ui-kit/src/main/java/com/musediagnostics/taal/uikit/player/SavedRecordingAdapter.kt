package com.musediagnostics.taal.uikit.player

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.musediagnostics.taal.uikit.R
import com.musediagnostics.taal.uikit.databinding.TukItemSavedRecordingBinding
import com.musediagnostics.taal.uikit.share.RecordingDisplayName
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal class SavedRecordingAdapter(
    private val files: List<File>,
    private val onPlay: (File) -> Unit,
    private val onShare: (File) -> Unit,
    private val onDelete: (File) -> Unit
) : RecyclerView.Adapter<SavedRecordingAdapter.ViewHolder>() {

    inner class ViewHolder(val binding: TukItemSavedRecordingBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = TukItemSavedRecordingBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val file = files[position]
        val b = holder.binding

        // "{FILTER}_{userInput}_filtered.wav" (v3) or "{userInput}_filtered.wav" (March 21).
        val baseName = file.nameWithoutExtension
        val filterName = extractFilter(baseName)
        b.fileName.text = RecordingDisplayName.displayName(baseName)

        val durationSecs = getWavDuration(file)
        val durationStr = String.format("%02d:%02d", durationSecs / 60, durationSecs % 60)

        val dateStr = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
            .format(Date(file.lastModified()))
        b.fileMeta.text = "$durationStr  •  $dateStr"

        val icon = when (filterName) {
            "LUNGS" -> R.drawable.tuk_ic_lungs
            "BOWEL" -> R.drawable.tuk_ic_bowel
            "PREGNANCY" -> R.drawable.tuk_ic_pregnancy
            "FULL_BODY" -> R.drawable.tuk_ic_accessibility
            "CUSTOM" -> R.drawable.tuk_ic_custom_filter
            else -> R.drawable.tuk_ic_heart
        }
        b.filterIcon.setImageResource(icon)

        b.root.setOnClickListener { onPlay(file) }
        b.playButton.setOnClickListener { onPlay(file) }
        b.shareButton.setOnClickListener { onShare(file) }
        b.deleteButton.setOnClickListener { onDelete(file) }
    }

    override fun getItemCount() = files.size

    private fun extractFilter(baseName: String): String = RecordingDisplayName.extractFilterName(baseName)

    private fun getWavDuration(file: File): Int {
        return try {
            val size = file.length()
            if (size < 44) return 0
            val dataSize = size - 44
            val totalSamples = dataSize / 2
            (totalSamples / 44100).toInt()
        } catch (_: Exception) {
            0
        }
    }
}
