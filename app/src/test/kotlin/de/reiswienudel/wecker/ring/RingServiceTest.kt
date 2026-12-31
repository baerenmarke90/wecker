// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.ring

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import de.reiswienudel.wecker.HauptActivity
import de.reiswienudel.wecker.TestTime
import de.reiswienudel.wecker.data.Alarm
import de.reiswienudel.wecker.data.SILENT
import de.reiswienudel.wecker.graph
import de.reiswienudel.wecker.stands
import de.reiswienudel.wecker.testGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaPlayer

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RingServiceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val time = TestTime("2026-12-29T22:00")
    private val graph = testGraph(time)
    private val service = Robolectric.buildService(RingService::class.java).create()

    /** Wie viele Töne die App in diesem Test begonnen hat. */
    private var players = 0
    init { ShadowMediaPlayer.setCreateListener { _, _ -> players++ } }

    @After fun end() { service.destroy() }

    private fun ring(id: Int) {
        RingService.start(context, RingKind.ALARM, id)
        service.get().onStartCommand(shadowOf(context as android.app.Application).nextStartedService, 0, 1)
    }

    private fun act(intent: Intent) {
        service.get().onStartCommand(intent, 0, 2)
        settle { RingState.items.value.isEmpty() && shadowOf(service.get()).isStoppedBySelf }
    }

    /** Gespeichert wird nebenher, darum kurz warten. */
    private fun settle(done: () -> Boolean) {
        repeat(200) {
            shadowOf(Looper.getMainLooper()).idle()
            if (done()) return
            Thread.sleep(10)
        }
        throw AssertionError("wird nicht fertig")
    }

    @Test fun zweiZurGleichenMinuteKlingelnZusammen() {
        val (a, b) = runBlocking { graph.alarms.save(Alarm(minutes = 420, label = "Aufstehen", soundUri = SILENT)) to graph.alarms.save(Alarm(minutes = 420, label = "Tablette")) }
        time.pass("2026-12-30T07:00")
        ring(a.id)
        val first = shadowOf(service.get()).lastForegroundNotificationId
        ring(b.id)
        assertNotEquals("neue Mitteilung, damit der Bildschirm wieder angeht", first, shadowOf(service.get()).lastForegroundNotificationId)
        assertEquals(listOf("Aufstehen", "Tablette"), RingState.items.value.map { it.label })
        val notification = shadowOf(service.get()).lastForegroundNotification
        assertNotNull("öffnet den Klingelbildschirm", notification.fullScreenIntent)
        assertEquals("Aufstehen, Tablette", notification.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(2, notification.actions.size)
        assertEquals("eigene Gruppe, sonst unterdrückt Android den Klingelbildschirm", RingNotifications.RINGING, notification.group)
        assertEquals(Notification.GROUP_ALERT_ALL, notification.groupAlertBehavior)

        act(RingService.snoozeIntent(context))
        runBlocking {
            assertEquals(time.at("2026-12-30T07:10"), graph.alarms.byId(a.id)!!.snoozeAt)
            assertEquals(time.at("2026-12-30T07:10"), graph.alarms.byId(b.id)!!.snoozeAt)
        }
    }

    /** Der Hauptthread wartet im Klingeldienst, während eine Eingabe aus dem Hauptthread gerade speichert. */
    @Test(timeout = 20_000) fun tippenGenauZurWeckzeitBlockiertDasKlingelnNicht() {
        val due = runBlocking { graph.alarms.save(Alarm(minutes = 420, soundUri = SILENT)) }
        val others = runBlocking { List(5) { graph.alarms.save(Alarm(minutes = 600 + it, days = 127)) } }
        time.pass("2026-12-30T07:00")
        val main = CoroutineScope(Dispatchers.Main)
        others.forEach { main.launch { graph.alarms.setEnabled(it.id, false) } }
        shadowOf(Looper.getMainLooper()).runOneTask() // Die erste Eingabe hat begonnen und ist noch nicht fertig.
        ring(due.id)
        assertEquals(1, RingState.items.value.size)
        settle { runBlocking { others.all { graph.alarms.byId(it.id)!!.enabled.not() } } }
    }

    /** Das zweite Netz kommt 15 Sekunden nach dem Wecker. Es darf ein laufendes Klingeln nicht neu beginnen und nach „Aus“ nichts mehr auslösen. */
    @Test fun netzStoertWederBeimKlingelnNochNachAus() {
        val alarm = runBlocking { graph.alarms.save(Alarm(minutes = 420, days = 127)) }
        val tomorrow = time.at("2026-12-31T07:00")
        time.pass("2026-12-30T07:00")
        ring(alarm.id)
        val first = players
        assertTrue("der Zähler zählt", first > 0)
        val since = runBlocking { graph.alarms.byId(alarm.id)!!.ringAt }
        time.now = time.now.plusSeconds(15)
        runBlocking { graph.reschedule() }
        ring(alarm.id) // Der langsame erste Auftrag und das Netz kommen beide an.
        assertEquals("ein Wecker, nicht zwei", 1, RingState.items.value.size)
        assertEquals("kein zweiter Ton", first, players)
        assertEquals("beginnt nicht von vorn", since, runBlocking { graph.alarms.byId(alarm.id)!!.ringAt })

        act(RingService.stopIntent(context))
        time.now = time.now.plusSeconds(45)
        runBlocking { graph.reschedule() }
        assertEquals("nach „Aus“ steht nur noch morgen", listOf(tomorrow), context.stands().values.toList())
        ring(alarm.id)
        assertTrue("und ein verspäteter Auftrag bleibt still", RingState.items.value.isEmpty())
    }

    /** Startet das Handy so langsam, dass das Netz vor dem ersten Auftrag kommt, klingelt es einmal. */
    @Test fun netzVorDemErstenAuftragKlingeltNurEinmal() {
        val alarm = runBlocking { graph.alarms.save(Alarm(minutes = 420)) }
        time.pass("2026-12-30T07:00")
        time.now = time.now.plusSeconds(15)
        runBlocking { graph.reschedule() }
        ring(alarm.id)
        val first = players
        assertTrue("der Zähler zählt", first > 0)
        ring(alarm.id)
        assertEquals(1, RingState.items.value.size)
        assertEquals(first, players)
        act(RingService.stopIntent(context))
        ring(alarm.id)
        assertTrue(RingState.items.value.isEmpty())
        assertTrue(context.stands().isEmpty())
    }

    @Test fun ausSchaltetDenEinmaligenAus() {
        val alarm = runBlocking { graph.alarms.save(Alarm(minutes = 420)) }
        time.pass("2026-12-30T07:00")
        ring(alarm.id)
        act(RingService.stopIntent(context))
        val after = runBlocking { graph.alarms.byId(alarm.id)!! }
        assertTrue(!after.active)
        assertNull(after.ringAt)
    }

    private fun drop(kind: RingKind, id: Int) {
        RingService.drop(context, kind, id)
        service.get().onStartCommand(shadowOf(context as android.app.Application).nextStartedService, 0, 2)
    }

    @Test fun inDerListeAusgeschaltetHoertEsAuf() {
        val alarm = runBlocking { graph.alarms.save(Alarm(minutes = 420)) }
        time.pass("2026-12-30T07:00")
        ring(alarm.id)
        assertTrue("solange er klingelt, steht der Schalter auf an", runBlocking { graph.alarms.byId(alarm.id)!!.active })
        drop(RingKind.ALARM, alarm.id)
        runBlocking { graph.alarms.setEnabled(alarm.id, false) }
        settle { RingState.items.value.isEmpty() && shadowOf(service.get()).isStoppedBySelf }
        assertTrue(!runBlocking { graph.alarms.byId(alarm.id)!!.active })
        assertTrue(context.stands().isEmpty())
        RingService.drop(context, RingKind.ALARM, alarm.id)
        assertNull("klingelt nichts, startet auch nichts", shadowOf(context as android.app.Application).nextStartedService)
    }

    @Test fun geloeschtKlingeltNurDerAndereWeiter() {
        val (a, b) = runBlocking { graph.alarms.save(Alarm(minutes = 420, label = "A")) to graph.alarms.save(Alarm(minutes = 420, label = "B", days = 127)) }
        time.pass("2026-12-30T07:00")
        ring(a.id)
        ring(b.id)
        drop(RingKind.ALARM, a.id)
        runBlocking { graph.alarms.delete(a) }
        assertEquals(listOf("B"), RingState.items.value.map { it.label })
        assertEquals("B", shadowOf(service.get()).lastForegroundNotification.extras.getString(Notification.EXTRA_TITLE))
        assertTrue(!shadowOf(service.get()).isStoppedBySelf)
        act(RingService.stopIntent(context))
        assertEquals("morgen steht", listOf(time.at("2026-12-31T07:00")), context.stands().values.toList())
    }

    @Test fun beendetSichNurWennKeinNeuerAuftragWartet() {
        val alarm = runBlocking { graph.alarms.save(Alarm(minutes = 420)) }
        time.pass("2026-12-30T07:00")
        ring(alarm.id)
        act(RingService.stopIntent(context))
        assertEquals("beendet wird nur bis zum letzten eigenen Auftrag", 2, shadowOf(service.get()).stopSelfResultId)
    }

    @Test fun klingeltEsFuehrtDasOeffnenDerAppZumKlingelbildschirm() {
        val app = context as android.app.Application
        val main = Robolectric.buildActivity(HauptActivity::class.java)
        RingState.add(RingItem(RingKind.ALARM, 1, "Arbeit"))
        main.setup()
        assertEquals(RingActivity::class.java.name, shadowOf(app).nextStartedActivity?.component?.className)
        RingState.clear()
        main.pause().stop().restart().start().resume()
        assertNull(shadowOf(app).nextStartedActivity)
        main.close()
    }

    @Test fun ohneMitteilungenOeffnetDieOffeneAppDenKlingelbildschirm() {
        val app = context as android.app.Application
        shadowOf(context.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(false)
        val main = Robolectric.buildActivity(HauptActivity::class.java).setup()
        assertNull(shadowOf(app).nextStartedActivity)
        RingState.add(RingItem(RingKind.TIMER, 1, "Tee"))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(RingActivity::class.java.name, shadowOf(app).nextStartedActivity?.component?.className)
        main.close()
    }

    @Test fun nichtFaelligKlingeltNichtUndBeendetSich() {
        val alarm = runBlocking { graph.alarms.save(Alarm(minutes = 420)) }
        ring(alarm.id)
        assertTrue(RingState.items.value.isEmpty())
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
    }

    /** Im Prozess der Sicherung gibt es keine [de.reiswienudel.wecker.WeckerApp]. */
    @Test fun waehrendDerSicherungKommtDieAppAnIhreWecker() {
        val inBackup = object : android.content.ContextWrapper(context) { override fun getApplicationContext(): Context = object : android.content.ContextWrapper(context) {} }
        assertTrue(inBackup.applicationContext !is de.reiswienudel.wecker.WeckerApp)
        val spare = inBackup.graph
        assertEquals("nur einer", spare, inBackup.graph)
        assertEquals("dieselben Einstellungen", graph.settings.settings.value, spare.settings.settings.value)
        assertTrue(runBlocking { spare.alarms.all() }.isEmpty())
    }

    @Test fun klingelbildschirmWartetAufDenDienstUndSchliesstDann() {
        val screen = Robolectric.buildActivity(RingActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2))
        assertTrue("der Dienst kommt nach einem Absturz etwas später", !screen.get().isFinishing)
        RingState.add(RingItem(RingKind.ALARM, 1, "Arbeit"))
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(5))
        assertTrue(!screen.get().isFinishing)
        RingState.clear()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("nach „Aus“ sofort zu", screen.get().isFinishing)
        screen.close()
        val empty = Robolectric.buildActivity(RingActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(5))
        assertTrue("klingelt nichts, bleibt er nicht stehen", empty.get().isFinishing)
        empty.close()
    }

    @Test fun nachEinemAbsturzKlingeltEsWeiter() {
        val alarm = runBlocking { graph.alarms.save(Alarm(minutes = 420)) }
        time.pass("2026-12-30T07:00")
        ring(alarm.id)
        RingState.clear() // Neuer Prozess: Der Speicher ist leer, die Datenbank nicht.
        time.pass("2026-12-30T07:01")
        ring(alarm.id)
        assertEquals(1, RingState.items.value.size)
    }
}
