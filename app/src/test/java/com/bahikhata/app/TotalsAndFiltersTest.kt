package com.bahikhata.app

import com.bahikhata.app.core.util.DateUtils
import com.bahikhata.app.core.util.Money
import com.bahikhata.app.domain.accounting.AccountingEngine
import com.bahikhata.app.domain.model.Account
import com.bahikhata.app.domain.model.LedgerTransaction
import com.bahikhata.app.domain.model.PaymentMode
import com.bahikhata.app.domain.model.RelationshipType
import com.bahikhata.app.domain.model.TransactionType
import com.bahikhata.app.feature.ledger.LedgerViewModel
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Test

class TotalsAndFiltersTest {

    private fun account(rel: RelationshipType, opening: Long) = Account(
        id = 1, uuid = UUID.randomUUID().toString(), businessId = 1,
        name = "A", relationshipType = rel, openingBalance = Money(opening)
    )

    @Test
    fun advancesCountOnTheOtherSide() {
        val summaries = listOf(
            // customer owes 1,000
            AccountingEngine.summarize(account(RelationshipType.CUSTOMER_RECEIVABLE, 1_000_00), emptyList()),
            // customer paid an advance of 200: we owe them
            AccountingEngine.summarize(account(RelationshipType.CUSTOMER_RECEIVABLE, -200_00), emptyList()),
            // we owe supplier 500
            AccountingEngine.summarize(account(RelationshipType.SUPPLIER_PAYABLE, 500_00), emptyList()),
            // supplier owes us 50 (overpaid)
            AccountingEngine.summarize(account(RelationshipType.SUPPLIER_PAYABLE, -50_00), emptyList())
        )
        val (receivable, payable) = AccountingEngine.totals(summaries)
        assertEquals(Money(1_050_00), receivable)
        assertEquals(Money(700_00), payable)
    }

    @Test
    fun invoiceChargeRaisesReceivableAndPaymentSettlesIt() {
        val acc = account(RelationshipType.CUSTOMER_RECEIVABLE, 0)
        fun tx(id: Long, type: TransactionType, amount: Long) = LedgerTransaction(
            id = id, uuid = "u$id", businessId = 1, accountId = 1, type = type,
            amount = Money(amount), paymentMode = PaymentMode.CASH, transactionDate = id
        )
        val charge = tx(1, TransactionType.ADJUSTMENT, 1_180_00)
        assertEquals(Money(1_180_00), AccountingEngine.summarize(acc, listOf(charge)).closingBalance)
        val paid = tx(2, TransactionType.RECEIVED, 1_180_00)
        assertEquals(Money.ZERO, AccountingEngine.summarize(acc, listOf(charge, paid)).closingBalance)
    }

    @Test
    fun toDateFilterIncludesTheWholeDay() {
        val day = DateUtils.startOfDay(System.currentTimeMillis())
        val lateEvening = day + 23L * 3_600_000L
        val row = AccountingEngine.buildLedger(
            Money.ZERO,
            listOf(
                LedgerTransaction(
                    id = 1, uuid = "x", businessId = 1, accountId = 1,
                    type = TransactionType.RECEIVED, amount = Money(100),
                    paymentMode = PaymentMode.CASH, transactionDate = lateEvening
                )
            ),
            RelationshipType.CUSTOMER_RECEIVABLE
        )
        // "To" picked as that date (any time of day) keeps the evening entry.
        assertEquals(1, LedgerViewModel.filterRows(row, "", day, day).size)
        assertEquals(DateUtils.endOfDay(day), DateUtils.endOfDay(lateEvening))
    }
}
