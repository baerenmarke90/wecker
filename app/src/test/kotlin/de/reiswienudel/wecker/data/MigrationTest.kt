// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Ein Update darf keinen gestellten Wecker verlieren. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MigrationTest {
    @Test fun weckerAusDerErstenFassungBleiben() = bleiben(1)

    /** Die Fassung mit Datenbank 2. */
    @Test fun weckerAusDerZweitenFassungBleiben() = bleiben(2)

    private fun bleiben(version: Int) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = context.getDatabasePath(WeckerDatabase.NAME).apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            // So legte Fassung 0.1.0 die Tabellen an.
            db.execSQL(
                "CREATE TABLE `alarms` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `minutes` INTEGER NOT NULL, `days` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, " +
                    "`vibrate` INTEGER NOT NULL, `soundUri` TEXT, `soundTitle` TEXT, `label` TEXT NOT NULL, `day` INTEGER, `nextAt` INTEGER, `snoozeAt` INTEGER, `ringAt` INTEGER)",
            )
            db.execSQL(
                "CREATE TABLE `timers` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `length` INTEGER NOT NULL, `label` TEXT NOT NULL, `state` TEXT NOT NULL, " +
                    "`left` INTEGER NOT NULL, `endElapsed` INTEGER NOT NULL, `endAt` INTEGER NOT NULL, `boot` INTEGER NOT NULL)",
            )
            db.execSQL("INSERT INTO alarms (id, minutes, days, enabled, vibrate, label, nextAt) VALUES (7, 420, 31, 1, 1, 'Arbeit', 1000)")
            db.execSQL("INSERT INTO timers (id, length, label, state, `left`, endElapsed, endAt, boot) VALUES (3, 60000, 'Tee', 'PAUSED', 5000, 0, 0, 1)")
            if (version == 2) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN skipDay INTEGER")
                db.execSQL("ALTER TABLE alarms ADD COLUMN tries INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE alarms ADD COLUMN date INTEGER")
                db.execSQL("UPDATE alarms SET skipDay = 20817, tries = 1")
            }
            db.version = version
        }
        val db = WeckerDatabase.open(context)
        try {
            runBlocking {
                assertEquals(Alarm(7, 420, 31, label = "Arbeit", nextAt = 1000, skipDay = if (version == 2) 20817 else null, tries = version - 1), db.alarms().all().single())
                assertEquals("Tee", db.timers().all().single().label)
            }
        } finally {
            db.close()
        }
    }
}
