// SPDX-License-Identifier: GPL-3.0-only
// Aus Fossify Clock (helpers/AlarmController.kt), Copyright der Mitwirkenden von Simple Mobile Tools und Fossify.
// Geändert ab dem 29.12.2026 für „Wecker“ von Reis wie Nudel: alles nacheinander statt nebenläufig, Schlummern und Klingeln stehen in der Datenbank, verpasste Wecker werden gemeldet.
package de.reiswienudel.wecker.alarm

import android.util.Log
import de.reiswienudel.wecker.Time
import de.reiswienudel.wecker.data.Alarm
import de.reiswienudel.wecker.data.AlarmDao
import de.reiswienudel.wecker.data.SILENT
import de.reiswienudel.wecker.ring.RingKind
import de.reiswienudel.wecker.ring.RingNotifications
import de.reiswienudel.wecker.ring.RingState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant

/**
 * Alles, was mit Weckern geschieht. Jede Änderung läuft allein ([lock]): Sonst könnte ein Wecker, den jemand gerade ausschaltet,
 * durch ein gleichzeitiges Schlummern wieder angehen.
 */
class AlarmController(
    private val dao: AlarmDao,
    private val scheduler: AlarmScheduler,
    private val notifications: RingNotifications,
    private val time: Time,
    /** Letzter Tag der Urlaubspause, sonst `null`. */
    private val pause: () -> Long? = { null },
    /** So viele Minuten vor dem Wecken wird der Bildschirm hell, 0 heißt gar nicht. */
    private val dawn: () -> Int = { 0 },
) {
    private val lock = Mutex()

    /**
     * Nie im Hauptthread: Dort wartet der Klingeldienst auf den Wecker. Hielte ihn dann eine Eingabe fest, die selbst erst im Hauptthread weiterkäme,
     * stünde beides, und es klingelte nicht. Und nie abgebrochen: Schließt jemand die Seite, wird trotzdem fertig gestellt.
     */
    private suspend fun <T> alone(ringing: Boolean = false, block: suspend () -> T): T = withContext(Dispatchers.Default + NonCancellable) { lock.withLock { block().also { if (!ringing) light() } } }

    /** Wie [alone], wenn jemand selbst etwas ändert. */
    private suspend fun <T> edit(block: suspend () -> T): T = alone { block() }.also { notifications.endNight() }

    /** Stellt nach jeder Änderung das nächste Hellwerden. Es ist nur Beiwerk: Klappt es nicht, steht der Wecker trotzdem. */
    private suspend fun light() {
        runCatching {
            val lead = dawn() * 60_000L
            val now = time.now().toEpochMilli()
            scheduler.dawn(if (lead == 0L) null else dao.all().filter { it.enabled }.mapNotNull { it.nextAt?.minus(lead) }.filter { it > now }.minOrNull())
        }.onFailure { Log.w("Wecker", "Hellwerden lässt sich nicht stellen", it) }
    }

    /** Nach dem Umstellen von „Vorher heller werden“. */
    suspend fun planDawn() = alone {}

    /** Der Wecker, für den es jetzt hell werden soll. `null`, wenn er inzwischen aus oder verstellt ist. */
    suspend fun dawning(): Alarm? {
        val now = time.now().toEpochMilli()
        return dao.all().filter { it.enabled && it.nextAt != null && it.nextAt - now in 1..dawn() * 60_000L }.minByOrNull { it.nextAt!! }
    }

    val alarms: Flow<List<Alarm>> = dao.watch()

    suspend fun byId(id: Int): Alarm? = dao.byId(id)

    suspend fun all(): List<Alarm> = dao.all()

    /** Speichert und schaltet ein. Liefert den Wecker mit seinem nächsten Klingeln. */
    suspend fun save(alarm: Alarm): Alarm = edit {
        // Wer nur den Namen ändert, will „Morgen nicht“ behalten. Mit neuer Uhrzeit oder neuen Tagen ist es ein neuer Plan, und der klingelt.
        val stored = dao.byId(alarm.id)
        val old = stored?.takeIf {
            it.enabled && it.repeats && it.minutes == alarm.minutes && it.days == alarm.days && it.holidays == alarm.holidays && it.weeks == alarm.weeks && it.weekMask == alarm.weekMask
        }
        // Auch ein laufendes Schlummern bleibt, solange die Uhrzeit dieselbe ist: Wer im Bett den Namen ändert, will trotzdem geweckt werden.
        val sleeping = stored != null && stored.minutes == alarm.minutes && (stored.snoozeAt ?: 0) > time.now().toEpochMilli()
        // Ein einmaliger hat dann sein Klingeln hinter sich. Mit einem neuen Namen allein soll er nicht morgen noch einmal kommen.
        if (stored != null && !stored.enabled && !stored.repeats && !alarm.repeats && stored.minutes == alarm.minutes && stored.date == alarm.date && (sleeping || RingState.has(RingKind.ALARM, stored.id))) {
            return@edit alarm.copy(enabled = false, day = null, nextAt = null, skipDay = null, snoozeAt = stored.snoozeAt, ringAt = stored.ringAt, tries = stored.tries).also { store(it) }
        }
        val on = AlarmPlan.on(alarm.copy(skipDay = old?.skipDay, ringDay = old?.ringDay), time.now(), time.zone(), pause()).let { if (stored != null && sleeping) it.copy(snoozeAt = stored.snoozeAt, tries = stored.tries) else it }
        if (on.id == 0) on.copy(id = dao.insert(on).toInt()).also(::schedule) else on.also { store(it) }
    }

    /**
     * Ein Wecker von außen, etwa vom Sprachassistenten. Gibt es genau diesen schon, wird er eingeschaltet, statt ihn ein zweites Mal anzulegen.
     * Bestehende werden sonst nie verändert. `null`, wenn schon [MOST] da sind: Eine fremde App soll die Liste nicht fluten können.
     */
    suspend fun add(alarm: Alarm): Alarm? = edit {
        val all = dao.all()
        val twins = all.filter {
            it.minutes == alarm.minutes && it.days == alarm.days && it.date == null && it.holidays == null && it.weeks == 0 && it.label == alarm.label && it.soundUri == alarm.soundUri && it.vibrate == alarm.vibrate
        }
        val ready = twins.firstOrNull { it.enabled && AlarmPlan.skipping(it, time.now(), time.zone()) == null }
        // Einer, der gerade klingelt oder schlummert, bleibt unberührt. Dann kommt ein zweiter dazu.
        val idle = twins.firstOrNull { it.snoozeAt == null && it.ringAt == null }
        when {
            // Auch wenn er schon an ist, wird er noch einmal gestellt: Nach „Beenden erzwingen“ oder auf einem neuen Handy weiß das System nichts von ihm.
            ready != null -> ready.also(::schedule)
            idle != null -> AlarmPlan.on(idle.copy(skipDay = null), time.now(), time.zone(), pause()).also { store(it) }
            all.size >= MOST -> null
            else -> AlarmPlan.on(alarm, time.now(), time.zone(), pause()).let { on -> on.copy(id = dao.insert(on).toInt()) }.also(::schedule)
        }
    }

    suspend fun setEnabled(id: Int, enabled: Boolean): Alarm? = change(id, notifications::endNight) { if (enabled) AlarmPlan.on(it.copy(skipDay = null, ringDay = null), time.now(), time.zone(), pause()) else AlarmPlan.off(it) }

    /**
     * „Morgen nicht“ und zurück, auch „Doch klingeln“ an einem Feiertag. [shown] ist der Zeitpunkt, der auf dem Bildschirm stand: Hat es inzwischen geklingelt, meinte der Tipp nicht den nächsten Tag.
     * Was gerade fällig ist, klingelt in jedem Fall noch.
     */
    suspend fun setSkipped(id: Int, skipped: Boolean, shown: Long?): Alarm? = change(id, notifications::endNight) {
        when {
            it.nextAt != shown || AlarmPlan.due(it, time.now()) != Due.NOT_YET -> it
            skipped -> AlarmPlan.skipped(it, time.now(), time.zone(), pause())
            else -> AlarmPlan.holiday(it, time.now(), time.zone(), pause())?.let { day -> AlarmPlan.ringing(it, day, time.now(), time.zone(), pause()) }
                ?: AlarmPlan.unskipped(it, time.now(), time.zone(), pause())
        }
    }

    /** Liefert den Wecker, wie er zuletzt war, für „Rückgängig“. Was der Bildschirm kennt, kann älter sein. */
    suspend fun delete(alarm: Alarm): Alarm = edit {
        val last = dao.byId(alarm.id) ?: alarm
        scheduler.cancel(RingKind.ALARM, alarm.id)
        notifications.snoozing(alarm.copy(snoozeAt = null))
        dao.delete(alarm)
        last
    }

    /** „Rückgängig“ nach dem Löschen, mit derselben Nummer. */
    suspend fun restore(alarm: Alarm) = edit {
        val now = time.now()
        val snooze = alarm.snoozeAt?.takeIf { it > now.toEpochMilli() }
        val again = AlarmPlan.planned(alarm.copy(ringAt = null, snoozeAt = snooze), now, time.zone(), pause())
        // Lag sein Tag inzwischen hinter uns, kommt er ausgeschaltet zurück.
        val back = if (AlarmPlan.due(again, now) == Due.MISSED) AlarmPlan.off(again) else again
        dao.insert(back)
        schedule(back)
    }

    /**
     * Der Eintrag beim System ist abgelaufen. Liefert den Wecker, wenn er jetzt klingeln soll. Sonst `null`: gelöscht, ausgeschaltet,
     * inzwischen verstellt oder viel zu spät. Der nächste Zeitpunkt steht danach in jedem Fall.
     */
    suspend fun ring(id: Int): Alarm? = alone(ringing = true) { // Hell werden kann später gestellt werden, spätestens nach „Aus“.
        val alarm = dao.byId(id) ?: return@alone null
        val now = time.now()
        when (AlarmPlan.due(alarm, now)) {
            Due.NOW -> AlarmPlan.ringing(alarm, now, time.zone(), pause()).also { store(it) }
            Due.MISSED -> { miss(alarm); null }
            // Der Klingeldienst wurde beendet und startet neu: weiterklingeln.
            Due.NOT_YET -> when (AlarmPlan.interrupted(alarm, now)) {
                Due.NOW -> alarm.also(::schedule)
                // Es klingelte schon länger, als [AlarmPlan.LATE] erlaubt. Dann geht es weiter, als hätte niemand reagiert.
                Due.MISSED -> { giveUp(alarm, AGAIN); null }
                Due.NOT_YET -> { schedule(alarm); null }
            }
        }
    }

    suspend fun stopped(id: Int) { change(id, how = AlarmPlan::stopped) }

    suspend fun snooze(id: Int, minutes: Int) { change(id) { AlarmPlan.snoozed(it, time.now(), minutes) } }

    /** Niemand hat reagiert, das Klingeln hörte von selbst auf. Es kommt noch [AlarmPlan.TRIES] Mal nach [minutes] wieder, erst dann ist der Wecker verpasst. */
    suspend fun unanswered(id: Int, minutes: Int) {
        alone {
            val alarm = dao.byId(id) ?: return@alone
            // Beim Klingeln ausgeschaltet: Dann kommt er nicht von selbst wieder. „Schlummern“ von Hand gilt dagegen immer.
            if (alarm.ringAt == null && !alarm.enabled) store(AlarmPlan.stopped(alarm)) else giveUp(alarm, minutes)
        }
    }

    private suspend fun giveUp(alarm: Alarm, minutes: Int) {
        val again = AlarmPlan.retried(alarm, time.now(), minutes)
        if (again == null) notifications.missed(alarm, alarm.ringAt ?: time.now().toEpochMilli())
        store(again ?: AlarmPlan.stopped(alarm))
    }

    /** „Beenden“ während des Schlummerns. */
    suspend fun endSnooze(id: Int): Alarm? = change(id, notifications::endNight, AlarmPlan::awake)

    /** Die Urlaubspause hat sich geändert. Was gerade jetzt fällig ist, bleibt stehen und klingelt noch. */
    suspend fun replan() = edit {
        for (alarm in dao.all()) if (alarm.enabled && alarm.repeats && AlarmPlan.due(alarm, time.now()) == Due.NOT_YET) each(alarm) {
            val natural = AlarmPlan.planned(alarm.copy(skipDay = null, nextAt = null), time.now(), time.zone(), pause())
            // „Morgen nicht“ meint genau das nächste Klingeln. Ist das durch die Pause ein anderes, gilt es nicht mehr.
            val skips = alarm.skipDay != null && natural.nextAt?.let { Instant.ofEpochMilli(it).atZone(time.zone()).toLocalDate().toEpochDay() } == alarm.skipDay
            store(if (skips) AlarmPlan.planned(alarm.copy(nextAt = null), time.now(), time.zone(), pause()) else natural)
        }
    }

    /** Vor dem Umzug und ohne Sperre: Eine fremde App liefert die Töne und kann dabei hängen. */
    suspend fun sounds(sound: (Alarm) -> Boolean): Map<Int, Boolean> = dao.all().associate { it.id to (it.soundUri == null || it.soundUri == SILENT || sound(it)) }

    /**
     * Die Daten kommen von einem anderen Handy. Beim System steht hier noch nichts, und was dort gerade klingelte oder schlummerte, gilt nicht mehr.
     * [sounds] kommt von [sounds] und sagt je Wecker, ob es seinen eigenen Ton hier gibt; sonst gilt der Weckton des Handys. Fehlt die Auskunft, bleibt der Ton
     * eingetragen, und beim Klingeln gibt es Ersatz. Liefert die Zahl der gestellten Wecker und ob Töne fehlten.
     */
    suspend fun moved(sounds: Map<Int, Boolean>): Pair<Int, Boolean> = alone {
        val now = time.now()
        var lost = false
        val all = dao.all().map { old ->
            val known = sounds[old.id] ?: true
            if (!known) lost = true
            val clean = old.copy(ringAt = null, snoozeAt = null, tries = 0, soundUri = if (known) old.soundUri else null, soundTitle = if (known) old.soundTitle else null)
            val planned = AlarmPlan.planned(clean, now, time.zone(), pause())
            // Einmalige, deren Zeit inzwischen vorbei ist, bleiben aus, statt an einem anderen Tag zu klingeln.
            val over = !old.repeats && old.enabled && (old.nextAt == null || old.nextAt <= now.toEpochMilli())
            (if (over || AlarmPlan.due(planned, now) != Due.NOT_YET) AlarmPlan.off(clean) else planned).also { store(it) }
        }
        all.count { it.active } to lost
    }

    /** [restarted]: Das Handy war aus. Nur dann kann ein Klingeln unterbrochen worden sein. */
    suspend fun reschedule(restarted: Boolean) = alone {
        val now = time.now()
        for (alarm in dao.all()) each(alarm) {
            var current = alarm
            if (restarted && alarm.ringAt != null && !RingState.has(RingKind.ALARM, alarm.id)) {
                current = alarm.copy(ringAt = null)
                if (AlarmPlan.interrupted(alarm, now) == Due.NOW) current = current.copy(snoozeAt = now.toEpochMilli())
                else notifications.missed(alarm, alarm.ringAt)
            }
            when (AlarmPlan.due(current, now)) {
                Due.NOT_YET -> {
                    val planned = AlarmPlan.planned(current, now, time.zone(), pause())
                    // Ein Wecker für einen bestimmten Tag kann durch die neue Zeitzone gerade verpasst sein. Dann sagt es die App.
                    if (AlarmPlan.due(planned, now) == Due.MISSED) miss(planned) else store(planned)
                }
                // Nur stellen: Das System ruft gleich zurück, und von dort darf der Klingeldienst starten.
                Due.NOW -> store(current)
                Due.MISSED -> miss(current)
            }
        }
    }

    /** Lässt sich einer nicht stellen, kommen die anderen trotzdem dran. */
    private suspend fun each(alarm: Alarm, what: suspend () -> Unit) {
        try {
            what()
        } catch (e: Exception) {
            Log.e("Wecker", "Wecker ${alarm.id} lässt sich nicht stellen", e)
        }
    }

    private suspend fun miss(alarm: Alarm) {
        notifications.missed(alarm, alarm.triggerAt ?: return)
        store(AlarmPlan.passed(alarm, time.now(), time.zone(), pause()))
    }

    private suspend fun change(id: Int, then: () -> Unit = {}, how: (Alarm) -> Alarm): Alarm? = alone {
        dao.byId(id)?.let { how(it) }?.also { store(it) }
    }.also { then() }

    private suspend fun store(alarm: Alarm) {
        dao.update(alarm)
        schedule(alarm)
    }

    private fun schedule(alarm: Alarm) {
        notifications.snoozing(alarm)
        val at = alarm.triggerAt
        if (at == null) scheduler.cancel(RingKind.ALARM, alarm.id) else scheduler.alarm(alarm.id, maxOf(at, time.now().toEpochMilli() + 1))
    }

    private companion object {
        const val MOST = 100

        /** Minuten bis zum nächsten Versuch, wenn der Klingeldienst mittendrin beendet wurde. */
        const val AGAIN = 5
    }
}
