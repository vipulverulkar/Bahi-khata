package com.bahikhata.app

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bahikhata.app.core.common.Result
import com.bahikhata.app.core.database.BahiKhataDatabase
import com.bahikhata.app.core.database.MIGRATION_1_2
import com.bahikhata.app.core.database.MIGRATION_2_3
import com.bahikhata.app.core.database.MIGRATION_3_4
import com.bahikhata.app.core.database.MIGRATION_4_5
import com.bahikhata.app.core.database.MIGRATION_5_6
import com.bahikhata.app.data.repository.InvoiceRepositoryImpl
import com.bahikhata.app.domain.model.InvoiceItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * v1 -> v2 migration: existing businesses/accounts survive and the new
 * invoice tables accept writes.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        BahiKhataDatabase::class.java
    )

    @Test
    fun migrate1To6PreservesData() {
        helper.createDatabase(TEST_DB, 1).apply {
            execSQL(
                "INSERT INTO businesses (uuid, userId, name, mode, currencyCode, " +
                    "isActive, createdAt, updatedAt) VALUES " +
                    "('b-uuid', 0, 'Mig Shop', 'BUSINESS', 'INR', 1, 1, 1)"
            )
            execSQL(
                "INSERT INTO accounts (uuid, businessId, name, relationshipType, " +
                    "openingBalanceMinor, isActive, createdAt, updatedAt) VALUES " +
                    "('a-uuid', 1, 'Mig Cust', 'CUSTOMER_RECEIVABLE', 500000, 1, 1, 1)"
            )
            close()
        }

        helper.runMigrationsAndValidate(
            TEST_DB, 6, true,
            MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6
        )

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.databaseBuilder(context, BahiKhataDatabase::class.java, TEST_DB)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
            .build()
        try {
            runBlocking {
                val business = db.businessDao().getById(1L)
                assertEquals("Mig Shop", business!!.name)
                val account = db.accountDao().getById(1L)
                assertEquals("Mig Cust", account!!.name)

                val invoices = InvoiceRepositoryImpl(db)
                val id = invoices.createInvoice(
                    businessId = 1L,
                    accountId = 1L,
                    issueDate = System.currentTimeMillis(),
                    dueDate = null,
                    placeOfSupply = null,
                    isInterState = false,
                    notes = null,
                    items = listOf(
                        InvoiceItem(description = "Migrated", hsnCode = null, quantityMilli = 1000L, rateMinor = 10_000L, gstRateBps = 1800)
                    )
                )
                assertTrue(id is Result.Success)
                val summaries = invoices.observeInvoices(1L).first()
                assertEquals(1, summaries.size)
                assertTrue(summaries[0].invoiceNumber.startsWith("INV/"))
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun migrate2To6PreservesData() {
        helper.createDatabase(TEST_DB_2, 2).apply {
            execSQL(
                "INSERT INTO businesses (uuid, userId, name, mode, currencyCode, " +
                    "isActive, createdAt, updatedAt) VALUES " +
                    "('b-uuid', 0, 'Mig Shop 2', 'BUSINESS', 'INR', 1, 1, 1)"
            )
            close()
        }

        helper.runMigrationsAndValidate(
            TEST_DB_2, 6, true, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6
        )

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.databaseBuilder(context, BahiKhataDatabase::class.java, TEST_DB_2)
            .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
            .build()
        try {
            runBlocking {
                val business = db.businessDao().getById(1L)
                assertEquals("Mig Shop 2", business!!.name)
                // New stock tables accept writes.
                val stock = com.bahikhata.app.data.repository.StockRepositoryImpl(db)
                val id = stock.saveItem(
                    com.bahikhata.app.domain.model.StockItem(
                        uuid = java.util.UUID.randomUUID().toString(),
                        businessId = 1L,
                        name = "Post-migration item",
                        reorderLevelMilli = 0L
                    )
                )
                assertTrue(id is Result.Success)
            }
        } finally {
            db.close()
        }
    }

    /** v5 -> v6: existing invoices become kind INVOICE; old rows keep working. */
    @Test
    fun migrate5To6KeepsInvoicesAndEntries() {
        helper.createDatabase(TEST_DB_3, 5).apply {
            execSQL(
                "INSERT INTO businesses (uuid, userId, name, mode, currencyCode, " +
                    "isActive, createdAt, updatedAt) VALUES " +
                    "('b-uuid', 0, 'Shop 5', 'BUSINESS', 'INR', 1, 1, 1)"
            )
            execSQL(
                "INSERT INTO accounts (uuid, businessId, name, relationshipType, " +
                    "openingBalanceMinor, isActive, createdAt, updatedAt) VALUES " +
                    "('a-uuid', 1, 'Cust 5', 'CUSTOMER_RECEIVABLE', 0, 1, 1, 1)"
            )
            execSQL(
                "INSERT INTO transactions (uuid, businessId, accountId, transactionType, " +
                    "amountMinor, paymentMode, transactionDate, createdAt, updatedAt, version, " +
                    "isReversed) VALUES ('t-uuid', 1, 1, 'RECEIVED', 1000, 'CASH', 1, 1, 1, 1, 0)"
            )
            execSQL(
                "INSERT INTO invoices (uuid, businessId, accountId, invoiceNumber, financialYear, " +
                    "sequence, issueDate, isInterState, subtotalMinor, taxMinor, grandTotalMinor, " +
                    "roundOffMinor, status, createdAt, updatedAt) VALUES " +
                    "('i-uuid', 1, 1, 'INV/25-26/0001', '2025-26', 1, 1, 0, 100, 18, 118, 0, " +
                    "'ISSUED', 1, 1)"
            )
            close()
        }
        helper.runMigrationsAndValidate(TEST_DB_3, 6, true, MIGRATION_5_6)

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.databaseBuilder(context, BahiKhataDatabase::class.java, TEST_DB_3)
            .addMigrations(MIGRATION_5_6)
            .build()
        try {
            runBlocking {
                val invoice = db.invoiceDao().getInvoiceWithItems(1L)!!.invoice
                assertEquals("INVOICE", invoice.kind)
                val tx = db.transactionDao().getById(1L)!!
                assertEquals(1000L, tx.amountMinor)
                assertEquals(null, tx.createdBy)
                assertEquals(null, db.accountDao().getById(1L)!!.dueDate)
            }
        } finally {
            db.close()
        }
    }

    companion object {
        private const val TEST_DB = "migration-test-bk"
        private const val TEST_DB_2 = "migration-test-bk-2"
        private const val TEST_DB_3 = "migration-test-bk-3"
    }
}
