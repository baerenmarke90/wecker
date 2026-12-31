// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.alarm

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import de.reiswienudel.wecker.R
import de.reiswienudel.wecker.TestTime
import de.reiswienudel.wecker.checks
import de.reiswienudel.wecker.data.Alarm
import de.reiswienudel.wecker.forgetAlarms
import de.reiswienudel.wecker.stands
import de.reiswienudel.wecker.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AlarmControllerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val time = TestTime("2026-12-29T22:00")
    private val graph = testGraph(time)
    private val alarms = graph.alarms
    private val seven = 7 * 60

    private fun titles() = shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications.map { it.extras.getString(Notification.EXTRA_TITLE) }
    private fun missed() = titles().count { it == context.getString(R.string.missed_alarm) }

    @Test fun stelltSchaltetUndLoescht() = runBlocking {
        val alarm = alarms.save(Alarm(minutes = seven))
        val key = "wecker:ALARM/${alarm.id}"
        assertEquals(mapOf(key to time.at("2026-12-30T07:00")), context.stands())
        alarms.setEnabled(alarm.id, false)
        assertTrue(context.stands().isEmpty())
        alarms.setEnabled(alarm.id, true)
        assertEquals(setOf(key), context.stands().keys)
        val current = alarms.byId(alarm.id)!!
        alarms.delete(current)
        assertTrue(context.stands().isEmpty())
        alarms.restore(current)
        assertEquals("Rückgängig stellt ihn wieder", setOf(key), context.stands().keys)
    }

    @Test fun mehrereZurGleichenMinuteStehenEinzeln() = runBlocking {
        val a = alarms.save(Alarm(minutes = seven, label = "A"))
        val b = alarms.save(Alarm(minutes = seven, label = "B"))
        assertEquals(2, context.stands().size)
        time.pass("2026-12-30T07:00")
        assertEquals("A", alarms.ring(a.id)?.label)
        assertEquals("B", alarms.ring(b.id)?.label)
    }

    @Test fun geloeschtAusOderVerstelltKlingeltNicht() = runBlocking {
        val alarm = alarms.save(Alarm(minutes = seven))
        alarms.save(alarm.copy(minutes = 8 * 60))
        time.pass("2026-12-30T07:00")
        assertNull("wurde auf 8 Uhr verstellt", alarms.ring(alarm.id))
        assertEquals(time.at("2026-12-30T08:00"), context.stands().values.single())
        alarms.setEnabled(alarm.id, false)
        time.pass("2026-12-30T08:00")
        assertNull(alarms.ring(alarm.id))
        assertNull(alarms.ring(4711))
    }

    @Test fun schlummernUndAusschalten() = runBlocking {
        val alarm = alarms.save(Alarm(minutes = seven, days = AlarmPlan.EVERY_DAY))
        time.pass("2026-12-30T07:00")
        assertNotNull(alarms.ring(alarm.id))
        alarms.snooze(alarm.id, 10)
        assertEquals(time.at("2026-12-30T07:10"), context.stands().values.single())
        alarms.setEnabled(alarm.id, false)
        assertTrue("Fehler 557 der Vorlage: Das Schlummern klingelte trotzdem", context.stands().isEmpty())
    }

    @Test fun auslassenBleibtBeimUmbenennenUndGehtBeimVerstellen() = runBlocking {
        val alarm = alarms.save(Alarm(minutes = seven, days = AlarmPlan.EVERY_DAY))
        alarms.setSkipped(alarm.id, true, alarms.byId(alarm.id)!!.nextAt)
        assertEquals(time.at("2026-12-31T07:00"), context.stands().values.single())
        val named = alarms.save(alarms.byId(alarm.id)!!.copy(label = "Arbeit"))
        assertEquals("nur der Name ist neu", time.at("2026-12-31T07:00"), named.nextAt)
        time.pass("2026-12-30T07:00")
        assertNull("ausgelassen heißt still", alarms.ring(alarm.id))
        assertEquals(time.at("2026-12-31T07:00"), context.stands().values.single())
        alarms.setSkipped(alarm.id, true, alarms.byId(alarm.id)!!.nextAt)
        val moved = alarms.save(alarms.byId(alarm.id)!!.copy(minutes = 8 * 60))
        assertEquals("neue Uhrzeit klingelt gleich beim nächsten Mal", time.at("2026-12-30T08:00"), moved.nextAt)
    }

    @Test fun neustartVorDemWecken() = runBlocking {
        graph.reschedule()
        val alarm = alarms.save(Alarm(minutes = seven))
        context.forgetAlarms()
        time.reboot("2026-12-30T03:00")
        graph.reschedule()
        assertEquals(mapOf("wecker:ALARM/${alarm.id}" to time.at("2026-12-30T07:00")), context.stands())
        assertEquals(0, missed())
    }

    @Test fun neustartGenauZurWeckzeitKlingeltSofort() = runBlocking {
        graph.reschedule()
        val alarm = alarms.save(Alarm(minutes = seven))
        context.forgetAlarms()
        time.reboot("2026-12-30T07:04")
        graph.reschedule()
        assertTrue(context.stands().values.single() <= time.now.toEpochMilli() + 1_000)
        assertNotNull(alarms.ring(alarm.id))
    }

    @Test fun zuLangeAusMeldetVerpasst() = runBlocking {
        graph.reschedule()
        val once = alarms.save(Alarm(minutes = seven))
        val daily = alarms.save(Alarm(minutes = seven, days = AlarmPlan.EVERY_DAY))
        context.forgetAlarms()
        time.reboot("2026-12-30T12:00")
        graph.reschedule()
        assertEquals(2, missed())
        assertFalse(alarms.byId(once.id)!!.active)
        assertEquals(mapOf("wecker:ALARM/${daily.id}" to time.at("2026-12-31T07:00")), context.stands())
        graph.reschedule()
        assertEquals("nicht zweimal melden", 2, missed())
    }

    @Test fun neustartBeimSchlummernUndBeimKlingeln() = runBlocking {
        graph.reschedule()
        val alarm = alarms.save(Alarm(minutes = seven))
        time.pass("2026-12-30T07:00")
        alarms.ring(alarm.id)
        context.forgetAlarms()
        time.reboot("2026-12-30T07:02")
        graph.reschedule()
        assertNotNull("klingelt weiter", alarms.ring(alarm.id))
        alarms.snooze(alarm.id, 10)
        context.forgetAlarms()
        time.reboot("2026-12-30T07:05")
        graph.reschedule()
        assertEquals("schlummert weiter bis 07:12", time.at("2026-12-30T07:12"), context.stands().values.single())
    }

    @Test fun updateBeimKlingelnKlingeltWeiter() = runBlocking {
        graph.reschedule()
        val alarm = alarms.save(Alarm(minutes = seven))
        time.pass("2026-12-30T07:00")
        alarms.ring(alarm.id)
        time.pass("2026-12-30T07:02")
        context.sendBroadcast(Intent(context, RescheduleReceiver::class.java).setAction(Intent.ACTION_MY_PACKAGE_REPLACED))
        for (i in 1..200) if (context.stands().isEmpty()) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10) }
        assertTrue("wieder gestellt", context.stands().values.single() <= time.now.toEpochMilli() + 1_000)
        assertNotNull(alarms.ring(alarm.id))
    }

    /** Android 12 ohne die Erlaubnis für genaue Wecker. */
    @Test fun darfDerDienstNichtStartenKlingeltDieMitteilung() = runBlocking {
        val alarm = alarms.save(Alarm(minutes = seven, days = AlarmPlan.EVERY_DAY, label = "Arbeit"))
        time.pass("2026-12-30T07:00")
        val strict = object : ContextWrapper(context) {
            override fun startForegroundService(service: Intent): ComponentName? = throw IllegalStateException("nicht erlaubt")
        }
        AlarmReceiver().onReceive(strict, Intent().setData(Uri.parse("wecker:ALARM/${alarm.id}")))
        for (i in 1..200) if (titles().isEmpty()) Thread.sleep(10)
        val notice = shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications.single()
        assertEquals("Arbeit", notice.extras.getString(Notification.EXTRA_TITLE))
        assertTrue("wiederholt den Ton", notice.flags and Notification.FLAG_INSISTENT != 0)
        val channel = context.getSystemService(NotificationManager::class.java).getNotificationChannel(notice.channelId)
        assertEquals(AudioAttributes.USAGE_ALARM, channel.audioAttributes.usage)
        assertEquals("morgen steht", time.at("2026-12-31T07:00"), context.stands().values.single())
    }

    @Test fun neueZeitzoneBehaeltDieUhrzeit() = runBlocking {
        alarms.save(Alarm(minutes = seven, days = AlarmPlan.EVERY_DAY))
        time.zone = ZoneId.of("America/New_York")
        graph.reschedule()
        assertEquals(time.at("2026-12-30T07:00"), context.stands().values.single())
    }

    @Test fun datumBleibtUeberNeustartUndMeldetSichWennVerpasst() = runBlocking {
        val alarm = alarms.save(Alarm(minutes = 270, date = java.time.LocalDate.parse("2027-01-08").toEpochDay()))
        time.reboot("2027-01-05T10:00")
        graph.reschedule()
        assertEquals(time.at("2027-01-08T04:30"), context.stands().values.single())
        time.pass("2027-01-07T18:00")
        time.zone = ZoneId.of("Pacific/Auckland")
        graph.reschedule()
        assertEquals("in Auckland schon vorbei", 1, missed())
        assertFalse(alarms.byId(alarm.id)!!.active)
        assertTrue(context.stands().isEmpty())
    }

    @Test fun pauseStelltGleichDenErstenTagDanach() = runBlocking {
        graph.reschedule()
        val daily = alarms.save(Alarm(minutes = seven, days = AlarmPlan.EVERY_DAY))
        val once = alarms.save(Alarm(minutes = 8 * 60))
        graph.pause(java.time.LocalDate.parse("2027-01-10"))
        val key = { id: Int -> "wecker:ALARM/$id" }
        assertEquals(mapOf(key(daily.id) to time.at("2027-01-11T07:00"), key(once.id) to time.at("2026-12-30T08:00")), context.stands())
        time.reboot("2027-01-05T10:00")
        graph.reschedule()
        assertEquals("nach dem Neustart gilt sie weiter", time.at("2027-01-11T07:00"), context.stands()[key(daily.id)])
        graph.pause(null)
        assertEquals("beendet: morgen wieder", time.at("2027-01-06T07:00"), context.stands()[key(daily.id)])
    }

    @Test fun pauseGenauZurWeckzeitLaesstNochKlingeln() = runBlocking {
        val alarm = alarms.save(Alarm(minutes = seven, days = AlarmPlan.EVERY_DAY))
        time.pass("2026-12-30T07:00")
        graph.pause(java.time.LocalDate.parse("2027-01-10"))
        assertNotNull(alarms.ring(alarm.id))
        assertEquals(time.at("2027-01-11T07:00"), context.stands().values.single())
    }

    @Test fun umzugAufEinNeuesHandy() = runBlocking {
        graph.reschedule()
        val daily = alarms.save(Alarm(minutes = seven, days = AlarmPlan.EVERY_DAY, soundUri = "content://media/external/audio/media/99", soundTitle = "Mein Lied"))
        val once = alarms.save(Alarm(minutes = seven))
        val flight = alarms.save(Alarm(minutes = 270, date = java.time.LocalDate.parse("2027-01-08").toEpochDay()))
        val off = alarms.save(Alarm(minutes = 540)).also { alarms.setEnabled(it.id, false) }
        time.pass("2026-12-30T06:59")
        alarms.snooze(daily.id, 10)
        // Auf dem neuen Handy: andere Installation, nichts beim System gestellt, Tage später.
        graph.settings.installed = 1
        for (id in listOf(daily.id, once.id, flight.id)) graph.scheduler.cancel(de.reiswienudel.wecker.ring.RingKind.ALARM, id)
        assertTrue(context.stands().isEmpty())
        time.reboot("2027-01-02T12:00")
        graph.reschedule()
        assertEquals(
            mapOf("wecker:ALARM/${daily.id}" to time.at("2027-01-03T07:00"), "wecker:ALARM/${flight.id}" to time.at("2027-01-08T04:30")), context.stands(),
        )
        assertEquals(de.reiswienudel.wecker.settings.Moved(2, true), graph.settings.moved.value)
        assertNull("der Ton fehlt hier", alarms.byId(daily.id)!!.soundUri)
        assertFalse("war längst vorbei", alarms.byId(once.id)!!.active)
        assertFalse(alarms.byId(off.id)!!.active)
        assertEquals("nichts davon ist hier verpasst", 0, missed())
        graph.settings.setMoved(null)
        graph.reschedule()
        assertNull("nur einmal melden", graph.settings.moved.value)
    }

    @Test fun verlorenesWeckenKommtEineMinuteSpaeter() = runBlocking {
        val alarm = alarms.save(Alarm(minutes = seven, days = AlarmPlan.EVERY_DAY))
        val seventh = time.at("2026-12-30T07:00")
        assertEquals(mapOf("wecker:CHECK/${alarm.id}/15000" to seventh + 15_000, "wecker:CHECK/${alarm.id}/60000" to seventh + 60_000), context.checks())
        time.pass("2026-12-30T07:01") // Um 7 Uhr kam nichts an.
        context.sendBroadcast(Intent(context, RescheduleReceiver::class.java).setAction(RescheduleReceiver.ACTION_CHECK))
        for (i in 1..200) if (context.stands().values.single() < time.now.toEpochMilli()) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10) }
        assertNotNull(alarms.ring(alarm.id))
        assertEquals("geklingelt: Das Netz gilt dem nächsten Tag", time.at("2026-12-31T07:01"), context.checks().values.max())
        alarms.setEnabled(alarm.id, false)
        assertTrue(context.checks().isEmpty())
    }

    @Test fun beimKlingelnAusgeschaltetKommtNichtVonSelbstWieder() = runBlocking {
        val alarm = alarms.save(Alarm(minutes = seven, days = AlarmPlan.EVERY_DAY))
        time.pass("2026-12-30T07:00")
        alarms.ring(alarm.id)
        alarms.setEnabled(alarm.id, false)
        alarms.unanswered(alarm.id, 10)
        assertTrue(context.stands().isEmpty())
        assertEquals(0, missed())
        alarms.snooze(alarm.id, 10)
        assertEquals("wer dann selbst „Schlummern“ tippt, wird geweckt", time.at("2026-12-30T07:10"), context.stands().values.single())
    }

    @Test fun umbenennenBehaeltDasSchlummern() = runBlocking {
        val alarm = alarms.save(Alarm(minutes = seven))
        time.pass("2026-12-30T07:00")
        alarms.ring(alarm.id)
        alarms.snooze(alarm.id, 10)
        alarms.save(alarms.byId(alarm.id)!!.copy(label = "Aufstehen"))
        assertEquals(time.at("2026-12-30T07:10"), context.stands().values.single())
    }

    @Test fun einmaligenBeimSchlummernUmbenennenKlingeltMorgenNicht() = runBlocking {
        val alarm = alarms.save(Alarm(minutes = seven))
        time.pass("2026-12-30T07:00")
        alarms.ring(alarm.id)
        alarms.snooze(alarm.id, 10)
        val named = alarms.save(alarms.byId(alarm.id)!!.copy(label = "Aufstehen"))
        assertEquals(time.at("2026-12-30T07:10"), context.stands().values.single())
        assertNull("sein Klingeln war heute", named.nextAt)
        val texts = de.reiswienudel.wecker.ui.TimeTexts
        assertEquals(context.getString(R.string.snoozing_then_off, texts.time(context, named.snoozeAt!!)), texts.rings(context, named, null))
        time.pass("2026-12-30T07:10")
        assertEquals("Aufstehen", alarms.ring(alarm.id)?.label)
        alarms.stopped(alarm.id)
        assertTrue(context.stands().isEmpty())
        alarms.save(alarms.byId(alarm.id)!!.copy(label = "Wieder"))
        assertEquals("danach schaltet Speichern ihn wie immer ein", time.at("2026-12-31T07:00"), context.stands().values.single())
    }

    @Test(timeout = 30_000) fun umzugStelltAuchWennEinTonHaengt() = runBlocking {
        graph.reschedule()
        alarms.save(Alarm(minutes = seven, days = AlarmPlan.EVERY_DAY, soundUri = "content://fremd/1", soundTitle = "Mein Lied"))
        context.forgetAlarms()
        graph.settings.installed = 1
        graph.sound = { Thread.sleep(60_000); true }
        graph.reschedule()
        assertEquals(time.at("2026-12-30T07:00"), context.stands().values.single())
    }

    @Test fun gleicherTimerLaeuftWiederAn() = runBlocking {
        repeat(120) {
            assertTrue("Nummer $it", graph.timers.add(300_000, "Tee", outside = true))
            graph.timers.reset(graph.timers.timers.first().single().id)
        }
        repeat(60) { graph.timers.add(1000L * (it + 1), "", outside = true) }
        assertEquals("fremde Apps bekommen nur die Hälfte", 50, graph.timers.timers.first().size)
        assertTrue("von Hand geht noch einer", graph.timers.add(7_000_000, ""))
    }

    @Test fun feiertagUndDochKlingeln() = runBlocking {
        time.pass("2026-12-31T08:00")
        val alarm = alarms.save(Alarm(minutes = seven, days = AlarmPlan.WORKDAYS, holidays = "NW"))
        assertEquals("Neujahr bleibt still", time.at("2027-01-04T07:00"), context.stands().values.single())
        alarms.setSkipped(alarm.id, false, alarm.nextAt)
        assertEquals("doch klingeln", time.at("2027-01-01T07:00"), context.stands().values.single())
        val named = alarms.save(alarms.byId(alarm.id)!!.copy(label = "Arbeit"))
        assertEquals("ein neuer Name ändert daran nichts", time.at("2027-01-01T07:00"), named.nextAt)
        context.forgetAlarms()
        time.reboot("2027-01-01T03:00")
        graph.reschedule()
        assertEquals("übersteht den Neustart", time.at("2027-01-01T07:00"), context.stands().values.single())
        alarms.setSkipped(alarm.id, true, alarms.byId(alarm.id)!!.nextAt)
        assertEquals(time.at("2027-01-04T07:00"), context.stands().values.single())
    }

    @Test fun spracheBekommtKeinenWeckerDerManchmalStillBleibt() = runBlocking {
        val shift = alarms.save(Alarm(minutes = seven, days = AlarmPlan.EVERY_DAY, weeks = 2, weekMask = 1))
        val asked = alarms.add(Alarm(minutes = seven, days = AlarmPlan.EVERY_DAY))!!
        assertTrue(asked.id != shift.id)
        assertEquals(time.at("2026-12-30T07:00"), asked.nextAt)
    }

    @Test fun zuletztBenutzteTimer() = runBlocking {
        for (minutes in listOf(3L, 5L, 8L, 5L, 12L)) graph.timers.add(minutes * 60_000, "")
        assertEquals(listOf(12L, 5L, 8L), graph.settings.recent.value.map { it / 60_000 })
        assertEquals("auch nach dem nächsten Start", graph.settings.recent.value, de.reiswienudel.wecker.settings.SettingsStore(context.createDeviceProtectedStorageContext()).recent.value)
    }

    @Test fun geloeschterKlingelnderTimerKommtStillZurueck() = runBlocking {
        graph.timers.add(60_000, "Tee")
        time.now = time.now.plusSeconds(60); time.elapsed += 60_000
        val ringing = graph.timers.ring(graph.timers.timers.first().single().id)!!
        graph.timers.delete(ringing)
        graph.timers.restore(ringing)
        assertEquals(de.reiswienudel.wecker.data.TimerState.IDLE, graph.timers.timers.first().single().state)
    }

    @Test fun auslassenMeintNurWasZuSehenWar() = runBlocking {
        val alarm = alarms.save(Alarm(minutes = seven, days = AlarmPlan.EVERY_DAY))
        time.pass("2026-12-30T07:00")
        alarms.setSkipped(alarm.id, true, alarm.nextAt)
        assertNotNull("genau jetzt fällig: klingelt noch", alarms.ring(alarm.id))
        alarms.stopped(alarm.id)
        alarms.setSkipped(alarm.id, true, alarm.nextAt)
        assertEquals("auf dem Bildschirm stand noch heute", time.at("2026-12-31T07:00"), context.stands().values.single())
    }

    @Test fun rueckgaengigNachDemKlingelnBleibtAn() = runBlocking {
        val alarm = alarms.save(Alarm(minutes = seven, days = AlarmPlan.EVERY_DAY))
        time.pass("2026-12-30T07:00")
        alarms.ring(alarm.id)
        alarms.snooze(alarm.id, 10)
        val onScreen = alarms.byId(alarm.id)!!
        time.pass("2026-12-30T07:10")
        alarms.ring(alarm.id)
        alarms.stopped(alarm.id)
        time.pass("2026-12-30T07:30")
        alarms.delete(onScreen)
        alarms.restore(onScreen)
        assertTrue(alarms.byId(alarm.id)!!.enabled)
        assertEquals(time.at("2026-12-31T07:00"), context.stands().values.single())
    }

    @Test fun langesKlingelnUndDannBeendetGehtWeiter() = runBlocking {
        val alarm = alarms.save(Alarm(minutes = seven))
        time.pass("2026-12-30T07:00")
        alarms.ring(alarm.id)
        time.pass("2026-12-30T07:20")
        assertNull(alarms.ring(alarm.id))
        assertEquals("kommt von selbst wieder", time.at("2026-12-30T07:25"), context.stands().values.single())
    }

    @Test fun auslassenEndetMitDerPause() = runBlocking {
        val alarm = alarms.save(Alarm(minutes = seven, days = AlarmPlan.EVERY_DAY))
        graph.pause(java.time.LocalDate.parse("2027-01-10"))
        alarms.setSkipped(alarm.id, true, alarms.byId(alarm.id)!!.nextAt)
        assertEquals(time.at("2027-01-12T07:00"), context.stands().values.single())
        graph.pause(null)
        assertNull(alarms.byId(alarm.id)!!.skipDay)
        assertEquals(time.at("2026-12-30T07:00"), context.stands().values.single())
    }

    @Test fun nachKlingelnOhneAntwortBleibtEineMeldung() = runBlocking {
        val alarm = alarms.save(Alarm(minutes = seven))
        time.pass("2026-12-30T07:00")
        for ((round, at) in listOf("2026-12-30T07:20", "2026-12-30T07:40").withIndex()) {
            assertNotNull("Klingeln ${round + 1}", alarms.ring(alarm.id))
            time.pass(at.replace(":20", ":10").replace(":40", ":30")) // zehn Minuten Klingeln
            alarms.unanswered(alarm.id, 10)
            assertEquals("noch nicht aufgegeben", 0, missed())
            context.forgetAlarms()
            time.reboot(at.replace(":20", ":15").replace(":40", ":35"))
            graph.reschedule()
            assertEquals("übersteht den Neustart", time.at(at), context.stands().values.single())
            time.pass(at)
        }
        assertNotNull("drittes Klingeln", alarms.ring(alarm.id))
        alarms.unanswered(alarm.id, 10)
        assertEquals(1, missed())
        assertNull(alarms.byId(alarm.id)!!.ringAt)
        assertFalse(alarms.byId(alarm.id)!!.active)
        assertTrue(context.stands().isEmpty())
    }

    @Test fun nachVerpasstemWeckerGibtEsMorgenWiederAlleVersuche() = runBlocking {
        val alarm = alarms.save(Alarm(minutes = seven, days = AlarmPlan.EVERY_DAY))
        time.pass("2026-12-30T07:00")
        repeat(3) {
            alarms.ring(alarm.id)
            alarms.unanswered(alarm.id, 10)
            alarms.byId(alarm.id)!!.snoozeAt?.let { time.now = java.time.Instant.ofEpochMilli(it) }
        }
        assertEquals(1, missed())
        assertEquals(0, alarms.byId(alarm.id)!!.tries)
        assertEquals(time.at("2026-12-31T07:00"), context.stands().values.single())
    }

    @Test fun schlummernBeendenLaesstMorgenStehen() = runBlocking {
        val alarm = alarms.save(Alarm(minutes = seven, days = AlarmPlan.EVERY_DAY))
        time.pass("2026-12-30T07:00")
        alarms.ring(alarm.id)
        alarms.snooze(alarm.id, 10)
        val until = de.reiswienudel.wecker.ui.TimeTexts.time(context, time.at("2026-12-30T07:10"))
        assertEquals(listOf(context.getString(R.string.snoozing_until, until)), titles())
        alarms.endSnooze(alarm.id)
        assertTrue("Mitteilung ist weg", titles().isEmpty())
        assertEquals(time.at("2026-12-31T07:00"), context.stands().values.single())
        assertTrue(alarms.byId(alarm.id)!!.enabled)
    }

    @Test fun timerNachNeustart() = runBlocking {
        graph.reschedule()
        graph.timers.add(3_600_000, "Brot")
        context.forgetAlarms()
        time.reboot("2026-12-29T22:20")
        graph.reschedule()
        assertEquals("noch 40 Minuten", time.elapsed + 2_400_000, context.stands().values.single())
    }
}
