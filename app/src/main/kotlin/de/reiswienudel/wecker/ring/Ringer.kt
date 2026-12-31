// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.ring

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.Log
import de.reiswienudel.wecker.R
import de.reiswienudel.wecker.data.SILENT

fun phoneVibrator(context: Context): Vibrator =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) context.getSystemService(VibratorManager::class.java).defaultVibrator
    else @Suppress("DEPRECATION") context.getSystemService(Vibrator::class.java)

/**
 * Ton und Vibration. Lässt sich ein Ton nicht abspielen (Datei gelöscht, Karte entfernt, Handy nach einem Neustart noch gesperrt), kommt
 * der nächste: gewählter Ton, Weckton des Handys, eingebauter Ton. Der letzte liegt in der App und geht immer.
 */
class Ringer(private val context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(attributes).build()
    private val vibrator = phoneVibrator(context)

    private var player: MediaPlayer? = null
    private var startedAt = 0L
    var playing = false
        private set
    private var vibrating = false

    /** Spielt [soundUri] in einer Schleife. `null` ist der Weckton des Handys. */
    fun play(soundUri: String?, gentle: Boolean) {
        if (playing || soundUri == SILENT) return
        playing = true
        startedAt = SystemClock.uptimeMillis()
        audio.requestAudioFocus(focus)
        val builtIn = Uri.parse("android.resource://${context.packageName}/${R.raw.weckton}")
        attempt(listOfNotNull(soundUri?.let(Uri::parse), Settings.System.DEFAULT_ALARM_ALERT_URI, builtIn).distinct(), gentle)
    }

    private fun attempt(sounds: List<Uri>, gentle: Boolean) {
        val sound = sounds.firstOrNull() ?: return
        var settled = false
        fun next(why: Any?) {
            if (settled || !playing) return
            settled = true
            Log.w(TAG, "Ton lässt sich nicht abspielen, nehme den nächsten: $why")
            handler.removeCallbacksAndMessages(null)
            release()
            attempt(sounds.drop(1), gentle)
        }
        // Ein Ton aus einer fremden App kann auch hängen, statt einen Fehler zu melden.
        val hangs = Runnable { next("keine Antwort") }
        try {
            val new = MediaPlayer()
            player = new
            new.setAudioAttributes(attributes)
            new.isLooping = true
            new.setOnErrorListener { _, what, extra ->
                handler.removeCallbacks(hangs)
                settled = false // Auch ein Fehler mitten im Klingeln führt zum nächsten Ton.
                next("$what/$extra")
                true
            }
            new.setOnPreparedListener {
                if (settled || player !== new) return@setOnPreparedListener
                settled = true
                handler.removeCallbacks(hangs)
                volume(gentle)
                new.start()
            }
            new.setDataSource(context, sound)
            new.prepareAsync()
            handler.postDelayed(hangs, PATIENCE)
        } catch (e: Exception) {
            handler.removeCallbacks(hangs)
            next(e)
        }
    }

    /** Steigt in [RISE] von leise auf voll. Verstellt wird nur dieser Ton, nie die Weckerlautstärke des Handys. Beim Telefonieren bleibt er leise. */
    private fun volume(gentle: Boolean) {
        val call = audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION
        val part = if (gentle) ((SystemClock.uptimeMillis() - startedAt).toFloat() / RISE).coerceIn(QUIET, 1f) else 1f
        val level = if (call) IN_CALL else part
        player?.setVolume(level, level)
        handler.postDelayed({ if (playing) volume(gentle) }, STEP)
    }

    fun vibrate() {
        if (vibrating || !vibrator.hasVibrator()) return
        vibrating = true
        val effect = VibrationEffect.createWaveform(longArrayOf(0, 600, 600), 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION") vibrator.vibrate(effect, attributes)
        }
    }

    fun stop() {
        playing = false
        vibrating = false
        handler.removeCallbacksAndMessages(null)
        release()
        vibrator.cancel()
        audio.abandonAudioFocusRequest(focus)
    }

    private fun release() {
        player?.release()
        player = null
    }

    private companion object {
        const val TAG = "Wecker"
        const val PATIENCE = 3_000L
        const val RISE = 30_000L
        const val STEP = 500L
        const val QUIET = 0.1f
        const val IN_CALL = 0.15f
    }
}
