package com.musediagnostics.taal.uikit.share

import org.junit.Assert.assertEquals
import org.junit.Test

/** Saved-file naming: "{FILTER}_{userInput}_filtered" in v3, "{userInput}_filtered" in March 21. */
class RecordingDisplayNameTest {

    @Test
    fun `every v3 filter prefix is recognised and stripped`() {
        for (f in listOf("HEART", "LUNGS", "BOWEL", "PREGNANCY", "FULL_BODY", "CUSTOM")) {
            assertEquals(f, RecordingDisplayName.extractFilterName("${f}_Visit1_filtered"))
            assertEquals("Visit1", RecordingDisplayName.displayName("${f}_Visit1_filtered"))
        }
    }

    @Test
    fun `March 21 recordings without a prefix are treated as HEART and keep their name`() {
        assertEquals("HEART", RecordingDisplayName.extractFilterName("patient1_filtered"))
        assertEquals("patient1", RecordingDisplayName.displayName("patient1_filtered"))
        assertEquals("20260321_101500", RecordingDisplayName.displayName("20260321_101500_filtered"))
    }

    @Test
    fun `FULL_BODY is not mistaken for a shorter prefix`() {
        assertEquals("FULL_BODY", RecordingDisplayName.extractFilterName("FULL_BODY_x_filtered"))
        assertEquals("x", RecordingDisplayName.displayName("FULL_BODY_x_filtered"))
    }

    @Test
    fun `a user-typed name that itself contains underscores survives intact`() {
        assertEquals("John_Doe_Visit_2", RecordingDisplayName.displayName("LUNGS_John_Doe_Visit_2_filtered"))
    }
}
