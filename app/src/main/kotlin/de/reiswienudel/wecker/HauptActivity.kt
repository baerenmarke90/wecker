// SPDX-License-Identifier: GPL-3.0-only
// Aus Fossify Clock (activities/MainActivity.kt), Copyright der Mitwirkenden von Simple Mobile Tools und Fossify.
// Geändert ab dem 29.12.2026 für „Wecker“ von Reis wie Nudel: neu in Compose, ohne Weltuhr und Widgets.
package de.reiswienudel.wecker

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.AlarmClock
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import de.reiswienudel.optik.isDark
import de.reiswienudel.wecker.ui.WeckerTheme
import de.reiswienudel.wecker.ring.RingActivity
import de.reiswienudel.wecker.ring.RingState
import de.reiswienudel.wecker.ui.Obstacle
import de.reiswienudel.wecker.ui.WeckerNavigation
import de.reiswienudel.wecker.widget.ClockWidget
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Die Seiten von links nach rechts, wie in der Leiste. */
enum class Tab { ALARMS, TIMERS, STOPWATCH }

/** Wohin die App beim Öffnen geht. [new] öffnet die Seite zum Anlegen, [warn] zeigt, was den Wecker am Klingeln hindert. */
data class Target(val tab: Tab, val new: Boolean = false, val warn: Boolean = false)

class HauptActivity : ComponentActivity() {
    /** Seite aus einer Mitteilung, bis die Oberfläche sie geöffnet hat. */
    private val requested = mutableStateOf<Target?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Begann die Aufgabe nicht über das Symbol, legt Android beim Tipp darauf sonst eine zweite Seite darüber.
        if (!isTaskRoot && intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_LAUNCHER)) {
            finish()
            return
        }
        enableEdgeToEdge()
        if (savedInstanceState == null) requested.value = intent.target()
        lifecycleScope.launch(Dispatchers.Default) { ClockWidget.refresh(applicationContext); Shortcuts.refresh(this@HauptActivity) }
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { showRinging() } }
        setContent {
            val settings by graph.settings.settings.collectAsState()
            val dark = settings.theme.isDark()
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(NAV_LIGHT, NAV_DARK) { dark },
                )
                onDispose {}
            }
            WeckerTheme(dark) { WeckerNavigation(graph, requested.value) { requested.value = null } }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        requested.value = intent.target()
    }

    override fun onStart() {
        super.onStart()
        // Hat jemand die App in den Einstellungen beendet, sind ihre Wecker beim System gelöscht. Beim Öffnen stehen sie wieder.
        graph.scope.launch { graph.reschedule() }
    }

    /** Klingelt es, führt das Öffnen der App zu „Aus“ und „Schlummern“. Sind die Mitteilungen aus, ist das der einzige Weg dorthin, dann auch bei offener App. */
    private suspend fun showRinging() {
        if (RingState.items.value.isEmpty()) {
            if (Obstacle.NOTIFICATIONS !in Obstacle.find(this, graph.scheduler)) return
            RingState.items.first { it.isNotEmpty() }
        }
        startActivity(Intent(this, RingActivity::class.java))
    }

    private fun Intent.target(): Target? = when (action) {
        AlarmClock.ACTION_SHOW_ALARMS -> Target(Tab.ALARMS)
        AlarmClock.ACTION_SHOW_TIMERS -> Target(Tab.TIMERS)
        // Von außen kommt höchstens eine Seite zum Ansehen oder Anlegen, nie eine Änderung.
        else -> runCatching { Tab.entries.firstOrNull { it.name == getStringExtra(EXTRA_TAB) }?.let { Target(it, getBooleanExtra(EXTRA_NEW, false), getBooleanExtra(EXTRA_WARN, false)) } }.getOrNull()
    }

    companion object {
        private const val EXTRA_TAB = "tab"
        private const val EXTRA_NEW = "new"
        private const val EXTRA_WARN = "warn"

        fun intent(context: Context, tab: Tab, new: Boolean = false, warn: Boolean = false): Intent =
            Intent(context, HauptActivity::class.java).putExtra(EXTRA_TAB, tab.name).putExtra(EXTRA_NEW, new).putExtra(EXTRA_WARN, warn).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}

private val NAV_LIGHT = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val NAV_DARK = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
