// SPDX-License-Identifier: GPL-3.0-only
// Aus Fossify Clock (receivers/RescheduleAlarmsReceiver.kt), Copyright der Mitwirkenden von Simple Mobile Tools und Fossify.
// Geändert ab dem 29.12.2026 für „Wecker“ von Reis wie Nudel: auch vor dem ersten Entsperren und wenn das genaue Wecken wieder erlaubt ist, dazu Timer und Stoppuhr.
package de.reiswienudel.wecker.alarm

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import de.reiswienudel.wecker.graph
import kotlinx.coroutines.launch

/** Android vergisst beim Ausschalten alle Wecker. Hier werden sie neu gestellt, ebenso nach Update, verstellter Uhr und neuer Zeitzone. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in ACTIONS) return
        val pending = goAsync()
        val graph = context.graph
        graph.scope.launch {
            try {
                graph.reschedule(replaced = intent.action == Intent.ACTION_MY_PACKAGE_REPLACED)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        /** Kurz nach einem Wecker, siehe [AlarmScheduler]. */
        const val ACTION_CHECK = "de.reiswienudel.wecker.CHECK"

        private val ACTIONS = setOf(
            ACTION_CHECK,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
        )
    }
}
