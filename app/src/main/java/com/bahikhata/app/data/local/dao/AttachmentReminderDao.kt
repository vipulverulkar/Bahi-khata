package com.bahikhata.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.bahikhata.app.data.local.entity.AttachmentEntity
import kotlinx.coroutines.flow.Flow
import com.bahikhata.app.data.local.entity.ReminderEntity

@Dao
interface AttachmentDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(attachment: AttachmentEntity): Long

    @Query("SELECT * FROM attachments WHERE transactionId = :transactionId")
    suspend fun listByTransaction(transactionId: Long): List<AttachmentEntity>

    @Query("SELECT * FROM attachments WHERE transactionId = :transactionId")
    fun observeByTransaction(transactionId: Long): Flow<List<AttachmentEntity>>

    @Query("SELECT filePath FROM attachments")
    suspend fun allFilePaths(): List<String>

    @Query("SELECT * FROM attachments WHERE uuid = :uuid")
    suspend fun getByUuid(uuid: String): AttachmentEntity?

    @Query("SELECT * FROM attachments WHERE id = :id")
    suspend fun getById(id: Long): AttachmentEntity?

    @Delete
    suspend fun delete(attachment: AttachmentEntity)
}

@Dao
interface ReminderDao {
    @Insert
    suspend fun insert(reminder: ReminderEntity): Long

    @Query("SELECT * FROM reminders WHERE accountId = :accountId ORDER BY createdAt DESC")
    suspend fun listByAccount(accountId: Long): List<ReminderEntity>

    /** Last reminder time per account of a business. */
    @Query(
        "SELECT r.accountId AS accountId, MAX(r.createdAt) AS lastAt, COUNT(*) AS count " +
            "FROM reminders r JOIN accounts a ON a.id = r.accountId " +
            "WHERE a.businessId = :businessId GROUP BY r.accountId"
    )
    fun observeLastByBusiness(businessId: Long): Flow<List<LastReminderRow>>
}

data class LastReminderRow(val accountId: Long, val lastAt: Long, val count: Int)
