package ava.music.data

import android.content.Context
import android.os.SystemClock
import java.security.MessageDigest
import java.security.SecureRandom
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * App lock for private playlists: salted SHA-256 PIN (never stored plain,
 * never backed up) + biometric unlock. The session stays unlocked for at
 * most 2 minutes and re-locks when the app goes to background.
 */
class LockStore(context: Context) {
    private val prefs = context.getSharedPreferences("ava_lock", Context.MODE_PRIVATE)

    private val _unlocked = MutableStateFlow(false)
    val unlocked: StateFlow<Boolean> = _unlocked

    private var unlockedUntil = 0L

    private val _bio = MutableStateFlow(prefs.getString(KEY_BIO, "1") == "1")
    val biometricEnabled: StateFlow<Boolean> = _bio

    fun hasPin(): Boolean = !prefs.getString(KEY_HASH, null).isNullOrBlank()

    fun setPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val saltHex = salt.joinToString("") { "%02x".format(it) }
        prefs.edit()
            .putString(KEY_SALT, saltHex)
            .putString(KEY_HASH, hashPin(pin, saltHex))
            .apply()
    }

    fun verifyPin(pin: String): Boolean {
        val salt = prefs.getString(KEY_SALT, null) ?: return false
        val expected = prefs.getString(KEY_HASH, null) ?: return false
        return hashPin(pin, salt) == expected
    }

    fun setBiometric(enabled: Boolean) {
        _bio.value = enabled
        prefs.edit().putString(KEY_BIO, if (enabled) "1" else "0").apply()
    }

    /** Opens the private session for up to [SESSION_MS]. */
    fun unlock() {
        unlockedUntil = SystemClock.elapsedRealtime() + SESSION_MS
        _unlocked.value = true
    }

    fun lock() {
        unlockedUntil = 0
        _unlocked.value = false
    }

    /** Checks the 2-minute expiry; call from a light ticker while unlocked. */
    fun checkExpiry() {
        if (_unlocked.value && SystemClock.elapsedRealtime() > unlockedUntil) lock()
    }

    companion object {
        const val SESSION_MS = 120_000L
        private const val KEY_HASH = "pin_hash"
        private const val KEY_SALT = "pin_salt"
        private const val KEY_BIO = "biometric"

        /** Salted SHA-256, hex. Pure & JVM-testable. */
        fun hashPin(pin: String, saltHex: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val bytes = digest.digest((saltHex + ":" + pin).toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }
}
