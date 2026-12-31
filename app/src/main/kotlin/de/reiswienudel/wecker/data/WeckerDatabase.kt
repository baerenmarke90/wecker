// SPDX-License-Identifier: GPL-3.0-only
// Aus Fossify Clock (databases/AppDatabase.kt), Copyright der Mitwirkenden von Simple Mobile Tools und Fossify.
// Geändert ab dem 29.12.2026 für „Wecker“ von Reis wie Nudel: Wecker und Timer in einer Datenbank, lesbar schon vor dem ersten Entsperren.
package de.reiswienudel.wecker.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface AlarmDao {
    @Query("SELECT * FROM alarms ORDER BY minutes, id")
    fun watch(): Flow<List<Alarm>>

    @Query("SELECT * FROM alarms ORDER BY minutes, id")
    suspend fun all(): List<Alarm>

    @Query("SELECT * FROM alarms WHERE id = :id")
    suspend fun byId(id: Int): Alarm?

    @Insert
    suspend fun insert(alarm: Alarm): Long

    @Update
    suspend fun update(alarm: Alarm)

    @Delete
    suspend fun delete(alarm: Alarm)
}

@Dao
interface TimerDao {
    @Query("SELECT * FROM timers ORDER BY id DESC")
    fun watch(): Flow<List<Timer>>

    @Query("SELECT * FROM timers ORDER BY id DESC")
    suspend fun all(): List<Timer>

    @Query("SELECT * FROM timers WHERE id = :id")
    suspend fun byId(id: Int): Timer?

    @Insert
    suspend fun insert(timer: Timer): Long

    @Update
    suspend fun update(timer: Timer)

    @Delete
    suspend fun delete(timer: Timer)
}

@Database(entities = [Alarm::class, Timer::class], version = 3)
abstract class WeckerDatabase : RoomDatabase() {
    abstract fun alarms(): AlarmDao
    abstract fun timers(): TimerDao

    companion object {
        /**
         * [context] muss auf den Speicher zeigen, der schon vor dem ersten Entsperren offen ist (`createDeviceProtectedStorageContext`).
         * Sonst bliebe der Wecker stumm, wenn das Handy nachts von selbst neu startet.
         */
        fun open(context: Context): WeckerDatabase = Room.databaseBuilder(context, WeckerDatabase::class.java, NAME).addMigrations(TO_2, TO_3)
            // Alles in einer Datei: Androids Sicherung nähme sonst eine Datenbank mit, in der die letzten Änderungen fehlen.
            .setJournalMode(JournalMode.TRUNCATE).build()

        const val NAME = "wecker.db"

        /** Fassung 0.1.0 hatte Datenbank 1. Ein Update darf keinen gestellten Wecker verlieren, darum wird nie neu angefangen. */
        private val TO_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN skipDay INTEGER")
                db.execSQL("ALTER TABLE alarms ADD COLUMN tries INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE alarms ADD COLUMN date INTEGER")
            }
        }

        /** Feiertage und Schichtplan. */
        private val TO_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN holidays TEXT")
                db.execSQL("ALTER TABLE alarms ADD COLUMN ringDay INTEGER")
                db.execSQL("ALTER TABLE alarms ADD COLUMN weeks INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE alarms ADD COLUMN weekMask INTEGER NOT NULL DEFAULT 0")
            }
        }
    }
}
