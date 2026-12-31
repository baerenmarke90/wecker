// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.ui

import android.content.Context
import android.text.format.DateFormat
import de.reiswienudel.wecker.R
import de.reiswienudel.wecker.alarm.AlarmPlan
import de.reiswienudel.wecker.alarm.Region
import de.reiswienudel.wecker.data.Alarm
import de.reiswienudel.wecker.ring.RingItem
import de.reiswienudel.wecker.ring.RingKind
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

/** Zeiten und Tage als Text, in der Sprache der App und mit 12 oder 24 Stunden wie am Handy. */
object TimeTexts {
    fun locale(context: Context): Locale = context.resources.configuration.locales[0]

    fun time(context: Context, time: LocalTime): String {
        val pattern = DateFormat.getBestDateTimePattern(locale(context), if (DateFormat.is24HourFormat(context)) "Hm" else "hma")
        return DateTimeFormatter.ofPattern(pattern, locale(context)).format(time)
    }

    fun time(context: Context, minutes: Int): String = time(context, LocalTime.of(minutes / 60, minutes % 60))

    fun time(context: Context, at: Long): String = time(context, Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalTime())

    /** Die laufende Uhr in zwei Teilen: „14:05“ groß und „09“ klein, mit 12 Stunden „2:05“ und „09 PM“. */
    fun clock(context: Context, at: Long): Pair<String, String> {
        val day = DateFormat.is24HourFormat(context)
        val time = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())
        fun part(pattern: String) = DateTimeFormatter.ofPattern(pattern, locale(context)).format(time)
        return part(if (day) "HH:mm" else "h:mm") to part(if (day) "ss" else "ss a")
    }

    /** „Donnerstag, 31. Dezember“. */
    fun fullDay(context: Context, at: Long): String = format(context, at, "EEEEdMMMM")

    private fun format(context: Context, at: Long, skeleton: String): String =
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale(context), skeleton), locale(context)).format(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()))

    /** „heute 07:00“, „morgen 07:00“, „Mi. 07:00“. */
    fun dayAndTime(context: Context, at: Long, today: LocalDate = LocalDate.now()): String {
        val date = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate()
        return "${day(context, date, today)} ${time(context, at)}"
    }

    fun day(context: Context, date: LocalDate, today: LocalDate = LocalDate.now()): String = when (date) {
        today -> context.getString(R.string.today)
        today.plusDays(1) -> context.getString(R.string.tomorrow)
        // Ab einer Woche wäre der Wochentag allein nicht eindeutig.
        else -> if (date > today.plusDays(6) || date < today) date(context, date, today) else date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale(context))
    }

    /** „Mi. 06:30“, ab einer Woche mit Datum. Ohne „heute“ und „morgen“: Das stimmt in einer Mitteilung nach Mitternacht nicht mehr. */
    fun weekdayAndTime(context: Context, at: Long, today: LocalDate): String {
        val date = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate()
        return (if (date > today.plusDays(6)) date(context, date, today) else date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale(context))) + " " + time(context, at)
    }

    /** „Morgen nicht“ für das nächste Klingeln, wenn es in den nächsten 24 Stunden käme. Weiter weg reicht der Weg über „Ändern“. */
    fun skipOffer(context: Context, alarm: Alarm, now: Long, today: LocalDate = LocalDate.now()): String? {
        val next = alarm.nextAt?.takeIf { alarm.enabled && alarm.repeats && it - now in 0..86_400_000L } ?: return null
        return skip(context, next, today)
    }

    fun skip(context: Context, next: Long, today: LocalDate = LocalDate.now()): String =
        context.getString(R.string.skip, day(context, Instant.ofEpochMilli(next).atZone(ZoneId.systemDefault()).toLocalDate(), today)).replaceFirstChar(Char::uppercase)

    /** „Fr., 8. Jan.“, in einem anderen Jahr mit Jahreszahl. */
    fun date(context: Context, date: LocalDate, today: LocalDate = LocalDate.now()): String {
        val pattern = DateFormat.getBestDateTimePattern(locale(context), if (date.year == today.year) "EEEdMMM" else "EEEdMMMy")
        return DateTimeFormatter.ofPattern(pattern, locale(context)).format(date)
    }

    /** Die Woche beginnt wie in der Sprache üblich. */
    fun week(context: Context): List<DayOfWeek> = WeekFields.of(locale(context)).firstDayOfWeek.let { first -> (0L..6L).map { first.plus(it) } }

    /** „Jeden Tag“, „Mo., Mi.“, bei einmaligen Weckern „Einmalig“ oder der Tag. */
    fun days(context: Context, days: Int): String = when (days) {
        0 -> context.getString(R.string.once)
        AlarmPlan.EVERY_DAY -> context.getString(R.string.every_day)
        AlarmPlan.WORKDAYS -> context.getString(R.string.workdays)
        AlarmPlan.WEEKEND -> context.getString(R.string.weekend)
        else -> week(context).filter { days and AlarmPlan.bit(it) != 0 }.joinToString(", ") { it.getDisplayName(TextStyle.SHORT, locale(context)) }
    }

    fun region(region: Region): Int = when (region) {
        Region.ALL -> R.string.region_all
        Region.BW -> R.string.region_bw
        Region.BY -> R.string.region_by
        Region.BY_AUGUST -> R.string.region_by_august
        Region.BE -> R.string.region_be
        Region.BB -> R.string.region_bb
        Region.HB -> R.string.region_hb
        Region.HH -> R.string.region_hh
        Region.HE -> R.string.region_he
        Region.MV -> R.string.region_mv
        Region.NI -> R.string.region_ni
        Region.NW -> R.string.region_nw
        Region.RP -> R.string.region_rp
        Region.SL -> R.string.region_sl
        Region.SN -> R.string.region_sn
        Region.ST -> R.string.region_st
        Region.SH -> R.string.region_sh
        Region.TH -> R.string.region_th
    }

    /** Die Wochen eines Schichtplans, von heute an: „Diese Woche“, „Nächste Woche“, „ab 11. Jan.“. */
    fun weekAhead(context: Context, ahead: Int, today: LocalDate = LocalDate.now()): String = when (ahead) {
        0 -> context.getString(R.string.this_week)
        1 -> context.getString(R.string.next_week)
        else -> context.getString(
            R.string.week_from,
            DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale(context), "dMMM"), locale(context)).format(today.with(DayOfWeek.MONDAY).plusWeeks(ahead.toLong())),
        )
    }

    /** Was unter der Uhrzeit steht: Name und Tage, beim Schlummern dessen Ende. */
    fun below(context: Context, alarm: Alarm, today: LocalDate = LocalDate.now(), pausedUntil: Long? = null): String {
        val now = Instant.now()
        val skip = AlarmPlan.skipping(alarm, now, ZoneId.systemDefault())
        val next = alarm.nextAt
        if (next != null && AlarmPlan.heldBack(alarm, now, ZoneId.systemDefault(), pausedUntil)) {
            val again = context.getString(R.string.paused_row, dayAndTime(context, next, today))
            return listOfNotNull(alarm.snoozeAt?.let { context.getString(R.string.snoozing_until, time(context, it)) }, alarm.label.ifEmpty { null }, again).joinToString(" · ")
        }
        if (skip != null && next != null) {
            val again = context.getString(R.string.skipping, day(context, skip, today), dayAndTime(context, next, today)).replaceFirstChar(Char::uppercase)
            return listOfNotNull(alarm.snoozeAt?.let { context.getString(R.string.snoozing_until, time(context, it)) }, alarm.label.ifEmpty { null }, again).joinToString(" · ")
        }
        val snooze = alarm.snoozeAt?.let { context.getString(R.string.snoozing_until, time(context, it)) }
        val holiday = AlarmPlan.holiday(alarm, now, ZoneId.systemDefault(), pausedUntil)
        if (holiday != null && next != null) {
            val again = context.getString(R.string.holiday_row, day(context, holiday, today), dayAndTime(context, next, today)).replaceFirstChar(Char::uppercase)
            return listOfNotNull(snooze, alarm.label.ifEmpty { null }, again).joinToString(" · ")
        }
        if (alarm.repeats && alarm.weeks > 1) {
            val plan = context.getString(R.string.shift_row, days(context, alarm.days), AlarmPlan.weeksFrom(today, alarm.weeks, alarm.weekMask).count { it }, alarm.weeks)
            return listOfNotNull(snooze, alarm.label.ifEmpty { null }, plan, next?.let { context.getString(R.string.shift_next, dayAndTime(context, it, today)) }).joinToString(" · ")
        }
        val on = alarm.date?.takeIf { !alarm.repeats }?.let { date(context, LocalDate.ofEpochDay(it), today) } ?: alarm.nextAt?.takeIf { !alarm.repeats }?.let { day(context, Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate(), today).replaceFirstChar(Char::uppercase) }
        return listOfNotNull(snooze, alarm.label.ifEmpty { null }, if (snooze != null && !alarm.repeats) null else on ?: days(context, alarm.days)).joinToString(" · ")
    }

    /** Nach dem Stellen: „Klingelt in 7 Std. 20 Min.“, in der Urlaubspause der Tag, damit niemand mit morgen rechnet. */
    fun rings(context: Context, alarm: Alarm, pausedUntil: Long?): String? {
        // Ein einmaliger, der beim Speichern noch schlummert: Danach ist er aus. Das gehört gesagt, sonst rechnet jemand mit morgen.
        val next = alarm.nextAt ?: return alarm.snoozeAt?.let { context.getString(R.string.snoozing_then_off, time(context, it)) }
        if (AlarmPlan.heldBack(alarm, Instant.now(), ZoneId.systemDefault(), pausedUntil)) return context.getString(R.string.rings_after_pause, dayAndTime(context, next))
        return context.getString(R.string.rings_in, span(context, next - System.currentTimeMillis()))
    }

    /** „7 Std. 20 Min.“, aufgerundet auf Minuten. Tage erst ab einem ganzen Tag. */
    fun span(context: Context, millis: Long): String {
        val minutes = ((millis + 59_999) / 60_000).coerceAtLeast(1).toInt()
        val parts = listOf(R.string.span_days to minutes / 1440, R.string.span_hours to minutes / 60 % 24, R.string.span_minutes to minutes % 60)
        return parts.filter { it.second > 0 }.joinToString(" ") { context.getString(it.first, it.second) }
    }

    /** Dauer eines Timers in Worten: „1 Std. 5 Min.“, „45 Sek.“. */
    fun length(context: Context, millis: Long): String {
        val seconds = (millis / 1000).toInt()
        val parts = listOf(R.string.span_hours to seconds / 3600, R.string.span_minutes to seconds / 60 % 60, R.string.span_seconds to seconds % 60)
        return parts.filter { it.second > 0 }.joinToString(" ") { context.getString(it.first, it.second) }
    }

    /** Überschrift beim Klingeln: die Namen, ohne Namen „Wecker“ oder „Timer“. */
    fun names(context: Context, items: List<RingItem>): String =
        items.map { it.label.ifEmpty { context.getString(if (it.kind == RingKind.ALARM) R.string.alarm else R.string.timer) } }.distinct().joinToString(", ")
            .ifEmpty { context.getString(R.string.alarm) }

    fun times(context: Context, items: List<RingItem>): String =
        items.map { if (it.kind == RingKind.ALARM) time(context, it.minutes) else context.getString(R.string.timer_over, length(context, it.length)) }.distinct().joinToString(" · ")
}
