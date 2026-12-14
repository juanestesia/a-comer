package com.casa.alacomida

import android.content.Context
import android.content.Intent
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
import java.io.File

/**
 * Hace sonar la alarma por el canal de "alarma" de Android: suena aunque el teléfono
 * esté en silencio. Sigue sonando hasta que la persona responde (o 10 minutos como máximo).
 *
 * Escalada (no se puede desactivar): al minuto sube al máximo y a los 3 minutos
 * vibra más fuerte y la mamá se pone furiosa.
 * Si el cocinero grabó audio, suena su voz en bucle; el archivo se borra al terminar.
 */
object AlarmController {
    private const val TAG = "Alarm"
    private const val MAX_RING_MS = 10 * 60 * 1000L

    private val main = Handler(Looper.getMainLooper())
    private var appCtx: Context? = null
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var savedVolume = -1
    private var startedAt = 0L
    private var voiceFile: File? = null

    /** 0 = normal, 1 = más fuerte (1 min), 2 = furiosa (3 min). */
    @Volatile var level = 0
        private set

    @Volatile var currentCallId: String? = null
        @androidx.annotation.VisibleForTesting internal set
    @Volatile var currentFrom: String = ""
        @androidx.annotation.VisibleForTesting internal set
    val isRinging get() = currentCallId != null

    private val autoStop = Runnable { Analytics.log("aviso_sin_respuesta"); appCtx?.let { stopAll(it) } }
    private val escalate1 = Runnable {
        appCtx?.let { c ->
            level = 1
            runCatching {
                val am = c.getSystemService(AudioManager::class.java)
                if (savedVolume < 0) savedVolume = am.getStreamVolume(AudioManager.STREAM_ALARM)
                am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
            }
            AppEvents.bump()
        }
    }
    private val escalate2 = Runnable {
        appCtx?.let { c ->
            level = 2
            vibrator?.cancel()
            vibrate(c, strong = true)
            AppEvents.bump()
        }
    }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }

    fun start(ctx: Context, fromName: String, callId: String, audioUrl: String? = null, delaySec: Long = 0) = onMain {
        val c = ctx.applicationContext
        appCtx = c
        val prefs = Prefs(c)
        if (callId == prefs.lastAlarmCallId) return@onMain // ya sonó por este llamado
        prefs.lastAlarmCallId = callId
        stopSound(c)
        currentCallId = callId
        currentFrom = fromName
        level = 0
        raiseVolume(c)
        playSound(c)
        vibrate(c, strong = false)
        Notifs.showAlarm(c, fromName)
        AlarmService.start(c, fromName)
        startedAt = System.currentTimeMillis()
        Analytics.log("aviso_sono", "con_sonido" to (player != null), "retraso_s" to delaySec.coerceAtLeast(0))
        listOf(autoStop, escalate1, escalate2).forEach { main.removeCallbacks(it) }
        main.postDelayed(autoStop, MAX_RING_MS)
        main.postDelayed(escalate1, 60_000L)
        main.postDelayed(escalate2, 180_000L)
        if (audioUrl != null) fetchVoice(c, callId, audioUrl)
        AppEvents.bump()
    }

    /** Baja el audio del cocinero y, si llega a tiempo, reemplaza el sonido por su voz. */
    private fun fetchVoice(c: Context, callId: String, url: String) {
        Thread({
            val f = File(c.cacheDir, "voz-$callId.m4a")
            val ok = Ntfy.download(Channel.of(Prefs(c)), url, f)
            onMain {
                if (!ok || currentCallId != callId) { f.delete(); return@onMain }
                playVoice(c, f)
            }
        }, "voz").start()
    }

    /** La persona respondió: se apaga y se avisa al cocinero. */
    fun confirm(ctx: Context, reply: Reply = Reply.GO) = onMain {
        val c = ctx.applicationContext
        val id = currentCallId
        stopAll(c)
        if (id != null) Analytics.log("aviso_respondido", "respuesta" to reply.code, "segundos" to (System.currentTimeMillis() - startedAt) / 1000)
        if (id != null) Calls.answer(c, id, reply)
    }

    private fun stopAll(c: Context) {
        stopSound(c)
        AlarmService.stop(c)
        Notifs.cancelAlarm(c)
        currentCallId = null
        level = 0
        listOf(autoStop, escalate1, escalate2).forEach { main.removeCallbacks(it) }
        AppEvents.bump()
    }

    private val alarmAttrs: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private fun raiseVolume(c: Context) {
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
    }

    private fun playSound(c: Context) {
        val attrs = alarmAttrs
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

    private fun playVoice(c: Context, f: File) {
        val p = try {
            MediaPlayer().apply {
                setAudioAttributes(alarmAttrs)
                setDataSource(f.absolutePath)
                setWakeMode(c, PowerManager.PARTIAL_WAKE_LOCK)
                prepare()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Audio inválido: ${e.message}")
            f.delete()
            return
        }
        player?.let { runCatching { it.stop() }; it.release() }
        voiceFile = f
        player = p
        // La voz se repite con una pausita entre vuelta y vuelta.
        p.setOnCompletionListener { mp ->
            main.postDelayed({ if (player === mp) runCatching { mp.seekTo(0); mp.start() } }, 700)
        }
        p.start()
    }

    @Suppress("DEPRECATION")
    private fun vibrate(c: Context, strong: Boolean) {
        val v = if (Build.VERSION.SDK_INT >= 31) {
            c.getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            c.getSystemService(Vibrator::class.java)
        } ?: return
        vibrator = v
        val pattern = if (strong) longArrayOf(0, 1000, 200, 300, 200) else longArrayOf(0, 800, 600)
        val effect = VibrationEffect.createWaveform(pattern, 0)
        if (Build.VERSION.SDK_INT >= 33) {
            v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            v.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }

    private fun stopSound(c: Context) {
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        voiceFile?.delete()
        voiceFile = null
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

/**
 * Mantiene viva la app solo mientras suena la alarma (máximo 10 minutos), para que el sonido,
 * la voz del chef y la escalada no se corten. Ya no hay un servicio escuchando todo el día.
 */
class AlarmService : android.app.Service() {
    override fun onBind(intent: Intent?): android.os.IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val from = intent?.getStringExtra("from").orEmpty()
        runCatching {
            androidx.core.app.ServiceCompat.startForeground(
                this, Notifs.ID_ALARM, Notifs.alarmNotification(this, from),
                if (android.os.Build.VERSION.SDK_INT >= 29) android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
            )
        }.onFailure { stopSelf() }
        if (!AlarmController.isRinging) stopSelf()
        return START_NOT_STICKY
    }

    companion object {
        fun start(c: Context, from: String) {
            // Si Android no deja (app en segundo plano sin un aviso de prioridad alta), igual suena mientras pueda.
            runCatching { androidx.core.content.ContextCompat.startForegroundService(c, Intent(c, AlarmService::class.java).putExtra("from", from)) }
        }

        fun stop(c: Context) {
            runCatching { c.stopService(Intent(c, AlarmService::class.java)) }
        }
    }
}
