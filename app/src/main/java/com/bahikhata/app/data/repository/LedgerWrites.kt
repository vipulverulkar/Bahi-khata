package com.bahikhata.app.data.repository

import com.bahikhata.app.core.database.BahiKhataDatabase
import com.bahikhata.app.data.local.entity.AuditLogEntity
import com.bahikhata.app.data.local.entity.TransactionEntity
import com.bahikhata.app.domain.model.TransactionType
import java.util.UUID

/**
 * Low-level ledger writes shared by repositories. Callers must already be
 * inside a database transaction.
 */
internal object LedgerWrites {

    /**
     * Writes a linked REVERSAL row and marks the original reversed.
     * AccountingEngine negates the original's exact effect via
     * reversesTransactionId, which is correct for every relationship type.
     */
    suspend fun reverse(
        db: BahiKhataDatabase,
        original: TransactionEntity,
        reason: String?
    ): Long {
        require(!original.isReversed) { "Transaction is already reversed" }
        require(original.transactionType != TransactionType.OPENING_BALANCE.name) {
            "Opening balance cannot be reversed; edit the account instead"
        }
        require(original.transactionType != TransactionType.REVERSAL.name) {
            "A reversal entry cannot itself be reversed"
        }
        val now = System.currentTimeMillis()
        db.transactionDao().markReversed(original.id)
        val reversal = original.copy(
            id = 0,
            uuid = UUID.randomUUID().toString(),
            transactionType = TransactionType.REVERSAL.name,
            description = "Reversal of #${original.id}",
            notes = reason?.takeIf { it.isNotBlank() },
            createdAt = now,
            updatedAt = now,
            version = 1,
            isReversed = false,
            idempotencyKey = "reversal:${original.uuid}",
            reversesTransactionId = original.id
        )
        val reversalId = db.transactionDao().insert(reversal)
        db.auditLogDao().insert(
            AuditLogEntity(
                businessId = original.businessId,
                accountId = original.accountId,
                transactionId = original.id,
                action = "REVERSAL",
                previousValue = "isReversed=false",
                newValue = "isReversed=true,reversalId=$reversalId",
                reason = reason?.takeIf { it.isNotBlank() }
            )
        )
        Outbox.enqueue(
            db, original.businessId, Outbox.TRANSACTION, reversal.uuid, Outbox.REVERSE
        )
        return reversalId
    }

    /** Inserts a new entry with audit + outbox rows; returns its id. */
    suspend fun insert(db: BahiKhataDatabase, entity: TransactionEntity): Long {
        val id = db.transactionDao().insert(entity)
        db.auditLogDao().insert(
            AuditLogEntity(
                businessId = entity.businessId,
                accountId = entity.accountId,
                transactionId = id,
                action = "CREATE_${entity.transactionType}",
                newValue = "amountMinor=${entity.amountMinor}"
            )
        )
        Outbox.enqueue(db, entity.businessId, Outbox.TRANSACTION, entity.uuid, Outbox.CREATE)
        return id
    }
}
