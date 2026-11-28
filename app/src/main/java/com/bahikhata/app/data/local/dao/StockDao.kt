package com.bahikhata.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.bahikhata.app.data.local.entity.StockItemEntity
import com.bahikhata.app.data.local.entity.StockMovementEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface StockDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertItem(item: StockItemEntity): Long

    @Update
    suspend fun updateItem(item: StockItemEntity)

    @Query("SELECT * FROM stock_items WHERE id = :id")
    suspend fun getItem(id: Long): StockItemEntity?

    @Query("SELECT * FROM stock_items WHERE businessId = :businessId AND isActive = 1 ORDER BY name COLLATE NOCASE ASC")
    fun observeActiveByBusiness(businessId: Long): Flow<List<StockItemEntity>>

    @Query("SELECT * FROM stock_items WHERE businessId = :businessId AND isActive = 1 AND quantityMilli <= reorderLevelMilli ORDER BY name COLLATE NOCASE ASC")
    suspend fun lowStock(businessId: Long): List<StockItemEntity>

    @Query("SELECT * FROM stock_items WHERE businessId = :businessId AND isActive = 1 AND (name LIKE '%' || :query || '%' ESCAPE '\\' OR sku LIKE '%' || :query || '%' ESCAPE '\\') ORDER BY name COLLATE NOCASE ASC")
    fun search(businessId: Long, query: String): Flow<List<StockItemEntity>>

    @Query("UPDATE stock_items SET isActive = 0, updatedAt = :now WHERE id = :id")
    suspend fun archive(id: Long, now: Long = System.currentTimeMillis())

    @Query("SELECT * FROM stock_items WHERE businessId = :businessId ORDER BY id ASC")
    suspend fun listAllByBusiness(businessId: Long): List<StockItemEntity>

    @Query("SELECT * FROM stock_items WHERE uuid = :uuid")
    suspend fun getItemByUuid(uuid: String): StockItemEntity?

    @Query("SELECT * FROM stock_movements WHERE itemId = :itemId ORDER BY id ASC")
    suspend fun allMovements(itemId: Long): List<StockMovementEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMovement(movement: StockMovementEntity): Long

    @Query("SELECT * FROM stock_movements WHERE itemId = :itemId ORDER BY createdAt DESC, id DESC LIMIT :limit")
    suspend fun movements(itemId: Long, limit: Int = 100): List<StockMovementEntity>
}
