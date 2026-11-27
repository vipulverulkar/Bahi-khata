package com.bahikhata.app.core.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the backup password on this device (encrypted at rest) so the
 * daily background backup can run without asking. The password itself is
 * what makes a backup restorable elsewhere; this copy never leaves the phone.
 */
@Singleton
open class BackupPasswordStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs: SharedPreferences by lazy {
        EncryptedSharedPreferences.create(
            context,
            "backup_secret_prefs",
            MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    open fun get(): CharArray? = prefs.getString(KEY, null)?.toCharArray()

    open fun isSet(): Boolean = prefs.contains(KEY)

    open fun set(password: CharArray) {
        require(password.size >= BackupCrypto.MIN_PASSWORD_LENGTH) {
            "Password must be at least ${BackupCrypto.MIN_PASSWORD_LENGTH} characters"
        }
        prefs.edit().putString(KEY, String(password)).apply()
    }

    private companion object {
        const val KEY = "backup_password"
    }
}
