package com.casa.alacomida

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.UUID

/** Respuesta a "¿Quién come hoy?". */
enum class Eat(val code: String) {
    YES("yes"), LATE("late"), NO("no");

    companion object {
        fun of(c: String?) = entries.firstOrNull { it.code == c } ?: YES
    }
}

data class EatAnswer(val name: String, val eat: Eat)
data class Ask(val id: String, val cookId: String, val cookName: String, val time: Long)
data class Menu(val emoji: String, val text: String, val from: String, val time: Long, val hasPhoto: Boolean)

/** Cosas "de hoy": la pregunta de quién come y el menú. Vencen a la medianoche. */
object Today {
    val EMOJIS = listOf("🍝", "🍕", "🍔", "🌮", "🍗", "🥩", "🍖", "🐟", "🍲", "🥘", "🍛", "🍜", "🥗", "🍳", "🥟", "🍰")

    fun isToday(t: Long): Boolean {
        if (t <= 0) return false
        val a = Calendar.getInstance().apply { timeInMillis = t }
        val b = Calendar.getInstance()
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    }

    fun menuPhoto(c: Context) = File(c.filesDir, "menu.jpg")

    /** Si pasaron más de 4 h desde lo último de esta comida, se limpia la pantalla. */
    const val STALE_MS = 4 * 60 * 60_000L

    private fun timeOf(p: Prefs, key: String) =
        p.str(key)?.let { runCatching { JSONObject(it).getLong("t") }.getOrNull() } ?: 0L

    /** Borra respuestas, "quién come", menú y aviso de 10 min de una comida vieja. Las estrellas quedan. */
    fun cleanIfStale(c: Context, now: Long = System.currentTimeMillis()): Boolean {
        val p = Prefs(c)
        val last = maxOf(p.lastCallTime, timeOf(p, "myAsk"), timeOf(p, "menu"), timeOf(p, "pendingAsk"), p.lastSoonTime)
        if (last == 0L || now - last < STALE_MS) return false
        p.clearMeal()
        p.put("myAsk", null)
        p.put("eatAnswers", "[]")
        p.put("pendingAsk", null)
        p.put("menu", null)
        menuPhoto(c).delete()
        AppEvents.bump()
        CookWidget.updateAll(c)
        return true
    }

    // ---------- ¿Quién come hoy? ----------

    /** Cocinero: la pregunta que lanzó hoy (id, hora). */
    fun myAsk(p: Prefs): Pair<String, Long>? = p.str("myAsk")?.let {
        runCatching { JSONObject(it).let { o -> o.getString("id") to o.getLong("t") } }.getOrNull()
    }?.takeIf { isToday(it.second) }

    fun eatAnswers(p: Prefs): List<EatAnswer> = runCatching {
        val a = JSONArray(p.str("eatAnswers") ?: "[]")
        (0 until a.length()).map { a.getJSONObject(it).let { o -> EatAnswer(o.getString("n"), Eat.of(o.optString("r"))) } }
    }.getOrDefault(emptyList())

    @Synchronized
    fun addEatAnswer(p: Prefs, who: String, e: Eat) {
        val list = eatAnswers(p).filter { it.name != who } + EatAnswer(who, e)
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("n", it.name).put("r", it.eat.code)) }
        p.put("eatAnswers", a.toString())
    }

    /** Los que no comen hoy (respondieron "No" o el chef los marcó): no les llega el aviso. */
    fun skipped(p: Prefs): List<String> = eatAnswers(p).filter { it.eat == Eat.NO }.map { it.name }

    /** El chef toca el estado de alguien: "No viene" ⇄ "Viene". Una respuesta nueva lo reemplaza. */
    fun toggle(p: Prefs, who: String) {
        val now = eatAnswers(p).firstOrNull { it.name == who }?.eat
        addEatAnswer(p, who, if (now == Eat.NO) Eat.YES else Eat.NO)
        AppEvents.bump()
    }

    fun ask(ctx: Context, onResult: (Boolean) -> Unit) {
        val p = Prefs(ctx)
        val id = UUID.randomUUID().toString().take(8)
        p.put("myAsk", JSONObject().put("id", id).put("t", System.currentTimeMillis()).toString())
        p.put("eatAnswers", "[]")
        Ntfy.publish(Channel.of(p), Msg.build(Msg.ASK, p, id), retries = 1) { ok ->
            if (!ok) p.put("myAsk", null)
            AppEvents.bump()
            onResult(ok)
        }
    }

    /** Comensal: pregunta pendiente de hoy (sin responder). */
    fun pendingAsk(p: Prefs): Ask? = p.str("pendingAsk")?.let { askOf(it) }?.takeIf { isToday(it.time) }

    fun setPendingAsk(p: Prefs, a: Ask?) = p.put(
        "pendingAsk",
        a?.let { askJson(it) }
    )

    fun answer(ctx: Context, e: Eat) {
        val c = ctx.applicationContext
        val p = Prefs(c)
        val a = pendingAsk(p) ?: return
        setPendingAsk(p, null)
        Notifs.cancelAsk(c)
        Mine.send(c, Mine.EAT, e.code, a.cookName, Msg.build(Msg.EAT, p, a.id).put("r", e.code), askJson(a))
    }

    /** "Cambiar": vuelve a mostrar la pregunta para responder otra cosa (el chef se queda con la última). */
    fun reopen(ctx: Context, m: Mine) {
        val p = Prefs(ctx.applicationContext)
        val a = m.extra?.let { askOf(it) } ?: return
        if (!isToday(a.time)) return
        setPendingAsk(p, a)
        AppEvents.bump()
    }

    private fun askJson(a: Ask) = JSONObject().put("id", a.id).put("cook", a.cookId).put("cookName", a.cookName).put("t", a.time).toString()
    private fun askOf(s: String) = runCatching { JSONObject(s).let { o -> Ask(o.getString("id"), o.getString("cook"), o.getString("cookName"), o.getLong("t")) } }.getOrNull()

    // ---------- Menú del día ----------

    fun menu(p: Prefs): Menu? = p.str("menu")?.let {
        runCatching {
            JSONObject(it).let { o -> Menu(o.optString("e"), o.optString("x"), o.optString("from"), o.getLong("t"), o.optBoolean("p")) }
        }.getOrNull()
    }?.takeIf { isToday(it.time) }

    fun saveMenu(c: Context, m: Menu) {
        Prefs(c).put(
            "menu",
            JSONObject().put("e", m.emoji).put("x", m.text).put("from", m.from).put("t", m.time).put("p", m.hasPhoto).toString()
        )
        if (!m.hasPhoto) menuPhoto(c).delete()
    }

    /** Achica la foto elegida (máx. 1080 px, JPEG) para que viaje liviana. */
    fun shrinkPhoto(c: Context, uri: Uri): File? = runCatching {
        val bmp: Bitmap = if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, uri)) { d, info, _ ->
                val s = info.size
                val k = (1080f / maxOf(s.width, s.height)).coerceAtMost(1f)
                d.setTargetSize((s.width * k).toInt().coerceAtLeast(1), (s.height * k).toInt().coerceAtLeast(1))
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            @Suppress("DEPRECATION")
            val raw = c.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it) }
            val k = (1080f / maxOf(raw.width, raw.height)).coerceAtMost(1f)
            Bitmap.createScaledBitmap(raw, (raw.width * k).toInt(), (raw.height * k).toInt(), true)
        }
        val out = File(c.cacheDir, "menu-subir.jpg")
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        out
    }.getOrNull()

    /** Cocinero publica el menú (la foto, si hay, se sube cifrada). */
    fun publishMenu(ctx: Context, emoji: String, text: String, photo: File?, onResult: (Boolean) -> Unit) {
        val c = ctx.applicationContext
        val p = Prefs(c)
        val ch = Channel.of(p)
        fun send(url: String?) {
            val msg = Msg.build(Msg.MENU, p, UUID.randomUUID().toString().take(8))
                .put("e", emoji).put("x", text.trim().take(80))
            url?.let { msg.put("p", it) }
            Ntfy.publish(ch, msg, retries = 1) { ok ->
                if (ok) {
                    if (photo != null && url != null) photo.copyTo(menuPhoto(c), overwrite = true)
                    saveMenu(c, Menu(emoji, text.trim().take(80), p.name, System.currentTimeMillis(), url != null))
                }
                photo?.delete()
                AppEvents.bump()
                onResult(ok)
            }
        }
        if (photo != null) Ntfy.upload(ch, photo) { url -> send(url) } else send(null)
    }

    /** Comensal recibe el menú: baja la foto (si hay) y avisa. Se llama desde el hilo del servicio. */
    fun receiveMenu(c: Context, ch: Channel, msg: JSONObject, from: String, time: Long) {
        val url = msg.optString("p").takeIf { it.startsWith(ch.server + "/") }
        var hasPhoto = false
        if (url != null) {
            val tmp = File(c.cacheDir, "menu-bajada.jpg")
            if (Ntfy.download(ch, url, tmp)) { tmp.copyTo(menuPhoto(c), overwrite = true); hasPhoto = true }
            tmp.delete()
        }
        val m = Menu(msg.optString("e").take(8), msg.optString("x").take(80), from, time, hasPhoto)
        saveMenu(c, m)
        Notifs.showMenu(c, m)
    }
}

/** Botones "Sí / Tarde / No" de la notificación de "¿Comes hoy?". */
class EatReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Today.answer(context, Eat.of(intent.getStringExtra("r")))
    }
}
