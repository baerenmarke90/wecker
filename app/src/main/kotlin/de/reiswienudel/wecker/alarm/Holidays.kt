// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.alarm

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * Wo die Feiertage gelten. [ALL] sind nur die neun bundesweiten. Bayern steht zweimal da: Mariä Himmelfahrt gilt dort nicht in jeder Gemeinde.
 * Der Name steht in der Datenbank und darf sich nicht ändern.
 */
enum class Region { ALL, BW, BY, BY_AUGUST, BE, BB, HB, HH, HE, MV, NI, NW, RP, SL, SN, ST, SH, TH }

/**
 * Gesetzliche Feiertage in Deutschland, ausgerechnet statt nachgeschlagen: Die App hat kein Internet. Stand Dezember 2026, abgeglichen mit den Listen
 * von DGB und Kalenderpedia. Was nur in einzelnen Gemeinden gilt, fehlt mit Absicht: Dann klingelt der Wecker einmal zu viel statt gar nicht.
 */
object Holidays {
    private val JANUARY_6 = setOf(Region.BW, Region.BY, Region.BY_AUGUST, Region.ST)
    private val WOMENS_DAY = setOf(Region.BE, Region.MV)
    private val CORPUS_CHRISTI = setOf(Region.BW, Region.BY, Region.BY_AUGUST, Region.HE, Region.NW, Region.RP, Region.SL)
    private val ASSUMPTION = setOf(Region.BY_AUGUST, Region.SL)
    private val REFORMATION = setOf(Region.BB, Region.HB, Region.HH, Region.MV, Region.NI, Region.SN, Region.ST, Region.SH, Region.TH)
    private val ALL_SAINTS = setOf(Region.BW, Region.BY, Region.BY_AUGUST, Region.NW, Region.RP, Region.SL)

    fun on(date: LocalDate, region: Region): Boolean = when (date.monthValue * 100 + date.dayOfMonth) {
        101, 501, 1003, 1225, 1226 -> true
        106 -> region in JANUARY_6
        308 -> region in WOMENS_DAY
        815 -> region in ASSUMPTION
        920 -> region == Region.TH
        1031 -> region in REFORMATION
        1101 -> region in ALL_SAINTS
        else -> false
    } || when (date.toEpochDay() - easter(date.year).toEpochDay()) {
        -2L, 1L, 39L, 50L -> true // Karfreitag, Ostermontag, Himmelfahrt, Pfingstmontag
        0L, 49L -> region == Region.BB
        60L -> region in CORPUS_CHRISTI
        else -> false
    } || region == Region.SN && date == repentance(date.year)

    /** Ostersonntag im gregorianischen Kalender, nach Meeus. */
    fun easter(year: Int): LocalDate {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val h = (19 * a + b - b / 4 - (b - (b + 8) / 25 + 1) / 3 + 15) % 30
        val l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val n = h + l - 7 * m + 114
        return LocalDate.of(year, n / 31, n % 31 + 1)
    }

    /** Buß- und Bettag: der Mittwoch vor dem 23. November. */
    private fun repentance(year: Int): LocalDate = LocalDate.of(year, 11, 23).with(TemporalAdjusters.previous(DayOfWeek.WEDNESDAY))
}
