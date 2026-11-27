package com.bahikhata.app.data.repository

import com.bahikhata.app.data.local.entity.TransactionEntity
import com.bahikhata.app.domain.model.InvoiceLink
import com.bahikhata.app.domain.model.PaymentMode
import com.bahikhata.app.domain.model.TransactionType

import androidx.room.withTransaction
import com.bahikhata.app.core.common.Result
import com.bahikhata.app.core.common.runCatchingResult
import com.bahikhata.app.core.database.BahiKhataDatabase
import com.bahikhata.app.data.local.entity.InvoiceEntity
import com.bahikhata.app.data.mapper.toDomain
import com.bahikhata.app.data.mapper.toEntity
import com.bahikhata.app.domain.accounting.GstEngine
import com.bahikhata.app.domain.model.Invoice
import com.bahikhata.app.domain.model.InvoiceItem
import com.bahikhata.app.domain.model.InvoiceStatus
import com.bahikhata.app.domain.model.InvoiceSummary
import com.bahikhata.app.domain.repository.InvoiceRepository
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class InvoiceRepositoryImpl @Inject constructor(
    private val db: BahiKhataDatabase
) : InvoiceRepository {

    override fun observeInvoices(businessId: Long): Flow<List<InvoiceSummary>> =
        db.invoiceDao().observeSummaries(businessId).map { rows ->
            rows.map { row ->
                InvoiceSummary(
                    id = row.id,
                    invoiceNumber = row.invoiceNumber,
                    accountName = row.accountName,
                    grandTotalMinor = row.grandTotalMinor,
                    status = InvoiceStatus.fromName(row.status),
                    issueDate = row.issueDate
                )
            }
        }

    override suspend fun getInvoice(invoiceId: Long): Invoice? {
        val withItems = db.invoiceDao().getInvoiceWithItems(invoiceId) ?: return null
        val entity = withItems.invoice
        // Stored row totals stay authoritative; the tax split is re-derived
        // from the items for display.
        val display = GstEngine.totals(
            withItems.items.map { it.toDomain() }.map { item ->
                GstEngine.computeLine(item, entity.isInterState)
            }
        )
        val items = withItems.items.map { it.toDomain() }
        val accountName = entity.accountId?.let { db.accountDao().getById(it)?.name }
        return Invoice(
            id = entity.id,
            uuid = entity.uuid,
            businessId = entity.businessId,
            accountId = entity.accountId,
            accountName = accountName,
            invoiceNumber = entity.invoiceNumber,
            financialYear = entity.financialYear,
            issueDate = entity.issueDate,
            dueDate = entity.dueDate,
            placeOfSupply = entity.placeOfSupply,
            isInterState = entity.isInterState,
            notes = entity.notes,
            status = InvoiceStatus.fromName(entity.status),
            items = items,
            totals = display.copy(
                subtotalMinor = entity.subtotalMinor,
                roundOffMinor = entity.roundOffMinor,
                grandTotalMinor = entity.grandTotalMinor
            )
        )
    }

    override suspend fun createInvoice(
        businessId: Long,
        accountId: Long?,
        issueDate: Long,
        dueDate: Long?,
        placeOfSupply: String?,
        isInterState: Boolean,
        notes: String?,
        items: List<InvoiceItem>
    ): Result<Long> = runCatchingResult {
        require(items.isNotEmpty()) { "Invoice needs at least one item" }
        require(items.all { it.description.isNotBlank() }) {
            "Every item needs a description"
        }
        db.businessDao().getById(businessId)
            ?: throw IllegalArgumentException("Business not found")
        if (accountId != null) {
            val account = db.accountDao().getById(accountId)
                ?: throw IllegalArgumentException("Account not found")
            require(account.businessId == businessId) {
                "Account does not belong to this business"
            }
        }
        val prefs = BusinessRepositoryImpl(db).getBusinessPrefs(businessId)
        val fy = GstEngine.financialYear(issueDate, prefs.fyStartMonth)
        val (lines, totals) = GstEngine.compute(items, isInterState)
        db.withTransaction {
            val sequence = db.invoiceDao().maxSequence(businessId, fy) + 1
            val invoiceUuid = java.util.UUID.randomUUID().toString()
            val id = db.invoiceDao().insertInvoice(
                InvoiceEntity(
                    uuid = invoiceUuid,
                    businessId = businessId,
                    accountId = accountId,
                    invoiceNumber = GstEngine.invoiceNumber(fy, sequence),
                    financialYear = fy,
                    sequence = sequence,
                    issueDate = issueDate,
                    dueDate = dueDate,
                    placeOfSupply = placeOfSupply?.takeIf { it.isNotBlank() },
                    isInterState = isInterState,
                    subtotalMinor = totals.subtotalMinor,
                    taxMinor = totals.taxMinor,
                    grandTotalMinor = totals.grandTotalMinor,
                    roundOffMinor = totals.roundOffMinor,
                    notes = notes?.takeIf { it.isNotBlank() },
                    status = InvoiceStatus.ISSUED.name
                )
            )
            db.invoiceDao().insertItems(
                items.mapIndexed { index, item ->
                    item.toEntity(id).copy(lineTotalMinor = lines[index].lineTotalMinor)
                }
            )
            Outbox.enqueue(
                db, businessId, Outbox.INVOICE, invoiceUuid, Outbox.CREATE
            )
            // Post the sale to the customer's khata so the invoice amount
            // shows up as owed. ADJUSTMENT raises a receivable (and lowers
            // a payable), and is not counted as cash in reports.
            if (accountId != null && totals.grandTotalMinor > 0) {
                LedgerWrites.insert(
                    db,
                    TransactionEntity(
                        uuid = java.util.UUID.randomUUID().toString(),
                        businessId = businessId,
                        accountId = accountId,
                        transactionType = TransactionType.ADJUSTMENT.name,
                        amountMinor = totals.grandTotalMinor,
                        paymentMode = PaymentMode.OTHER.name,
                        transactionDate = issueDate,
                        referenceNumber = GstEngine.invoiceNumber(fy, sequence),
                        description = "Invoice ${GstEngine.invoiceNumber(fy, sequence)}",
                        idempotencyKey = InvoiceLink.chargeKey(invoiceUuid)
                    )
                )
            }
            id
        }
    }

    override suspend fun setStatus(
        invoiceId: Long,
        status: InvoiceStatus,
        paymentMode: PaymentMode
    ): Result<Unit> =
        runCatchingResult {
            val existing = db.invoiceDao().getInvoiceWithItems(invoiceId)
                ?: throw IllegalArgumentException("Invoice not found")
            val invoice = existing.invoice
            val current = InvoiceStatus.fromName(invoice.status)
            val allowed = when (current) {
                InvoiceStatus.DRAFT -> setOf(InvoiceStatus.ISSUED, InvoiceStatus.CANCELLED)
                InvoiceStatus.ISSUED -> setOf(InvoiceStatus.PAID, InvoiceStatus.CANCELLED)
                InvoiceStatus.PAID -> setOf(InvoiceStatus.CANCELLED)
                InvoiceStatus.CANCELLED -> emptySet()
            }
            require(status in allowed) {
                "Invoice cannot move from $current to $status"
            }
            db.withTransaction {
                val charge = db.transactionDao()
                    .findByIdempotencyKey(InvoiceLink.chargeKey(invoice.uuid))
                when (status) {
                    InvoiceStatus.PAID -> {
                        // Only post a payment when the charge was posted;
                        // invoices from before ledger linking have none, and
                        // a lone payment would understate what is owed.
                        if (charge != null && !charge.isReversed) {
                            LedgerWrites.insert(
                                db,
                                TransactionEntity(
                                    uuid = java.util.UUID.randomUUID().toString(),
                                    businessId = invoice.businessId,
                                    accountId = charge.accountId,
                                    transactionType = TransactionType.RECEIVED.name,
                                    amountMinor = charge.amountMinor,
                                    paymentMode = paymentMode.name,
                                    transactionDate = System.currentTimeMillis(),
                                    referenceNumber = invoice.invoiceNumber,
                                    description = "Payment for ${invoice.invoiceNumber}",
                                    idempotencyKey = InvoiceLink.paymentKey(invoice.uuid)
                                )
                            )
                        }
                    }
                    InvoiceStatus.CANCELLED -> {
                        val payment = db.transactionDao()
                            .findByIdempotencyKey(InvoiceLink.paymentKey(invoice.uuid))
                        payment?.takeIf { !it.isReversed }?.let {
                            LedgerWrites.reverse(db, it, "Invoice ${invoice.invoiceNumber} cancelled")
                        }
                        charge?.takeIf { !it.isReversed }?.let {
                            LedgerWrites.reverse(db, it, "Invoice ${invoice.invoiceNumber} cancelled")
                        }
                    }
                    else -> Unit
                }
                db.invoiceDao().setStatus(invoiceId, status.name)
                Outbox.enqueue(
                    db, invoice.businessId, Outbox.INVOICE,
                    invoice.uuid, Outbox.STATUS_CHANGE
                )
            }
        }
}
