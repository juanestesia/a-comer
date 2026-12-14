package com.casa.alacomida

import android.content.Context
import android.util.Log
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import org.json.JSONObject

/**
 * Los avisos llegan por Firebase (FCM): Google despierta al teléfono aunque esté dormido,
 * así que la app no necesita quedar escuchando con un servicio permanente.
 * Cada casa es un "tema" de FCM con el mismo nombre que su canal (derivado del código).
 */
object Push {
    private const val TAG = "Push"
    private const val HI_EVERY_MS = 6 * 60 * 60 * 1000L

    /** Se suscribe al tema de la casa actual (y deja el anterior). Llamar al abrir y al cambiar de casa. */
    fun sync(ctx: Context) {
        val c = ctx.applicationContext
        val prefs = Prefs(c)
        Notifs.dropLegacyService(c)
        if (!prefs.isConfigured) return
        val topic = Crypto.topic(prefs.houseCode)
        val fcm = runCatching { FirebaseMessaging.getInstance() }.getOrNull() ?: return
        prefs.str("fcmTopic")?.takeIf { it != topic }?.let { old -> fcm.unsubscribeFromTopic(old) }
        fcm.subscribeToTopic(topic).addOnCompleteListener { t ->
            if (t.isSuccessful) prefs.put("fcmTopic", topic) else Log.w(TAG, "No se pudo suscribir: ${t.exception?.message}")
            AppEvents.connected.value = t.isSuccessful
            AppEvents.bump()
        }
        if (System.currentTimeMillis() - prefs.lastHiTime > HI_EVERY_MS) Calls.sayHi(c)
    }
}

/** Recibe los mensajes de Firebase. */
class PushService : FirebaseMessagingService() {
    override fun onMessageReceived(rm: RemoteMessage) {
        val data = rm.data["m"] ?: return
        val prefs = Prefs(this)
        if (!prefs.isConfigured) return
        Inbox.handle(this, prefs, Channel.of(prefs), data, rm.sentTime / 1000)
    }

    /** Token nuevo: los temas van con el token, hay que volver a suscribirse. */
    override fun onNewToken(token: String) {
        Prefs(this).put("fcmTopic", null)
        Push.sync(this)
    }
}

/** Qué hacer con cada mensaje que llega de la casa. */
object Inbox {
    private const val TAG = "Inbox"
    private const val MAX_CALL_AGE_SEC = 30 * 60

    /** [sealed] es el mensaje cifrado; [sentSec] la hora de envío si el mensaje no trae la suya. */
    fun handle(c: Context, prefs: Prefs, ch: Channel, sealed: String, sentSec: Long) {
        try {
            val msg = JSONObject(Crypto.openText(ch.key, sealed) ?: return)
            val time = msg.optLong("ts").takeIf { it > 0 } ?: sentSec
            val ageSec = System.currentTimeMillis() / 1000 - time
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
                Msg.HI -> if (isNew && System.currentTimeMillis() - prefs.lastHiTime > 60_000) Calls.sayHi(c)
                // El aviso, "falta poco" y la pregunta son para todos, también para los otros chefs.
                Msg.CALL -> if (ageSec < MAX_CALL_AGE_SEC && !skipsMe(msg, prefs)) {
                    prefs.lastCallerId = from
                    prefs.lastCallerName = who
                    prefs.put("lastRing", org.json.JSONObject().put("id", callId).put("t", System.currentTimeMillis()).put("cook", who).toString())
                    val audio = msg.optString("a").takeIf { it.startsWith(ch.server + "/") }
                    AlarmController.start(c, who, callId, audio, ageSec)
                }
                Msg.ACK -> if (prefs.role == Role.COOK && callId == prefs.lastCallId) {
                    val reply = Reply.of(msg.optString("r"))
                    prefs.addAnswer(who, reply)
                    Notifs.showConfirmation(c, who, reply)
                    CookWidget.updateAll(c)
                }
                Msg.SOON -> if (ageSec < 20 * 60 && !skipsMe(msg, prefs)) {
                    Notifs.showSoon(c, who, msg.optInt("min", 10))
                }
                Msg.ASK -> if (Today.isToday(time * 1000)) {
                    Today.setPendingAsk(prefs, Ask(callId, from, who, time * 1000))
                    Notifs.showAsk(c, who)
                }
                Msg.EAT -> if (prefs.role == Role.COOK && callId == Today.myAsk(prefs)?.first) {
                    val e = Eat.of(msg.optString("r"))
                    Today.addEatAnswer(prefs, who, e)
                    Notifs.showEat(c, who, e)
                }
                Msg.MENU -> if (Today.isToday(time * 1000)) {
                    Today.receiveMenu(c, ch, msg, who, time * 1000)
                }
                Msg.RATE -> {
                    val r = Rating(
                        cookId = msg.optString("cook"), cookName = msg.optString("cookName").take(30),
                        byId = from, byName = who, stars = msg.optInt("s").coerceIn(1, 5),
                        comment = msg.optString("c").take(200), callId = callId, time = time * 1000
                    )
                    if (r.cookId.isNotBlank() && prefs.addRating(r) && r.cookId == prefs.deviceId) {
                        Notifs.showRating(c, r)
                    }
                }
            }
            AppEvents.bump()
        } catch (e: Exception) {
            Log.w(TAG, "Mensaje ignorado: ${e.message}")
        }
    }

    /** El chef marcó que no comes hoy: el aviso no es para ti. */
    private fun skipsMe(msg: JSONObject, prefs: Prefs): Boolean {
        val skip = msg.optJSONArray("skip") ?: return false
        return (0 until skip.length()).any { skip.optString(it) == prefs.name }
    }
}
