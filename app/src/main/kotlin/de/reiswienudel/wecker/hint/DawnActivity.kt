// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.hint

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import de.reiswienudel.wecker.ui.WeckerTheme
import de.reiswienudel.wecker.graph
import de.reiswienudel.wecker.ring.RingActivity
import de.reiswienudel.wecker.ring.RingState
import de.reiswienudel.wecker.ui.DawnScreen
import de.reiswienudel.wecker.ui.ink
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Wird in den Minuten vor dem Wecken langsam hell. Verstellt nur die Helligkeit dieses Fensters. Klingelt es, übernimmt der Klingelbildschirm. */
class DawnActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()
        val at = intent.getLongExtra(EXTRA_AT, 0)
        val lead = (graph.settings.settings.value.dawnMinutes * 60_000L).coerceAtLeast(60_000)
        var part by mutableFloatStateOf(0f)
        fun shine() {
            part = (1f - (at - System.currentTimeMillis()).toFloat() / lead).coerceIn(0f, 1f)
            // Das Auge sieht im Dunkeln kleine Unterschiede: am Anfang langsam, zum Schluss schneller.
            window.attributes = window.attributes.apply { screenBrightness = (0.01f + part * part).coerceAtMost(1f) }
            // Uhrzeit und Akku oben bleiben auf dem hellen Bild zu sehen.
            WindowCompat.getInsetsController(window, window.decorView).run { val light = ink(part) == Color.Black; isAppearanceLightStatusBars = light; isAppearanceLightNavigationBars = light }
        }
        shine()
        // Der Bildschirm ist an, die Mitteilung hat ihren Zweck erfüllt.
        graph.notifications.endDawn()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    shine()
                    // Kein Klingeln in Sicht, etwa weil der Wecker inzwischen aus ist: Dann bleibt der Bildschirm nicht an.
                    if (RingState.items.value.isEmpty() && System.currentTimeMillis() > at + LATE) finish()
                    delay(500)
                }
            }
        }
        lifecycleScope.launch {
            graph.alarms.alarms.first { all -> all.none { it.enabled && it.nextAt == at } }
            // Auch beim Klingeln steht sofort der nächste Tag fest. Darum kurz warten, ob es klingelt.
            delay(GRACE)
            if (RingState.items.value.isEmpty()) finish()
        }
        lifecycleScope.launch {
            RingState.items.first { it.isNotEmpty() }
            startActivity(Intent(this@DawnActivity, RingActivity::class.java))
            finish()
        }
        setContent { WeckerTheme(dark = true) { DawnScreen(at, part, onClose = ::finish) } }
    }

    companion object {
        private const val EXTRA_AT = "at"
        private const val GRACE = 5_000L

        /** So lange bleibt es hell, falls das Wecken erst vom zweiten Netz kommt. */
        private const val LATE = 90_000L
        fun intent(context: Context, at: Long): Intent = Intent(context, DawnActivity::class.java).putExtra(EXTRA_AT, at).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
