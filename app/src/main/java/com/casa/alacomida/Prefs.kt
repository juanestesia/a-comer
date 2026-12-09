package com.casa.alacomida

import android.content.Context
import java.security.SecureRandom
import java.util.UUID

enum class Role { COOK, EATER }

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

    var lastMessageId: String?
        get() = sp.getString("lastMessageId", null)
        set(v) { sp.edit().putString("lastMessageId", v).apply() }

    var lastAlarmCallId: String?
        get() = sp.getString("lastAlarmCallId", null)
        set(v) { sp.edit().putString("lastAlarmCallId", v).apply() }

    val lastCallId: String? get() = sp.getString("lastCallId", null)

    var lastCallTime: Long
        get() = sp.getLong("lastCallTime", 0L)
        set(v) { sp.edit().putLong("lastCallTime", v).apply() }

    val confirmations: List<String>
        get() = (sp.getString("confirmations", "") ?: "").split("\n").filter { it.isNotBlank() }

    val deviceId: String
        get() = sp.getString("deviceId", null)
            ?: UUID.randomUUID().toString().also { sp.edit().putString("deviceId", it).apply() }

    val isConfigured: Boolean
        get() = name.isNotBlank() && role != null && isValidCode(houseCode)

    /** El cocinero empieza un llamado nuevo: se borran las confirmaciones anteriores. */
    fun startCall(id: String) {
        sp.edit()
            .putString("lastCallId", id)
            .putLong("lastCallTime", System.currentTimeMillis())
            .putString("confirmations", "")
            .apply()
    }

    @Synchronized
    fun addConfirmation(who: String) {
        val list = confirmations
        if (who !in list) sp.edit().putString("confirmations", (list + who).joinToString("\n")).apply()
    }

    companion object {
        private val CODE_RE = Regex("^[A-Za-z0-9_-]{8,64}$")
        fun isValidCode(code: String) = CODE_RE.matches(code)

        fun newCode(): String {
            val chars = "abcdefghijkmnpqrstuvwxyz23456789"
            val r = SecureRandom()
            return "alacomida-" + (1..14).map { chars[r.nextInt(chars.length)] }.joinToString("")
        }
    }
}
