package com.bahikhata.app.domain.repository

import com.bahikhata.app.data.local.entity.BackupRecordEntity
import com.bahikhata.app.data.local.entity.SyncOutboxEntity
import kotlinx.coroutines.flow.Flow

/**
 * Local sync-readiness state. Everything here works offline; it reports
 * what a future cloud sync would upload, and what encrypted backups
 * already protect.
 */
interface SyncRepository {
    fun observePendingCount(): Flow<Int>
    fun observeLastBackup(): Flow<BackupRecordEntity?>
    suspend fun pendingEvents(limit: Int = 100): List<SyncOutboxEntity>
}
