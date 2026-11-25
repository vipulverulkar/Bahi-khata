package com.bahikhata.app.domain.model

/** Stock item master data. Quantities in thousandths (2000 = 2.000 units). */
data class StockItem(
    val id: Long = 0,
    val uuid: String,
    val businessId: Long,
    val name: String,
    val sku: String? = null,
    val unit: String = "pcs",
    val quantityMilli: Long = 0L,
    val reorderLevelMilli: Long = 0L,
    val saleRateMinor: Long = 0L,
    val notes: String? = null,
    val isActive: Boolean = true
) {
    val isLowStock: Boolean get() = quantityMilli <= reorderLevelMilli
}

data class StockMovement(
    val id: Long = 0,
    val itemId: Long,
    /** Signed delta in thousandths: positive = stock in, negative = stock out. */
    val deltaMilli: Long,
    val resultingMilli: Long,
    val reason: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)
