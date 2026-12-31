// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.ui

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import de.reiswienudel.wecker.R
import de.reiswienudel.wecker.alarm.AlarmScheduler
import de.reiswienudel.wecker.ring.RingNotifications

/** Etwas am Handy verhindert, dass der Wecker richtig klingelt. Ein Tipp führt zur passenden Einstellung. */
enum class Obstacle(val title: Int, val text: Int) {
    NOTIFICATIONS(R.string.obstacle_notifications, R.string.obstacle_notifications_text),
    EXACT(R.string.obstacle_exact, R.string.obstacle_exact_text),
    FULL_SCREEN(R.string.obstacle_full_screen, R.string.obstacle_full_screen_text),
    VOLUME(R.string.obstacle_volume, R.string.obstacle_volume_text),
    SILENCE(R.string.obstacle_silence, R.string.obstacle_silence_text),
    ;

    fun settings(context: Context): Intent {
        val app = Uri.parse("package:${context.packageName}")
        return when (this) {
            NOTIFICATIONS -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            EXACT -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, app) else Intent(Settings.ACTION_SETTINGS)
            FULL_SCREEN -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, app) else Intent(Settings.ACTION_SETTINGS)
            VOLUME -> Intent(Settings.ACTION_SOUND_SETTINGS)
            SILENCE -> Intent(Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS)
        }
    }

    companion object {
        fun find(context: Context, scheduler: AlarmScheduler): List<Obstacle> {
            val manager = context.getSystemService(NotificationManager::class.java)
            val channel = manager.getNotificationChannel(RingNotifications.RINGING)
            return buildList {
                if (!NotificationManagerCompat.from(context).areNotificationsEnabled() || channel != null && channel.importance < NotificationManager.IMPORTANCE_HIGH) add(NOTIFICATIONS)
                if (!scheduler.exact) add(EXACT)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && !manager.canUseFullScreenIntent()) add(FULL_SCREEN)
                if (context.getSystemService(AudioManager::class.java).getStreamVolume(AudioManager.STREAM_ALARM) == 0) add(VOLUME)
                if (silences(manager.currentInterruptionFilter, alarmsAllowed(manager))) add(SILENCE)
            }
        }

        /**
         * Schaltet „Nicht stören“ Wecker stumm? Gewarnt wird auch, solange es noch aus ist: Viele lassen es erst nachts von selbst angehen.
         * Bei „nur Wecker“ klingelt es, was immer sonst eingestellt ist.
         */
        fun silences(filter: Int, alarmsAllowed: Boolean): Boolean = when (filter) {
            NotificationManager.INTERRUPTION_FILTER_NONE -> true
            NotificationManager.INTERRUPTION_FILTER_ALARMS -> false
            else -> !alarmsAllowed
        }

        /** Die geltenden Regeln verrät Android ohne Berechtigung. Klappt es doch nicht, gilt der Normalfall: Wecker dürfen klingeln. */
        private fun alarmsAllowed(manager: NotificationManager): Boolean = runCatching {
            val policy = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) manager.consolidatedNotificationPolicy else manager.notificationPolicy
            policy.priorityCategories and NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS != 0
        }.getOrDefault(true)
    }
}
