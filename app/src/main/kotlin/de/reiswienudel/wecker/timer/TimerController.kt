// SPDX-License-Identifier: GPL-3.0-only
// Aus Fossify Clock (helpers/TimerHelper.kt und App.kt), Copyright der Mitwirkenden von Simple Mobile Tools und Fossify.
// Geändert ab dem 29.12.2026 für „Wecker“ von Reis wie Nudel: das Ende steht beim System, ein laufender Timer braucht weder die App noch einen Dienst.
package de.reiswienudel.wecker.timer

import android.util.Log
import de.reiswienudel.wecker.Time
import de.reiswienudel.wecker.alarm.AlarmPlan
import de.reiswienudel.wecker.alarm.AlarmScheduler
import de.reiswienudel.wecker.data.Timer
import de.reiswienudel.wecker.data.TimerDao
import de.reiswienudel.wecker.data.TimerState
import de.reiswienudel.wecker.ring.RingKind
import de.reiswienudel.wecker.ring.RingNotifications
import de.reiswienudel.wecker.ring.RingState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class TimerController(
    private val dao: TimerDao,
    private val scheduler: AlarmScheduler,
    private val notifications: RingNotifications,
    private val time: Time,
    /** Merkt sich eine benutzte Dauer für die Knöpfe über der Liste. */
    private val used: (Long) -> Unit = {},
) {
    private val lock = Mutex()

    /**
     * Nie im Hauptthread: Dort wartet der Klingeldienst auf den Wecker. Hielte ihn dann eine Eingabe fest, die selbst erst im Hauptthread weiterkäme,
     * stünde beides, und es klingelte nicht. Und nie abgebrochen: Schließt jemand die Seite, wird trotzdem fertig gestellt.
     */
    private suspend fun <T> alone(block: suspend () -> T): T = withContext(Dispatchers.Default + NonCancellable) { lock.withLock { block() } }

    val timers: Flow<List<Timer>> = dao.watch()

    /** Legt einen Timer an und startet ihn. `false`, wenn schon [MOST] da sind: Android nimmt von einer App nur 500 Einträge, und die Wecker brauchen ihren Platz. */
    suspend fun add(length: Long, label: String, outside: Boolean = false): Boolean = alone {
        val all = dao.all()
        // Den gleichen gibt es schon und er steht: Der läuft los. Sonst wäre die Liste nach hundertmal „Timer 5 Minuten“ voll.
        all.firstOrNull { it.state == TimerState.IDLE && it.length == length && it.label == label }?.let { used(length); store(TimerPlan.start(it, time.clocks())); return@alone true }
        if (all.size >= if (outside) MOST_OUTSIDE else MOST) return@alone false
        val timer = TimerPlan.start(Timer(length = length, label = label), time.clocks())
        show(timer.copy(id = dao.insert(timer).toInt()))
        used(length)
        true
    }

    suspend fun start(id: Int) = change(id) {
        if (it.state == TimerState.IDLE) used(it.length)
        TimerPlan.start(it, time.clocks())
    }

    suspend fun pause(id: Int) = change(id) { TimerPlan.pause(it, time.clocks()) }

    /** Zurück auf Anfang, auch nach dem Klingeln. */
    suspend fun reset(id: Int) = change(id, TimerPlan::reset)

    suspend fun delete(timer: Timer) = alone {
        show(TimerPlan.reset(timer))
        dao.delete(timer)
    }

    /** Einer, der beim Löschen klingelte, kommt still zurück: Der Klingeldienst kennt ihn nicht mehr. */
    suspend fun restore(timer: Timer) = alone {
        val back = if (timer.state == TimerState.RINGING) TimerPlan.reset(timer) else timer
        dao.insert(back)
        show(back)
    }

    /** Wie beim Wecker: der Timer, wenn er jetzt klingeln soll. */
    suspend fun ring(id: Int): Timer? = alone {
        val timer = dao.byId(id) ?: return@alone null
        when {
            timer.state == TimerState.RINGING -> timer
            timer.state == TimerState.RUNNING && TimerPlan.left(timer, time.clocks()) < TOLERANCE -> timer.copy(state = TimerState.RINGING).also { store(it) }
            else -> { show(timer); null }
        }
    }

    /** Timer vom alten Handy laufen hier nicht weiter. */
    suspend fun moved() = alone { for (timer in dao.all()) store(TimerPlan.reset(timer)) }

    suspend fun reschedule(restarted: Boolean) = alone {
        val now = time.clocks()
        for (timer in dao.all()) {
            val over = timer.state == TimerState.RUNNING && timer.boot != now.boot && now.wall - timer.endAt > AlarmPlan.LATE
            val cut = restarted && timer.state == TimerState.RINGING && !RingState.has(RingKind.TIMER, timer.id)
            if (over || cut) {
                notifications.missed(timer, timer.endAt)
                store(TimerPlan.reset(timer))
            } else {
                runCatching { store(TimerPlan.aligned(timer, now)) }.onFailure { Log.e("Wecker", "Timer ${timer.id} lässt sich nicht stellen", it) }
            }
        }
    }

    private suspend fun change(id: Int, how: (Timer) -> Timer) {
        alone { dao.byId(id)?.let { store(how(it)) } }
    }

    private suspend fun store(timer: Timer) {
        dao.update(timer)
        show(timer)
    }

    /** Eintrag beim System und Mitteilung mit der Restzeit, beides nur, solange er läuft. */
    private fun show(timer: Timer) {
        if (timer.state == TimerState.RUNNING) scheduler.timer(timer.id, timer.endElapsed) else scheduler.cancel(RingKind.TIMER, timer.id)
        notifications.running(timer)
    }

    private companion object {
        /** Das System darf minimal früher wecken. */
        const val TOLERANCE = 1_000L
        const val MOST = 100

        /** Für Sprache und andere Apps. Der Rest bleibt für Timer von Hand, damit keine fremde App die Liste sperren kann. */
        const val MOST_OUTSIDE = 50
    }
}
