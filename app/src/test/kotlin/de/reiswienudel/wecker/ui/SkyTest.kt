// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyTest {
    private val berlin = ZoneId.of("Europe/Berlin")
    private val winter = Sky.sun(LocalDate.of(2026, 12, 31), berlin)
    private val summer = Sky.sun(LocalDate.of(2027, 6, 21), berlin)

    private fun contrast(a: Color, b: Color): Float = (maxOf(a.luminance(), b.luminance()) + 0.05f) / (minOf(a.luminance(), b.luminance()) + 0.05f)

    @Test fun sonneGehtImWinterSpaetAufUndImSommerFrueh() {
        assertTrue("$winter", winter.rise in 480f..520f && winter.set in 970f..1010f)
        assertTrue("$summer", summer.rise in 290f..330f && summer.set in 1270f..1310f)
        assertEquals(Sky.Sun(360f, 1080f), Sky.sun(LocalDate.of(2027, 1, 1), ZoneId.of("Asia/Tokyo")))
        assertTrue(Sky.isDay(720f, winter)); assertFalse(Sky.isDay(1200f, winter)); assertFalse(Sky.isDay(120f, winter))
    }

    /** Weiße Schrift steht in der oberen Hälfte, dort muss sie zu jeder Minute lesbar sein. */
    @Test fun weisseSchriftIstZuJederZeitLesbar() {
        for (sun in listOf(winter, summer, Sky.Sun(360f, 1080f))) for (minute in 0 until 1440 step 5) {
            val colors = Sky.colors(minute.toFloat(), sun)
            for (part in listOf(0f, 0.5f, 1f)) {
                val value = contrast(Color.White, lerp(colors.top, colors.middle, part))
                assertTrue("$minute $sun $value", value >= 4.5f)
            }
        }
    }

    @Test fun schriftAufDenKartenIstLesbar() {
        for (faces in listOf(LightFaces, DarkFaces)) for ((rank, face) in faces) for (color in listOf(face.title, face.sub, face.action)) {
            assertTrue("$rank ${contrast(face.area, color)}", contrast(face.area, color) >= 4.5f)
        }
    }

    @Test fun mondUndSonneZiehenVonLinksNachRechts() {
        val night = Sky.along(winter.rise, winter)
        assertEquals(0f, Sky.along(winter.set, winter), 0.001f)
        assertTrue(night in 0.6f..0.75f)
        assertEquals(0f, Sky.height(0f, winter), 0.001f); assertEquals(0f, Sky.height(night, winter), 0.001f)
        assertEquals(1f, Sky.height(night / 2, winter), 0.001f); assertEquals(1f, Sky.height((1 + night) / 2, winter), 0.001f)
    }

    @Test fun aufDerBahnStehenNurDieWeckerDerNaechstenStunden() {
        val now = LocalDate.of(2026, 12, 31).atTime(20, 15).atZone(berlin).toInstant().toEpochMilli()
        val hour = 3_600_000L
        assertEquals(listOf(285f, 430f), Sky.marks(listOf(now + 11 * hour - 5 * 60_000, now + 8 * hour + 30 * 60_000, now + 30 * hour, now - hour), now, berlin))
    }
}
