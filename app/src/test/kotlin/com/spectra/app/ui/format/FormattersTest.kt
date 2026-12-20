package com.spectra.app.ui.format

import org.junit.Assert.assertEquals
import org.junit.Test

class FormattersTest {
    @Test
    fun `missing dBFS reading is an em dash`() {
        assertEquals("—", formatDbFs(null))
        assertEquals("—", formatDbFs(Float.NaN))
    }

    @Test
    fun `dBFS readings use typographic minus and explicit positive sign`() {
        assertEquals("−38.4", formatDbFs(-38.42f))
        assertEquals("+1.2", formatDbFs(1.24f))
        assertEquals("0.0", formatDbFs(0f))
    }

    @Test
    fun `floor is rendered as infinity rather than a fake finite reading`() {
        assertEquals("−∞", formatDbFs(-120f))
        assertEquals("−∞", formatDbFs(-119.5f))
        assertEquals("−119.4", formatDbFs(-119.44f))
    }

    @Test
    fun `sample rate uses kHz with one decimal`() {
        assertEquals("48.0 kHz", formatSampleRateHz(48_000))
        assertEquals("44.1 kHz", formatSampleRateHz(44_100))
        assertEquals("—", formatSampleRateHz(null))
        assertEquals("—", formatSampleRateHz(0))
    }

    @Test
    fun `rate lists are deduplicated sorted and compact`() {
        assertEquals("48 kHz", formatSampleRates(listOf(48_000, 48_000)))
        assertEquals("44.1 / 48 / 96 kHz", formatSampleRates(listOf(96_000, 44_100, 48_000)))
        assertEquals("Not reported", formatSampleRates(emptyList()))
        assertEquals("Not reported", formatSampleRates(listOf(0, -1)))
    }

    @Test
    fun `channel count formats for single and multi-channel capabilities`() {
        assertEquals("1 ch", formatChannelCounts(listOf(1)))
        assertEquals("1 / 2 ch", formatChannelCounts(listOf(2, 1, 2)))
        assertEquals("Not reported", formatChannelCounts(emptyList()))
    }

    @Test
    fun `large frame counts are grouped`() {
        assertEquals("1,234,560", formatCount(1_234_560))
        assertEquals("0", formatCount(0))
    }
}
