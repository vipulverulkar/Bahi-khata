package com.bahikhata.app.data.repository

import com.bahikhata.app.core.database.BahiKhataDatabase
import com.bahikhata.app.data.local.entity.BackupRecordEntity
import com.bahikhata.app.data.local.entity.SyncOutboxEntity
import com.bahikhata.app.domain.repository.SyncRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SyncRepositoryImpl @Inject constructor(
    private val db: BahiKhataDatabase
) : SyncRepository {

    override fun observePendingCount(): Flow<Int> =
        db.syncDao().observePendingCount()

    override fun observeLastBackup(): Flow<BackupRecordEntity?> =
        kotlinx.coroutines.flow.flow {
            emit(db.backupDao().history().firstOrNull())
        }

    override suspend fun pendingEvents(limit: Int): List<SyncOutboxEntity> =
        db.syncDao().pending(limit)
}
