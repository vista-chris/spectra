package com.spectra.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InstrumentCatalogTest {
    @Test
    fun `catalog keys are unique and round trip`() {
        val keys = Instrument.entries.map { it.key }
        assertEquals(keys.size, keys.distinct().size)
        Instrument.entries.forEach { instrument ->
            assertEquals(instrument, Instrument.fromKey(instrument.key))
        }
        assertNull(Instrument.fromKey(null))
        assertNull(Instrument.fromKey("unknown"))
    }

    @Test
    fun `measurement lineup is ordered by delivery phase`() {
        val phases = Instrument.measurements.map { it.phase }
        assertEquals(phases.sorted(), phases)
        assertEquals(listOf(2, 3, 5, 6), phases)
    }

    @Test
    fun `generator is a tool and not part of the measurement lineup`() {
        assertFalse(Instrument.GENERATOR.isMeasurement)
        assertFalse(Instrument.measurements.contains(Instrument.GENERATOR))
        assertTrue(Instrument.entries.filter { it.isMeasurement }.all { it != Instrument.GENERATOR })
    }

    @Test
    fun `every later phase points beyond current foundation`() {
        Instrument.entries.forEach { instrument ->
            assertTrue("${instrument.key} should be a later-phase instrument", instrument.phase > 1)
            assertNotNull(Instrument.fromKey(instrument.key))
        }
    }

    @Test
    fun `phase four generator is available and phase five becomes up next`() {
        assertTrue(Instrument.GENERATOR.isAvailable)
        assertFalse(Instrument.GENERATOR.isUpNext)
        assertTrue(Instrument.TRANSFER.isUpNext)
        assertFalse(Instrument.TRANSFER.isAvailable)
        assertTrue(Instrument.RTA.isAvailable)
        assertTrue(Instrument.SPL.isAvailable)
    }
}
