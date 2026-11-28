package com.bahikhata.app.data.repository

import androidx.room.withTransaction
import com.bahikhata.app.core.common.Result
import com.bahikhata.app.core.common.runCatchingResult
import com.bahikhata.app.core.database.BahiKhataDatabase
import com.bahikhata.app.data.local.entity.AuditLogEntity
import com.bahikhata.app.data.local.entity.StockMovementEntity
import com.bahikhata.app.data.mapper.toDomain
import com.bahikhata.app.data.mapper.toEntity
import com.bahikhata.app.domain.model.ActorSource
import com.bahikhata.app.domain.model.Permission
import com.bahikhata.app.domain.model.label
import com.bahikhata.app.domain.model.require
import com.bahikhata.app.domain.model.requireBusiness
import com.bahikhata.app.domain.model.StockItem
import com.bahikhata.app.domain.model.StockMovement
import com.bahikhata.app.domain.repository.StockRepository
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class StockRepositoryImpl @Inject constructor(
    private val db: BahiKhataDatabase,
    private val actor: ActorSource = ActorSource.OWNER
) : StockRepository {

    override fun observeItems(businessId: Long): Flow<List<StockItem>> =
        db.stockDao().observeActiveByBusiness(businessId).map { list ->
            list.map { it.toDomain() }
        }

    override fun searchItems(businessId: Long, query: String): Flow<List<StockItem>> =
        db.stockDao().search(businessId, escapeLike(query)).map { list ->
            list.map { it.toDomain() }
        }

    override suspend fun getItem(itemId: Long): StockItem? =
        db.stockDao().getItem(itemId)?.toDomain()

    override suspend fun saveItem(item: StockItem): Result<Long> = runCatchingResult {
        actor.require(Permission.MANAGE_STOCK_MASTER)
        actor.requireBusiness(item.businessId)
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
                            reason = "opening stock",
                            actor = actor.label()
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
        actor.require(Permission.MANAGE_STOCK_MASTER)
        val existing = db.stockDao().getItem(itemId)
            ?: throw IllegalArgumentException("Item not found")
        actor.requireBusiness(existing.businessId)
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
        actor.require(Permission.ADJUST_STOCK)
        val existing = db.stockDao().getItem(itemId)
            ?: throw IllegalArgumentException("Item not found")
        actor.requireBusiness(existing.businessId)
        db.withTransaction { StockWrites.adjust(db, actor, itemId, deltaMilli, reason) }
    }

    override suspend fun movements(itemId: Long): List<StockMovement> =
        db.stockDao().movements(itemId).map { it.toDomain() }

    override suspend fun lowStock(businessId: Long): List<StockItem> =
        db.stockDao().lowStock(businessId).map { it.toDomain() }
}
