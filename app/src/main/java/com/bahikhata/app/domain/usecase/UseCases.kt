package com.bahikhata.app.domain.usecase

import com.bahikhata.app.core.common.Result
import com.bahikhata.app.core.util.Money
import com.bahikhata.app.domain.accounting.AccountingEngine
import com.bahikhata.app.domain.model.DashboardSummary
import com.bahikhata.app.domain.model.InvoiceItem
import com.bahikhata.app.domain.model.LedgerRow
import com.bahikhata.app.domain.repository.InvoiceRepository
import com.bahikhata.app.domain.model.LedgerTransaction
import com.bahikhata.app.domain.model.PaymentMode
import com.bahikhata.app.domain.model.RelationshipType
import com.bahikhata.app.domain.model.TransactionType
import com.bahikhata.app.domain.repository.AccountRepository
import com.bahikhata.app.domain.repository.TransactionRepository
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.first

class RecordTransactionUseCase @Inject constructor(
    private val transactions: TransactionRepository
) {
    suspend operator fun invoke(
        businessId: Long,
        accountId: Long,
        type: TransactionType,
        amount: Money,
        paymentMode: PaymentMode,
        transactionDate: Long = System.currentTimeMillis(),
        description: String? = null,
        referenceNumber: String? = null,
        notes: String? = null
    ): Result<Long> {
        if (!AccountingEngine.validateAmount(amount)) {
            return Result.Error("Transaction amount must be greater than zero")
        }
        return transactions.recordTransaction(
            LedgerTransaction(
                uuid = UUID.randomUUID().toString(),
                businessId = businessId,
                accountId = accountId,
                type = type,
                amount = amount,
                paymentMode = paymentMode,
                transactionDate = transactionDate,
                referenceNumber = referenceNumber?.takeIf { it.isNotBlank() },
                description = description?.takeIf { it.isNotBlank() },
                notes = notes?.takeIf { it.isNotBlank() },
                idempotencyKey = UUID.randomUUID().toString()
            )
        )
    }
}

class ReverseTransactionUseCase @Inject constructor(
    private val transactions: TransactionRepository
) {
    suspend operator fun invoke(transactionId: Long, reason: String? = null): Result<Long> =
        transactions.reverseTransaction(transactionId, reason)
}

class CreateInvoiceUseCase @Inject constructor(
    private val invoices: InvoiceRepository
) {
    suspend operator fun invoke(
        businessId: Long,
        accountId: Long?,
        issueDate: Long,
        dueDate: Long?,
        placeOfSupply: String?,
        isInterState: Boolean,
        notes: String?,
        items: List<InvoiceItem>
    ): Result<Long> = invoices.createInvoice(
        businessId, accountId, issueDate, dueDate, placeOfSupply,
        isInterState, notes, items
    )
}

class EditTransactionUseCase @Inject constructor(
    private val transactions: TransactionRepository
) {
    suspend operator fun invoke(
        transactionId: Long,
        amount: Money,
        type: TransactionType,
        paymentMode: PaymentMode,
        transactionDate: Long,
        description: String?,
        referenceNumber: String?,
        notes: String?,
        reason: String?
    ): Result<Unit> {
        if (!AccountingEngine.validateAmount(amount)) {
            return Result.Error("Transaction amount must be greater than zero")
        }
        return transactions.editTransaction(
            transactionId, amount, type, paymentMode, transactionDate,
            description, referenceNumber, notes, reason
        )
    }
}

class GetLedgerUseCase @Inject constructor(
    private val transactions: TransactionRepository
) {
    suspend operator fun invoke(accountId: Long): Result<List<LedgerRow>> =
        transactions.ledger(accountId)
}

class GetDashboardSummaryUseCase @Inject constructor(
    private val accounts: AccountRepository,
    private val transactions: TransactionRepository
) {
    suspend operator fun invoke(businessId: Long, todayStart: Long, todayEnd: Long): DashboardSummary {
        val accountList = accounts.observeAccounts(businessId).first()
        var receivable = Money.ZERO
        var payable = Money.ZERO
        for (account in accountList) {
            val summary = accounts.accountSummary(account.id)
            val closing = (summary as? Result.Success)?.data?.closingBalance ?: Money.ZERO
            if (account.relationshipType.isReceivable) {
                if (closing.isPositive()) receivable += closing
            } else {
                if (closing.isPositive()) payable += closing
            }
        }
        val today = transactions.transactionsInRange(businessId, todayStart, todayEnd)
            .filter { !it.isReversed }
        val received = today.filter { it.type == TransactionType.RECEIVED }
            .fold(Money.ZERO) { acc, tx -> acc + tx.amount }
        val paid = today.filter { it.type == TransactionType.PAID }
            .fold(Money.ZERO) { acc, tx -> acc + tx.amount }
        return DashboardSummary(
            totalReceivable = receivable,
            totalPayable = payable,
            netBalance = receivable - payable,
            customerCount = accountList.count {
                it.relationshipType == RelationshipType.CUSTOMER_RECEIVABLE
            },
            supplierCount = accountList.count {
                it.relationshipType == RelationshipType.SUPPLIER_PAYABLE
            },
            todayReceived = received,
            todayPaid = paid
        )
    }
}
