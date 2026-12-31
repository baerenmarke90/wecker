// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.calendar

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ProviderInfo
import android.content.pm.Signature
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FirstEventTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val berlin = ZoneId.of("Europe/Berlin")
    private val day = LocalDate.parse("2026-12-30")
    private val begin = day.atTime(8, 30).atZone(berlin).toInstant().toEpochMilli()
    private val source = CalendarSource(context, CoroutineScope(SupervisorJob() + Dispatchers.Default))
    private val evening = LocalDateTime.parse("2026-12-29T22:00").atZone(berlin)

    private val calyni = "de.reiswienudel.kalender"

    private fun answer(at: Any? = begin, title: String? = "Zahnarzt", address: String? = "kalender://termin/1") =
        MatrixCursor(arrayOf("begin", "title", "address")).apply { addRow(arrayOf(at, title, address)) }

    private fun read(answer: Cursor?) = CalendarSource.read(answer, calyni, day, berlin)

    @Test fun nimmtNurEineRichtigeAntwort() {
        val event = read(answer())!!
        assertEquals(begin, event.begin)
        assertEquals("Zahnarzt", event.title)
        assertEquals("geöffnet wird nur Calyni", calyni, event.open?.`package`)
        assertEquals("kalender://termin/1", event.open?.dataString)
        assertEquals("ohne Titel nur die Uhrzeit", "", read(answer(title = null))!!.title)
        assertNull("ohne Adresse nicht zu öffnen", read(answer(address = null))!!.open)
        assertEquals(100, read(answer(title = "x".repeat(5000)))!!.title.length)
        assertNull("kein Termin", read(MatrixCursor(arrayOf("begin", "title", "address"))))
        assertNull("anderer Tag", read(answer(at = begin + 86_400_000)))
        assertNull("falscher Typ", read(answer(at = "acht")))
        assertNull("Spalte fehlt", read(MatrixCursor(arrayOf("title")).apply { addRow(arrayOf("x")) }))
        assertNull(read(null))
    }

    @Test fun nachMitternachtZaehltDerNeueTag() {
        assertEquals(day, CalendarSource.dayToShow(evening))
        assertEquals(day, CalendarSource.dayToShow(LocalDateTime.parse("2026-12-30T01:30").atZone(berlin)))
        assertEquals(LocalDate.parse("2026-12-31"), CalendarSource.dayToShow(LocalDateTime.parse("2026-12-30T07:00").atZone(berlin)))
    }

    @Test fun ohneCalyniFehltNurDieZeile() = runBlocking { assertNull(source.firstEvent(evening.toInstant(), berlin)) }

    private class Fake(val reply: () -> Cursor?) : ContentProvider() {
        var asked: String? = null
        override fun onCreate() = true
        override fun query(uri: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor? { asked = uri.toString(); return reply() }
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, s: String?, a: Array<String>?) = 0
    }

    private fun install(provider: ContentProvider, ours: Boolean) {
        val id = calyni
        shadowOf(context.packageManager).installPackage(PackageInfo().apply {
            packageName = id
            applicationInfo = ApplicationInfo().apply { packageName = id; enabled = true }
            providers = arrayOf(ProviderInfo().apply { packageName = id; name = "$id.Auskunft"; authority = "$id.firstevent"; exported = true })
            @Suppress("DEPRECATION") signatures = arrayOf(Signature(if (ours) "0a0b" else "0c0d"))
        })
        @Suppress("DEPRECATION") shadowOf(context.packageManager).getInternalMutablePackageInfo(context.packageName).signatures = arrayOf(Signature("0a0b"))
        ShadowContentResolver.registerProviderInternal("$id.firstevent", provider)
    }

    @Test fun fragtDasEchteCalyni() = runBlocking {
        val fake = Fake { answer() }
        install(fake, true)
        assertEquals("Zahnarzt", source.firstEvent(evening.toInstant(), berlin)?.title)
        assertEquals("content://$calyni.firstevent/day/2026-12-30", fake.asked)
    }

    @Test fun fragtKeinFremdesMitGleichemNamen() = runBlocking {
        val fake = Fake { answer() }
        install(fake, false)
        assertNull(source.firstEvent(evening.toInstant(), berlin))
        assertNull(fake.asked)
    }

    @Test fun stuerztNichtMitUndWartetNichtEwig() = runBlocking {
        install(Fake { throw IllegalStateException("kaputt") }, true)
        assertNull(source.firstEvent(evening.toInstant(), berlin))
        install(Fake { Thread.sleep(6_000); answer() }, true)
        val start = System.nanoTime()
        assertNull(source.firstEvent(evening.toInstant(), berlin))
        assertTrue("höchstens zwei Sekunden", System.nanoTime() - start < 4_000_000_000)
        assertNull("und solange keine zweite Frage", source.firstEvent(evening.toInstant(), berlin))
    }
}
