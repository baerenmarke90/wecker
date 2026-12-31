// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker

import android.app.AlarmManager
import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.reiswienudel.wecker.data.WeckerDatabase
import de.reiswienudel.wecker.timer.Clocks
import org.robolectric.Shadows.shadowOf
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import org.robolectric.shadows.ShadowAlarmManager

/** Eine Uhr zum Stellen. */
class TestTime(start: String, var zone: ZoneId = ZoneId.of("Europe/Berlin")) : Time {
    var now: Instant = LocalDateTime.parse(start).atZone(zone).toInstant()
    var elapsed = 100_000L
    var boot = 1

    override fun now() = now
    override fun zone() = zone
    override fun clocks() = Clocks(now.toEpochMilli(), elapsed, boot)

    fun at(text: String): Long = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    /** Die Zeit vergeht bis [text]. */
    fun pass(text: String) {
        val to = Instant.ofEpochMilli(at(text))
        elapsed += to.toEpochMilli() - now.toEpochMilli()
        now = to
    }

    /** Handy aus und um [text] wieder an. */
    fun reboot(text: String) {
        now = Instant.ofEpochMilli(at(text))
        elapsed = 5_000
        boot++
    }
}

fun testGraph(time: Time): Graph {
    ShadowAlarmManager.setCanScheduleExactAlarms(true) // Wie auf jedem Handy ab Android 13. Sonst prüften die Tests nur den Rückfall ohne genaue Zeiten.
    val app = ApplicationProvider.getApplicationContext<Application>()
    val db = Room.inMemoryDatabaseBuilder(app, WeckerDatabase::class.java).allowMainThreadQueries().build()
    return Graph(app, time, db).also { (app as WeckerApp).graph = it; it.notifications.createChannels() }
}

/** Was beim System gestellt ist: Adresse und Zeitpunkt. Das zweite Netz eine Minute später zeigt [checks]. */
fun Context.stands(): Map<String, Long> = entries().filterKeys { !it.startsWith("wecker:CHECK") && it !in HINTS }
fun Context.hints(): Map<String, Long> = entries().filterKeys { it in HINTS }
private val HINTS = setOf("wecker:NIGHT", "wecker:DAWN")
fun Context.checks(): Map<String, Long> = entries().filterKeys { it.startsWith("wecker:CHECK") }

private fun Context.entries(): Map<String, Long> = shadowOf(getSystemService(AlarmManager::class.java)).scheduledAlarms
    .associate { shadowOf(it.operation).savedIntent.data.toString() to it.triggerAtMs }

/** Android vergisst beim Ausschalten alles. */
fun Context.forgetAlarms() = getSystemService(AlarmManager::class.java).let { manager -> shadowOf(manager).scheduledAlarms.toList().forEach { manager.cancel(it.operation!!) } }
