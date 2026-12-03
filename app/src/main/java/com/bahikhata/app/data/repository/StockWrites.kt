package com.bahikhata.app.data.repository

import com.bahikhata.app.core.database.BahiKhataDatabase
import com.bahikhata.app.data.local.entity.AuditLogEntity
import com.bahikhata.app.data.local.entity.StockMovementEntity
import com.bahikhata.app.domain.model.ActorSource
import com.bahikhata.app.domain.model.label

/** Stock quantity changes shared by stock and invoice code. Call inside a DB transaction. */
internal object StockWrites {

    /**
     * Applies [deltaMilli] to an item with a movement, audit and outbox row.
     * Refuses to go below zero, naming the item and what is left.
     */
    suspend fun adjust(
        db: BahiKhataDatabase,
        actor: ActorSource,
        itemId: Long,
        deltaMilli: Long,
        reason: String?,
        /** Invoice-driven moves still apply to an item archived since the sale. */
        allowArchived: Boolean = false
    ) {
        require(deltaMilli != 0L) { "Adjustment quantity cannot be zero" }
        val existing = db.stockDao().getItem(itemId)
            ?: throw IllegalArgumentException("Item not found")
        require(existing.isActive || allowArchived) { "Archived items cannot be adjusted" }
        val updated = try {
            Math.addExact(existing.quantityMilli, deltaMilli)
        } catch (e: ArithmeticException) {
            throw IllegalArgumentException("Quantity overflow", e)
        }
        require(updated >= 0) {
            "Not enough stock of ${existing.name} (have ${formatQty(existing.quantityMilli, existing.unit)})"
        }
        val now = System.currentTimeMillis()
        db.stockDao().updateItem(existing.copy(quantityMilli = updated, updatedAt = now))
        db.stockDao().insertMovement(
            StockMovementEntity(
                itemId = itemId,
                deltaMilli = deltaMilli,
                resultingMilli = updated,
                reason = reason?.takeIf { it.isNotBlank() },
                createdAt = now
            )
        )
        db.auditLogDao().insert(
            AuditLogEntity(
                businessId = existing.businessId,
                action = "STOCK_ADJUST",
                previousValue = "item=${existing.name};quantityMilli=${existing.quantityMilli}",
                newValue = "quantityMilli=$updated",
                reason = reason?.takeIf { it.isNotBlank() },
                actor = actor.label()
            )
        )
        Outbox.enqueue(
            db, existing.businessId, Outbox.STOCK_ITEM, existing.uuid, Outbox.ADJUST
        )
    }

    fun formatQty(milli: Long, unit: String): String {
        val whole = milli / 1000
        val frac = (Math.abs(milli) % 1000).toString().padStart(3, '0').trimEnd('0')
        return if (frac.isEmpty()) "$whole $unit" else "$whole.$frac $unit"
    }
}
