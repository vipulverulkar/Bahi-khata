package com.bahikhata.app.data.mapper

import com.bahikhata.app.core.util.Money
import com.bahikhata.app.data.local.entity.AccountEntity
import com.bahikhata.app.data.local.entity.AttachmentEntity
import com.bahikhata.app.data.local.entity.BusinessEntity
import com.bahikhata.app.data.local.entity.InvoiceItemEntity
import com.bahikhata.app.data.local.entity.StockItemEntity
import com.bahikhata.app.data.local.entity.StockMovementEntity
import com.bahikhata.app.data.local.entity.TransactionEntity
import com.bahikhata.app.domain.model.Account
import com.bahikhata.app.domain.model.InvoiceItem
import com.bahikhata.app.domain.model.StockItem
import com.bahikhata.app.domain.model.StockMovement
import com.bahikhata.app.domain.model.Attachment
import com.bahikhata.app.domain.model.Business
import com.bahikhata.app.domain.model.BusinessMode
import com.bahikhata.app.domain.model.LedgerTransaction
import com.bahikhata.app.domain.model.PaymentMode
import com.bahikhata.app.domain.model.RelationshipType
import com.bahikhata.app.domain.model.TransactionType
import java.util.UUID

fun BusinessEntity.toDomain() = Business(
    id = id,
    uuid = uuid,
    userId = userId,
    name = name,
    mode = BusinessMode.fromName(mode),
    address = address,
    gstin = gstin,
    logoPath = logoPath,
    currencyCode = currencyCode,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun Business.toEntity() = BusinessEntity(
    id = id,
    uuid = uuid.ifEmpty { UUID.randomUUID().toString() },
    userId = userId,
    name = name,
    mode = mode.name,
    address = address,
    gstin = gstin,
    logoPath = logoPath,
    currencyCode = currencyCode,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun AccountEntity.toDomain() = Account(
    id = id,
    uuid = uuid,
    businessId = businessId,
    name = name,
    relationshipType = RelationshipType.fromName(relationshipType),
    phone = phone,
    email = email,
    address = address,
    openingBalance = Money(openingBalanceMinor),
    notes = notes,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt,
    dueDate = dueDate
)

fun Account.toEntity() = AccountEntity(
    id = id,
    uuid = uuid.ifEmpty { UUID.randomUUID().toString() },
    businessId = businessId,
    name = name,
    relationshipType = relationshipType.name,
    phone = phone,
    email = email,
    address = address,
    openingBalanceMinor = openingBalance.paise,
    notes = notes,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt,
    dueDate = dueDate
)

fun TransactionEntity.toDomain() = LedgerTransaction(
    id = id,
    uuid = uuid,
    businessId = businessId,
    accountId = accountId,
    type = TransactionType.fromName(transactionType),
    amount = Money(amountMinor),
    paymentMode = PaymentMode.fromName(paymentMode),
    transactionDate = transactionDate,
    referenceNumber = referenceNumber,
    description = description,
    notes = notes,
    createdAt = createdAt,
    updatedAt = updatedAt,
    version = version,
    isReversed = isReversed,
    idempotencyKey = idempotencyKey,
    reversesTransactionId = reversesTransactionId,
    createdByStaffId = createdByStaffId,
    createdBy = createdBy
)

fun InvoiceItemEntity.toDomain() = InvoiceItem(
    id = id,
    description = description,
    hsnCode = hsnCode,
    quantityMilli = quantityMilli,
    rateMinor = rateMinor,
    gstRateBps = gstRateBps,
    stockItemId = stockItemId
)

fun StockItem.toEntity() =
    StockItemEntity(
        id = id,
        uuid = uuid.ifEmpty { java.util.UUID.randomUUID().toString() },
        businessId = businessId,
        name = name,
        sku = sku,
        unit = unit,
        quantityMilli = quantityMilli,
        reorderLevelMilli = reorderLevelMilli,
        saleRateMinor = saleRateMinor,
        notes = notes,
        isActive = isActive
    )

fun StockItemEntity.toDomain() =
    StockItem(
        id = id,
        uuid = uuid,
        businessId = businessId,
        name = name,
        sku = sku,
        unit = unit,
        quantityMilli = quantityMilli,
        reorderLevelMilli = reorderLevelMilli,
        saleRateMinor = saleRateMinor,
        notes = notes,
        isActive = isActive
    )

fun StockMovementEntity.toDomain() =
    StockMovement(
        id = id,
        itemId = itemId,
        deltaMilli = deltaMilli,
        resultingMilli = resultingMilli,
        reason = reason,
        createdAt = createdAt
    )

fun InvoiceItem.toEntity(invoiceId: Long) =
    InvoiceItemEntity(
        id = 0,
        invoiceId = invoiceId,
        description = description,
        hsnCode = hsnCode,
        quantityMilli = quantityMilli,
        rateMinor = rateMinor,
        gstRateBps = gstRateBps,
        lineTotalMinor = 0L,
        stockItemId = stockItemId
    )

fun AttachmentEntity.toDomain() = Attachment(
    id = id,
    uuid = uuid,
    transactionId = transactionId,
    filePath = filePath,
    mimeType = mimeType
)

fun LedgerTransaction.toEntity() = TransactionEntity(
    id = id,
    uuid = uuid.ifEmpty { UUID.randomUUID().toString() },
    businessId = businessId,
    accountId = accountId,
    transactionType = type.name,
    amountMinor = amount.paise,
    paymentMode = paymentMode.name,
    transactionDate = transactionDate,
    referenceNumber = referenceNumber,
    description = description,
    notes = notes,
    createdAt = createdAt,
    updatedAt = updatedAt,
    version = version,
    isReversed = isReversed,
    idempotencyKey = idempotencyKey,
    reversesTransactionId = reversesTransactionId,
    createdByStaffId = createdByStaffId,
    createdBy = createdBy
)
