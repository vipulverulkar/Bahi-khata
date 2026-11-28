package com.bahikhata.app.data.repository

import androidx.room.withTransaction
import com.bahikhata.app.core.common.Result
import com.bahikhata.app.core.common.runCatchingResult
import com.bahikhata.app.core.database.BahiKhataDatabase
import com.bahikhata.app.core.util.Money
import com.bahikhata.app.data.local.entity.AttachmentEntity
import com.bahikhata.app.data.local.entity.AuditLogEntity
import com.bahikhata.app.data.local.entity.BusinessSettingsEntity
import com.bahikhata.app.data.mapper.toDomain
import com.bahikhata.app.core.util.UpiHelper
import com.bahikhata.app.data.mapper.toEntity
import com.bahikhata.app.domain.accounting.AccountingEngine
import com.bahikhata.app.domain.model.Account
import com.bahikhata.app.domain.model.AccountSummary
import com.bahikhata.app.domain.model.Business
import com.bahikhata.app.domain.model.LedgerRow
import com.bahikhata.app.domain.model.Attachment
import com.bahikhata.app.domain.model.BusinessPrefs
import com.bahikhata.app.domain.model.LedgerTransaction
import com.bahikhata.app.domain.model.PaymentMode
import com.bahikhata.app.domain.model.TransactionType
import com.bahikhata.app.domain.model.UpiConfig
import com.bahikhata.app.domain.repository.AccountRepository
import com.bahikhata.app.domain.repository.BusinessRepository
import com.bahikhata.app.domain.repository.TransactionRepository
import java.util.UUID
import javax.inject.Inject
import com.bahikhata.app.data.local.entity.TransactionEntity
import com.bahikhata.app.domain.model.InvoiceLink
import com.bahikhata.app.domain.model.isInvoiceLinked
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.ExperimentalCoroutinesApi
import com.bahikhata.app.domain.model.ActorSource
import com.bahikhata.app.domain.model.Permission
import com.bahikhata.app.domain.model.label
import com.bahikhata.app.domain.model.require
import com.bahikhata.app.domain.model.requireBusiness
import com.bahikhata.app.domain.model.staffId

/** Escapes LIKE wildcards so user text is matched literally (ESCAPE '\'). */
internal fun escapeLike(query: String): String =
    query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

class AccountRepositoryImpl @Inject constructor(
    private val db: BahiKhataDatabase,
    private val actor: ActorSource = ActorSource.OWNER
) : AccountRepository {

    override fun observeAccounts(businessId: Long): Flow<List<Account>> =
        db.accountDao().observeActiveByBusiness(businessId).map { list ->
            list.map { it.toDomain() }
        }

    override fun observeAccount(accountId: Long): Flow<Account?> =
        db.accountDao().observeById(accountId).map { it?.toDomain() }

    override suspend fun getAccount(accountId: Long): Account? =
        db.accountDao().getById(accountId)?.toDomain()

    override suspend fun saveAccount(account: Account): Result<Long> = runCatchingResult {
        actor.require(Permission.MANAGE_ACCOUNTS)
        actor.requireBusiness(account.businessId)
        require(account.name.isNotBlank()) { "Account name cannot be empty" }
        require(AccountingEngine.validatePhone(account.phone)) { "Invalid phone number" }
        Outbox.atomic(db) {
            if (account.id == 0L) {
                val entity = account.toEntity()
                val id = db.accountDao().insert(entity)
                Outbox.enqueue(db, account.businessId, Outbox.ACCOUNT, entity.uuid, Outbox.CREATE)
                id
            } else {
                val existing = db.accountDao().getById(account.id)
                    ?: throw IllegalArgumentException("Account not found")
                // Business scoping is immutable: never move an account across businesses.
                require(existing.businessId == account.businessId) {
                    "Account cannot be moved to another business"
                }
                // Changing the relationship would flip the meaning of every
                // existing entry, so it is locked once the ledger has rows.
                require(
                    existing.relationshipType == account.relationshipType.name ||
                        db.accountDao().transactionCount(account.id) == 0
                ) {
                    "Account type cannot be changed after entries are recorded"
                }
                if (existing.openingBalanceMinor != account.openingBalance.paise) {
                    db.auditLogDao().insert(
                        AuditLogEntity(
                            businessId = existing.businessId,
                            accountId = existing.id,
                            action = "EDIT_OPENING_BALANCE",
                            previousValue = "amountMinor=${existing.openingBalanceMinor}",
                            newValue = "amountMinor=${account.openingBalance.paise}",
                            actor = actor.label()
                        )
                    )
                }
                db.accountDao().update(
                    account.toEntity().copy(
                        uuid = existing.uuid,
                        createdAt = existing.createdAt,
                        isActive = existing.isActive
                    )
                )
                Outbox.enqueue(
                    db, account.businessId, Outbox.ACCOUNT, existing.uuid, Outbox.UPDATE
                )
                account.id
            }
        }
    }

    override suspend fun archiveAccount(accountId: Long): Result<Unit> = runCatchingResult {
        actor.require(Permission.MANAGE_ACCOUNTS)
        val account = db.accountDao().getById(accountId)
            ?: throw IllegalArgumentException("Account not found")
        actor.requireBusiness(account.businessId)
        Outbox.atomic(db) {
            // Preserve financial history: archive instead of deleting.
            db.accountDao().archive(accountId)
            Outbox.enqueue(db, account.businessId, Outbox.ACCOUNT, account.uuid, Outbox.ARCHIVE)
        }
    }

    override suspend fun accountSummary(accountId: Long): Result<AccountSummary> = runCatchingResult {
        val account = getAccount(accountId) ?: throw IllegalArgumentException("Account not found")
        val transactions = db.transactionDao().listByAccount(accountId).map { it.toDomain() }
        AccountingEngine.summarize(account, transactions)
    }

    override fun observeAccountSummaries(businessId: Long): Flow<List<AccountSummary>> =
        combine(
            db.accountDao().observeActiveByBusiness(businessId),
            db.transactionDao().observeByBusiness(businessId)
        ) { accounts, transactions ->
            val byAccount = transactions.groupBy { it.accountId }
            accounts.map { entity ->
                AccountingEngine.summarize(
                    entity.toDomain(),
                    byAccount[entity.id].orEmpty().map { it.toDomain() }
                )
            }
        }

    override suspend fun hasTransactions(accountId: Long): Boolean =
        db.accountDao().transactionCount(accountId) > 0

    override fun searchAccounts(businessId: Long, query: String): Flow<List<Account>> =
        db.accountDao().search(businessId, escapeLike(query)).map { list -> list.map { it.toDomain() } }

    override suspend fun countByRelationship(businessId: Long, relationship: String): Int =
        db.accountDao().countByRelationship(businessId, relationship)
}

class TransactionRepositoryImpl @Inject constructor(
    private val db: BahiKhataDatabase,
    private val actor: ActorSource = ActorSource.OWNER
) : TransactionRepository {

    override fun observeByAccount(accountId: Long): Flow<List<LedgerTransaction>> =
        db.transactionDao().observeByAccount(accountId).map { list ->
            list.map { it.toDomain() }
        }

    override fun observeRecent(businessId: Long, limit: Int): Flow<List<LedgerTransaction>> =
        db.transactionDao().observeRecentByBusiness(businessId, limit).map { list ->
            list.map { it.toDomain() }
        }

    override suspend fun getTransaction(transactionId: Long): LedgerTransaction? =
        db.transactionDao().getById(transactionId)?.toDomain()

    override fun observeAttachments(transactionId: Long): Flow<List<Attachment>> =
        db.attachmentDao().observeByTransaction(transactionId).map { list ->
            list.map { it.toDomain() }
        }

    override suspend fun addAttachment(
        transactionId: Long,
        filePath: String,
        mimeType: String
    ): Result<Long> = runCatchingResult {
        actor.require(Permission.RECORD_CASH)
        require(filePath.isNotBlank()) { "Receipt file path cannot be empty" }
        val tx = db.transactionDao().getById(transactionId)
            ?: throw IllegalArgumentException("Transaction not found")
        actor.requireBusiness(tx.businessId)
        db.attachmentDao().insert(
            AttachmentEntity(
                uuid = UUID.randomUUID().toString(),
                transactionId = transactionId,
                filePath = filePath,
                mimeType = mimeType.ifBlank { "application/octet-stream" }
            )
        )
    }

    override suspend fun removeAttachment(attachmentId: Long): Result<Unit> =
        runCatchingResult {
            actor.require(Permission.EDIT_TXN)
            val existing = db.attachmentDao().getById(attachmentId)
                ?: throw IllegalArgumentException("Attachment not found")
            db.attachmentDao().delete(existing)
            try {
                java.io.File(existing.filePath).delete()
            } catch (_: SecurityException) {
                // Row is gone; a stale file is harmless.
            }
        }

    override suspend fun editTransaction(
        transactionId: Long,
        amount: Money,
        type: TransactionType,
        paymentMode: PaymentMode,
        transactionDate: Long,
        description: String?,
        referenceNumber: String?,
        notes: String?,
        reason: String?
    ): Result<Unit> = runCatchingResult {
        actor.require(Permission.EDIT_TXN)
        require(AccountingEngine.validateAmount(amount)) {
            "Transaction amount must be greater than zero"
        }
        val existing = db.transactionDao().getById(transactionId)
            ?: throw IllegalArgumentException("Transaction not found")
        actor.requireBusiness(existing.businessId)
        require(!existing.isReversed) {
            "Reversed transactions cannot be edited"
        }
        require(existing.transactionType != TransactionType.REVERSAL.name) {
            "Reversal entries cannot be edited"
        }
        require(existing.transactionType != TransactionType.OPENING_BALANCE.name) {
            "Opening balance cannot be edited here; edit the account instead"
        }
        require(!existing.toDomain().isInvoiceLinked) {
            "Invoice entries change only through the invoice"
        }
        require(type == TransactionType.RECEIVED || type == TransactionType.PAID) {
            "Only received/paid entries can be edited"
        }
        // Account and business links are immutable: an edit never moves
        // money across accounts.
        val now = System.currentTimeMillis()
        val previous = "type=${existing.transactionType};amountMinor=${existing.amountMinor}" +
            ";mode=${existing.paymentMode};date=${existing.transactionDate}"
        val updated = existing.copy(
            transactionType = type.name,
            amountMinor = amount.paise,
            paymentMode = paymentMode.name,
            transactionDate = transactionDate,
            referenceNumber = referenceNumber?.takeIf { it.isNotBlank() },
            description = description?.takeIf { it.isNotBlank() },
            notes = notes?.takeIf { it.isNotBlank() },
            version = existing.version + 1,
            updatedAt = now
        )
        db.withTransaction {
            db.transactionDao().update(updated)
            db.auditLogDao().insert(
                AuditLogEntity(
                    businessId = existing.businessId,
                    accountId = existing.accountId,
                    transactionId = transactionId,
                    action = "EDIT_TRANSACTION",
                    previousValue = previous,
                    newValue = "type=${type.name};amountMinor=${amount.paise}" +
                        ";mode=${paymentMode.name};date=$transactionDate",
                    reason = reason?.takeIf { it.isNotBlank() },
                    actor = actor.label()
                )
            )
            Outbox.enqueue(
                db, existing.businessId, Outbox.TRANSACTION, existing.uuid, Outbox.UPDATE
            )
        }
    }

    override suspend fun recordTransaction(transaction: LedgerTransaction): Result<Long> =
        runCatchingResult {
            actor.require(Permission.RECORD_CASH)
            actor.requireBusiness(transaction.businessId)
            require(AccountingEngine.validateAmount(transaction.amount)) {
                "Transaction amount must be greater than zero"
            }
            val account = db.accountDao().getById(transaction.accountId)
                ?: throw IllegalArgumentException("Account not found")
            // Enforce business isolation: the transaction must belong to the account's business.
            require(account.businessId == transaction.businessId) {
                "Transaction business does not match the account's business"
            }
            db.withTransaction {
                // Duplicate-submit protection via idempotency key, checked
                // inside the write transaction so two racing saves can't
                // both pass the check.
                val key = transaction.idempotencyKey
                if (!key.isNullOrBlank()) {
                    db.transactionDao().findByIdempotencyKey(key)?.let { return@withTransaction it.id }
                }
                val entity = transaction.toEntity().copy(
                    createdByStaffId = actor.staffId(),
                    createdBy = actor.label()
                )
                val id = db.transactionDao().insert(entity)
                db.auditLogDao().insert(
                    AuditLogEntity(
                        businessId = transaction.businessId,
                        accountId = transaction.accountId,
                        transactionId = id,
                        action = "CREATE_${transaction.type.name}",
                        newValue = "amountMinor=${transaction.amount.paise}",
                        actor = actor.label()
                    )
                )
                Outbox.enqueue(
                    db, transaction.businessId, Outbox.TRANSACTION, entity.uuid, Outbox.CREATE
                )
                id
            }
        }

    override suspend fun reverseTransaction(transactionId: Long, reason: String?): Result<Long> =
        runCatchingResult {
            actor.require(Permission.REVERSE_TXN)
            val original = db.transactionDao().getById(transactionId)
                ?: throw IllegalArgumentException("Transaction not found")
            actor.requireBusiness(original.businessId)
            require(!original.toDomain().isInvoiceLinked) {
                "Invoice entries change only through the invoice (cancel it instead)"
            }
            db.withTransaction { LedgerWrites.reverse(db, actor, original, reason) }
        }

    override suspend fun ledger(accountId: Long): Result<List<LedgerRow>> = runCatchingResult {
        val account = db.accountDao().getById(accountId)
            ?: throw IllegalArgumentException("Account not found")
        val transactions = db.transactionDao().listByAccount(accountId).map { it.toDomain() }
        AccountingEngine.buildLedger(
            account.toDomain().openingBalance,
            transactions,
            account.toDomain().relationshipType
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeLedger(accountId: Long): Flow<List<LedgerRow>> =
        db.accountDao().observeById(accountId).flatMapLatest { account ->
            if (account == null) flowOf(emptyList())
            else db.transactionDao().observeByAccount(accountId).map { list ->
                val domain = account.toDomain()
                AccountingEngine.buildLedger(
                    domain.openingBalance,
                    list.map { it.toDomain() },
                    domain.relationshipType
                )
            }
        }

    override fun observeInRange(
        businessId: Long,
        from: Long,
        to: Long
    ): Flow<List<LedgerTransaction>> =
        db.transactionDao().observeByBusinessAndRange(businessId, from, to)
            .map { list -> list.map { it.toDomain() } }

    override suspend fun transactionsInRange(
        businessId: Long,
        from: Long,
        to: Long
    ): List<LedgerTransaction> =
        db.transactionDao().listByBusinessAndRange(businessId, from, to)
            .map { it.toDomain() }

    override fun observeEntries(
        businessId: Long,
        filter: com.bahikhata.app.domain.model.EntryFilter,
        limit: Int
    ): Flow<List<com.bahikhata.app.domain.model.EntryListItem>> {
        val text = filter.query.trim()
        // "500" or "1,250.50" also finds entries of exactly that amount.
        val amount = Money.parseInput(text)?.paise ?: -1L
        return db.transactionDao().observeEntries(
            businessId = businessId,
            query = escapeLike(text),
            amountMinor = amount,
            type = filter.type?.name,
            mode = filter.mode?.name,
            from = filter.from,
            to = filter.to,
            limit = limit.coerceIn(1, 10_000)
        ).map { rows ->
            rows.map { com.bahikhata.app.domain.model.EntryListItem(it.tx.toDomain(), it.accountName) }
        }
    }
}

class BusinessRepositoryImpl @Inject constructor(
    private val db: BahiKhataDatabase,
    private val actor: ActorSource = ActorSource.OWNER
) : BusinessRepository {

    override fun observeBusinesses(): Flow<List<Business>> =
        db.businessDao().observeActive().map { list -> list.map { it.toDomain() } }

    override fun observeBusiness(businessId: Long): Flow<Business?> =
        db.businessDao().observeById(businessId).map { it?.toDomain() }

    override suspend fun listBusinesses(): List<Business> =
        db.businessDao().listActive().map { it.toDomain() }

    override suspend fun getBusiness(businessId: Long): Business? =
        db.businessDao().getById(businessId)?.toDomain()

    override suspend fun saveBusiness(business: Business): Result<Long> = runCatchingResult {
        actor.require(Permission.MANAGE_SETTINGS)
        if (business.id != 0L) actor.requireBusiness(business.id)
        require(business.name.isNotBlank()) { "Business name cannot be empty" }
        Outbox.atomic(db) {
            if (business.id == 0L) {
                val entity = business.toEntity()
                val id = db.businessDao().insert(entity)
                Outbox.enqueue(db, id, Outbox.BUSINESS, entity.uuid, Outbox.CREATE)
                id
            } else {
                val existing = db.businessDao().getById(business.id)
                    ?: throw IllegalArgumentException("Business not found")
                // Preserve immutable sync identity; update in place so existing
                // account/transaction references stay intact.
                db.businessDao().update(
                    business.toEntity().copy(
                        uuid = existing.uuid,
                        createdAt = existing.createdAt
                    )
                )
                Outbox.enqueue(db, business.id, Outbox.BUSINESS, existing.uuid, Outbox.UPDATE)
                business.id
            }
        }
    }

    override suspend fun archiveBusiness(businessId: Long): Result<Unit> = runCatchingResult {
        actor.require(Permission.MANAGE_SETTINGS)
        actor.requireBusiness(businessId)
        val business = db.businessDao().getById(businessId)
            ?: throw IllegalArgumentException("Business not found")
        Outbox.atomic(db) {
            db.businessDao().archive(businessId)
            Outbox.enqueue(db, businessId, Outbox.BUSINESS, business.uuid, Outbox.ARCHIVE)
        }
    }

    override suspend fun getUpiConfig(businessId: Long): UpiConfig? {
        val settings = db.settingsDao().getBusinessSettings(businessId)
        val upiId = settings?.defaultUpiId?.takeIf { it.isNotBlank() } ?: return null
        return UpiConfig(
            upiId = upiId,
            merchantName = settings.merchantName?.takeIf { it.isNotBlank() }
                ?: db.businessDao().getById(businessId)?.name.orEmpty()
        )
    }

    override suspend fun getBusinessPrefs(businessId: Long): BusinessPrefs {
        val settings = db.settingsDao().getBusinessSettings(businessId)
            ?: return BusinessPrefs()
        return BusinessPrefs(
            currencyCode = settings.currencyCode
                .takeIf { it in BusinessPrefs.SUPPORTED_CURRENCIES } ?: "INR",
            dateFormat = settings.dateFormat
                .takeIf { it in BusinessPrefs.SUPPORTED_DATE_FORMATS } ?: "dd MMM yyyy",
            fyStartMonth = settings.financialYearStartMonth.coerceIn(1, 12),
            defaultPaymentMode = runCatching {
                PaymentMode.valueOf(settings.defaultPaymentMode)
            }.getOrDefault(PaymentMode.CASH)
        )
    }

    override suspend fun saveBusinessPrefs(
        businessId: Long,
        prefs: BusinessPrefs
    ): Result<Unit> = runCatchingResult {
        actor.require(Permission.MANAGE_SETTINGS)
        actor.requireBusiness(businessId)
        require(prefs.currencyCode in BusinessPrefs.SUPPORTED_CURRENCIES) {
            "Unsupported currency"
        }
        require(prefs.dateFormat in BusinessPrefs.SUPPORTED_DATE_FORMATS) {
            "Unsupported date format"
        }
        require(prefs.fyStartMonth in 1..12) {
            "Financial-year month must be 1..12"
        }
        db.businessDao().getById(businessId)
            ?: throw IllegalArgumentException("Business not found")
        val existing = db.settingsDao().getBusinessSettings(businessId)
        db.settingsDao().putBusinessSettings(
            (existing ?: BusinessSettingsEntity(businessId = businessId)).copy(
                currencyCode = prefs.currencyCode,
                dateFormat = prefs.dateFormat,
                financialYearStartMonth = prefs.fyStartMonth,
                defaultPaymentMode = prefs.defaultPaymentMode.name,
                updatedAt = System.currentTimeMillis()
            )
        )
        // Keep the business row's own currency in sync (used by PDF export).
        db.businessDao().getById(businessId)?.let { business ->
            if (business.currencyCode != prefs.currencyCode) {
                db.businessDao().update(business.copy(currencyCode = prefs.currencyCode))
            }
        }
    }

    override suspend fun saveUpiConfig(
        businessId: Long,
        upiId: String,
        merchantName: String
    ): Result<Unit> = runCatchingResult {
        actor.require(Permission.MANAGE_SETTINGS)
        actor.requireBusiness(businessId)
        require(UpiHelper.isValidUpiId(upiId)) {
            "Enter a valid UPI ID (name@bank)"
        }
        db.businessDao().getById(businessId)
            ?: throw IllegalArgumentException("Business not found")
        val existing = db.settingsDao().getBusinessSettings(businessId)
        db.settingsDao().putBusinessSettings(
            (existing ?: BusinessSettingsEntity(businessId = businessId)).copy(
                defaultUpiId = upiId.trim(),
                merchantName = merchantName.trim().ifBlank { null },
                updatedAt = System.currentTimeMillis()
            )
        )
    }
}
