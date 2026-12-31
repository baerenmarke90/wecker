// SPDX-License-Identifier: GPL-3.0-only
// Aus Fossify Clock (helpers/AlarmNotificationHelper.kt), Copyright der Mitwirkenden von Simple Mobile Tools und Fossify.
// Geändert ab dem 29.12.2026 für „Wecker“ von Reis wie Nudel: eigene Texte, mehrere Wecker in einer Mitteilung, dazu laufende Timer und Stoppuhr.
package de.reiswienudel.wecker.ring

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.provider.Settings
import androidx.core.app.NotificationCompat
import de.reiswienudel.wecker.HauptActivity
import de.reiswienudel.wecker.R
import de.reiswienudel.wecker.Tab
import de.reiswienudel.wecker.data.Alarm
import de.reiswienudel.wecker.data.Timer
import de.reiswienudel.wecker.data.TimerState
import de.reiswienudel.wecker.hint.DawnActivity
import de.reiswienudel.wecker.stopwatch.Stopwatch
import de.reiswienudel.wecker.ui.TimeTexts

class RingNotifications(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    /** Mehrfach aufrufen schadet nicht. Nach einem Wechsel der Sprache bekommen die Namen so auch die neue. */
    fun createChannels() {
        fun channel(id: String, name: Int, importance: Int, how: NotificationChannel.() -> Unit = {}) =
            NotificationChannel(id, context.getString(name), importance).apply(how)
        manager.createNotificationChannels(
            listOf(
                // Ton und Vibration macht der Klingeldienst, sonst klänge beides doppelt.
                channel(RINGING, R.string.channel_ringing, NotificationManager.IMPORTANCE_HIGH) { setSound(null, null); enableVibration(false); lockscreenVisibility = Notification.VISIBILITY_PUBLIC },
                channel(LOUD, R.string.channel_loud, NotificationManager.IMPORTANCE_HIGH) {
                    setSound(Settings.System.DEFAULT_ALARM_ALERT_URI, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    enableVibration(true)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
                // Leise, und das mit Absicht: Laute Mitteilungen einer App fasst Android zusammen und öffnet dann beim Klingeln den Bildschirm nicht mehr.
                channel(MISSED, R.string.channel_missed, NotificationManager.IMPORTANCE_LOW),
                channel(RUNNING, R.string.channel_running, NotificationManager.IMPORTANCE_LOW) { setShowBadge(false) },
                channel(NIGHT, R.string.night, NotificationManager.IMPORTANCE_LOW) { setShowBadge(false) },
                // Hoch nur, weil Android sonst den Bildschirm nicht einschaltet. Ton und Vibration hat er keine.
                channel(DAWN, R.string.dawn, NotificationManager.IMPORTANCE_HIGH) { setSound(null, null); enableVibration(false); setShowBadge(false); lockscreenVisibility = Notification.VISIBILITY_PUBLIC },
            ),
        )
    }

    /** Beim Klingeln. Ist der Bildschirm aus oder gesperrt, öffnet Android damit [RingActivity], sonst steht oben ein Fenster mit beiden Knöpfen. */
    fun ringing(items: List<RingItem>, snoozeMinutes: Int): Notification {
        val screen = PendingIntent.getActivity(context, 0, Intent(context, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), FLAGS)
        val alarms = items.any { it.kind == RingKind.ALARM }
        val stop = PendingIntent.getService(context, 1, RingService.stopIntent(context), FLAGS)
        val snooze = PendingIntent.getService(context, 2, RingService.snoozeIntent(context), FLAGS)
        val builder = NotificationCompat.Builder(context, RINGING)
            .setSmallIcon(if (alarms || items.isEmpty()) de.reiswienudel.optik.R.drawable.lucide_alarm_clock else R.drawable.ic_hourglass)
            .setContentTitle(TimeTexts.names(context, items))
            .setContentText(TimeTexts.times(context, items))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setOngoing(true)
            .setShowWhen(false)
            // Eine eigene Gruppe, sonst landet sie mit anderen Mitteilungen der App in einer gemeinsamen, und der Klingelbildschirm bliebe aus (Android 16).
            .setGroup(RINGING)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_ALL)
        if (items.isEmpty()) return builder.build()
        if (alarms) builder.addAction(0, context.getString(R.string.snooze_for, snoozeMinutes), snooze)
        return builder.addAction(0, context.getString(R.string.stop), stop)
            .setContentIntent(screen)
            .setFullScreenIntent(screen, true)
            // Ab Android 14 lässt sie sich wegwischen. Das heißt „jetzt nicht“, nicht „aus“.
            .setDeleteIntent(if (alarms) snooze else stop)
            .build()
    }

    /** Klingelt ohne den Klingeldienst, siehe `AlarmReceiver`. Android wiederholt den Ton, bis jemand reagiert, höchstens [limit]. */
    fun loud(item: RingItem, limit: Long) = manager.notify(
        3_000_000 + 2 * item.id + item.kind.ordinal,
        NotificationCompat.Builder(context, LOUD)
            .setSmallIcon(if (item.kind == RingKind.ALARM) de.reiswienudel.optik.R.drawable.lucide_alarm_clock else R.drawable.ic_hourglass)
            .setContentTitle(TimeTexts.names(context, listOf(item)))
            .setContentText(TimeTexts.times(context, listOf(item)))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(open(if (item.kind == RingKind.ALARM) Tab.ALARMS else Tab.TIMERS))
            .setAutoCancel(true)
            .setTimeoutAfter(limit)
            .setGroup(LOUD)
            .build().apply { flags = flags or Notification.FLAG_INSISTENT },
    )

    /** Schaltet vor dem Wecken den Bildschirm ein. Gebraucht wird sie nur dafür, darum ist sie nach einer halben Minute weg und stört das Klingeln nicht. */
    fun dawn(at: Long, now: Long) {
        val screen = PendingIntent.getActivity(context, 3, DawnActivity.intent(context, at), FLAGS)
        manager.notify(
            DAWN_ID,
            NotificationCompat.Builder(context, DAWN)
                .setSmallIcon(R.drawable.lucide_sun)
                .setContentTitle(context.getString(R.string.dawn_rings, TimeTexts.time(context, at)))
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setShowWhen(false)
                .setGroup(DAWN)
                .setTimeoutAfter((at - now).coerceIn(1, 30_000))
                .setContentIntent(screen)
                .setFullScreenIntent(screen, true)
                .build(),
        )
    }

    fun endDawn() = manager.cancel(DAWN_ID)

    /** Ändert sich etwas an den Weckern, stimmt der Gute-Nacht-Blick von vorhin nicht mehr. */
    fun endNight() = manager.cancel(NIGHT_ID)

    /** Der Gute-Nacht-Blick. [warn] führt beim Antippen gleich zu dem, was im Weg steht. */
    fun night(title: String, text: String, warn: Boolean, until: Long) = manager.notify(
        NIGHT_ID,
        NotificationCompat.Builder(context, NIGHT)
            .setSmallIcon(if (warn) de.reiswienudel.optik.R.drawable.lucide_triangle_alert else de.reiswienudel.optik.R.drawable.lucide_moon)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setSilent(true)
            .setAutoCancel(true)
            .setTimeoutAfter(until.coerceAtLeast(1))
            .setContentIntent(PendingIntent.getActivity(context, 20, HauptActivity.intent(context, Tab.ALARMS, warn = warn), FLAGS))
            .build(),
    )

    fun missed(alarm: Alarm, at: Long) = missed(1_000 + alarm.id, R.string.missed_alarm, alarm.label, TimeTexts.dayAndTime(context, at), Tab.ALARMS)

    fun missed(timer: Timer, at: Long) = missed(1_000_000 + timer.id, R.string.missed_timer, timer.label, TimeTexts.dayAndTime(context, at), Tab.TIMERS)

    private fun missed(id: Int, title: Int, label: String, time: String, tab: Tab) = manager.notify(
        id,
        NotificationCompat.Builder(context, MISSED)
            .setSmallIcon(de.reiswienudel.optik.R.drawable.lucide_bell_off)
            .setContentTitle(context.getString(title))
            .setContentText(listOf(time, label).filter { it.isNotEmpty() }.joinToString(" · "))
            .setContentIntent(open(tab))
            .setAutoCancel(true)
            .build(),
    )

    /** Solange ein Wecker schlummert: wann er wiederkommt und „Beenden“. Wer schon auf ist, muss so nicht den ganzen Wecker ausschalten. */
    fun snoozing(alarm: Alarm) {
        val id = 4_000_000 + alarm.id
        val at = alarm.snoozeAt ?: return manager.cancel(id)
        val end = PendingIntent.getBroadcast(context, alarm.id, SnoozeEndReceiver.intent(context, alarm.id), FLAGS)
        manager.notify(
            id,
            NotificationCompat.Builder(context, RUNNING)
                .setSmallIcon(de.reiswienudel.optik.R.drawable.lucide_moon)
                .setContentTitle(context.getString(R.string.snoozing_until, TimeTexts.time(context, at)))
                .setContentText(alarm.label.ifEmpty { TimeTexts.time(context, alarm.minutes) })
                .setOngoing(true)
                .setSilent(true)
                .setShowWhen(false)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .addAction(0, context.getString(R.string.end_snooze), end)
                .setContentIntent(open(Tab.ALARMS))
                .build(),
        )
    }

    /** Restzeit eines laufenden Timers. Android zählt sie selbst herunter, die App muss dafür nicht laufen. */
    fun running(timer: Timer) {
        val id = 2_000_000 + timer.id
        if (timer.state != TimerState.RUNNING) return manager.cancel(id)
        manager.notify(id, counting(timer.label.ifEmpty { context.getString(R.string.timer) }, R.drawable.ic_hourglass, timer.endAt, down = true, Tab.TIMERS))
    }

    fun running(stopwatch: Stopwatch, total: Long) {
        if (!stopwatch.running) return manager.cancel(STOPWATCH_ID)
        manager.notify(STOPWATCH_ID, counting(context.getString(R.string.stopwatch), R.drawable.ic_stopwatch, System.currentTimeMillis() - total, down = false, Tab.STOPWATCH))
    }

    private fun counting(title: String, icon: Int, base: Long, down: Boolean, tab: Tab): Notification = NotificationCompat.Builder(context, RUNNING)
        .setSmallIcon(icon)
        .setContentTitle(title)
        .setWhen(base)
        .setUsesChronometer(true)
        .setChronometerCountDown(down)
        .setOngoing(true)
        .setSilent(true)
        .setContentIntent(open(tab))
        .build()

    private fun open(tab: Tab): PendingIntent = PendingIntent.getActivity(context, 10 + tab.ordinal, HauptActivity.intent(context, tab), FLAGS)

    companion object {
        const val RINGING_ID = 1
        const val RINGING_NEXT_ID = 3
        private const val STOPWATCH_ID = 2
        private const val DAWN_ID = 4
        const val NIGHT_ID = 5
        private const val NIGHT = "gute_nacht"
        const val DAWN = "hell_werden"
        const val RINGING = "klingeln"
        const val LOUD = "klingeln_ersatz"
        private const val MISSED = "verpasst"
        private const val RUNNING = "laeuft"
        private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    }
}
