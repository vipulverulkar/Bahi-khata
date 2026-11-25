package com.bahikhata.app.feature.backup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingPeriodicWorkPolicy
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.bahikhata.app.domain.model.Permission
import com.bahikhata.app.domain.model.can
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class BackupViewModel @Inject constructor(
    private val backupManager: BackupManager,
    private val workManager: WorkManager,
    private val session: com.bahikhata.app.core.security.StaffSession,
    private val sync: com.bahikhata.app.domain.repository.SyncRepository
) : ViewModel() {

    private val _files = MutableStateFlow<List<File>>(emptyList())
    val files: StateFlow<List<File>> = _files

    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy

    val pendingCount: StateFlow<Int> = sync.observePendingCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val lastBackup: StateFlow<com.bahikhata.app.data.local.entity.BackupRecordEntity?> =
        sync.observeLastBackup()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _files.value = withContext(Dispatchers.IO) { backupManager.listBackupFiles() }
        }
    }

    private fun allowed(): Boolean =
        session.active.value.can(Permission.BACKUP_RESTORE)

    fun backupNow(doneMessage: String, deniedMessage: String) {
        if (!allowed()) {
            _status.value = deniedMessage
            return
        }
        viewModelScope.launch {
            _busy.value = true
            try {
                withContext(Dispatchers.IO) { backupManager.createBackup() }
                _status.value = doneMessage
                refresh()
            } catch (e: Exception) {
                _status.value = e.message
            } finally {
                _busy.value = false
            }
        }
    }

    fun restore(file: File, doneMessage: String, deniedMessage: String) {
        if (!allowed()) {
            _status.value = deniedMessage
            return
        }
        viewModelScope.launch {
            _busy.value = true
            try {
                val count = withContext(Dispatchers.IO) { backupManager.restoreBackup(file) }
                _status.value = "$doneMessage ($count)"
            } catch (e: Exception) {
                _status.value = e.message
            } finally {
                _busy.value = false
            }
        }
    }

    fun scheduleDailyBackup() {
        val request = PeriodicWorkRequestBuilder<BackupWorker>(24, TimeUnit.HOURS).build()
        workManager.enqueueUniquePeriodicWork(
            "daily_backup",
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
