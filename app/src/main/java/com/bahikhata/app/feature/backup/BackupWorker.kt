package com.bahikhata.app.feature.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface BackupWorkerEntryPoint {
    fun backupManager(): BackupManager
    fun preferences(): com.bahikhata.app.core.datastore.PreferencesManager
}

/** Plain CoroutineWorker; Hilt graph is reached through an entry point. */
class BackupWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            val entry = EntryPointAccessors.fromApplication(
                applicationContext,
                BackupWorkerEntryPoint::class.java
            )
            val manager = entry.backupManager()
            // Without a password there is nothing portable to write; the
            // backup screen asks the user to set one.
            if (!manager.hasPassword()) return Result.success()
            val file = manager.createBackup()
            // A copy outside the app survives uninstall / phone reset when
            // the folder is synced (e.g. a cloud-backed folder).
            entry.preferences().getBackupTreeUri()?.let { uri ->
                manager.copyToTree(file, android.net.Uri.parse(uri))
            }
            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}
