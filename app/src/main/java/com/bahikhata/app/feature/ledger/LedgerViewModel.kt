package com.bahikhata.app.feature.ledger

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bahikhata.app.core.common.Result
import com.bahikhata.app.core.util.CsvExporter
import com.bahikhata.app.core.util.DateUtils
import com.bahikhata.app.core.util.PdfGenerator
import com.bahikhata.app.domain.model.Account
import com.bahikhata.app.domain.model.Business
import com.bahikhata.app.domain.model.LedgerRow
import com.bahikhata.app.domain.repository.AccountRepository
import com.bahikhata.app.domain.repository.BusinessRepository
import com.bahikhata.app.domain.repository.SettingsRepository
import com.bahikhata.app.domain.repository.TransactionRepository
import com.bahikhata.app.domain.usecase.GetLedgerUseCase
import com.bahikhata.app.domain.usecase.ReverseTransactionUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LedgerUiState(
    val account: Account? = null,
    val business: Business? = null,
    val rows: List<LedgerRow> = emptyList(),
    val currencyCode: String = "INR",
    val datePattern: String = "dd MMM yyyy",
    val isLoading: Boolean = true,
    val error: String? = null,
    /** One-off, non-fatal message (e.g. a failed reversal). */
    val message: String? = null,
    val generatedFile: File? = null
)

@HiltViewModel
class LedgerViewModel @Inject constructor(
    private val ledgerUseCase: GetLedgerUseCase,
    private val reverseUseCase: ReverseTransactionUseCase,
    private val accounts: AccountRepository,
    private val businesses: BusinessRepository,
    private val settings: SettingsRepository,
    val session: com.bahikhata.app.core.security.StaffSession,
    savedStateHandle: SavedStateHandle,
    private val transactions: TransactionRepository
) : ViewModel() {

    private val accountId: Long = savedStateHandle.get<Long>("accountId") ?: -1L

    private val _state = MutableStateFlow(LedgerUiState())
    val state: StateFlow<LedgerUiState> = _state

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query

    private val _from = MutableStateFlow<Long?>(null)
    val from: StateFlow<Long?> = _from

    private val _to = MutableStateFlow<Long?>(null)
    val to: StateFlow<Long?> = _to

    private var observeJob: kotlinx.coroutines.Job? = null

    init {
        refresh()
    }

    /**
     * Subscribes to the account and its entries. The ledger stays live, so
     * returning from add/edit screens always shows current balances.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun refresh() {
        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            combine(
                accounts.observeAccount(accountId),
                transactions.observeLedger(accountId)
            ) { account, rows -> account to rows }
                .collectLatest { (account, rows) ->
                    if (account == null) {
                        _state.value = LedgerUiState(isLoading = false, error = "Account not found")
                        return@collectLatest
                    }
                    val business = businesses.getBusiness(account.businessId)
                    val prefs = businesses.getBusinessPrefs(account.businessId)
                    _state.value = _state.value.copy(
                        account = account,
                        business = business,
                        rows = rows,
                        currencyCode = prefs.currencyCode,
                        datePattern = prefs.dateFormat,
                        isLoading = false,
                        error = null
                    )
                }
        }
    }

    fun reverseTransaction(transactionId: Long, reason: String?) {
        viewModelScope.launch {
            when (val result = reverseUseCase(transactionId, reason?.takeIf { it.isNotBlank() })) {
                is Result.Error -> _state.value = _state.value.copy(message = result.message)
                else -> Unit
            }
        }
    }

    fun consumeMessage() {
        _state.value = _state.value.copy(message = null)
    }

    /** Rows matching the on-screen search and date filters. */
    fun visibleRows(): List<LedgerRow> =
        filterRows(_state.value.rows, _query.value, _from.value, _to.value)

    fun generatePdf(context: android.content.Context) {
        viewModelScope.launch {
            val current = _state.value
            val account = current.account ?: return@launch
            val business = current.business ?: return@launch
            val rows = visibleRows()
            val pattern = current.datePattern
            // Balances are running balances over the full history, so the
            // statement's opening is the balance just before the first
            // visible row and its closing is the last visible balance.
            val firstIndex = rows.firstOrNull()?.let { current.rows.indexOf(it) } ?: -1
            val opening = if (firstIndex > 0) current.rows[firstIndex - 1].runningBalance
            else account.openingBalance
            val closing = rows.lastOrNull()?.runningBalance
                ?: current.rows.lastOrNull()?.runningBalance ?: account.openingBalance
            val start = _from.value ?: rows.firstOrNull()?.transaction?.transactionDate
                ?: System.currentTimeMillis()
            val end = _to.value ?: System.currentTimeMillis()
            val file = withContext(Dispatchers.IO) {
                PdfGenerator.generateStatement(
                    context = context,
                    business = business,
                    account = account,
                    rows = rows,
                    periodLabel = DateUtils.formatDay(start, pattern = pattern) +
                        " - " + DateUtils.formatDay(end, pattern = pattern),
                    openingPaise = opening.paise,
                    closingPaise = closing.paise
                )
            }
            _state.value = _state.value.copy(generatedFile = file)
        }
    }

    fun generateCsv(context: android.content.Context) {
        viewModelScope.launch {
            val rows = visibleRows()
            val file = withContext(Dispatchers.IO) {
                CsvExporter.exportLedger(context, accountId, rows)
            }
            _state.value = _state.value.copy(generatedFile = file)
        }
    }

    fun consumeFile() {
        _state.value = _state.value.copy(generatedFile = null)
    }

    fun setQuery(q: String) {
        _query.value = q
    }

    fun setFrom(millis: Long?) {
        _from.value = millis?.let { DateUtils.startOfDay(it) }
    }

    fun setTo(millis: Long?) {
        _to.value = millis?.let { DateUtils.endOfDay(it) }
    }

    fun clearDateFilter() {
        _from.value = null
        _to.value = null
    }

    fun archiveAccount(onDone: () -> Unit) {
        viewModelScope.launch {
            when (val result = accounts.archiveAccount(accountId)) {
                is Result.Success -> onDone()
                is Result.Error -> _state.value = _state.value.copy(message = result.message)
                Result.Loading -> Unit
            }
        }
    }

    companion object {
        /** Filters only hide rows; running balances come from full history. */
        fun filterRows(
            rows: List<LedgerRow>,
            query: String,
            from: Long?,
            to: Long?
        ): List<LedgerRow> {
            val dayStart = from?.let { DateUtils.startOfDay(it) }
            val dayEnd = to?.let { DateUtils.endOfDay(it) }
            return rows.filter { row ->
                val tx = row.transaction
                val matchesQuery = query.isBlank() ||
                    tx.description?.contains(query, ignoreCase = true) == true ||
                    tx.type.name.contains(query, ignoreCase = true) ||
                    tx.referenceNumber?.contains(query, ignoreCase = true) == true ||
                    tx.notes?.contains(query, ignoreCase = true) == true
                val afterFrom = dayStart == null || tx.transactionDate >= dayStart
                val beforeTo = dayEnd == null || tx.transactionDate <= dayEnd
                matchesQuery && afterFrom && beforeTo
            }
        }
    }
}
