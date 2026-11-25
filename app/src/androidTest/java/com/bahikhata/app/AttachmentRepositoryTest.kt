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
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Attachment row lifecycle: attach, observe, remove (row + file).
 * File capture itself (camera/gallery) is a UI concern covered by
 * manual testing — the repository contract is what these tests pin.
 */
@RunWith(AndroidJUnit4::class)
class AttachmentRepositoryTest {

    private lateinit var db: BahiKhataDatabase
    private lateinit var accounts: AccountRepository
    private lateinit var transactions: TransactionRepository
    private lateinit var businesses: BusinessRepository
    private lateinit var context: Context
    private var businessId: Long = 0L
    private var accountId: Long = 0L
    private var transactionId: Long = 0L

    @Before
    fun setup(): Unit = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, BahiKhataDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        accounts = AccountRepositoryImpl(db)
        transactions = TransactionRepositoryImpl(db)
        businesses = BusinessRepositoryImpl(db)

        businessId = (businesses.saveBusiness(
            Business(
                uuid = UUID.randomUUID().toString(),
                userId = 0L,
                name = "Receipt Shop",
                mode = BusinessMode.BUSINESS
            )
        ) as Result.Success).data
        accountId = (accounts.saveAccount(
            Account(
                uuid = UUID.randomUUID().toString(),
                businessId = businessId,
                name = "Receipt Customer",
                relationshipType = RelationshipType.CUSTOMER_RECEIVABLE,
                openingBalance = Money.ZERO
            )
        ) as Result.Success).data
        transactionId = (transactions.recordTransaction(
            LedgerTransaction(
                uuid = UUID.randomUUID().toString(),
                businessId = businessId,
                accountId = accountId,
                type = TransactionType.RECEIVED,
                amount = Money(1_000_00),
                paymentMode = PaymentMode.CASH,
                transactionDate = System.currentTimeMillis(),
                idempotencyKey = UUID.randomUUID().toString()
            )
        ) as Result.Success).data
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun addAndObserveAttachments(): Unit = runBlocking {
        val first = transactions.addAttachment(transactionId, "/tmp/a.jpg", "image/jpeg")
        assertTrue(first is Result.Success)
        val second = transactions.addAttachment(transactionId, "/tmp/b.jpg", "image/jpeg")
        assertTrue(second is Result.Success)

        val observed = transactions.observeAttachments(transactionId).first()
        assertEquals(2, observed.size)
        assertTrue(observed.all { it.transactionId == transactionId })
    }

    @Test
    fun removeAttachmentDeletesRowAndFile(): Unit = runBlocking {
        val file = File(context.cacheDir, "receipt_test_${System.currentTimeMillis()}.jpg")
        file.writeBytes(byteArrayOf(1, 2, 3))
        val added = transactions.addAttachment(
            transactionId, file.absolutePath, "image/jpeg"
        ) as Result.Success
        assertTrue(file.exists())

        val removed = transactions.removeAttachment(added.data)
        assertTrue(removed is Result.Success)
        assertFalse(file.exists())

        val observed = transactions.observeAttachments(transactionId).first()
        assertTrue(observed.isEmpty())
    }

    @Test
    fun addToMissingTransactionFails(): Unit = runBlocking {
        val result = transactions.addAttachment(999_999L, "/tmp/x.jpg", "image/jpeg")
        assertTrue(result is Result.Error)

        val missing = transactions.removeAttachment(999_999L)
        assertTrue(missing is Result.Error)
    }
}
