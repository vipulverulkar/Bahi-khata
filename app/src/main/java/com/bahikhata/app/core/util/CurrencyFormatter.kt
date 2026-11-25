package com.bahikhata.app.core.util

import com.bahikhata.app.core.common.Constants
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

object CurrencyFormatter {

    fun format(paise: Long, currencyCode: String = Constants.DEFAULT_CURRENCY_CODE): String {
        val locale = Locale("en", "IN")
        val formatter = NumberFormat.getCurrencyInstance(locale)
        try {
            formatter.currency = Currency.getInstance(currencyCode)
        } catch (e: IllegalArgumentException) {
            // Fall back to the default currency instance.
        }
        return formatter.format(paise / 100.0)
    }

    fun format(money: Money, currencyCode: String = Constants.DEFAULT_CURRENCY_CODE): String =
        format(money.paise, currencyCode)
}
