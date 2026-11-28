package com.bahikhata.app.data.local.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import com.bahikhata.app.data.local.entity.InvoiceEntity
import com.bahikhata.app.data.local.entity.InvoiceItemEntity
import kotlinx.coroutines.flow.Flow

data class InvoiceWithItems(
    @Embedded val invoice: InvoiceEntity,
    @Relation(parentColumn = "id", entityColumn = "invoiceId")
    val items: List<InvoiceItemEntity>
)

data class InvoiceSummaryRow(
    val id: Long,
    val invoiceNumber: String,
    val accountName: String?,
    val grandTotalMinor: Long,
    val status: String,
    val issueDate: Long,
    val kind: String
)

@Dao
interface InvoiceDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertInvoice(invoice: InvoiceEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertItems(items: List<InvoiceItemEntity>)

    @Transaction
    @Query("SELECT * FROM invoices WHERE id = :id")
    suspend fun getInvoiceWithItems(id: Long): InvoiceWithItems?

    @Query(
        "SELECT i.id AS id, i.invoiceNumber AS invoiceNumber, " +
            "a.name AS accountName, i.grandTotalMinor AS grandTotalMinor, " +
            "i.status AS status, i.issueDate AS issueDate, i.kind AS kind " +
            "FROM invoices i LEFT JOIN accounts a ON a.id = i.accountId " +
            "WHERE i.businessId = :businessId " +
            "ORDER BY i.issueDate DESC, i.id DESC"
    )
    fun observeSummaries(businessId: Long): Flow<List<InvoiceSummaryRow>>

    @Query(
        "SELECT IFNULL(MAX(sequence), 0) FROM invoices " +
            "WHERE businessId = :businessId AND financialYear = :financialYear " +
            "AND kind = :kind"
    )
    suspend fun maxSequence(
        businessId: Long,
        financialYear: String,
        kind: String = "INVOICE"
    ): Int

    @Transaction
    @Query("SELECT * FROM invoices WHERE businessId = :businessId ORDER BY id ASC")
    suspend fun listWithItemsByBusiness(businessId: Long): List<InvoiceWithItems>

    @Query("SELECT * FROM invoices WHERE uuid = :uuid")
    suspend fun getByUuid(uuid: String): InvoiceEntity?

    @androidx.room.Update
    suspend fun updateInvoice(invoice: InvoiceEntity)

    @Query("DELETE FROM invoice_items WHERE invoiceId = :invoiceId")
    suspend fun deleteItems(invoiceId: Long)

    /** Credit notes raised against an invoice. */
    @Transaction
    @Query("SELECT * FROM invoices WHERE originalInvoiceId = :invoiceId ORDER BY id ASC")
    suspend fun creditNotesOf(invoiceId: Long): List<InvoiceWithItems>

    @Transaction
    @Query(
        "SELECT * FROM invoices WHERE businessId = :businessId " +
            "AND issueDate BETWEEN :from AND :to ORDER BY issueDate ASC, id ASC"
    )
    fun observeWithItemsInRange(businessId: Long, from: Long, to: Long): Flow<List<InvoiceWithItems>>

    @Query("UPDATE invoices SET status = :status, updatedAt = :now WHERE id = :id")
    suspend fun setStatus(id: Long, status: String, now: Long = System.currentTimeMillis())
}
