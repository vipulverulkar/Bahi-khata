package com.bahikhata.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.bahikhata.app.core.common.Result
import com.bahikhata.app.core.database.BahiKhataDatabase
import com.bahikhata.app.core.util.DateUtils
import com.bahikhata.app.core.util.Money
import com.bahikhata.app.data.repository.AccountRepositoryImpl
import com.bahikhata.app.data.repository.AuditRepositoryImpl
import com.bahikhata.app.data.repository.BusinessRepositoryImpl
import com.bahikhata.app.data.repository.InvoiceRepositoryImpl
import com.bahikhata.app.data.repository.ReminderRepositoryImpl
import com.bahikhata.app.data.repository.StockRepositoryImpl
import com.bahikhata.app.data.repository.TransactionRepositoryImpl
import com.bahikhata.app.domain.model.Account
import com.bahikhata.app.domain.model.ActiveUser
import com.bahikhata.app.domain.model.ActorSource
import com.bahikhata.app.domain.model.Business
import com.bahikhata.app.domain.model.BusinessMode
import com.bahikhata.app.domain.model.EntryFilter
import com.bahikhata.app.domain.model.InvoiceItem
import com.bahikhata.app.domain.model.InvoiceKind
import com.bahikhata.app.domain.model.LedgerTransaction
import com.bahikhata.app.domain.model.PaymentMode
import com.bahikhata.app.domain.model.RelationshipType
import com.bahikhata.app.domain.model.StaffRole
import com.bahikhata.app.domain.model.StockItem
import com.bahikhata.app.domain.model.TransactionType
import com.bahikhata.app.feature.audit.AuditCategory
import com.bahikhata.app.feature.backup.BackupManager
import com.bahikhata.app.feature.reminders.DueReminderWorker
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Entries search (F5), activity log (F8), reminder history and due alerts
 * (F4), and backups carrying the v6 fields.
 */
@RunWith(AndroidJUnit4::class)
class NewFeaturesDataTest {

    private lateinit var context: Context
    private lateinit var db: BahiKhataDatabase
    private var businessId = 0L
    private var ramesh = 0L
    private var sita = 0L
    private var user: ActiveUser = ActiveUser.Owner
    private val actor = ActorSource { user }

    @Before
    fun setup(): Unit = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, BahiKhataDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        businessId = (BusinessRepositoryImpl(db).saveBusiness(
            Business(uuid = UUID.randomUUID().toString(), userId = 0L, name = "Shop", mode = BusinessMode.BUSINESS)
        ) as Result.Success).data
        val accounts = AccountRepositoryImpl(db, actor)
        ramesh = (accounts.saveAccount(
            Account(
                uuid = UUID.randomUUID().toString(), businessId = businessId, name = "Ramesh Kirana",
                relationshipType = RelationshipType.CUSTOMER_RECEIVABLE, phone = "9876543210",
                openingBalance = Money(800_00),
                dueDate = DateUtils.startOfToday() - 86_400_000L
            )
        ) as Result.Success).data
        sita = (accounts.saveAccount(
            Account(
                uuid = UUID.randomUUID().toString(), businessId = businessId, name = "Sita Traders",
                relationshipType = RelationshipType.SUPPLIER_PAYABLE,
                openingBalance = Money(300_00),
                dueDate = DateUtils.startOfToday()
            )
        ) as Result.Success).data
    }

    @After
    fun tearDown() = db.close()

    private suspend fun record(
        accountId: Long, type: TransactionType, amount: Long, mode: PaymentMode,
        note: String? = null, date: Long = System.currentTimeMillis()
    ) = (TransactionRepositoryImpl(db, actor).recordTransaction(
        LedgerTransaction(
            uuid = UUID.randomUUID().toString(), businessId = businessId, accountId = accountId,
            type = type, amount = Money(amount), paymentMode = mode, transactionDate = date,
            notes = note, idempotencyKey = UUID.randomUUID().toString()
        )
    ) as Result.Success).data

    @Test
    fun entriesSearchFiltersAndPages() = runBlocking {
        val tx = TransactionRepositoryImpl(db, actor)
        record(ramesh, TransactionType.RECEIVED, 250_00, PaymentMode.UPI, note = "diwali order")
        record(ramesh, TransactionType.RECEIVED, 100_00, PaymentMode.CASH)
        record(sita, TransactionType.PAID, 75_50, PaymentMode.CASH, date = System.currentTimeMillis() - 40L * 86_400_000L)

        suspend fun find(f: EntryFilter, limit: Int = 50) = tx.observeEntries(businessId, f, limit).first()

        assertEquals(3, find(EntryFilter()).size)
        assertEquals(2, find(EntryFilter(query = "kirana")).size)          // account name
        assertEquals(1, find(EntryFilter(query = "DIWALI")).size)          // note, any case
        assertEquals(1, find(EntryFilter(query = "75.50")).size)           // exact amount
        assertEquals(2, find(EntryFilter(query = "43210")).size)           // phone
        assertEquals(0, find(EntryFilter(query = "100%")).size)            // wildcard is literal
        assertEquals(1, find(EntryFilter(type = TransactionType.PAID)).size)
        assertEquals(1, find(EntryFilter(mode = PaymentMode.UPI)).size)
        val monthAgo = DateUtils.startOfDay(System.currentTimeMillis() - 30L * 86_400_000L)
        assertEquals(2, find(EntryFilter(from = monthAgo)).size)
        // Newest first, limited.
        val page = find(EntryFilter(), limit = 1)
        assertEquals(1, page.size)
        assertEquals("Ramesh Kirana", page[0].accountName)
    }

    @Test
    fun activityLogIsHiddenFromCashiersAndFiltersByCategory() = runBlocking {
        record(ramesh, TransactionType.RECEIVED, 10_00, PaymentMode.CASH)
        val audit = AuditRepositoryImpl(db, actor)
        val all = audit.observeLog(businessId, null, 100).first()
        assertTrue(all.isNotEmpty())
        val entries = audit.observeLog(businessId, AuditCategory.ENTRIES.actions, 100).first()
        assertTrue(entries.all { it.action in AuditCategory.ENTRIES.actions!! })
        assertEquals("Ramesh Kirana", entries.first().accountName)

        user = ActiveUser.Staff(id = 3, name = "Cashier", role = StaffRole.CASHIER, businessId = businessId)
        assertEquals(0, AuditRepositoryImpl(db, actor).observeLog(businessId, null, 100).first().size)
    }

    @Test
    fun reminderHistoryAndDueAlerts() = runBlocking {
        val reminders = ReminderRepositoryImpl(db, actor)
        assertTrue(reminders.logSent(ramesh, "WHATSAPP", "pay", 800_00) is Result.Success)
        assertTrue(reminders.logSent(ramesh, "SMS", "pay", 800_00) is Result.Success)
        val last = reminders.observeLastSent(businessId).first()
        assertEquals(2, last.getValue(ramesh).second)

        // Only the overdue customer: the supplier is money we owe.
        val due = DueReminderWorker.findDue(db, DateUtils.endOfDay(System.currentTimeMillis()))
        assertEquals(listOf("Ramesh Kirana"), due.map { it.name })
        assertEquals(800_00L, due.single().amountMinor)

        // Paid up: no alert.
        record(ramesh, TransactionType.RECEIVED, 800_00, PaymentMode.CASH)
        assertTrue(DueReminderWorker.findDue(db, DateUtils.endOfDay(System.currentTimeMillis())).isEmpty())
    }

    @Test
    fun backupKeepsAuthorsDueDatesStockLinksAndCreditNotes() = runBlocking {
        val itemId = (StockRepositoryImpl(db, actor).saveItem(
            StockItem(uuid = "", businessId = businessId, name = "Soap", quantityMilli = 5_000, saleRateMinor = 30_00)
        ) as Result.Success).data
        user = ActiveUser.Staff(id = 9, name = "Mohan", role = StaffRole.MANAGER, businessId = businessId)
        val invoices = InvoiceRepositoryImpl(db, actor)
        val invoiceId = (invoices.createInvoice(
            businessId, ramesh, System.currentTimeMillis(), null, null, false, null,
            listOf(InvoiceItem(description = "Soap", quantityMilli = 2_000, rateMinor = 30_00, gstRateBps = 0, stockItemId = itemId))
        ) as Result.Success).data
        val cnId = (invoices.createCreditNote(
            invoiceId, System.currentTimeMillis(), null,
            listOf(InvoiceItem(description = "Soap", quantityMilli = 1_000, rateMinor = 30_00, gstRateBps = 0, stockItemId = itemId))
        ) as Result.Success).data
        val cnNumber = invoices.getInvoice(cnId)!!.invoiceNumber

        val store = object : com.bahikhata.app.core.security.BackupPasswordStore(context) {
            override fun get(): CharArray = "pw-123456".toCharArray()
            override fun isSet(): Boolean = true
            override fun set(password: CharArray) = Unit
        }
        val file = BackupManager(context, db, store).createBackup()
        val target = Room.inMemoryDatabaseBuilder(context, BahiKhataDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            BackupManager(context, target, store).restoreBackup(file)
            val restoredAccount = target.accountDao().getByUuid(db.accountDao().getById(ramesh)!!.uuid)!!
            assertEquals(db.accountDao().getById(ramesh)!!.dueDate, restoredAccount.dueDate)
            val restoredBusiness = target.businessDao().listAll().single()
            val restoredInvoices = target.invoiceDao().listWithItemsByBusiness(restoredBusiness.id)
            val cn = restoredInvoices.single { it.invoice.kind == InvoiceKind.CREDIT_NOTE.name }
            val original = restoredInvoices.single { it.invoice.kind == InvoiceKind.INVOICE.name }
            assertEquals(cnNumber, cn.invoice.invoiceNumber)
            assertEquals(original.invoice.id, cn.invoice.originalInvoiceId)
            val restoredItem = target.stockDao().listAllByBusiness(restoredBusiness.id).single()
            assertEquals(restoredItem.id, original.items.single().stockItemId)
            assertEquals(4_000L, restoredItem.quantityMilli)
            val entries = target.transactionDao().listAllByBusiness(restoredBusiness.id)
            assertTrue(entries.any { it.createdBy == "Mohan" && it.transactionType == TransactionType.CREDIT_NOTE.name })
            assertTrue(target.auditLogDao().allByBusiness(restoredBusiness.id).any { it.actor == "Mohan" })
        } finally {
            target.close()
            file.delete()
        }
    }
}
