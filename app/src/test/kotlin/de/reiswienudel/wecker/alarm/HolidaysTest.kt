// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.alarm

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class HolidaysTest {
    private fun days(year: Int, region: Region): Set<String> =
        generateSequence(LocalDate.of(year, 1, 1)) { it.plusDays(1) }.takeWhile { it.year == year }.filter { Holidays.on(it, region) }.map { it.toString().drop(5) }.toSet()

    private val everywhere = setOf("01-01", "03-26", "03-29", "05-01", "05-06", "05-17", "10-03", "12-25", "12-26")

    @Test fun ostern() {
        for (day in listOf("2024-03-31", "2025-04-20", "2026-04-05", "2027-03-28", "2028-04-16", "2029-04-01", "2030-04-21", "2038-04-25", "2049-04-18"))
            assertEquals(LocalDate.parse(day), Holidays.easter(day.take(4).toInt()))
    }

    /** Alle Länder für 2027, abgeglichen mit den Listen von DGB und Kalenderpedia. */
    @Test fun jedesLand2027() {
        val more = mapOf(
            Region.ALL to emptySet(),
            Region.BW to setOf("01-06", "05-27", "11-01"),
            Region.BY to setOf("01-06", "05-27", "11-01"),
            Region.BY_AUGUST to setOf("01-06", "05-27", "08-15", "11-01"),
            Region.BE to setOf("03-08"),
            Region.BB to setOf("03-28", "05-16", "10-31"),
            Region.HB to setOf("10-31"),
            Region.HH to setOf("10-31"),
            Region.HE to setOf("05-27"),
            Region.MV to setOf("03-08", "10-31"),
            Region.NI to setOf("10-31"),
            Region.NW to setOf("05-27", "11-01"),
            Region.RP to setOf("05-27", "11-01"),
            Region.SL to setOf("05-27", "08-15", "11-01"),
            Region.SN to setOf("10-31", "11-17"),
            Region.ST to setOf("01-06", "10-31"),
            Region.SH to setOf("10-31"),
            Region.TH to setOf("09-20", "10-31"),
        )
        for (region in Region.entries) assertEquals(region.name, everywhere + more.getValue(region), days(2027, region))
    }

    @Test fun bussUndBettagAmRand() {
        assertEquals("der 23. ist selbst ein Mittwoch: eine Woche davor", true, Holidays.on(LocalDate.parse("2033-11-16"), Region.SN))
        assertEquals(true, Holidays.on(LocalDate.parse("2028-11-22"), Region.SN))
    }
}
