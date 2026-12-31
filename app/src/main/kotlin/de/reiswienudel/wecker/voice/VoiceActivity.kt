// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.voice

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import de.reiswienudel.wecker.HauptActivity
import de.reiswienudel.wecker.R
import de.reiswienudel.wecker.Tab
import de.reiswienudel.wecker.graph
import de.reiswienudel.wecker.ui.Obstacle
import de.reiswienudel.wecker.ui.TimeTexts
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

/**
 * Nimmt „Stell einen Wecker auf 7“ entgegen, ohne eigenes Fenster. Es kommt immer nur etwas dazu, und es ist immer zu sehen: als kurze Meldung,
 * oder die App geht auf, wenn etwas am Handy den Wecker am Klingeln hindert.
 */
class VoiceActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Nach dem Drehen nicht noch einmal stellen.
        if (savedInstanceState != null) return finish()
        handle(intent)
    }

    /** „Um 6 und um 7“: Der zweite Auftrag kommt, während der erste noch läuft. Ohne das ginge er still verloren. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private var open = 0

    private fun handle(intent: Intent) {
        val request = VoiceRequest.read(intent)
        if (request == null) { if (open == 0) finish(); return }
        open++
        // Gespeichert wird außerhalb dieses Fensters: Schließt Android es vorher, steht der Wecker trotzdem.
        val work = graph.scope.async { runCatching { take(request) }.onFailure { Log.e("Wecker", "Auftrag nicht gestellt", it) }.getOrNull() }
        lifecycleScope.launch {
            val done = work.await()
            when {
                done == null -> startActivity(HauptActivity.intent(this@VoiceActivity, if (request is VoiceRequest.SetTimer) Tab.TIMERS else Tab.ALARMS))
                done.open != null -> startActivity(done.open)
            }
            open--
            done?.text?.let { Toast.makeText(applicationContext, it, Toast.LENGTH_LONG).show() } // Ohne eigenes Fenster gibt es keinen anderen Platz.
            if (open == 0) finish()
        }
    }

    private class Done(val text: String?, val open: Intent?)

    private suspend fun take(request: VoiceRequest): Done {
        // Zuerst alles Bestehende stellen: War die App beendet oder ist das Handy neu, ginge der Umzug sonst später über das hinweg, was jetzt dazukommt.
        graph.reschedule()
        return set(request)
    }

    private suspend fun set(request: VoiceRequest): Done = when (request) {
        is VoiceRequest.SetAlarm -> {
            val alarm = graph.alarms.add(request.alarm)
            val text = if (alarm == null) getString(R.string.too_many) else getString(R.string.voice_alarm, TimeTexts.time(this, alarm.minutes)) + " " + TimeTexts.rings(this, alarm, graph.settings.settings.value.pausedUntil).orEmpty()
            val blocked = Obstacle.find(this, graph.scheduler).isNotEmpty()
            Done(text, if (alarm == null || blocked || !request.quiet) HauptActivity.intent(this, Tab.ALARMS, warn = blocked) else null)
        }
        is VoiceRequest.SetTimer -> {
            val added = graph.timers.add(request.length, request.label, outside = true)
            val text = if (added) getString(R.string.voice_timer, TimeTexts.length(this, request.length)) else getString(R.string.too_many_timers)
            Done(text, if (added && request.quiet) null else HauptActivity.intent(this, Tab.TIMERS))
        }
        VoiceRequest.AskAlarm -> Done(null, HauptActivity.intent(this, Tab.ALARMS, new = true))
        VoiceRequest.AskTimer -> Done(null, HauptActivity.intent(this, Tab.TIMERS, new = true))
    }
}
