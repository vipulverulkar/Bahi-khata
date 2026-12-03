package com.bahikhata.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "invoices",
    foreignKeys = [
        ForeignKey(
            entity = BusinessEntity::class,
            parentColumns = ["id"],
            childColumns = ["businessId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index("businessId"),
        Index("businessId", "financialYear", "sequence"),
        Index("businessId", "issueDate"),
        Index("accountId"),
        Index("uuid", unique = true)
    ]
)
data class InvoiceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String,
    val businessId: Long,
    val accountId: Long? = null,
    val invoiceNumber: String,
    val financialYear: String,
    val sequence: Int,
    val issueDate: Long,
    val dueDate: Long? = null,
    val placeOfSupply: String? = null,
    val isInterState: Boolean = false,
    val subtotalMinor: Long = 0L,
    val taxMinor: Long = 0L,
    val grandTotalMinor: Long = 0L,
    val roundOffMinor: Long = 0L,
    val notes: String? = null,
    val status: String = "ISSUED",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    /** INVOICE or CREDIT_NOTE. */
    @ColumnInfo(defaultValue = "INVOICE") val kind: String = "INVOICE",
    /** For a credit note: the invoice it credits. */
    val originalInvoiceId: Long? = null
)

@Entity(
    tableName = "invoice_items",
    foreignKeys = [
        ForeignKey(
            entity = InvoiceEntity::class,
            parentColumns = ["id"],
            childColumns = ["invoiceId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("invoiceId")]
)
data class InvoiceItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val invoiceId: Long,
    val description: String,
    val hsnCode: String? = null,
    val quantityMilli: Long,
    val rateMinor: Long,
    val gstRateBps: Int,
    val lineTotalMinor: Long,
    /** Stock item this line sells (or returns); null for free-text lines. */
    val stockItemId: Long? = null
)
