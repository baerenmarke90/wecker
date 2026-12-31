// SPDX-License-Identifier: GPL-3.0-only
// Aus Fossify Clock (services/AlarmService.kt), Copyright der Mitwirkenden von Simple Mobile Tools und Fossify.
// Geändert ab dem 29.12.2026 für „Wecker“ von Reis wie Nudel: mehrere Wecker klingeln zusammen, Ersatzton, wach bleiben, eigene Lautstärke statt der des Handys, Weiterklingeln nach einem Absturz.
package de.reiswienudel.wecker.ring

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import de.reiswienudel.wecker.data.SILENT
import de.reiswienudel.wecker.graph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/** Klingelt. Läuft nur dafür, vom fälligen Wecker oder Timer bis „Aus“, „Schlummern“ oder zum Ende der längsten Klingeldauer. */
class RingService : Service() {
    private lateinit var ringer: Ringer
    private lateinit var wake: PowerManager.WakeLock
    private val handler = Handler(Looper.getMainLooper())
    private var lastStart = 0
    private var shown = RingNotifications.RINGING_ID
    private val giveUp = Runnable { finish(End.UNANSWERED) }

    private enum class End { STOP, SNOOZE, UNANSWERED }

    override fun onCreate() {
        super.onCreate()
        ringer = Ringer(this)
        wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "wecker:klingeln")
        wake.setReferenceCounted(false)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStart = startId
        when (intent?.action) {
            ACTION_START -> ring(intent)
            ACTION_STOP -> finish(End.STOP)
            ACTION_SNOOZE -> finish(End.SNOOZE)
            ACTION_DROP -> drop(RingKind.valueOf(intent.getStringExtra(EXTRA_KIND) ?: RingKind.ALARM.name), intent.getIntExtra(EXTRA_ID, 0))
            else -> if (RingState.items.value.isEmpty()) stopSelfResult(lastStart)
        }
        // Beendet Android die App beim Klingeln, kommt derselbe Auftrag noch einmal, und es klingelt weiter.
        return START_REDELIVER_INTENT
    }

    private fun ring(intent: Intent) {
        val limit = graph.settings.settings.value.limitMinutes * 60_000L
        wake.acquire(limit + 60_000L)
        handover?.takeIf { it.isHeld }?.release()

        val id = intent.getIntExtra(EXTRA_ID, 0)
        // Warten ist hier richtig: Die erste Mitteilung muss schon die fertige sein, denn nur sie öffnet den Bildschirm auf dem Sperrbildschirm.
        val item = runBlocking {
            runCatching {
                if (intent.getStringExtra(EXTRA_KIND) == RingKind.TIMER.name) graph.timers.ring(id)?.let { RingItem(it) } else graph.alarms.ring(id)?.let { RingItem(it) }
            }.onFailure { Log.e(TAG, "Wecker $id lässt sich nicht lesen", it) }
                // Lieber ohne Namen klingeln als gar nicht.
                .getOrElse { RingItem(RingKind.valueOf(intent.getStringExtra(EXTRA_KIND) ?: RingKind.ALARM.name), id, "") }
        }
        // Kommt einer dazu, während es schon klingelt, braucht es eine neue Mitteilung: Nur eine neue schaltet den Bildschirm wieder ein.
        if (item != null && RingState.items.value.isNotEmpty() && !RingState.has(item.kind, item.id)) shown = if (shown == RingNotifications.RINGING_ID) RingNotifications.RINGING_NEXT_ID else RingNotifications.RINGING_ID
        if (item != null) RingState.add(item)
        val items = RingState.items.value
        // Zuerst weg damit: Zwei laute Mitteilungen einer App fasst Android zusammen.
        graph.notifications.endDawn()
        startForeground(shown, graph.notifications.ringing(items, graph.settings.settings.value.snoozeMinutes))
        if (items.isEmpty()) return end()
        if (item == null) return

        ringer.play(item.soundUri, graph.settings.settings.value.gentle && items.all { it.kind == RingKind.ALARM })
        // Ein Wecker ohne Ton soll einen zweiten zur gleichen Minute nicht stumm machen.
        if (!ringer.playing) items.firstOrNull { it.soundUri != SILENT }?.let { ringer.play(it.soundUri, graph.settings.settings.value.gentle) }
        if (item.vibrate) ringer.vibrate()
        handler.removeCallbacks(giveUp)
        handler.postDelayed(giveUp, limit)
    }

    /** In der Liste ausgeschaltet oder gelöscht. Klingelt noch etwas anderes, geht es damit weiter. */
    private fun drop(kind: RingKind, id: Int) {
        if (!RingState.has(kind, id)) {
            // Wie bei [end]: Wartet schon der nächste Wecker, bleibt der Dienst.
            if (RingState.items.value.isEmpty()) stopSelfResult(lastStart)
            return
        }
        if (RingState.items.value.size == 1) return finish(End.STOP)
        RingState.remove(kind, id)
        val app = graph
        app.scope.launch { runCatching { if (kind == RingKind.TIMER) app.timers.reset(id) else app.alarms.stopped(id) }.onFailure { Log.e(TAG, "Wecker $id lässt sich nicht speichern", it) } }
        startForeground(shown, app.notifications.ringing(RingState.items.value, app.settings.settings.value.snoozeMinutes))
    }

    private fun finish(end: End) {
        handler.removeCallbacks(giveUp)
        ringer.stop()
        val items = RingState.clear()
        val app = graph
        val minutes = app.settings.settings.value.snoozeMinutes
        app.scope.launch {
            for (item in items) runCatching {
                when {
                    item.kind == RingKind.TIMER -> app.timers.reset(item.id)
                    end == End.STOP -> app.alarms.stopped(item.id)
                    end == End.SNOOZE -> app.alarms.snooze(item.id, minutes)
                    else -> app.alarms.unanswered(item.id, minutes)
                }
            }.onFailure { Log.e(TAG, "Wecker ${item.id} lässt sich nicht speichern", it) }
            // Erst wenn alles gespeichert ist, sonst könnte Android die App vorher beenden und das Schlummern ginge verloren.
            withContext(Dispatchers.Main) { if (RingState.items.value.isEmpty()) end() }
        }
    }

    /** Wird genau jetzt der nächste Wecker fällig, wartet sein Auftrag schon. Dann bleibt der Dienst, sonst ginge der Wecker mit ihm verloren. */
    private fun end() {
        if (stopSelfResult(lastStart)) stopForeground(STOP_FOREGROUND_REMOVE)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        ringer.stop()
        RingState.clear()
        if (wake.isHeld) wake.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TAG = "Wecker"
        private const val ACTION_START = "de.reiswienudel.wecker.START"
        private const val ACTION_STOP = "de.reiswienudel.wecker.STOP"
        private const val ACTION_SNOOZE = "de.reiswienudel.wecker.SNOOZE"
        private const val ACTION_DROP = "de.reiswienudel.wecker.DROP"
        private const val EXTRA_KIND = "kind"
        private const val EXTRA_ID = "id"

        /** Hält das Handy wach, bis der Dienst läuft: Android lässt es nach dem Wecken sofort wieder einschlafen. */
        private var handover: PowerManager.WakeLock? = null

        fun start(context: Context, kind: RingKind, id: Int) {
            val lock = handover ?: context.applicationContext.getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "wecker:uebergabe").apply { setReferenceCounted(false) }.also { handover = it }
            lock.acquire(30_000)
            context.startForegroundService(Intent(context, RingService::class.java).setAction(ACTION_START).putExtra(EXTRA_KIND, kind.name).putExtra(EXTRA_ID, id))
        }

        /** Beendet nur dieses eine Klingeln, wenn es gerade klingelt. Aufruf aus der offenen App. */
        fun drop(context: Context, kind: RingKind, id: Int) {
            if (RingState.has(kind, id)) context.startService(Intent(context, RingService::class.java).setAction(ACTION_DROP).putExtra(EXTRA_KIND, kind.name).putExtra(EXTRA_ID, id))
        }

        fun stopIntent(context: Context): Intent = Intent(context, RingService::class.java).setAction(ACTION_STOP)
        fun snoozeIntent(context: Context): Intent = Intent(context, RingService::class.java).setAction(ACTION_SNOOZE)
    }
}
