package com.bahikhata.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "business_settings")
data class BusinessSettingsEntity(
    @PrimaryKey val businessId: Long,
    val language: String = "en",
    val theme: String = "SYSTEM",
    val currencyCode: String = "INR",
    val dateFormat: String = "dd MMM yyyy",
    val financialYearStartMonth: Int = 4,
    val defaultPaymentMode: String = "CASH",
    val defaultUpiId: String? = null,
    val merchantName: String? = null,
    val notificationsEnabled: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val key: String,
    val value: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "audit_log")
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val businessId: Long,
    val accountId: Long? = null,
    val transactionId: Long? = null,
    val action: String,
    val previousValue: String? = null,
    val newValue: String? = null,
    val reason: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    /** Who did it ([com.bahikhata.app.domain.model.ActorLabel]); null on old rows. */
    val actor: String? = null
)

@Entity(tableName = "backup_records")
data class BackupRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val checksumSha256: String,
    val recordCount: Int,
    val status: String = "COMPLETED",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "sync_metadata")
data class SyncMetadataEntity(
    @PrimaryKey val scope: String,
    val lastSyncAt: Long? = null,
    val serverVersion: Long = 0,
    val status: String = "IDLE"
)

/**
 * Outbox of local mutations awaiting upload once a cloud backend is
 * configured. Rows reference entities by stable UUID so the future sync
 * worker can hydrate full payloads at drain time. Nothing here requires
 * network access.
 */
@Entity(
    tableName = "sync_outbox",
    indices = [Index("businessId"), Index("createdAt")]
)
data class SyncOutboxEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String,
    val businessId: Long? = null,
    val entityType: String,
    val entityUuid: String,
    val operation: String,
    val createdAt: Long = System.currentTimeMillis(),
    val attemptCount: Int = 0
)

@Entity(tableName = "device_sessions")
data class DeviceSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deviceLabel: String,
    val createdAt: Long = System.currentTimeMillis(),
    val lastActiveAt: Long = System.currentTimeMillis()
)
