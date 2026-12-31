// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.hint

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Looper
import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import de.reiswienudel.wecker.R
import de.reiswienudel.wecker.TestTime
import de.reiswienudel.wecker.alarm.AlarmPlan
import de.reiswienudel.wecker.data.Alarm
import de.reiswienudel.wecker.hints
import de.reiswienudel.wecker.ring.RingActivity
import de.reiswienudel.wecker.ring.RingItem
import de.reiswienudel.wecker.ring.RingKind
import de.reiswienudel.wecker.ring.RingNotifications
import de.reiswienudel.wecker.ring.RingState
import de.reiswienudel.wecker.stands
import de.reiswienudel.wecker.testGraph
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Gute-Nacht-Blick und Hellwerden. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "de")
class HintTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val time = TestTime("2026-12-29T20:00")
    private val graph = testGraph(time)
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val shown get() = shadowOf(manager).allNotifications
    private val seven = Alarm(minutes = 420, days = AlarmPlan.EVERY_DAY)

    init { shadowOf(context.getSystemService(PowerManager::class.java)).turnScreenOn(false) }

    @After fun end() { RingState.clear() }

    private fun fire(intent: Intent, done: () -> Boolean) {
        context.sendBroadcast(intent)
        repeat(100) { shadowOf(Looper.getMainLooper()).idle(); if (done()) return; Thread.sleep(10) }
    }

    private fun evening(vararg alarms: Alarm, now: String = "2026-12-29T21:00", pausedUntil: String? = null): Pair<String, String>? {
        val at = java.time.LocalDateTime.parse(now).atZone(time.zone).toInstant()
        val paused = pausedUntil?.let { LocalDate.parse(it).toEpochDay() }
        val planned = alarms.map { if (it.enabled) AlarmPlan.planned(it, at, time.zone, paused) else it }
        return Evening.of(planned, at, time.zone, paused)?.let { it.next.toString() + it.soon to it.text(context, emptyList()) }
    }

    @Test fun abendsStehtWasMorgenKommt() {
        assertEquals("${time.at("2026-12-30T07:00")}true" to "Alles bereit.", evening(seven))
        assertNull("nichts an, nichts zu sagen", evening(seven.copy(enabled = false)))
        assertNull(evening())
        assertNull("im Urlaub ist Ruhe", evening(seven, pausedUntil = "2027-01-10"))
        assertTrue("ein einmaliger klingelt auch im Urlaub", evening(seven, Alarm(minutes = 360), pausedUntil = "2027-01-10")!!.first.endsWith("true"))
    }

    @Test fun abendsStehtAuchWasStillBleibt() {
        val work = Alarm(1, 390, AlarmPlan.WORKDAYS, holidays = "NW")
        val (next, text) = evening(work, now = "2026-12-31T21:00")!!
        assertEquals("Neujahr ist ein Freitag", "${time.at("2027-01-04T06:30")}false", next)
        assertEquals("Der nächste: Mo. 06:30. Wegen Feiertag still: 06:30.", text)
        val both = evening(work, Alarm(2, 600), now = "2026-12-31T21:00")!!.second
        assertEquals("Alles bereit. Wegen Feiertag still: 06:30.", both)
        val skipped = evening(seven.copy(skipDay = LocalDate.parse("2026-12-30").toEpochDay()))!!.second
        assertTrue(skipped, "Ausgelassen: 07:00." in skipped)
        val monday = evening(work.copy(holidays = null), now = "2027-01-01T21:00")!!.second
        assertFalse("ein gewöhnliches Wochenende braucht keine Begründung", "still" in monday)
    }

    @Test fun abendsWarntLautstaerkeNullUndStelltDenNaechsten() {
        runBlocking { graph.reschedule(); graph.alarms.save(seven) }
        assertEquals(time.at("2026-12-29T21:00"), context.hints()["wecker:NIGHT"])
        context.getSystemService(AudioManager::class.java).setStreamVolume(AudioManager.STREAM_ALARM, 0, 0)
        time.pass("2026-12-29T21:00")
        fire(HintReceiver.night(context)) { shown.isNotEmpty() }
        val notice = shown.single()
        assertTrue(notice.extras.getString(Notification.EXTRA_TEXT)!!.contains(context.getString(R.string.obstacle_volume)))
        assertEquals("still", NotificationManager.IMPORTANCE_LOW, manager.getNotificationChannel(notice.channelId).importance)
        assertEquals("auch nach Mitternacht noch wahr", "Nächster Wecker: Mi. 07:00", notice.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(time.at("2026-12-30T21:00"), context.hints()["wecker:NIGHT"])
        runBlocking { graph.alarms.setEnabled(graph.alarms.all().single().id, false) }
        assertTrue("nach einer Änderung stimmt sie nicht mehr", shown.isEmpty())
        graph.settings.update { it.copy(night = false) }
        graph.planNight()
        assertNull(context.hints()["wecker:NIGHT"])
    }

    @Test fun hellWirdEsVorDemNaechstenWecker() = runBlocking {
        val first = graph.alarms.save(seven)
        assertNull("ab Werk aus", context.hints()["wecker:DAWN"])
        graph.settings.update { it.copy(dawnMinutes = 10) }
        graph.alarms.planDawn()
        assertEquals(time.at("2026-12-30T06:50"), context.hints()["wecker:DAWN"])
        graph.alarms.save(Alarm(minutes = 360))
        assertEquals("der frühere gilt", time.at("2026-12-30T05:50"), context.hints()["wecker:DAWN"])
        assertEquals("am Wecker selbst ändert sich nichts", time.at("2026-12-30T07:00"), context.stands()["wecker:ALARM/${first.id}"])
        time.pass("2026-12-30T06:55")
        graph.reschedule()
        assertNull("für heute zu spät", context.hints()["wecker:DAWN"])
        time.pass("2026-12-30T07:00")
        graph.alarms.ring(first.id)
        graph.alarms.stopped(first.id)
        assertEquals("nach „Aus“ steht morgen", time.at("2026-12-31T06:50"), context.hints()["wecker:DAWN"])
    }

    @Test fun hellNurWennNiemandDasHandyBenutzt() {
        runBlocking { graph.settings.update { it.copy(dawnMinutes = 10) }; graph.alarms.save(seven) }
        time.pass("2026-12-30T06:50")
        val power = shadowOf(context.getSystemService(PowerManager::class.java))
        power.turnScreenOn(true)
        fire(HintReceiver.dawn(context)) { shown.isNotEmpty() }
        assertTrue(shown.isEmpty())
        power.turnScreenOn(false)
        fire(HintReceiver.dawn(context)) { shown.isNotEmpty() }
        val notice = shown.single()
        assertNotNull(notice.fullScreenIntent)
        assertEquals("eigene Gruppe, damit das Klingeln den Bildschirm bekommt", RingNotifications.DAWN, notice.group)
        assertNull("ohne Ton", manager.getNotificationChannel(notice.channelId).sound)
        graph.notifications.endDawn()
        fire(HintReceiver.dawn(context)) { shown.isNotEmpty() }
        assertTrue("wieder dunkel gemacht: vor diesem Wecken kein zweites Mal", shown.isEmpty())
        graph.dawnFor = 0
        runBlocking { graph.alarms.setEnabled(graph.alarms.all().single().id, false) }
        fire(HintReceiver.dawn(context)) { shown.isNotEmpty() }
        assertTrue("ausgeschaltet bleibt es dunkel", shown.isEmpty())
    }

    @Test fun klingeltEsUebernimmtDerKlingelbildschirm() {
        val app = context as android.app.Application
        val at = System.currentTimeMillis() + 300_000
        graph.settings.update { it.copy(dawnMinutes = 10) }
        val dawn = Robolectric.buildActivity(DawnActivity::class.java, DawnActivity.intent(context, at)).setup()
        val brightness = dawn.get().window.attributes.screenBrightness
        assertTrue("$brightness", brightness in 0.2f..0.3f)
        RingState.add(RingItem(RingKind.ALARM, 1, "Arbeit"))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(RingActivity::class.java.name, shadowOf(app).nextStartedActivity?.component?.className)
        assertTrue(dawn.get().isFinishing)
        dawn.close()
    }
}
