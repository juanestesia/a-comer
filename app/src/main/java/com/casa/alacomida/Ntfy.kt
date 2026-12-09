package com.casa.alacomida

import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Avisa a la pantalla que algo cambió (llegó una confirmación, sonó la alarma, etc.). */
object AppEvents {
    val tick = MutableStateFlow(0L)
    val connected = MutableStateFlow(false)
    fun bump() = tick.update { it + 1 }
}

/** Mensajes que viajan entre teléfonos. */
object Msg {
    const val CALL = "call"   // ¡a comer! (+ "a": url del audio opcional)
    const val ACK = "ack"     // respuesta del que come (+ "r": Reply.code)
    const val HI = "hi"       // "estoy en la casa" (+ "role")
    const val SOON = "soon"   // "falta poco" (+ "min")
    const val RATE = "rate"   // estrellas al cocinero (+ "cook", "cookName", "s", "c")

    fun build(type: String, prefs: Prefs, callId: String): JSONObject = JSONObject()
        .put("t", type)
        .put("from", prefs.deviceId)
        .put("name", prefs.name)
        .put("id", callId)
        .put("role", prefs.role?.name ?: "")
}

/** ntfy.sh hace de "buzón" gratuito: publicamos y escuchamos en el canal = código de la casa. */
object Ntfy {
    const val BASE = "https://ntfy.sh"
    private val main = Handler(Looper.getMainLooper())

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS) // ntfy manda un "keepalive" cada ~45 s
        .build()

    /**
     * Sube un archivo (el audio) como adjunto a un canal aparte y devuelve su URL.
     * ntfy.sh lo borra solo a las pocas horas.
     */
    fun upload(topic: String, file: java.io.File, onResult: (String?) -> Unit) {
        val req = Request.Builder()
            .url("$BASE/$topic-voz")
            .put(file.readBytes().toRequestBody("audio/mp4".toMediaType()))
            .header("Filename", "voz.m4a")
            .build()
        client.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { main.post { onResult(null) } }
            override fun onResponse(call: Call, response: Response) {
                val url = response.use { r ->
                    if (!r.isSuccessful) null
                    else runCatching { JSONObject(r.body!!.string()).getJSONObject("attachment").getString("url") }.getOrNull()
                }
                main.post { onResult(url) }
            }
        })
    }

    /** Descarga un archivo (bloqueante; usar fuera del hilo principal). */
    fun download(url: String, dest: java.io.File): Boolean = runCatching {
        val c = client.newBuilder().readTimeout(10, TimeUnit.SECONDS).callTimeout(12, TimeUnit.SECONDS).build()
        c.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) return false
            dest.outputStream().use { out -> r.body!!.byteStream().copyTo(out) }
        }
        dest.length() in 1..2_000_000
    }.getOrDefault(false)

    fun publish(topic: String, payload: JSONObject, retries: Int = 0, onResult: ((Boolean) -> Unit)? = null) {
        val req = Request.Builder()
            .url("$BASE/$topic")
            .post(payload.toString().toRequestBody("text/plain; charset=utf-8".toMediaType()))
            .build()
        client.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = fail()
            override fun onResponse(call: Call, response: Response) {
                val ok = response.use { it.isSuccessful }
                if (ok) done(true) else fail()
            }
            private fun fail() {
                if (retries > 0) main.postDelayed({ publish(topic, payload, retries - 1, onResult) }, 5_000)
                else done(false)
            }
            private fun done(ok: Boolean) {
                onResult?.let { cb -> main.post { cb(ok) } }
            }
        })
    }
}
