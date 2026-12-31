// SPDX-License-Identifier: GPL-3.0-only
// Aus Fossify Clock (extensions/Context.kt), Copyright der Mitwirkenden von Simple Mobile Tools und Fossify.
// Geändert ab dem 29.12.2026 für „Wecker“ von Reis wie Nudel: nur noch das Stellen beim System, kein Hinweis zehn Minuten vorher, Rückfall ohne genaue Zeiten.
package de.reiswienudel.wecker.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import de.reiswienudel.wecker.HauptActivity
import de.reiswienudel.wecker.Tab
import de.reiswienudel.wecker.hint.HintReceiver
import de.reiswienudel.wecker.ring.RingKind

/** Stellt Wecker und Timer beim System. Dort hat jeder genau einen Eintrag, ein neuer ersetzt den alten. */
class AlarmScheduler(private val context: Context) {
    private val manager = context.getSystemService(AlarmManager::class.java)

    /** Darf die App auf die Minute genau wecken? Ab Android 13 immer, davor lässt es sich in den Einstellungen abschalten. */
    val exact: Boolean get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()

    /**
     * `setAlarmClock` ist der einzige Weg, den Android auch im Stromsparmodus und im Tiefschlaf nicht verschiebt. Es holt das Handy
     * vorher aus dem Tiefschlaf und zeigt das Weckersymbol in der Statusleiste.
     */
    fun alarm(id: Int, at: Long) {
        val fire = fire(RingKind.ALARM, id)
        if (exact) {
            manager.setAlarmClock(AlarmManager.AlarmClockInfo(at, open(Tab.ALARMS)), fire)
            for (after in CHECK_AFTER) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at + after, check(id, after))
        } else {
            // Ein paar Minuten zu spät ist besser als gar nicht. Die Liste weist darauf hin.
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, fire)
        }
    }

    /** Timer laufen auf der Uhr seit dem Einschalten und zeigen kein Weckersymbol. */
    fun timer(id: Int, elapsed: Long) {
        val fire = fire(RingKind.TIMER, id)
        if (exact) {
            manager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, elapsed, fire)
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, elapsed, fire)
        }
    }

    fun cancel(kind: RingKind, id: Int) {
        manager.cancel(fire(kind, id))
        if (kind == RingKind.ALARM) for (after in CHECK_AFTER) manager.cancel(check(id, after))
    }

    /** Hellwerden vor dem Wecken und Gute-Nacht-Blick. Jeder hat einen Eintrag für die ganze App, `null` nimmt ihn weg. */
    fun dawn(at: Long?) = hint(HintReceiver.dawn(context), at)
    fun night(at: Long?) = hint(HintReceiver.night(context), at)

    private fun hint(intent: Intent, at: Long?) {
        val fire = PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        when {
            at == null -> manager.cancel(fire)
            // Bis Android 11 darf eine App im Tiefschlaf nur alle neun Minuten einmal wecken. Dieser Platz gehört Timern und dem zweiten Netz.
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S -> manager.setExact(AlarmManager.RTC_WAKEUP, at, fire)
            exact -> manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, fire)
            else -> manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, fire)
        }
    }

    /**
     * Das zweite Netz: Hat der Wecker geklingelt, ist dieser Eintrag schon ersetzt oder gelöscht. Kommt er doch an, ging das Wecken verloren, zum
     * Beispiel weil Android die App in dieser Sekunde sicherte (am Emulator gesehen). Dann wird neu gestellt, und was noch fällig ist, klingelt sofort.
     */
    private fun check(id: Int, after: Long): PendingIntent = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, RescheduleReceiver::class.java).setAction(RescheduleReceiver.ACTION_CHECK).setData(Uri.parse("wecker:CHECK/$id/$after")),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Die Adresse unterscheidet die Einträge, Zusatzangaben allein täten das nicht. */
    private fun fire(kind: RingKind, id: Int): PendingIntent = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, AlarmReceiver::class.java).setData(Uri.parse("wecker:${kind.name}/$id")),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun open(tab: Tab): PendingIntent = PendingIntent.getActivity(
        context, tab.ordinal, HauptActivity.intent(context, tab), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private companion object {
        /** Millisekunden nach dem Wecker. Zweimal, falls die Sicherung beim ersten Mal noch läuft. */
        val CHECK_AFTER = listOf(15_000L, 60_000L)
    }
}
