package com.spectra.data.session

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val notes: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
    tableName = "traces",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["session_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["session_id"], name = "index_traces_session_id")],
)
data class TraceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "session_id") val sessionId: Long,
    /** Stable [com.spectra.model.TraceKind] name. */
    val kind: String,
    val title: String,
    val note: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "payload_version") val payloadVersion: Int,
    /** Versioned TraceCodec BLOB; queryable metadata stays in columns. */
    val payload: ByteArray,
)

data class SessionWithTraces(
    @Embedded val session: SessionEntity,
    @Relation(parentColumn = "id", entityColumn = "session_id")
    val traces: List<TraceEntity>,
)

data class SessionListRow(
    @Embedded val session: SessionEntity,
    @ColumnInfo(name = "trace_count") val traceCount: Int,
)
