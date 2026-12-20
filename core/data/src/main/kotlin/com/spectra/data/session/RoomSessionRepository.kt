package com.spectra.data.session

import com.spectra.model.SavedTrace
import com.spectra.model.SessionDetail
import com.spectra.model.SessionSummary
import com.spectra.model.TraceKind
import com.spectra.model.TracePayload
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Room-backed session/trace store; every UI-visible count and detail comes from the database. */
class RoomSessionRepository(
    private val dao: SessionDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    val sessions: Flow<List<SessionSummary>> = dao.observeSessionList().map { rows ->
        rows.map { row ->
            SessionSummary(
                id = row.session.id,
                name = row.session.name,
                notes = row.session.notes,
                createdAt = row.session.createdAt,
                updatedAt = row.session.updatedAt,
                traceCount = row.traceCount,
            )
        }
    }

    fun observeSession(sessionId: Long): Flow<SessionDetail?> =
        dao.observeSession(sessionId).map { it?.toDetail() }

    suspend fun getSession(sessionId: Long): SessionDetail? = dao.getSession(sessionId)?.toDetail()

    suspend fun createSession(name: String, notes: String = ""): Long {
        val now = clock()
        return dao.insertSession(
            SessionEntity(
                name = name.trim().ifEmpty { "Untitled session" },
                notes = notes.trim(),
                createdAt = now,
                updatedAt = now,
            ),
        )
    }

    suspend fun updateSession(sessionId: Long, name: String, notes: String): Int =
        dao.updateSessionMeta(
            id = sessionId,
            name = name.trim().ifEmpty { "Untitled session" },
            notes = notes.trim(),
            updatedAt = clock(),
        )

    /** Foreign-key cascade removes the session's traces as well. */
    suspend fun deleteSession(sessionId: Long): Int = dao.deleteSession(sessionId)

    suspend fun addTrace(
        sessionId: Long,
        kind: TraceKind,
        title: String,
        payload: TracePayload,
        note: String = "",
    ): Long {
        require(payload.kind == kind) { "Payload kind ${payload.kind} does not match $kind" }
        val now = clock()
        val id = dao.insertTrace(
            TraceEntity(
                sessionId = sessionId,
                kind = kind.name,
                title = title.trim().ifEmpty { "Untitled trace" },
                note = note.trim(),
                createdAt = now,
                payloadVersion = TraceCodec.VERSION,
                payload = TraceCodec.encode(payload),
            ),
        )
        dao.touchSession(sessionId, now)
        return id
    }

    suspend fun updateTrace(traceId: Long, title: String, note: String): Int {
        val existing = dao.getTrace(traceId) ?: return 0
        val updated = dao.updateTraceMeta(
            id = traceId,
            title = title.trim().ifEmpty { "Untitled trace" },
            note = note.trim(),
        )
        if (updated > 0) dao.touchSession(existing.sessionId, clock())
        return updated
    }

    suspend fun deleteTrace(traceId: Long): Int {
        val existing = dao.getTrace(traceId) ?: return 0
        val deleted = dao.deleteTrace(traceId)
        if (deleted > 0) dao.touchSession(existing.sessionId, clock())
        return deleted
    }

    private fun SessionWithTraces.toDetail(): SessionDetail = SessionDetail(
        id = session.id,
        name = session.name,
        notes = session.notes,
        createdAt = session.createdAt,
        updatedAt = session.updatedAt,
        traces = traces.sortedWith(compareBy<TraceEntity> { it.createdAt }.thenBy { it.id })
            .mapNotNull { trace ->
                val kind = runCatching { TraceKind.valueOf(trace.kind) }.getOrNull() ?: return@mapNotNull null
                val payload = TraceCodec.decode(kind, trace.payloadVersion, trace.payload)
                    ?: return@mapNotNull null
                SavedTrace(
                    id = trace.id,
                    sessionId = trace.sessionId,
                    kind = kind,
                    title = trace.title,
                    note = trace.note,
                    createdAt = trace.createdAt,
                    payload = payload,
                )
            },
    )
}
