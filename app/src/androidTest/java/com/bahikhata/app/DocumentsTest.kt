package com.bahikhata.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.bahikhata.app.core.common.Result
import com.bahikhata.app.core.database.BahiKhataDatabase
import com.bahikhata.app.core.util.CsvExporter
import com.bahikhata.app.core.util.Money
import com.bahikhata.app.core.util.PdfGenerator
import com.bahikhata.app.data.repository.AccountRepositoryImpl
import com.bahikhata.app.data.repository.BusinessRepositoryImpl
import com.bahikhata.app.data.repository.TransactionRepositoryImpl
import com.bahikhata.app.domain.accounting.AccountingEngine
import com.bahikhata.app.domain.model.Account
import com.bahikhata.app.domain.model.Business
import com.bahikhata.app.domain.model.BusinessMode
import com.bahikhata.app.domain.model.LedgerTransaction
import com.bahikhata.app.domain.model.PaymentMode
import com.bahikhata.app.domain.model.RelationshipType
import com.bahikhata.app.domain.model.TransactionType
import com.bahikhata.app.data.mapper.toDomain
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * PDF statements/receipts and CSV exports generate non-empty files
 * from real database records (blueprint Phase 15: "verify PDF generation").
 */
@RunWith(AndroidJUnit4::class)
class DocumentsTest {

    private lateinit var context: Context
    private lateinit var db: BahiKhataDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, BahiKhataDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        db.close()
    }

    private suspend fun seed(): Triple<Business, Account, List<LedgerTransaction>> {
        val businesses = BusinessRepositoryImpl(db)
        val accounts = AccountRepositoryImpl(db)
        val transactions = TransactionRepositoryImpl(db)
        val businessId = (businesses.saveBusiness(
            Business(
                uuid = UUID.randomUUID().toString(),
                userId = 0L,
                name = "Docs Shop",
                mode = BusinessMode.BUSINESS
            )
        ) as Result.Success).data
        val accountId = (accounts.saveAccount(
            Account(
                uuid = UUID.randomUUID().toString(),
                businessId = businessId,
                name = "Docs Customer",
                relationshipType = RelationshipType.CUSTOMER_RECEIVABLE,
                openingBalance = Money(5_000_00)
            )
        ) as Result.Success).data
        transactions.recordTransaction(
            LedgerTransaction(
                uuid = UUID.randomUUID().toString(),
                businessId = businessId,
                accountId = accountId,
                type = TransactionType.RECEIVED,
                amount = Money(2_000_00),
                paymentMode = PaymentMode.UPI,
                transactionDate = System.currentTimeMillis(),
                description = "Shop sale",
                idempotencyKey = UUID.randomUUID().toString()
            )
        )
        val business = businesses.getBusiness(businessId)!!
        val account = accounts.getAccount(accountId)!!
        val txns = db.transactionDao().listByAccount(accountId)
            .map { entity -> entity.toDomain() }
        return Triple(business, account, txns)
    }

    @Test
    fun statementPdfGenerates(): Unit = runBlocking {
        val (business, account, txns) = seed()
        val rows = AccountingEngine.buildLedger(
            account.openingBalance, txns, account.relationshipType
        )
        val closing = rows.lastOrNull()?.runningBalance ?: account.openingBalance
        val file = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            PdfGenerator.generateStatement(
                context = context,
                business = business,
                account = account,
                rows = rows,
                periodLabel = "Test period",
                openingPaise = account.openingBalance.paise,
                closingPaise = closing.paise
            )
        }
        assertTrue(file.exists())
        assertTrue(file.length() > 0)
        assertTrue(file.name.endsWith(".pdf"))
    }

    @Test
    fun ledgerCsvExports(): Unit = runBlocking {
        val (_, account, txns) = seed()
        val rows = AccountingEngine.buildLedger(
            account.openingBalance, txns, account.relationshipType
        )
        val file = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            CsvExporter.exportLedger(context, account.id, rows)
        }
        assertTrue(file.exists())
        assertTrue(file.length() > 0)
        val text = file.readText()
        assertTrue(text.contains("date,type,description"))
        assertTrue(text.contains("RECEIVED"))
        // Amounts are exported in integer minor units (paise).
        assertTrue(text.contains("200000"))
    }
}
