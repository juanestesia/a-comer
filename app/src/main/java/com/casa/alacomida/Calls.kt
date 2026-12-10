package com.casa.alacomida

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import java.io.File
import java.util.UUID

/** Acciones de la casa: llamar, "falta poco", responder, puntuar y saludar. */
object Calls {
    /** Minutos sin respuesta para avisarle al cocinero. */
    const val NO_ANSWER_MS = 3 * 60 * 1000L
    /** Cuánto después de responder se pide la puntuación. */
    const val RATE_AFTER_MS = 40 * 60 * 1000L

    private val main = Handler(Looper.getMainLooper())

    /**
     * El cocinero llama. Si hay audio, primero se sube y después se manda el llamado.
     * El archivo local se borra siempre al terminar.
     */
    fun call(ctx: Context, audio: File?, from: String = "app", onResult: (ok: Boolean, audioOk: Boolean) -> Unit) {
        val c = ctx.applicationContext
        val prefs = Prefs(c)
        val callId = UUID.randomUUID().toString().take(8)
        prefs.startCall(callId)
        fun send(audioUrl: String?) {
            val msg = Msg.build(Msg.CALL, prefs, callId).put("skip", org.json.JSONArray(Today.skipped(prefs)))
            audioUrl?.let { msg.put("a", it) }
            Ntfy.publish(Channel.of(prefs), msg, retries = 1) { ok ->
                Analytics.log("aviso_enviado", "ok" to ok, "grito" to (audio != null), "desde" to from, "personas" to prefs.members.size)
                if (!ok) prefs.lastCallTime = 0 else watch(c, callId)
                CookWidget.updateAll(c)
                AppEvents.bump()
                onResult(ok, audio == null || audioUrl != null)
            }
        }
        if (audio != null && audio.exists()) {
            Ntfy.upload(Channel.of(prefs), audio) { url -> audio.delete(); send(url) }
        } else send(null)
    }

    /** "La comida está en 10 min": aviso suave, sin alarma. */
    fun soon(ctx: Context, minutes: Int = 10, onResult: (Boolean) -> Unit) {
        val prefs = Prefs(ctx)
        val msg = Msg.build(Msg.SOON, prefs, UUID.randomUUID().toString().take(8)).put("min", minutes)
            .put("skip", org.json.JSONArray(Today.skipped(prefs)))
        Ntfy.publish(Channel.of(prefs), msg, retries = 1) { ok ->
            if (ok) prefs.lastSoonTime = System.currentTimeMillis()
            AppEvents.bump()
            onResult(ok)
        }
    }

    /** El que come responde. Si va a comer, se agenda el pedido de estrellas. */
    fun answer(ctx: Context, callId: String, reply: Reply) {
        val c = ctx.applicationContext
        val prefs = Prefs(c)
        Ntfy.publish(Channel.of(prefs), Msg.build(Msg.ACK, prefs, callId).put("r", reply.code), retries = 6)
        if (reply != Reply.NO && prefs.lastCallerId.isNotBlank()) {
            val due = System.currentTimeMillis() + RATE_AFTER_MS
            prefs.pendingRate = PendingRate(prefs.lastCallerId, prefs.lastCallerName, callId, due)
            schedule(c, due)
        }
    }

    /** Estrellas (1–5) y comentario para quien cocinó. Todos los de la casa lo reciben. */
    fun rate(ctx: Context, p: PendingRate, stars: Int, comment: String) {
        val prefs = Prefs(ctx)
        val msg = Msg.build(Msg.RATE, prefs, p.callId)
            .put("cook", p.cookId).put("cookName", p.cookName).put("s", stars).put("c", comment.trim().take(200))
        prefs.addRating(Rating(p.cookId, p.cookName, prefs.deviceId, prefs.name, stars, comment.trim(), p.callId, System.currentTimeMillis()))
        prefs.pendingRate = null
        Notifs.cancelRatePrompt(ctx)
        Ntfy.publish(Channel.of(prefs), msg, retries = 6)
        AppEvents.bump()
    }

    fun skipRating(ctx: Context) {
        Prefs(ctx).pendingRate = null
        Notifs.cancelRatePrompt(ctx)
        AppEvents.bump()
    }

    /** "Acá estoy": así los demás saben quién es de la casa. */
    fun sayHi(ctx: Context) {
        val prefs = Prefs(ctx)
        prefs.lastHiTime = System.currentTimeMillis()
        Ntfy.publish(Channel.of(prefs), Msg.build(Msg.HI, prefs, ""), retries = 2)
    }

    /** A los 3 minutos, avisa al cocinero quién no respondió. */
    private fun watch(c: Context, callId: String) {
        main.postDelayed({
            val prefs = Prefs(c)
            if (prefs.lastCallId != callId) return@postDelayed
            val answered = prefs.confirmations.toSet() + Today.skipped(prefs)
            Analytics.log("aviso_resumen", "respondieron" to prefs.confirmations.distinct().size, "personas" to (prefs.members.map { it.name } - Today.skipped(prefs).toSet()).distinct().size)
            val missing = prefs.members.map { it.name }.distinct().filter { it !in answered }
            if (missing.isNotEmpty()) Notifs.showNoAnswer(c, missing)
            AppEvents.bump()
        }, NO_ANSWER_MS)
    }

    private fun schedule(c: Context, at: Long) {
        val pi = PendingIntent.getBroadcast(
            c, 30, Intent(c, RatePromptReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        runCatching { c.getSystemService(AlarmManager::class.java).set(AlarmManager.RTC_WAKEUP, at, pi) }
    }
}

/** A los 40 min de responder: "¿Cómo estuvo la comida de X?". */
class RatePromptReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val p = Prefs(context).pendingRate ?: return
        Notifs.showRatePrompt(context, p.cookName)
        AppEvents.bump()
    }
}
