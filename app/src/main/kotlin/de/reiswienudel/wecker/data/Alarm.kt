// SPDX-License-Identifier: GPL-3.0-only
// Aus Fossify Clock (models/Alarm.kt), Copyright der Mitwirkenden von Simple Mobile Tools und Fossify.
// Geändert ab dem 29.12.2026 für „Wecker“ von Reis wie Nudel: Room statt eigener Tabelle, feste Klingelzeitpunkte statt „heute“ und „morgen“.
package de.reiswienudel.wecker.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Ein Wecker. [minutes] ist die Uhrzeit in Minuten seit Mitternacht, [days] die Wochentage als Bits (Montag = 1, Sonntag = 64), 0 heißt einmalig.
 *
 * Alle Zeitpunkte sind Millisekunden seit 1970. Sie stehen in der Datenbank, damit nach einem Neustart feststeht, was in der Zwischenzeit fällig war:
 * [nextAt] ist das nächste planmäßige Klingeln, [snoozeAt] das Ende des Schlummerns, [ringAt] steht, solange der Wecker klingelt.
 * [day] ist bei einmaligen Weckern der Tag (seit 1970). So bleibt es nach einem Wechsel der Zeitzone derselbe Tag und dieselbe Uhrzeit.
 */
@Entity(tableName = "alarms")
data class Alarm(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val minutes: Int,
    val days: Int = 0,
    val enabled: Boolean = true,
    val vibrate: Boolean = true,
    /** `null` ist der Weckton des Handys, leer heißt ohne Ton. */
    val soundUri: String? = null,
    val soundTitle: String? = null,
    val label: String = "",
    val day: Long? = null,
    val nextAt: Long? = null,
    val snoozeAt: Long? = null,
    val ringAt: Long? = null,
    /** An diesem Tag (seit 1970) klingelt ein wiederkehrender Wecker ausnahmsweise nicht: „Morgen nicht“. */
    val skipDay: Long? = null,
    /** So oft hat er seit dem letzten planmäßigen Klingeln von selbst geschlummert, weil niemand reagiert hat. */
    @ColumnInfo(defaultValue = "0") val tries: Int = 0,
    /** Ein gewählter Tag (seit 1970) für einen einmaligen Wecker, etwa für einen Flug. Anders als [day] rückt er nie von selbst weiter. */
    val date: Long? = null,
    /** Bleibt an Feiertagen still: der Name einer `Region`, sonst `null`. Nur für wiederkehrende. */
    val holidays: String? = null,
    /** An diesem Feiertag (seit 1970) klingelt er trotzdem: „Doch klingeln“. */
    val ringDay: Long? = null,
    /** Schichtplan: Nach so vielen Wochen geht es von vorn los, 0 heißt jede Woche. In welchen davon er klingelt, sagen die Bits in [weekMask]. */
    @ColumnInfo(defaultValue = "0") val weeks: Int = 0,
    @ColumnInfo(defaultValue = "0") val weekMask: Int = 0,
) {
    val repeats: Boolean get() = days != 0

    /** Ein einmaliger Wecker ist nach dem Klingeln aus. Solange er klingelt oder schlummert, zählt er trotzdem als an, sonst ließe er sich in der Liste nicht ausschalten. */
    val active: Boolean get() = enabled || snoozeAt != null || ringAt != null

    /** Wann das nächste Mal etwas klingelt, planmäßig oder nach dem Schlummern. */
    val triggerAt: Long? get() = listOfNotNull(nextAt, snoozeAt).minOrNull()
}

/** Kein Ton. */
const val SILENT = ""
