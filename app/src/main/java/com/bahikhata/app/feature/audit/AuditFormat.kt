package com.bahikhata.app.feature.audit

import com.bahikhata.app.core.util.CurrencyFormatter
import com.bahikhata.app.core.util.DateUtils
import com.bahikhata.app.data.repository.StockWrites

/** Groups of audit actions offered as filters on the activity log. */
enum class AuditCategory(val actions: List<String>?) {
    ALL(null),
    ENTRIES(
        listOf(
            "CREATE_RECEIVED", "CREATE_PAID", "CREATE_ADJUSTMENT", "CREATE_CREDIT_NOTE",
            "CREATE_OPENING_BALANCE", "EDIT_TRANSACTION", "REVERSAL"
        )
    ),
    ACCOUNTS(listOf("EDIT_OPENING_BALANCE")),
    INVOICES(listOf("CREATE_INVOICE", "EDIT_INVOICE", "INVOICE_STATUS", "ISSUE_CREDIT_NOTE")),
    STOCK(listOf("STOCK_ADJUST"))
}

/**
 * Turns stored audit values ("type=PAID;amountMinor=12500;date=…") into
 * readable text ("Paid, ₹125.00, 12 Nov 2026"). Unknown keys pass through.
 */
object AuditFormat {

    fun parse(value: String?): List<Pair<String, String>> {
        if (value.isNullOrBlank()) return emptyList()
        return value.split(';', ',').mapNotNull { part ->
            val i = part.indexOf('=')
            if (i <= 0) null else part.substring(0, i).trim() to part.substring(i + 1).trim()
        }
    }

    fun describe(value: String?, currencyCode: String, datePattern: String): String =
        parse(value).mapNotNull { (key, raw) ->
            when (key) {
                "amountMinor" -> raw.toLongOrNull()?.let { CurrencyFormatter.format(it, currencyCode) }
                "date" -> raw.toLongOrNull()?.let { DateUtils.formatDay(it, pattern = datePattern) }
                "quantityMilli" -> raw.toLongOrNull()?.let { StockWrites.formatQty(it, "").trim() }
                "type", "mode", "status" -> raw.lowercase().replace('_', ' ')
                    .replaceFirstChar { it.uppercase() }
                "reversalId", "isReversed" -> null
                else -> raw
            }
        }.joinToString(", ")

    /** "Before → After", or just the side that exists. */
    fun change(previous: String?, new: String?, currencyCode: String, datePattern: String): String {
        val before = describe(previous, currencyCode, datePattern)
        val after = describe(new, currencyCode, datePattern)
        return when {
            before.isNotEmpty() && after.isNotEmpty() -> "$before → $after"
            else -> before + after
        }
    }
}
