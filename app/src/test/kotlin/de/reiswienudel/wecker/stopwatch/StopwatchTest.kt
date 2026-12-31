// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.stopwatch

import de.reiswienudel.wecker.timer.Clocks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StopwatchTest {
    private fun clocks(t: Long, boot: Int = 1) = Clocks(wall = 1_000_000 + t, elapsed = 5_000 + t, boot = boot)

    @Test fun zeitUndRunden() {
        val watch = Stopwatch().start(clocks(0)).lap(clocks(10_000)).lap(clocks(25_000)).pause(clocks(30_000))
        assertEquals(30_000, watch.total(clocks(99_000)))
        assertEquals(listOf(Lap(2, 15_000, 25_000), Lap(1, 10_000, 10_000)), watch.laps())
        assertEquals("weiter ab 30 Sekunden", 35_000, watch.start(clocks(100_000)).total(clocks(105_000)))
    }

    @Test fun neustartUndSpeichern() {
        val watch = Stopwatch().start(clocks(0)).lap(clocks(10_000))
        assertEquals(watch, Stopwatch.load(watch.save()))
        val rebooted = Clocks(wall = 1_060_000, elapsed = 100, boot = 2)
        assertEquals(60_000, watch.total(rebooted))
        assertEquals(60_000, watch.aligned(rebooted).total(rebooted))
        assertTrue(Stopwatch.load("kaputt").idle)
        assertTrue(Stopwatch.load(null).idle)
        assertEquals(Stopwatch(), Stopwatch.load(Stopwatch().save()))
    }

    @Test fun anzeige() {
        assertEquals("0:00,00", Stopwatch.clock(0, ','))
        assertEquals("1:02,34", Stopwatch.clock(62_345, ','))
        assertEquals("1:00:02.30", Stopwatch.clock(3_602_300, '.'))
    }
}
