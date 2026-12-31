// SPDX-License-Identifier: GPL-3.0-only
// Aus Fossify Clock (models/Timer.kt und models/TimerState.kt), Copyright der Mitwirkenden von Simple Mobile Tools und Fossify.
// Geändert ab dem 29.12.2026 für „Wecker“ von Reis wie Nudel: Ende als Zeitpunkt statt laufender Zähler, damit der Timer ohne Dienst auskommt.
package de.reiswienudel.wecker.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class TimerState { IDLE, RUNNING, PAUSED, RINGING }

/**
 * Ein Timer über [length] Millisekunden. Läuft er, zählt [endElapsed] auf der Uhr seit dem Einschalten des Handys, die keiner verstellen kann.
 * Nach einem Neustart beginnt diese Uhr neu, dann hilft [endAt] (Millisekunden seit 1970). [boot] sagt, zu welchem Einschalten [endElapsed] gehört.
 */
@Entity(tableName = "timers")
data class Timer(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val length: Long,
    val label: String = "",
    val state: TimerState = TimerState.IDLE,
    /** Was beim Anhalten noch übrig war. */
    val left: Long = length,
    val endElapsed: Long = 0,
    val endAt: Long = 0,
    val boot: Int = 0,
)
