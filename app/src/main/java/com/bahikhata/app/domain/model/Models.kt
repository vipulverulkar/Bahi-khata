package com.bahikhata.app.domain.model

import com.bahikhata.app.core.util.Money

/** Per-business UPI collection config (stored in business_settings). */
data class UpiConfig(
    val upiId: String,
    val merchantName: String
)

/** Display + default preferences stored per business. */
data class BusinessPrefs(
    val currencyCode: String = "INR",
    val dateFormat: String = "dd MMM yyyy",
    val fyStartMonth: Int = 4,
    val defaultPaymentMode: PaymentMode = PaymentMode.CASH
) {
    companion object {
        val SUPPORTED_CURRENCIES = listOf(
            "INR", "USD", "EUR", "GBP", "AED", "CAD", "AUD", "SGD"
        )
        val SUPPORTED_DATE_FORMATS = listOf(
            "dd MMM yyyy",
            "dd/MM/yyyy",
            "MM/dd/yyyy",
            "yyyy-MM-dd"
        )
    }
}

data class Business(
    val id: Long = 0,
    val uuid: String,
    val userId: Long,
    val name: String,
    val mode: BusinessMode,
    val address: String? = null,
    val gstin: String? = null,
    val logoPath: String? = null,
    val currencyCode: String = "INR",
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class Account(
    val id: Long = 0,
    val uuid: String,
    val businessId: Long,
    val name: String,
    val relationshipType: RelationshipType,
    val phone: String? = null,
    val email: String? = null,
    val address: String? = null,
    val openingBalance: Money = Money.ZERO,
    val notes: String? = null,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    /** When the balance should be paid (start of day); null = no due date. */
    val dueDate: Long? = null
)

data class LedgerTransaction(
    val id: Long = 0,
    val uuid: String,
    val businessId: Long,
    val accountId: Long,
    val type: TransactionType,
    val amount: Money,
    val paymentMode: PaymentMode,
    val transactionDate: Long,
    val referenceNumber: String? = null,
    val description: String? = null,
    val notes: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val version: Int = 1,
    val isReversed: Boolean = false,
    val idempotencyKey: String? = null,
    /** Set on REVERSAL rows: the id of the original transaction being undone. */
    val reversesTransactionId: Long? = null,
    /** Staff member who recorded it; null for the owner. */
    val createdByStaffId: Long? = null,
    /** Who recorded it ([ActorLabel] value or a staff name); null on old rows. */
    val createdBy: String? = null
)

/** A receipt/document file attached to a transaction. */
data class Attachment(
    val id: Long = 0,
    val uuid: String,
    val transactionId: Long,
    val filePath: String,
    val mimeType: String
)

/** Filters for the Entries list. Dates are inclusive millis. */
data class EntryFilter(
    val query: String = "",
    val type: TransactionType? = null,
    val mode: PaymentMode? = null,
    val from: Long = 0L,
    val to: Long = Long.MAX_VALUE
)

data class EntryListItem(
    val transaction: LedgerTransaction,
    val accountName: String
)

/** One activity-log row, newest first in the log screen. */
data class AuditEntry(
    val id: Long,
    val action: String,
    val accountName: String?,
    /** [ActorLabel] value or staff name; null on rows from before v6. */
    val actor: String?,
    val previousValue: String?,
    val newValue: String?,
    val reason: String?,
    val createdAt: Long
)

/** One row of a computed ledger: transaction plus its running balance. */
data class LedgerRow(
    val transaction: LedgerTransaction,
    val runningBalance: Money,
    val debit: Money,
    val credit: Money
)

data class AccountSummary(
    val account: Account,
    val closingBalance: Money,
    val totalReceived: Money,
    val totalPaid: Money,
    val lastTransactionDate: Long?
)

/** One chart bucket: totals for a day, week, month or quarter. */
data class ReportBucket(
    /** Sort key: start of the bucket in millis. */
    val key: Long,
    val label: String,
    val received: Money,
    val paid: Money
)

data class DashboardSummary(
    val totalReceivable: Money,
    val totalPayable: Money,
    val netBalance: Money,
    val customerCount: Int,
    val supplierCount: Int,
    val todayReceived: Money,
    val todayPaid: Money
)

/**
 * Ledger entries created by an invoice carry a well-known idempotency key so
 * they can be found again (to reverse on cancel) and protected from direct
 * edits: they change only through the invoice.
 */
object InvoiceLink {
    const val CHARGE_PREFIX = "invoice:"
    const val PAYMENT_PREFIX = "invoice-paid:"

    fun chargeKey(invoiceUuid: String) = CHARGE_PREFIX + invoiceUuid
    fun paymentKey(invoiceUuid: String) = PAYMENT_PREFIX + invoiceUuid
}

/** True for entries owned by an invoice (charge or payment). */
val LedgerTransaction.isInvoiceLinked: Boolean
    get() = idempotencyKey?.let {
        it.startsWith(InvoiceLink.CHARGE_PREFIX) || it.startsWith(InvoiceLink.PAYMENT_PREFIX)
    } == true
