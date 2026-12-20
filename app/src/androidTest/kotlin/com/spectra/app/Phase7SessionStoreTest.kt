package com.spectra.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.spectra.data.session.RoomSessionRepository
import com.spectra.data.session.SpectraDatabase
import com.spectra.model.ImpulseTracePayload
import com.spectra.model.SavedImpulseReflection
import com.spectra.model.TraceKind
import com.spectra.model.TransferTracePayload
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Phase7SessionStoreTest {
    private lateinit var context: Context
    private lateinit var database: SpectraDatabase
    private lateinit var repository: RoomSessionRepository
    private val dbName = "phase7-session-store-test.db"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(dbName)
    }

    @After
    fun tearDown() {
        if (::database.isInitialized) database.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun migrationOneToTwoPreservesSessionAndTraceAndAddsDefaultNotes() = runBlocking {
        val file = context.getDatabasePath(dbName)
        file.parentFile?.mkdirs()
        val legacy = SQLiteDatabase.openOrCreateDatabase(file, null)
        legacy.execSQL(
            "CREATE TABLE sessions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)",
        )
        legacy.execSQL(
            "CREATE TABLE traces (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, session_id INTEGER NOT NULL, kind TEXT NOT NULL, title TEXT NOT NULL, created_at INTEGER NOT NULL, payload_version INTEGER NOT NULL, payload BLOB NOT NULL, FOREIGN KEY(session_id) REFERENCES sessions(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        legacy.execSQL("CREATE INDEX index_traces_session_id ON traces (session_id)")
        legacy.execSQL("INSERT INTO sessions (id, name, created_at, updated_at) VALUES (1, 'Legacy session', 100, 100)")
        legacy.execSQL(
            "INSERT INTO traces (id, session_id, kind, title, created_at, payload_version, payload) VALUES (1, 1, 'TRANSFER', 'Legacy trace', 100, 1, X'00')",
        )
        legacy.version = 1
        legacy.close()

        database = Room.databaseBuilder(context, SpectraDatabase::class.java, dbName)
            .addMigrations(SpectraDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()
        val dao = database.sessionDao()
        val migrated = dao.getSession(1)
        assertNotNull(migrated)
        assertEquals("Legacy session", migrated!!.session.name)
        assertEquals("", migrated.session.notes)
        assertEquals(1, migrated.traces.size)
        assertEquals("Legacy trace", migrated.traces.single().title)
        assertEquals("", migrated.traces.single().note)
        assertEquals("TRANSFER", migrated.traces.single().kind)
    }

    @Test
    fun daoAndRepositoryPersistRenameReopenRoundTripAndCascade() = runBlocking {
        database = Room.databaseBuilder(context, SpectraDatabase::class.java, dbName)
            .addMigrations(SpectraDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()
        var now = 1_000L
        repository = RoomSessionRepository(database.sessionDao()) { now }
        val sessionId = repository.createSession("  QA Session  ", "  note A ")
        assertEquals(1L, sessionId)

        val transfer = TransferTracePayload(
            sampleRateHz = 48_000,
            fftSize = 8192,
            hopSize = 4096,
            binSpacingHz = 48_000f / 8192,
            averagingMillis = 500,
            channelCount = 2,
            alignmentEnabled = true,
            spectraComputed = 17L,
            delaySamples = 12,
            delayMs = 0.25f,
            delayConfidence = 0.91f,
            magnitudeDb = floatArrayOf(-6.02f, -3.1f, 0f),
            phaseDeg = floatArrayOf(0f, 10f, -179.5f),
            coherence = floatArrayOf(0.99f, 0.75f, 0.2f),
        )
        val impulse = ImpulseTracePayload(
            sampleRateHz = 48_000,
            fftSize = 4,
            windowMillis = 100f,
            arrivalIndex = 1,
            arrivalMillis = 0.0208f,
            reliableFraction = 0.9f,
            coherenceGate = 0.5f,
            impulse = floatArrayOf(0f, 1f, 0.5f, 0.25f),
            etcDb = floatArrayOf(-40f, 0f, -6f, -12f),
            reflections = listOf(SavedImpulseReflection(1f, -6f, 0.343f)),
            edtSeconds = 0.10f,
            t20Seconds = 0.12f,
            t30Seconds = null,
        )
        now = 2_000L
        val transferId = repository.addTrace(sessionId, TraceKind.TRANSFER, "Saved transfer", transfer, "loopback")
        now = 3_000L
        val impulseId = repository.addTrace(sessionId, TraceKind.IMPULSE, "Saved IR", impulse, "T30 missing")

        var detail = repository.getSession(sessionId)!!
        assertEquals("QA Session", detail.name)
        assertEquals("note A", detail.notes)
        assertEquals(2, detail.traces.size)
        val savedTransfer = detail.traces.first { it.id == transferId }
        assertEquals("Saved transfer", savedTransfer.title)
        assertEquals("loopback", savedTransfer.note)
        val decodedTransfer = savedTransfer.payload as TransferTracePayload
        assertArrayEquals(transfer.magnitudeDb, decodedTransfer.magnitudeDb, 0f)
        assertArrayEquals(transfer.phaseDeg, decodedTransfer.phaseDeg, 0f)
        assertArrayEquals(transfer.coherence, decodedTransfer.coherence, 0f)
        assertEquals(0.25f, decodedTransfer.delayMs, 0f)
        val savedImpulse = detail.traces.first { it.id == impulseId }
        val decodedImpulse = savedImpulse.payload as ImpulseTracePayload
        assertArrayEquals(impulse.impulse, decodedImpulse.impulse, 0f)
        assertArrayEquals(impulse.etcDb, decodedImpulse.etcDb, 0f)
        assertEquals(listOf(SavedImpulseReflection(1f, -6f, 0.343f)), decodedImpulse.reflections)
        assertNull(decodedImpulse.t30Seconds)
        assertEquals(0.12f, decodedImpulse.rt60Seconds!!, 0f)

        now = 4_000L
        assertEquals(1, repository.updateSession(sessionId, "Renamed session", "note B"))
        assertEquals(1, repository.updateTrace(transferId, "Renamed transfer", "trace note B"))
        // Close and reopen the real file DB: rows, notes and BLOB payloads survive process-style reopen.
        database.close()
        database = Room.databaseBuilder(context, SpectraDatabase::class.java, dbName)
            .addMigrations(SpectraDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()
        repository = RoomSessionRepository(database.sessionDao()) { now }
        detail = repository.getSession(sessionId)!!
        assertEquals("Renamed session", detail.name)
        assertEquals("note B", detail.notes)
        assertEquals(4_000L, detail.updatedAt)
        assertEquals("Renamed transfer", detail.traces.first { it.id == transferId }.title)
        assertEquals("trace note B", detail.traces.first { it.id == transferId }.note)
        assertEquals(2, detail.traces.size)

        assertEquals(1, repository.deleteTrace(impulseId))
        detail = repository.getSession(sessionId)!!
        assertEquals(listOf(transferId), detail.traces.map { it.id })
        // Deleting the session cascades to its remaining trace; no orphan rows remain.
        assertEquals(1, repository.deleteSession(sessionId))
        assertNull(repository.getSession(sessionId))
        assertNull(database.sessionDao().getTrace(transferId))
        assertNull(database.sessionDao().getTrace(impulseId))
    }
}
