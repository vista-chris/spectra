package com.spectra.data.session

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Phase 7 Room database. Version 2 is the first shipped schema; the explicit 1→2 migration adds
 * session and trace notes with safe defaults so early Phase 7 databases keep their rows.
 */
@Database(
    entities = [SessionEntity::class, TraceEntity::class],
    version = 2,
    exportSchema = true,
)
abstract class SpectraDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao

    companion object {
        const val DATABASE_NAME = "spectra_sessions.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sessions ADD COLUMN notes TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE traces ADD COLUMN note TEXT NOT NULL DEFAULT ''")
            }
        }

        fun create(context: Context, name: String = DATABASE_NAME): SpectraDatabase =
            Room.databaseBuilder(context.applicationContext, SpectraDatabase::class.java, name)
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
