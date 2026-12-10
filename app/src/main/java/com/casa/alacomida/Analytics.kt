package com.casa.alacomida

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.casa.alacomida.ui.Fredoka
import com.casa.alacomida.ui.Pal
import com.casa.alacomida.ui.PillButton
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Analitica anonima (PostHog). Solo funciona si la persona acepta.
 * Nunca se envian nombres, codigo de la casa, mensajes, audios ni fotos: solo lo que se pasa a [log].
 */
object Analytics {
    /** Clave publica del proyecto: sirve para enviar datos, no para leerlos. */
    private const val TOKEN = "phc_wYo5g9ppgjcgFnnS47nFtv9hKrTNKcr2V3eiQE8jVMMb"
    private const val URL = "https://us.i.posthog.com/batch/"
    private const val MAX_QUEUE = 300
    private const val BATCH = 50

    private var sp: SharedPreferences? = null
    private var version = ""
    private val io = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "analitica").apply { isDaemon = true } }
    private var pending: ScheduledFuture<*>? = null
    private var screen = ""
    private var firstTap = false
    private var lastOpen = 0L

    fun init(ctx: Context) {
        val c = ctx.applicationContext
        sp = c.getSharedPreferences("analitica", Context.MODE_PRIVATE)
        version = runCatching { c.packageManager.getPackageInfo(c.packageName, 0).versionName }.getOrNull().orEmpty()
        if (accepted == true) schedule()
    }

    /** null = todavia no se le pregunta. */
    val accepted: Boolean? get() = when (sp?.getString("ok", null)) { "1" -> true; "0" -> false; else -> null }

    fun setAccepted(yes: Boolean) {
        val e = sp?.edit() ?: return
        // Al decir que no se borra lo pendiente y el identificador.
        if (yes) e.putString("ok", "1").putString("id", UUID.randomUUID().toString()).apply()
        else synchronized(this) { e.clear().putString("ok", "0").apply() }
    }

    /** Se abrio una pantalla: el proximo toque cuenta como el primero. */
    fun screen(name: String) {
        screen = name
        firstTap = true
        log("pantalla", "pantalla" to name)
    }

    fun opened() {
        val now = System.currentTimeMillis()
        if (now - lastOpen > 60_000) log("app_abierta")
        lastOpen = now
    }

    fun tap(button: String) {
        log("toque", "boton" to button, "pantalla" to screen, "primero" to firstTap)
        firstTap = false
    }

    /** Toco algo que no es un boton. La zona va en decimos de la pantalla. */
    internal fun deadTap(x: Float, y: Float) {
        log("toque_en_nada", "pantalla" to screen, "primero" to firstTap, "zona_x" to zone(x), "zona_y" to zone(y))
        firstTap = false
    }

    private fun zone(f: Float) = (f * 10).toInt().coerceIn(0, 9)

    fun log(event: String, vararg props: Pair<String, Any?>) {
        val s = sp ?: return
        if (accepted != true) return
        synchronized(this) {
            val q = queue(s)
            q.put(entry(event, props.toMap(), s.getString("id", "").orEmpty()))
            while (q.length() > MAX_QUEUE) q.remove(0)
            s.edit().putString("cola", q.toString()).apply()
        }
        schedule()
    }

    internal fun entry(event: String, props: Map<String, Any?>, id: String): JSONObject {
        val p = JSONObject()
        props.forEach { (k, v) -> p.put(k, v ?: JSONObject.NULL) }
        p.put("version", version).put("idioma", if (Lang.isEn) "en" else "es")
            .put("\$process_person_profile", false).put("\$geoip_disable", true)
        return JSONObject().put("uuid", UUID.randomUUID().toString()).put("event", event)
            .put("distinct_id", id).put("properties", p).put("timestamp", Instant.now().toString())
    }

    private fun queue(s: SharedPreferences) = runCatching { JSONArray(s.getString("cola", "[]")) }.getOrDefault(JSONArray())

    private fun schedule(delaySec: Long = 5) = synchronized(this) {
        pending?.cancel(false)
        pending = io.schedule({ flush() }, delaySec, TimeUnit.SECONDS)
    }

    /** Manda lo pendiente. Sin internet queda guardado para el proximo intento. */
    internal fun flush() {
        val s = sp ?: return
        val batch = JSONArray()
        synchronized(this) { queue(s).let { q -> for (i in 0 until minOf(q.length(), BATCH)) batch.put(q.get(i)) } }
        if (accepted != true || batch.length() == 0) return
        val body = JSONObject().put("api_key", TOKEN).put("batch", batch).toString()
        val ok = runCatching {
            Ntfy.client.newCall(Request.Builder().url(URL).post(body.toRequestBody("application/json".toMediaType())).build())
                .execute().use { it.isSuccessful }
        }.onFailure { Log.w("Analytics", "Sin enviar: ${it.message}") }.getOrDefault(false)
        if (!ok) return
        val sent = (0 until batch.length()).map { batch.getJSONObject(it).getString("uuid") }.toSet()
        var left = 0
        synchronized(this) {
            val q = queue(s)
            val keep = JSONArray()
            for (i in 0 until q.length()) q.getJSONObject(i).let { if (it.getString("uuid") !in sent) keep.put(it) }
            left = keep.length()
            s.edit().putString("cola", keep.toString()).apply()
        }
        if (left > 0) schedule()
    }

    // ---------- Armar la casa ----------

    /** Al entrar con un codigo nuevo. [createdAt] > 0 si el codigo se creo en este telefono. */
    fun houseSet(prefs: Prefs, createdAt: Long, how: String) {
        prefs.put("casaCreada", if (createdAt > 0) createdAt.toString() else null)
        if (createdAt > 0) log("casa_creada") else log("casa_unida", "metodo" to how)
    }

    /** Llego alguien nuevo. Lo cuenta solo el telefono que creo la casa, sin decir cual casa es. */
    fun houseGrew(prefs: Prefs) {
        val at = prefs.str("casaCreada")?.toLongOrNull() ?: return
        log("casa_crece", "personas" to prefs.members.size + 1, "minutos" to (System.currentTimeMillis() - at) / 60_000)
    }
}

/** Detecta toques que no le dieron a ningun boton. */
fun Modifier.trackDeadTaps() = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
        if (down.isConsumed) return@awaitEachGesture
        while (true) {
            val c = awaitPointerEvent(PointerEventPass.Final).changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
            if (c.isConsumed || (c.position - down.position).getDistance() > viewConfiguration.touchSlop) return@awaitEachGesture
            if (!c.pressed) {
                if (c.uptimeMillis - down.uptimeMillis < 500) Analytics.deadTap(down.position.x / size.width, down.position.y / size.height)
                return@awaitEachGesture
            }
        }
    }
}

/** La pregunta de permiso, una sola vez. Cerrarla sin elegir no acepta nada. */
@Composable
internal fun AnalyticsDialog(onDone: () -> Unit) {
    fun answer(yes: Boolean) { Analytics.setAccepted(yes); onDone() }
    Dialog(onDismissRequest = { answer(false) }) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(Pal.Surface).padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                tr("¿Nos ayudas a mejorar la app?", "Help us improve the app?"), fontFamily = Fredoka, fontWeight = FontWeight.SemiBold,
                fontSize = 24.sp, lineHeight = 28.sp, color = Pal.Ink, textAlign = TextAlign.Center
            )
            Text(
                tr(
                    "Nos llegaría qué botones usas y si los avisos funcionan. Nunca tu nombre, el código de tu casa, mensajes, audios ni fotos.",
                    "We'd see which buttons you use and whether calls work. Never your name, house code, messages, audio or photos."
                ),
                color = Pal.Muted, fontSize = 15.sp, lineHeight = 20.sp, textAlign = TextAlign.Center
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val flat = Brush.linearGradient(listOf(Pal.Surface2, Pal.Surface2))
                PillButton(tr("No, gracias", "No, thanks"), flat, Pal.Ink, Modifier.weight(1f), height = 52.dp, fontSize = 16.sp) { answer(false) }
                PillButton(tr("Sí, ayudar", "Yes, help"), Brush.linearGradient(listOf(Pal.Butter, Pal.Peach)), Pal.Dark, Modifier.weight(1f), height = 52.dp, fontSize = 16.sp) { answer(true) }
            }
        }
    }
}
