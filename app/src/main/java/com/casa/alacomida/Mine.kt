package com.casa.alacomida

import android.content.Context
import org.json.JSONObject

/** Cómo va el envío de una respuesta. */
enum class SendState { SENDING, OK, FAILED }

/**
 * Lo último que respondió el que come (a la alarma, a "¿Comes hoy?" y las estrellas),
 * para mostrarlo en pantalla y reintentar si no salió.
 */
data class Mine(
    val kind: String,
    val code: String,
    val cookName: String,
    val time: Long,
    val state: SendState,
    val msg: String,
    val extra: String?,
) {
    companion object {
        const val ACK = "ack"
        const val EAT = "eat"
        const val RATE = "rate"

        /** Lo que se muestra como "ya respondiste" dura unas horas. */
        private const val SHOW_MS = 4 * 3600_000L
        /** Si la app murió mientras enviaba, después de esto se da por fallido. */
        private const val STUCK_MS = 3 * 60_000L

        private fun key(kind: String) = "mine-$kind"

        fun get(p: Prefs, kind: String, now: Long = System.currentTimeMillis()): Mine? = p.str(key(kind))?.let { s ->
            runCatching {
                val o = JSONObject(s)
                val st = SendState.valueOf(o.getString("st"))
                val t = o.getLong("t")
                Mine(
                    kind, o.getString("c"), o.optString("cook"), t,
                    if (st == SendState.SENDING && now - t > STUCK_MS) SendState.FAILED else st,
                    o.getString("m"), o.optString("x").ifBlank { null },
                )
            }.getOrNull()
        }?.takeIf { now - it.time < SHOW_MS }

        /** Guarda la respuesta como "enviando" y la publica; al terminar queda OK o FAILED. */
        fun send(ctx: Context, kind: String, code: String, cookName: String, msg: JSONObject, extra: String? = null) {
            val c = ctx.applicationContext
            val p = Prefs(c)
            val t = System.currentTimeMillis()
            save(p, kind, code, cookName, t, SendState.SENDING, msg.toString(), extra)
            AppEvents.bump()
            Ntfy.publish(Channel.of(p), msg, retries = 4) { ok ->
                // Solo si sigue siendo la misma respuesta (no la reemplazó otra).
                val now = get(Prefs(c), kind)
                if (now != null && now.time == t) {
                    save(Prefs(c), kind, code, cookName, t, if (ok) SendState.OK else SendState.FAILED, msg.toString(), extra)
                }
                AppEvents.bump()
            }
        }

        fun retry(ctx: Context, m: Mine) =
            send(ctx, m.kind, m.code, m.cookName, JSONObject(m.msg), m.extra)

        fun clear(p: Prefs, kind: String) = p.put(key(kind), null)

        private fun save(p: Prefs, kind: String, code: String, cook: String, t: Long, st: SendState, msg: String, extra: String?) =
            p.put(
                key(kind),
                JSONObject().put("c", code).put("cook", cook).put("t", t).put("st", st.name).put("m", msg).put("x", extra ?: "").toString()
            )
    }
}
