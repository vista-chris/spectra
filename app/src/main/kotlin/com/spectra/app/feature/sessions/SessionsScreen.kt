package com.spectra.app.feature.sessions

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spectra.app.MainViewModel
import com.spectra.app.R
import com.spectra.app.ui.components.SpectraPage
import com.spectra.app.ui.components.SpectraPageHeader
import com.spectra.designsystem.components.SectionLabel
import com.spectra.designsystem.components.SpectraButton
import com.spectra.designsystem.components.SpectraButtonStyle
import com.spectra.designsystem.components.SpectraCard
import com.spectra.designsystem.components.SpectraInlineNotice
import com.spectra.designsystem.components.NoticeTone
import com.spectra.designsystem.components.SpectraTextAction
import com.spectra.designsystem.theme.JetBrainsMonoFontFamily
import com.spectra.designsystem.theme.SpectraTheme
import com.spectra.designsystem.theme.SpectraType
import com.spectra.model.ImpulseTracePayload
import com.spectra.model.SavedTrace
import com.spectra.model.SessionDetail
import com.spectra.model.SessionSummary
import com.spectra.model.TraceKind
import com.spectra.model.TransferTracePayload
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SessionsScreen(
    onExploreInstruments: () -> Unit,
    viewModel: MainViewModel,
) {
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val openedId by viewModel.openedSessionId.collectAsStateWithLifecycle()
    val opened by viewModel.openedSession.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var showCreate by remember { mutableStateOf(false) }
    var editingSession by remember { mutableStateOf<SessionDetail?>(null) }
    var editingTrace by remember { mutableStateOf<SavedTrace?>(null) }
    var deletingSession by remember { mutableStateOf<SessionSummary?>(null) }
    var deletingTrace by remember { mutableStateOf<SavedTrace?>(null) }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    var mixedCompare by remember { mutableStateOf(false) }
    var selectedIds by remember(openedId) { mutableStateOf<Set<Long>>(emptySet()) }

    if (openedId == null) {
        SessionsLibrary(
            sessions = sessions,
            onExploreInstruments = onExploreInstruments,
            onCreate = { showCreate = true },
            onOpen = { sessionId ->
                exportMessage = null
                viewModel.openSession(sessionId)
            },
        )
    } else if (opened != null) {
        val session = opened!!
        val selectedTraces = session.traces.filter { it.id in selectedIds }
        val context = LocalContext.current
        SessionDetailView(
            session = session,
            selectedTraces = selectedTraces,
            mixedCompare = mixedCompare,
            exportMessage = exportMessage,
            onBack = {
                exportMessage = null
                viewModel.openSession(null)
            },
            onEditSession = { editingSession = session },
            onDeleteSession = {
                deletingSession = SessionSummary(
                    id = session.id, name = session.name, notes = session.notes,
                    createdAt = session.createdAt, updatedAt = session.updatedAt,
                    traceCount = session.traces.size,
                )
            },
            onExportCsv = {
                scope.launch {
                    val message = runExport(context, session, report = false)
                    exportMessage = message
                }
            },
            onExportReport = {
                scope.launch {
                    val message = runExport(context, session, report = true)
                    exportMessage = message
                }
            },
            onToggleCompare = { trace ->
                val currentKind = selectedTraces.firstOrNull()?.kind
                if (trace.id in selectedIds) {
                    selectedIds = selectedIds - trace.id
                    mixedCompare = false
                } else if (selectedIds.size >= 3) {
                    // Three overlaid traces is the bounded comparison surface.
                } else if (currentKind != null && currentKind != trace.kind) {
                    mixedCompare = true
                } else {
                    selectedIds = selectedIds + trace.id
                    mixedCompare = false
                }
            },
            onClearCompare = {
                selectedIds = emptySet()
                mixedCompare = false
            },
            onEditTrace = { editingTrace = it },
            onDeleteTrace = { deletingTrace = it },
        )
    } else {
        SpectraPage {
            item {
                TextButton(onClick = { viewModel.openSession(null) }) {
                    Text(stringResource(R.string.sessions_back))
                }
                Text(stringResource(R.string.sessions_loading), modifier = Modifier.padding(24.dp))
            }
        }
    }

    if (showCreate) {
        SessionEditDialog(
            title = stringResource(R.string.sessions_new_dialog_title),
            initialName = "",
            initialNotes = "",
            confirmLabel = stringResource(R.string.sessions_create),
            onDismiss = { showCreate = false },
            onSave = { name, notes ->
                showCreate = false
                scope.launch {
                    val id = viewModel.createSession(name, notes)
                    viewModel.openSession(id)
                }
            },
        )
    }
    editingSession?.let { session ->
        SessionEditDialog(
            title = stringResource(R.string.sessions_edit_dialog_title),
            initialName = session.name,
            initialNotes = session.notes,
            confirmLabel = stringResource(R.string.sessions_save),
            onDismiss = { editingSession = null },
            onSave = { name, notes ->
                editingSession = null
                scope.launch { viewModel.updateSession(session.id, name, notes) }
            },
        )
    }
    editingTrace?.let { trace ->
        SessionEditDialog(
            title = stringResource(R.string.sessions_edit_trace_title),
            initialName = trace.title,
            initialNotes = trace.note,
            nameLabel = stringResource(R.string.sessions_trace_title_label),
            notesLabel = stringResource(R.string.sessions_trace_note_label),
            confirmLabel = stringResource(R.string.sessions_save),
            onDismiss = { editingTrace = null },
            onSave = { title, note ->
                editingTrace = null
                scope.launch { viewModel.updateTrace(trace.id, title, note) }
            },
        )
    }
    deletingSession?.let { session ->
        AlertDialog(
            onDismissRequest = { deletingSession = null },
            title = { Text(stringResource(R.string.sessions_delete_confirm_title)) },
            text = {
                Text(stringResource(R.string.sessions_delete_confirm_body, session.name, session.traceCount))
            },
            confirmButton = {
                TextButton(onClick = {
                    deletingSession = null
                    viewModel.openSession(null)
                    scope.launch { viewModel.deleteSession(session.id) }
                }) { Text(stringResource(R.string.sessions_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deletingSession = null }) {
                    Text(stringResource(R.string.sessions_cancel))
                }
            },
        )
    }
    deletingTrace?.let { trace ->
        AlertDialog(
            onDismissRequest = { deletingTrace = null },
            title = { Text(stringResource(R.string.sessions_trace_delete_confirm_title)) },
            text = { Text(stringResource(R.string.sessions_trace_delete_confirm_body, trace.title)) },
            confirmButton = {
                TextButton(onClick = {
                    deletingTrace = null
                    selectedIds = selectedIds - trace.id
                    scope.launch { viewModel.deleteTrace(trace.id) }
                }) { Text(stringResource(R.string.sessions_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deletingTrace = null }) {
                    Text(stringResource(R.string.sessions_cancel))
                }
            },
        )
    }
}

@Composable
private fun SessionsLibrary(
    sessions: List<SessionSummary>,
    onExploreInstruments: () -> Unit,
    onCreate: () -> Unit,
    onOpen: (Long) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    SpectraPage(contentMaxWidth = 1000.dp) {
        item(key = "session-library-header") {
            SpectraPageHeader(
                overline = stringResource(R.string.sessions_overline),
                title = stringResource(R.string.sessions_title),
                subtitle = stringResource(R.string.sessions_subtitle),
            )
        }
        item(key = "session-library-create") {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                SpectraButton(
                    text = stringResource(R.string.sessions_new),
                    onClick = onCreate,
                    modifier = Modifier.testTag("sessions-new"),
                )
            }
        }
        if (sessions.isEmpty()) {
            item(key = "session-library-empty") {
                SpectraCard(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Text(
                            text = stringResource(R.string.sessions_empty_title),
                            color = scheme.onSurface,
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Spacer(Modifier.height(7.dp))
                        Text(
                            text = stringResource(R.string.sessions_empty_body),
                            color = scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            item(key = "session-library-explore") {
                SpectraButton(
                    text = stringResource(R.string.sessions_explore_action),
                    onClick = onExploreInstruments,
                    style = SpectraButtonStyle.Secondary,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        items(sessions, key = { session -> "session-${session.id}" }) { session ->
            SpectraCard(
                onClick = { onOpen(session.id) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("session-card-${session.id}"),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = session.name,
                        color = scheme.onSurface,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = stringResource(R.string.sessions_trace_count, session.traceCount) +
                            "  ·  " + formatTimestamp(session.updatedAt),
                        color = scheme.onSurfaceVariant,
                        style = SpectraType.meta,
                    )
                    if (session.notes.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = session.notes,
                            color = scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                        )
                    }
                }
            }
        }
        item(key = "session-library-footer") {
            Text(
                text = stringResource(R.string.sessions_library_footer),
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun SessionDetailView(
    session: SessionDetail,
    selectedTraces: List<SavedTrace>,
    mixedCompare: Boolean,
    exportMessage: String?,
    onBack: () -> Unit,
    onEditSession: () -> Unit,
    onDeleteSession: () -> Unit,
    onExportCsv: () -> Unit,
    onExportReport: () -> Unit,
    onToggleCompare: (SavedTrace) -> Unit,
    onClearCompare: () -> Unit,
    onEditTrace: (SavedTrace) -> Unit,
    onDeleteTrace: (SavedTrace) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    SpectraPage(contentMaxWidth = 1000.dp) {
        item(key = "session-detail-top") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SpectraTextAction(
                    text = stringResource(R.string.sessions_back),
                    onClick = onBack,
                    modifier = Modifier.testTag("session-back"),
                )
                Text(
                    text = stringResource(R.string.sessions_detail_overline),
                    color = scheme.onSurfaceVariant,
                    style = SpectraType.meta,
                )
                Text(
                    text = session.name,
                    color = scheme.onSurface,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.testTag("session-detail-name"),
                )
                Text(
                    text = stringResource(R.string.sessions_trace_count, session.traces.size) +
                        "  ·  " + formatTimestamp(session.updatedAt),
                    color = scheme.onSurfaceVariant,
                    style = SpectraType.meta,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SpectraButton(
                        text = stringResource(R.string.sessions_edit),
                        onClick = onEditSession,
                        style = SpectraButtonStyle.Secondary,
                        modifier = Modifier.weight(1f).testTag("session-edit"),
                    )
                    SpectraButton(
                        text = stringResource(R.string.sessions_delete_session),
                        onClick = onDeleteSession,
                        style = SpectraButtonStyle.Secondary,
                        modifier = Modifier.weight(1f).testTag("session-delete"),
                    )
                }
                SectionLabel(text = stringResource(R.string.sessions_notes_heading))
                Text(
                    text = session.notes.ifBlank { stringResource(R.string.sessions_no_notes) },
                    color = if (session.notes.isBlank()) scheme.onSurfaceVariant else scheme.onSurface,
                    style = MaterialTheme.typography.bodyMedium,
                )
                SectionLabel(text = stringResource(R.string.sessions_export_heading))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SpectraButton(
                        text = stringResource(R.string.sessions_export_csv),
                        onClick = onExportCsv,
                        style = SpectraButtonStyle.Secondary,
                        modifier = Modifier.weight(1f).testTag("session-export-csv"),
                    )
                    SpectraButton(
                        text = stringResource(R.string.sessions_export_report),
                        onClick = onExportReport,
                        style = SpectraButtonStyle.Secondary,
                        modifier = Modifier.weight(1f).testTag("session-export-svg"),
                    )
                }
                if (exportMessage != null) {
                    Text(
                        text = exportMessage,
                        color = SpectraTheme.accents.green,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("session-export-message"),
                    )
                }
                Text(
                    text = stringResource(R.string.sessions_export_hint),
                    color = scheme.onSurfaceVariant,
                    style = SpectraType.meta,
                )
            }
        }
        item(key = "session-traces-heading") {
            SectionLabel(text = stringResource(R.string.sessions_traces_heading))
        }
        if (session.traces.isEmpty()) {
            item(key = "session-traces-empty") {
                Text(
                    text = stringResource(R.string.sessions_no_traces),
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        } else {
            session.traces.forEach { trace ->
                item(key = "session-trace-${trace.id}") {
                    val selected = selectedTraces.any { it.id == trace.id }
                    SavedTraceRow(
                        trace = trace,
                        selected = selected,
                        onToggleCompare = { onToggleCompare(trace) },
                        onEdit = { onEditTrace(trace) },
                        onDelete = { onDeleteTrace(trace) },
                    )
                }
            }
        }
        if (session.traces.isNotEmpty()) {
            item(key = "session-compare") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel(text = stringResource(R.string.sessions_compare_heading))
                    Text(
                        text = stringResource(R.string.sessions_compare_hint),
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (selectedTraces.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.sessions_compare_selected, selectedTraces.size),
                                color = scheme.onSurface,
                                style = SpectraType.meta,
                            )
                            SpectraTextAction(
                                text = stringResource(R.string.sessions_clear_selection),
                                onClick = onClearCompare,
                            )
                        }
                        selectedTraces.forEachIndexed { index, trace ->
                            Text(
                                text = "■ ${trace.title}",
                                color = compareColor(index, scheme),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        if (mixedCompare) {
                            SpectraInlineNotice(
                                text = stringResource(R.string.sessions_compare_mixed),
                                tone = NoticeTone.Warning,
                            )
                        }
                        if (selectedTraces.map { it.kind }.distinct().size == 1) {
                            SessionCompareChart(
                                traces = selectedTraces,
                                modifier = Modifier.fillMaxWidth().testTag("session-compare-chart"),
                            )
                        }
                    } else if (mixedCompare) {
                        SpectraInlineNotice(
                            text = stringResource(R.string.sessions_compare_mixed),
                            tone = NoticeTone.Warning,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.sessions_compare_empty),
                            color = scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedTraceRow(
    trace: SavedTrace,
    selected: Boolean,
    onToggleCompare: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val accent = if (trace.kind == TraceKind.TRANSFER) SpectraTheme.accents.violet else SpectraTheme.accents.green
    SpectraCard(modifier = Modifier.fillMaxWidth().testTag("session-trace-${trace.id}")) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = trace.title,
                    color = scheme.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (trace.kind == TraceKind.TRANSFER) "H1" else "IR",
                    color = accent,
                    style = SpectraType.meta,
                )
            }
            Text(
                text = formatTimestamp(trace.createdAt) + "  ·  " + traceSummary(trace),
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            if (trace.note.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = trace.note,
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                SpectraTextAction(
                    text = stringResource(
                        if (selected) R.string.sessions_deselect_compare else R.string.sessions_select_compare,
                    ),
                    onClick = onToggleCompare,
                    modifier = Modifier.testTag("session-trace-select-${trace.id}"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SpectraTextAction(text = stringResource(R.string.sessions_edit_trace), onClick = onEdit)
                    SpectraTextAction(text = stringResource(R.string.sessions_delete_trace), onClick = onDelete)
                }
            }
        }
    }
}

@Composable
private fun SessionEditDialog(
    title: String,
    initialName: String,
    initialNotes: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
    nameLabel: String = stringResource(R.string.sessions_name_label),
    notesLabel: String = stringResource(R.string.sessions_notes_label),
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var notes by remember(initialNotes) { mutableStateOf(initialNotes) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(nameLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("session-edit-name"),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(notesLabel) },
                    modifier = Modifier.fillMaxWidth().testTag("session-edit-notes"),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name, notes) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("session-edit-save"),
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.sessions_cancel)) }
        },
    )
}

private suspend fun runExport(
    context: android.content.Context,
    session: SessionDetail,
    report: Boolean,
): String? = withContext(Dispatchers.IO) {
    try {
        val file = if (report) {
            SessionExporter.writeReport(context, session)
        } else {
            SessionExporter.writeCsv(context, session)
        }
        (if (report) "SVG report: " else "CSV: ") + file.absolutePath
    } catch (error: Exception) {
        "Export failed: ${error.message ?: error.javaClass.simpleName}"
    }
}

private fun traceSummary(trace: SavedTrace): String = when (val payload = trace.payload) {
    is TransferTracePayload ->
        "${payload.fftSize / 1024}K FFT · ${payload.binCount} bins · delay ${"%.3f".format(payload.delayMs)} ms"
    is ImpulseTracePayload ->
        "arrival ${"%.3f".format(payload.arrivalMillis)} ms · RT60 " +
            (payload.rt60Seconds?.let { "%.3f s".format(it) } ?: "—") +
            " · ${payload.reflections.size} reflections"
}

private fun formatTimestamp(millis: Long): String =
    SimpleDateFormat("MMM d, HH:mm", Locale.US).format(Date(millis))

@Composable
private fun compareColor(index: Int, scheme: androidx.compose.material3.ColorScheme): Color = when (index) {
    0 -> SpectraTheme.accents.violet
    1 -> SpectraTheme.accents.green
    2 -> SpectraTheme.accents.amber
    else -> scheme.onSurfaceVariant
}

@Composable
private fun SessionCompareChart(traces: List<SavedTrace>, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val grid = scheme.outlineVariant
    val palette = listOf(
        SpectraTheme.accents.violet,
        SpectraTheme.accents.green,
        SpectraTheme.accents.amber,
        scheme.onSurfaceVariant,
    )
    val textMeasurer = rememberTextMeasurer()
    val axisStyle = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontSize = 9.sp,
        color = scheme.onSurfaceVariant.copy(alpha = 0.88f),
    )
    val description = stringResource(R.string.sessions_compare_description)
    Canvas(modifier = modifier.height(280.dp).semantics { contentDescription = description }) {
        val left = 46.dp.toPx()
        val right = size.width - 14.dp.toPx()
        val top = 12.dp.toPx()
        val plotHeight = 200.dp.toPx()
        val bottom = top + plotHeight
        fun label(text: String, x: Float, y: Float, alignRight: Boolean = false) {
            val measured = textMeasurer.measure(text, axisStyle)
            drawText(
                textMeasurer = textMeasurer,
                text = text,
                topLeft = Offset(
                    if (alignRight) x - measured.size.width else x,
                    y - measured.size.height / 2f,
                ),
                style = axisStyle,
            )
        }
        val first = traces.first()
        if (first.kind == TraceKind.TRANSFER) {
            fun xForFrequency(hz: Float): Float {
                val f = (ln(hz.coerceIn(20f, 20_000f) / 20f) / ln(1000f)).coerceIn(0f, 1f)
                return left + f * (right - left)
            }
            fun yForDb(db: Float): Float = top + ((20f - db.coerceIn(-60f, 20f)) / 80f) * plotHeight
            listOf(20f, 0f, -20f, -40f, -60f).forEach { db ->
                val y = yForDb(db)
                drawLine(grid.copy(alpha = 0.32f), Offset(left, y), Offset(right, y), 1.dp.toPx())
                label(if (db == 0f) "0" else db.toInt().toString(), left - 6.dp.toPx(), y, alignRight = true)
            }
            listOf(20f, 100f, 1_000f, 10_000f).forEach { hz ->
                val x = xForFrequency(hz)
                drawLine(grid.copy(alpha = 0.25f), Offset(x, top), Offset(x, bottom), 1.dp.toPx())
                label(if (hz >= 1000f) "${(hz / 1000f).toInt()}k" else hz.toInt().toString(),
                    x, bottom + 12.dp.toPx())
            }
            label("TRANSFER MAGNITUDE dB · OVERLAY", left, top - 3.dp.toPx())
            traces.forEachIndexed { index, trace ->
                val payload = trace.payload as? TransferTracePayload ?: return@forEachIndexed
                val step = (payload.binCount / 700).coerceAtLeast(1)
                var previous: Offset? = null
                var bin = 0
                while (bin < payload.binCount) {
                    val hz = (bin + 1) * payload.binSpacingHz
                    if (hz in 20f..20_000f) {
                        val point = Offset(xForFrequency(hz), yForDb(payload.magnitudeDb[bin]))
                        previous?.let {
                            drawLine(palette[index % palette.size], it, point, 1.6.dp.toPx())
                        }
                        previous = point
                    } else {
                        previous = null
                    }
                    bin += step
                }
            }
        } else {
            fun yForDb(db: Float): Float = top + (-db / 60f).coerceIn(0f, 1f) * plotHeight
            listOf(0f, -20f, -40f, -60f).forEach { db ->
                val y = yForDb(db)
                drawLine(grid.copy(alpha = 0.32f), Offset(left, y), Offset(right, y), 1.dp.toPx())
                label(if (db == 0f) "0" else db.toInt().toString(), left - 6.dp.toPx(), y, alignRight = true)
            }
            val maxWindow = traces.maxOf { (it.payload as? ImpulseTracePayload)?.windowMillis ?: 1f }
            listOf(0f, 0.5f, 1f).forEach { tick ->
                val x = left + tick * (right - left)
                drawLine(grid.copy(alpha = 0.25f), Offset(x, top), Offset(x, bottom), 1.dp.toPx())
                label("${(maxWindow * tick).roundToInt()}${if (tick == 1f) " ms" else ""}",
                    x, bottom + 12.dp.toPx(), alignRight = tick == 1f)
            }
            label("ENERGY-TIME CURVE dB · OVERLAY", left, top - 3.dp.toPx())
            traces.forEachIndexed { index, trace ->
                val payload = trace.payload as? ImpulseTracePayload ?: return@forEachIndexed
                val count = payload.etcDb.size
                if (count < 2) return@forEachIndexed
                val window = payload.windowMillis.coerceAtLeast(0.001f)
                val step = (count / 700).coerceAtLeast(1)
                var previous: Offset? = null
                var sample = 0
                while (sample < count) {
                    val timeMs = sample * 1000f / payload.sampleRateHz
                    val x = left + (timeMs / maxWindow).coerceIn(0f, 1f) * (right - left)
                    val point = Offset(x, yForDb(payload.etcDb[sample]))
                    previous?.let {
                        drawLine(palette[index % palette.size], it, point, 1.6.dp.toPx())
                    }
                    previous = point
                    sample += step
                }
            }
        }
    }
}
