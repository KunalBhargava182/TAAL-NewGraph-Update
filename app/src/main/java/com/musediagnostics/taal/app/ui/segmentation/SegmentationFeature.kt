package com.musediagnostics.taal.app.ui.segmentation

/**
 * One switch for the whole "Analyze Heart Sounds" feature (PlayerFragment's button through the
 * SegmentationReportFragment screen and its chart). Flip [ENABLED] to `false` to hide it entirely
 * without touching or reverting any other file — [com.musediagnostics.taal.app.ui.player.PlayerFragment]
 * checks this before ever showing the button, so everything else behaves exactly as it did before
 * this feature existed.
 */
object SegmentationFeature {
    const val ENABLED = true

    /**
     * TAAL v3 (2026-12-22): the segmentation model is heart-only, so "Analyze Heart Sounds" is
     * offered only for HEART and CUSTOM recordings. For LUNGS, BOWEL, PREGNANCY and FULL_BODY
     * the button stays hidden (no pop-up).
     */
    private val ALLOWED_FILTERS = setOf("HEART", "CUSTOM")

    fun isAllowedForFilter(filterName: String?): Boolean =
        filterName?.uppercase() in ALLOWED_FILTERS
}
