package com.bahikhata.app

import com.bahikhata.app.core.util.ContactPicker
import com.bahikhata.app.core.util.Money
import com.bahikhata.app.core.util.ShareHelper
import com.bahikhata.app.domain.accounting.AccountingEngine
import com.bahikhata.app.domain.accounting.ReportsEngine
import com.bahikhata.app.domain.model.Account
import com.bahikhata.app.domain.model.AccountSummary
import com.bahikhata.app.domain.model.Invoice
import com.bahikhata.app.domain.model.InvoiceItem
import com.bahikhata.app.domain.model.InvoiceKind
import com.bahikhata.app.domain.model.InvoiceStatus
import com.bahikhata.app.domain.model.InvoiceTotals
import com.bahikhata.app.domain.model.LedgerTransaction
import com.bahikhata.app.domain.model.PaymentMode
import com.bahikhata.app.domain.model.RelationshipType
import com.bahikhata.app.domain.model.StockItem
import com.bahikhata.app.domain.model.TransactionType
import com.bahikhata.app.feature.audit.AuditFormat
import com.bahikhata.app.feature.reminders.OutstandingAccount
import com.bahikhata.app.feature.reminders.RemindersViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReportsEngineTest {

    private val day = 86_400_000L
    private val now = 1_000L * day

    private fun account(id: Long, rel: RelationshipType, opening: Long = 0, createdAt: Long = 0) = Account(
        id = id, uuid = "a$id", businessId = 1, name = "A$id", relationshipType = rel,
        openingBalance = Money(opening), createdAt = createdAt
    )

    private var nextId = 1L
    private fun tx(
        accountId: Long, type: TransactionType, amount: Long, date: Long,
        mode: PaymentMode = PaymentMode.CASH, reversed: Boolean = false
    ) = LedgerTransaction(
        id = nextId++, uuid = "t$nextId", businessId = 1, accountId = accountId, type = type,
        amount = Money(amount), paymentMode = mode, transactionDate = date, createdAt = date,
        isReversed = reversed
    )

    private fun invoice(
        kind: InvoiceKind, subtotal: Long, tax: Long,
        status: InvoiceStatus = InvoiceStatus.ISSUED,
        items: List<InvoiceItem> = emptyList(), interState: Boolean = false
    ) = Invoice(
        uuid = "i", businessId = 1, invoiceNumber = "X", financialYear = "2026-27",
        issueDate = now, status = status, kind = kind, items = items, isInterState = interState,
        totals = InvoiceTotals(subtotal, tax / 2, tax - tax / 2, 0, 0, subtotal + tax)
    )

    @Test
    fun ageingClearsOldestChargesFirst() {
        val customer = account(1, RelationshipType.CUSTOMER_RECEIVABLE)
        val txs = listOf(
            tx(1, TransactionType.ADJUSTMENT, 100_00, now - 100 * day), // old sale
            tx(1, TransactionType.ADJUSTMENT, 50_00, now - 45 * day),
            tx(1, TransactionType.ADJUSTMENT, 30_00, now - 5 * day),
            tx(1, TransactionType.RECEIVED, 120_00, now - 2 * day) // pays the 100 and 20 of the 50
        )
        val report = ReportsEngine.ageing(listOf(customer), mapOf(1L to txs), now)
        // Owes 60: 30 (5 days) + 30 of the 45-day charge.
        assertEquals(1, report.rows.size)
        assertEquals(listOf(30_00L, 30_00L, 0L, 0L), report.rows[0].buckets)
        assertEquals(60_00L, report.totalMinor)
    }

    @Test
    fun ageingSkipsSettledAndSuppliersAndUsesOpeningDate() {
        val settled = account(1, RelationshipType.CUSTOMER_RECEIVABLE)
        val supplier = account(2, RelationshipType.SUPPLIER_PAYABLE, opening = 500_00)
        val opening = account(3, RelationshipType.CUSTOMER_RECEIVABLE, opening = 70_00, createdAt = now - 200 * day)
        val report = ReportsEngine.ageing(
            listOf(settled, supplier, opening),
            mapOf(
                1L to listOf(
                    tx(1, TransactionType.ADJUSTMENT, 10_00, now - day),
                    tx(1, TransactionType.RECEIVED, 10_00, now)
                )
            ),
            now
        )
        assertEquals(listOf(3L), report.rows.map { it.accountId })
        assertEquals(listOf(0L, 0L, 0L, 70_00L), report.rows[0].buckets)
    }

    @Test
    fun profitLossNetsCreditNotesAndCountsOnlySupplierPayments() {
        val invoices = listOf(
            invoice(InvoiceKind.INVOICE, 1_000_00, 180_00),
            invoice(InvoiceKind.INVOICE, 500_00, 90_00, status = InvoiceStatus.CANCELLED),
            invoice(InvoiceKind.CREDIT_NOTE, 100_00, 18_00)
        )
        val txs = listOf(
            tx(2, TransactionType.PAID, 300_00, now), // supplier
            tx(2, TransactionType.PAID, 50_00, now, reversed = true),
            tx(1, TransactionType.PAID, 40_00, now) // refund to a customer: not a cost
        )
        val types = mapOf(1L to RelationshipType.CUSTOMER_RECEIVABLE, 2L to RelationshipType.SUPPLIER_PAYABLE)
        val pl = ReportsEngine.profitLoss(invoices, txs) { types[it] }
        assertEquals(1_000_00L, pl.salesMinor)
        assertEquals(100_00L, pl.creditNotesMinor)
        assertEquals(900_00L, pl.netSalesMinor)
        assertEquals(300_00L, pl.supplierPaymentsMinor)
        assertEquals(600_00L, pl.profitMinor)
        assertEquals(162_00L, pl.gstCollectedMinor)
        assertEquals(1, pl.invoiceCount)
    }

    @Test
    fun gstSummaryGroupsByRateAndSubtractsCreditNotes() {
        val line18 = InvoiceItem(description = "a", quantityMilli = 1000, rateMinor = 100_00, gstRateBps = 1800)
        val line5 = InvoiceItem(description = "b", quantityMilli = 2000, rateMinor = 50_00, gstRateBps = 500)
        val summary = ReportsEngine.gstSummary(
            listOf(
                invoice(InvoiceKind.INVOICE, 0, 0, items = listOf(line18, line5)),
                invoice(InvoiceKind.INVOICE, 0, 0, items = listOf(line18), interState = true),
                invoice(InvoiceKind.CREDIT_NOTE, 0, 0, items = listOf(line5))
            )
        )
        val r18 = summary.rows.first { it.gstRateBps == 1800 }
        assertEquals(200_00L, r18.taxableMinor)
        assertEquals(9_00L, r18.cgstMinor)
        assertEquals(9_00L, r18.sgstMinor)
        assertEquals(18_00L, r18.igstMinor)
        val r5 = summary.rows.first { it.gstRateBps == 500 }
        assertEquals(0L, r5.taxableMinor)
        assertEquals(0L, r5.taxMinor)
        assertEquals(2, summary.invoiceCount)
        assertEquals(1, summary.creditNoteCount)
    }

    @Test
    fun cashBookCarriesOpeningAndIgnoresOtherModes() {
        val from = now - 10 * day
        val txs = listOf(
            tx(1, TransactionType.RECEIVED, 500_00, from - day),
            tx(1, TransactionType.PAID, 100_00, from - day),
            tx(1, TransactionType.RECEIVED, 200_00, from + day),
            tx(1, TransactionType.RECEIVED, 999_00, from + day, mode = PaymentMode.UPI),
            tx(1, TransactionType.PAID, 50_00, from + 2 * day),
            tx(1, TransactionType.ADJUSTMENT, 70_00, from + 2 * day)
        )
        val book = ReportsEngine.cashBook(txs, from, now) { "A" }
        assertEquals(400_00L, book.openingMinor)
        assertEquals(2, book.rows.size)
        assertEquals(550_00L, book.closingMinor)
        assertEquals(600_00L, book.rows[0].balanceMinor)
    }

    @Test
    fun dayBookSplitsInOutAndKhataOnlyAndSkipsReversals() {
        val txs = listOf(
            tx(1, TransactionType.RECEIVED, 10_00, now),
            tx(1, TransactionType.PAID, 20_00, now),
            tx(1, TransactionType.ADJUSTMENT, 30_00, now),
            tx(1, TransactionType.RECEIVED, 40_00, now, reversed = true),
            tx(1, TransactionType.REVERSAL, 40_00, now)
        )
        val book = ReportsEngine.dayBook(txs) { "A" }
        assertEquals(3, book.rows.size)
        assertEquals(10_00L, book.inMinor)
        assertEquals(20_00L, book.outMinor)
        assertEquals(30_00L, book.rows[2].otherMinor)
    }

    @Test
    fun stockValuationUsesQuantityTimesRate() {
        val items = listOf(
            StockItem(uuid = "s", businessId = 1, name = "Rice", quantityMilli = 2_500, saleRateMinor = 40_00),
            StockItem(uuid = "t", businessId = 1, name = "Oil", quantityMilli = 0, saleRateMinor = 99_00)
        )
        val v = ReportsEngine.stockValuation(items)
        assertEquals(100_00L, v.totalMinor)
        assertEquals("Rice", v.rows.first().item.name)
    }

    @Test
    fun creditNoteLowersReceivableAndRaisesPayable() {
        assertEquals(
            Money(70_00),
            AccountingEngine.applyTransaction(Money(100_00), TransactionType.CREDIT_NOTE, Money(30_00), RelationshipType.CUSTOMER_RECEIVABLE)
        )
        assertEquals(
            Money(130_00),
            AccountingEngine.applyTransaction(Money(100_00), TransactionType.CREDIT_NOTE, Money(30_00), RelationshipType.SUPPLIER_PAYABLE)
        )
    }

    @Test
    fun remindersPutOverdueFirstThenDueTodayThenLargest() {
        val today = 500 * day
        fun item(id: Long, due: Long?, owed: Long) = OutstandingAccount(
            account = account(id, RelationshipType.CUSTOMER_RECEIVABLE).copy(dueDate = due),
            summary = AccountSummary(account(id, RelationshipType.CUSTOMER_RECEIVABLE), Money(owed), Money.ZERO, Money.ZERO, null)
        )
        val sorted = RemindersViewModel.sortForReminders(
            listOf(
                item(1, null, 900_00),
                item(2, today, 10_00),
                item(3, today - 3 * day, 5_00),
                item(4, today + day, 50_00),
                item(5, today - 9 * day, 1_00)
            ),
            today
        )
        assertEquals(listOf(5L, 3L, 2L, 4L, 1L), sorted.map { it.account.id })
    }

    @Test
    fun auditValuesReadAsText() {
        val text = AuditFormat.change(
            "type=PAID;amountMinor=12500", "type=RECEIVED;amountMinor=15000", "INR", "dd MMM yyyy"
        )
        assertEquals("Paid, ₹125.00 → Received, ₹150.00", text)
        assertEquals("", AuditFormat.change(null, null, "INR", "dd MMM yyyy"))
    }

    @Test
    fun phonesNormalizeForWhatsAppAndContacts() {
        assertEquals("919876543210", ShareHelper.whatsAppDigits("98765 43210"))
        assertEquals("919876543210", ShareHelper.whatsAppDigits("09876543210"))
        assertEquals("447700900123", ShareHelper.whatsAppDigits("+44 7700 900123"))
        assertEquals("+919876543210", ContactPicker.normalizePhone("+91 (98765) 43210"))
        assertNull(ContactPicker.normalizePhone(" - "))
    }
}
