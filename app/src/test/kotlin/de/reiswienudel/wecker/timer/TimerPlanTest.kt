// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.timer

import de.reiswienudel.wecker.data.Timer
import de.reiswienudel.wecker.data.TimerState
import org.junit.Assert.assertEquals
import org.junit.Test

class TimerPlanTest {
    private val now = Clocks(wall = 1_000_000, elapsed = 50_000, boot = 3)
    private fun Clocks.plus(millis: Long) = copy(wall = wall + millis, elapsed = elapsed + millis)

    @Test fun laeuftUndHaeltAn() {
        val running = TimerPlan.start(Timer(1, 60_000), now)
        assertEquals(40_000, TimerPlan.left(running, now.plus(20_000)))
        val paused = TimerPlan.pause(running, now.plus(20_000))
        assertEquals(40_000, TimerPlan.left(paused, now.plus(500_000)))
        val again = TimerPlan.start(paused, now.plus(500_000))
        assertEquals(30_000, TimerPlan.left(again, now.plus(510_000)))
        assertEquals("nie unter null", 0, TimerPlan.left(again, now.plus(900_000)))
        assertEquals(60_000, TimerPlan.left(TimerPlan.reset(again), now))
        assertEquals(TimerState.IDLE, TimerPlan.reset(again).state)
    }

    @Test fun verstellteUhrAendertNichts() {
        val running = TimerPlan.start(Timer(1, 60_000), now)
        val shifted = Clocks(wall = 9_000_000, elapsed = 60_000, boot = 3)
        assertEquals(50_000, TimerPlan.left(running, shifted))
        assertEquals(9_050_000, TimerPlan.aligned(running, shifted).endAt)
    }

    @Test fun laeuftNachEinemNeustartWeiter() {
        val running = TimerPlan.start(Timer(1, 60_000), now)
        val rebooted = Clocks(wall = now.wall + 25_000, elapsed = 4_000, boot = 4)
        assertEquals(35_000, TimerPlan.left(running, rebooted))
        val aligned = TimerPlan.aligned(running, rebooted)
        assertEquals(39_000, aligned.endElapsed)
        assertEquals(35_000, TimerPlan.left(aligned, rebooted))
    }

    @Test fun anzeigeRundetAuf() {
        assertEquals("0:01", TimerPlan.clock(1))
        assertEquals("0:00", TimerPlan.clock(0))
        assertEquals("5:00", TimerPlan.clock(300_000))
        assertEquals("1:05:09", TimerPlan.clock(3_909_000))
    }

    @Test fun getippteDauer() {
        assertEquals("", DurationInput.type("", "0"))
        assertEquals("530", DurationInput.type("53", "0"))
        assertEquals(330_000, DurationInput.millis("530"))
        assertEquals("90 Sekunden sind erlaubt", 90_000, DurationInput.millis("90"))
        assertEquals("voll", "123456", DurationInput.type("123456", "7"))
        assertEquals("„00“ passt nicht mehr ganz", "12345", DurationInput.type("12345", "00"))
    }
}
