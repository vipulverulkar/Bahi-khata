package com.bahikhata.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.bahikhata.app.data.local.entity.StaffEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface StaffDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(staff: StaffEntity): Long

    @Update
    suspend fun update(staff: StaffEntity)

    @Query("SELECT * FROM staff WHERE id = :id")
    suspend fun getById(id: Long): StaffEntity?

    @Query("SELECT * FROM staff WHERE businessId = :businessId AND isActive = 1 ORDER BY name COLLATE NOCASE ASC")
    fun observeActiveByBusiness(businessId: Long): Flow<List<StaffEntity>>

    @Query("SELECT * FROM staff WHERE businessId = :businessId AND isActive = 1 ORDER BY name COLLATE NOCASE ASC")
    suspend fun listActiveByBusiness(businessId: Long): List<StaffEntity>

    @Query("SELECT * FROM staff WHERE businessId = :businessId ORDER BY id ASC")
    suspend fun listAllByBusiness(businessId: Long): List<StaffEntity>

    @Query("SELECT * FROM staff WHERE uuid = :uuid")
    suspend fun getByUuid(uuid: String): StaffEntity?

    @Query("UPDATE staff SET isActive = 0, updatedAt = :now WHERE id = :id")
    suspend fun archive(id: Long, now: Long = System.currentTimeMillis())
}
