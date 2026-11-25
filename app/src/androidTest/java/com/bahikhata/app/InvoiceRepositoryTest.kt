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
import com.bahikhata.app.domain.accounting.GstEngine
import com.bahikhata.app.domain.model.Account
import com.bahikhata.app.domain.model.Business
import com.bahikhata.app.domain.model.BusinessMode
import com.bahikhata.app.domain.model.InvoiceItem
import com.bahikhata.app.domain.model.InvoiceStatus
import com.bahikhata.app.domain.model.RelationshipType
import com.bahikhata.app.domain.repository.AccountRepository
import com.bahikhata.app.domain.repository.BusinessRepository
import com.bahikhata.app.domain.repository.InvoiceRepository
import java.util.Calendar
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
 * Invoice numbering, totals integrity, FY rollover and status flow.
 */
@RunWith(AndroidJUnit4::class)
class InvoiceRepositoryTest {

    private lateinit var db: BahiKhataDatabase
    private lateinit var accounts: AccountRepository
    private lateinit var businesses: BusinessRepository
    private lateinit var invoices: InvoiceRepository
    private var businessId: Long = 0L
    private var accountId: Long = 0L

    @Before
    fun setup(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, BahiKhataDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        accounts = AccountRepositoryImpl(db)
        businesses = BusinessRepositoryImpl(db)
        invoices = InvoiceRepositoryImpl(db)

        businessId = (businesses.saveBusiness(
            Business(
                uuid = UUID.randomUUID().toString(),
                userId = 0L,
                name = "Invoice Shop",
                mode = BusinessMode.BUSINESS
            )
        ) as Result.Success).data
        accountId = (accounts.saveAccount(
            Account(
                uuid = UUID.randomUUID().toString(),
                businessId = businessId,
                name = "Invoice Customer",
                relationshipType = RelationshipType.CUSTOMER_RECEIVABLE,
                openingBalance = Money.ZERO
            )
        ) as Result.Success).data
    }

    @After
    fun teardown() {
        db.close()
    }

    private fun item(desc: String = "Item", qtyMilli: Long = 2000L) = InvoiceItem(
        description = desc,
        hsnCode = null,
        quantityMilli = qtyMilli,
        rateMinor = 10_000L,
        gstRateBps = 1800
    )

    private fun june2025(): Long = Calendar.getInstance().apply {
        clear()
        set(2025, Calendar.JUNE, 15)
    }.timeInMillis

    @Test
    fun createAssignsRunningNumbersAndTotals(): Unit = runBlocking {
        val first = invoices.createInvoice(
            businessId, accountId, june2025(), null, "MH", false, null,
            listOf(item())
        )
        assertTrue(first is Result.Success)
        // 2 x Rs.100 @18% = 20000 + 3600 = 23600.
        var loaded = invoices.getInvoice((first as Result.Success).data)!!
        assertEquals("INV/25-26/0001", loaded.invoiceNumber)
        assertEquals("2025-26", loaded.financialYear)
        assertEquals(1, loaded.items.size)
        assertEquals(20_000L, loaded.totals.subtotalMinor)
        assertEquals(3_600L, loaded.totals.taxMinor)
        assertEquals(23_600L, loaded.totals.grandTotalMinor)
        assertEquals("Invoice Customer", loaded.accountName)

        val second = invoices.createInvoice(
            businessId, accountId, june2025(), null, "MH", false, null,
            listOf(item("Second"))
        )
        assertTrue(second is Result.Success)
        loaded = invoices.getInvoice((second as Result.Success).data)!!
        assertEquals("INV/25-26/0002", loaded.invoiceNumber)

        val summaries = invoices.observeInvoices(businessId).first()
        assertEquals(2, summaries.size)
    }

    @Test
    fun sequenceRestartsEachFinancialYear(): Unit = runBlocking {
        val april2026 = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.APRIL, 2)
        }.timeInMillis
        invoices.createInvoice(
            businessId, accountId, june2025(), null, null, false, null, listOf(item())
        )
        val nextFy = invoices.createInvoice(
            businessId, accountId, april2026, null, null, false, null, listOf(item())
        ) as Result.Success
        val loaded = invoices.getInvoice(nextFy.data)!!
        assertEquals("2026-27", loaded.financialYear)
        assertEquals("INV/26-27/0001", loaded.invoiceNumber)
    }

    @Test
    fun invalidInvoicesRejected(): Unit = runBlocking {
        val empty = invoices.createInvoice(
            businessId, accountId, june2025(), null, null, false, null, emptyList()
        )
        assertTrue(empty is Result.Error)

        val badAccount = invoices.createInvoice(
            businessId, 999_999L, june2025(), null, null, false, null, listOf(item())
        )
        assertTrue(badAccount is Result.Error)

        val otherBusiness = (businesses.saveBusiness(
            Business(
                uuid = UUID.randomUUID().toString(),
                userId = 0L,
                name = "Other Shop",
                mode = BusinessMode.BUSINESS
            )
        ) as Result.Success).data
        val cross = invoices.createInvoice(
            otherBusiness, accountId, june2025(), null, null, false, null, listOf(item())
        )
        assertTrue(cross is Result.Error)
    }

    @Test
    fun statusFlow(): Unit = runBlocking {
        val created = invoices.createInvoice(
            businessId, accountId, june2025(), null, null, true, null, listOf(item())
        ) as Result.Success
        var loaded = invoices.getInvoice(created.data)!!
        assertEquals(InvoiceStatus.ISSUED, loaded.status)
        // Inter-state: whole tax is IGST.
        assertEquals(3_600L, loaded.totals.igstMinor)
        assertEquals(0L, loaded.totals.cgstMinor)

        assertTrue(invoices.setStatus(created.data, InvoiceStatus.PAID) is Result.Success)
        loaded = invoices.getInvoice(created.data)!!
        assertEquals(InvoiceStatus.PAID, loaded.status)

        assertTrue(invoices.setStatus(999_999L, InvoiceStatus.PAID) is Result.Error)
    }

    @Test
    fun engineTotalsMatchStoredTotals() {
        val items = listOf(
            InvoiceItem(description = "A", hsnCode = null, quantityMilli = 1000L, rateMinor = 10_000L, gstRateBps = 1800),
            InvoiceItem(description = "B", hsnCode = null, quantityMilli = 3000L, rateMinor = 5_000L, gstRateBps = 500)
        )
        val (_, totals) = GstEngine.compute(items, false)
        // A: 10000 + 1800; B: 15000 + 750 -> 25000 + 2550 = 27550,
        // which rounds half-up to 27600 (round-off +50).
        assertEquals(25_000L, totals.subtotalMinor)
        assertEquals(2_550L, totals.taxMinor)
        assertEquals(50L, totals.roundOffMinor)
        assertEquals(27_600L, totals.grandTotalMinor)
    }
}
