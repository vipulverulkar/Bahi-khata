package com.bahikhata.app.domain.model

/** GST invoice lifecycle. */
enum class InvoiceStatus {
    DRAFT,
    ISSUED,
    PAID,
    CANCELLED;

    companion object {
        fun fromName(name: String): InvoiceStatus =
            values().firstOrNull { it.name == name } ?: DRAFT
    }
}

data class InvoiceItem(
    val id: Long = 0,
    val description: String,
    val hsnCode: String? = null,
    /** Quantity in thousandths (2000 = 2.000 units). */
    val quantityMilli: Long,
    /** Rate in paise. */
    val rateMinor: Long,
    /** GST rate in basis points (1800 = 18%). */
    val gstRateBps: Int,
    /** Stock item sold on this line; its quantity moves with the invoice. */
    val stockItemId: Long? = null
)

enum class InvoiceKind {
    INVOICE,
    KACHA_BILL,
    CREDIT_NOTE;

    companion object {
        fun fromName(name: String): InvoiceKind =
            values().firstOrNull { it.name == name } ?: INVOICE
    }
}

data class InvoiceLineResult(
    val item: InvoiceItem,
    val taxableMinor: Long,
    val cgstMinor: Long,
    val sgstMinor: Long,
    val igstMinor: Long
) {
    val taxMinor: Long get() = cgstMinor + sgstMinor + igstMinor
    val lineTotalMinor: Long get() = taxableMinor + taxMinor
}

data class InvoiceTotals(
    val subtotalMinor: Long,
    val cgstMinor: Long,
    val sgstMinor: Long,
    val igstMinor: Long,
    val roundOffMinor: Long,
    val grandTotalMinor: Long
) {
    val taxMinor: Long get() = cgstMinor + sgstMinor + igstMinor
}

data class Invoice(
    val id: Long = 0,
    val uuid: String,
    val businessId: Long,
    val accountId: Long? = null,
    val accountName: String? = null,
    val invoiceNumber: String,
    val financialYear: String,
    val issueDate: Long,
    val dueDate: Long? = null,
    val placeOfSupply: String? = null,
    val isInterState: Boolean = false,
    val notes: String? = null,
    val status: InvoiceStatus = InvoiceStatus.ISSUED,
    val items: List<InvoiceItem> = emptyList(),
    val totals: InvoiceTotals = InvoiceTotals(0, 0, 0, 0, 0, 0),
    val kind: InvoiceKind = InvoiceKind.INVOICE,
    /** Credit notes: the invoice being credited. */
    val originalInvoiceId: Long? = null,
    val originalInvoiceNumber: String? = null,
    /** Invoices: total of active credit notes issued against it. */
    val creditedMinor: Long = 0L
)

data class InvoiceSummary(
    val id: Long,
    val invoiceNumber: String,
    val accountName: String?,
    val grandTotalMinor: Long,
    val status: InvoiceStatus,
    val issueDate: Long,
    val kind: InvoiceKind = InvoiceKind.INVOICE
)
