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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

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

    // Range is inclusive: from = start of the first day, to = last
    // millisecond of the last day (default: the last 30 days incl. today).
    private val _from = MutableStateFlow(DateUtils.startOfDay(DateUtils.startOfToday() - 30L * 86_400_000L))
    val from: StateFlow<Long> = _from

    private val _to = MutableStateFlow(DateUtils.endOfDay(System.currentTimeMillis()))
    val to: StateFlow<Long> = _to

    private val _accountId = MutableStateFlow<Long?>(null)
    val accountId: StateFlow<Long?> = _accountId

    private val _type = MutableStateFlow<TransactionType?>(null)
    val type: StateFlow<TransactionType?> = _type

    private val _paymentMode = MutableStateFlow<PaymentMode?>(null)
    val paymentMode: StateFlow<PaymentMode?> = _paymentMode

    private val _accountOptions = MutableStateFlow<List<Account>>(emptyList())
    val accountOptions: StateFlow<List<Account>> = _accountOptions

    private var job: kotlinx.coroutines.Job? = null

    init {
        load()
    }

    fun setFrom(millis: Long) {
        _from.value = DateUtils.startOfDay(millis)
    }

    fun setTo(millis: Long) {
        _to.value = DateUtils.endOfDay(millis)
    }

    fun setAccount(id: Long?) {
        _accountId.value = id
    }

    fun setType(type: TransactionType?) {
        _type.value = type
    }

    fun setPaymentMode(mode: PaymentMode?) {
        _paymentMode.value = mode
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
            _to.value = DateUtils.endOfDay(toCal.timeInMillis)
        }
    }

    private data class Params(
        val businessId: Long?,
        val from: Long,
        val to: Long,
        val accountId: Long?,
        val type: TransactionType?,
        val mode: PaymentMode?
    )

    /**
     * (Re)starts the live report. It follows the active business, every
     * filter, and new or edited entries; flatMapLatest drops stale queries
     * so results can never arrive out of order.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun load() {
        job?.cancel()
        job = viewModelScope.launch {
            val filters = combine(_accountId, _type, _paymentMode) { a, t, m -> Triple(a, t, m) }
            combine(settings.observeActiveBusinessId(), _from, _to, filters) { b, f, t, x ->
                Params(b, f, t, x.first, x.second, x.third)
            }.flatMapLatest { p ->
                if (p.businessId == null) flowOf(null)
                else combine(
                    accounts.observeAccounts(p.businessId),
                    transactions.observeInRange(p.businessId, p.from, p.to)
                ) { options, txs -> Triple(p, options, txs) }
            }.collectLatest { result ->
                if (result == null) {
                    _accountOptions.value = emptyList()
                    _state.value = ReportUiState(isLoading = false)
                    return@collectLatest
                }
                val (p, options, all) = result
                _accountOptions.value = options
                // Drop a stale account selection (e.g. after business switch).
                val accountFilter = p.accountId?.takeIf { id -> options.any { it.id == id } }
                if (accountFilter != p.accountId) _accountId.value = accountFilter
                val prefs = businesses.getBusinessPrefs(p.businessId!!)
                var list = all.filter { !it.isReversed }
                accountFilter?.let { id -> list = list.filter { it.accountId == id } }
                p.type?.let { t -> list = list.filter { it.type == t } }
                p.mode?.let { m -> list = list.filter { it.paymentMode == m } }
                val received = list.filter { it.type == TransactionType.RECEIVED }
                    .fold(Money.ZERO) { acc, tx -> acc + tx.amount }
                val paid = list.filter { it.type == TransactionType.PAID }
                    .fold(Money.ZERO) { acc, tx -> acc + tx.amount }
                _state.value = ReportUiState(
                    transactions = list,
                    buckets = AccountingEngine.bucketize(list, p.from, p.to),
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
}
