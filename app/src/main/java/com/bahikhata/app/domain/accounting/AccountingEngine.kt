package com.bahikhata.app.domain.accounting

import com.bahikhata.app.core.util.DateUtils
import com.bahikhata.app.core.util.Money
import com.bahikhata.app.domain.model.Account
import com.bahikhata.app.domain.model.AccountSummary
import com.bahikhata.app.domain.model.LedgerRow
import com.bahikhata.app.domain.model.LedgerTransaction
import com.bahikhata.app.domain.model.PaymentMode
import com.bahikhata.app.domain.model.RelationshipType
import com.bahikhata.app.domain.model.ReportBucket
import com.bahikhata.app.domain.model.TransactionType
import java.util.Calendar

/**
 * Centralized financial calculation engine.
 *
 * Balance convention: positive balance = counterparty owes the business
 * (receivable); negative balance = business owes the counterparty (payable).
 */
object AccountingEngine {

    /**
     * Applies a single transaction to a running balance.
     *
     * Verified against the blueprint acceptance table:
     * - RECEIVED always reduces the outstanding (customer pays us, or a
     *   supplier refund/return settles what we owe).
     * - PAID increases a receivable (advance/refund to the counterparty) and
     *   reduces a payable (we paid what we owed).
     * - ADJUSTMENT/REVERSAL add to a receivable and reduce a payable; true
     *   reversals are written as inverse-type contra entries (see
     *   TransactionRepositoryImpl.reverseTransaction), so REVERSAL here only
     *   covers manual adjustment-style rows.
     */
    fun applyTransaction(
        balance: Money,
        type: TransactionType,
        amount: Money,
        relationship: RelationshipType
    ): Money = when (type) {
        TransactionType.OPENING_BALANCE -> balance + amount
        TransactionType.RECEIVED -> balance - amount
        TransactionType.PAID ->
            if (relationship.isReceivable) balance + amount else balance - amount
        TransactionType.ADJUSTMENT ->
            if (relationship.isReceivable) balance + amount else balance - amount
        TransactionType.REVERSAL ->
            if (relationship.isReceivable) balance + amount else balance - amount
        // A credit note is the mirror of an invoice charge (ADJUSTMENT).
        TransactionType.CREDIT_NOTE ->
            if (relationship.isReceivable) balance - amount else balance + amount
    }

    /**
     * Effect of one row, resolving REVERSAL references. The original is
     * marked skipped when reversed, so a linked REVERSAL row is a pure
     * audit entry (no balance effect). If the original is still active in
     * this computation, the reversal applies the exact negation of the
     * original's effect — correct for every relationship type. Unlinked
     * REVERSAL rows fall back to the plain type rule.
     */
    private fun applyRow(
        balance: Money,
        tx: LedgerTransaction,
        byId: Map<Long, LedgerTransaction>,
        relationship: RelationshipType
    ): Money {
        val originalId = tx.reversesTransactionId
        if (tx.type == TransactionType.REVERSAL && originalId != null) {
            val original = byId[originalId]
            if (original != null && original.id != tx.id && !original.isReversed) {
                val delta = applyTransaction(
                    Money.ZERO, original.type, original.amount, relationship
                )
                return balance - delta
            }
            return balance
        }
        return applyTransaction(balance, tx.type, tx.amount, relationship)
    }

    /**
     * Computes the closing balance for an account from its opening balance
     * and all non-reversed transactions, in deterministic order
     * (transactionDate, createdAt, id).
     */
    fun closingBalance(
        openingBalance: Money,
        transactions: List<LedgerTransaction>,
        relationship: RelationshipType
    ): Money {
        val byId = transactions.associateBy { it.id }
        var balance = openingBalance
        for (tx in ordered(transactions)) {
            if (tx.isReversed) continue
            balance = applyRow(balance, tx, byId, relationship)
        }
        return balance
    }

    /**
     * Summary of one account from its FULL history (reversed rows included;
     * closingBalance skips them itself but resolves REVERSAL references).
     */
    fun summarize(account: Account, transactions: List<LedgerTransaction>): AccountSummary {
        val active = transactions.filter { !it.isReversed }
        val received = active.filter { it.type == TransactionType.RECEIVED }
            .fold(Money.ZERO) { acc, tx -> acc + tx.amount }
        val paid = active.filter { it.type == TransactionType.PAID }
            .fold(Money.ZERO) { acc, tx -> acc + tx.amount }
        return AccountSummary(
            account = account,
            closingBalance = closingBalance(
                account.openingBalance, transactions, account.relationshipType
            ),
            totalReceived = received,
            totalPaid = paid,
            lastTransactionDate = active.maxOfOrNull { it.transactionDate }
        )
    }

    /**
     * Splits closing balances into what others owe us and what we owe,
     * honouring advances (a customer with a negative balance is a payable,
     * a supplier with a negative balance is a receivable).
     */
    fun totals(summaries: List<AccountSummary>): Pair<Money, Money> {
        var receivable = Money.ZERO
        var payable = Money.ZERO
        for (s in summaries) {
            when (directionOf(s.account.relationshipType, s.closingBalance)) {
                BalanceDirection.RECEIVABLE -> receivable += s.closingBalance.abs()
                BalanceDirection.PAYABLE -> payable += s.closingBalance.abs()
                BalanceDirection.SETTLED -> Unit
            }
        }
        return receivable to payable
    }

    /** Builds ledger rows with running balances, debit and credit mapping. */
    fun buildLedger(
        openingBalance: Money,
        transactions: List<LedgerTransaction>,
        relationship: RelationshipType
    ): List<LedgerRow> {
        val byId = transactions.associateBy { it.id }
        var balance = openingBalance
        return ordered(transactions).map { tx ->
            if (!tx.isReversed) {
                balance = applyRow(balance, tx, byId, relationship)
            }
            val (debit, credit) = mapDebitCredit(tx, relationship)
            LedgerRow(
                transaction = tx,
                runningBalance = balance,
                debit = debit,
                credit = credit
            )
        }
    }

    /** User-facing meaning of a closing balance for an account. */
    enum class BalanceDirection {
        RECEIVABLE,
        PAYABLE,
        SETTLED
    }

    /**
     * Resolves what a closing balance means to the user. Positive is
     * counterparty-owes-us on receivable accounts and we-owe on payable
     * accounts; zero is always settled.
     */
    fun directionOf(
        relationship: RelationshipType,
        closing: Money
    ): BalanceDirection = when {
        closing.isZero() -> BalanceDirection.SETTLED
        relationship.isReceivable ->
            if (closing.isPositive()) BalanceDirection.RECEIVABLE
            else BalanceDirection.PAYABLE
        else ->
            if (closing.isPositive()) BalanceDirection.PAYABLE
            else BalanceDirection.RECEIVABLE
    }

    /**
     * Debit/credit presentation from the business's books perspective.
     * Receivable (asset) accounts: money paid out is a debit, money
     * received is a credit. Payable (liability) accounts: money paid is a
     * debit (liability down), money received/refund is a credit
     * (liability up). Each relationship maps its columns explicitly so the
     * convention is never ambiguous in the UI.
     */
    fun mapDebitCredit(
        tx: LedgerTransaction,
        relationship: RelationshipType
    ): Pair<Money, Money> {
        val zero = Money.ZERO
        return when (tx.type) {
            TransactionType.RECEIVED -> zero to tx.amount
            TransactionType.PAID -> tx.amount to zero
            TransactionType.OPENING_BALANCE ->
                if (relationship.isReceivable) tx.amount to zero else zero to tx.amount
            TransactionType.ADJUSTMENT ->
                if (relationship.isReceivable) tx.amount to zero else zero to tx.amount
            TransactionType.REVERSAL ->
                if (relationship.isReceivable) zero to tx.amount else tx.amount to zero
            TransactionType.CREDIT_NOTE ->
                if (relationship.isReceivable) zero to tx.amount else tx.amount to zero
        }
    }

    /** Deterministic transaction ordering: date, creation time, stable id. */
    fun ordered(transactions: List<LedgerTransaction>): List<LedgerTransaction> =
        transactions.sortedWith(
            compareBy(
                { it.transactionDate },
                { it.createdAt },
                { it.id }
            )
        )

    /**
     * Groups pre-filtered transactions into chart buckets. Granularity
     * follows the span: daily (<=16d), weekly (<=100d), monthly (<=730d),
     * quarterly beyond that. Only RECEIVED/PAID rows contribute, matching
     * report totals.
     */
    fun bucketize(
        transactions: List<LedgerTransaction>,
        from: Long,
        to: Long
    ): List<ReportBucket> {
        if (transactions.isEmpty()) return emptyList()
        val spanDays = ((to - from) / 86_400_000L).coerceAtLeast(1)
        val dayStart = DateUtils.startOfDay(from)
        data class Acc(var received: Long, var paid: Long)
        val groups = linkedMapOf<Long, Acc>()
        val keys = linkedMapOf<Long, String>()
        val cal = Calendar.getInstance()

        fun bucketKey(date: Long): Long {
            val start = DateUtils.startOfDay(date)
            return when {
                spanDays <= 16 -> start
                spanDays <= 100 -> {
                    val week = ((start - dayStart) / (7 * 86_400_000L)).coerceAtLeast(0)
                    dayStart + week * 7 * 86_400_000L
                }
                spanDays <= 730 -> {
                    cal.timeInMillis = start
                    cal.set(Calendar.DAY_OF_MONTH, 1)
                    cal.set(Calendar.HOUR_OF_DAY, 0)
                    cal.set(Calendar.MINUTE, 0)
                    cal.set(Calendar.SECOND, 0)
                    cal.set(Calendar.MILLISECOND, 0)
                    cal.timeInMillis
                }
                else -> {
                    cal.timeInMillis = start
                    val year = cal.get(Calendar.YEAR)
                    val quarter = cal.get(Calendar.MONTH) / 3
                    cal.clear()
                    cal.set(year, quarter * 3, 1)
                    cal.timeInMillis
                }
            }
        }

        for (tx in transactions) {
            val key = bucketKey(tx.transactionDate)
            val acc = groups.getOrPut(key) { Acc(0L, 0L) }
            when (tx.type) {
                TransactionType.RECEIVED ->
                    acc.received = Math.addExact(acc.received, tx.amount.paise)
                TransactionType.PAID ->
                    acc.paid = Math.addExact(acc.paid, tx.amount.paise)
                else -> Unit
            }
            if (keys[key] == null) {
                keys[key] = when {
                    spanDays <= 100 ->
                        DateUtils.formatDay(key)
                    spanDays <= 730 ->
                        DateUtils.formatMonthYear(key)
                    else -> {
                        cal.timeInMillis = key
                        val quarter = cal.get(Calendar.MONTH) / 3 + 1
                        val year = cal.get(Calendar.YEAR) % 100
                        "Q$quarter $year"
                    }
                }
            }
        }
        return groups.keys.sorted().map { key ->
            val acc = groups.getValue(key)
            ReportBucket(
                key = key,
                label = keys.getValue(key),
                received = Money(acc.received),
                paid = Money(acc.paid)
            )
        }
    }

    fun validateAmount(amount: Money): Boolean = amount.paise > 0

    fun validatePhone(phone: String?): Boolean {
        if (phone.isNullOrBlank()) return true
        val digits = phone.filter { it.isDigit() }
        return digits.length in 7..15
    }

    fun validatePaymentMode(name: String): Boolean =
        PaymentMode.values().any { it.name == name }
}
