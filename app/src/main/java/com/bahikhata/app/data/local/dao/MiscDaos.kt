package com.bahikhata.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.bahikhata.app.data.local.entity.AppSettingsEntity
import com.bahikhata.app.data.local.entity.AuditLogEntity
import com.bahikhata.app.data.local.entity.BackupRecordEntity
import com.bahikhata.app.data.local.entity.BusinessEntity
import com.bahikhata.app.data.local.entity.BusinessSettingsEntity
import com.bahikhata.app.data.local.entity.DeviceSessionEntity
import com.bahikhata.app.data.local.entity.SyncMetadataEntity
import com.bahikhata.app.data.local.entity.SyncOutboxEntity
import com.bahikhata.app.data.local.entity.UserEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(user: UserEntity): Long

    @Query("SELECT * FROM users ORDER BY id ASC LIMIT 1")
    suspend fun firstUser(): UserEntity?
}

@Dao
interface BusinessDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(business: BusinessEntity): Long

    @Update
    suspend fun update(business: BusinessEntity)

    @Query("SELECT * FROM businesses WHERE isActive = 1 ORDER BY name COLLATE NOCASE ASC")
    fun observeActive(): Flow<List<BusinessEntity>>

    @Query("SELECT * FROM businesses WHERE isActive = 1 ORDER BY name COLLATE NOCASE ASC")
    suspend fun listActive(): List<BusinessEntity>

    @Query("SELECT * FROM businesses ORDER BY id ASC")
    suspend fun listAll(): List<BusinessEntity>

    @Query("SELECT * FROM businesses WHERE uuid = :uuid")
    suspend fun getByUuid(uuid: String): BusinessEntity?

    @Query("SELECT * FROM businesses WHERE id = :id")
    suspend fun getById(id: Long): BusinessEntity?

    @Query("SELECT * FROM businesses WHERE id = :id")
    fun observeById(id: Long): Flow<BusinessEntity?>

    @Query("UPDATE businesses SET isActive = 0, updatedAt = :now WHERE id = :id")
    suspend fun archive(id: Long, now: Long = System.currentTimeMillis())
}

@Dao
interface AuditLogDao {
    @Insert
    suspend fun insert(entry: AuditLogEntity): Long

    @Query("SELECT * FROM audit_log WHERE businessId = :businessId ORDER BY id ASC")
    suspend fun allByBusiness(businessId: Long): List<AuditLogEntity>

    @Query("SELECT * FROM audit_log WHERE businessId = :businessId ORDER BY createdAt DESC LIMIT 200")
    suspend fun recentByBusiness(businessId: Long): List<AuditLogEntity>

    /** Newest first, with the account name; [allActions] ignores [actions]. */
    @Query(
        "SELECT l.*, a.name AS accountName FROM audit_log l " +
            "LEFT JOIN accounts a ON a.id = l.accountId " +
            "WHERE l.businessId = :businessId AND (:allActions = 1 OR l.action IN (:actions)) " +
            "ORDER BY l.createdAt DESC, l.id DESC LIMIT :limit"
    )
    fun observePage(
        businessId: Long,
        allActions: Boolean,
        actions: List<String>,
        limit: Int
    ): Flow<List<AuditRow>>
}

data class AuditRow(
    @androidx.room.Embedded val log: AuditLogEntity,
    val accountName: String?
)

@Dao
interface SettingsDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putAppSetting(setting: AppSettingsEntity)

    @Query("SELECT value FROM app_settings WHERE `key` = :key")
    suspend fun getAppSetting(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putBusinessSettings(settings: BusinessSettingsEntity)

    @Query("SELECT * FROM business_settings WHERE businessId = :businessId")
    suspend fun getBusinessSettings(businessId: Long): BusinessSettingsEntity?
}

@Dao
interface BackupDao {
    @Insert
    suspend fun insert(record: BackupRecordEntity): Long

    @Query("SELECT COUNT(*) FROM backup_records WHERE checksumSha256 = :checksum")
    suspend fun countByChecksum(checksum: String): Int

    @Query("SELECT * FROM backup_records ORDER BY createdAt DESC")
    suspend fun history(): List<BackupRecordEntity>
}

@Dao
interface SyncDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(metadata: SyncMetadataEntity)

    @Query("SELECT * FROM sync_metadata WHERE scope = :scope")
    suspend fun get(scope: String): SyncMetadataEntity?

    @Insert
    suspend fun enqueue(event: SyncOutboxEntity): Long

    @Query("SELECT COUNT(*) FROM sync_outbox")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT * FROM sync_outbox ORDER BY createdAt ASC, id ASC LIMIT :limit")
    suspend fun pending(limit: Int = 100): List<SyncOutboxEntity>

    @Query("DELETE FROM sync_outbox WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("SELECT COUNT(*) FROM sync_outbox WHERE businessId = :businessId")
    suspend fun countByBusiness(businessId: Long): Int
}

@Dao
interface SessionDao {
    @Insert
    suspend fun insert(session: DeviceSessionEntity): Long
}
