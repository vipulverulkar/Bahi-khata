package com.bahikhata.app

import android.content.Context
import androidx.room.Room
import com.bahikhata.app.core.common.Result
import com.bahikhata.app.core.database.BahiKhataDatabase
import com.bahikhata.app.core.datastore.PreferencesManager
import com.bahikhata.app.core.util.Money
import com.bahikhata.app.data.repository.AccountRepositoryImpl
import com.bahikhata.app.data.repository.BusinessRepositoryImpl
import com.bahikhata.app.data.repository.SettingsRepositoryImpl
import com.bahikhata.app.data.repository.StaffRepositoryImpl
import com.bahikhata.app.data.repository.StockRepositoryImpl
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
import com.bahikhata.app.domain.repository.SettingsRepository
import com.bahikhata.app.domain.repository.StaffRepository
import com.bahikhata.app.domain.repository.StockRepository
import com.bahikhata.app.domain.repository.TransactionRepository
import java.util.UUID

/** Shared harness for on-device tests: in-memory DB, real repos, prefs. */
class UiHarness(val context: Context) {
    val db: BahiKhataDatabase = Room.inMemoryDatabaseBuilder(
        context, BahiKhataDatabase::class.java
    ).allowMainThreadQueries().build()

    val accounts: AccountRepository = AccountRepositoryImpl(db)
    val transactions: TransactionRepository = TransactionRepositoryImpl(db)
    val businesses: BusinessRepository = BusinessRepositoryImpl(db)
    val settings: SettingsRepository =
        SettingsRepositoryImpl(PreferencesManager(context))
    val stock: StockRepository = StockRepositoryImpl(db)
    val staff: StaffRepository = StaffRepositoryImpl(db)

    suspend fun newBusiness(name: String = "Test Shop"): Long {
        val id = (businesses.saveBusiness(
            Business(
                uuid = UUID.randomUUID().toString(),
                userId = 0L,
                name = name,
                mode = BusinessMode.BUSINESS
            )
        ) as Result.Success).data
        settings.setActiveBusinessId(id)
        return id
    }

    suspend fun newAccount(
        businessId: Long,
        name: String,
        openingPaise: Long = 5_000_00
    ): Long = (accounts.saveAccount(
        Account(
            uuid = UUID.randomUUID().toString(),
            businessId = businessId,
            name = name,
            relationshipType = RelationshipType.CUSTOMER_RECEIVABLE,
            openingBalance = Money(openingPaise)
        )
    ) as Result.Success).data

    suspend fun record(
        businessId: Long,
        accountId: Long,
        type: TransactionType,
        paise: Long,
        description: String? = null
    ): Long = (transactions.recordTransaction(
        LedgerTransaction(
            uuid = UUID.randomUUID().toString(),
            businessId = businessId,
            accountId = accountId,
            type = type,
            amount = Money(paise),
            paymentMode = PaymentMode.CASH,
            transactionDate = System.currentTimeMillis(),
            description = description,
            idempotencyKey = UUID.randomUUID().toString()
        )
    ) as Result.Success).data

    fun close() {
        db.close()
    }
}
