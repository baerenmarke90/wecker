// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.ring

import de.reiswienudel.wecker.data.Alarm
import de.reiswienudel.wecker.data.Timer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

enum class RingKind { ALARM, TIMER }

/** Etwas, das gerade klingelt. [minutes] ist die Uhrzeit eines Weckers, [length] die Dauer eines Timers. */
data class RingItem(
    val kind: RingKind,
    val id: Int,
    val label: String,
    val minutes: Int = 0,
    val length: Long = 0,
    val soundUri: String? = null,
    val vibrate: Boolean = true,
) {
    constructor(alarm: Alarm) : this(RingKind.ALARM, alarm.id, alarm.label, minutes = alarm.minutes, soundUri = alarm.soundUri, vibrate = alarm.vibrate)
    constructor(timer: Timer) : this(RingKind.TIMER, timer.id, timer.label, length = timer.length)
}

/**
 * Was gerade klingelt. Mehrere Wecker zur gleichen Minute klingeln zusammen: ein Ton, ein Bildschirm, ein Tipp für alle.
 * Lebt nur im Speicher, geschrieben wird es allein vom [RingService].
 */
object RingState {
    private val current = MutableStateFlow<List<RingItem>>(emptyList())
    val items: StateFlow<List<RingItem>> = current

    fun has(kind: RingKind, id: Int): Boolean = current.value.any { it.kind == kind && it.id == id }

    internal fun add(item: RingItem) = current.update { list -> list.filterNot { it.kind == item.kind && it.id == item.id } + item }

    internal fun remove(kind: RingKind, id: Int) = current.update { list -> list.filterNot { it.kind == kind && it.id == id } }

    internal fun clear(): List<RingItem> {
        val old = current.value
        current.value = emptyList()
        return old
    }
}
