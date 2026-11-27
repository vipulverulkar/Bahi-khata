package com.bahikhata.app.core.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.bahikhata.app.core.common.Constants
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * PIN handling: stores a salted SHA-256 verifier in encrypted preferences.
 * The raw PIN is never persisted. Failed attempts are throttled.
 */
@Singleton
class PinManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs: SharedPreferences by lazy {
        EncryptedSharedPreferences.create(
            context,
            "pin_prefs",
            MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun isPinSet(): Boolean = prefs.contains(KEY_HASH)

    fun setPin(pin: String): Boolean {
        if (pin.length < Constants.MIN_PIN_LENGTH || !pin.all { it.isDigit() }) return false
        val salt = PinHasher.generateSalt()
        prefs.edit()
            .putString(KEY_HASH, PinHasher.hash(pin, salt))
            .putString(KEY_SALT, PinHasher.encodeSalt(salt))
            .apply()
        recordSuccess(OWNER)
        return true
    }

    fun verify(pin: String): PinResult {
        lockedFor(OWNER)?.let { return PinResult.Locked(it) }
        val stored = prefs.getString(KEY_HASH, null)
            ?: return PinResult.NotSet
        val saltString = prefs.getString(KEY_SALT, null)
            ?: return PinResult.NotSet
        val salt = PinHasher.decodeSalt(saltString)
        return if (PinHasher.hash(pin, salt) == stored) {
            recordSuccess(OWNER)
            PinResult.Ok
        } else {
            recordFailure(OWNER)
        }
    }

    /**
     * Throttling for staff PINs (same policy as the owner PIN). Call
     * [staffLockedFor] before checking a PIN, then [recordStaffResult].
     */
    fun staffLockedFor(staffId: Long): Long? = lockedFor("staff_$staffId")

    fun recordStaffResult(staffId: Long, ok: Boolean): PinResult =
        if (ok) {
            recordSuccess("staff_$staffId")
            PinResult.Ok
        } else {
            recordFailure("staff_$staffId")
        }

    /** Remaining lockout in ms, or null if attempts are allowed now. */
    private fun lockedFor(scope: String): Long? {
        val now = System.currentTimeMillis()
        val lastFail = prefs.getLong("${scope}_$KEY_LAST_FAIL", 0L)
        var lockedUntil = prefs.getLong("${scope}_$KEY_LOCK_UNTIL", 0L)
        if (now < lastFail) {
            // The clock moved backwards: keep the remaining lockout relative
            // to "now" instead of letting a clock change unlock the PIN.
            lockedUntil = now + (lockedUntil - lastFail).coerceAtLeast(0L)
            prefs.edit()
                .putLong("${scope}_$KEY_LAST_FAIL", now)
                .putLong("${scope}_$KEY_LOCK_UNTIL", lockedUntil)
                .apply()
        }
        return (lockedUntil - now).takeIf { it > 0 }
    }

    private fun recordSuccess(scope: String) {
        prefs.edit()
            .putInt("${scope}_$KEY_ATTEMPTS", 0)
            .putInt("${scope}_$KEY_LOCKOUTS", 0)
            .putLong("${scope}_$KEY_LOCK_UNTIL", 0L)
            .apply()
    }

    /** Each lockout doubles (1, 2, 4 ... min), capped at one hour. */
    private fun recordFailure(scope: String): PinResult {
        val now = System.currentTimeMillis()
        val attempts = prefs.getInt("${scope}_$KEY_ATTEMPTS", 0) + 1
        return if (attempts >= Constants.MAX_PIN_ATTEMPTS) {
            val lockouts = prefs.getInt("${scope}_$KEY_LOCKOUTS", 0)
            val duration = (Constants.PIN_LOCKOUT_MILLIS shl lockouts.coerceAtMost(6))
                .coerceAtMost(MAX_LOCKOUT_MILLIS)
            prefs.edit()
                .putInt("${scope}_$KEY_ATTEMPTS", 0)
                .putInt("${scope}_$KEY_LOCKOUTS", lockouts + 1)
                .putLong("${scope}_$KEY_LAST_FAIL", now)
                .putLong("${scope}_$KEY_LOCK_UNTIL", now + duration)
                .apply()
            PinResult.Locked(duration)
        } else {
            prefs.edit()
                .putInt("${scope}_$KEY_ATTEMPTS", attempts)
                .putLong("${scope}_$KEY_LAST_FAIL", now)
                .apply()
            PinResult.Wrong(Constants.MAX_PIN_ATTEMPTS - attempts)
        }
    }

    fun clearPin() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val KEY_HASH = "pin_hash"
        const val KEY_SALT = "pin_salt"
        const val KEY_ATTEMPTS = "pin_attempts"
        const val KEY_LOCK_UNTIL = "pin_lock_until"
        const val KEY_LOCKOUTS = "pin_lockouts"
        const val KEY_LAST_FAIL = "pin_last_fail"
        const val OWNER = "owner"
        const val MAX_LOCKOUT_MILLIS = 60L * 60_000L
    }
}

sealed interface PinResult {
    data object Ok : PinResult
    data object NotSet : PinResult
    data class Wrong(val remainingAttempts: Int) : PinResult
    data class Locked(val retryInMillis: Long) : PinResult
}
