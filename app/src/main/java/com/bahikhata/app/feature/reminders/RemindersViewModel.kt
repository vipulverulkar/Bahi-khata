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

    fun refresh() {
        viewModelScope.launch {
            val businessId = settings.getActiveBusinessId()
            if (businessId == null) {
                _outstanding.value = emptyList()
                return@launch
            }
            _businessName.value = businesses.getBusiness(businessId)?.name.orEmpty()
            val list = mutableListOf<OutstandingAccount>()
            // Snapshot the active accounts once per refresh.
            val snapshot = accounts.observeAccounts(businessId).first()
            for (account in snapshot) {
                val summary = accounts.accountSummary(account.id)
                if (summary is Result.Success &&
                    summary.data.closingBalance.isPositive()
                ) {
                    list.add(OutstandingAccount(account, summary.data))
                }
            }
            _outstanding.value = list.sortedByDescending { it.summary.closingBalance.paise }
        }
    }
}
