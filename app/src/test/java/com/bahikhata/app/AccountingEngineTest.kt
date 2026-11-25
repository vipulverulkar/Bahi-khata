package com.bahikhata.app

import com.bahikhata.app.core.util.Money
import com.bahikhata.app.domain.accounting.AccountingEngine
import com.bahikhata.app.domain.model.LedgerTransaction
import com.bahikhata.app.domain.model.PaymentMode
import com.bahikhata.app.domain.model.RelationshipType
import com.bahikhata.app.domain.model.TransactionType
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountingEngineTest {

    private fun tx(
        id: Long,
        type: TransactionType,
        paise: Long,
        date: Long = 1_000L + id,
        reversed: Boolean = false
    ) = LedgerTransaction(
        id = id,
        uuid = UUID.randomUUID().toString(),
        businessId = 1L,
        accountId = 1L,
        type = type,
        amount = Money(paise),
        paymentMode = PaymentMode.CASH,
        transactionDate = date,
        isReversed = reversed
    )

    @Test
    fun `customer acceptance case from blueprint`() {
        // Opening 5,000; received 2,000; paid 500 -> 3,500 receivable.
        val closing = AccountingEngine.closingBalance(
            Money(5_000_00),
            listOf(tx(1, TransactionType.RECEIVED, 2_000_00), tx(2, TransactionType.PAID, 500_00)),
            RelationshipType.CUSTOMER_RECEIVABLE
        )
        assertEquals(Money(3_500_00), closing)
    }

    @Test
    fun `supplier acceptance case from blueprint`() {
        // Opening payable 10,000; paid 4,000; refund 500 -> 5,500 payable.
        val closing = AccountingEngine.closingBalance(
            Money(10_000_00),
            listOf(tx(1, TransactionType.PAID, 4_000_00), tx(2, TransactionType.RECEIVED, 500_00)),
            RelationshipType.SUPPLIER_PAYABLE
        )
        assertEquals(Money(5_500_00), closing)
    }

    @Test
    fun `personal lent and borrowed cases`() {
        val lent = AccountingEngine.closingBalance(
            Money(5_000_00),
            listOf(tx(1, TransactionType.RECEIVED, 2_000_00)),
            RelationshipType.PERSONAL_LENT
        )
        assertEquals(Money(3_000_00), lent)

        val borrowed = AccountingEngine.closingBalance(
            Money(5_000_00),
            listOf(tx(1, TransactionType.PAID, 2_000_00)),
            RelationshipType.PERSONAL_BORROWED
        )
        assertEquals(Money(3_000_00), borrowed)
    }

    @Test
    fun `reversed transactions are skipped`() {
        val closing = AccountingEngine.closingBalance(
            Money(5_000_00),
            listOf(tx(1, TransactionType.RECEIVED, 2_000_00, reversed = true)),
            RelationshipType.CUSTOMER_RECEIVABLE
        )
        assertEquals(Money(5_000_00), closing)
    }

    @Test
    fun `running balances accumulate in deterministic order`() {
        val rows = AccountingEngine.buildLedger(
            Money(5_000_00),
            listOf(
                tx(2, TransactionType.RECEIVED, 2_000_00, date = 2_000L),
                tx(1, TransactionType.PAID, 500_00, date = 1_000L)
            ),
            RelationshipType.CUSTOMER_RECEIVABLE
        )
        assertEquals(2, rows.size)
        // Ordered by date: PAID first.
        assertEquals(Money(5_500_00), rows[0].runningBalance)
        assertEquals(Money(3_500_00), rows[1].runningBalance)
    }

    private fun reversal(
        id: Long,
        originalId: Long,
        paise: Long,
        date: Long = 9_000L + id
    ) = tx(id, TransactionType.REVERSAL, paise, date = date)
        .copy(reversesTransactionId = originalId)

    @Test
    fun `linked reversal exactly undoes the original`() {
        // Customer pays 2,000 (5,000 -> 3,000), then the payment is reversed
        // and the original is skipped: balance returns to 5,000.
        val closing = AccountingEngine.closingBalance(
            Money(5_000_00),
            listOf(
                tx(1, TransactionType.RECEIVED, 2_000_00, reversed = true),
                reversal(2, 1, 2_000_00)
            ),
            RelationshipType.CUSTOMER_RECEIVABLE
        )
        assertEquals(Money(5_000_00), closing)

        // Supplier is paid 4,000 (10,000 -> 6,000), then the payment is
        // reversed: balance returns to 10,000. A plain inverse-type contra
        // entry would wrongly reduce the payable here, which is why
        // reversals carry an explicit link to their original.
        val supplierClosing = AccountingEngine.closingBalance(
            Money(10_000_00),
            listOf(
                tx(1, TransactionType.PAID, 4_000_00, reversed = true),
                reversal(2, 1, 4_000_00)
            ),
            RelationshipType.SUPPLIER_PAYABLE
        )
        assertEquals(Money(10_000_00), supplierClosing)
    }

    @Test
    fun `debit credit mapping is explicit per type`() {
        val (debit, credit) = AccountingEngine.mapDebitCredit(
            tx(1, TransactionType.RECEIVED, 100_00),
            RelationshipType.CUSTOMER_RECEIVABLE
        )
        assertEquals(Money.ZERO, debit)
        assertEquals(Money(100_00), credit)

        val (debit2, credit2) = AccountingEngine.mapDebitCredit(
            tx(1, TransactionType.PAID, 100_00),
            RelationshipType.SUPPLIER_PAYABLE
        )
        assertEquals(Money(100_00), debit2)
        assertEquals(Money.ZERO, credit2)
    }

    private fun dayTx(
        id: Long,
        type: TransactionType,
        paise: Long,
        dayOffset: Long,
        base: Long = 1_700_000_000_000L
    ): LedgerTransaction {
        val day = com.bahikhata.app.core.util.DateUtils.startOfDay(base) +
            dayOffset * 86_400_000L + 3_600_000L
        return tx(id, type, paise, date = day)
    }

    @Test
    fun `bucketize groups daily for short spans`() {
        val from = com.bahikhata.app.core.util.DateUtils.startOfDay(1_700_000_000_000L)
        val to = from + 10L * 86_400_000L
        val buckets = AccountingEngine.bucketize(
            listOf(
                dayTx(1, TransactionType.RECEIVED, 1_000_00, 0, from),
                dayTx(2, TransactionType.RECEIVED, 500_00, 0, from),
                dayTx(3, TransactionType.PAID, 200_00, 2, from)
            ),
            from, to
        )
        assertEquals(2, buckets.size)
        assertEquals(Money(1_500_00), buckets[0].received)
        assertEquals(Money.ZERO, buckets[0].paid)
        assertEquals(Money(200_00), buckets[1].paid)
        assertTrue(buckets[0].key < buckets[1].key)
        assertTrue(buckets[0].label.isNotBlank())
    }

    @Test
    fun `bucketize groups weekly for medium spans`() {
        val from = com.bahikhata.app.core.util.DateUtils.startOfDay(1_700_000_000_000L)
        val to = from + 60L * 86_400_000L
        val buckets = AccountingEngine.bucketize(
            listOf(
                dayTx(1, TransactionType.RECEIVED, 1_000_00, 0, from),
                dayTx(2, TransactionType.PAID, 400_00, 6, from),
                dayTx(3, TransactionType.RECEIVED, 700_00, 8, from)
            ),
            from, to
        )
        assertEquals(2, buckets.size)
        assertEquals(Money(1_000_00), buckets[0].received)
        assertEquals(Money(400_00), buckets[0].paid)
        assertEquals(Money(700_00), buckets[1].received)
    }

    @Test
    fun `bucketize ignores non cash-flow types and empty input`() {
        assertTrue(AccountingEngine.bucketize(emptyList(), 0L, 1L).isEmpty())
        val from = com.bahikhata.app.core.util.DateUtils.startOfDay(1_700_000_000_000L)
        val buckets = AccountingEngine.bucketize(
            listOf(dayTx(1, TransactionType.ADJUSTMENT, 9_999_00, 0, from)),
            from, from + 5L * 86_400_000L
        )
        assertEquals(1, buckets.size)
        assertEquals(Money.ZERO, buckets[0].received)
        assertEquals(Money.ZERO, buckets[0].paid)
    }

    @Test
    fun `direction labels follow sign and relationship`() {
        assertEquals(
            AccountingEngine.BalanceDirection.RECEIVABLE,
            AccountingEngine.directionOf(RelationshipType.CUSTOMER_RECEIVABLE, Money(100_00))
        )
        assertEquals(
            AccountingEngine.BalanceDirection.PAYABLE,
            AccountingEngine.directionOf(RelationshipType.SUPPLIER_PAYABLE, Money(100_00))
        )
        // Overpaid supplier: negative payable reads as receivable.
        assertEquals(
            AccountingEngine.BalanceDirection.RECEIVABLE,
            AccountingEngine.directionOf(RelationshipType.SUPPLIER_PAYABLE, Money(-100_00))
        )
        // Over-collected customer: negative receivable reads as payable.
        assertEquals(
            AccountingEngine.BalanceDirection.PAYABLE,
            AccountingEngine.directionOf(RelationshipType.CUSTOMER_RECEIVABLE, Money(-100_00))
        )
        assertEquals(
            AccountingEngine.BalanceDirection.SETTLED,
            AccountingEngine.directionOf(RelationshipType.CUSTOMER_RECEIVABLE, Money.ZERO)
        )
        assertEquals(
            AccountingEngine.BalanceDirection.SETTLED,
            AccountingEngine.directionOf(RelationshipType.SUPPLIER_PAYABLE, Money.ZERO)
        )
    }

    @Test
    fun `validation helpers`() {
        assertTrue(AccountingEngine.validateAmount(Money(1)))
        assertFalse(AccountingEngine.validateAmount(Money.ZERO))
        assertTrue(AccountingEngine.validatePhone("+91 98765 43210"))
        assertFalse(AccountingEngine.validatePhone("123"))
        assertTrue(AccountingEngine.validatePaymentMode("UPI"))
        assertFalse(AccountingEngine.validatePaymentMode("BITCOIN"))
    }
}
