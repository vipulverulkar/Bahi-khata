package com.bahikhata.app.feature.reminders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bahikhata.app.core.util.DateUtils
import com.bahikhata.app.domain.accounting.AccountingEngine
import com.bahikhata.app.domain.model.Account
import com.bahikhata.app.domain.model.AccountSummary
import com.bahikhata.app.domain.repository.AccountRepository
import com.bahikhata.app.domain.repository.BusinessRepository
import com.bahikhata.app.domain.repository.ReminderRepository
import com.bahikhata.app.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class OutstandingAccount(
    val account: Account,
    val summary: AccountSummary,
    /** Last time a reminder was opened for this account, if ever. */
    val lastReminded: Long? = null,
    val timesReminded: Int = 0
) {
    fun isOverdue(today: Long = DateUtils.startOfToday()): Boolean =
        account.dueDate?.let { it < today } == true

    fun isDueToday(today: Long = DateUtils.startOfToday()): Boolean =
        account.dueDate == today
}

/** A bulk run: who is left to remind, and how many were in it. */
data class BulkQueue(val remaining: List<Long>, val total: Int) {
    val current: Long? get() = remaining.firstOrNull()
    val position: Int get() = total - remaining.size + 1
}

@HiltViewModel
class RemindersViewModel @Inject constructor(
    private val accounts: AccountRepository,
    private val businesses: BusinessRepository,
    private val reminders: ReminderRepository,
    private val settings: SettingsRepository
) : ViewModel() {

    private val _outstanding = MutableStateFlow<List<OutstandingAccount>>(emptyList())
    val outstanding: StateFlow<List<OutstandingAccount>> = _outstanding

    private val _businessName = MutableStateFlow("")
    val businessName: StateFlow<String> = _businessName

    private val _selected = MutableStateFlow<Set<Long>>(emptySet())
    val selected: StateFlow<Set<Long>> = _selected

    private val _queue = MutableStateFlow<BulkQueue?>(null)
    val queue: StateFlow<BulkQueue?> = _queue

    val template: StateFlow<String?> = settings.observeReminderTemplate()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val leadDays: StateFlow<Int> = settings.observeReminderLeadDays()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 3)

    fun saveTemplate(template: String?) {
        viewModelScope.launch { settings.setReminderTemplate(template) }
    }

    /** Due-driven subset for one-tap auto runs (overdue + due + upcoming). */
    fun autoDue(leadDays: Int = 3): List<OutstandingAccount> =
        AutoReminderPolicy.autoQueue(_outstanding.value, DateUtils.startOfToday(), leadDays)

    /** Selects the auto queue and starts stepping through it. */
    fun startAutoBulk(leadDays: Int = 3) {
        val order = autoDue(leadDays).map { it.account.id }
        _selected.value = order.toSet()
        if (order.isNotEmpty()) _queue.value = BulkQueue(order, order.size)
    }

    init {
        refresh()
    }

    private var job: kotlinx.coroutines.Job? = null

    /** Starts (or restarts) the live list of accounts that owe us money. */
    fun refresh() {
        job?.cancel()
        job = viewModelScope.launch {
            settings.observeActiveBusinessId().collectLatest { businessId ->
                _selected.value = emptySet()
                _queue.value = null
                if (businessId == null) {
                    _outstanding.value = emptyList()
                    return@collectLatest
                }
                _businessName.value = businesses.getBusiness(businessId)?.name.orEmpty()
                combine(
                    accounts.observeAccountSummaries(businessId),
                    reminders.observeLastSent(businessId)
                ) { summaries, sent -> summaries to sent }.collect { (summaries, sent) ->
                    _outstanding.value = sortForReminders(
                        // Only money owed TO us: a positive supplier balance means
                        // we owe them, so it must never trigger a payment request.
                        summaries.filter {
                            AccountingEngine.directionOf(
                                it.account.relationshipType, it.closingBalance
                            ) == AccountingEngine.BalanceDirection.RECEIVABLE
                        }.map {
                            val last = sent[it.account.id]
                            OutstandingAccount(
                                it.account,
                                it.copy(closingBalance = it.closingBalance.abs()),
                                lastReminded = last?.first,
                                timesReminded = last?.second ?: 0
                            )
                        }
                    )
                    // Drop selections for accounts that are now settled.
                    val ids = _outstanding.value.map { it.account.id }.toSet()
                    _selected.value = _selected.value intersect ids
                }
            }
        }
    }

    fun toggle(accountId: Long) {
        _selected.value = _selected.value.let { if (accountId in it) it - accountId else it + accountId }
    }

    fun selectAll() {
        _selected.value = _outstanding.value.map { it.account.id }.toSet()
    }

    fun selectDue() {
        _selected.value = _outstanding.value
            .filter { it.isOverdue() || it.isDueToday() }
            .map { it.account.id }.toSet()
    }

    fun clearSelection() {
        _selected.value = emptySet()
    }

    /** Starts stepping through the selected accounts one message at a time. */
    fun startBulk() {
        val order = _outstanding.value.map { it.account.id }.filter { it in _selected.value }
        if (order.isNotEmpty()) _queue.value = BulkQueue(order, order.size)
    }

    fun advance() {
        val q = _queue.value ?: return
        val rest = q.remaining.drop(1)
        _queue.value = if (rest.isEmpty()) null else q.copy(remaining = rest)
        if (rest.isEmpty()) _selected.value = emptySet()
    }

    fun stopBulk() {
        _queue.value = null
    }

    fun logSent(item: OutstandingAccount, channel: String, message: String) {
        viewModelScope.launch {
            reminders.logSent(item.account.id, channel, message, item.summary.closingBalance.paise)
        }
    }

    companion object {
        /** Overdue first (oldest due date first), then due today, then by amount. */
        fun sortForReminders(
            list: List<OutstandingAccount>,
            today: Long = DateUtils.startOfToday()
        ): List<OutstandingAccount> = list.sortedWith(
            compareBy<OutstandingAccount>(
                { if (it.isOverdue(today)) 0 else if (it.isDueToday(today)) 1 else 2 },
                { it.account.dueDate ?: Long.MAX_VALUE }
            ).thenByDescending { it.summary.closingBalance.paise }
        )
    }
}
