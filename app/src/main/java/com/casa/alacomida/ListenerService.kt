package com.casa.alacomida

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import okhttp3.Call
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException

/**
 * Servicio que queda corriendo (con una notificación fija) escuchando el canal de la casa.
 * Así no necesitamos servidor propio ni Firebase.
 */
class ListenerService : Service() {

    @Volatile private var generation = 0
    @Volatile private var currentCall: Call? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val prefs = Prefs(this)
        if (!prefs.isConfigured) {
            stopSelf()
            return START_NOT_STICKY
        }
        Notifs.ensureChannels(this)
        ServiceCompat.startForeground(
            this, Notifs.ID_SERVICE, Notifs.serviceNotification(this, prefs),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        )
        if (intent?.action == ACTION_RESTART || generation == 0) startLoop()
        return START_STICKY
    }

    override fun onDestroy() {
        generation++
        currentCall?.cancel()
        AppEvents.connected.value = false
        super.onDestroy()
    }

    private fun startLoop() {
        val gen = ++generation
        currentCall?.cancel()
        Thread({ loop(gen) }, "ntfy-listener").start()
    }

    private fun alive(gen: Int) = gen == generation

    private fun loop(gen: Int) {
        var backoff = 2_000L
        while (alive(gen)) {
            val prefs = Prefs(this)
            val since = prefs.lastMessageId
            val ch = Channel.of(prefs)
            val url = "${ch.server}/${ch.topic}/json" + (since?.let { "?since=$it" } ?: "")
            try {
                val call = Ntfy.client.newCall(Request.Builder().url(url).build())
                currentCall = call
                call.execute().use { resp ->
                    if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                    AppEvents.connected.value = true
                    backoff = 2_000L
                    if (System.currentTimeMillis() - prefs.lastHiTime > HI_EVERY_MS) Calls.sayHi(this)
                    val source = resp.body!!.source()
                    while (alive(gen)) {
                        val line = source.readUtf8Line() ?: break
                        handleLine(prefs, ch, line)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Conexión perdida: ${e.message}")
            }
            if (alive(gen)) AppEvents.connected.value = false
            if (!alive(gen)) break
            try { Thread.sleep(backoff) } catch (_: InterruptedException) {}
            backoff = (backoff * 2).coerceAtMost(60_000L)
        }
    }

    internal fun handleLine(prefs: Prefs, ch: Channel, line: String) {
        try {
            val o = JSONObject(line)
            if (o.optString("event") != "message") return
            prefs.lastMessageId = o.getString("id")
            val ageSec = System.currentTimeMillis() / 1000 - o.optLong("time")
            val msg = JSONObject(Crypto.openText(ch.key, o.optString("message")) ?: return)
            val from = msg.optString("from")
            if (from == prefs.deviceId) return // es mío
            val who = msg.optString("name", tr("Alguien", "Someone")).take(30)
            val callId = msg.optString("id")
            val type = msg.optString("t")

            // Cualquiera que escribe es de la casa: lo anotamos.
            val role = runCatching { Role.valueOf(msg.optString("role")) }.getOrNull()
                ?: when (type) { Msg.CALL, Msg.SOON, Msg.ASK, Msg.MENU -> Role.COOK; Msg.ACK, Msg.RATE, Msg.EAT -> Role.EATER; else -> null }
            val isNew = role != null && prefs.upsertMember(from, who, role)

            if (isNew) Analytics.houseGrew(prefs)

            when (type) {
                Msg.HI -> if (isNew && System.currentTimeMillis() - prefs.lastHiTime > 60_000) Calls.sayHi(this)
                // El aviso, "falta poco" y la pregunta son para todos, también para los otros chefs.
                Msg.CALL -> if (ageSec < MAX_CALL_AGE_SEC && !skipsMe(msg, prefs)) {
                    prefs.lastCallerId = from
                    prefs.lastCallerName = who
                    val audio = msg.optString("a").takeIf { it.startsWith(ch.server + "/") }
                    AlarmController.start(this, who, callId, audio, ageSec)
                }
                Msg.ACK -> if (prefs.role == Role.COOK && callId == prefs.lastCallId) {
                    val reply = Reply.of(msg.optString("r"))
                    prefs.addAnswer(who, reply)
                    Notifs.showConfirmation(this, who, reply)
                    CookWidget.updateAll(this)
                }
                Msg.SOON -> if (ageSec < 20 * 60 && !skipsMe(msg, prefs)) {
                    Notifs.showSoon(this, who, msg.optInt("min", 10))
                }
                Msg.ASK -> if (Today.isToday(o.optLong("time") * 1000)) {
                    Today.setPendingAsk(prefs, Ask(callId, from, who, o.optLong("time") * 1000))
                    Notifs.showAsk(this, who)
                }
                Msg.EAT -> if (prefs.role == Role.COOK && callId == Today.myAsk(prefs)?.first) {
                    val e = Eat.of(msg.optString("r"))
                    Today.addEatAnswer(prefs, who, e)
                    Notifs.showEat(this, who, e)
                }
                Msg.MENU -> if (Today.isToday(o.optLong("time") * 1000)) {
                    Today.receiveMenu(this, ch, msg, who, o.optLong("time") * 1000)
                }
                Msg.RATE -> {
                    val r = Rating(
                        cookId = msg.optString("cook"), cookName = msg.optString("cookName").take(30),
                        byId = from, byName = who, stars = msg.optInt("s").coerceIn(1, 5),
                        comment = msg.optString("c").take(200), callId = callId, time = o.optLong("time") * 1000
                    )
                    if (r.cookId.isNotBlank() && prefs.addRating(r) && r.cookId == prefs.deviceId) {
                        Notifs.showRating(this, r)
                    }
                }
            }
            AppEvents.bump()
        } catch (e: Exception) {
            Log.w(TAG, "Mensaje ignorado: ${e.message}")
        }
    }

    companion object {
        private const val TAG = "ListenerService"
        private const val ACTION_RESTART = "restart"
        private const val MAX_CALL_AGE_SEC = 30 * 60
        private const val HI_EVERY_MS = 6 * 60 * 60 * 1000L

        fun start(ctx: Context, restart: Boolean = false) {
            if (!Prefs(ctx).isConfigured) return
            val i = Intent(ctx, ListenerService::class.java)
            if (restart) i.action = ACTION_RESTART
            ContextCompat.startForegroundService(ctx, i)
        }
    }

    /** El chef marcó que no comes hoy: el aviso no es para ti. */
    private fun skipsMe(msg: org.json.JSONObject, prefs: Prefs): Boolean {
        val skip = msg.optJSONArray("skip") ?: return false
        return (0 until skip.length()).any { skip.optString(it) == prefs.name }
    }
}
