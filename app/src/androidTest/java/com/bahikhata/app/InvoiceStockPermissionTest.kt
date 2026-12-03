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
import com.bahikhata.app.data.repository.InvoiceRepositoryImpl
import com.bahikhata.app.data.repository.StockRepositoryImpl
import com.bahikhata.app.data.repository.TransactionRepositoryImpl
import com.bahikhata.app.domain.model.Account
import com.bahikhata.app.domain.model.ActiveUser
import com.bahikhata.app.domain.model.ActorLabel
import com.bahikhata.app.domain.model.ActorSource
import com.bahikhata.app.domain.model.Business
import com.bahikhata.app.domain.model.BusinessMode
import com.bahikhata.app.domain.model.InvoiceItem
import com.bahikhata.app.domain.model.InvoiceStatus
import com.bahikhata.app.domain.model.LedgerTransaction
import com.bahikhata.app.domain.model.PaymentMode
import com.bahikhata.app.domain.model.RelationshipType
import com.bahikhata.app.domain.model.StaffRole
import com.bahikhata.app.domain.model.StockItem
import com.bahikhata.app.domain.model.TransactionType
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Invoices moving stock (F3), invoice edits and credit notes (F2), and
 * permissions enforced below the UI with entry attribution (F10).
 */
@RunWith(AndroidJUnit4::class)
class InvoiceStockPermissionTest {

    private lateinit var db: BahiKhataDatabase
    private var businessId = 0L
    private var accountId = 0L
    private var itemId = 0L

    /** Who the repositories think is signed in; tests switch it. */
    private var user: ActiveUser = ActiveUser.Owner
    private val actor = ActorSource { user }

    private val invoices get() = InvoiceRepositoryImpl(db, actor)
    private val stock get() = StockRepositoryImpl(db, actor)
    private val transactions get() = TransactionRepositoryImpl(db, actor)
    private val accounts get() = AccountRepositoryImpl(db, actor)

    @Before
    fun setup(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, BahiKhataDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        businessId = (BusinessRepositoryImpl(db).saveBusiness(
            Business(
                uuid = UUID.randomUUID().toString(), userId = 0L,
                name = "Shop", mode = BusinessMode.BUSINESS
            )
        ) as Result.Success).data
        accountId = (accounts.saveAccount(
            Account(
                uuid = UUID.randomUUID().toString(), businessId = businessId,
                name = "Ramesh", relationshipType = RelationshipType.CUSTOMER_RECEIVABLE
            )
        ) as Result.Success).data
        itemId = (stock.saveItem(
            StockItem(
                uuid = "", businessId = businessId, name = "Rice 1kg",
                quantityMilli = 10_000L, saleRateMinor = 5_000L
            )
        ) as Result.Success).data
    }

    @After
    fun tearDown() = db.close()

    private fun riceLine(qtyMilli: Long, rate: Long = 5_000L, gst: Int = 0) = InvoiceItem(
        description = "Rice 1kg", quantityMilli = qtyMilli, rateMinor = rate,
        gstRateBps = gst, stockItemId = itemId
    )

    private suspend fun qty() = db.stockDao().getItem(itemId)!!.quantityMilli

    private suspend fun balance(): Long =
        (accounts.accountSummary(accountId) as Result.Success).data.closingBalance.paise

    private suspend fun newInvoice(items: List<InvoiceItem>): Result<Long> =
        invoices.createInvoice(
            businessId, accountId, System.currentTimeMillis(), null, null, false, null, items
        )

    @Test
    fun invoiceTakesStockAndCancelReturnsIt() = runBlocking {
        val id = (newInvoice(listOf(riceLine(3_000L))) as Result.Success).data
        assertEquals(7_000L, qty())
        assertEquals(15_000L, balance())

        assertTrue(invoices.setStatus(id, InvoiceStatus.CANCELLED) is Result.Success)
        assertEquals(10_000L, qty())
        assertEquals(0L, balance())
    }

    @Test
    fun notEnoughStockRejectsWholeInvoice() = runBlocking {
        val result = newInvoice(listOf(riceLine(11_000L)))
        assertTrue(result is Result.Error)
        assertTrue((result as Result.Error).message.contains("Not enough stock"))
        // Nothing half-written: no invoice, no charge, stock unchanged.
        assertEquals(10_000L, qty())
        assertEquals(0L, balance())
        assertEquals(0, db.invoiceDao().listWithItemsByBusiness(businessId).size)
    }

    @Test
    fun editMovesChargeAndStockByTheDifference() = runBlocking {
        val id = (newInvoice(listOf(riceLine(2_000L))) as Result.Success).data
        val invoice = invoices.getInvoice(id)!!
        val edited = invoices.updateInvoice(
            id, invoice.issueDate, null, null, false, "edited", listOf(riceLine(5_000L))
        )
        assertTrue(edited.toString(), edited is Result.Success)
        assertEquals(5_000L, qty())
        assertEquals(25_000L, balance())
        assertEquals(invoice.invoiceNumber, invoices.getInvoice(id)!!.invoiceNumber)

        // A paid invoice is locked.
        invoices.setStatus(id, InvoiceStatus.PAID)
        val again = invoices.updateInvoice(
            id, invoice.issueDate, null, null, false, null, listOf(riceLine(1_000L))
        )
        assertTrue(again is Result.Error)
    }

    @Test
    fun creditNoteLowersBalanceAndReturnsStock() = runBlocking {
        val id = (newInvoice(listOf(riceLine(4_000L))) as Result.Success).data // 200.00
        val cn = invoices.createCreditNote(
            id, System.currentTimeMillis(), "1 bag returned", listOf(riceLine(1_000L))
        )
        assertTrue(cn.toString(), cn is Result.Success)
        val cnId = (cn as Result.Success).data
        assertTrue(invoices.getInvoice(cnId)!!.invoiceNumber.startsWith("CN/"))
        assertEquals(7_000L, qty())
        assertEquals(15_000L, balance())
        assertEquals(5_000L, invoices.getInvoice(id)!!.creditedMinor)

        // Can't credit more than what's left on the invoice.
        val tooMuch = invoices.createCreditNote(
            id, System.currentTimeMillis(), null, listOf(riceLine(4_000L))
        )
        assertTrue(tooMuch is Result.Error)

        // The invoice can't be edited or cancelled while the credit note stands.
        assertTrue(invoices.setStatus(id, InvoiceStatus.CANCELLED) is Result.Error)

        // Paying settles only what's still owed.
        assertTrue(invoices.setStatus(id, InvoiceStatus.PAID) is Result.Success)
        assertEquals(0L, balance())

        // Cancelling the credit note puts the amount and stock back.
        assertTrue(invoices.setStatus(cnId, InvoiceStatus.CANCELLED) is Result.Success)
        assertEquals(6_000L, qty())
        assertEquals(5_000L, balance())
    }

    @Test
    fun cashierCannotInvoiceEditOrReverseButCanRecordCash() = runBlocking {
        val ownerEntry = (transactions.recordTransaction(entry(1_000L)) as Result.Success).data
        val ownerRow = db.transactionDao().getById(ownerEntry)!!
        assertEquals(ActorLabel.OWNER, ownerRow.createdBy)
        assertEquals(null, ownerRow.createdByStaffId)

        user = ActiveUser.Staff(id = 7L, name = "Sita", role = StaffRole.CASHIER, businessId = businessId)
        val cashierEntry = transactions.recordTransaction(entry(2_000L))
        assertTrue(cashierEntry is Result.Success)
        val row = db.transactionDao().getById((cashierEntry as Result.Success).data)!!
        assertEquals("Sita", row.createdBy)
        assertEquals(7L, row.createdByStaffId)
        assertEquals("Sita", db.auditLogDao().allByBusiness(businessId).last().actor)

        assertTrue(newInvoice(listOf(riceLine(1_000L))) is Result.Error)
        assertTrue(transactions.reverseTransaction(ownerEntry, null) is Result.Error)
        assertTrue(
            transactions.editTransaction(
                ownerEntry, Money(500L), TransactionType.RECEIVED, PaymentMode.CASH,
                System.currentTimeMillis(), null, null, null, null
            ) is Result.Error
        )
        assertTrue(stock.archiveItem(itemId) is Result.Error)
        // Cashiers may adjust stock counts.
        assertTrue(stock.adjustStock(itemId, 1_000L, "found") is Result.Success)
    }

    @Test
    fun staffCannotTouchAnotherBusinessAndLockedCannotWrite() = runBlocking {
        user = ActiveUser.Staff(id = 1L, name = "Mohan", role = StaffRole.MANAGER, businessId = businessId + 99)
        assertTrue(transactions.recordTransaction(entry(1_000L)) is Result.Error)
        user = ActiveUser.Locked
        assertTrue(transactions.recordTransaction(entry(1_000L)) is Result.Error)
        assertEquals(0, db.transactionDao().listAllByBusiness(businessId).size)
    }

    private fun entry(amount: Long) = LedgerTransaction(
        uuid = UUID.randomUUID().toString(), businessId = businessId, accountId = accountId,
        type = TransactionType.RECEIVED, amount = Money(amount), paymentMode = PaymentMode.CASH,
        transactionDate = System.currentTimeMillis(), idempotencyKey = UUID.randomUUID().toString()
    )
}
