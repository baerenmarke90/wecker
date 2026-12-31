// SPDX-License-Identifier: GPL-3.0-only
// Aus Fossify Clock (App.kt), Copyright der Mitwirkenden von Simple Mobile Tools und Fossify.
// Geändert ab dem 29.12.2026 für „Wecker“ von Reis wie Nudel: keine Dienste für Timer und Stoppuhr mehr, die Bausteine der App liegen hier an einer Stelle.
package de.reiswienudel.wecker

import android.app.Application
import android.content.Context
import android.media.RingtoneManager
import android.net.Uri
import android.util.Log
import de.reiswienudel.wecker.alarm.AlarmController
import de.reiswienudel.wecker.alarm.AlarmPlan
import de.reiswienudel.wecker.alarm.AlarmScheduler
import de.reiswienudel.wecker.calendar.CalendarSource
import de.reiswienudel.wecker.data.Alarm
import de.reiswienudel.wecker.data.WeckerDatabase
import de.reiswienudel.wecker.ring.RingItem
import de.reiswienudel.wecker.ring.RingKind
import de.reiswienudel.wecker.ring.RingNotifications
import de.reiswienudel.wecker.settings.Moved
import de.reiswienudel.wecker.settings.SettingsStore
import de.reiswienudel.wecker.stopwatch.StopwatchController
import de.reiswienudel.wecker.timer.TimerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import kotlinx.coroutines.withTimeoutOrNull

class WeckerApp : Application() {
    private var made: Graph? = null

    /** Entsteht beim ersten Zugriff. Tests setzen hier eine mit eigener Uhr ein. */
    var graph: Graph
        @Synchronized get() = made ?: Graph(this).also { made = it }
        @Synchronized set(value) { made = value }

    override fun onCreate() {
        super.onCreate()
        graph.notifications.createChannels()
    }
}

/**
 * Während Android die App sichert, startet es sie ohne [WeckerApp], nur mit einer gewöhnlichen `Application`. Wird genau dann ein Wecker fällig, muss er
 * trotzdem klingeln. Am Emulator gesehen: Ohne diesen Ersatz stürzte der Klingeldienst ab, und der Wecker kam erst nach 15 Sekunden.
 */
val Context.graph: Graph get() = (applicationContext as? WeckerApp)?.graph ?: synchronized(Graph) { Graph.spare ?: Graph(applicationContext).also { Graph.spare = it } }

/** Alle Bausteine der App. Nichts davon darf den Speicher anfassen, der erst nach dem Entsperren offen ist. */
class Graph(private val context: Context, val time: Time = DeviceTime(context), database: WeckerDatabase? = null) {
    private val early = context.createDeviceProtectedStorageContext()
    private val db = database ?: WeckerDatabase.open(early)

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val settings = SettingsStore(early)
    val notifications = RingNotifications(context)
    val scheduler = AlarmScheduler(context)
    val alarms = AlarmController(db.alarms(), scheduler, notifications, time, pause = { settings.settings.value.pausedUntil }, dawn = { settings.settings.value.dawnMinutes })
    val timers = TimerController(db.timers(), scheduler, notifications, time, settings::used)
    val stopwatch = StopwatchController(settings, notifications, time)

    val calendar = CalendarSource(context, scope)

    /** Der Wecker, für den es zuletzt hell wurde, in Millisekunden seit 1970. Nur im Speicher: Geht es verloren, wird es höchstens einmal mehr hell. */
    @Volatile var dawnFor = 0L

    private val one = Mutex()

    /** In Tests ersetzt. */
    internal var sound: (Alarm) -> Boolean = ::hasSound

    /** Gibt es diesen Ton hier? Die Nummern der Töne sind auf jedem Handy andere, darum zählt auch der Name. */
    private fun hasSound(alarm: Alarm): Boolean = runCatching {
        val uri = Uri.parse(alarm.soundUri)
        context.contentResolver.openAssetFileDescriptor(uri, "r").use { it != null } && RingtoneManager.getRingtone(context, uri)?.getTitle(context) == alarm.soundTitle
    }.getOrDefault(false)

    /** Stellt alles neu: nach Neustart, Update, verstellter Uhr, neuer Zeitzone und beim Öffnen der App. Mehrfach aufrufen schadet nicht.
     * [replaced]: Android hat die App für ein Update beendet. Wie nach einem Neustart kann das ein Klingeln unterbrochen haben. */
    suspend fun reschedule(replaced: Boolean = false) = one.withLock {
        val installed = context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime
        if (settings.installed != 0L && settings.installed != installed) {
            // Hängt die App, die einen Ton liefert, werden die Wecker trotzdem gestellt. Der Aufruf lässt sich nicht abbrechen, darum läuft er für sich.
            val sounds = scope.async(Dispatchers.IO) { runCatching { alarms.sounds(sound) }.getOrDefault(emptyMap()) }
            val (count, lost) = alarms.moved(withTimeoutOrNull(SOUNDS) { sounds.await() }.orEmpty())
            timers.moved()
            stopwatch.reset()
            settings.boot = time.clocks().boot
            settings.setMoved(Moved(count, lost))
        }
        settings.installed = installed
        val boot = time.clocks().boot
        val restarted = replaced || settings.boot != boot
        alarms.reschedule(restarted)
        timers.reschedule(restarted)
        stopwatch.align()
        settings.boot = boot
        planNight()
    }

    /** Stellt den nächsten Gute-Nacht-Blick. War das Handy zu der Zeit aus, fällt er einmal weg. */
    fun planNight() {
        val now = settings.settings.value
        if (!now.night) notifications.endNight()
        runCatching { scheduler.night(if (now.night) AlarmPlan.next(now.nightAt, AlarmPlan.EVERY_DAY, null, time.now(), time.zone()).toInstant().toEpochMilli() else null) }
            .onFailure { Log.w("Wecker", "Gute-Nacht-Blick lässt sich nicht stellen", it) }
    }

    /** Urlaubspause bis einschließlich [until], `null` beendet sie. Beim System steht danach gleich das erste Klingeln nach der Pause, sie muss also nicht erst enden. */
    suspend fun pause(until: LocalDate?) {
        settings.update { it.copy(pausedUntil = until?.toEpochDay()) }
        alarms.replan()
    }

    /** Ersatz, wenn der Klingeldienst nicht starten darf: Die Mitteilung klingelt selbst, bis jemand sie antippt oder wegwischt. */
    suspend fun ringByNotification(kind: RingKind, id: Int) {
        val item = when (kind) {
            RingKind.ALARM -> alarms.ring(id)?.let { RingItem(it) }.also { alarms.stopped(id) }
            RingKind.TIMER -> timers.ring(id)?.let { RingItem(it) }?.also { timers.reset(id) }
        }
        if (item != null) notifications.loud(item, settings.settings.value.limitMinutes * 60_000L)
    }

    companion object {
        private const val SOUNDS = 5_000L

        /** Nur im Prozess der Sicherung, siehe [graph]. */
        internal var spare: Graph? = null
    }
}
