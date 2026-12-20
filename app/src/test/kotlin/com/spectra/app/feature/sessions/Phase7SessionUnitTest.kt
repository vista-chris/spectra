package com.spectra.app.feature.sessions

import com.spectra.data.session.TraceCodec
import com.spectra.model.ImpulseTracePayload
import com.spectra.model.SavedImpulseReflection
import com.spectra.model.SavedTrace
import com.spectra.model.SessionDetail
import com.spectra.model.TraceKind
import com.spectra.model.TransferTracePayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase7SessionUnitTest {
    private val transferPayload = TransferTracePayload(
        sampleRateHz = 48_000,
        fftSize = 8192,
        hopSize = 4096,
        binSpacingHz = 48_000f / 8192,
        averagingMillis = 500,
        channelCount = 2,
        alignmentEnabled = true,
        spectraComputed = 42L,
        delaySamples = 12,
        delayMs = 0.25f,
        delayConfidence = 0.91f,
        magnitudeDb = floatArrayOf(-6.02f, -5.5f, -3.1f, 0f),
        phaseDeg = floatArrayOf(0f, 10f, 20f, -179.5f),
        coherence = floatArrayOf(0.99f, 0.86f, 0.61f, 0.2f),
    )

    private val impulsePayload = ImpulseTracePayload(
        sampleRateHz = 48_000,
        fftSize = 8,
        windowMillis = 100f,
        arrivalIndex = 2,
        arrivalMillis = 0.0417f,
        reliableFraction = 0.94f,
        coherenceGate = 0.5f,
        impulse = floatArrayOf(0f, 0.2f, 1f, 0.5f, 0.25f, 0.1f, 0f, -0.01f),
        etcDb = floatArrayOf(-20f, -10f, 0f, -6f, -12f, -18f, -30f, -60f),
        reflections = listOf(
            SavedImpulseReflection(1.0f, -6.02f, 0.343f),
            SavedImpulseReflection(3.0f, -12.04f, 1.029f),
        ),
        edtSeconds = 0.11f,
        t20Seconds = 0.12f,
        t30Seconds = 0.119f,
    )

    private fun session() = SessionDetail(
        id = 7L,
        name = "Room <A> & B",
        notes = "QA, note for export",
        createdAt = 1_700_000_000_000L,
        updatedAt = 1_700_000_060_000L,
        traces = listOf(
            SavedTrace(1L, 7L, TraceKind.TRANSFER, "Saved transfer", "loopback", 1_700_000_010_000L, transferPayload),
            SavedTrace(2L, 7L, TraceKind.IMPULSE, "Captured IR", "T30 valid", 1_700_000_020_000L, impulsePayload),
        ),
    )

    @Test
    fun `TraceCodec round trips both payload kinds without float loss`() {
        val encodedTransfer = TraceCodec.encode(transferPayload)
        val decodedTransfer = TraceCodec.decode(TraceKind.TRANSFER, TraceCodec.VERSION, encodedTransfer)
        assertNotNull(decodedTransfer)
        decodedTransfer as TransferTracePayload
        assertEquals(transferPayload.sampleRateHz, decodedTransfer.sampleRateHz)
        assertEquals(transferPayload.fftSize, decodedTransfer.fftSize)
        assertEquals(transferPayload.alignmentEnabled, decodedTransfer.alignmentEnabled)
        assertEquals(transferPayload.delaySamples, decodedTransfer.delaySamples)
        assertEquals(transferPayload.delayMs, decodedTransfer.delayMs, 0f)
        assertTrue(transferPayload.magnitudeDb.contentEquals(decodedTransfer.magnitudeDb))
        assertTrue(transferPayload.phaseDeg.contentEquals(decodedTransfer.phaseDeg))
        assertTrue(transferPayload.coherence.contentEquals(decodedTransfer.coherence))
        assertEquals(transferPayload.binCount, decodedTransfer.toSpectrum().binCount)

        val encodedImpulse = TraceCodec.encode(impulsePayload)
        val decodedImpulse = TraceCodec.decode(TraceKind.IMPULSE, TraceCodec.VERSION, encodedImpulse)
        assertNotNull(decodedImpulse)
        decodedImpulse as ImpulseTracePayload
        assertTrue(impulsePayload.impulse.contentEquals(decodedImpulse.impulse))
        assertTrue(impulsePayload.etcDb.contentEquals(decodedImpulse.etcDb))
        assertEquals(impulsePayload.reflections, decodedImpulse.reflections)
        assertEquals(impulsePayload.edtSeconds, decodedImpulse.edtSeconds)
        assertEquals(impulsePayload.t20Seconds, decodedImpulse.t20Seconds)
        assertEquals(impulsePayload.t30Seconds, decodedImpulse.t30Seconds)
        assertEquals(impulsePayload.rt60Seconds, decodedImpulse.rt60Seconds)
    }

    @Test
    fun `TraceCodec rejects corrupt data unknown versions and kind mismatch`() {
        val encoded = TraceCodec.encode(transferPayload)
        assertNull(TraceCodec.decode(TraceKind.TRANSFER, TraceCodec.VERSION, encoded.dropLast(1).toByteArray()))
        assertNull(TraceCodec.decode(TraceKind.TRANSFER, 999, encoded))
        assertNull(TraceCodec.decode(TraceKind.IMPULSE, TraceCodec.VERSION, encoded))
        assertNull(TraceCodec.decode(TraceKind.TRANSFER, TraceCodec.VERSION, byteArrayOf(1, 2, 3)))
    }

    @Test
    fun `CSV export includes session metadata all payload rows and reflections`() {
        val csv = SessionExporter.buildCsv(session())
        assertTrue(csv.startsWith("SPECTRA session export\r\n"))
        assertTrue(csv.contains("session_name,Room <A> & B"))
        assertTrue(csv.contains("notes,\"QA, note for export\""))
        assertTrue(csv.contains("trace_id,kind,title,created_at_utc,note"))
        assertTrue(csv.contains("1,TRANSFER,Saved transfer,2023-11-14 22:13:30 UTC,loopback"))
        assertTrue(csv.contains("TRANSFER_TRACE,1,Saved transfer"))
        assertTrue(csv.contains("frequency_hz,magnitude_db,phase_deg,coherence"))
        assertTrue(csv.contains("5.859375,-6.02,0.0,0.99"))
        assertTrue(csv.contains("IMPULSE_TRACE,2,Captured IR"))
        assertTrue(csv.contains("sample,time_ms,impulse,etc_db"))
        assertTrue(csv.contains("reflection_ms,level_db,extra_distance_m"))
        assertTrue(csv.contains("1.0,-6.02,0.343"))
        assertTrue(csv.contains("3.0,-12.04,1.029"))
        assertTrue(csv.contains("0.119"))
    }

    @Test
    fun `SVG report is self contained escaped and draws measured polylines`() {
        val svg = SessionExporter.buildSvgReport(session())
        assertTrue(svg.startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\"?>"))
        assertTrue(svg.contains("<svg xmlns=\"http://www.w3.org/2000/svg\""))
        assertTrue(svg.contains("Room &lt;A&gt; &amp; B"))
        assertTrue(svg.contains("Saved transfer"))
        assertTrue(svg.contains("Captured IR"))
        assertTrue(svg.contains("<polyline points="))
        assertTrue(svg.contains("H1 MAGNITUDE dB"))
        assertTrue(svg.contains("ENERGY-TIME CURVE dB"))
        assertTrue(svg.contains("stroke=\"#70d69a\""))
        assertTrue(svg.contains("</svg>"))
    }

    @Test
    fun `empty session report is honest and still valid SVG and CSV`() {
        val empty = session().copy(traces = emptyList(), name = "Empty", notes = "")
        val svg = SessionExporter.buildSvgReport(empty)
        assertTrue(svg.contains("No traces in this session"))
        assertTrue(svg.endsWith("</svg>\n"))
        val csv = SessionExporter.buildCsv(empty)
        assertTrue(csv.contains("trace_count,0"))
        assertTrue(csv.contains("trace_id,kind,title,created_at_utc,note"))
    }
}
