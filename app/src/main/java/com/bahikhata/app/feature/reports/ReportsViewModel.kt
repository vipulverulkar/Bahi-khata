package com.bahikhata.app.feature.reports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bahikhata.app.core.util.DateUtils
import com.bahikhata.app.core.util.Money
import com.bahikhata.app.domain.accounting.AccountingEngine
import com.bahikhata.app.domain.model.Account
import com.bahikhata.app.domain.model.LedgerTransaction
import com.bahikhata.app.domain.model.PaymentMode
import com.bahikhata.app.domain.model.ReportBucket
import com.bahikhata.app.domain.model.TransactionType
import com.bahikhata.app.domain.repository.AccountRepository
import com.bahikhata.app.domain.repository.BusinessRepository
import com.bahikhata.app.domain.repository.SettingsRepository
import com.bahikhata.app.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class ReportUiState(
    val transactions: List<LedgerTransaction> = emptyList(),
    val buckets: List<ReportBucket> = emptyList(),
    val totalReceived: Money = Money.ZERO,
    val totalPaid: Money = Money.ZERO,
    val net: Money = Money.ZERO,
    val count: Int = 0,
    val currencyCode: String = "INR",
    val datePattern: String = "dd MMM yyyy",
    val isLoading: Boolean = true
)

@HiltViewModel
class ReportsViewModel @Inject constructor(
    private val transactions: TransactionRepository,
    private val accounts: AccountRepository,
    private val businesses: BusinessRepository,
    private val settings: SettingsRepository
) : ViewModel() {

    private val _state = MutableStateFlow(ReportUiState())
    val state: StateFlow<ReportUiState> = _state

    private val _from = MutableStateFlow(DateUtils.startOfToday() - 30L * 86_400_000L)
    val from: StateFlow<Long> = _from

    private val _to = MutableStateFlow(DateUtils.startOfToday() + 86_400_000L)
    val to: StateFlow<Long> = _to

    private val _accountId = MutableStateFlow<Long?>(null)
    val accountId: StateFlow<Long?> = _accountId

    private val _type = MutableStateFlow<TransactionType?>(null)
    val type: StateFlow<TransactionType?> = _type

    private val _paymentMode = MutableStateFlow<PaymentMode?>(null)
    val paymentMode: StateFlow<PaymentMode?> = _paymentMode

    private val _accountOptions = MutableStateFlow<List<Account>>(emptyList())
    val accountOptions: StateFlow<List<Account>> = _accountOptions

    init {
        load()
    }

    fun setFrom(millis: Long) {
        _from.value = millis
        load()
    }

    fun setTo(millis: Long) {
        _to.value = millis
        load()
    }

    fun setAccount(id: Long?) {
        _accountId.value = id
        load()
    }

    fun setType(type: TransactionType?) {
        _type.value = type
        load()
    }

    fun setPaymentMode(mode: PaymentMode?) {
        _paymentMode.value = mode
        load()
    }

    /** Jumps the range to the current financial year (per business prefs). */
    fun applyFinancialYear() {
        viewModelScope.launch {
            val businessId = settings.getActiveBusinessId() ?: return@launch
            val prefs = businesses.getBusinessPrefs(businessId)
            val cal = java.util.Calendar.getInstance()
            val year = cal.get(java.util.Calendar.YEAR)
            val monthNow = cal.get(java.util.Calendar.MONTH) + 1
            val startYear = if (monthNow >= prefs.fyStartMonth) year else year - 1
            val fromCal = java.util.Calendar.getInstance().apply {
                clear()
                set(startYear, prefs.fyStartMonth - 1, 1)
            }
            val toCal = java.util.Calendar.getInstance().apply {
                clear()
                set(startYear + 1, prefs.fyStartMonth - 1, 1)
                add(java.util.Calendar.DAY_OF_MONTH, -1)
            }
            _from.value = fromCal.timeInMillis
            _to.value = DateUtils.startOfDay(toCal.timeInMillis) + 86_400_000L - 1
            load()
        }
    }

    fun load() {
        viewModelScope.launch {
            _state.value = ReportUiState(isLoading = true)
            val businessId = settings.getActiveBusinessId()
            if (businessId == null) {
                _state.value = ReportUiState(isLoading = false)
                return@launch
            }
            val prefs = businesses.getBusinessPrefs(businessId)
            val options = accounts.observeAccounts(businessId).first()
            _accountOptions.value = options
            // Drop a stale account selection (e.g. after business switch).
            val accountFilter = _accountId.value?.takeIf { id ->
                options.any { it.id == id }
            }
            _accountId.value = accountFilter

            var list = transactions
                .transactionsInRange(businessId, _from.value, _to.value)
                .filter { !it.isReversed }
            accountFilter?.let { id -> list = list.filter { it.accountId == id } }
            _type.value?.let { t -> list = list.filter { it.type == t } }
            _paymentMode.value?.let { m -> list = list.filter { it.paymentMode == m } }

            val received = list.filter { it.type == TransactionType.RECEIVED }
                .fold(Money.ZERO) { acc, tx -> acc + tx.amount }
            val paid = list.filter { it.type == TransactionType.PAID }
                .fold(Money.ZERO) { acc, tx -> acc + tx.amount }
            _state.value = ReportUiState(
                transactions = list,
                buckets = AccountingEngine.bucketize(list, _from.value, _to.value),
                totalReceived = received,
                totalPaid = paid,
                net = received - paid,
                count = list.size,
                currencyCode = prefs.currencyCode,
                datePattern = prefs.dateFormat,
                isLoading = false
            )
        }
    }
}
