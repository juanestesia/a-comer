package com.casa.alacomida

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cifrado de punta a punta con el código de la casa.
 * - El canal de ntfy NO es el código: es un resumen (hash) del código.
 * - Cada mensaje, audio y foto va cifrado con AES-256-GCM; la clave sale del código.
 * Así ntfy (o quien espíe el canal) solo ve bytes ilegibles.
 */
object Crypto {
    private const val PREFIX = "e1:"
    private val rnd = SecureRandom()

    fun topic(code: String): String = "ac-" + sha256("a-comer/canal/$code").toHex().take(32)

    /** Clave derivada lento (PBKDF2) para que adivinar códigos cortos cueste caro. */
    fun key(code: String): SecretKeySpec {
        val salt = sha256("a-comer/sal/v1").copyOf(16)
        val spec = PBEKeySpec(code.toCharArray(), salt, 60_000, 256)
        val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(raw, "AES")
    }

    fun seal(key: SecretKeySpec, plain: ByteArray): ByteArray {
        val iv = ByteArray(12).also { rnd.nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        return iv + c.doFinal(plain)
    }

    fun open(key: SecretKeySpec, sealed: ByteArray): ByteArray? = runCatching {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, sealed, 0, 12))
        c.doFinal(sealed, 12, sealed.size - 12)
    }.getOrNull()

    fun sealText(key: SecretKeySpec, text: String): String =
        PREFIX + Base64.getEncoder().encodeToString(seal(key, text.toByteArray(Charsets.UTF_8)))

    /** null si no es nuestro o no se puede descifrar (otra clave, mensaje alterado). */
    fun openText(key: SecretKeySpec, text: String): String? {
        if (!text.startsWith(PREFIX)) return null
        val bytes = runCatching { Base64.getDecoder().decode(text.substring(PREFIX.length)) }.getOrNull() ?: return null
        return open(key, bytes)?.toString(Charsets.UTF_8)
    }

    private fun sha256(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8))
    private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }
}

/** Servidor + canal + clave de la casa. La clave se calcula una vez y se guarda en memoria. */
class Channel private constructor(val server: String, val topic: String, val key: SecretKeySpec) {
    companion object {
        @Volatile private var cached: Pair<String, Channel>? = null

        fun of(prefs: Prefs): Channel {
            val id = prefs.server + "|" + prefs.houseCode
            cached?.let { if (it.first == id) return it.second }
            val ch = Channel(prefs.server, Crypto.topic(prefs.houseCode), Crypto.key(prefs.houseCode))
            cached = id to ch
            return ch
        }
    }
}
