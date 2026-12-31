// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.alarm

import de.reiswienudel.wecker.data.Alarm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class AlarmPlanTest {
    private val berlin = ZoneId.of("Europe/Berlin")
    private fun at(text: String, zone: ZoneId = berlin): Instant = LocalDateTime.parse(text).atZone(zone).toInstant()
    private fun next(minutes: Int, days: Int, now: String, day: String? = null) =
        AlarmPlan.next(minutes, days, day?.let { LocalDate.parse(it).toEpochDay() }, at(now), berlin).toLocalDateTime().toString()

    private val seven = 7 * 60

    // 2026-12-29 ist ein Dienstag.
    @Test fun einmaligHeuteOderMorgen() {
        assertEquals("2026-12-29T07:00", next(seven, 0, "2026-12-29T06:59:59"))
        assertEquals("2026-12-30T07:00", next(seven, 0, "2026-12-29T07:00"))
        assertEquals("2026-12-30T07:00", next(seven, 0, "2026-12-29T22:00"))
    }

    @Test fun wochentage() {
        val wednesday = AlarmPlan.bit(DayOfWeek.WEDNESDAY)
        assertEquals("2026-12-30T07:00", next(seven, wednesday, "2026-12-29T12:00"))
        val tuesday = AlarmPlan.bit(DayOfWeek.TUESDAY)
        assertEquals("2026-12-29T07:00", next(seven, tuesday, "2026-12-29T06:00"))
        assertEquals("nur dieser Tag, Uhrzeit vorbei: nächste Woche", "2027-01-05T07:00", next(seven, tuesday, "2026-12-29T07:00"))
        assertEquals("Freitag nach dem Klingeln: Montag", "2027-01-04T07:00", next(seven, AlarmPlan.WORKDAYS, "2027-01-01T07:00"))
        assertEquals("2027-01-02T07:00", next(seven, AlarmPlan.WEEKEND, "2026-12-29T12:00"))
    }

    @Test fun jederWochentagWirdGetroffen() {
        for (day in DayOfWeek.entries) {
            val found = AlarmPlan.next(seven, AlarmPlan.bit(day), null, at("2026-12-29T12:00"), berlin)
            assertEquals(day, found.dayOfWeek)
        }
    }

    @Test fun mitternacht() {
        assertEquals("2026-12-30T00:00", next(0, 0, "2026-12-29T23:59:59"))
        assertEquals("2026-12-31T00:00", next(0, 0, "2026-12-30T00:00"))
        assertEquals("2027-01-01T00:00", next(0, AlarmPlan.bit(DayOfWeek.FRIDAY), "2026-12-31T23:59"))
        assertEquals("2026-12-29T23:59", next(23 * 60 + 59, AlarmPlan.EVERY_DAY, "2026-12-29T23:58"))
    }

    @Test fun beginnDerSommerzeit() {
        // In der Nacht auf den 28.03.2027 springt die Uhr von 2 auf 3.
        assertEquals("7 Uhr bleibt 7 Uhr", "2027-03-28T07:00", next(seven, AlarmPlan.EVERY_DAY, "2027-03-27T07:00"))
        val gap = AlarmPlan.next(150, AlarmPlan.EVERY_DAY, null, at("2027-03-27T12:00"), berlin)
        assertEquals("2:30 gibt es nicht, es klingelt trotzdem", "2027-03-28T03:30", gap.toLocalDateTime().toString())
        assertEquals("am Tag danach wieder 2:30", "2027-03-29T02:30", AlarmPlan.next(150, AlarmPlan.EVERY_DAY, null, gap.toInstant(), berlin).toLocalDateTime().toString())
    }

    @Test fun endeDerSommerzeitKlingeltNurEinmal() {
        // Am 31.10.2027 gibt es 2:30 zweimal: um 0:30 und um 1:30 UTC.
        val first = AlarmPlan.next(150, AlarmPlan.EVERY_DAY, null, at("2027-10-30T12:00"), berlin)
        assertEquals(Instant.parse("2027-10-31T00:30:00Z"), first.toInstant())
        val second = AlarmPlan.next(150, AlarmPlan.EVERY_DAY, null, first.toInstant(), berlin)
        assertEquals("2027-11-01T02:30", second.toLocalDateTime().toString())
        assertEquals("7 Uhr bleibt 7 Uhr", Instant.parse("2027-10-31T06:00:00Z"), AlarmPlan.next(seven, AlarmPlan.EVERY_DAY, null, at("2027-10-30T12:00"), berlin).toInstant())
    }

    @Test fun inDerZweitenStundeNeuBerechnetKlingeltNichtNochEinmal() {
        val daily = AlarmPlan.on(Alarm(1, 150, AlarmPlan.EVERY_DAY), at("2027-10-30T12:00"), berlin)
        val rung = AlarmPlan.stopped(AlarmPlan.ringing(daily, Instant.parse("2027-10-31T00:30:00Z"), berlin))
        val secondTwoTen = Instant.parse("2027-10-31T01:10:00Z")
        assertEquals("App in der zweiten Stunde geöffnet: erst morgen wieder", at("2027-11-01T02:30").toEpochMilli(), AlarmPlan.planned(rung, secondTwoTen, berlin).nextAt)
        val new = AlarmPlan.on(Alarm(1, 150, AlarmPlan.EVERY_DAY), secondTwoTen, berlin)
        assertEquals("erst jetzt gestellt: gleich", Instant.parse("2027-10-31T01:30:00Z").toEpochMilli(), new.nextAt)
        val again = AlarmPlan.on(rung, secondTwoTen, berlin)
        assertEquals("nach dem Klingeln neu gespeichert: auch gleich", new.nextAt, again.nextAt)
        assertEquals("und das bleibt so", new.nextAt, AlarmPlan.planned(new, secondTwoTen, berlin).nextAt)
    }

    @Test fun geaendertOderAusVergisstEinAltesKlingeln() {
        val old = Alarm(1, seven, ringAt = at("2026-12-29T07:00").toEpochMilli())
        assertNull(AlarmPlan.on(old, at("2026-12-29T07:02"), berlin).ringAt)
        assertNull(AlarmPlan.off(old).ringAt)
    }

    @Test fun inDerDoppeltenStundeGestellt() {
        val secondTwoTen = Instant.parse("2027-10-31T01:10:00Z")
        assertEquals("20 Minuten später, nicht erst morgen", Instant.parse("2027-10-31T01:30:00Z"), AlarmPlan.next(150, 0, null, secondTwoTen, berlin).toInstant())
    }

    @Test fun zeitzoneGewechselt() {
        val tokyo = ZoneId.of("Asia/Tokyo")
        val alarm = AlarmPlan.on(Alarm(1, seven, AlarmPlan.EVERY_DAY), at("2026-12-29T22:00"), berlin)
        assertEquals(at("2026-12-30T07:00").toEpochMilli(), alarm.nextAt)
        // Gleicher Augenblick, in Tokio ist es schon 6 Uhr am 30.
        val moved = AlarmPlan.planned(alarm, at("2026-12-29T22:00"), tokyo)
        assertEquals(at("2026-12-30T07:00", tokyo).toEpochMilli(), moved.nextAt)
    }

    @Test fun einmaligBehaeltTagUndUhrzeitInDerNeuenZeitzone() {
        val newYork = ZoneId.of("America/New_York")
        val alarm = AlarmPlan.on(Alarm(1, seven), at("2026-12-29T22:00"), berlin)
        val moved = AlarmPlan.planned(alarm, at("2026-12-29T22:00"), newYork)
        assertEquals(at("2026-12-30T07:00", newYork).toEpochMilli(), moved.nextAt)
        // Ist die Zeit dort schon vorbei, klingelt er beim nächsten Mal, statt still auszugehen.
        val auckland = ZoneId.of("Pacific/Auckland")
        val east = AlarmPlan.planned(alarm, at("2026-12-29T22:00"), auckland)
        assertTrue(east.enabled)
        assertEquals(at("2026-12-31T07:00", auckland).toEpochMilli(), east.nextAt)
    }

    @Test fun einmaligNachMitternachtNeuBerechnetBleibtAmSelbenTag() {
        // Fehler der Vorlage: „morgen“ wurde nach Mitternacht zu übermorgen.
        val alarm = AlarmPlan.on(Alarm(1, seven), at("2026-12-29T22:00"), berlin)
        val after = AlarmPlan.planned(alarm, at("2026-12-30T00:30"), berlin)
        assertEquals(at("2026-12-30T07:00").toEpochMilli(), after.nextAt)
    }

    @Test fun genauEinmalAuslassen() {
        val now = at("2026-12-29T22:00")
        val alarm = AlarmPlan.on(Alarm(1, seven, AlarmPlan.EVERY_DAY), now, berlin)
        val skipped = AlarmPlan.skipped(alarm, now, berlin)
        assertEquals("morgen nicht, übermorgen wieder", at("2026-12-31T07:00").toEpochMilli(), skipped.nextAt)
        assertEquals(LocalDate.parse("2026-12-30"), AlarmPlan.skipping(skipped, now, berlin))
        assertEquals("bleibt nach Neustart so", skipped, AlarmPlan.planned(skipped, at("2026-12-30T03:00"), berlin))
        assertEquals("noch einmal tippen lässt nicht zwei aus", skipped, AlarmPlan.skipped(skipped, now, berlin))
        assertEquals("zurückgenommen", alarm, AlarmPlan.unskipped(skipped, now, berlin))
        assertNull("danach steht nichts mehr da", AlarmPlan.skipping(skipped, at("2026-12-30T08:00"), berlin))
        val rung = AlarmPlan.stopped(AlarmPlan.ringing(skipped, at("2026-12-31T07:00"), berlin))
        assertEquals("danach wieder normal", at("2027-01-01T07:00").toEpochMilli(), rung.nextAt)
    }

    @Test fun auslassenBeiNurEinemWochentag() {
        val now = at("2026-12-29T12:00") // Dienstag
        val alarm = AlarmPlan.on(Alarm(1, seven, AlarmPlan.bit(DayOfWeek.TUESDAY)), now, berlin)
        assertEquals(at("2027-01-05T07:00").toEpochMilli(), alarm.nextAt)
        assertEquals("eine Woche später", at("2027-01-12T07:00").toEpochMilli(), AlarmPlan.skipped(alarm, now, berlin).nextAt)
    }

    @Test fun auslassenUeberDieZeitumstellungUndInNeuerZeitzone() {
        val now = at("2027-03-27T12:00")
        val alarm = AlarmPlan.skipped(AlarmPlan.on(Alarm(1, 150, AlarmPlan.EVERY_DAY), now, berlin), now, berlin)
        assertEquals("ausgelassen wird der 28., an dem es 2:30 nicht gibt", at("2027-03-29T02:30").toEpochMilli(), alarm.nextAt)
        val tokyo = ZoneId.of("Asia/Tokyo")
        assertEquals("derselbe Tag bleibt ausgelassen", at("2027-03-29T02:30", tokyo).toEpochMilli(), AlarmPlan.planned(alarm, now, tokyo).nextAt)
    }

    @Test fun auslassenInDerZweitenStunde() {
        val daily = AlarmPlan.on(Alarm(1, 150, AlarmPlan.EVERY_DAY), at("2027-10-30T12:00"), berlin)
        val rung = AlarmPlan.stopped(AlarmPlan.ringing(daily, Instant.parse("2027-10-31T00:30:00Z"), berlin))
        val secondTwoTen = Instant.parse("2027-10-31T01:10:00Z")
        val skipped = AlarmPlan.skipped(rung, secondTwoTen, berlin)
        assertEquals("heute hat er schon geklingelt, gemeint ist morgen", at("2027-11-02T02:30").toEpochMilli(), skipped.nextAt)
        assertEquals("zurückgenommen: morgen, nicht heute noch einmal", at("2027-11-01T02:30").toEpochMilli(), AlarmPlan.unskipped(skipped, secondTwoTen, berlin).nextAt)
        val new = AlarmPlan.on(Alarm(1, 150, AlarmPlan.EVERY_DAY), secondTwoTen, berlin)
        assertEquals("erst jetzt gestellt, ausgelassen und doch: gleich", new.nextAt, AlarmPlan.unskipped(AlarmPlan.skipped(new, secondTwoTen, berlin), secondTwoTen, berlin).nextAt)
    }

    @Test fun auslassenLaesstSchlummernUndEinmaligeInRuhe() {
        val now = at("2026-12-29T07:01")
        val snoozed = AlarmPlan.snoozed(AlarmPlan.on(Alarm(1, seven, AlarmPlan.EVERY_DAY), now, berlin), now, 10)
        assertEquals("das Schlummern klingelt noch", at("2026-12-29T07:11").toEpochMilli(), AlarmPlan.skipped(snoozed, now, berlin).triggerAt)
        val once = AlarmPlan.on(Alarm(1, seven), now, berlin)
        assertEquals(once, AlarmPlan.skipped(once, now, berlin))
        assertNull("aus und wieder an klingelt", AlarmPlan.off(AlarmPlan.skipped(snoozed, now, berlin)).skipDay)
    }

    @Test fun altesSchlummernVerdecktDenHeutigenNicht() {
        val alarm = Alarm(1, seven, AlarmPlan.EVERY_DAY, nextAt = at("2026-12-30T07:00").toEpochMilli(), snoozeAt = at("2026-12-29T07:10").toEpochMilli())
        val now = at("2026-12-30T07:05")
        assertEquals("Handy war einen Tag aus", Due.NOW, AlarmPlan.due(alarm, now))
        val rung = AlarmPlan.ringing(alarm, now, berlin)
        assertNull(rung.snoozeAt)
        assertEquals(at("2026-12-31T07:00").toEpochMilli(), rung.nextAt)
        assertEquals(Due.NOT_YET, AlarmPlan.due(rung, now))
    }

    @Test fun weckerFuerEinDatum() {
        val now = at("2026-12-29T22:00")
        fun dated(day: String, minutes: Int = 270) = Alarm(1, minutes, date = LocalDate.parse(day).toEpochDay())
        val flight = AlarmPlan.on(dated("2027-01-08"), now, berlin)
        assertEquals("über den Jahreswechsel", at("2027-01-08T04:30").toEpochMilli(), flight.nextAt)
        assertEquals("jeden Tag neu gerechnet bleibt es derselbe", flight, AlarmPlan.planned(flight, at("2027-01-07T23:59"), berlin))
        assertEquals("2:30 gibt es am 28. März nicht", at("2027-03-28T03:30").toEpochMilli(), AlarmPlan.on(dated("2027-03-28", 150), now, berlin).nextAt)
        assertEquals("nach der Umstellung gilt die Uhr am Ort", at("2027-04-02T04:30").toEpochMilli(), AlarmPlan.on(dated("2027-04-02"), now, berlin).nextAt)
        assertEquals("Schalttag", at("2028-02-29T04:30").toEpochMilli(), AlarmPlan.on(dated("2028-02-29"), at("2028-02-01T12:00"), berlin).nextAt)
        val rung = AlarmPlan.stopped(AlarmPlan.ringing(flight, at("2027-01-08T04:30"), berlin))
        assertFalse(rung.active)
        val again = AlarmPlan.on(rung, at("2027-01-08T09:00"), berlin)
        assertNull("der Tag ist vorbei", again.date)
        assertEquals("eingeschaltet heißt, er klingelt", at("2027-01-09T04:30").toEpochMilli(), again.nextAt)
        assertEquals("mit Wochentagen zählt das Datum nicht", at("2026-12-30T04:30").toEpochMilli(), AlarmPlan.on(dated("2027-01-08").copy(days = AlarmPlan.EVERY_DAY), now, berlin).nextAt)
        assertEquals("auslassen gibt es nur bei wiederkehrenden", flight, AlarmPlan.skipped(flight, now, berlin))
    }

    @Test fun datumInEinerNeuenZeitzone() {
        val now = at("2027-01-07T18:00")
        val flight = AlarmPlan.on(Alarm(1, 270, date = LocalDate.parse("2027-01-08").toEpochDay()), now, berlin)
        val newYork = ZoneId.of("America/New_York")
        assertEquals("4:30 am Ort", at("2027-01-08T04:30", newYork).toEpochMilli(), AlarmPlan.planned(flight, now, newYork).nextAt)
        // In Auckland ist es schon 6 Uhr am 8.: verpasst, und das wird gesagt statt auf den 9. zu rücken.
        val auckland = AlarmPlan.planned(flight, now, ZoneId.of("Pacific/Auckland"))
        assertEquals(Due.MISSED, AlarmPlan.due(auckland, now))
    }

    private fun day(text: String) = LocalDate.parse(text).toEpochDay()

    @Test fun urlaubspause() {
        val now = at("2026-12-29T22:00")
        val until = day("2027-01-10") // Sonntag
        val daily = AlarmPlan.on(Alarm(1, seven, AlarmPlan.EVERY_DAY), now, berlin, until)
        assertEquals("am Tag nach der Pause", at("2027-01-11T07:00").toEpochMilli(), daily.nextAt)
        assertEquals("nur mittwochs", at("2027-01-13T07:00").toEpochMilli(), AlarmPlan.on(Alarm(1, seven, AlarmPlan.bit(DayOfWeek.WEDNESDAY)), now, berlin, until).nextAt)
        assertEquals("Mitternacht nach dem letzten Tag", at("2027-01-11T00:00").toEpochMilli(), AlarmPlan.on(Alarm(1, 0, AlarmPlan.EVERY_DAY), now, berlin, until).nextAt)
        assertTrue(AlarmPlan.heldBack(daily, now, berlin, until))
        assertEquals("abgelaufene Pause stört nicht", at("2026-12-30T07:00").toEpochMilli(), AlarmPlan.on(Alarm(1, seven, AlarmPlan.EVERY_DAY), now, berlin, day("2026-12-20")).nextAt)
        assertFalse(AlarmPlan.heldBack(AlarmPlan.on(Alarm(1, seven, AlarmPlan.EVERY_DAY), now, berlin), now, berlin, day("2026-12-29")))
    }

    @Test fun pauseAuslassenUndDatumZusammen() {
        val now = at("2026-12-29T22:00")
        val until = day("2027-01-10")
        val once = AlarmPlan.on(Alarm(1, seven), now, berlin, until)
        assertEquals("einmalig klingelt auch im Urlaub", at("2026-12-30T07:00").toEpochMilli(), once.nextAt)
        val flight = AlarmPlan.on(Alarm(1, 270, date = day("2027-01-08")), now, berlin, until)
        assertEquals("der Flug in der Pause auch", at("2027-01-08T04:30").toEpochMilli(), flight.nextAt)
        val daily = AlarmPlan.on(Alarm(1, seven, AlarmPlan.EVERY_DAY), now, berlin, until)
        val skipped = AlarmPlan.skipped(daily, now, berlin, until)
        assertEquals("nach der Pause einmal auslassen", at("2027-01-12T07:00").toEpochMilli(), skipped.nextAt)
        assertEquals("Pause früher beendet: klingelt morgen", at("2026-12-30T07:00").toEpochMilli(), AlarmPlan.planned(skipped.copy(nextAt = null), now, berlin).nextAt)
        val snoozed = AlarmPlan.snoozed(daily, now, 10)
        assertEquals("ein Schlummern endet nicht mit der Pause", at("2026-12-29T22:10").toEpochMilli(), AlarmPlan.planned(snoozed, now, berlin, until).triggerAt)
        val after = AlarmPlan.stopped(AlarmPlan.ringing(daily, at("2027-01-11T07:00"), berlin, until))
        assertEquals("danach wieder jeden Tag", at("2027-01-12T07:00").toEpochMilli(), after.nextAt)
    }

    /** Alle Kombinationen über ein Jahr: Nie klingelt ein eingeschalteter Wecker gar nicht, nie an einem Tag, an dem er nicht soll. */
    @Test fun einEingeschalteterWeckerHatImmerEinenNaechstenZeitpunkt() {
        for (zone in listOf(berlin, ZoneId.of("America/New_York"), ZoneId.of("Australia/Lord_Howe"))) for (minutes in listOf(0, 90, 150, seven, 1439)) for (days in 0..127 step 3) {
            var now = at("2026-12-29T22:00", zone)
            val skip = day("2027-03-28")
            val until = day("2027-03-20")
            while (now < at("2027-12-31T00:00", zone)) {
                val alarm = AlarmPlan.on(Alarm(1, minutes, days, skipDay = skip), now, zone, until)
                val next = Instant.ofEpochMilli(alarm.nextAt!!)
                val date = next.atZone(zone).toLocalDate()
                assertTrue(next > now)
                if (days != 0) {
                    assertTrue(days and AlarmPlan.bit(date.dayOfWeek) != 0)
                    assertTrue(date.toEpochDay() != skip && date.toEpochDay() > until)
                }
                now = maxOf(next, now.plusSeconds(86_400L * 9))
            }
        }
    }

    @Test fun faellig() {
        val alarm = Alarm(1, seven, nextAt = at("2026-12-29T07:00").toEpochMilli())
        assertEquals(Due.NOT_YET, AlarmPlan.due(alarm, at("2026-12-29T06:59:59")))
        assertEquals(Due.NOW, AlarmPlan.due(alarm, at("2026-12-29T07:00")))
        assertEquals(Due.NOW, AlarmPlan.due(alarm, at("2026-12-29T07:15")))
        assertEquals(Due.MISSED, AlarmPlan.due(alarm, at("2026-12-29T07:15:01")))
        assertEquals(Due.NOT_YET, AlarmPlan.due(alarm.copy(nextAt = null), at("2026-12-29T07:00")))
    }

    @Test fun nachDemKlingelnStehtDasNaechsteFest() {
        val now = at("2026-12-29T07:00")
        val daily = AlarmPlan.ringing(AlarmPlan.on(Alarm(1, seven, AlarmPlan.EVERY_DAY), at("2026-12-29T06:00"), berlin), now, berlin)
        assertEquals(at("2026-12-30T07:00").toEpochMilli(), daily.nextAt)
        assertEquals(now.toEpochMilli(), daily.ringAt)
        val once = AlarmPlan.ringing(AlarmPlan.on(Alarm(1, seven), at("2026-12-29T06:00"), berlin), now, berlin)
        assertFalse(once.enabled)
        assertNull(once.nextAt)
        assertFalse(AlarmPlan.stopped(once).active)
    }

    @Test fun schlummern() {
        val now = at("2026-12-29T07:01")
        val once = AlarmPlan.ringing(AlarmPlan.on(Alarm(1, seven), at("2026-12-29T06:00"), berlin), at("2026-12-29T07:00"), berlin)
        val snoozed = AlarmPlan.snoozed(once, now, 10)
        assertTrue("schlummert, gilt also als an", snoozed.active)
        assertEquals(at("2026-12-29T07:11").toEpochMilli(), snoozed.triggerAt)
        assertEquals("ein Neustart ändert daran nichts", snoozed.triggerAt, AlarmPlan.planned(snoozed, now, berlin).triggerAt)
        val again = AlarmPlan.ringing(snoozed, at("2026-12-29T07:11"), berlin)
        assertNull(again.snoozeAt)
        assertFalse(AlarmPlan.stopped(again).active)
    }

    @Test fun schlummernUeberMitternachtLaesstDenPlanInRuhe() {
        val late = 23 * 60 + 55
        val rung = AlarmPlan.ringing(AlarmPlan.on(Alarm(1, late, AlarmPlan.EVERY_DAY), at("2026-12-29T12:00"), berlin), at("2026-12-29T23:55"), berlin)
        val snoozed = AlarmPlan.snoozed(rung, at("2026-12-29T23:55"), 10)
        assertEquals(at("2026-12-30T00:05").toEpochMilli(), snoozed.triggerAt)
        val again = AlarmPlan.ringing(snoozed, at("2026-12-30T00:05"), berlin)
        assertEquals(at("2026-12-30T23:55").toEpochMilli(), again.nextAt)
    }

    @Test fun ausschaltenNimmtDasSchlummernWeg() {
        val snoozed = AlarmPlan.snoozed(Alarm(1, seven, AlarmPlan.EVERY_DAY), at("2026-12-29T07:00"), 10)
        assertFalse(AlarmPlan.off(snoozed).active)
        assertNull(AlarmPlan.off(snoozed).triggerAt)
        assertNull(AlarmPlan.on(snoozed, at("2026-12-29T07:01"), berlin).snoozeAt)
    }

    @Test fun beimKlingelnAusgegangen() {
        val alarm = Alarm(1, seven, ringAt = at("2026-12-29T07:00").toEpochMilli())
        assertEquals(Due.NOW, AlarmPlan.interrupted(alarm, at("2026-12-29T07:03")))
        assertEquals(Due.MISSED, AlarmPlan.interrupted(alarm, at("2026-12-29T08:00")))
        assertEquals(Due.NOT_YET, AlarmPlan.interrupted(alarm.copy(ringAt = null), at("2026-12-29T08:00")))
    }
}
