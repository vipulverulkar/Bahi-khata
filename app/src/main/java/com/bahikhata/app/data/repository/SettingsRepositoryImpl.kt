package com.bahikhata.app.data.repository

import com.bahikhata.app.core.datastore.PreferencesManager
import com.bahikhata.app.domain.repository.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

class SettingsRepositoryImpl @Inject constructor(
    private val prefs: PreferencesManager
) : SettingsRepository {
    override suspend fun setActiveBusinessId(id: Long?) = prefs.setActiveBusinessId(id)
    override fun observeActiveBusinessId(): Flow<Long?> = prefs.observeActiveBusinessId()
    override suspend fun getActiveBusinessId(): Long? = prefs.getActiveBusinessId()
    override suspend fun setOnboardingDone(done: Boolean) = prefs.setOnboardingDone(done)
    override fun observeOnboardingDone(): Flow<Boolean> = prefs.observeOnboardingDone()
    override suspend fun setLanguage(code: String) = prefs.setLanguage(code)
    override fun observeLanguage(): Flow<String> = prefs.observeLanguage()
    override suspend fun setTheme(name: String) = prefs.setTheme(name)
    override fun observeTheme(): Flow<String> = prefs.observeTheme()
    override fun observeBiometricEnabled(): Flow<Boolean> = prefs.observeBiometricEnabled()
    override suspend fun setBiometricEnabled(enabled: Boolean) =
        prefs.setBiometricEnabled(enabled)
    override fun observeAutoBackup(): Flow<Boolean> = prefs.observeAutoBackup()
    override suspend fun setAutoBackup(enabled: Boolean) = prefs.setAutoBackup(enabled)
    override fun observeSecureScreen(): Flow<Boolean> = prefs.observeSecureScreen()
    override suspend fun setSecureScreen(enabled: Boolean) = prefs.setSecureScreen(enabled)
    override fun observeDueAlerts(): Flow<Boolean> = prefs.observeDueAlerts()
    override suspend fun setDueAlerts(enabled: Boolean) = prefs.setDueAlerts(enabled)
    override fun observeReminderLeadDays(): Flow<Int> = prefs.observeReminderLeadDays()
    override suspend fun setReminderLeadDays(days: Int) = prefs.setReminderLeadDays(days)
    override fun observeReminderTemplate(): Flow<String?> = prefs.observeReminderTemplate()
    override suspend fun setReminderTemplate(template: String?) = prefs.setReminderTemplate(template)
}
