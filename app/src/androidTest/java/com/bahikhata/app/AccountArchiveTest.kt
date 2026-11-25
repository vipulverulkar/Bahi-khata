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
 * Archiving hides accounts from active lists but preserves their
 * financial history — the blueprint's safeguard against data loss.
 */
@RunWith(AndroidJUnit4::class)
class AccountArchiveTest {

    private lateinit var db: BahiKhataDatabase
    private lateinit var accounts: AccountRepository
    private lateinit var transactions: TransactionRepository
    private lateinit var businesses: BusinessRepository
    private var businessId: Long = 0L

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

    private suspend fun setupBusiness() {
        val result = businesses.saveBusiness(
            Business(
                uuid = UUID.randomUUID().toString(),
                userId = 0L,
                name = "Archive Shop",
                mode = BusinessMode.BUSINESS
            )
        )
        businessId = (result as Result.Success).data
    }

    private suspend fun newAccount(businessId: Long, name: String): Long {
        val result = accounts.saveAccount(
            Account(
                uuid = UUID.randomUUID().toString(),
                businessId = businessId,
                name = name,
                relationshipType = RelationshipType.CUSTOMER_RECEIVABLE,
                openingBalance = Money(5_000_00)
            )
        )
        return (result as Result.Success).data
    }

    @Test
    fun archiveHidesAccountButPreservesHistory(): Unit = runBlocking {
        setupBusiness()
        val accountId = newAccount(businessId, "Archived Customer")
        val recorded = transactions.recordTransaction(
            LedgerTransaction(
                uuid = UUID.randomUUID().toString(),
                businessId = businessId,
                accountId = accountId,
                type = TransactionType.RECEIVED,
                amount = Money(2_000_00),
                paymentMode = PaymentMode.CASH,
                transactionDate = System.currentTimeMillis(),
                idempotencyKey = UUID.randomUUID().toString()
            )
        )
        assertTrue(recorded is Result.Success)

        val archived = accounts.archiveAccount(accountId)
        assertTrue(archived is Result.Success)

        // Hidden from the active list...
        val active = db.accountDao().listActiveByBusiness(businessId)
        assertTrue(active.none { it.id == accountId })

        // ...but the history is intact and still reconciles.
        assertEquals(1, db.accountDao().transactionCount(accountId))
        val ledger = transactions.ledger(accountId) as Result.Success
        assertEquals(1, ledger.data.size)
        val closing = ledger.data.last().runningBalance
        assertEquals(Money(3_000_00), closing)
    }

    @Test
    fun archiveEmptyAccount(): Unit = runBlocking {
        setupBusiness()
        val accountId = newAccount(businessId, "Empty Customer")
        val archived = accounts.archiveAccount(accountId)
        assertTrue(archived is Result.Success)
        val active = db.accountDao().listActiveByBusiness(businessId)
        assertTrue(active.none { it.id == accountId })
    }
}
