package com.musediagnostics.taal.uikit.share

/**
 * v3 saves recordings as "{FILTER}_{userInput}_filtered.wav" / "_raw.wav", FILTER being HEART,
 * LUNGS, BOWEL, PREGNANCY, FULL_BODY or CUSTOM. Recordings saved by the March 21, 2026 SDK have
 * NO prefix ("{userInput}_filtered.wav"); they are treated as HEART (decision 2026-12-22).
 * Single source of this logic for every UI-kit screen (saved list, review title, share names,
 * Clean Graph settings, Analyze gate).
 */
internal object RecordingDisplayName {
    /** Longer names first, so no entry can shadow another. */
    val KNOWN_FILTERS = listOf("FULL_BODY", "PREGNANCY", "CUSTOM", "LUNGS", "BOWEL", "HEART")
    const val DEFAULT_FILTER = "HEART"

    /** The filter prefix actually present in the name, or null (e.g. a March 21 recording). */
    fun prefixOf(fileNameWithoutExtension: String): String? =
        KNOWN_FILTERS.firstOrNull { fileNameWithoutExtension.startsWith("${it}_") }

    fun extractFilterName(fileNameWithoutExtension: String): String =
        prefixOf(fileNameWithoutExtension) ?: DEFAULT_FILTER

    /** "{FILTER}_{userInput}_filtered" (or "{userInput}_filtered") -> "{userInput}". */
    fun displayName(fileNameWithoutExtension: String): String {
        val prefix = prefixOf(fileNameWithoutExtension)
        val noPrefix = if (prefix != null) fileNameWithoutExtension.removePrefix("${prefix}_") else fileNameWithoutExtension
        return noPrefix.removeSuffix("_filtered")
    }
}
