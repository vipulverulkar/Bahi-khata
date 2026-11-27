package com.bahikhata.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.bahikhata.app.data.local.entity.AccountEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(account: AccountEntity): Long

    @Update
    suspend fun update(account: AccountEntity)

    @Query("SELECT * FROM accounts WHERE businessId = :businessId AND isActive = 1 ORDER BY name COLLATE NOCASE ASC")
    fun observeActiveByBusiness(businessId: Long): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE businessId = :businessId AND isActive = 1 ORDER BY name COLLATE NOCASE ASC")
    suspend fun listActiveByBusiness(businessId: Long): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun getById(id: Long): AccountEntity?

    @Query("SELECT * FROM accounts WHERE id = :id")
    fun observeById(id: Long): Flow<AccountEntity?>

    /** [query] must already be LIKE-escaped with '\\' (see escapeLike). */
    @Query("SELECT * FROM accounts WHERE businessId = :businessId AND isActive = 1 AND (name LIKE '%' || :query || '%' ESCAPE '\\' OR phone LIKE '%' || :query || '%' ESCAPE '\\') ORDER BY name COLLATE NOCASE ASC")
    fun search(businessId: Long, query: String): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE businessId = :businessId ORDER BY id ASC")
    suspend fun listAllByBusiness(businessId: Long): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE uuid = :uuid")
    suspend fun getByUuid(uuid: String): AccountEntity?

    @Query("SELECT COUNT(*) FROM accounts WHERE businessId = :businessId AND isActive = 1 AND relationshipType = :relationship")
    suspend fun countByRelationship(businessId: Long, relationship: String): Int

    @Query("SELECT COUNT(*) FROM transactions WHERE accountId = :accountId")
    suspend fun transactionCount(accountId: Long): Int

    @Query("UPDATE accounts SET isActive = 0, updatedAt = :now WHERE id = :id")
    suspend fun archive(id: Long, now: Long = System.currentTimeMillis())
}
