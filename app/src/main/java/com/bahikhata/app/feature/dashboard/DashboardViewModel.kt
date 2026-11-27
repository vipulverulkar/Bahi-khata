package com.bahikhata.app.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bahikhata.app.core.util.DateUtils
import com.bahikhata.app.domain.model.DashboardSummary
import com.bahikhata.app.domain.model.LedgerTransaction
import com.bahikhata.app.domain.repository.BusinessRepository
import com.bahikhata.app.domain.repository.SettingsRepository
import com.bahikhata.app.domain.repository.TransactionRepository
import com.bahikhata.app.domain.usecase.GetDashboardSummaryUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

data class DashboardUiState(
    val businessName: String = "",
    val summary: DashboardSummary? = null,
    val recent: List<LedgerTransaction> = emptyList(),
    val currencyCode: String = "INR",
    val datePattern: String = "dd MMM yyyy",
    val isLoading: Boolean = true
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val summaryUseCase: GetDashboardSummaryUseCase,
    private val businesses: BusinessRepository,
    private val transactions: TransactionRepository,
    private val settings: SettingsRepository,
    val session: com.bahikhata.app.core.security.StaffSession
) : ViewModel() {

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<DashboardUiState> =
        settings.observeActiveBusinessId().flatMapLatest { businessId ->
            if (businessId == null) {
                flowOf(DashboardUiState(isLoading = false))
            } else {
                val todayStart = DateUtils.startOfToday()
                combine(
                    businesses.observeBusiness(businessId),
                    transactions.observeRecent(businessId, 10),
                    summaryUseCase.observe(businessId, todayStart, todayStart + 86_400_000L - 1)
                ) { business, recent, summary ->
                    val prefs = businesses.getBusinessPrefs(businessId)
                    DashboardUiState(
                        businessName = business?.name.orEmpty(),
                        summary = summary,
                        recent = recent,
                        currencyCode = prefs.currencyCode,
                        datePattern = prefs.dateFormat,
                        isLoading = false
                    )
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardUiState())

    private val _refresh = MutableStateFlow(0)
    val refreshTick: StateFlow<Int> = _refresh
}
