package com.casa.alacomida

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log

/**
 * Hace sonar la alarma por el canal de "alarma" de Android: suena aunque el teléfono
 * esté en silencio. Sigue sonando hasta que la persona confirma (o 10 minutos como máximo).
 */
object AlarmController {
    private const val TAG = "Alarm"
    private const val MAX_RING_MS = 10 * 60 * 1000L

    private val main = Handler(Looper.getMainLooper())
    private var appCtx: Context? = null
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var savedVolume = -1
    private var isTest = false

    @Volatile var currentCallId: String? = null
        private set
    @Volatile var currentFrom: String = ""
        private set
    val isRinging get() = currentCallId != null

    private val autoStop = Runnable { appCtx?.let { stopAll(it) } }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }

    fun start(ctx: Context, fromName: String, callId: String, test: Boolean = false) = onMain {
        val c = ctx.applicationContext
        appCtx = c
        val prefs = Prefs(c)
        if (!test) {
            if (callId == prefs.lastAlarmCallId) return@onMain // ya sonó por este llamado
            prefs.lastAlarmCallId = callId
        }
        stopSound(c)
        currentCallId = callId
        currentFrom = fromName
        isTest = test
        playSound(c)
        vibrate(c)
        Notifs.showAlarm(c, fromName)
        main.removeCallbacks(autoStop)
        main.postDelayed(autoStop, MAX_RING_MS)
        AppEvents.bump()
    }

    /** La persona tocó "Recibido": se apaga y se avisa al cocinero. */
    fun confirm(ctx: Context) = onMain {
        val c = ctx.applicationContext
        val id = currentCallId
        val test = isTest
        stopAll(c)
        if (id != null && !test) {
            val p = Prefs(c)
            Ntfy.publish(p.houseCode, Msg.build(Msg.ACK, p, id), retries = 6)
        }
    }

    private fun stopAll(c: Context) {
        stopSound(c)
        Notifs.cancelAlarm(c)
        currentCallId = null
        main.removeCallbacks(autoStop)
        AppEvents.bump()
    }

    private fun playSound(c: Context) {
        val am = c.getSystemService(AudioManager::class.java)
        try {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            val cur = am.getStreamVolume(AudioManager.STREAM_ALARM)
            val wanted = (max * 0.8).toInt().coerceAtLeast(1)
            if (cur < wanted) {
                savedVolume = cur
                am.setStreamVolume(AudioManager.STREAM_ALARM, wanted, 0)
            }
        } catch (e: Exception) {
            savedVolume = -1
        }
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val types = listOf(RingtoneManager.TYPE_ALARM, RingtoneManager.TYPE_RINGTONE, RingtoneManager.TYPE_NOTIFICATION)
        for (type in types) {
            val uri = RingtoneManager.getActualDefaultRingtoneUri(c, type)
                ?: RingtoneManager.getDefaultUri(type) ?: continue
            try {
                player = MediaPlayer().apply {
                    setAudioAttributes(attrs)
                    setDataSource(c, uri)
                    isLooping = true
                    setWakeMode(c, PowerManager.PARTIAL_WAKE_LOCK)
                    prepare()
                    start()
                }
                return
            } catch (e: Exception) {
                Log.w(TAG, "No se pudo usar el sonido $uri: ${e.message}")
                player?.release()
                player = null
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun vibrate(c: Context) {
        val v = if (Build.VERSION.SDK_INT >= 31) {
            c.getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            c.getSystemService(Vibrator::class.java)
        } ?: return
        vibrator = v
        val effect = VibrationEffect.createWaveform(longArrayOf(0, 800, 600), 0)
        if (Build.VERSION.SDK_INT >= 33) {
            v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            v.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }

    private fun stopSound(c: Context) {
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        vibrator?.cancel()
        vibrator = null
        if (savedVolume >= 0) {
            runCatching {
                c.getSystemService(AudioManager::class.java)
                    .setStreamVolume(AudioManager.STREAM_ALARM, savedVolume, 0)
            }
            savedVolume = -1
        }
    }
}
