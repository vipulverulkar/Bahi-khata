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
import com.bahikhata.app.feature.backup.BackupManager
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Encrypted backup round-trip: create on one database, restore into a
 * fresh one, and verify every record plus the reconciled balance
 * (blueprint Phase 15: "verify data backup and restoration").
 */
@RunWith(AndroidJUnit4::class)
class BackupRestoreTest {

    private class FixedPasswordStore(context: Context) :
        com.bahikhata.app.core.security.BackupPasswordStore(context) {
        override fun get(): CharArray = PASSWORD.copyOf()
        override fun isSet(): Boolean = true
        override fun set(password: CharArray) = Unit
    }

    private fun manager(db: BahiKhataDatabase) =
        BackupManager(context, db, FixedPasswordStore(context))

    private companion object {
        val PASSWORD = "correct horse battery".toCharArray()
    }

    private lateinit var context: Context
    private lateinit var sourceDb: BahiKhataDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        sourceDb = Room.inMemoryDatabaseBuilder(context, BahiKhataDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        sourceDb.close()
    }

    @Test
    fun backupAndRestorePreservesEverything(): Unit = runBlocking {
        val businesses = BusinessRepositoryImpl(sourceDb)
        val accounts = AccountRepositoryImpl(sourceDb)
        val transactions = TransactionRepositoryImpl(sourceDb)

        val businessId = (businesses.saveBusiness(
            Business(
                uuid = UUID.randomUUID().toString(),
                userId = 0L,
                name = "Backup Shop",
                mode = BusinessMode.BUSINESS
            )
        ) as Result.Success).data
        val accountId = (accounts.saveAccount(
            Account(
                uuid = UUID.randomUUID().toString(),
                businessId = businessId,
                name = "Backup Customer",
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
                paymentMode = PaymentMode.CASH,
                transactionDate = System.currentTimeMillis(),
                description = "Backup sale",
                idempotencyKey = UUID.randomUUID().toString()
            )
        )
        val expectedClosing = (accounts.accountSummary(accountId) as Result.Success)
            .data.closingBalance
        // Non-default prefs must survive the round-trip too.
        com.bahikhata.app.data.repository.BusinessRepositoryImpl(sourceDb)
            .saveBusinessPrefs(
                businessId,
                com.bahikhata.app.domain.model.BusinessPrefs(currencyCode = "USD")
            )

        // An archived account (and its entries) must survive too.
        val archivedId = (accounts.saveAccount(
            Account(
                uuid = UUID.randomUUID().toString(),
                businessId = businessId,
                name = "Old Customer",
                relationshipType = RelationshipType.CUSTOMER_RECEIVABLE
            )
        ) as Result.Success).data
        transactions.recordTransaction(
            LedgerTransaction(
                uuid = UUID.randomUUID().toString(),
                businessId = businessId,
                accountId = archivedId,
                type = TransactionType.PAID,
                amount = Money(300_00),
                paymentMode = PaymentMode.CASH,
                transactionDate = System.currentTimeMillis(),
                idempotencyKey = UUID.randomUUID().toString()
            )
        )
        accounts.archiveAccount(archivedId)

        val backupFile = manager(sourceDb).createBackup(PASSWORD)
        assertTrue(backupFile.exists())
        assertTrue(backupFile.length() > 0)
        val records = sourceDb.backupDao().history()
        assertTrue(records.isNotEmpty())

        // Restore into a brand-new database, as on a new device.
        val targetDb = Room.inMemoryDatabaseBuilder(context, BahiKhataDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            // Wrong password: nothing is imported.
            try {
                manager(targetDb).restoreBackup(backupFile, "wrong-password".toCharArray())
                fail("Wrong password must be rejected")
            } catch (e: com.bahikhata.app.core.security.BackupCrypto.BadPasswordException) {
                // expected
            }
            assertTrue(targetDb.businessDao().listAll().isEmpty())

            val imported = manager(targetDb).restoreBackup(backupFile, PASSWORD)
            assertTrue(imported > 0)

            val restoredBusinesses = BusinessRepositoryImpl(targetDb).listBusinesses()
            assertEquals(1, restoredBusinesses.size)
            val restored = restoredBusinesses.first()
            val restoredAccounts = AccountRepositoryImpl(targetDb)
                .observeAccounts(restored.id)
            val first = restoredAccounts.first()
            assertEquals(1, first.size)
            assertEquals("Backup Customer", first[0].name)
            val summary = AccountRepositoryImpl(targetDb).accountSummary(first[0].id)
            assertEquals(
                expectedClosing,
                (summary as Result.Success).data.closingBalance
            )
            assertEquals(
                "USD",
                com.bahikhata.app.data.repository.BusinessRepositoryImpl(targetDb)
                    .getBusinessPrefs(restored.id).currencyCode
            )

            // Restoring the same file again is a duplicate-protected no-op
            // for transactions (idempotency keys already present).
            val before = targetDb.transactionDao()
                .listByAccount(first[0].id).size
            manager(targetDb).restoreBackup(backupFile, PASSWORD)
            val after = targetDb.transactionDao()
                .listByAccount(first[0].id).size
            assertEquals(before, after)

            // The archived account and its entry came back, still archived.
            val oldAccount = targetDb.accountDao().listAllByBusiness(restored.id)
                .first { it.name == "Old Customer" }
            assertEquals(false, oldAccount.isActive)
            assertEquals(1, targetDb.transactionDao().listByAccount(oldAccount.id).size)

            backupFile.delete()
        } finally {
            targetDb.close()
        }
    }
}
