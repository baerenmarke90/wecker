// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.hint

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.util.Log
import de.reiswienudel.wecker.graph
import de.reiswienudel.wecker.ring.RingState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Gute-Nacht-Blick und Hellwerden. Beides ist Beiwerk und läuft getrennt vom Wecken: Geht hier etwas schief, klingelt es trotzdem. */
class HintReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending: PendingResult? = goAsync()
        val graph = context.graph
        graph.scope.launch {
            try {
                when (intent.data?.schemeSpecificPart) {
                    NIGHT -> graph.sayGoodNight(context)
                    DAWN -> {
                        val alarm = graph.alarms.dawning()
                        graph.alarms.planDawn()
                        val power = context.getSystemService(PowerManager::class.java)
                        // Im Hauptthread wie der Klingeldienst: Beginnt im selben Augenblick ein anderer Wecker, kommt eins nach dem anderen, und das Klingeln gewinnt.
                        withContext(Dispatchers.Main) {
                            val now = graph.time.now().toEpochMilli()
                            // Wer das Handy gerade benutzt oder schon geweckt wird, braucht kein Licht. Und wer es dunkel gemacht hat, bekommt vor diesem Wecken kein zweites.
                            if (alarm?.nextAt != null && now >= graph.dawnFor && !power.isInteractive && RingState.items.value.isEmpty()) {
                                // Bis der Bildschirm an ist, darf das Handy nicht wieder einschlafen.
                                power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "wecker:hell").acquire(10_000)
                                graph.dawnFor = alarm.nextAt
                                graph.notifications.dawn(alarm.nextAt, now)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w("Wecker", "Hinweis nicht gezeigt", e)
            } finally {
                pending?.finish()
            }
        }
    }

    companion object {
        private const val NIGHT = "NIGHT"
        private const val DAWN = "DAWN"
        fun night(context: Context): Intent = Intent(context, HintReceiver::class.java).setData(Uri.parse("wecker:$NIGHT"))
        fun dawn(context: Context): Intent = Intent(context, HintReceiver::class.java).setData(Uri.parse("wecker:$DAWN"))
    }
}
