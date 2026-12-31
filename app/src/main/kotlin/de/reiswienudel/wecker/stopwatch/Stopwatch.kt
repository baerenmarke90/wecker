// SPDX-License-Identifier: GPL-3.0-only
// Aus Fossify Clock (helpers/Stopwatch.kt und models/Lap.kt), Copyright der Mitwirkenden von Simple Mobile Tools und Fossify.
// Geändert ab dem 29.12.2026 für „Wecker“ von Reis wie Nudel: fester Stand zum Speichern statt laufendem Zähler, übersteht das Beenden der App und einen Neustart.
package de.reiswienudel.wecker.stopwatch

import de.reiswienudel.wecker.timer.Clocks

/** Eine Runde: ihre Nummer, ihre Dauer und die Gesamtzeit an ihrem Ende, in Millisekunden. */
data class Lap(val number: Int, val time: Long, val total: Long)

/**
 * Stand der Stoppuhr. Läuft sie, begann sie bei [startElapsed] (Uhr seit dem Einschalten), nach einem Neustart zählt [startAt].
 * [before] ist die Zeit aus früheren Abschnitten, [marks] sind die Gesamtzeiten der Runden.
 */
data class Stopwatch(
    val running: Boolean = false,
    val before: Long = 0,
    val startElapsed: Long = 0,
    val startAt: Long = 0,
    val boot: Int = 0,
    val marks: List<Long> = emptyList(),
) {
    val idle: Boolean get() = !running && before == 0L

    fun total(now: Clocks): Long =
        if (!running) before else before + (if (boot == now.boot) now.elapsed - startElapsed else now.wall - startAt).coerceAtLeast(0)

    fun start(now: Clocks): Stopwatch = if (running) this else copy(running = true, startElapsed = now.elapsed, startAt = now.wall, boot = now.boot)

    fun pause(now: Clocks): Stopwatch = if (!running) this else copy(running = false, before = total(now))

    fun lap(now: Clocks): Stopwatch = if (!running) this else copy(marks = marks + total(now))

    /** Nach Neustart oder verstellter Uhr: Die gemessene Zeit bleibt. */
    fun aligned(now: Clocks): Stopwatch = if (!running) this else pause(now).start(now)

    /** Die neueste Runde zuerst. */
    fun laps(): List<Lap> = marks.mapIndexed { i, total -> Lap(i + 1, total - (marks.getOrNull(i - 1) ?: 0), total) }.asReversed()

    fun save(): String = listOf(if (running) 1 else 0, before, startElapsed, startAt, boot).joinToString(",") + ";" + marks.joinToString(",")

    companion object {
        /** Unlesbares ergibt eine leere Stoppuhr statt eines Absturzes. */
        fun load(text: String?): Stopwatch = runCatching {
            val (head, tail) = text!!.split(";")
            val h = head.split(",").map { it.toLong() }
            Stopwatch(h[0] == 1L, h[1], h[2], h[3], h[4].toInt(), if (tail.isEmpty()) emptyList() else tail.split(",").map { it.toLong() })
        }.getOrDefault(Stopwatch())

        /** „1:02,34“ mit Hundertsteln, ab einer Stunde „1:00:02,34“. */
        fun clock(millis: Long, separator: Char): String {
            val s = millis / 1000
            val head = if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
            return head + separator + "%02d".format(millis / 10 % 100)
        }
    }
}
