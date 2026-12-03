package com.bahikhata.app.data.repository

import com.bahikhata.app.core.database.BahiKhataDatabase
import com.bahikhata.app.data.local.entity.AuditLogEntity
import com.bahikhata.app.data.local.entity.TransactionEntity
import com.bahikhata.app.domain.model.ActorSource
import com.bahikhata.app.domain.model.TransactionType
import com.bahikhata.app.domain.model.label
import com.bahikhata.app.domain.model.staffId
import java.util.UUID

/**
 * Low-level ledger writes shared by repositories. Callers must already be
 * inside a database transaction (and have checked permissions).
 */
internal object LedgerWrites {

    /**
     * Writes a linked REVERSAL row and marks the original reversed.
     * AccountingEngine negates the original's exact effect via
     * reversesTransactionId, which is correct for every relationship type.
     */
    suspend fun reverse(
        db: BahiKhataDatabase,
        actor: ActorSource,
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
            reversesTransactionId = original.id,
            createdByStaffId = actor.staffId(),
            createdBy = actor.label()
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
                reason = reason?.takeIf { it.isNotBlank() },
                actor = actor.label()
            )
        )
        Outbox.enqueue(
            db, original.businessId, Outbox.TRANSACTION, reversal.uuid, Outbox.REVERSE
        )
        return reversalId
    }

    /** Inserts a new entry (stamped with its author) plus audit + outbox rows. */
    suspend fun insert(
        db: BahiKhataDatabase,
        actor: ActorSource,
        entity: TransactionEntity
    ): Long {
        val stamped = entity.copy(
            createdByStaffId = actor.staffId(),
            createdBy = actor.label()
        )
        val id = db.transactionDao().insert(stamped)
        db.auditLogDao().insert(
            AuditLogEntity(
                businessId = stamped.businessId,
                accountId = stamped.accountId,
                transactionId = id,
                action = "CREATE_${stamped.transactionType}",
                newValue = "amountMinor=${stamped.amountMinor}",
                actor = actor.label()
            )
        )
        Outbox.enqueue(db, stamped.businessId, Outbox.TRANSACTION, stamped.uuid, Outbox.CREATE)
        return id
    }

    /**
     * Changes the amount/date of an entry owned by an invoice (after the
     * invoice is edited), with an audit row. Never moves it to another account.
     */
    suspend fun editLinked(
        db: BahiKhataDatabase,
        actor: ActorSource,
        existing: TransactionEntity,
        amountMinor: Long,
        transactionDate: Long,
        reason: String
    ) {
        if (existing.amountMinor == amountMinor && existing.transactionDate == transactionDate) {
            return
        }
        db.transactionDao().update(
            existing.copy(
                amountMinor = amountMinor,
                transactionDate = transactionDate,
                version = existing.version + 1,
                updatedAt = System.currentTimeMillis()
            )
        )
        db.auditLogDao().insert(
            AuditLogEntity(
                businessId = existing.businessId,
                accountId = existing.accountId,
                transactionId = existing.id,
                action = "EDIT_TRANSACTION",
                previousValue = "amountMinor=${existing.amountMinor};date=${existing.transactionDate}",
                newValue = "amountMinor=$amountMinor;date=$transactionDate",
                reason = reason,
                actor = actor.label()
            )
        )
        Outbox.enqueue(db, existing.businessId, Outbox.TRANSACTION, existing.uuid, Outbox.UPDATE)
    }
}
