// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import de.reiswienudel.wecker.timer.Clocks
import java.time.Instant
import java.time.ZoneId

/** Die Uhr der App. In Tests steht hier eine, die sich stellen lässt. */
interface Time {
    fun now(): Instant
    fun zone(): ZoneId
    fun clocks(): Clocks
}

class DeviceTime(private val context: Context) : Time {
    override fun now(): Instant = Instant.ofEpochMilli(System.currentTimeMillis())
    override fun zone(): ZoneId = ZoneId.systemDefault()
    override fun clocks() = Clocks(System.currentTimeMillis(), SystemClock.elapsedRealtime(), Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0))
}
