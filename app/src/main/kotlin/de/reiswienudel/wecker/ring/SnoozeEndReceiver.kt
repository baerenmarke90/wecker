// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.ring

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import de.reiswienudel.wecker.graph
import kotlinx.coroutines.launch

/** „Schlummern beenden“ in der Mitteilung. */
class SnoozeEndReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(EXTRA_ID, 0)
        val pending: PendingResult? = goAsync()
        val graph = context.graph
        graph.scope.launch {
            try {
                graph.alarms.endSnooze(id)
            } finally {
                pending?.finish()
            }
        }
    }

    companion object {
        private const val EXTRA_ID = "id"
        fun intent(context: Context, id: Int): Intent = Intent(context, SnoozeEndReceiver::class.java).putExtra(EXTRA_ID, id)
    }
}
