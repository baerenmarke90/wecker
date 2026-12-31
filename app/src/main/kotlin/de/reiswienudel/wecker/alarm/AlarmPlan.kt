// SPDX-License-Identifier: GPL-3.0-only
// Aus Fossify Clock (helpers/Constants.kt, getTimeOfNextAlarm), Copyright der Mitwirkenden von Simple Mobile Tools und Fossify.
// Geändert ab dem 29.12.2026 für „Wecker“ von Reis wie Nudel: java.time statt Calendar, Regeln für Zeitumstellung, Zeitzone, Schlummern und verpasste Wecker.
package de.reiswienudel.wecker.alarm

import de.reiswienudel.wecker.data.Alarm
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Was mit einem Wecker gerade zu tun ist. */
enum class Due { NOT_YET, NOW, MISSED }

/** Wann welcher Wecker klingelt. Nur Rechnen, ohne Android, damit sich jede Regel testen lässt. */
object AlarmPlan {
    const val EVERY_DAY = 0b1111111
    const val WORKDAYS = 0b0011111
    const val WEEKEND = 0b1100000

    /** So viel zu spät darf ein Wecker noch klingeln, etwa weil das Handy gerade neu startet. Danach gilt er als verpasst. */
    const val LATE = 15 * 60_000L

    /** So oft klingelt ein Wecker von selbst noch einmal, wenn niemand reagiert. */
    const val TRIES = 2

    /** So lang darf ein Schichtplan sein. */
    const val MOST_WEEKS = 6

    fun bit(day: DayOfWeek): Int = 1 shl (day.value - 1)

    /**
     * Das nächste Klingeln nach [after]. Mit [days] = 0 einmalig: am Tag [day], wenn der Zeitpunkt noch kommt, sonst heute oder morgen.
     * Wiederkehrende Wecker lassen den Tag [skipDay] aus und alle Tage bis einschließlich [pausedUntil], der Urlaubspause. Einmalige gelten immer:
     * Wer für den Urlaub einen Wecker stellt, will geweckt werden. [rings] schließt weitere Tage aus, für Feiertage und Schichtplan.
     */
    fun next(
        minutes: Int, days: Int, day: Long?, after: Instant, zone: ZoneId, skipDay: Long? = null, pausedUntil: Long? = null, rings: (LocalDate) -> Boolean = { true },
    ): ZonedDateTime {
        val time = LocalTime.of(minutes / 60, minutes % 60)
        if (days == 0 && day != null) {
            val fixed = at(LocalDate.ofEpochDay(day), time, after, zone)
            if (fixed.toInstant() > after) return fixed
        }
        val today = after.atZone(zone).toLocalDate()
        val first = if (days == 0 || pausedUntil == null) today else maxOf(today, LocalDate.ofEpochDay(pausedUntil).plusDays(1))
        // Gut zwei Jahre: Ein Wochentag alle sechs Wochen, und der fällt mehrmals auf einen Feiertag. Meist ist nach ein paar Tagen Schluss.
        return (0L..800L).asSequence()
            .map { first.plusDays(it) }
            .filter { days == 0 || days and bit(it.dayOfWeek) != 0 && it.toEpochDay() != skipDay && rings(it) }
            .map { at(it, time, after, zone) }
            .firstOrNull { it.toInstant() > after }
            // Lieber an einem falschen Tag klingeln als nie.
            ?: next(minutes, days, day, after, zone, skipDay, pausedUntil)
    }

    /** Das nächste Klingeln dieses Weckers mit Schichtplan und, wenn [free] nicht `false` ist, Feiertagen. */
    private fun next(alarm: Alarm, day: Long?, after: Instant, zone: ZoneId, skipDay: Long?, pausedUntil: Long?, free: Boolean = true): ZonedDateTime =
        next(alarm.minutes, alarm.days, day, after, zone, skipDay, pausedUntil) { inWeek(alarm, it) && !(free && silent(alarm, it)) }

    /** Die wievielte Woche im Schichtplan, von 0 an. Gezählt wird ab einem festen Montag (5. Januar 1970), so braucht der Plan keinen eigenen Anfang. */
    fun week(date: LocalDate, weeks: Int): Int = Math.floorMod(Math.floorDiv(date.toEpochDay() - 4, 7L), weeks.toLong()).toInt()

    /** Klingelt er nach dem Schichtplan in dieser Woche? Ein Plan ohne eine einzige Woche gilt nicht. */
    private fun inWeek(alarm: Alarm, date: LocalDate): Boolean {
        val mask = alarm.weekMask and ((1 shl alarm.weeks.coerceIn(0, MOST_WEEKS)) - 1)
        return alarm.weeks < 2 || mask == 0 || mask and (1 shl week(date, alarm.weeks)) != 0
    }

    /** Die Wochen ab [today], in denen er klingelt: die laufende zuerst. */
    fun weeksFrom(today: LocalDate, weeks: Int, mask: Int): List<Boolean> = List(weeks) { mask and (1 shl week(today.plusWeeks(it.toLong()), weeks)) != 0 }

    /** Umgekehrt: aus den angetippten Wochen ab [today] die Bits für die Datenbank. */
    fun weekMask(today: LocalDate, rings: List<Boolean>): Int =
        rings.foldIndexed(0) { i, mask, on -> if (on) mask or (1 shl week(today.plusWeeks(i.toLong()), rings.size)) else mask }

    private fun silent(alarm: Alarm, date: LocalDate): Boolean {
        val region = Region.entries.firstOrNull { it.name == alarm.holidays } ?: return false
        return date.toEpochDay() != alarm.ringDay && Holidays.on(date, region)
    }

    /** Der Feiertag, an dem dieser Wecker als Nächstes still bleibt, wenn er sonst geklingelt hätte. „Morgen nicht“ geht vor und steht dann schon da. */
    fun holiday(alarm: Alarm, now: Instant, zone: ZoneId, pausedUntil: Long? = null): LocalDate? {
        if (!alarm.enabled || !alarm.repeats || alarm.holidays == null || skipping(alarm, now, zone) != null) return null
        return next(alarm, null, now, zone, null, pausedUntil, free = false).toLocalDate().takeIf { silent(alarm, it) }
    }

    /** „Doch klingeln“ an genau diesem Feiertag. Am nächsten bleibt er wieder still. */
    fun ringing(alarm: Alarm, holiday: LocalDate, now: Instant, zone: ZoneId, pausedUntil: Long?): Alarm = planned(alarm.copy(ringDay = holiday.toEpochDay(), nextAt = null), now, zone, pausedUntil)

    /**
     * Gibt es die Uhrzeit wegen der Sommerzeit nicht, rückt sie um die ausgefallene Stunde weiter (2:30 wird 3:30, das ist derselbe Augenblick).
     * Gibt es sie zweimal, gilt die erste. Läuft die zweite Stunde schon, gilt die zweite: Wer dann einen Wecker stellt, will ihn gleich.
     */
    private fun at(date: LocalDate, time: LocalTime, after: Instant, zone: ZoneId): ZonedDateTime {
        val first = date.atTime(time).atZone(zone)
        val second = first.withLaterOffsetAtOverlap()
        val change = zone.rules.getTransition(first.toLocalDateTime())
        return if (second != first && change != null && after >= change.instant) second else first
    }

    /** Rechnet den Zeitpunkt neu aus, nach dem Ändern, einem Neustart oder einer neuen Zeitzone. Das Schlummern bleibt. */
    fun planned(alarm: Alarm, now: Instant, zone: ZoneId, pausedUntil: Long? = null): Alarm {
        if (!alarm.enabled) return alarm.copy(day = null, nextAt = null)
        // Ein gewählter Tag gilt. Ist er durch eine neue Zeitzone gerade vorbei, liegt [Alarm.nextAt] in der Vergangenheit, und [due] sagt, ob es noch klingelt.
        dated(alarm, now, zone)?.let { return alarm.copy(day = alarm.date, nextAt = it.toInstant().toEpochMilli()) }
        var next = next(alarm, alarm.day, now, zone, alarm.skipDay, pausedUntil)
        // Ende der Sommerzeit: Steht schon ein späterer Tag fest, hat er in der ersten der beiden Stunden geklingelt. In der zweiten käme er sonst noch einmal.
        val rang = alarm.repeats && alarm.nextAt != null && alarm.nextAt > next.toInstant().toEpochMilli()
        if (rang && next != next.withEarlierOffsetAtOverlap()) next = next(alarm, null, next.toInstant(), zone, alarm.skipDay, pausedUntil)
        return alarm.copy(day = if (alarm.repeats) null else next.toLocalDate().toEpochDay(), nextAt = next.toInstant().toEpochMilli())
    }

    /** Der Zeitpunkt eines Weckers für einen bestimmten Tag, auch wenn er schon vorbei ist. Sonst `null`. */
    fun dated(alarm: Alarm, now: Instant, zone: ZoneId): ZonedDateTime? =
        alarm.date?.takeIf { !alarm.repeats }?.let { at(LocalDate.ofEpochDay(it), LocalTime.of(alarm.minutes / 60, alarm.minutes % 60), now, zone) }

    /**
     * Einschalten oder geändert speichern: Ein altes Schlummern und ein alter Tag gelten nicht mehr. Ist der gewählte Tag schon vorbei, klingelt er
     * beim nächsten Mal, statt still gar nicht.
     */
    fun on(alarm: Alarm, now: Instant, zone: ZoneId, pausedUntil: Long? = null): Alarm = planned(alarm.copy(
        date = alarm.date.takeIf { dated(alarm, now, zone)?.let { it.toInstant() > now } == true }, enabled = true, day = null, nextAt = null, snoozeAt = null, ringAt = null, tries = 0,
    ), now, zone, pausedUntil)

    /** Ausschalten nimmt auch das Schlummern weg, sonst klingelte ein ausgeschalteter Wecker noch einmal. */
    fun off(alarm: Alarm): Alarm = alarm.copy(enabled = false, day = null, nextAt = null, snoozeAt = null, ringAt = null, skipDay = null, ringDay = null, tries = 0)

    /** Lässt genau das nächste planmäßige Klingeln aus. Danach geht es von selbst weiter. Ein laufendes Schlummern bleibt. */
    fun skipped(alarm: Alarm, now: Instant, zone: ZoneId, pausedUntil: Long? = null): Alarm {
        if (!alarm.enabled || !alarm.repeats) return alarm
        val next = unskipped(alarm, now, zone, pausedUntil).nextAt ?: return alarm
        val day = Instant.ofEpochMilli(next).atZone(zone).toLocalDate().toEpochDay()
        // Ein Feiertag, an dem er doch klingeln sollte: Dann gilt wieder der Feiertag.
        if (day == alarm.ringDay) return planned(alarm.copy(skipDay = null, ringDay = null), now, zone, pausedUntil)
        return planned(alarm.copy(skipDay = day), now, zone, pausedUntil)
    }

    /**
     * Nimmt das Auslassen zurück. In der doppelten Stunde am Ende der Sommerzeit zählt der heutige Tag nur, wenn genau er ausgelassen war:
     * Sonst hat es in der ersten Stunde schon geklingelt, und in der zweiten käme es noch einmal.
     */
    fun unskipped(alarm: Alarm, now: Instant, zone: ZoneId, pausedUntil: Long? = null): Alarm {
        val fresh = planned(alarm.copy(skipDay = null, nextAt = null), now, zone, pausedUntil)
        val day = fresh.nextAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toEpochDay() }
        return if (day == alarm.skipDay) fresh else planned(alarm.copy(skipDay = null), now, zone, pausedUntil)
    }

    /** Klingelt dieser Wecker wegen der Urlaubspause später als sonst? */
    fun heldBack(alarm: Alarm, now: Instant, zone: ZoneId, pausedUntil: Long?): Boolean =
        pausedUntil != null && alarm.enabled && alarm.repeats && next(alarm, null, now, zone, null, null).toLocalDate().toEpochDay() <= pausedUntil

    /** Der Tag, der ausgelassen wird, solange dieses Klingeln noch käme. Sonst `null`, auch wenn der alte Eintrag noch dasteht. */
    fun skipping(alarm: Alarm, now: Instant, zone: ZoneId): LocalDate? {
        val day = alarm.skipDay?.takeIf { alarm.enabled && alarm.repeats }?.let(LocalDate::ofEpochDay) ?: return null
        val at = day.atTime(alarm.minutes / 60, alarm.minutes % 60).atZone(zone).toInstant()
        return day.takeIf { at > now && alarm.days and bit(day.dayOfWeek) != 0 }
    }

    /**
     * Ist planmäßig und nach dem Schlummern beides vorbei, zählt das spätere: War das Handy seit gestern aus, ist das alte Schlummern verpasst,
     * der heutige Zeitpunkt vielleicht nicht.
     */
    fun due(alarm: Alarm, now: Instant): Due {
        val late = listOfNotNull(alarm.nextAt, alarm.snoozeAt).map { now.toEpochMilli() - it }.filter { it >= 0 }.minOrNull() ?: return Due.NOT_YET
        return if (late <= LATE) Due.NOW else Due.MISSED
    }

    /**
     * Der Wecker war fällig: Das Nächste steht sofort fest, noch bevor jemand „Aus“ tippt. Ein einmaliger ist damit aus.
     * War nur das Schlummern fällig, bleibt der planmäßige Zeitpunkt.
     */
    fun passed(alarm: Alarm, now: Instant, zone: ZoneId, pausedUntil: Long? = null): Alarm {
        val millis = now.toEpochMilli()
        val rest = if (alarm.snoozeAt != null && alarm.snoozeAt <= millis) alarm.copy(snoozeAt = null) else alarm
        return when {
            rest.nextAt == null || rest.nextAt > millis -> rest
            // Ein neuer planmäßiger Zeitpunkt bekommt wieder alle Versuche.
            rest.repeats -> planned(rest.copy(tries = 0), now, zone, pausedUntil)
            else -> rest.copy(enabled = false, day = null, nextAt = null, tries = 0)
        }
    }

    fun ringing(alarm: Alarm, now: Instant, zone: ZoneId, pausedUntil: Long? = null): Alarm = passed(alarm, now, zone, pausedUntil).copy(ringAt = now.toEpochMilli())

    fun stopped(alarm: Alarm): Alarm = alarm.copy(ringAt = null, tries = 0)

    fun snoozed(alarm: Alarm, now: Instant, minutes: Int): Alarm = alarm.copy(ringAt = null, snoozeAt = now.toEpochMilli() + minutes * 60_000L, tries = 0)

    /** Niemand hat reagiert: von selbst schlummern, bis die Versuche verbraucht sind. Dann `null`, und der Wecker ist verpasst. */
    fun retried(alarm: Alarm, now: Instant, minutes: Int): Alarm? =
        if (alarm.tries >= TRIES) null else snoozed(alarm, now, minutes).copy(tries = alarm.tries + 1)

    /** Beendet nur das Schlummern. Der planmäßige nächste Zeitpunkt bleibt, anders als beim Ausschalten. */
    fun awake(alarm: Alarm): Alarm = alarm.copy(snoozeAt = null, tries = 0)

    /** Das Handy ging beim Klingeln aus. Kurz danach klingelt es weiter, später ist der Wecker verpasst. */
    fun interrupted(alarm: Alarm, now: Instant): Due {
        val at = alarm.ringAt ?: return Due.NOT_YET
        return if (now.toEpochMilli() - at <= LATE) Due.NOW else Due.MISSED
    }
}
