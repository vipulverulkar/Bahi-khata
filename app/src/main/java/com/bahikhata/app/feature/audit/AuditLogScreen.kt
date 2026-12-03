package com.bahikhata.app.feature.audit

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bahikhata.app.R
import com.bahikhata.app.core.designsystem.EmptyState
import com.bahikhata.app.core.designsystem.actorName
import com.bahikhata.app.core.util.DateUtils
import com.bahikhata.app.domain.model.AuditEntry
import com.bahikhata.app.domain.model.BusinessPrefs
import com.bahikhata.app.domain.repository.AuditRepository
import com.bahikhata.app.domain.repository.BusinessRepository
import com.bahikhata.app.domain.repository.SettingsRepository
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
import kotlinx.coroutines.launch

private const val PAGE = 100

@HiltViewModel
class AuditLogViewModel @Inject constructor(
    private val audit: AuditRepository,
    private val businesses: BusinessRepository,
    private val settings: SettingsRepository,
    private val session: com.bahikhata.app.core.security.StaffSession
) : ViewModel() {

    private val _category = MutableStateFlow(AuditCategory.ALL)
    val category: StateFlow<AuditCategory> = _category

    private val _limit = MutableStateFlow(PAGE)
    val limit: StateFlow<Int> = _limit

    private val _format = MutableStateFlow(BusinessPrefs())
    val format: StateFlow<BusinessPrefs> = _format

    @OptIn(ExperimentalCoroutinesApi::class)
    val entries: StateFlow<List<AuditEntry>> =
        // Re-query when the signed-in user changes, so a cashier unlocking
        // over this screen never sees the owner's view.
        combine(settings.observeActiveBusinessId(), _category, _limit, session.active) { b, c, l, _ ->
            Triple(b, c, l)
        }
            .flatMapLatest { (businessId, category, limit) ->
                if (businessId == null) flowOf(emptyList())
                else audit.observeLog(businessId, category.actions, limit)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            settings.observeActiveBusinessId().collect { id ->
                _format.value = if (id == null) BusinessPrefs() else businesses.getBusinessPrefs(id)
            }
        }
    }

    fun setCategory(category: AuditCategory) {
        _category.value = category
        _limit.value = PAGE
    }

    fun loadMore() {
        _limit.value += PAGE
    }
}

@Composable
fun AuditLogScreen(viewModel: AuditLogViewModel = hiltViewModel()) {
    val entries by viewModel.entries.collectAsState()
    val category by viewModel.category.collectAsState()
    val limit by viewModel.limit.collectAsState()
    val format by viewModel.format.collectAsState()
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            stringResource(R.string.activity_log),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AuditCategory.values().forEach { c ->
                FilterChip(
                    selected = c == category,
                    onClick = { viewModel.setCategory(c) },
                    label = { Text(stringResource(c.labelRes())) }
                )
            }
        }
        if (entries.isEmpty()) {
            EmptyState()
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(entries, key = { it.id }) { entry ->
                    AuditCard(entry, format)
                }
                if (entries.size >= limit) {
                    item {
                        TextButton(
                            onClick = viewModel::loadMore,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(stringResource(R.string.load_more)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuditCard(entry: AuditEntry, format: BusinessPrefs) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(actionLabel(entry.action), fontWeight = FontWeight.SemiBold)
            entry.accountName?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            val change = AuditFormat.change(
                entry.previousValue, entry.newValue, format.currencyCode, format.dateFormat
            )
            if (change.isNotEmpty()) Text(change, style = MaterialTheme.typography.bodyMedium)
            entry.reason?.let {
                Text(
                    stringResource(R.string.reason_value, it),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            val who = actorName(entry.actor) ?: stringResource(R.string.actor_unknown)
            Text(
                DateUtils.formatDayTime(entry.createdAt) + " · " + who,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun AuditCategory.labelRes(): Int = when (this) {
    AuditCategory.ALL -> R.string.all
    AuditCategory.ENTRIES -> R.string.entries
    AuditCategory.ACCOUNTS -> R.string.accounts
    AuditCategory.INVOICES -> R.string.invoices
    AuditCategory.STOCK -> R.string.inventory
}

@Composable
private fun actionLabel(action: String): String = when (action) {
    "CREATE_RECEIVED" -> stringResource(R.string.audit_create_received)
    "CREATE_PAID" -> stringResource(R.string.audit_create_paid)
    "CREATE_ADJUSTMENT" -> stringResource(R.string.audit_create_charge)
    "CREATE_CREDIT_NOTE" -> stringResource(R.string.audit_create_credit)
    "CREATE_OPENING_BALANCE" -> stringResource(R.string.txn_opening)
    "EDIT_TRANSACTION" -> stringResource(R.string.audit_edit_entry)
    "REVERSAL" -> stringResource(R.string.audit_reversal)
    "EDIT_OPENING_BALANCE" -> stringResource(R.string.audit_edit_opening)
    "STOCK_ADJUST" -> stringResource(R.string.audit_stock)
    "CREATE_INVOICE" -> stringResource(R.string.audit_create_invoice)
    "EDIT_INVOICE" -> stringResource(R.string.audit_edit_invoice)
    "INVOICE_STATUS" -> stringResource(R.string.audit_invoice_status)
    "ISSUE_CREDIT_NOTE" -> stringResource(R.string.audit_issue_credit_note)
    else -> action.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
}
