package id.applock.core

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Stores and verifies the App Lock PIN and applies a delay after repeated failures. */
object Pin {
    const val LENGTH = 4
    private const val FREE_TRIES = 5
    private const val BASE_COOLDOWN_MS = 30_000L
    private const val MAX_COOLDOWN_MS = 60 * 60_000L

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("applock", Context.MODE_PRIVATE)

    fun isSet(ctx: Context) = prefs(ctx).contains("hash")

    fun set(ctx: Context, pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs(ctx).edit()
            .putString("salt", b64(salt))
            .putString("hash", b64(hash(pin, salt)))
            .putInt("fails", 0)
            .putLong("lockUntil", 0)
            .apply()
    }

    /** Milliseconds until another attempt is allowed (0 = allowed now). */
    fun cooldownLeft(ctx: Context): Long =
        (prefs(ctx).getLong("lockUntil", 0) - System.currentTimeMillis()).coerceAtLeast(0)

    fun check(ctx: Context, pin: String): Boolean {
        if (cooldownLeft(ctx) > 0) return false
        val p = prefs(ctx)
        val salt = unb64(p.getString("salt", null) ?: return false)
        val expected = unb64(p.getString("hash", null) ?: return false)
        val ok = MessageDigest.isEqual(hash(pin, salt), expected)
        if (ok) {
            p.edit().putInt("fails", 0).putLong("lockUntil", 0).apply()
        } else {
            val fails = p.getInt("fails", 0) + 1
            val edit = p.edit().putInt("fails", fails)
            if (fails >= FREE_TRIES) {
                val shift = (fails - FREE_TRIES).coerceAtMost(7)
                val wait = (BASE_COOLDOWN_MS shl shift).coerceAtMost(MAX_COOLDOWN_MS)
                edit.putLong("lockUntil", System.currentTimeMillis() + wait)
            }
            edit.apply()
        }
        return ok
    }

    private fun hash(pin: String, salt: ByteArray): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(pin.toCharArray(), salt, 20_000, 256))
            .encoded

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun unb64(s: String) = Base64.decode(s, Base64.NO_WRAP)
}
