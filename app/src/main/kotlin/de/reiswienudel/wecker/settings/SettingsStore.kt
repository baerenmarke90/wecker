// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.settings

import android.content.Context
import androidx.core.content.edit
import de.reiswienudel.optik.ThemeMode
import de.reiswienudel.wecker.alarm.Region
import de.reiswienudel.wecker.stopwatch.Stopwatch
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val snoozeMinutes: Int = 10,
    /** So lange klingelt ein Wecker höchstens. */
    val limitMinutes: Int = 10,
    /** Leise anfangen und lauter werden. */
    val gentle: Boolean = true,
    /** Urlaubspause: der letzte Tag ohne wiederkehrende Wecker, in Tagen seit 1970. Danach endet sie von selbst. */
    val pausedUntil: Long? = null,
    /** So viele Minuten vor dem Wecken wird der Bildschirm langsam heller, 0 heißt gar nicht. */
    val dawnMinutes: Int = 0,
    /** Gute-Nacht-Blick: abends eine stille Mitteilung, um [nightAt] Minuten nach Mitternacht. */
    val night: Boolean = true,
    val nightAt: Int = 21 * 60,
    /** Das zuletzt gewählte Bundesland, Vorschlag für den nächsten Wecker. */
    val region: Region = Region.ALL,
    /** Größe der Uhr auf dem Startbildschirm in Prozent. Wie groß dort die App-Symbole sind, verrät Android nicht. */
    val clockSize: Int = 100,
    /** Um so viele Punkte sitzt sie tiefer, und so groß ist ihr Name in Prozent, 0 heißt ohne. */
    val clockShift: Int = 0,
    val clockName: Int = 100,
) {
    /** Der letzte Tag der Pause, solange sie läuft. */
    fun pause(today: LocalDate = LocalDate.now()): LocalDate? = pausedUntil?.let(LocalDate::ofEpochDay)?.takeIf { it >= today }
}

/** Übernommen vom alten Handy: so viele Wecker sind gestellt, und ob dabei eigene Töne verloren gingen. */
data class Moved(val alarms: Int, val sounds: Boolean)

/** Einstellungen und der Stand der Stoppuhr. [context] zeigt auf den Speicher, der schon vor dem ersten Entsperren offen ist. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("einstellungen", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val settings: StateFlow<Settings> = state

    private fun read() = Settings(
        theme = ThemeMode.entries.firstOrNull { it.name == prefs.getString("theme", null) } ?: ThemeMode.SYSTEM,
        snoozeMinutes = prefs.getInt("snooze", 10),
        limitMinutes = prefs.getInt("limit", 10),
        gentle = prefs.getBoolean("gentle", true),
        pausedUntil = if (prefs.contains("pause")) prefs.getLong("pause", 0) else null,
        dawnMinutes = prefs.getInt("dawn", 0),
        night = prefs.getBoolean("night", true),
        nightAt = prefs.getInt("night_at", 21 * 60),
        region = Region.entries.firstOrNull { it.name == prefs.getString("region", null) } ?: Region.ALL,
        clockSize = prefs.getInt("clock_scale", 100),
        clockShift = prefs.getInt("clock_shift", 0),
        clockName = prefs.getInt("clock_name", 100),
    )

    fun update(change: (Settings) -> Settings) {
        val new = change(state.value)
        prefs.edit {
            putString("theme", new.theme.name)
            putInt("snooze", new.snoozeMinutes)
            putInt("limit", new.limitMinutes)
            putBoolean("gentle", new.gentle)
            putInt("dawn", new.dawnMinutes)
            putBoolean("night", new.night)
            putInt("night_at", new.nightAt)
            putString("region", new.region.name)
            putInt("clock_scale", new.clockSize)
            putInt("clock_shift", new.clockShift)
            putInt("clock_name", new.clockName)
            if (new.pausedUntil != null) putLong("pause", new.pausedUntil) else remove("pause")
        }
        state.value = new
    }

    /** Das Einschalten des Handys, zu dem zuletzt geplant wurde. Eine andere Zahl heißt: Es gab einen Neustart. */
    var boot: Int
        get() = prefs.getInt("boot", -1)
        set(value) = prefs.edit { putInt("boot", value) }

    /** Wann die App auf diesem Handy installiert wurde. Steht hier eine andere Zeit, kommen die Daten aus Androids Sicherung. */
    var installed: Long
        get() = prefs.getLong("installed", 0)
        set(value) = prefs.edit { putLong("installed", value) }

    private val movedState = MutableStateFlow(if (prefs.contains("moved")) Moved(prefs.getInt("moved", 0), prefs.getBoolean("moved_sounds", false)) else null)

    /** Nach dem Umzug auf ein neues Handy, bis die Meldung dazu gelesen ist. */
    val moved: StateFlow<Moved?> = movedState

    fun setMoved(moved: Moved?) {
        prefs.edit {
            if (moved == null) remove("moved") else putInt("moved", moved.alarms)
            putBoolean("moved_sounds", moved?.sounds == true)
        }
        movedState.value = moved
    }

    private val recentState = MutableStateFlow(prefs.getString("recent", null).orEmpty().split(' ').mapNotNull { it.toLongOrNull() })

    /** Die zuletzt benutzten Timer-Dauern in Millisekunden, die neueste zuerst. */
    val recent: StateFlow<List<Long>> = recentState

    fun used(length: Long) {
        val new = (listOf(length) + recentState.value).distinct().take(RECENT)
        prefs.edit { putString("recent", new.joinToString(" ")) }
        recentState.value = new
    }

    var stopwatch: Stopwatch
        get() = Stopwatch.load(prefs.getString("stopwatch", null))
        set(value) = prefs.edit { putString("stopwatch", value.save()) }

    private companion object {
        const val RECENT = 3
    }
}
