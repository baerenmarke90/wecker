// SPDX-License-Identifier: GPL-3.0-only
// Aus Fossify Clock (activities/AlarmActivity.kt), Copyright der Mitwirkenden von Simple Mobile Tools und Fossify.
// Geändert ab dem 29.12.2026 für „Wecker“ von Reis wie Nudel: neu in Compose, zwei große Knöpfe statt eines Schiebers.
package de.reiswienudel.wecker.ring

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import android.graphics.Color
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import de.reiswienudel.optik.isDark
import de.reiswienudel.wecker.ui.WeckerTheme
import de.reiswienudel.wecker.graph
import de.reiswienudel.wecker.ui.RingScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Der Klingelbildschirm. Steht über dem Sperrbildschirm und schaltet den Bildschirm ein, entsperrt aber nichts. */
class RingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Dahinter liegt immer der Himmel, darum helle Symbole.
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        // Wurde es vorher langsam hell, soll es beim Klingeln nicht wieder dunkler werden.
        if (System.currentTimeMillis() - graph.dawnFor in 0..120_000L) window.attributes = window.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL }
        lifecycleScope.launch {
            // Beendet Android die App beim Klingeln, kommt dieser Bildschirm vor dem Klingeldienst zurück. Dann nicht gleich wieder schließen.
            withTimeoutOrNull(BACK) { RingState.items.first { it.isNotEmpty() } }
            RingState.items.first { it.isEmpty() }
            finish()
        }
        setContent {
            val settings by graph.settings.settings.collectAsState()
            val items by RingState.items.collectAsState()
            // Zurück schlösse nur den Bildschirm, und es klingelte weiter ohne sichtbaren Knopf.
            BackHandler {}
            WeckerTheme(settings.theme.isDark()) {
                RingScreen(items, settings.snoozeMinutes, onSnooze = { startService(RingService.snoozeIntent(this)) }, onStop = { startService(RingService.stopIntent(this)) })
            }
        }
    }

    private companion object {
        const val BACK = 4_000L
    }
}
