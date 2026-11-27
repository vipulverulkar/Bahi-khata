package com.bahikhata.app.feature.reminders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bahikhata.app.core.common.Result
import com.bahikhata.app.domain.model.Account
import com.bahikhata.app.domain.model.AccountSummary
import com.bahikhata.app.domain.repository.AccountRepository
import com.bahikhata.app.domain.repository.BusinessRepository
import com.bahikhata.app.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import com.bahikhata.app.domain.accounting.AccountingEngine

data class OutstandingAccount(
    val account: Account,
    val summary: AccountSummary
)

@HiltViewModel
class RemindersViewModel @Inject constructor(
    private val accounts: AccountRepository,
    private val businesses: BusinessRepository,
    private val settings: SettingsRepository
) : ViewModel() {

    private val _outstanding = MutableStateFlow<List<OutstandingAccount>>(emptyList())
    val outstanding: StateFlow<List<OutstandingAccount>> = _outstanding

    private val _businessName = MutableStateFlow("")
    val businessName: StateFlow<String> = _businessName

    init {
        refresh()
    }

    private var job: kotlinx.coroutines.Job? = null

    /** Starts (or restarts) the live list of accounts that owe us money. */
    fun refresh() {
        job?.cancel()
        job = viewModelScope.launch {
            settings.observeActiveBusinessId().collectLatest { businessId ->
                if (businessId == null) {
                    _outstanding.value = emptyList()
                    return@collectLatest
                }
                _businessName.value = businesses.getBusiness(businessId)?.name.orEmpty()
                accounts.observeAccountSummaries(businessId).collect { summaries ->
                    // Only money owed TO us: a positive supplier balance means
                    // we owe them, so it must never trigger a payment request.
                    _outstanding.value = summaries
                        .filter {
                            AccountingEngine.directionOf(
                                it.account.relationshipType, it.closingBalance
                            ) == AccountingEngine.BalanceDirection.RECEIVABLE
                        }
                        .map { OutstandingAccount(it.account, it.copy(closingBalance = it.closingBalance.abs())) }
                        .sortedByDescending { it.summary.closingBalance.paise }
                }
            }
        }
    }
}
