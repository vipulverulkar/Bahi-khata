package com.bahikhata.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.bahikhata.app.core.common.Result
import com.bahikhata.app.core.database.BahiKhataDatabase
import com.bahikhata.app.core.util.Money
import com.bahikhata.app.data.repository.AccountRepositoryImpl
import com.bahikhata.app.data.repository.BusinessRepositoryImpl
import com.bahikhata.app.data.repository.TransactionRepositoryImpl
import com.bahikhata.app.domain.model.Account
import com.bahikhata.app.domain.model.Business
import com.bahikhata.app.domain.model.BusinessMode
import com.bahikhata.app.domain.model.LedgerTransaction
import com.bahikhata.app.domain.model.PaymentMode
import com.bahikhata.app.domain.model.RelationshipType
import com.bahikhata.app.domain.model.TransactionType
import com.bahikhata.app.domain.repository.AccountRepository
import com.bahikhata.app.domain.repository.BusinessRepository
import com.bahikhata.app.domain.repository.TransactionRepository
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Database + repository integration tests, run on-device.
 * Covers audited edit, reversal restore, idempotency and the
 * business-isolation guarantee.
 */
@RunWith(AndroidJUnit4::class)
class TransactionEditIsolationTest {

    private lateinit var db: BahiKhataDatabase
    private lateinit var accounts: AccountRepository
    private lateinit var transactions: TransactionRepository
    private lateinit var businesses: BusinessRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, BahiKhataDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        accounts = AccountRepositoryImpl(db)
        transactions = TransactionRepositoryImpl(db)
        businesses = BusinessRepositoryImpl(db)
    }

    @After
    fun teardown() {
        db.close()
    }

    private suspend fun newBusiness(name: String): Long {
        val result = businesses.saveBusiness(
            Business(
                uuid = UUID.randomUUID().toString(),
                userId = 0L,
                name = name,
                mode = BusinessMode.BUSINESS
            )
        )
        return (result as Result.Success).data
    }

    private suspend fun newAccount(
        businessId: Long,
        name: String,
        openingPaise: Long = 5_000_00
    ): Long {
        val result = accounts.saveAccount(
            Account(
                uuid = UUID.randomUUID().toString(),
                businessId = businessId,
                name = name,
                relationshipType = RelationshipType.CUSTOMER_RECEIVABLE,
                openingBalance = Money(openingPaise)
            )
        )
        return (result as Result.Success).data
    }

    private suspend fun record(
        businessId: Long,
        accountId: Long,
        type: TransactionType,
        paise: Long
    ): Long {
        val result = transactions.recordTransaction(
            LedgerTransaction(
                uuid = UUID.randomUUID().toString(),
                businessId = businessId,
                accountId = accountId,
                type = type,
                amount = Money(paise),
                paymentMode = PaymentMode.CASH,
                transactionDate = System.currentTimeMillis(),
                idempotencyKey = UUID.randomUUID().toString()
            )
        )
        return (result as Result.Success).data
    }

    private suspend fun closing(accountId: Long): Money {
        val summary = accounts.accountSummary(accountId) as Result.Success
        return summary.data.closingBalance
    }

    @Test
    fun editRecalculatesBalanceAndWritesAudit(): Unit = runBlocking {
        val businessId = newBusiness("Edit Shop")
        val accountId = newAccount(businessId, "Ramesh")
        val txId = record(businessId, accountId, TransactionType.RECEIVED, 2_000_00)
        assertEquals(Money(3_000_00), closing(accountId))

        val edited = transactions.editTransaction(
            transactionId = txId,
            amount = Money(1_500_00),
            type = TransactionType.RECEIVED,
            paymentMode = PaymentMode.UPI,
            transactionDate = System.currentTimeMillis(),
            description = "corrected",
            referenceNumber = null,
            notes = null,
            reason = "wrong amount entered"
        )
        assertTrue(edited is Result.Success)
        assertEquals(Money(3_500_00), closing(accountId))

        val stored = transactions.getTransaction(txId)!!
        assertEquals(2, stored.version)
        assertEquals(PaymentMode.UPI, stored.paymentMode)
        val audit = db.auditLogDao().recentByBusiness(businessId)
        assertTrue(audit.any { it.action == "EDIT_TRANSACTION" && it.transactionId == txId })
    }

    @Test
    fun reverseRestoresOpeningAndSecondReverseFails(): Unit = runBlocking {
        val businessId = newBusiness("Reverse Shop")
        val accountId = newAccount(businessId, "Suresh")
        val txId = record(businessId, accountId, TransactionType.RECEIVED, 2_000_00)
        assertEquals(Money(3_000_00), closing(accountId))

        val reversed = transactions.reverseTransaction(txId, "duplicate entry")
        assertTrue(reversed is Result.Success)
        assertEquals(Money(5_000_00), closing(accountId))

        val again = transactions.reverseTransaction(txId, null)
        assertTrue(again is Result.Error)
    }

    @Test
    fun recordEditReverseEnqueueOutbox(): Unit = runBlocking {
        val businessId = newBusiness("Outbox Shop")
        val accountId = newAccount(businessId, "Outbox Cust")
        // Business CREATE + account CREATE already captured.
        assertEquals(2, db.syncDao().countByBusiness(businessId))

        val txId = record(businessId, accountId, TransactionType.RECEIVED, 1_000_00)
        transactions.editTransaction(
            txId, Money(1_500_00), TransactionType.RECEIVED, PaymentMode.CASH,
            System.currentTimeMillis(), null, null, null, null
        )
        transactions.reverseTransaction(txId, null)

        val events = db.syncDao().pending(10)
        val ops = events.map { it.operation to it.entityType }.toSet()
        assertTrue(ops.contains("CREATE" to "ACCOUNT"))
        assertTrue(ops.contains("CREATE" to "TRANSACTION"))
        assertTrue(ops.contains("UPDATE" to "TRANSACTION"))
        assertTrue(ops.contains("REVERSE" to "TRANSACTION"))
        assertTrue(events.all { it.businessId == businessId })
    }

    @Test
    fun editRejectsZeroAmountAndMissingRows(): Unit = runBlocking {
        val businessId = newBusiness("Validation Shop")
        val accountId = newAccount(businessId, "Kiran")
        val txId = record(businessId, accountId, TransactionType.RECEIVED, 1_000_00)

        val zero = transactions.editTransaction(
            txId, Money.ZERO, TransactionType.RECEIVED, PaymentMode.CASH,
            System.currentTimeMillis(), null, null, null, null
        )
        assertTrue(zero is Result.Error)

        val missing = transactions.editTransaction(
            999_999L, Money(100_00), TransactionType.RECEIVED, PaymentMode.CASH,
            System.currentTimeMillis(), null, null, null, null
        )
        assertTrue(missing is Result.Error)

        // Balance untouched by the failed edits.
        assertEquals(Money(4_000_00), closing(accountId))
    }

    @Test
    fun crossBusinessWriteAndBusinessDataIsolation(): Unit = runBlocking {
        val shopA = newBusiness("Shop A")
        val shopB = newBusiness("Shop B")
        val accountA = newAccount(shopA, "Shared Name")
        newAccount(shopB, "Shared Name")

        // A transaction stamped with B but pointing at A's account is rejected.
        val cross = transactions.recordTransaction(
            LedgerTransaction(
                uuid = UUID.randomUUID().toString(),
                businessId = shopB,
                accountId = accountA,
                type = TransactionType.RECEIVED,
                amount = Money(1_000_00),
                paymentMode = PaymentMode.CASH,
                transactionDate = System.currentTimeMillis()
            )
        )
        assertTrue(cross is Result.Error)

        // Same-name accounts in different businesses stay independent.
        val listA = db.accountDao().listActiveByBusiness(shopA)
        val listB = db.accountDao().listActiveByBusiness(shopB)
        assertEquals(1, listA.size)
        assertEquals(1, listB.size)
        assertTrue(listA[0].id != listB[0].id)
    }
}
