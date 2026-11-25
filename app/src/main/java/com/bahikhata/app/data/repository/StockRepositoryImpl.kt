package com.bahikhata.app.data.repository

import androidx.room.withTransaction
import com.bahikhata.app.core.common.Result
import com.bahikhata.app.core.common.runCatchingResult
import com.bahikhata.app.core.database.BahiKhataDatabase
import com.bahikhata.app.data.local.entity.AuditLogEntity
import com.bahikhata.app.data.local.entity.StockMovementEntity
import com.bahikhata.app.data.mapper.toDomain
import com.bahikhata.app.data.mapper.toEntity
import com.bahikhata.app.domain.model.StockItem
import com.bahikhata.app.domain.model.StockMovement
import com.bahikhata.app.domain.repository.StockRepository
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class StockRepositoryImpl @Inject constructor(
    private val db: BahiKhataDatabase
) : StockRepository {

    override fun observeItems(businessId: Long): Flow<List<StockItem>> =
        db.stockDao().observeActiveByBusiness(businessId).map { list ->
            list.map { it.toDomain() }
        }

    override fun searchItems(businessId: Long, query: String): Flow<List<StockItem>> =
        db.stockDao().search(businessId, query).map { list ->
            list.map { it.toDomain() }
        }

    override suspend fun getItem(itemId: Long): StockItem? =
        db.stockDao().getItem(itemId)?.toDomain()

    override suspend fun saveItem(item: StockItem): Result<Long> = runCatchingResult {
        require(item.name.isNotBlank()) { "Item name cannot be empty" }
        require(item.quantityMilli >= 0) { "Quantity cannot be negative" }
        require(item.reorderLevelMilli >= 0) { "Reorder level cannot be negative" }
        db.businessDao().getById(item.businessId)
            ?: throw IllegalArgumentException("Business not found")
        if (item.id == 0L) {
            db.withTransaction {
                val entity = item.toEntity().copy(
                    uuid = item.uuid.ifEmpty { UUID.randomUUID().toString() }
                )
                val id = db.stockDao().insertItem(entity)
                // Opening stock is recorded as the first movement so the
                // history always reconciles with the quantity.
                if (item.quantityMilli > 0) {
                    val now = System.currentTimeMillis()
                    db.stockDao().insertMovement(
                        StockMovementEntity(
                            itemId = id,
                            deltaMilli = item.quantityMilli,
                            resultingMilli = item.quantityMilli,
                            reason = "opening stock",
                            createdAt = now
                        )
                    )
                    db.auditLogDao().insert(
                        AuditLogEntity(
                            businessId = item.businessId,
                            action = "STOCK_ADJUST",
                            previousValue = "quantityMilli=0",
                            newValue = "quantityMilli=${item.quantityMilli}",
                            reason = "opening stock"
                        )
                    )
                }
                Outbox.enqueue(
                    db, item.businessId, Outbox.STOCK_ITEM, entity.uuid, Outbox.CREATE
                )
                id
            }
        } else {
            val existing = db.stockDao().getItem(item.id)
                ?: throw IllegalArgumentException("Item not found")
            require(existing.businessId == item.businessId) {
                "Item cannot be moved to another business"
            }
            // Quantity changes only through adjustStock, never direct edit.
            db.withTransaction {
                db.stockDao().updateItem(
                    item.toEntity().copy(
                        uuid = existing.uuid,
                        quantityMilli = existing.quantityMilli,
                        createdAt = existing.createdAt
                    )
                )
                Outbox.enqueue(
                    db, item.businessId, Outbox.STOCK_ITEM, existing.uuid, Outbox.UPDATE
                )
            }
            item.id
        }
    }

    override suspend fun archiveItem(itemId: Long): Result<Unit> = runCatchingResult {
        val existing = db.stockDao().getItem(itemId)
            ?: throw IllegalArgumentException("Item not found")
        db.withTransaction {
            db.stockDao().archive(itemId)
            Outbox.enqueue(
                db, existing.businessId, Outbox.STOCK_ITEM, existing.uuid, Outbox.ARCHIVE
            )
        }
    }

    override suspend fun adjustStock(
        itemId: Long,
        deltaMilli: Long,
        reason: String?
    ): Result<Unit> = runCatchingResult {
        require(deltaMilli != 0L) { "Adjustment quantity cannot be zero" }
        val existing = db.stockDao().getItem(itemId)
            ?: throw IllegalArgumentException("Item not found")
        require(existing.isActive) { "Archived items cannot be adjusted" }
        val updated = try {
            Math.addExact(existing.quantityMilli, deltaMilli)
        } catch (e: ArithmeticException) {
            throw IllegalArgumentException("Quantity overflow", e)
        }
        require(updated >= 0) {
            "Not enough stock (have ${formatQty(existing.quantityMilli, existing.unit)})"
        }
        val now = System.currentTimeMillis()
        db.withTransaction {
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
                    previousValue = "quantityMilli=${existing.quantityMilli}",
                    newValue = "quantityMilli=$updated",
                    reason = reason?.takeIf { it.isNotBlank() }
                )
            )
            Outbox.enqueue(
                db, existing.businessId, Outbox.STOCK_ITEM, existing.uuid, Outbox.ADJUST
            )
        }
    }

    override suspend fun movements(itemId: Long): List<StockMovement> =
        db.stockDao().movements(itemId).map { it.toDomain() }

    override suspend fun lowStock(businessId: Long): List<StockItem> =
        db.stockDao().lowStock(businessId).map { it.toDomain() }

    private fun formatQty(milli: Long, unit: String): String {
        val whole = milli / 1000
        val frac = (milli % 1000).toString().padStart(3, '0').trimEnd('0')
        return if (frac.isEmpty()) "$whole $unit" else "$whole.$frac $unit"
    }
}
