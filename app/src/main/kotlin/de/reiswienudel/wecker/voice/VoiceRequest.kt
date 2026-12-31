// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.voice

import android.content.Intent
import android.provider.AlarmClock
import de.reiswienudel.wecker.alarm.AlarmPlan
import de.reiswienudel.wecker.data.Alarm
import de.reiswienudel.wecker.data.SILENT
import java.time.DayOfWeek
import java.util.Calendar

/**
 * Was der Sprachassistent oder eine andere App stellen möchte. Der Absender ist unbekannt, darum gilt nur, was hier geprüft ist.
 * Es gibt mit Absicht kein Löschen, Ausschalten oder Schlummern: Keine fremde App darf dafür sorgen, dass ein Wecker nicht klingelt.
 */
sealed interface VoiceRequest {
    data class SetAlarm(val alarm: Alarm, val quiet: Boolean) : VoiceRequest
    data class SetTimer(val length: Long, val label: String, val quiet: Boolean) : VoiceRequest

    /** Es fehlt die Uhrzeit oder die Dauer: Die App öffnet die Seite zum Eingeben. */
    data object AskAlarm : VoiceRequest
    data object AskTimer : VoiceRequest

    companion object {
        /** Länger geht es auch von Hand nicht. */
        private const val LONGEST = 99 * 3600 + 59 * 60 + 59

        /** Falsche Typen und Unsinn ergeben `null` oder die Seite zum Eingeben, nie einen Absturz. */
        fun read(intent: Intent): VoiceRequest? = runCatching<VoiceRequest?> {
            val quiet = intent.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, false)
            val label = intent.getStringExtra(AlarmClock.EXTRA_MESSAGE).orEmpty().trim().take(60)
            when (intent.action) {
                AlarmClock.ACTION_SET_ALARM -> {
                    val hour = intent.getIntExtra(AlarmClock.EXTRA_HOUR, -1)
                    val minute = intent.getIntExtra(AlarmClock.EXTRA_MINUTES, 0)
                    if (hour !in 0..23 || minute !in 0..59) return@runCatching AskAlarm
                    // Ein stummer Wecker vibriert wenigstens. Andere Töne kommen nicht an, es gilt der Weckton des Handys.
                    val silent = intent.getStringExtra(AlarmClock.EXTRA_RINGTONE) == AlarmClock.VALUE_RINGTONE_SILENT
                    val vibrate = silent || intent.getBooleanExtra(AlarmClock.EXTRA_VIBRATE, true)
                    SetAlarm(Alarm(minutes = hour * 60 + minute, days = days(intent), label = label, vibrate = vibrate, soundUri = if (silent) SILENT else null), quiet)
                }
                AlarmClock.ACTION_SET_TIMER -> {
                    val seconds = intent.getIntExtra(AlarmClock.EXTRA_LENGTH, 0)
                    if (seconds in 1..LONGEST) SetTimer(seconds * 1000L, label, quiet) else AskTimer
                }
                else -> null
            }
        }.getOrNull()

        /** Android zählt die Tage ab Sonntag = 1. */
        private fun days(intent: Intent): Int = intent.getIntegerArrayListExtra(AlarmClock.EXTRA_DAYS).orEmpty()
            .filter { it in Calendar.SUNDAY..Calendar.SATURDAY }
            .fold(0) { bits, day -> bits or AlarmPlan.bit(if (day == Calendar.SUNDAY) DayOfWeek.SUNDAY else DayOfWeek.of(day - 1)) }
    }
}
