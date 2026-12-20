package com.spectra.app.feature.sessions

import android.content.Context
import android.os.Environment
import com.spectra.model.ImpulseTracePayload
import com.spectra.model.SavedTrace
import com.spectra.model.SessionDetail
import com.spectra.model.TraceKind
import com.spectra.model.TransferTracePayload
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow

/** Phase 7 CSV + self-contained SVG report generation from real persisted traces. */
object SessionExporter {
    const val EXPORT_DIRECTORY = "spectra-exports"

    private val stampFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US)
        .withZone(ZoneOffset.UTC)

    fun buildCsv(session: SessionDetail): String {
        val out = StringBuilder()
        fun row(vararg values: Any?) {
            out.append(values.joinToString(",") { csv(it?.toString() ?: "") }).append("\r\n")
        }
        row("SPECTRA session export")
        row("session_id", session.id)
        row("session_name", session.name)
        row("created_at_utc", stamp(session.createdAt))
        row("updated_at_utc", stamp(session.updatedAt))
        row("notes", session.notes)
        row("trace_count", session.traces.size)
        row()
        row("trace_id", "kind", "title", "created_at_utc", "note")
        session.traces.forEach { trace ->
            row(trace.id, trace.kind.name, trace.title, stamp(trace.createdAt), trace.note)
        }
        session.traces.forEach { trace ->
            out.append("\r\n")
            when (val payload = trace.payload) {
                is TransferTracePayload -> {
                    row("TRANSFER_TRACE", trace.id, trace.title)
                    row(
                        "sample_rate_hz", payload.sampleRateHz,
                        "fft_size", payload.fftSize,
                        "averaging_ms", payload.averagingMillis,
                        "channel_count", payload.channelCount,
                        "alignment_enabled", payload.alignmentEnabled,
                        "delay_samples", payload.delaySamples,
                        "delay_ms", payload.delayMs,
                        "delay_confidence", payload.delayConfidence,
                    )
                    row("frequency_hz", "magnitude_db", "phase_deg", "coherence")
                    for (index in 0 until payload.binCount) {
                        val frequency = (index + 1) * payload.binSpacingHz
                        row(frequency, payload.magnitudeDb[index], payload.phaseDeg[index], payload.coherence[index])
                    }
                }
                is ImpulseTracePayload -> {
                    row("IMPULSE_TRACE", trace.id, trace.title)
                    row(
                        "sample_rate_hz", payload.sampleRateHz,
                        "fft_size", payload.fftSize,
                        "window_ms", payload.windowMillis,
                        "arrival_index", payload.arrivalIndex,
                        "arrival_ms", payload.arrivalMillis,
                        "reliable_fraction", payload.reliableFraction,
                        "coherence_gate", payload.coherenceGate,
                        "edt_s", payload.edtSeconds ?: "",
                        "t20_s", payload.t20Seconds ?: "",
                        "t30_s", payload.t30Seconds ?: "",
                    )
                    row("sample", "time_ms", "impulse", "etc_db")
                    for (index in payload.impulse.indices) {
                        val etc = payload.etcDb.getOrNull(index) ?: ""
                        row(index, index * 1000.0 / payload.sampleRateHz, payload.impulse[index], etc)
                    }
                    row("reflection_ms", "level_db", "extra_distance_m")
                    payload.reflections.forEach {
                        row(it.relativeMillis, it.levelDb, it.extraDistanceMeters)
                    }
                }
            }
        }
        return out.toString()
    }

    fun buildSvgReport(session: SessionDetail): String {
        val traceBlockHeight = 310
        val height = 176 + maxOf(1, session.traces.size) * traceBlockHeight + 70
        val svg = StringBuilder()
        svg.append("""<?xml version="1.0" encoding="UTF-8"?>""").append('\n')
        svg.append("""<svg xmlns="http://www.w3.org/2000/svg" width="1000" height="$height" viewBox="0 0 1000 $height">""")
        svg.append('\n')
        svg.append("""<rect width="1000" height="$height" fill="#0f1113"/>""").append('\n')
        svg.append("""<style>text{font-family:monospace}.title{font-family:sans-serif;font-weight:700;fill:#f4f1ea}.muted{fill:#a8a49c}.body{fill:#e7e2d8}.accent{fill:#f5b85c}</style>""").append('\n')
        svg.append("""<text x="48" y="56" font-size="30" class="title">${escape(session.name)}</text>""").append('\n')
        svg.append("""<text x="48" y="84" font-size="14" class="muted">SPECTRA session report · created ${escape(stamp(session.createdAt))} · updated ${escape(stamp(session.updatedAt))}</text>""").append('\n')
        svg.append("""<text x="48" y="114" font-size="14" class="body">${escape(session.notes.ifBlank { "No session notes." })}</text>""").append('\n')
        svg.append("""<text x="48" y="142" font-size="13" class="muted">${session.traces.size} saved trace(s) · generated ${escape(stamp(System.currentTimeMillis()))} · measured data only; uncalibrated digital transfer/IR values</text>""").append('\n')
        if (session.traces.isEmpty()) {
            svg.append("""<text x="48" y="200" font-size="16" class="muted">No traces in this session. Capture a Transfer or Impulse trace and save it to generate charts.</text>""").append('\n')
        }
        session.traces.forEachIndexed { index, trace ->
            val top = 170 + index * traceBlockHeight
            svg.append("""<line x1="48" y1="$top" x2="952" y2="$top" stroke="#33363b" stroke-width="1"/>""").append('\n')
            svg.append("""<text x="48" y="${top + 28}" font-size="18" class="title">${escape(trace.title)}</text>""").append('\n')
            val meta = buildString {
                append(trace.kind.name).append(" · ").append(stamp(trace.createdAt))
                if (trace.note.isNotBlank()) append(" · ").append(trace.note)
            }
            svg.append("""<text x="48" y="${top + 49}" font-size="12" class="muted">${escape(meta)}</text>""").append('\n')
            when (val payload = trace.payload) {
                is TransferTracePayload -> appendTransferChart(svg, payload, top + 62, traceColor(index))
                is ImpulseTracePayload -> appendImpulseChart(svg, payload, top + 62, traceColor(index))
            }
        }
        svg.append("""<text x="48" y="${height - 26}" font-size="11" class="muted">SPECTRA Phase 7 · CSV + SVG report generated locally from Room-persisted traces; not a calibrated acoustic certificate.</text>""").append('\n')
        svg.append("</svg>").append('\n')
        return svg.toString()
    }

    fun writeCsv(context: Context, session: SessionDetail): File {
        val file = exportFile(context, session, "csv")
        file.writeText(buildCsv(session), Charsets.UTF_8)
        return file
    }

    fun writeReport(context: Context, session: SessionDetail): File {
        val file = exportFile(context, session, "svg")
        file.writeText(buildSvgReport(session), Charsets.UTF_8)
        return file
    }

    private fun exportFile(context: Context, session: SessionDetail, extension: String): File {
        val root = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
        val directory = File(root, EXPORT_DIRECTORY).apply { mkdirs() }
        val slug = session.name.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "-").trim('-')
            .ifEmpty { "session" }.take(32)
        return File(directory, "spectra-session-${session.id}-$slug-${System.currentTimeMillis()}.$extension")
    }

    private fun appendTransferChart(svg: StringBuilder, payload: TransferTracePayload, top: Int, color: String) {
        val left = 74f
        val right = 952f
        val magTop = top.toFloat() + 12f
        val magHeight = 120f
        val cohTop = magTop + magHeight + 30f
        val cohHeight = 52f
        fun xForFrequency(hz: Float): Float {
            val fraction = (ln(hz.coerceIn(20f, 20_000f) / 20f) / ln(1000f)).coerceIn(0f, 1f)
            return left + fraction * (right - left)
        }
        fun yMag(db: Float): Float = magTop + ((20f - db.coerceIn(-60f, 20f)) / 80f) * magHeight
        fun yCoh(value: Float): Float = cohTop + (1f - value.coerceIn(0f, 1f)) * cohHeight
        // grid labels
        for (db in listOf(20, 0, -20, -40, -60)) {
            val y = yMag(db.toFloat())
            svg.append("""<line x1="$left" y1="$y" x2="$right" y2="$y" stroke="#2a2d31" stroke-width="1"/>""").append('\n')
            svg.append("""<text x="${left - 8}" y="${y + 4}" font-size="11" text-anchor="end" class="muted">$db</text>""").append('\n')
        }
        svg.append("""<text x="$left" y="${magTop - 4}" font-size="11" class="muted">H1 MAGNITUDE dB (20 Hz–20 kHz log)</text>""").append('\n')
        svg.append("""<text x="$left" y="${cohTop - 8}" font-size="11" class="muted">COHERENCE 0…1</text>""").append('\n')
        for (value in listOf(1f, 0.5f, 0f)) {
            val y = yCoh(value)
            svg.append("""<line x1="$left" y1="$y" x2="$right" y2="$y" stroke="#2a2d31" stroke-width="1"/>""").append('\n')
            svg.append("""<text x="${left - 8}" y="${y + 4}" font-size="11" text-anchor="end" class="muted">$value</text>""").append('\n')
        }
        val step = (payload.binCount / 300).coerceAtLeast(1)
        val magnitudePoints = StringBuilder()
        val coherencePoints = StringBuilder()
        var index = 0
        while (index < payload.binCount) {
            val hz = (index + 1) * payload.binSpacingHz
            if (hz in 20f..20_000f) {
                val x = xForFrequency(hz)
                magnitudePoints.append(String.format(Locale.US, "%.1f,%.1f ", x, yMag(payload.magnitudeDb[index])))
                coherencePoints.append(String.format(Locale.US, "%.1f,%.1f ", x, yCoh(payload.coherence[index])))
            }
            index += step
        }
        svg.append("""<polyline points="$magnitudePoints" fill="none" stroke="$color" stroke-width="2"/>""").append('\n')
        svg.append("""<polyline points="$coherencePoints" fill="none" stroke="#70d69a" stroke-width="2"/>""").append('\n')
        svg.append("""<text x="48" y="${top + 284}" font-size="11" class="muted">${payload.fftSize / 1024}K FFT · ${payload.sampleRateHz / 1000} kHz · ${payload.averagingMillis} ms average · delay ${format(payload.delayMs, 3)} ms · coherence confidence ${format(payload.delayConfidence * 100f, 0)}%</text>""").append('\n')
    }

    private fun appendImpulseChart(svg: StringBuilder, payload: ImpulseTracePayload, top: Int, color: String) {
        val left = 74f
        val right = 952f
        val plotTop = top.toFloat() + 12f
        val plotHeight = 170f
        val n = payload.impulse.size.coerceAtLeast(2)
        fun xFor(index: Int): Float = left + index.toFloat() / (n - 1) * (right - left)
        fun yEtc(db: Float): Float = plotTop + (-db / 60f).coerceIn(0f, 1f) * plotHeight
        for (db in listOf(0, -20, -40, -60)) {
            val y = yEtc(db.toFloat())
            svg.append("""<line x1="$left" y1="$y" x2="$right" y2="$y" stroke="#2a2d31" stroke-width="1"/>""").append('\n')
            svg.append("""<text x="${left - 8}" y="${y + 4}" font-size="11" text-anchor="end" class="muted">$db</text>""").append('\n')
        }
        svg.append("""<text x="$left" y="${plotTop - 4}" font-size="11" class="muted">ENERGY-TIME CURVE dB · ${format(payload.windowMillis, 1)} ms window</text>""").append('\n')
        val step = (payload.etcDb.size / 360).coerceAtLeast(1)
        val points = StringBuilder()
        var index = 0
        while (index < payload.etcDb.size) {
            points.append(String.format(Locale.US, "%.1f,%.1f ", left + index.toFloat() / (n - 1) * (right - left), yEtc(payload.etcDb[index])))
            index += step
        }
        svg.append("""<polyline points="$points" fill="none" stroke="$color" stroke-width="2"/>""").append('\n')
        val arrivalX = xFor(payload.arrivalIndex.coerceIn(0, n - 1))
        svg.append("""<line x1="$arrivalX" y1="$plotTop" x2="$arrivalX" y2="${plotTop + plotHeight}" stroke="#f5b85c" stroke-width="1.5" stroke-dasharray="4 3"/>""").append('\n')
        for (reflection in payload.reflections) {
            val reflectionIndex = payload.arrivalIndex +
                (reflection.relativeMillis / 1000f * payload.sampleRateHz).toInt()
            if (reflectionIndex in 0 until n) {
                val x = xFor(reflectionIndex)
                svg.append("""<circle cx="$x" cy="${yEtc(payload.etcDb[reflectionIndex])}" r="4" fill="#f5b85c"/>""").append('\n')
            }
        }
        val rt = payload.t30Seconds ?: payload.t20Seconds
        val rtLabel = when {
            payload.t30Seconds != null -> "T30"
            payload.t20Seconds != null -> "T20 fallback"
            else -> "no full decay fit"
        }
        svg.append("""<text x="48" y="${top + 282}" font-size="11" class="muted">arrival ${format(payload.arrivalMillis, 3)} ms · RT60 ${rt?.let { format(it, 3) + " s" } ?: "—"} ($rtLabel) · ${payload.reflections.size} reflection(s) · ${format(payload.reliableFraction * 100f, 0)}% bins accepted</text>""").append('\n')
    }

    private fun traceColor(index: Int): String = when (index % 4) {
        0 -> "#b7a6ff"
        1 -> "#70d69a"
        2 -> "#f5b85c"
        else -> "#8bd4f5"
    }

    private fun stamp(millis: Long): String =
        stampFormatter.format(Instant.ofEpochMilli(millis))

    private fun format(value: Float, decimals: Int): String =
        String.format(Locale.US, "%.${decimals}f", value)

    private fun csv(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }

    private fun escape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
