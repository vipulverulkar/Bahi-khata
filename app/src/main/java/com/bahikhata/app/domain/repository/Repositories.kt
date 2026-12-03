package com.bahikhata.app.domain.repository

import com.bahikhata.app.core.common.Result
import com.bahikhata.app.domain.model.Account
import com.bahikhata.app.domain.model.AccountSummary
import com.bahikhata.app.domain.model.Business
import com.bahikhata.app.domain.model.Attachment
import com.bahikhata.app.domain.model.BusinessPrefs
import com.bahikhata.app.domain.model.Invoice
import com.bahikhata.app.domain.model.InvoiceItem
import com.bahikhata.app.domain.model.InvoiceStatus
import com.bahikhata.app.domain.model.StaffMember
import com.bahikhata.app.domain.model.StaffRole
import com.bahikhata.app.domain.model.StockItem
import com.bahikhata.app.domain.model.StockMovement
import com.bahikhata.app.domain.model.InvoiceSummary
import com.bahikhata.app.domain.model.LedgerRow
import com.bahikhata.app.domain.model.UpiConfig
import com.bahikhata.app.domain.model.LedgerTransaction
import com.bahikhata.app.domain.model.PaymentMode
import com.bahikhata.app.domain.model.TransactionType
import com.bahikhata.app.core.util.Money
import kotlinx.coroutines.flow.Flow

interface AccountRepository {
    fun observeAccounts(businessId: Long): Flow<List<Account>>
    fun observeAccount(accountId: Long): Flow<Account?>
    suspend fun getAccount(accountId: Long): Account?
    suspend fun saveAccount(account: Account): Result<Long>
    suspend fun archiveAccount(accountId: Long): Result<Unit>
    suspend fun accountSummary(accountId: Long): Result<AccountSummary>
    /**
     * Live summaries (closing balance, totals) for every active account of a
     * business. Re-emits when accounts OR transactions change.
     */
    fun observeAccountSummaries(businessId: Long): Flow<List<AccountSummary>>
    /** True when the account has any ledger entries. */
    suspend fun hasTransactions(accountId: Long): Boolean
    fun searchAccounts(businessId: Long, query: String): Flow<List<Account>>
    suspend fun countByRelationship(businessId: Long, relationship: String): Int
}

interface TransactionRepository {
    fun observeByAccount(accountId: Long): Flow<List<LedgerTransaction>>
    fun observeRecent(businessId: Long, limit: Int = 20): Flow<List<LedgerTransaction>>
    suspend fun getTransaction(transactionId: Long): LedgerTransaction?
    fun observeAttachments(transactionId: Long): Flow<List<Attachment>>
    suspend fun addAttachment(
        transactionId: Long,
        filePath: String,
        mimeType: String
    ): Result<Long>
    suspend fun removeAttachment(attachmentId: Long): Result<Unit>
    suspend fun recordTransaction(transaction: LedgerTransaction): Result<Long>
    suspend fun editTransaction(
        transactionId: Long,
        amount: Money,
        type: TransactionType,
        paymentMode: PaymentMode,
        transactionDate: Long,
        description: String?,
        referenceNumber: String?,
        notes: String?,
        reason: String?
    ): Result<Unit>
    suspend fun reverseTransaction(transactionId: Long, reason: String?): Result<Long>
    suspend fun ledger(accountId: Long): Result<List<LedgerRow>>
    /** Live ledger rows; re-emits when the account or its entries change. */
    fun observeLedger(accountId: Long): Flow<List<LedgerRow>>
    /** Live transactions of a business in [from, to] (inclusive). */
    fun observeInRange(businessId: Long, from: Long, to: Long): Flow<List<LedgerTransaction>>
    suspend fun transactionsInRange(businessId: Long, from: Long, to: Long): List<LedgerTransaction>
    /** Entries list (newest first) with search and filters, up to [limit] rows. */
    fun observeEntries(
        businessId: Long,
        filter: com.bahikhata.app.domain.model.EntryFilter,
        limit: Int
    ): Flow<List<com.bahikhata.app.domain.model.EntryListItem>>
}

interface BusinessRepository {
    fun observeBusinesses(): Flow<List<Business>>
    fun observeBusiness(businessId: Long): Flow<Business?>
    suspend fun listBusinesses(): List<Business>
    suspend fun getBusiness(businessId: Long): Business?
    suspend fun saveBusiness(business: Business): Result<Long>
    suspend fun archiveBusiness(businessId: Long): Result<Unit>
    suspend fun getUpiConfig(businessId: Long): UpiConfig?
    suspend fun saveUpiConfig(businessId: Long, upiId: String, merchantName: String): Result<Unit>
    suspend fun getBusinessPrefs(businessId: Long): BusinessPrefs
    suspend fun saveBusinessPrefs(businessId: Long, prefs: BusinessPrefs): Result<Unit>
}

interface StaffRepository {
    fun observeStaff(businessId: Long): Flow<List<StaffMember>>
    suspend fun getStaff(staffId: Long): StaffMember?
    suspend fun createStaff(
        businessId: Long,
        name: String,
        phone: String?,
        role: StaffRole,
        pin: String,
        assignable: Set<StaffRole>
    ): Result<Long>
    suspend fun updateStaff(
        staffId: Long,
        name: String,
        phone: String?,
        role: StaffRole,
        assignable: Set<StaffRole>
    ): Result<Unit>
    suspend fun resetPin(staffId: Long, newPin: String): Result<Unit>
    suspend fun archiveStaff(staffId: Long): Result<Unit>
    suspend fun verifyPin(staffId: Long, pin: String): Boolean
}

interface StockRepository {
    fun observeItems(businessId: Long): Flow<List<StockItem>>
    fun searchItems(businessId: Long, query: String): Flow<List<StockItem>>
    suspend fun getItem(itemId: Long): StockItem?
    suspend fun saveItem(item: StockItem): Result<Long>
    suspend fun archiveItem(itemId: Long): Result<Unit>
    suspend fun adjustStock(itemId: Long, deltaMilli: Long, reason: String?): Result<Unit>
    suspend fun movements(itemId: Long): List<StockMovement>
    suspend fun lowStock(businessId: Long): List<StockItem>
}

interface InvoiceRepository {
    fun observeInvoices(businessId: Long): Flow<List<InvoiceSummary>>
    suspend fun getInvoice(invoiceId: Long): Invoice?
    suspend fun createInvoice(
        businessId: Long,
        accountId: Long?,
        issueDate: Long,
        dueDate: Long?,
        placeOfSupply: String?,
        isInterState: Boolean,
        notes: String?,
        items: List<InvoiceItem>,
        kind: com.bahikhata.app.domain.model.InvoiceKind =
            com.bahikhata.app.domain.model.InvoiceKind.INVOICE
    ): Result<Long>
    /**
     * Allowed transitions: ISSUED -> PAID | CANCELLED, PAID -> CANCELLED.
     * Linked ledger entries are recorded or reversed in the same transaction.
     */
    suspend fun setStatus(
        invoiceId: Long,
        status: InvoiceStatus,
        paymentMode: PaymentMode = PaymentMode.CASH
    ): Result<Unit>
    /**
     * Replaces an unpaid invoice's items and details. The number, customer
     * and financial year stay fixed; the khata charge and stock follow.
     */
    suspend fun updateInvoice(
        invoiceId: Long,
        issueDate: Long,
        dueDate: Long?,
        placeOfSupply: String?,
        isInterState: Boolean,
        notes: String?,
        items: List<InvoiceItem>
    ): Result<Unit>
    /**
     * Issues a credit note against an invoice (returns, discounts). Lowers
     * the customer's balance and returns stocked items to stock.
     */
    suspend fun createCreditNote(
        originalInvoiceId: Long,
        issueDate: Long,
        notes: String?,
        items: List<InvoiceItem>
    ): Result<Long>
    /** Credit notes raised against an invoice, oldest first. */
    suspend fun creditNotes(invoiceId: Long): List<InvoiceSummary>
    /** Invoices and credit notes issued in [from, to], with items (for reports). */
    fun observeInRange(businessId: Long, from: Long, to: Long): Flow<List<Invoice>>
}

/** When a reminder was last sent to each account, and logging new ones. */
interface ReminderRepository {
    /** accountId -> (last sent millis, times sent). */
    fun observeLastSent(businessId: Long): Flow<Map<Long, Pair<Long, Int>>>
    suspend fun logSent(accountId: Long, channel: String, message: String, amountMinor: Long): Result<Unit>
}

interface AuditRepository {
    /**
     * Activity log, newest first. Empty for users without settings access:
     * the log shows every staff member's actions. [actions] null = all.
     */
    fun observeLog(businessId: Long, actions: List<String>?, limit: Int): Flow<List<com.bahikhata.app.domain.model.AuditEntry>>
}

interface SettingsRepository {
    suspend fun setActiveBusinessId(id: Long?)
    fun observeActiveBusinessId(): Flow<Long?>
    suspend fun getActiveBusinessId(): Long?
    suspend fun setOnboardingDone(done: Boolean)
    fun observeOnboardingDone(): Flow<Boolean>
    suspend fun setLanguage(code: String)
    fun observeLanguage(): Flow<String>
    suspend fun setTheme(name: String)
    fun observeTheme(): Flow<String>
    fun observeBiometricEnabled(): Flow<Boolean>
    suspend fun setBiometricEnabled(enabled: Boolean)
    fun observeAutoBackup(): Flow<Boolean>
    suspend fun setAutoBackup(enabled: Boolean)
    fun observeSecureScreen(): Flow<Boolean>
    suspend fun setSecureScreen(enabled: Boolean)
    fun observeDueAlerts(): Flow<Boolean>
    suspend fun setDueAlerts(enabled: Boolean)
    fun observeReminderLeadDays(): Flow<Int>
    suspend fun setReminderLeadDays(days: Int)
    fun observeReminderTemplate(): Flow<String?>
    suspend fun setReminderTemplate(template: String?)
}
