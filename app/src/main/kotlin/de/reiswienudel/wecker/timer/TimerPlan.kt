// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.timer

import de.reiswienudel.wecker.data.Timer
import de.reiswienudel.wecker.data.TimerState

/** Die drei Uhren des Handys: [wall] kann jemand verstellen, [elapsed] läuft seit dem Einschalten, [boot] zählt das Einschalten. */
data class Clocks(val wall: Long, val elapsed: Long, val boot: Int)

/** Rechnen für Timer, ohne Android. */
object TimerPlan {
    fun start(timer: Timer, now: Clocks): Timer {
        val left = if (timer.state == TimerState.PAUSED) timer.left else timer.length
        return timer.copy(state = TimerState.RUNNING, left = left, endElapsed = now.elapsed + left, endAt = now.wall + left, boot = now.boot)
    }

    fun pause(timer: Timer, now: Clocks): Timer =
        if (timer.state != TimerState.RUNNING) timer else timer.copy(state = TimerState.PAUSED, left = left(timer, now))

    fun reset(timer: Timer): Timer = timer.copy(state = TimerState.IDLE, left = timer.length)

    /** Was noch übrig ist, nie unter 0. */
    fun left(timer: Timer, now: Clocks): Long = when (timer.state) {
        TimerState.IDLE -> timer.length
        TimerState.PAUSED -> timer.left
        TimerState.RINGING -> 0
        TimerState.RUNNING -> (if (timer.boot == now.boot) timer.endElapsed - now.elapsed else timer.endAt - now.wall).coerceAtLeast(0)
    }

    /** Nach Neustart oder verstellter Uhr: beide Enden passen wieder zu den Uhren, die Restzeit bleibt. */
    fun aligned(timer: Timer, now: Clocks): Timer {
        if (timer.state != TimerState.RUNNING) return timer
        val left = left(timer, now)
        return timer.copy(endElapsed = now.elapsed + left, endAt = now.wall + left, boot = now.boot)
    }

    /** „1:05:09“ oder „4:59“, aufgerundet: Bei „0:01“ läuft noch etwas, „0:00“ heißt fertig. */
    fun clock(millis: Long): String {
        val s = (millis + 999) / 1000
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
    }
}

/** Getippte Dauer wie auf einem Küchentimer: Ziffern rücken von rechts nach. „530“ sind 5 Minuten 30. */
object DurationInput {
    const val MAX = 6

    fun type(digits: String, add: String): String = (digits + add).trimStart('0').let { if (it.length > MAX) digits else it }

    fun parts(digits: String): Triple<Int, Int, Int> {
        val d = digits.padStart(MAX, '0')
        return Triple(d.substring(0, 2).toInt(), d.substring(2, 4).toInt(), d.substring(4, 6).toInt())
    }

    fun millis(digits: String): Long = parts(digits).let { (h, m, s) -> (h * 3600L + m * 60L + s) * 1000 }
}
