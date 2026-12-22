package com.musediagnostics.taal

import com.musediagnostics.taal.core.RecorderState
import com.musediagnostics.taal.dsp.AudioFilterEngine
import com.musediagnostics.taal.dsp.PcgDisplayFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Locks the parts of the March 21, 2026 public API that v3 must keep unchanged
 * (docs/taal-v3/TAAL_V3_SDK_COMPATIBILITY.md), plus the v3 Clean Graph rules.
 */
class V3CompatibilityTest {

    @Test
    fun `PreFilter keeps the March values in the same order`() {
        assertEquals(
            listOf("HEART", "LUNGS", "BOWEL", "PREGNANCY", "FULL_BODY"),
            PreFilter.values().map { it.name }
        )
    }

    @Test
    fun `PreFilter maps to the same DSP presets and Hz ranges`() {
        val expected = mapOf(
            PreFilter.HEART to (20.0 to 250.0),
            PreFilter.LUNGS to (100.0 to 600.0),
            PreFilter.BOWEL to (100.0 to 600.0),
            PreFilter.PREGNANCY to (20.0 to 250.0),
            PreFilter.FULL_BODY to (20.0 to 600.0),
        )
        for ((filter, range) in expected) {
            val dsp = filter.toDspFilter()
            assertEquals(filter.name, dsp.name)
            assertEquals(range.first, dsp.lowCut, 0.0)
            assertEquals(range.second, dsp.highCut, 0.0)
        }
    }

    @Test
    fun `RecorderState and PresetFilter keep the March values`() {
        assertEquals(listOf("INITIAL", "RECORDING", "STOPPED"), RecorderState.values().map { it.name })
        assertEquals(
            listOf("HEART", "LUNGS", "BOWEL", "PREGNANCY", "FULL_BODY", "NONE"),
            AudioFilterEngine.PresetFilter.values().map { it.name }
        )
    }

    @Test
    fun `exceptions keep the March messages`() {
        assertEquals("TAAL device not connected", TaalDisconnectedException().message)
        assertEquals("TAAL device is in use by another application", TaalNotAvailableForUseException().message)
        assertEquals("Invalid file name - only .wav files supported", InvalidFileNameException().message)
    }

    @Test
    fun `GraphicEQState keeps its 5 bands and defaults`() {
        val eq = AudioFilterEngine.GraphicEQState()
        assertEquals(0f, eq.band20Hz + eq.band50Hz + eq.band100Hz + eq.band200Hz + eq.band600Hz, 0f)
        val custom = AudioFilterEngine.GraphicEQState(1f, 2f, 3f, 4f, 5f)
        assertEquals(5f, custom.band600Hz, 0f)
    }

    @Test
    fun `Clean Graph keeps today's settings for heart-family filters`() {
        for (name in listOf("HEART", "PREGNANCY", "CUSTOM", null, "anything")) {
            assertSame(PcgDisplayFilter.Params.DEFAULT, PcgDisplayFilter.Params.forFilter(name))
            assertSame(PcgDisplayFilter.Params.LIVE, PcgDisplayFilter.Params.liveForFilter(name))
        }
    }

    @Test
    fun `Clean Graph uses its own band for lungs, bowel and full body`() {
        val expected = mapOf("LUNGS" to 100f, "BOWEL" to 50f, "FULL_BODY" to 20f)
        for ((name, low) in expected) {
            for (p in listOf(PcgDisplayFilter.Params.forFilter(name), PcgDisplayFilter.Params.liveForFilter(name))) {
                assertEquals(low, p.highPassHz, 0f)
                assertEquals(1000f, p.lowPassHz, 0f)
                assertTrue(p.notchHz.isEmpty())
                assertTrue(p.removeClicks)
                assertNull(p.spectralGate)
            }
        }
    }

    @Test
    fun `SDK version is 3_0_0`() {
        assertEquals("3.0.0", BuildConfig.SDK_VERSION)
    }
}
