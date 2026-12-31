// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.alarm

import de.reiswienudel.wecker.data.Alarm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Feiertage und Schichtplan, auch zusammen mit „Morgen nicht“ und der Urlaubspause. */
class ExceptionsTest {
    private val berlin = ZoneId.of("Europe/Berlin")
    private fun at(text: String): Instant = LocalDateTime.parse(text).atZone(berlin).toInstant()
    private fun Alarm.rings() = nextAt?.let { Instant.ofEpochMilli(it).atZone(berlin).toLocalDateTime().toString() }
    private fun day(text: String) = LocalDate.parse(text)

    private val work = Alarm(1, 420, AlarmPlan.WORKDAYS, holidays = "NW")

    /** Klingelt so oft nacheinander und liefert die Tage. */
    private fun series(alarm: Alarm, from: String, count: Int): List<String> {
        var current = AlarmPlan.on(alarm, at(from), berlin)
        return List(count) {
            val now = Instant.ofEpochMilli(current.nextAt!!)
            current.rings()!!.take(10).also { current = AlarmPlan.stopped(AlarmPlan.ringing(current, now, berlin)) }
        }
    }

    @Test fun feiertageFallenAus() {
        // Karfreitag 26. und Ostermontag 29. März 2027.
        assertEquals(listOf("2027-03-24", "2027-03-25", "2027-03-30", "2027-03-31"), series(work, "2027-03-24T06:00", 4))
        assertEquals("ohne Schalter klingelt es", listOf("2027-03-25", "2027-03-26", "2027-03-29"), series(work.copy(holidays = null), "2027-03-25T06:00", 3))
        assertEquals("unbekanntes Land: lieber klingeln", listOf("2027-03-26"), series(work.copy(holidays = "XX"), "2027-03-26T06:00", 1))
    }

    @Test fun feiertagStehtVorherDa() {
        val alarm = AlarmPlan.on(work, at("2027-03-25T08:00"), berlin)
        assertEquals("2027-03-30T07:00", alarm.rings())
        assertEquals(day("2027-03-26"), AlarmPlan.holiday(alarm, at("2027-03-25T08:00"), berlin))
        assertNull("am Mittwoch klingelt es erst noch am Donnerstag", AlarmPlan.holiday(AlarmPlan.on(work, at("2027-03-24T08:00"), berlin), at("2027-03-24T08:00"), berlin))
        assertEquals("nach der Uhrzeit ist der nächste dran", day("2027-03-29"), AlarmPlan.holiday(alarm, at("2027-03-26T07:00"), berlin))
    }

    @Test fun dochKlingelnGiltFuerGenauEinenFeiertag() {
        val now = at("2027-03-25T08:00")
        val alarm = AlarmPlan.ringing(AlarmPlan.on(work, now, berlin), day("2027-03-26"), now, berlin, null)
        assertEquals("2027-03-26T07:00", alarm.rings())
        assertNull(AlarmPlan.holiday(alarm, now, berlin))
        val back = AlarmPlan.skipped(alarm, now, berlin)
        assertEquals("zurückgenommen ist es wieder ein Feiertag", "2027-03-30T07:00", back.rings())
        assertNull(back.skipDay)
        assertEquals(day("2027-03-26"), AlarmPlan.holiday(back, now, berlin))
        val after = AlarmPlan.ringing(alarm, at("2027-03-26T07:00"), berlin)
        assertEquals("Ostermontag bleibt still", "2027-03-30T07:00", after.rings())
    }

    @Test fun dochKlingelnInDerDoppeltenStunde() {
        // Reformationstag 2027 ist zugleich das Ende der Sommerzeit: 2:30 gibt es zweimal.
        val alarm = Alarm(1, 150, AlarmPlan.EVERY_DAY, holidays = "SN")
        val second = Instant.parse("2027-10-31T01:10:00Z")
        val planned = AlarmPlan.on(alarm, at("2027-10-30T12:00"), berlin)
        assertEquals(Instant.parse("2027-10-31T01:30:00Z").toEpochMilli(), AlarmPlan.ringing(planned, day("2027-10-31"), second, berlin, null).nextAt)
    }

    @Test fun auslassenVorEinemFeiertag() {
        val now = at("2027-03-24T08:00")
        val skipped = AlarmPlan.skipped(AlarmPlan.on(work, now, berlin), now, berlin)
        assertEquals("Donnerstag ausgelassen, dann Ostern", "2027-03-30T07:00", skipped.rings())
        assertEquals("angezeigt wird das Auslassen", day("2027-03-25"), AlarmPlan.skipping(skipped, now, berlin))
        assertNull(AlarmPlan.holiday(skipped, now, berlin))
        assertEquals("2027-03-25T07:00", AlarmPlan.unskipped(skipped, now, berlin).rings())
        assertEquals("nach dem ausgelassenen Tag steht der Feiertag da", day("2027-03-26"), AlarmPlan.holiday(skipped, at("2027-03-25T07:00"), berlin))
    }

    @Test fun pauseEndetAnEinemFeiertag() {
        val now = at("2027-03-20T08:00")
        val alarm = AlarmPlan.on(work, now, berlin, day("2027-03-25").toEpochDay())
        assertEquals("2027-03-30T07:00", alarm.rings())
        assertTrue(AlarmPlan.heldBack(alarm, now, berlin, day("2027-03-25").toEpochDay()))
    }

    @Test fun einmaligeGeltenImmer() {
        assertEquals("2027-01-01T07:00", AlarmPlan.on(Alarm(1, 420, holidays = "NW", weeks = 2, weekMask = 0), at("2026-12-31T22:00"), berlin).rings())
    }

    @Test fun schichtplanUeberMonateUndJahre() {
        val today = day("2026-12-28") // ein Montag
        val early = Alarm(1, 300, AlarmPlan.WORKDAYS, weeks = 3, weekMask = AlarmPlan.weekMask(today, listOf(true, true, false)))
        val late = early.copy(minutes = 660, weekMask = AlarmPlan.weekMask(today, listOf(false, false, true)))
        val a = series(early, "2026-12-27T12:00", 200).map(::day)
        val b = series(late, "2026-12-27T12:00", 100).map(::day)
        assertEquals("nie beide am selben Tag", emptySet<LocalDate>(), a.toSet() intersect b.toSet())
        val all = generateSequence(today) { it.plusDays(1) }.filter { it.dayOfWeek.value <= 5 }.take(300).toSet()
        assertEquals("zusammen jeder Werktag, keine Lücke", all, (a + b).toSet())
        assertEquals(listOf("2027-01-11", "2027-01-12"), b.take(2).map { it.toString() })
    }

    @Test fun wochenAusHeutigerSicht() {
        for (weeks in 2..AlarmPlan.MOST_WEEKS) for (start in 0L..60L) {
            val today = day("2026-12-20").plusDays(start)
            val rings = List(weeks) { it % 2 == 0 }
            assertEquals(rings, AlarmPlan.weeksFrom(today, weeks, AlarmPlan.weekMask(today, rings)))
        }
        val monday = day("2027-01-04")
        assertEquals("Montag bis Sonntag ist dieselbe Woche", 1, (0L..6L).map { AlarmPlan.week(monday.plusDays(it), 4) }.distinct().size)
        assertTrue(AlarmPlan.week(monday, 4) != AlarmPlan.week(monday.minusDays(1), 4))
    }

    @Test fun jederPlanFindetEinenTag() {
        // Lauter Donnerstage alle sechs Wochen, dazu Feiertage, Auslassen und Pause: Es gibt immer ein nächstes Mal, und nie an einem Feiertag.
        val now = at("2026-12-28T12:00")
        for (region in Region.entries) for (week in 0 until 6) for (bit in 0..6) {
            val alarm = AlarmPlan.on(Alarm(1, 420, 1 shl bit, holidays = region.name, weeks = 6, weekMask = 1 shl week), now, berlin, day("2027-02-01").toEpochDay())
            val date = Instant.ofEpochMilli(alarm.nextAt!!).atZone(berlin).toLocalDate()
            assertTrue(!Holidays.on(date, region) && date > day("2027-02-01") && AlarmPlan.week(date, 6) == week)
        }
        assertEquals("ein Plan ohne Woche gilt nicht", "2026-12-29T07:00", AlarmPlan.on(Alarm(1, 420, AlarmPlan.EVERY_DAY, weeks = 3), now, berlin).rings())
        assertEquals("Bits außerhalb des Plans zählen nicht", "2026-12-29T07:00", AlarmPlan.on(Alarm(1, 420, AlarmPlan.EVERY_DAY, weeks = 2, weekMask = 0b1100), now, berlin).rings())
    }
}
