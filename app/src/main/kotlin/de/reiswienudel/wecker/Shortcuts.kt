// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon

/** Das Menü, das beim Gedrückthalten des App-Symbols aufgeht. Steht dort nach dem ersten Öffnen der App. */
object Shortcuts {
    fun list(context: Context): List<ShortcutInfo> = listOf(
        entry(context, "wecker", R.string.new_alarm, R.mipmap.shortcut_alarm, HauptActivity.intent(context, Tab.ALARMS, new = true)),
        entry(context, "timer", R.string.new_timer, R.mipmap.shortcut_timer, HauptActivity.intent(context, Tab.TIMERS, new = true)),
        entry(context, "stoppuhr", R.string.stopwatch, R.mipmap.shortcut_stopwatch, HauptActivity.intent(context, Tab.STOPWATCH)),
    )

    /** Bei jedem Öffnen, damit die Namen zur Sprache passen. */
    fun refresh(context: Context) {
        runCatching { context.getSystemService(ShortcutManager::class.java)?.setDynamicShortcuts(list(context)) }
    }

    private fun entry(context: Context, id: String, name: Int, icon: Int, open: Intent) =
        ShortcutInfo.Builder(context, id).setShortLabel(context.getString(name)).setIcon(Icon.createWithResource(context, icon)).setIntent(open.setAction(Intent.ACTION_VIEW)).build()
}
