package com.spectra.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeModeTest {
    @Test
    fun `missing or unknown storage value falls back to dark first default`() {
        assertEquals(ThemeMode.DARK, ThemeMode.fromStorage(null))
        assertEquals(ThemeMode.DARK, ThemeMode.fromStorage(""))
        assertEquals(ThemeMode.DARK, ThemeMode.fromStorage("midnight"))
    }

    @Test
    fun `every persisted value round trips`() {
        ThemeMode.entries.forEach { mode ->
            assertEquals(mode, ThemeMode.fromStorage(mode.storageValue))
        }
    }
}

class AudioRouteSnapshotTest {
    private val speaker = AudioDevice(
        id = 11,
        name = "Built-in microphone",
        kind = AudioDeviceKind.BUILT_IN,
        direction = AudioDirection.INPUT,
        channelCounts = listOf(1),
        sampleRates = listOf(48_000),
    )
    private val usb = AudioDevice(
        id = 42,
        name = "USB interface",
        kind = AudioDeviceKind.USB,
        direction = AudioDirection.INPUT,
        channelCounts = listOf(2),
        sampleRates = listOf(44_100, 48_000, 96_000),
    )
    private val snapshot = AudioRouteSnapshot(inputs = listOf(speaker, usb), outputs = emptyList())

    @Test
    fun `active input resolves by native stream device id`() {
        assertEquals(usb, snapshot.activeInput(42))
        assertEquals(speaker, snapshot.activeInput(11))
    }

    @Test
    fun `unknown or absent id never guesses a device`() {
        assertNull(snapshot.activeInput(null))
        assertNull(snapshot.activeInput(999))
        assertNull(AudioRouteSnapshot().activeInput(11))
    }

    @Test
    fun `device key separates direction for a dual-role endpoint`() {
        val output = usb.copy(direction = AudioDirection.OUTPUT)
        assertTrue(usb.key != output.key)
    }
}

class EngineStatusTest {
    @Test
    fun `active covers starting and running only`() {
        assertTrue(EngineStatus(phase = EnginePhase.RUNNING).isActive)
        assertTrue(EngineStatus(phase = EnginePhase.STARTING).isActive)
        assertFalse(EngineStatus(phase = EnginePhase.IDLE).isActive)
        assertFalse(EngineStatus(phase = EnginePhase.ERROR).isActive)
        assertFalse(EngineStatus(phase = EnginePhase.UNAVAILABLE).isActive)
    }

    @Test
    fun `running is narrower than active`() {
        assertTrue(EngineStatus(phase = EnginePhase.RUNNING).isRunning)
        assertFalse(EngineStatus(phase = EnginePhase.STARTING).isRunning)
    }
}

class RtaSettingsTest {
    @Test
    fun `defaults use the responsive none-averaging preset`() {
        val defaults = RtaSettings.Default
        assertEquals(8192, defaults.fftSize)
        assertEquals(3, defaults.bands.fraction)
        assertEquals(0, defaults.averaging.millis)
        assertEquals(0, defaults.weighting.code)
        assertTrue(defaults.peakHold)
        assertEquals(RtaView.BANDS, defaults.view)
    }

    @Test
    fun `unsupported FFT size normalizes back to the default`() {
        assertEquals(8192, RtaSettings(fftSize = 3000).normalized.fftSize)
        assertEquals(16384, RtaSettings(fftSize = 16384).normalized.fftSize)
        RTA_FFT_SIZES.forEach { assertTrue(it in RTA_FFT_SIZES) }
    }

    @Test
    fun `all band averaging and weighting enums carry native codes`() {
        assertEquals(listOf(1, 3, 6), RtaBandResolution.entries.map { it.fraction })
        assertEquals(listOf(0, 500, 2000), RtaAveraging.entries.map { it.millis })
        assertEquals(listOf(0, 1, 2), RtaWeighting.entries.map { it.code })
        assertEquals(listOf(2048, 4096, 8192, 16384), RTA_FFT_SIZES)
    }
}
