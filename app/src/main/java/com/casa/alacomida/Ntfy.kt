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
    const val ASK = "ask"     // "¿quién come hoy?"
    const val EAT = "eat"     // respuesta (+ "r": Eat.code)
    const val MENU = "menu"   // menú del día (+ "e" emoji, "x" texto, "p" url de foto)

    fun build(type: String, prefs: Prefs, callId: String): JSONObject = JSONObject()
        .put("t", type)
        .put("from", prefs.deviceId)
        .put("name", prefs.name)
        .put("id", callId)
        .put("role", prefs.role?.name ?: "")
        .put("ts", System.currentTimeMillis() / 1000)
}

/**
 * ntfy hace de "buzón" gratuito: publicamos y escuchamos en el canal de la casa.
 * Todo va cifrado con la clave de la casa (ver [Crypto]).
 */
object Ntfy {
    private val main = Handler(Looper.getMainLooper())

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS) // ntfy manda un "keepalive" cada ~45 s
        .build()

    /**
     * Sube un archivo (el audio) como adjunto a un canal aparte y devuelve su URL.
     * ntfy.sh lo borra solo a las pocas horas.
     */
    fun upload(ch: Channel, file: java.io.File, onResult: (String?) -> Unit) {
        val sealed = runCatching { Crypto.seal(ch.key, file.readBytes()) }.getOrNull()
            ?: return main.post { onResult(null) }.let { }
        val req = Request.Builder()
            .url("${ch.server}/${ch.topic}-adj")
            .put(sealed.toRequestBody("application/octet-stream".toMediaType()))
            .header("Filename", "a.bin")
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

    /** Descarga y descifra un adjunto (bloqueante; usar fuera del hilo principal). */
    fun download(ch: Channel, url: String, dest: java.io.File, maxBytes: Int = 3_000_000): Boolean = runCatching {
        if (!url.startsWith(ch.server + "/")) return false
        val c = client.newBuilder().readTimeout(10, TimeUnit.SECONDS).callTimeout(15, TimeUnit.SECONDS).build()
        val bytes = c.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) return false
            val b = r.body!!.bytes()
            if (b.size > maxBytes) return false
            b
        }
        val plain = Crypto.open(ch.key, bytes) ?: return false
        dest.writeBytes(plain)
        true
    }.getOrDefault(false)

    /**
     * Envía un mensaje a la casa. Va por el reenviador de Cloudflare → Firebase, que despierta
     * a los teléfonos aunque estén dormidos. También se deja en ntfy, sin esperar respuesta,
     * para que lo reciban quienes todavía tienen la app vieja (v2.0 o antes).
     */
    fun publish(ch: Channel, payload: JSONObject, retries: Int = 0, onResult: ((Boolean) -> Unit)? = null) {
        val sealed = Crypto.sealText(ch.key, payload.toString())
        legacy(ch, sealed)
        Relay.send(ch.topic, sealed, Relay.ttlFor(payload.optString("t")), retries, onResult)
    }

    private fun legacy(ch: Channel, sealed: String) {
        val req = Request.Builder()
            .url("${ch.server}/${ch.topic}")
            .post(sealed.toRequestBody("text/plain; charset=utf-8".toMediaType()))
            .build()
        client.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {}
            override fun onResponse(call: Call, response: Response) = response.close()
        })
    }
}

/** Reenviador en Cloudflare (ver carpeta relay/): pasa el mensaje cifrado a Firebase. */
object Relay {
    const val URL = "https://a-comer-relay.a-comer.workers.dev/send"
    private val main = Handler(Looper.getMainLooper())

    /** El llamado vence rápido; lo demás (pregunta, menú, estrellas) puede llegar más tarde. */
    fun ttlFor(type: String) = if (type == Msg.CALL || type == Msg.SOON) 900 else 12 * 3600

    fun send(topic: String, sealed: String, ttlSec: Int, retries: Int = 0, onResult: ((Boolean) -> Unit)? = null) {
        val body = JSONObject().put("topic", topic).put("data", sealed).put("ttl", ttlSec).toString()
        val req = Request.Builder().url(URL)
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        Ntfy.client.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = fail()
            override fun onResponse(call: Call, response: Response) {
                val code = response.use { it.code }
                // 4xx: el mensaje no sirve, no tiene sentido reintentar.
                if (code in 200..299) done(true) else if (code in 400..499 && code != 429) done(false) else fail()
            }
            private fun fail() {
                if (retries > 0) main.postDelayed({ send(topic, sealed, ttlSec, retries - 1, onResult) }, 5_000)
                else done(false)
            }
            private fun done(ok: Boolean) { onResult?.let { cb -> main.post { cb(ok) } } }
        })
    }
}
