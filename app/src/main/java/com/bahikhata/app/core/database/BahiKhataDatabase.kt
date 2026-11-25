package com.bahikhata.app.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.bahikhata.app.data.local.dao.AccountDao
import com.bahikhata.app.data.local.dao.AttachmentDao
import com.bahikhata.app.data.local.dao.AuditLogDao
import com.bahikhata.app.data.local.dao.BackupDao
import com.bahikhata.app.data.local.dao.BusinessDao
import com.bahikhata.app.data.local.dao.InvoiceDao
import com.bahikhata.app.data.local.dao.ReminderDao
import com.bahikhata.app.data.local.dao.StaffDao
import com.bahikhata.app.data.local.dao.StockDao
import com.bahikhata.app.data.local.dao.SessionDao
import com.bahikhata.app.data.local.dao.SettingsDao
import com.bahikhata.app.data.local.dao.SyncDao
import com.bahikhata.app.data.local.dao.TransactionDao
import com.bahikhata.app.data.local.dao.UserDao
import com.bahikhata.app.data.local.entity.AccountEntity
import com.bahikhata.app.data.local.entity.AppSettingsEntity
import com.bahikhata.app.data.local.entity.AttachmentEntity
import com.bahikhata.app.data.local.entity.AuditLogEntity
import com.bahikhata.app.data.local.entity.BackupRecordEntity
import com.bahikhata.app.data.local.entity.BusinessEntity
import com.bahikhata.app.data.local.entity.BusinessSettingsEntity
import com.bahikhata.app.data.local.entity.DeviceSessionEntity
import com.bahikhata.app.data.local.entity.InvoiceEntity
import com.bahikhata.app.data.local.entity.InvoiceItemEntity
import com.bahikhata.app.data.local.entity.ReminderEntity
import com.bahikhata.app.data.local.entity.StaffEntity
import com.bahikhata.app.data.local.entity.StockItemEntity
import com.bahikhata.app.data.local.entity.StockMovementEntity
import com.bahikhata.app.data.local.entity.SyncOutboxEntity
import com.bahikhata.app.data.local.entity.SyncMetadataEntity
import com.bahikhata.app.data.local.entity.TransactionEntity
import com.bahikhata.app.data.local.entity.UserEntity

@Database(
    entities = [
        UserEntity::class,
        BusinessEntity::class,
        AccountEntity::class,
        TransactionEntity::class,
        AttachmentEntity::class,
        ReminderEntity::class,
        BusinessSettingsEntity::class,
        AppSettingsEntity::class,
        AuditLogEntity::class,
        BackupRecordEntity::class,
        SyncMetadataEntity::class,
        DeviceSessionEntity::class,
        InvoiceEntity::class,
        InvoiceItemEntity::class,
        StockItemEntity::class,
        StockMovementEntity::class,
        StaffEntity::class,
        SyncOutboxEntity::class
    ],
    version = 5,
    exportSchema = true
)
abstract class BahiKhataDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun businessDao(): BusinessDao
    abstract fun accountDao(): AccountDao
    abstract fun transactionDao(): TransactionDao
    abstract fun attachmentDao(): AttachmentDao
    abstract fun reminderDao(): ReminderDao
    abstract fun auditLogDao(): AuditLogDao
    abstract fun settingsDao(): SettingsDao
    abstract fun backupDao(): BackupDao
    abstract fun syncDao(): SyncDao
    abstract fun sessionDao(): SessionDao
    abstract fun invoiceDao(): InvoiceDao
    abstract fun stockDao(): StockDao
    abstract fun staffDao(): StaffDao

    companion object {
        const val NAME = "bahi_khata.db"
    }
}
