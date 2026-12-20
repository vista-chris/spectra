package com.spectra.data.session

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Query(
        "SELECT sessions.*, (SELECT COUNT(*) FROM traces WHERE traces.session_id = sessions.id) " +
            "AS trace_count FROM sessions ORDER BY updated_at DESC, id DESC",
    )
    fun observeSessionList(): Flow<List<SessionListRow>>

    @Transaction
    @Query("SELECT * FROM sessions WHERE id = :sessionId")
    fun observeSession(sessionId: Long): Flow<SessionWithTraces?>

    @Transaction
    @Query("SELECT * FROM sessions WHERE id = :sessionId")
    suspend fun getSession(sessionId: Long): SessionWithTraces?

    @Insert
    suspend fun insertSession(session: SessionEntity): Long

    @Update
    suspend fun updateSession(session: SessionEntity): Int

    @Query("UPDATE sessions SET name = :name, notes = :notes, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateSessionMeta(id: Long, name: String, notes: String, updatedAt: Long): Int

    @Query("UPDATE sessions SET updated_at = :updatedAt WHERE id = :id")
    suspend fun touchSession(id: Long, updatedAt: Long): Int

    @Query("DELETE FROM sessions WHERE id = :id")
    suspend fun deleteSession(id: Long): Int

    @Insert
    suspend fun insertTrace(trace: TraceEntity): Long

    @Query("SELECT * FROM traces WHERE id = :id")
    suspend fun getTrace(id: Long): TraceEntity?

    @Query("UPDATE traces SET title = :title, note = :note WHERE id = :id")
    suspend fun updateTraceMeta(id: Long, title: String, note: String): Int

    @Query("DELETE FROM traces WHERE id = :id")
    suspend fun deleteTrace(id: Long): Int
}
