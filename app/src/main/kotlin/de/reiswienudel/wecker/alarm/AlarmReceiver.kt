// SPDX-License-Identifier: GPL-3.0-only
// Aus Fossify Clock (receivers/AlarmReceiver.kt), Copyright der Mitwirkenden von Simple Mobile Tools und Fossify.
// Geändert ab dem 29.12.2026 für „Wecker“ von Reis wie Nudel: gibt nur weiter und hält das Handy wach, bis der Klingeldienst übernimmt.
package de.reiswienudel.wecker.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import de.reiswienudel.wecker.graph
import de.reiswienudel.wecker.ring.RingKind
import de.reiswienudel.wecker.ring.RingService
import kotlinx.coroutines.launch

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val data = intent.data ?: return
        val kind = RingKind.entries.firstOrNull { it.name == data.schemeSpecificPart.substringBefore('/') } ?: return
        val id = data.schemeSpecificPart.substringAfter('/').toIntOrNull() ?: return
        // Sofort und nicht erst nach einem Blick in die Datenbank: Nur hier erlaubt Android den Start aus dem Hintergrund.
        try {
            RingService.start(context, kind, id)
        } catch (e: IllegalStateException) {
            // Android 12 ohne die Erlaubnis für genaue Wecker: Dann darf der Klingeldienst nicht starten.
            Log.w("Wecker", "Klingeldienst darf nicht starten, nehme die laute Mitteilung", e)
            val pending: PendingResult? = goAsync()
            val graph = context.graph
            graph.scope.launch {
                try {
                    graph.ringByNotification(kind, id)
                } finally {
                    pending?.finish()
                }
            }
        }
    }
}
