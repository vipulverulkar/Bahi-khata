package com.bahikhata.app.data.repository

import androidx.room.withTransaction
import com.bahikhata.app.core.common.Result
import com.bahikhata.app.core.common.runCatchingResult
import com.bahikhata.app.core.database.BahiKhataDatabase
import com.bahikhata.app.data.local.dao.InvoiceWithItems
import com.bahikhata.app.data.local.entity.AuditLogEntity
import com.bahikhata.app.data.local.entity.InvoiceEntity
import com.bahikhata.app.data.local.entity.TransactionEntity
import com.bahikhata.app.data.mapper.toDomain
import com.bahikhata.app.data.mapper.toEntity
import com.bahikhata.app.domain.accounting.GstEngine
import com.bahikhata.app.domain.model.ActorSource
import com.bahikhata.app.domain.model.Invoice
import com.bahikhata.app.domain.model.InvoiceItem
import com.bahikhata.app.domain.model.InvoiceKind
import com.bahikhata.app.domain.model.InvoiceLink
import com.bahikhata.app.domain.model.InvoiceStatus
import com.bahikhata.app.domain.model.InvoiceSummary
import com.bahikhata.app.domain.model.PaymentMode
import com.bahikhata.app.domain.model.Permission
import com.bahikhata.app.domain.model.TransactionType
import com.bahikhata.app.domain.model.label
import com.bahikhata.app.domain.model.require
import com.bahikhata.app.domain.model.requireBusiness
import com.bahikhata.app.domain.repository.InvoiceRepository
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class InvoiceRepositoryImpl @Inject constructor(
    private val db: BahiKhataDatabase,
    private val actor: ActorSource = ActorSource.OWNER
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
                    issueDate = row.issueDate,
                    kind = InvoiceKind.fromName(row.kind)
                )
            }
        }

    override suspend fun getInvoice(invoiceId: Long): Invoice? {
        val withItems = db.invoiceDao().getInvoiceWithItems(invoiceId) ?: return null
        val entity = withItems.invoice
        val accountName = entity.accountId?.let { db.accountDao().getById(it)?.name }
        val originalNumber = entity.originalInvoiceId?.let {
            db.invoiceDao().getInvoiceWithItems(it)?.invoice?.invoiceNumber
        }
        val credited = if (entity.kind == InvoiceKind.INVOICE.name ||
            entity.kind == InvoiceKind.KACHA_BILL.name
        ) activeCredited(entity.id) else 0L
        return withItems.toInvoice(accountName, originalNumber, credited)
    }

    override suspend fun creditNotes(invoiceId: Long): List<InvoiceSummary> =
        db.invoiceDao().creditNotesOf(invoiceId).map { w ->
            InvoiceSummary(
                id = w.invoice.id,
                invoiceNumber = w.invoice.invoiceNumber,
                accountName = null,
                grandTotalMinor = w.invoice.grandTotalMinor,
                status = InvoiceStatus.fromName(w.invoice.status),
                issueDate = w.invoice.issueDate,
                kind = InvoiceKind.CREDIT_NOTE
            )
        }

    override fun observeInRange(businessId: Long, from: Long, to: Long): Flow<List<Invoice>> =
        db.invoiceDao().observeWithItemsInRange(businessId, from, to).map { list ->
            list.map { it.toInvoice(null, null, 0L) }
        }

    override suspend fun createInvoice(
        businessId: Long,
        accountId: Long?,
        issueDate: Long,
        dueDate: Long?,
        placeOfSupply: String?,
        isInterState: Boolean,
        notes: String?,
        items: List<InvoiceItem>,
        kind: InvoiceKind
    ): Result<Long> = runCatchingResult {
        actor.require(Permission.CREATE_INVOICE)
        actor.requireBusiness(businessId)
        require(kind != InvoiceKind.CREDIT_NOTE) { "Use createCreditNote for credit notes" }
        val isKacha = kind == InvoiceKind.KACHA_BILL
        // Kacha bills carry no GST: rates are forced to zero upstream and here.
        val billItems = if (isKacha) items.map { it.copy(gstRateBps = 0) } else items
        validateItems(businessId, billItems)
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
        val (lines, totals) = GstEngine.compute(billItems, isInterState && !isKacha)
        db.withTransaction {
            val sequence = db.invoiceDao().maxSequence(businessId, fy, kind.name) + 1
            val number = if (isKacha) GstEngine.kachaBillNumber(fy, sequence)
            else GstEngine.invoiceNumber(fy, sequence)
            val invoiceUuid = UUID.randomUUID().toString()
            val id = db.invoiceDao().insertInvoice(
                InvoiceEntity(
                    uuid = invoiceUuid,
                    businessId = businessId,
                    accountId = accountId,
                    invoiceNumber = number,
                    financialYear = fy,
                    sequence = sequence,
                    issueDate = issueDate,
                    dueDate = dueDate,
                    placeOfSupply = if (isKacha) null else placeOfSupply?.takeIf { it.isNotBlank() },
                    isInterState = isInterState && !isKacha,
                    subtotalMinor = totals.subtotalMinor,
                    taxMinor = totals.taxMinor,
                    grandTotalMinor = totals.grandTotalMinor,
                    roundOffMinor = totals.roundOffMinor,
                    notes = notes?.takeIf { it.isNotBlank() },
                    status = InvoiceStatus.ISSUED.name,
                    kind = kind.name
                )
            )
            db.invoiceDao().insertItems(
                billItems.mapIndexed { index, item ->
                    item.toEntity(id).copy(lineTotalMinor = lines[index].lineTotalMinor)
                }
            )
            Outbox.enqueue(db, businessId, Outbox.INVOICE, invoiceUuid, Outbox.CREATE)
            audit(businessId, accountId, "CREATE_INVOICE", null, "invoice=$number;amountMinor=${totals.grandTotalMinor}")
            // Post the sale to the customer's khata so the bill amount
            // shows up as owed. ADJUSTMENT raises a receivable (and lowers
            // a payable), and is not counted as cash in reports.
            if (accountId != null && totals.grandTotalMinor > 0) {
                LedgerWrites.insert(
                    db, actor,
                    TransactionEntity(
                        uuid = UUID.randomUUID().toString(),
                        businessId = businessId,
                        accountId = accountId,
                        transactionType = TransactionType.ADJUSTMENT.name,
                        amountMinor = totals.grandTotalMinor,
                        paymentMode = PaymentMode.OTHER.name,
                        transactionDate = issueDate,
                        referenceNumber = number,
                        description = if (isKacha) "Kacha bill $number" else "Invoice $number",
                        idempotencyKey = InvoiceLink.chargeKey(invoiceUuid)
                    )
                )
            }
            // Sold stock leaves the shelf.
            moveStock(stockQuantities(billItems), sign = -1, reason = if (isKacha) "Kacha bill $number" else "Invoice $number")
            id
        }
    }

    override suspend fun updateInvoice(
        invoiceId: Long,
        issueDate: Long,
        dueDate: Long?,
        placeOfSupply: String?,
        isInterState: Boolean,
        notes: String?,
        items: List<InvoiceItem>
    ): Result<Unit> = runCatchingResult {
        actor.require(Permission.CREATE_INVOICE)
        val existing = db.invoiceDao().getInvoiceWithItems(invoiceId)
            ?: throw IllegalArgumentException("Invoice not found")
        val invoice = existing.invoice
        actor.requireBusiness(invoice.businessId)
        require(
            invoice.kind == InvoiceKind.INVOICE.name ||
                invoice.kind == InvoiceKind.KACHA_BILL.name
        ) { "Credit notes cannot be edited" }
        val isKacha = invoice.kind == InvoiceKind.KACHA_BILL.name
        val billItems = if (isKacha) items.map { it.copy(gstRateBps = 0) } else items
        val status = InvoiceStatus.fromName(invoice.status)
        require(status == InvoiceStatus.ISSUED || status == InvoiceStatus.DRAFT) {
            "Only unpaid invoices can be edited"
        }
        require(activeCreditNotes(invoiceId).isEmpty()) {
            "This invoice has credit notes; cancel them before editing"
        }
        validateItems(invoice.businessId, billItems)
        val prefs = BusinessRepositoryImpl(db).getBusinessPrefs(invoice.businessId)
        require(GstEngine.financialYear(issueDate, prefs.fyStartMonth) == invoice.financialYear) {
            "Issue date must stay in financial year ${invoice.financialYear}"
        }
        val (lines, totals) = GstEngine.compute(billItems, isInterState && !isKacha)
        db.withTransaction {
            val charge = db.transactionDao().findByIdempotencyKey(InvoiceLink.chargeKey(invoice.uuid))
                ?.takeIf { !it.isReversed }
            if (charge != null) {
                require(totals.grandTotalMinor > 0) { "Invoice total must be more than zero" }
                LedgerWrites.editLinked(
                    db, actor, charge, totals.grandTotalMinor, issueDate,
                    "Invoice ${invoice.invoiceNumber} edited"
                )
            }
            // Stock follows the change in quantity per item: returns first, so
            // swapping one item for another never fails on a stale count.
            val before = stockQuantities(existing.items.map { it.toDomain() })
            val after = stockQuantities(billItems)
            val deltas = (before.keys + after.keys).associateWith { id ->
                (before[id] ?: 0L) - (after[id] ?: 0L)
            }.filterValues { it != 0L }
            for ((itemId, delta) in deltas.entries.sortedByDescending { it.value }) {
                StockWrites.adjust(
                    db, actor, itemId, delta, "Invoice ${invoice.invoiceNumber} edited",
                    allowArchived = true
                )
            }
            db.invoiceDao().deleteItems(invoiceId)
            db.invoiceDao().insertItems(
                billItems.mapIndexed { index, item ->
                    item.toEntity(invoiceId).copy(lineTotalMinor = lines[index].lineTotalMinor)
                }
            )
            db.invoiceDao().updateInvoice(
                invoice.copy(
                    issueDate = issueDate,
                    dueDate = dueDate,
                    placeOfSupply = if (isKacha) null else placeOfSupply?.takeIf { it.isNotBlank() },
                    isInterState = isInterState && !isKacha,
                    subtotalMinor = totals.subtotalMinor,
                    taxMinor = totals.taxMinor,
                    grandTotalMinor = totals.grandTotalMinor,
                    roundOffMinor = totals.roundOffMinor,
                    notes = notes?.takeIf { it.isNotBlank() },
                    updatedAt = System.currentTimeMillis()
                )
            )
            audit(
                invoice.businessId, invoice.accountId, "EDIT_INVOICE",
                "invoice=${invoice.invoiceNumber};amountMinor=${invoice.grandTotalMinor}",
                "amountMinor=${totals.grandTotalMinor}"
            )
            Outbox.enqueue(db, invoice.businessId, Outbox.INVOICE, invoice.uuid, Outbox.UPDATE)
        }
    }

    override suspend fun createCreditNote(
        originalInvoiceId: Long,
        issueDate: Long,
        notes: String?,
        items: List<InvoiceItem>
    ): Result<Long> = runCatchingResult {
        actor.require(Permission.CREATE_INVOICE)
        val original = db.invoiceDao().getInvoiceWithItems(originalInvoiceId)?.invoice
            ?: throw IllegalArgumentException("Invoice not found")
        actor.requireBusiness(original.businessId)
        require(
            original.kind == InvoiceKind.INVOICE.name ||
                original.kind == InvoiceKind.KACHA_BILL.name
        ) {
            "A credit note can only be raised against an invoice"
        }
        val status = InvoiceStatus.fromName(original.status)
        require(status == InvoiceStatus.ISSUED || status == InvoiceStatus.PAID) {
            "Credit notes need an issued or paid invoice"
        }
        validateItems(original.businessId, items)
        val (lines, totals) = GstEngine.compute(items, original.isInterState)
        require(totals.grandTotalMinor > 0) { "Credit note total must be more than zero" }
        val remaining = original.grandTotalMinor - activeCredited(originalInvoiceId)
        require(totals.grandTotalMinor <= remaining) {
            "Credit note is more than what is left on the invoice"
        }
        val prefs = BusinessRepositoryImpl(db).getBusinessPrefs(original.businessId)
        val fy = GstEngine.financialYear(issueDate, prefs.fyStartMonth)
        db.withTransaction {
            val sequence = db.invoiceDao().maxSequence(
                original.businessId, fy, InvoiceKind.CREDIT_NOTE.name
            ) + 1
            val number = GstEngine.creditNoteNumber(fy, sequence)
            val uuid = UUID.randomUUID().toString()
            val id = db.invoiceDao().insertInvoice(
                InvoiceEntity(
                    uuid = uuid,
                    businessId = original.businessId,
                    accountId = original.accountId,
                    invoiceNumber = number,
                    financialYear = fy,
                    sequence = sequence,
                    issueDate = issueDate,
                    placeOfSupply = original.placeOfSupply,
                    isInterState = original.isInterState,
                    subtotalMinor = totals.subtotalMinor,
                    taxMinor = totals.taxMinor,
                    grandTotalMinor = totals.grandTotalMinor,
                    roundOffMinor = totals.roundOffMinor,
                    notes = notes?.takeIf { it.isNotBlank() },
                    status = InvoiceStatus.ISSUED.name,
                    kind = InvoiceKind.CREDIT_NOTE.name,
                    originalInvoiceId = originalInvoiceId
                )
            )
            db.invoiceDao().insertItems(
                items.mapIndexed { index, item ->
                    item.toEntity(id).copy(lineTotalMinor = lines[index].lineTotalMinor)
                }
            )
            Outbox.enqueue(db, original.businessId, Outbox.INVOICE, uuid, Outbox.CREATE)
            audit(
                original.businessId, original.accountId, "ISSUE_CREDIT_NOTE", null,
                "creditNote=$number;invoice=${original.invoiceNumber};amountMinor=${totals.grandTotalMinor}"
            )
            if (original.accountId != null) {
                LedgerWrites.insert(
                    db, actor,
                    TransactionEntity(
                        uuid = UUID.randomUUID().toString(),
                        businessId = original.businessId,
                        accountId = original.accountId,
                        transactionType = TransactionType.CREDIT_NOTE.name,
                        amountMinor = totals.grandTotalMinor,
                        paymentMode = PaymentMode.OTHER.name,
                        transactionDate = issueDate,
                        referenceNumber = number,
                        description = "Credit note $number for ${original.invoiceNumber}",
                        idempotencyKey = InvoiceLink.chargeKey(uuid)
                    )
                )
            }
            // Returned goods go back on the shelf.
            moveStock(stockQuantities(items), sign = +1, reason = "Credit note $number")
            id
        }
    }

    override suspend fun setStatus(
        invoiceId: Long,
        status: InvoiceStatus,
        paymentMode: PaymentMode
    ): Result<Unit> =
        runCatchingResult {
            actor.require(Permission.MANAGE_INVOICE_STATUS)
            val existing = db.invoiceDao().getInvoiceWithItems(invoiceId)
                ?: throw IllegalArgumentException("Invoice not found")
            val invoice = existing.invoice
            actor.requireBusiness(invoice.businessId)
            val isCreditNote = invoice.kind == InvoiceKind.CREDIT_NOTE.name
            val current = InvoiceStatus.fromName(invoice.status)
            val allowed = when {
                isCreditNote ->
                    if (current == InvoiceStatus.ISSUED) setOf(InvoiceStatus.CANCELLED) else emptySet()
                current == InvoiceStatus.DRAFT -> setOf(InvoiceStatus.ISSUED, InvoiceStatus.CANCELLED)
                current == InvoiceStatus.ISSUED -> setOf(InvoiceStatus.PAID, InvoiceStatus.CANCELLED)
                current == InvoiceStatus.PAID -> setOf(InvoiceStatus.CANCELLED)
                else -> emptySet()
            }
            require(status in allowed) {
                "Invoice cannot move from $current to $status"
            }
            if (!isCreditNote && status == InvoiceStatus.CANCELLED) {
                require(activeCreditNotes(invoiceId).isEmpty()) {
                    "This invoice has credit notes; cancel them first"
                }
            }
            val label = if (isCreditNote) "Credit note" else "Invoice"
            db.withTransaction {
                val charge = db.transactionDao()
                    .findByIdempotencyKey(InvoiceLink.chargeKey(invoice.uuid))
                when (status) {
                    InvoiceStatus.PAID -> {
                        // Only post a payment when the charge was posted;
                        // invoices from before ledger linking have none, and
                        // a lone payment would understate what is owed.
                        val due = (charge?.amountMinor ?: 0L) - activeCredited(invoiceId)
                        if (charge != null && !charge.isReversed && due > 0) {
                            LedgerWrites.insert(
                                db, actor,
                                TransactionEntity(
                                    uuid = UUID.randomUUID().toString(),
                                    businessId = invoice.businessId,
                                    accountId = charge.accountId,
                                    transactionType = TransactionType.RECEIVED.name,
                                    amountMinor = due,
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
                        val reason = "$label ${invoice.invoiceNumber} cancelled"
                        val payment = db.transactionDao()
                            .findByIdempotencyKey(InvoiceLink.paymentKey(invoice.uuid))
                        payment?.takeIf { !it.isReversed }?.let {
                            LedgerWrites.reverse(db, actor, it, reason)
                        }
                        charge?.takeIf { !it.isReversed }?.let {
                            LedgerWrites.reverse(db, actor, it, reason)
                        }
                        // Undo the stock movement made when it was issued.
                        moveStock(
                            stockQuantities(existing.items.map { it.toDomain() }),
                            sign = if (isCreditNote) -1 else +1,
                            reason = reason
                        )
                    }
                    else -> Unit
                }
                db.invoiceDao().setStatus(invoiceId, status.name)
                audit(
                    invoice.businessId, invoice.accountId, "INVOICE_STATUS",
                    "invoice=${invoice.invoiceNumber};status=${invoice.status}",
                    "status=${status.name}"
                )
                Outbox.enqueue(
                    db, invoice.businessId, Outbox.INVOICE,
                    invoice.uuid, Outbox.STATUS_CHANGE
                )
            }
        }

    // ------------------------------------------------------------ helpers

    private suspend fun activeCreditNotes(invoiceId: Long): List<InvoiceWithItems> =
        db.invoiceDao().creditNotesOf(invoiceId)
            .filter { it.invoice.status != InvoiceStatus.CANCELLED.name }

    private suspend fun activeCredited(invoiceId: Long): Long =
        activeCreditNotes(invoiceId).sumOf { it.invoice.grandTotalMinor }

    private suspend fun validateItems(businessId: Long, items: List<InvoiceItem>) {
        require(items.isNotEmpty()) { "Invoice needs at least one item" }
        require(items.all { it.description.isNotBlank() }) {
            "Every item needs a description"
        }
        for (stockId in items.mapNotNull { it.stockItemId }.distinct()) {
            val stock = db.stockDao().getItem(stockId)
                ?: throw IllegalArgumentException("Stock item not found")
            require(stock.businessId == businessId) { "Stock item belongs to another business" }
        }
    }

    /** Total quantity per stock item across lines. */
    private fun stockQuantities(items: List<InvoiceItem>): Map<Long, Long> =
        items.filter { it.stockItemId != null }
            .groupBy { it.stockItemId!! }
            .mapValues { (_, lines) -> lines.fold(0L) { acc, l -> Math.addExact(acc, l.quantityMilli) } }

    private suspend fun moveStock(quantities: Map<Long, Long>, sign: Int, reason: String) {
        for ((itemId, qty) in quantities) {
            StockWrites.adjust(db, actor, itemId, sign * qty, reason, allowArchived = true)
        }
    }

    private suspend fun audit(
        businessId: Long,
        accountId: Long?,
        action: String,
        previous: String?,
        new: String?
    ) {
        db.auditLogDao().insert(
            AuditLogEntity(
                businessId = businessId,
                accountId = accountId,
                action = action,
                previousValue = previous,
                newValue = new,
                actor = actor.label()
            )
        )
    }

    private fun InvoiceWithItems.toInvoice(
        accountName: String?,
        originalNumber: String?,
        credited: Long
    ): Invoice {
        val entity = invoice
        val domainItems = items.map { it.toDomain() }
        // Stored row totals stay authoritative; the tax split is re-derived
        // from the items for display.
        val display = GstEngine.totals(
            domainItems.map { GstEngine.computeLine(it, entity.isInterState) }
        )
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
            items = domainItems,
            totals = display.copy(
                subtotalMinor = entity.subtotalMinor,
                roundOffMinor = entity.roundOffMinor,
                grandTotalMinor = entity.grandTotalMinor
            ),
            kind = InvoiceKind.fromName(entity.kind),
            originalInvoiceId = entity.originalInvoiceId,
            originalInvoiceNumber = originalNumber,
            creditedMinor = credited
        )
    }
}
