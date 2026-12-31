// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.stopwatch

import de.reiswienudel.wecker.Time
import de.reiswienudel.wecker.ring.RingNotifications
import de.reiswienudel.wecker.settings.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Die eine Stoppuhr. Ihr Stand ist gespeichert, sie läuft also weiter, wenn Android die App beendet. */
class StopwatchController(private val store: SettingsStore, private val notifications: RingNotifications, private val time: Time) {
    private val current = MutableStateFlow(store.stopwatch)
    val stopwatch: StateFlow<Stopwatch> = current

    fun start() = set { it.start(time.clocks()) }
    fun pause() = set { it.pause(time.clocks()) }
    fun lap() = set { it.lap(time.clocks()) }
    fun reset() = set { Stopwatch() }
    fun align() = set { it.aligned(time.clocks()) }

    fun total(): Long = current.value.total(time.clocks())

    @Synchronized
    private fun set(change: (Stopwatch) -> Stopwatch) {
        val old = current.value
        val new = change(old)
        if (new != old) store.stopwatch = new
        current.value = new
        if (new.running || old.running) notifications.running(new, new.total(time.clocks()))
    }
}
