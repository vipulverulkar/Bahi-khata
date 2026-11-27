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
import android.net.Uri
import com.bahikhata.app.core.datastore.PreferencesManager
import com.bahikhata.app.core.security.BackupCrypto
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Localized texts the ViewModel reports back; built by the screen. */
data class BackupMessages(
    val done: String,
    val denied: String,
    val passwordFirst: String,
    val wrongPassword: String,
    val exported: String,
    val folderError: String
)

/** A restore waiting for the user's confirmation (and maybe a password). */
data class PendingRestore(val file: File, val askPassword: Boolean, val fromImport: Boolean)

@HiltViewModel
class BackupViewModel @Inject constructor(
    private val backupManager: BackupManager,
    private val workManager: WorkManager,
    private val session: com.bahikhata.app.core.security.StaffSession,
    private val sync: com.bahikhata.app.domain.repository.SyncRepository,
    private val prefs: PreferencesManager
) : ViewModel() {

    private val _files = MutableStateFlow<List<File>>(emptyList())
    val files: StateFlow<List<File>> = _files

    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy

    private val _hasPassword = MutableStateFlow(backupManager.hasPassword())
    val hasPassword: StateFlow<Boolean> = _hasPassword

    private val _pendingRestore = MutableStateFlow<PendingRestore?>(null)
    val pendingRestore: StateFlow<PendingRestore?> = _pendingRestore

    val treeUri: StateFlow<String?> = prefs.observeBackupTreeUri()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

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

    /** Returns null on success, or the (already localized) error. */
    fun setPassword(password: String, confirm: String, tooShort: String, mismatch: String): String? {
        if (password.length < BackupCrypto.MIN_PASSWORD_LENGTH) return tooShort
        if (password != confirm) return mismatch
        backupManager.setPassword(password.toCharArray())
        _hasPassword.value = true
        return null
    }

    fun backupNow(m: BackupMessages) {
        if (!allowed()) {
            _status.value = m.denied
            return
        }
        if (!backupManager.hasPassword()) {
            _status.value = m.passwordFirst
            return
        }
        viewModelScope.launch {
            _busy.value = true
            try {
                val file = withContext(Dispatchers.IO) { backupManager.createBackup() }
                _status.value = m.done
                prefs.getBackupTreeUri()?.let { uri ->
                    val ok = withContext(Dispatchers.IO) {
                        runCatching { backupManager.copyToTree(file, Uri.parse(uri)) }.isSuccess
                    }
                    if (!ok) _status.value = m.folderError
                }
                refresh()
            } catch (e: Exception) {
                _status.value = e.message
            } finally {
                _busy.value = false
            }
        }
    }

    /** Saves a copy of [file] to a document the user picked. */
    fun export(file: File, target: Uri, m: BackupMessages) {
        viewModelScope.launch {
            _status.value = runCatching {
                withContext(Dispatchers.IO) { backupManager.exportTo(file, target) }
            }.fold({ m.exported }, { it.message })
        }
    }

    fun setTree(uri: Uri?) {
        viewModelScope.launch { prefs.setBackupTreeUri(uri?.toString()) }
    }

    /** Step 1 for a local file: ask for confirmation. */
    fun requestRestore(file: File, m: BackupMessages) {
        if (!allowed()) {
            _status.value = m.denied
            return
        }
        val needs = backupManager.needsPassword(file)
        _pendingRestore.value = PendingRestore(
            file, askPassword = needs && !backupManager.hasPassword(), fromImport = false
        )
    }

    /** Step 1 for a picked document: copy it in, then confirm. */
    fun requestImport(source: Uri, m: BackupMessages) {
        if (!allowed()) {
            _status.value = m.denied
            return
        }
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { backupManager.importToCache(source) } }
                .onSuccess { file ->
                    // A file from another phone usually has a different
                    // password than the one saved here, so always ask.
                    _pendingRestore.value = PendingRestore(
                        file, askPassword = backupManager.needsPassword(file), fromImport = true
                    )
                }
                .onFailure { _status.value = it.message }
        }
    }

    fun dismissRestore() {
        _pendingRestore.value?.takeIf { it.fromImport }?.file?.delete()
        _pendingRestore.value = null
    }

    /** Step 2: restore; a wrong password keeps the dialog open asking for it. */
    fun confirmRestore(password: String?, m: BackupMessages) {
        val pending = _pendingRestore.value ?: return
        viewModelScope.launch {
            _busy.value = true
            try {
                val count = withContext(Dispatchers.IO) {
                    backupManager.restoreBackup(
                        pending.file, password?.takeIf { it.isNotEmpty() }?.toCharArray()
                    )
                }
                _status.value = "${m.done} ($count)"
                dismissRestore()
            } catch (e: BackupCrypto.BadPasswordException) {
                _status.value = m.wrongPassword
                _pendingRestore.value = pending.copy(askPassword = true)
            } catch (e: PasswordRequiredException) {
                _pendingRestore.value = pending.copy(askPassword = true)
            } catch (e: Exception) {
                _status.value = e.message
                dismissRestore()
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
