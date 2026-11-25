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
            .putInt(KEY_ATTEMPTS, 0)
            .putLong(KEY_LOCK_UNTIL, 0L)
            .apply()
        return true
    }

    fun verify(pin: String): PinResult {
        val now = System.currentTimeMillis()
        val lockedUntil = prefs.getLong(KEY_LOCK_UNTIL, 0L)
        if (now < lockedUntil) return PinResult.Locked(lockedUntil - now)
        val stored = prefs.getString(KEY_HASH, null)
            ?: return PinResult.NotSet
        val saltString = prefs.getString(KEY_SALT, null)
            ?: return PinResult.NotSet
        val salt = PinHasher.decodeSalt(saltString)
        return if (PinHasher.hash(pin, salt) == stored) {
            prefs.edit().putInt(KEY_ATTEMPTS, 0).apply()
            PinResult.Ok
        } else {
            val attempts = prefs.getInt(KEY_ATTEMPTS, 0) + 1
            if (attempts >= Constants.MAX_PIN_ATTEMPTS) {
                prefs.edit()
                    .putInt(KEY_ATTEMPTS, 0)
                    .putLong(KEY_LOCK_UNTIL, now + Constants.PIN_LOCKOUT_MILLIS)
                    .apply()
                PinResult.Locked(Constants.PIN_LOCKOUT_MILLIS)
            } else {
                prefs.edit().putInt(KEY_ATTEMPTS, attempts).apply()
                PinResult.Wrong(Constants.MAX_PIN_ATTEMPTS - attempts)
            }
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
    }
}

sealed interface PinResult {
    data object Ok : PinResult
    data object NotSet : PinResult
    data class Wrong(val remainingAttempts: Int) : PinResult
    data class Locked(val retryInMillis: Long) : PinResult
}
