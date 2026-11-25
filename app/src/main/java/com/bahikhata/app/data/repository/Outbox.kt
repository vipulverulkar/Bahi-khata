package com.bahikhata.app.data.repository

import androidx.room.withTransaction
import com.bahikhata.app.core.database.BahiKhataDatabase
import com.bahikhata.app.data.local.entity.SyncOutboxEntity
import java.util.UUID

/**
 * Sync-outbox capture. Every local mutation that must eventually reach the
 * cloud enqueues one row *in the same database transaction* as the mutation
 * itself, so the outbox can never drift from local state. A future sync
 * worker (needs a backend API) will drain these rows oldest-first.
 */
object Outbox {
    const val ACCOUNT = "ACCOUNT"
    const val TRANSACTION = "TRANSACTION"
    const val INVOICE = "INVOICE"
    const val STOCK_ITEM = "STOCK_ITEM"
    const val BUSINESS = "BUSINESS"
    const val STAFF = "STAFF"

    const val CREATE = "CREATE"
    const val UPDATE = "UPDATE"
    const val ARCHIVE = "ARCHIVE"
    const val REVERSE = "REVERSE"
    const val ADJUST = "ADJUST"
    const val STATUS_CHANGE = "STATUS_CHANGE"

    suspend fun enqueue(
        db: BahiKhataDatabase,
        businessId: Long?,
        entityType: String,
        entityUuid: String,
        operation: String
    ) {
        db.syncDao().enqueue(
            SyncOutboxEntity(
                uuid = UUID.randomUUID().toString(),
                businessId = businessId,
                entityType = entityType,
                entityUuid = entityUuid,
                operation = operation
            )
        )
    }

    /** Runs [block] and the outbox write atomically. */
    suspend fun <T> atomic(db: BahiKhataDatabase, block: suspend () -> T): T =
        db.withTransaction { block() }
}
