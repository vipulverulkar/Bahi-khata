package com.bahikhata.app.domain.accounting

import com.bahikhata.app.domain.model.Account
import com.bahikhata.app.domain.model.Invoice
import com.bahikhata.app.domain.model.InvoiceKind
import com.bahikhata.app.domain.model.InvoiceStatus
import com.bahikhata.app.domain.model.LedgerTransaction
import com.bahikhata.app.domain.model.PaymentMode
import com.bahikhata.app.domain.model.RelationshipType
import com.bahikhata.app.domain.model.StockItem
import com.bahikhata.app.domain.model.TransactionType
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Simple profit and loss from what the app records. Sales come from
 * invoices (before GST, less credit notes); costs are payments to
 * suppliers. It is an estimate for a small shop, not audited accounts.
 */
data class ProfitLoss(
    val salesMinor: Long,
    val creditNotesMinor: Long,
    val supplierPaymentsMinor: Long,
    val gstCollectedMinor: Long,
    val invoiceCount: Int
) {
    val netSalesMinor: Long get() = salesMinor - creditNotesMinor
    val profitMinor: Long get() = netSalesMinor - supplierPaymentsMinor
}

/** Outstanding receivable split by age: 0–30, 31–60, 61–90, 90+ days. */
data class AgeingRow(
    val accountId: Long,
    val name: String,
    val buckets: List<Long>
) {
    val totalMinor: Long get() = buckets.sum()
}

data class AgeingReport(val rows: List<AgeingRow>) {
    val bucketTotals: List<Long> get() = (0 until 4).map { i -> rows.sumOf { it.buckets[i] } }
    val totalMinor: Long get() = rows.sumOf { it.totalMinor }
}

/** GSTR-1 style rate-wise summary; credit notes are subtracted. */
data class GstRateRow(
    val gstRateBps: Int,
    val taxableMinor: Long,
    val cgstMinor: Long,
    val sgstMinor: Long,
    val igstMinor: Long
) {
    val taxMinor: Long get() = cgstMinor + sgstMinor + igstMinor
}

data class GstSummary(
    val rows: List<GstRateRow>,
    val invoiceCount: Int,
    val creditNoteCount: Int
) {
    val taxableMinor: Long get() = rows.sumOf { it.taxableMinor }
    val cgstMinor: Long get() = rows.sumOf { it.cgstMinor }
    val sgstMinor: Long get() = rows.sumOf { it.sgstMinor }
    val igstMinor: Long get() = rows.sumOf { it.igstMinor }
}

/** One day-book line: money in, money out, or a khata-only change. */
data class DayBookRow(
    val transaction: LedgerTransaction,
    val accountName: String,
    val inMinor: Long,
    val outMinor: Long,
    val otherMinor: Long
)

data class DayBook(val rows: List<DayBookRow>) {
    val inMinor: Long get() = rows.sumOf { it.inMinor }
    val outMinor: Long get() = rows.sumOf { it.outMinor }
}

data class CashBookRow(
    val transaction: LedgerTransaction,
    val accountName: String,
    val inMinor: Long,
    val outMinor: Long,
    val balanceMinor: Long
)

/** Cash entries only. Opening = net cash recorded before the period. */
data class CashBook(
    val openingMinor: Long,
    val rows: List<CashBookRow>
) {
    val inMinor: Long get() = rows.sumOf { it.inMinor }
    val outMinor: Long get() = rows.sumOf { it.outMinor }
    val closingMinor: Long get() = openingMinor + inMinor - outMinor
}

data class StockValueRow(val item: StockItem, val valueMinor: Long)

/** Stock at sale rate (the app keeps no purchase cost). */
data class StockValuation(val rows: List<StockValueRow>) {
    val totalMinor: Long get() = rows.sumOf { it.valueMinor }
}

object ReportsEngine {

    private const val DAY = 86_400_000L

    /** Rows that count: not reversed, and not the audit-only REVERSAL rows. */
    private fun effective(txs: List<LedgerTransaction>) =
        txs.filter { !it.isReversed && it.type != TransactionType.REVERSAL }

    fun profitLoss(
        invoices: List<Invoice>,
        transactions: List<LedgerTransaction>,
        relationshipOf: (Long) -> RelationshipType?
    ): ProfitLoss {
        val live = invoices.filter { it.status != InvoiceStatus.CANCELLED && it.status != InvoiceStatus.DRAFT }
        val sales = live.filter { it.kind == InvoiceKind.INVOICE || it.kind == InvoiceKind.KACHA_BILL }
        val credits = live.filter { it.kind == InvoiceKind.CREDIT_NOTE }
        val supplierPaid = effective(transactions)
            .filter { it.type == TransactionType.PAID }
            .filter { relationshipOf(it.accountId) == RelationshipType.SUPPLIER_PAYABLE }
            .sumOf { it.amount.paise }
        return ProfitLoss(
            salesMinor = sales.sumOf { it.totals.subtotalMinor },
            creditNotesMinor = credits.sumOf { it.totals.subtotalMinor },
            supplierPaymentsMinor = supplierPaid,
            gstCollectedMinor = sales.sumOf { it.totals.taxMinor } - credits.sumOf { it.totals.taxMinor },
            invoiceCount = sales.size
        )
    }

    /**
     * Ages what each customer (or person we lent to) owes, as of [asOf].
     * Payments clear the oldest charges first, so the outstanding amount
     * belongs to the newest charges; each is aged by its own date.
     */
    fun ageing(
        accounts: List<Account>,
        transactionsByAccount: Map<Long, List<LedgerTransaction>>,
        asOf: Long
    ): AgeingReport {
        val rows = accounts.filter { it.relationshipType.isReceivable }.mapNotNull { account ->
            val txs = transactionsByAccount[account.id].orEmpty()
            val closing = AccountingEngine.closingBalance(account.openingBalance, txs, account.relationshipType)
            if (closing.paise <= 0) return@mapNotNull null
            // Everything that raised the balance, newest first.
            val charges = buildList {
                if (account.openingBalance.paise > 0) add(account.createdAt to account.openingBalance.paise)
                for (tx in effective(txs)) {
                    val delta = AccountingEngine.applyTransaction(
                        com.bahikhata.app.core.util.Money.ZERO, tx.type, tx.amount, account.relationshipType
                    ).paise
                    if (delta > 0) add(tx.transactionDate to delta)
                }
            }.sortedByDescending { it.first }
            var remaining = closing.paise
            val buckets = LongArray(4)
            for ((date, amount) in charges) {
                if (remaining <= 0) break
                val take = minOf(amount, remaining)
                remaining -= take
                val days = ((asOf - date).coerceAtLeast(0)) / DAY
                buckets[bucketOf(days)] += take
            }
            // Anything not covered by a dated charge counts as the oldest.
            if (remaining > 0) buckets[3] += remaining
            AgeingRow(account.id, account.name, buckets.toList())
        }.sortedByDescending { it.totalMinor }
        return AgeingReport(rows)
    }

    fun bucketOf(days: Long): Int = when {
        days <= 30 -> 0
        days <= 60 -> 1
        days <= 90 -> 2
        else -> 3
    }

    fun gstSummary(invoices: List<Invoice>): GstSummary {
        // Kacha bills carry no GST and stay out of the GST summary.
        val live = invoices.filter {
            it.status != InvoiceStatus.CANCELLED && it.status != InvoiceStatus.DRAFT &&
                it.kind != InvoiceKind.KACHA_BILL
        }
        data class Acc(var taxable: Long = 0, var cgst: Long = 0, var sgst: Long = 0, var igst: Long = 0)
        val byRate = sortedMapOf<Int, Acc>()
        for (invoice in live) {
            val sign = if (invoice.kind == InvoiceKind.CREDIT_NOTE) -1 else 1
            for (item in invoice.items) {
                val line = GstEngine.computeLine(item, invoice.isInterState)
                val acc = byRate.getOrPut(item.gstRateBps) { Acc() }
                acc.taxable += sign * line.taxableMinor
                acc.cgst += sign * line.cgstMinor
                acc.sgst += sign * line.sgstMinor
                acc.igst += sign * line.igstMinor
            }
        }
        return GstSummary(
            rows = byRate.map { (rate, a) -> GstRateRow(rate, a.taxable, a.cgst, a.sgst, a.igst) },
            invoiceCount = live.count { it.kind == InvoiceKind.INVOICE },
            creditNoteCount = live.count { it.kind == InvoiceKind.CREDIT_NOTE }
        )
    }

    fun dayBook(transactions: List<LedgerTransaction>, nameOf: (Long) -> String): DayBook =
        DayBook(
            AccountingEngine.ordered(effective(transactions)).map { tx ->
                val amount = tx.amount.paise
                DayBookRow(
                    transaction = tx,
                    accountName = nameOf(tx.accountId),
                    inMinor = if (tx.type == TransactionType.RECEIVED) amount else 0L,
                    outMinor = if (tx.type == TransactionType.PAID) amount else 0L,
                    otherMinor = if (tx.type != TransactionType.RECEIVED && tx.type != TransactionType.PAID) amount else 0L
                )
            }
        )

    /** [transactions] must cover everything up to the period end (from the start). */
    fun cashBook(
        transactions: List<LedgerTransaction>,
        from: Long,
        to: Long,
        nameOf: (Long) -> String
    ): CashBook {
        val cash = AccountingEngine.ordered(effective(transactions))
            .filter { it.paymentMode == PaymentMode.CASH }
            .filter { it.type == TransactionType.RECEIVED || it.type == TransactionType.PAID }
        fun signed(tx: LedgerTransaction) =
            if (tx.type == TransactionType.RECEIVED) tx.amount.paise else -tx.amount.paise
        val opening = cash.filter { it.transactionDate < from }.sumOf(::signed)
        var balance = opening
        val rows = cash.filter { it.transactionDate in from..to }.map { tx ->
            balance += signed(tx)
            CashBookRow(
                transaction = tx,
                accountName = nameOf(tx.accountId),
                inMinor = if (tx.type == TransactionType.RECEIVED) tx.amount.paise else 0L,
                outMinor = if (tx.type == TransactionType.PAID) tx.amount.paise else 0L,
                balanceMinor = balance
            )
        }
        return CashBook(opening, rows)
    }

    fun stockValuation(items: List<StockItem>): StockValuation =
        StockValuation(
            items.map { item ->
                val value = BigDecimal(item.quantityMilli)
                    .multiply(BigDecimal(item.saleRateMinor))
                    .divide(BigDecimal(1000), 0, RoundingMode.HALF_UP)
                    .longValueExact()
                StockValueRow(item, value)
            }.sortedByDescending { it.valueMinor }
        )
}
