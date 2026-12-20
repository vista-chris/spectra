package com.spectra.audio

import com.spectra.model.EnginePhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeneratorTelemetryParserTest {
    private fun buffer(
        state: Int = 2,
        sampleRate: Int = 48000,
        channels: Int = 2,
        frames: Double = 24000.0,
        peakDb: Double = -17.0,
        rmsDb: Double = -20.0,
        errorCode: Int = 0,
        signalActive: Int = 1,
        deviceId: Int = 42,
    ) = doubleArrayOf(
        99.0, state.toDouble(), sampleRate.toDouble(), channels.toDouble(),
        240.0, 240.0, frames, 500.0, 0.0, errorCode.toDouble(), 0.0, 1.0,
        deviceId.toDouble(), signalActive.toDouble(), 3.0, peakDb, rmsDb, 0.0,
    )

    @Test
    fun `numeric native states map to explicit engine phases`() {
        assertEquals(EnginePhase.IDLE, parseGeneratorTelemetry(buffer(state = 0))!!.phase)
        assertEquals(EnginePhase.STARTING, parseGeneratorTelemetry(buffer(state = 1))!!.phase)
        assertEquals(EnginePhase.RUNNING, parseGeneratorTelemetry(buffer(state = 2))!!.phase)
        assertEquals(EnginePhase.ERROR, parseGeneratorTelemetry(buffer(state = 3))!!.phase)
        assertEquals(EnginePhase.UNAVAILABLE, parseGeneratorTelemetry(buffer(state = 4))!!.phase)
        assertNull(parseGeneratorTelemetry(buffer(state = 77)))
        assertNull(parseGeneratorTelemetry(DoubleArray(17)))
    }

    @Test
    fun `running telemetry decoding covers actual stream facts and measured levels`() {
        val status = parseGeneratorTelemetry(buffer())!!
        assertTrue(status.isRunning)
        assertTrue(status.isActive)
        assertEquals(48000, status.sampleRateHz)
        assertEquals(2, status.channelCount)
        assertEquals(240, status.framesPerBurst)
        assertEquals(240, status.callbackFrames)
        assertEquals(24000L, status.framesRendered)
        assertEquals(500L, status.elapsedMillis)
        assertEquals(42, status.deviceId)
        assertTrue(status.exclusive)
        assertEquals(-17.0f, status.peakDbFs!!, 1e-4f)
        assertEquals(-20.0f, status.rmsDbFs!!, 1e-4f)
        assertEquals(3L, status.clippedSamples)
        assertTrue(status.signalActive)
        assertNull(status.errorCode)
    }

    @Test
    fun `floor readings are omitted and error telemetry stays explicit`() {
        val floor = parseGeneratorTelemetry(
            buffer(
                state = 0,
                sampleRate = 0,
                channels = 0,
                frames = 0.0,
                peakDb = -120.0,
                rmsDb = -120.0,
                signalActive = 0,
                deviceId = 0,
            ),
        )!!
        assertNull(floor.sampleRateHz)
        assertNull(floor.peakDbFs)
        assertNull(floor.rmsDbFs)
        assertNull(floor.deviceId)
        assertFalse(floor.signalActive)
        assertFalse(floor.isRunning)
        val error = parseGeneratorTelemetry(buffer(state = 3, errorCode = 7))!!
        assertEquals(7, error.errorCode)
        assertEquals(EnginePhase.ERROR, error.phase)
    }
}
