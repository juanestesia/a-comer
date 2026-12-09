package com.casa.alacomida

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import java.io.File

/**
 * Graba el grito del cocinero (máx. 5 s). El archivo vive solo en la caché
 * hasta que se envía el llamado o se descarta: nunca se guarda.
 */
class VoiceRecorder(context: Context) {
    private val ctx = context.applicationContext
    private var rec: MediaRecorder? = null
    private var preview: MediaPlayer? = null
    val file = File(ctx.cacheDir, "mi-voz.m4a")

    /** Empieza a grabar. [onAutoStop] se llama si llega a 5 s. */
    fun start(onAutoStop: () -> Unit): Boolean {
        discard()
        return try {
            @Suppress("DEPRECATION")
            val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(1)
            r.setAudioSamplingRate(44_100)
            r.setAudioEncodingBitRate(64_000)
            r.setMaxDuration(MAX_MS)
            r.setOutputFile(file.absolutePath)
            r.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) { stop(); onAutoStop() }
            }
            r.prepare()
            r.start()
            rec = r
            true
        } catch (e: Exception) {
            Log.w("Voice", "No se pudo grabar: ${e.message}")
            rec?.release(); rec = null
            file.delete()
            false
        }
    }

    /** Termina la grabación. Devuelve true si quedó un audio usable. */
    fun stop(): Boolean {
        val r = rec ?: return file.exists() && file.length() > 0
        rec = null
        val ok = runCatching { r.stop(); true }.getOrDefault(false)
        r.release()
        if (!ok) file.delete()
        return ok && file.length() > 0
    }

    val isRecording get() = rec != null
    val hasAudio get() = rec == null && file.exists() && file.length() > 0

    fun play() {
        stopPreview()
        if (!hasAudio) return
        preview = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
                setDataSource(file.absolutePath)
                prepare()
                start()
            }
        }.getOrNull()
    }

    private fun stopPreview() {
        preview?.let { runCatching { it.stop() }; it.release() }
        preview = null
    }

    /** Borra el audio (también si se estaba grabando). */
    fun discard() {
        stopPreview()
        rec?.let { runCatching { it.stop() }; it.release() }
        rec = null
        file.delete()
    }

    companion object {
        const val MAX_MS = 5_000
    }
}
