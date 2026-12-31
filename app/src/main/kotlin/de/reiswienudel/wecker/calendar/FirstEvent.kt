// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.calendar

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.util.Log
import de.reiswienudel.wecker.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** Der erste Termin eines Tages. Der Titel kann fehlen, dann steht nur die Uhrzeit da. [open] öffnet ihn im Kalender. */
class FirstEvent(val begin: Long, val title: String, val open: Intent?)

/**
 * Fragt die Kalender-App Calyni nach dem ersten Termin, ohne Berechtigung zum Kalenderlesen und nur über Androids normale Schnittstelle:
 * `content://<Paket>.firstevent/day/<JJJJ-MM-TT>`. Die Antwort ist höchstens eine Zeile mit `begin`, `title` und `address`, der Adresse zum Öffnen.
 *
 * Es ist eine Zugabe. Fehlt Calyni, ist es nicht echt, antwortet es nicht oder unverständlich, fehlt die Zeile und sonst nichts.
 * Wecker stellen und klingeln wartet nie darauf.
 */
class CalendarSource(private val context: Context, private val scope: CoroutineScope) {
    /** Eine hängende Frage darf nur sich selbst aufhalten: Solange sie läuft, wird keine zweite gestellt, sondern auf ihre Antwort gewartet. */
    @Volatile
    private var running: Deferred<FirstEvent?>? = null

    suspend fun firstEvent(now: Instant, zone: ZoneId): FirstEvent? {
        // Vorerst nur in der Testfassung. Aus dem Play Store haben beide Apps verschiedene Schlüssel und erkennen sich nicht.
        if (!BuildConfig.DEBUG) return null
        val app = PACKAGES.firstOrNull(::genuine) ?: return null
        val day = dayToShow(now.atZone(zone))
        // Der Aufruf lässt sich nicht abbrechen, darum läuft er für sich, und hier wird nur so lange gewartet.
        val answer = running?.takeIf { it.isActive } ?: scope.async(Dispatchers.IO) {
            try {
                context.contentResolver.query(Uri.parse("content://$app.firstevent/day/$day"), null, null, null, null).use { read(it, app, day, zone) }
            } catch (e: Exception) {
                Log.i("Wecker", "Kein Termin aus dem Kalender: ${e.javaClass.simpleName}")
                null
            }
        }.also { running = it }
        return withTimeoutOrNull(PATIENCE) { answer.await() }?.takeIf { Instant.ofEpochMilli(it.begin).atZone(zone).toLocalDate() == day }
    }

    /** Nur eine App mit demselben Signaturschlüssel. Eine fremde mit gleichem Namen könnte hier sonst Text und Ziel vorgeben. */
    private fun genuine(id: String): Boolean = runCatching {
        val packages = context.packageManager
        packages.getApplicationInfo(id, 0).enabled && packages.checkSignatures(context.packageName, id) == PackageManager.SIGNATURE_MATCH &&
            // Ist Calyni ohne diese Auskunft installiert, könnte eine andere App die Adresse belegt haben.
            packages.resolveContentProvider("$id.firstevent", 0)?.packageName == id
    }.getOrDefault(false)

    companion object {
        private const val PATIENCE = 2_000L
        private const val CALYNI = "de.reiswienudel.kalender"

        /** Zur Testfassung gehört zuerst die Testfassung. */
        private val PACKAGES = if (BuildConfig.DEBUG) listOf("$CALYNI.debug", CALYNI) else listOf(CALYNI)

        /** Abends zählt der morgige Tag. Wer nach Mitternacht noch wach ist, meint mit „morgen früh“ schon den neuen. */
        fun dayToShow(now: ZonedDateTime): LocalDate = if (now.hour < 4) now.toLocalDate() else now.toLocalDate().plusDays(1)

        /** Prüft die Antwort: eine Zeile, ein Beginn am richtigen Tag. Alles andere gilt als keine Antwort. Die Adresse geht unbesehen an Calyni zurück. */
        fun read(answer: Cursor?, app: String, day: LocalDate, zone: ZoneId): FirstEvent? {
            if (answer == null || !answer.moveToFirst()) return null
            val column = answer.getColumnIndex("begin")
            if (column < 0 || answer.getType(column) != Cursor.FIELD_TYPE_INTEGER) return null
            val begin = answer.getLong(column)
            if (Instant.ofEpochMilli(begin).atZone(zone).toLocalDate() != day) return null
            fun text(name: String) = answer.getColumnIndex(name).takeIf { it >= 0 && answer.getType(it) == Cursor.FIELD_TYPE_STRING }?.let(answer::getString).orEmpty().trim()
            val address = text("address").ifEmpty { null }
            return FirstEvent(begin, text("title").take(100), address?.let { open(app, it) })
        }

        private fun open(app: String, address: String): Intent = Intent(Intent.ACTION_VIEW, Uri.parse(address)).setPackage(app)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
