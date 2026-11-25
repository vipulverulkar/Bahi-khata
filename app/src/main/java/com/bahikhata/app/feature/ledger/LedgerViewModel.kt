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
import com.bahikhata.app.domain.usecase.GetLedgerUseCase
import com.bahikhata.app.domain.usecase.ReverseTransactionUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val accountId: Long = savedStateHandle.get<Long>("accountId") ?: -1L

    private val _state = MutableStateFlow(LedgerUiState())
    val state: StateFlow<LedgerUiState> = _state

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.value = LedgerUiState(isLoading = true)
            val account = accounts.getAccount(accountId)
            if (account == null) {
                _state.value = LedgerUiState(isLoading = false, error = "Account not found")
                return@launch
            }
            val business = businesses.getBusiness(account.businessId)
            val prefs = businesses.getBusinessPrefs(account.businessId)
            when (val result = ledgerUseCase(accountId)) {
                is Result.Success -> _state.value = LedgerUiState(
                    account = account,
                    business = business,
                    rows = result.data,
                    currencyCode = prefs.currencyCode,
                    datePattern = prefs.dateFormat,
                    isLoading = false
                )
                is Result.Error -> _state.value = LedgerUiState(
                    account = account,
                    business = business,
                    currencyCode = prefs.currencyCode,
                    datePattern = prefs.dateFormat,
                    isLoading = false,
                    error = result.message
                )
                Result.Loading -> Unit
            }
        }
    }

    fun reverseTransaction(transactionId: Long, reason: String?) {
        viewModelScope.launch {
            reverseUseCase(transactionId, reason)
            refresh()
        }
    }

    fun generatePdf(context: android.content.Context) {
        viewModelScope.launch {
            val current = _state.value
            val account = current.account ?: return@launch
            val business = current.business ?: return@launch
            val closing = current.rows.lastOrNull()?.runningBalance ?: account.openingBalance
            val file = withContext(Dispatchers.IO) {
                PdfGenerator.generateStatement(
                    context = context,
                    business = business,
                    account = account,
                    rows = current.rows,
                    periodLabel = DateUtils.formatDay(
                        current.rows.firstOrNull()?.transaction?.transactionDate
                            ?: System.currentTimeMillis()
                    ) + " - " + DateUtils.formatDay(System.currentTimeMillis()),
                    openingPaise = account.openingBalance.paise,
                    closingPaise = closing.paise
                )
            }
            _state.value = current.copy(generatedFile = file)
        }
    }

    fun generateCsv(context: android.content.Context) {
        viewModelScope.launch {
            val current = _state.value
            val file = withContext(Dispatchers.IO) {
                CsvExporter.exportLedger(context, accountId, current.rows)
            }
            _state.value = current.copy(generatedFile = file)
        }
    }

    fun consumeFile() {
        _state.value = _state.value.copy(generatedFile = null)
    }

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query

    private val _from = MutableStateFlow<Long?>(null)
    val from: StateFlow<Long?> = _from

    private val _to = MutableStateFlow<Long?>(null)
    val to: StateFlow<Long?> = _to

    fun setQuery(q: String) {
        _query.value = q
    }

    fun setFrom(millis: Long?) {
        _from.value = millis
    }

    fun setTo(millis: Long?) {
        _to.value = millis
    }

    fun clearDateFilter() {
        _from.value = null
        _to.value = null
    }

    fun archiveAccount(onDone: () -> Unit) {
        viewModelScope.launch {
            when (val result = accounts.archiveAccount(accountId)) {
                is Result.Success -> onDone()
                is Result.Error -> _state.value = _state.value.copy(error = result.message)
                Result.Loading -> Unit
            }
        }
    }
}
