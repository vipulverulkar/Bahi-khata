package com.bahikhata.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.bahikhata.app.data.local.entity.AuditLogEntity
import com.bahikhata.app.data.local.entity.TransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(transaction: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIdempotent(transaction: TransactionEntity): Long

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: Long): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE accountId = :accountId ORDER BY transactionDate ASC, createdAt ASC, id ASC")
    fun observeByAccount(accountId: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE accountId = :accountId ORDER BY transactionDate ASC, createdAt ASC, id ASC")
    suspend fun listByAccount(accountId: Long): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE businessId = :businessId ORDER BY transactionDate DESC, createdAt DESC, id DESC LIMIT :limit")
    fun observeRecentByBusiness(businessId: Long, limit: Int = 20): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE businessId = :businessId AND transactionDate BETWEEN :from AND :to ORDER BY transactionDate ASC, createdAt ASC, id ASC")
    suspend fun listByBusinessAndRange(businessId: Long, from: Long, to: Long): List<TransactionEntity>

    @Query("SELECT IFNULL(SUM(amountMinor), 0) FROM transactions WHERE accountId = :accountId AND transactionType = :type AND isReversed = 0")
    suspend fun sumByType(accountId: Long, type: String): Long

    @Query("SELECT IFNULL(SUM(amountMinor), 0) FROM transactions WHERE businessId = :businessId AND transactionType = :type AND isReversed = 0 AND transactionDate BETWEEN :from AND :to")
    suspend fun sumByBusinessTypeAndRange(businessId: Long, type: String, from: Long, to: Long): Long

    /** Every transaction of a business; Room re-emits on any transactions change. */
    @Query("SELECT * FROM transactions WHERE businessId = :businessId ORDER BY transactionDate ASC, createdAt ASC, id ASC")
    fun observeByBusiness(businessId: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE businessId = :businessId ORDER BY id ASC")
    suspend fun listAllByBusiness(businessId: Long): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE businessId = :businessId AND transactionDate BETWEEN :from AND :to ORDER BY transactionDate ASC, createdAt ASC, id ASC")
    fun observeByBusinessAndRange(businessId: Long, from: Long, to: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE uuid = :uuid")
    suspend fun getByUuid(uuid: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE idempotencyKey = :key")
    suspend fun findByIdempotencyKey(key: String): TransactionEntity?

    @Query("UPDATE transactions SET isReversed = 1, version = version + 1, updatedAt = :now WHERE id = :id")
    suspend fun markReversed(id: Long, now: Long = System.currentTimeMillis())

    @Query("UPDATE transactions SET reversesTransactionId = :originalId, version = version + 1 WHERE id = :id")
    suspend fun updateReversalRef(id: Long, originalId: Long)

    /**
     * Entries list: newest first, filtered, with the account name. [query]
     * must be LIKE-escaped; '' matches everything. [amountMinor] < 0 is ignored.
     */
    @Query(
        "SELECT t.*, a.name AS accountName FROM transactions t " +
            "JOIN accounts a ON a.id = t.accountId " +
            "WHERE t.businessId = :businessId " +
            "AND (:type IS NULL OR t.transactionType = :type) " +
            "AND (:mode IS NULL OR t.paymentMode = :mode) " +
            "AND t.transactionDate BETWEEN :from AND :to " +
            "AND (:query = '' " +
            "  OR a.name LIKE '%' || :query || '%' ESCAPE '\\' " +
            "  OR a.phone LIKE '%' || :query || '%' ESCAPE '\\' " +
            "  OR t.description LIKE '%' || :query || '%' ESCAPE '\\' " +
            "  OR t.referenceNumber LIKE '%' || :query || '%' ESCAPE '\\' " +
            "  OR t.notes LIKE '%' || :query || '%' ESCAPE '\\' " +
            "  OR t.amountMinor = :amountMinor) " +
            "ORDER BY t.transactionDate DESC, t.createdAt DESC, t.id DESC LIMIT :limit"
    )
    fun observeEntries(
        businessId: Long,
        query: String,
        amountMinor: Long,
        type: String?,
        mode: String?,
        from: Long,
        to: Long,
        limit: Int
    ): Flow<List<EntryRow>>
}

data class EntryRow(
    @androidx.room.Embedded val tx: TransactionEntity,
    val accountName: String
)
