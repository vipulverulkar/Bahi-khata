package com.bahikhata.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val mobile: String? = null,
    val email: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "businesses")
data class BusinessEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String,
    val userId: Long,
    val name: String,
    val mode: String,
    val address: String? = null,
    val gstin: String? = null,
    val logoPath: String? = null,
    val currencyCode: String = "INR",
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "accounts",
    foreignKeys = [
        ForeignKey(
            entity = BusinessEntity::class,
            parentColumns = ["id"],
            childColumns = ["businessId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index("businessId"),
        Index("businessId", "relationshipType"),
        Index("businessId", "name"),
        Index("uuid", unique = true)
    ]
)
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String,
    val businessId: Long,
    val name: String,
    val relationshipType: String,
    val phone: String? = null,
    val email: String? = null,
    val address: String? = null,
    val openingBalanceMinor: Long = 0L,
    val notes: String? = null,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    /** When the outstanding balance is due (start of day); null = no due date. */
    val dueDate: Long? = null
)
