package com.bahikhata.app.core.datastore

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

val Context.appDataStore by preferencesDataStore(name = "bahi_khata_prefs")

@Singleton
class PreferencesManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val ACTIVE_BUSINESS_ID = longPreferencesKey("active_business_id")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val LANGUAGE = stringPreferencesKey("language")
        val THEME = stringPreferencesKey("theme")
        val USER_ID = longPreferencesKey("user_id")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val AUTO_BACKUP = booleanPreferencesKey("auto_backup")
        val SECURE_SCREEN = booleanPreferencesKey("secure_screen")
        val DUE_ALERTS = booleanPreferencesKey("due_alerts")
        val REMINDER_LEAD_DAYS = intPreferencesKey("reminder_lead_days")
        val REMINDER_TEMPLATE = stringPreferencesKey("reminder_template")
        val BACKUP_TREE_URI = stringPreferencesKey("backup_tree_uri")
    }

    fun observeActiveBusinessId(): Flow<Long?> =
        context.appDataStore.data.map { it[Keys.ACTIVE_BUSINESS_ID] }

    suspend fun getActiveBusinessId(): Long? =
        context.appDataStore.data.map { it[Keys.ACTIVE_BUSINESS_ID] }.first()

    suspend fun setActiveBusinessId(id: Long?) {
        context.appDataStore.edit { prefs ->
            if (id == null) prefs.remove(Keys.ACTIVE_BUSINESS_ID)
            else prefs[Keys.ACTIVE_BUSINESS_ID] = id
        }
    }

    fun observeOnboardingDone(): Flow<Boolean> =
        context.appDataStore.data.map { it[Keys.ONBOARDING_DONE] ?: false }

    suspend fun setOnboardingDone(done: Boolean) {
        context.appDataStore.edit { it[Keys.ONBOARDING_DONE] = done }
    }

    fun observeLanguage(): Flow<String> =
        context.appDataStore.data.map { it[Keys.LANGUAGE] ?: "en" }

    suspend fun setLanguage(code: String) {
        context.appDataStore.edit { it[Keys.LANGUAGE] = code }
    }

    fun observeTheme(): Flow<String> =
        context.appDataStore.data.map { it[Keys.THEME] ?: "SYSTEM" }

    suspend fun setTheme(name: String) {
        context.appDataStore.edit { it[Keys.THEME] = name }
    }

    suspend fun getUserId(): Long? =
        context.appDataStore.data.map { it[Keys.USER_ID] }.first()

    suspend fun setUserId(id: Long) {
        context.appDataStore.edit { it[Keys.USER_ID] = id }
    }

    fun observeBiometricEnabled(): Flow<Boolean> =
        context.appDataStore.data.map { it[Keys.BIOMETRIC_ENABLED] ?: false }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.appDataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }
    }

    fun observeAutoBackup(): Flow<Boolean> =
        context.appDataStore.data.map { it[Keys.AUTO_BACKUP] ?: false }

    suspend fun setAutoBackup(enabled: Boolean) {
        context.appDataStore.edit { it[Keys.AUTO_BACKUP] = enabled }
    }

    /** Daily "payments due" notification; on by default. */
    fun observeDueAlerts(): Flow<Boolean> =
        context.appDataStore.data.map { it[Keys.DUE_ALERTS] ?: true }

    suspend fun setDueAlerts(enabled: Boolean) {
        context.appDataStore.edit { it[Keys.DUE_ALERTS] = enabled }
    }

    /** Days before a due date to include in auto-reminders; 0 = due/overdue only. */
    fun observeReminderLeadDays(): Flow<Int> =
        context.appDataStore.data.map { it[Keys.REMINDER_LEAD_DAYS] ?: 3 }

    suspend fun setReminderLeadDays(days: Int) {
        context.appDataStore.edit { it[Keys.REMINDER_LEAD_DAYS] = days.coerceIn(0, 30) }
    }

    /** Custom reminder message template (null = built-in default). */
    fun observeReminderTemplate(): Flow<String?> =
        context.appDataStore.data.map { it[Keys.REMINDER_TEMPLATE] }

    suspend fun setReminderTemplate(template: String?) {
        context.appDataStore.edit { prefs ->
            if (template.isNullOrBlank()) prefs.remove(Keys.REMINDER_TEMPLATE)
            else prefs[Keys.REMINDER_TEMPLATE] = template
        }
    }

    fun observeSecureScreen(): Flow<Boolean> =
        context.appDataStore.data.map { it[Keys.SECURE_SCREEN] ?: true }

    suspend fun setSecureScreen(enabled: Boolean) {
        context.appDataStore.edit { it[Keys.SECURE_SCREEN] = enabled }
    }

    /** Persisted SAF tree the daily backup copies into (null = app-only). */
    fun observeBackupTreeUri(): Flow<String?> =
        context.appDataStore.data.map { it[Keys.BACKUP_TREE_URI] }

    suspend fun getBackupTreeUri(): String? =
        context.appDataStore.data.map { it[Keys.BACKUP_TREE_URI] }.first()

    suspend fun setBackupTreeUri(uri: String?) {
        context.appDataStore.edit { prefs ->
            if (uri == null) prefs.remove(Keys.BACKUP_TREE_URI)
            else prefs[Keys.BACKUP_TREE_URI] = uri
        }
    }
}
