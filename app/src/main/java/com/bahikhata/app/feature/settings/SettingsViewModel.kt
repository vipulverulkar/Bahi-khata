package com.bahikhata.app.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.bahikhata.app.core.common.Result
import com.bahikhata.app.core.designsystem.AppTheme
import com.bahikhata.app.core.security.BiometricHelper
import com.bahikhata.app.core.security.PinManager
import com.bahikhata.app.domain.model.BusinessPrefs
import com.bahikhata.app.domain.repository.BusinessRepository
import com.bahikhata.app.domain.repository.SettingsRepository
import com.bahikhata.app.feature.backup.BackupWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val businesses: BusinessRepository,
    private val pinManager: PinManager,
    private val biometricHelper: BiometricHelper,
    private val workManager: WorkManager,
    val session: com.bahikhata.app.core.security.StaffSession
) : ViewModel() {

    val language: StateFlow<String> =
        settings.observeLanguage()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "en")

    val theme: StateFlow<AppTheme> =
        settings.observeTheme().map { AppTheme.fromName(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppTheme.SYSTEM)

    val isPinSet: StateFlow<Boolean> =
        settings.observeLanguage().map { pinManager.isPinSet() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val biometricAvailable: Boolean = biometricHelper.canAuthenticate()

    val biometricEnabled: StateFlow<Boolean> =
        settings.observeBiometricEnabled()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val autoBackup: StateFlow<Boolean> =
        settings.observeAutoBackup()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val secureScreen: StateFlow<Boolean> =
        settings.observeSecureScreen()
            .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setSecureScreen(enabled: Boolean) {
        viewModelScope.launch { settings.setSecureScreen(enabled) }
    }

    val dueAlerts: StateFlow<Boolean> =
        settings.observeDueAlerts()
            .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setDueAlerts(enabled: Boolean) {
        viewModelScope.launch { settings.setDueAlerts(enabled) }
    }

    val reminderLeadDays: StateFlow<Int> =
        settings.observeReminderLeadDays()
            .stateIn(viewModelScope, SharingStarted.Eagerly, 3)

    fun setReminderLeadDays(days: Int) {
        viewModelScope.launch { settings.setReminderLeadDays(days) }
    }

    val reminderTemplate: StateFlow<String?> =
        settings.observeReminderTemplate()
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setReminderTemplate(template: String?) {
        viewModelScope.launch { settings.setReminderTemplate(template) }
    }

    private val _prefs = MutableStateFlow(BusinessPrefs())
    val prefs: StateFlow<BusinessPrefs> = _prefs

    private val _prefsError = MutableStateFlow<String?>(null)
    val prefsError: StateFlow<String?> = _prefsError

    init {
        viewModelScope.launch {
            settings.observeActiveBusinessId().collect { id ->
                _prefs.value = if (id == null) BusinessPrefs()
                else businesses.getBusinessPrefs(id)
            }
        }
    }

    fun setLanguage(code: String) {
        viewModelScope.launch { settings.setLanguage(code) }
    }

    fun setTheme(theme: AppTheme) {
        viewModelScope.launch { settings.setTheme(theme.name) }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settings.setBiometricEnabled(enabled && biometricAvailable)
        }
    }

    fun setAutoBackup(enabled: Boolean) {
        viewModelScope.launch {
            settings.setAutoBackup(enabled)
            if (enabled) {
                val request = PeriodicWorkRequestBuilder<BackupWorker>(24, TimeUnit.HOURS)
                    .build()
                workManager.enqueueUniquePeriodicWork(
                    "daily_backup",
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
            } else {
                workManager.cancelUniqueWork("daily_backup")
            }
        }
    }

    fun updatePrefs(transform: (BusinessPrefs) -> BusinessPrefs) {
        viewModelScope.launch {
            val businessId = settings.getActiveBusinessId() ?: return@launch
            val updated = transform(_prefs.value)
            when (val result = businesses.saveBusinessPrefs(businessId, updated)) {
                is Result.Success -> {
                    _prefs.value = updated
                    _prefsError.value = null
                }
                is Result.Error -> _prefsError.value = result.message
                Result.Loading -> Unit
            }
        }
    }

    fun clearPin() {
        viewModelScope.launch { pinManager.clearPin() }
    }
}
