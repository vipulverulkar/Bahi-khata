package com.bahikhata.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = BusinessEntity::class,
            parentColumns = ["id"],
            childColumns = ["businessId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index("accountId"),
        Index("businessId"),
        Index("businessId", "accountId", "transactionDate"),
        Index("uuid", unique = true),
        Index("idempotencyKey", unique = true)
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String,
    val businessId: Long,
    val accountId: Long,
    val transactionType: String,
    val amountMinor: Long,
    val paymentMode: String,
    val transactionDate: Long,
    val referenceNumber: String? = null,
    val description: String? = null,
    val notes: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val version: Int = 1,
    val isReversed: Boolean = false,
    val idempotencyKey: String? = null,
    val reversesTransactionId: Long? = null,
    /** Staff member who recorded the entry; null for the owner. */
    val createdByStaffId: Long? = null,
    /** Who recorded it: [com.bahikhata.app.domain.model.ActorLabel] value. Null on old rows. */
    val createdBy: String? = null
)

@Entity(
    tableName = "attachments",
    foreignKeys = [
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["transactionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("transactionId")]
)
data class AttachmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String,
    val transactionId: Long,
    val filePath: String,
    val mimeType: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "reminders",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("accountId")]
)
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val channel: String,
    val message: String,
    val amountMinor: Long,
    val status: String = "CREATED",
    val createdAt: Long = System.currentTimeMillis()
)
