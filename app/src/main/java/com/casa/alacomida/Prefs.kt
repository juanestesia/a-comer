package com.casa.alacomida

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.UUID

enum class Role { COOK, EATER }

/** Respuestas rápidas del que come. */
enum class Reply(val code: String, private val es: Pair<String, String>, private val en: Pair<String, String>) {
    GO("go", "¡Voy!" to "Viene", "Coming!" to "Coming"),
    FIVE("5", "5 min" to "En 5 min", "5 min" to "In 5 min"),
    SAVE("save", "Guárdame" to "Guárdale", "Save me some" to "Save a plate"),
    NO("no", "No como" to "No come", "Not eating" to "Not eating");

    val button get() = if (Lang.isEn) en.first else es.first
    val status get() = if (Lang.isEn) en.second else es.second

    companion object {
        fun of(code: String?) = entries.firstOrNull { it.code == code } ?: GO
    }
}

data class Answer(val name: String, val reply: Reply)
data class Member(val id: String, val name: String, val role: Role, val seen: Long)
data class Rating(
    val cookId: String, val cookName: String, val byId: String, val byName: String,
    val stars: Int, val comment: String, val callId: String, val time: Long,
)
data class CookScore(val cookId: String, val cookName: String, val avg: Float, val count: Int, val latest: List<Rating>)
data class PendingRate(val cookId: String, val cookName: String, val callId: String, val dueAt: Long)

/** Datos guardados en el teléfono. */
class Prefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("prefs", Context.MODE_PRIVATE)

    var name: String
        get() = sp.getString("name", "") ?: ""
        set(v) { sp.edit().putString("name", v).apply() }

    var role: Role?
        get() = sp.getString("role", null)?.let { runCatching { Role.valueOf(it) }.getOrNull() }
        set(v) { sp.edit().putString("role", v?.name).apply() }

    var houseCode: String
        get() = sp.getString("code", "") ?: ""
        set(v) { sp.edit().putString("code", v).apply() }

    /** Servidor ntfy (por defecto el público, gratis). */
    var server: String
        get() = sp.getString("server", DEFAULT_SERVER) ?: DEFAULT_SERVER
        set(v) { sp.edit().putString("server", normalizeServer(v)).apply() }

    /** Último mensaje leído (por canal: si cambia el canal, se empieza de cero). */
    var lastMessageId: String?
        get() = if (sp.getString("lastTopic", null) == Crypto.topic(houseCode) + server) sp.getString("lastMessageId", null) else null
        set(v) { sp.edit().putString("lastMessageId", v).putString("lastTopic", Crypto.topic(houseCode) + server).apply() }

    var lastAlarmCallId: String?
        get() = sp.getString("lastAlarmCallId", null)
        set(v) { sp.edit().putString("lastAlarmCallId", v).apply() }

    val lastCallId: String? get() = sp.getString("lastCallId", null)

    var lastCallTime: Long
        get() = sp.getLong("lastCallTime", 0L)
        set(v) { sp.edit().putLong("lastCallTime", v).apply() }

    /** Respuestas al último llamado (en orden de llegada). */
    val answers: List<Answer>
        get() = runCatching {
            val a = JSONArray(sp.getString("answers", "[]"))
            (0 until a.length()).map { a.getJSONObject(it).let { o -> Answer(o.getString("n"), Reply.of(o.optString("r"))) } }
        }.getOrDefault(emptyList())

    /** Nombres de los que respondieron (compatibilidad). */
    val confirmations: List<String> get() = answers.map { it.name }

    var lastHiTime: Long
        get() = sp.getLong("lastHiTime", 0L)
        set(v) { sp.edit().putLong("lastHiTime", v).apply() }

    /** Último que llamó (lo usa el comensal para puntuar). */
    var lastCallerId: String
        get() = sp.getString("lastCallerId", "") ?: ""
        set(v) { sp.edit().putString("lastCallerId", v).apply() }
    var lastCallerName: String
        get() = sp.getString("lastCallerName", "") ?: ""
        set(v) { sp.edit().putString("lastCallerName", v).apply() }

    var lastSoonTime: Long
        get() = sp.getLong("lastSoonTime", 0L)
        set(v) { sp.edit().putLong("lastSoonTime", v).apply() }

    val deviceId: String
        get() = sp.getString("deviceId", null)
            ?: UUID.randomUUID().toString().also { sp.edit().putString("deviceId", it).apply() }

    val isConfigured: Boolean
        get() = name.isNotBlank() && role != null && isValidCode(houseCode)

    /** El cocinero empieza un llamado nuevo: se borran las confirmaciones anteriores. */
    /** Deja la comida en blanco (sin aviso ni respuestas). */
    fun clearMeal() {
        sp.edit().putLong("lastCallTime", 0L).putString("answers", "[]").putLong("lastSoonTime", 0L).apply()
    }

    fun startCall(id: String) {
        sp.edit()
            .putString("lastCallId", id)
            .putLong("lastCallTime", System.currentTimeMillis())
            .putString("answers", "[]")
            .apply()
    }

    /** Guarda (o cambia) la respuesta de alguien al llamado actual. */
    @Synchronized
    fun addAnswer(who: String, reply: Reply) {
        val list = answers.filter { it.name != who } + Answer(who, reply)
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("n", it.name).put("r", it.reply.code)) }
        sp.edit().putString("answers", a.toString()).apply()
    }

    fun addConfirmation(who: String) = addAnswer(who, Reply.GO)

    // ---------- Miembros de la casa ----------

    val members: List<Member>
        get() = runCatching {
            val o = JSONObject(sp.getString("members", "{}"))
            o.keys().asSequence().map { id ->
                val m = o.getJSONObject(id)
                Member(id, m.getString("n"), runCatching { Role.valueOf(m.getString("r")) }.getOrDefault(Role.EATER), m.optLong("s"))
            }.toList()
        }.getOrDefault(emptyList())

    /** Agrega o actualiza a alguien de la casa. Devuelve true si era nuevo. */
    @Synchronized
    fun upsertMember(id: String, name: String, role: Role): Boolean {
        if (id.isBlank() || id == deviceId) return false
        val o = runCatching { JSONObject(sp.getString("members", "{}")) }.getOrDefault(JSONObject())
        val isNew = !o.has(id)
        o.put(id, JSONObject().put("n", name).put("r", role.name).put("s", System.currentTimeMillis()))
        sp.edit().putString("members", o.toString()).apply()
        return isNew
    }

    fun clearMembers() = sp.edit().putString("members", "{}").apply()

    // ---------- Puntuaciones ----------

    val ratings: List<Rating>
        get() = runCatching {
            val a = JSONArray(sp.getString("ratings", "[]"))
            (0 until a.length()).map { i ->
                a.getJSONObject(i).let {
                    Rating(
                        it.getString("cook"), it.optString("cookName"), it.getString("by"), it.optString("byName"),
                        it.getInt("s"), it.optString("c"), it.optString("id"), it.optLong("at")
                    )
                }
            }
        }.getOrDefault(emptyList())

    /** Guarda una nota. Devuelve false si ya estaba (misma persona, mismo llamado). */
    @Synchronized
    fun addRating(r: Rating): Boolean {
        val list = ratings
        if (list.any { it.byId == r.byId && it.callId == r.callId && it.cookId == r.cookId }) return false
        val a = JSONArray()
        (list + r).takeLast(500).forEach {
            a.put(
                JSONObject().put("cook", it.cookId).put("cookName", it.cookName).put("by", it.byId).put("byName", it.byName)
                    .put("s", it.stars).put("c", it.comment).put("id", it.callId).put("at", it.time)
            )
        }
        sp.edit().putString("ratings", a.toString()).apply()
        return true
    }

    /** Promedio por cocinero, el mejor primero. */
    fun cookScores(): List<CookScore> = ratings.groupBy { it.cookId }.map { (id, rs) ->
        CookScore(id, rs.last().cookName, rs.map { it.stars }.average().toFloat(), rs.size, rs.sortedByDescending { it.time }.take(3))
    }.sortedByDescending { it.avg }

    fun scoreOf(cookId: String) = cookScores().firstOrNull { it.cookId == cookId }

    var pendingRate: PendingRate?
        get() = runCatching {
            val o = JSONObject(sp.getString("pendingRate", null) ?: return null)
            PendingRate(o.getString("cook"), o.getString("cookName"), o.getString("id"), o.getLong("due"))
        }.getOrNull()
        set(v) {
            sp.edit().putString(
                "pendingRate",
                v?.let { JSONObject().put("cook", it.cookId).put("cookName", it.cookName).put("id", it.callId).put("due", it.dueAt).toString() }
            ).apply()
        }

    // Acceso genérico para datos en JSON (pregunta del día, menú).
    internal fun str(key: String): String? = sp.getString(key, null)
    internal fun put(key: String, v: String?) = sp.edit().putString(key, v).apply()

    companion object {
        const val DEFAULT_SERVER = "https://ntfy.sh"
        private val CODE_RE = Regex("^[A-Za-z0-9_-]{8,64}$")
        private val SERVER_RE = Regex("^https://[A-Za-z0-9.-]+(:[0-9]{1,5})?(/[A-Za-z0-9._~/-]*)?$")

        fun normalizeServer(s: String) = s.trim().trimEnd('/').ifBlank { DEFAULT_SERVER }
        fun isValidServer(s: String) = SERVER_RE.matches(normalizeServer(s))
        fun isValidCode(code: String) = CODE_RE.matches(code)

        fun newCode(): String {
            val chars = "abcdefghijkmnpqrstuvwxyz23456789"
            val r = SecureRandom()
            return "alacomida-" + (1..14).map { chars[r.nextInt(chars.length)] }.joinToString("")
        }
    }
}
