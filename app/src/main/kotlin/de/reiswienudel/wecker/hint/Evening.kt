// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.hint

import android.content.Context
import de.reiswienudel.wecker.Graph
import de.reiswienudel.wecker.R
import de.reiswienudel.wecker.alarm.AlarmPlan
import de.reiswienudel.wecker.data.Alarm
import de.reiswienudel.wecker.ui.Obstacle
import de.reiswienudel.wecker.ui.TimeTexts
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Was der Gute-Nacht-Blick sagt: [next] ist das nächste Klingeln, [soon], ob es in den nächsten 24 Stunden kommt. [holiday] und [skipped] sind die
 * Wecker, die in dieser Zeit mit Absicht still bleiben. Sie gehören gesagt, sonst verlässt sich jemand auf sie.
 */
data class Evening(val now: Instant, val next: Long, val soon: Boolean, val holiday: List<Alarm>, val skipped: List<Alarm>) {
    companion object {
        private const val DAY = 86_400_000L

        /** `null`, wenn es nichts zu sagen gibt: Kein Wecker ist an, oder es ist Urlaub. */
        fun of(alarms: List<Alarm>, now: Instant, zone: ZoneId, pausedUntil: Long?): Evening? {
            val until = now.toEpochMilli() + DAY
            val next = alarms.mapNotNull { it.triggerAt }.filter { it > now.toEpochMilli() }.minOrNull() ?: return null
            val soon = next <= until
            if (!soon && pausedUntil != null && pausedUntil > now.atZone(zone).toLocalDate().toEpochDay()) return null
            fun near(alarm: Alarm, day: LocalDate?) = day != null && day.atTime(alarm.minutes / 60, alarm.minutes % 60).atZone(zone).toInstant().toEpochMilli() in now.toEpochMilli()..until
            return Evening(
                now, next, soon,
                holiday = alarms.filter { !AlarmPlan.heldBack(it, now, zone, pausedUntil) && near(it, AlarmPlan.holiday(it, now, zone, pausedUntil)) },
                skipped = alarms.filter { near(it, AlarmPlan.skipping(it, now, zone)) },
            )
        }
    }

    private fun moment(context: Context, at: Long) = TimeTexts.weekdayAndTime(context, at, now.atZone(ZoneId.systemDefault()).toLocalDate())

    fun title(context: Context): String = if (soon) context.getString(R.string.night_title, moment(context, next)) else context.getString(R.string.night_none, moment(context, now.toEpochMilli() + DAY))

    fun text(context: Context, obstacles: List<Obstacle>): String {
        fun times(alarms: List<Alarm>) = alarms.map { TimeTexts.time(context, it.minutes) }.distinct().joinToString(", ")
        return buildList {
            if (soon) obstacles.forEach { add("${context.getString(it.title)}. ${context.getString(it.text)}") }
            if (soon && obstacles.isEmpty()) add(context.getString(R.string.night_ready))
            if (!soon) add(context.getString(R.string.night_next, moment(context, next)))
            if (holiday.isNotEmpty()) add(context.getString(R.string.night_holiday, times(holiday)))
            if (skipped.isNotEmpty()) add(context.getString(R.string.night_skipped, times(skipped)))
        }.joinToString(" ")
    }
}

/** Zeigt den Gute-Nacht-Blick und stellt den für morgen. */
suspend fun Graph.sayGoodNight(context: Context) {
    planNight()
    if (!settings.settings.value.night) return
    val now = time.now()
    val evening = Evening.of(alarms.all(), now, time.zone(), settings.settings.value.pausedUntil) ?: return
    val obstacles = if (evening.soon) Obstacle.find(context, scheduler) else emptyList()
    notifications.night(evening.title(context), evening.text(context, obstacles), obstacles.isNotEmpty(), minOf(evening.next - now.toEpochMilli(), 12 * 3_600_000L))
}
