package com.bahikhata.app.feature.accounts

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bahikhata.app.core.common.Result
import com.bahikhata.app.core.util.Money
import com.bahikhata.app.domain.model.Account
import com.bahikhata.app.domain.model.AccountSummary
import com.bahikhata.app.domain.model.BusinessPrefs
import com.bahikhata.app.domain.model.RelationshipType
import com.bahikhata.app.domain.repository.AccountRepository
import com.bahikhata.app.domain.repository.BusinessRepository
import com.bahikhata.app.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One account row: live closing balance plus last activity. */
data class AccountListItem(
    val account: Account,
    val closingBalance: Money,
    val lastTransactionDate: Long?
)

private data class AccountListParams(
    val businessId: Long?,
    val query: String,
    val filter: RelationshipType?,
    val sortByDues: Boolean
)

@HiltViewModel
class AccountsViewModel @Inject constructor(
    private val accounts: AccountRepository,
    private val businesses: BusinessRepository,
    private val settings: SettingsRepository,
    val session: com.bahikhata.app.core.security.StaffSession
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query

    private val _filter = MutableStateFlow<RelationshipType?>(null)
    val filter: StateFlow<RelationshipType?> = _filter

    private val _sortByDues = MutableStateFlow(false)
    val sortByDues: StateFlow<Boolean> = _sortByDues

    private val _format = MutableStateFlow(BusinessPrefs())
    val format: StateFlow<BusinessPrefs> = _format

    init {
        viewModelScope.launch {
            settings.observeActiveBusinessId().collect { id ->
                _format.value = if (id == null) BusinessPrefs()
                else businesses.getBusinessPrefs(id)
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val accountList: StateFlow<List<AccountListItem>> =
        combine(
            settings.observeActiveBusinessId(),
            _query,
            _filter,
            _sortByDues
        ) { businessId, q, f, s -> AccountListParams(businessId, q, f, s) }
            .flatMapLatest { (businessId, q, f, sort) ->
                if (businessId == null) return@flatMapLatest flowOf(emptyList())
                // One live query for all balances (accounts + transactions),
                // so the list updates as soon as an entry is saved.
                val idsFlow = if (q.isBlank()) flowOf(null)
                else accounts.searchAccounts(businessId, q.trim()).map { list ->
                    list.map { it.id }.toSet()
                }
                combine(accounts.observeAccountSummaries(businessId), idsFlow) { summaries, ids ->
                    val items = summaries
                        .filter { ids == null || it.account.id in ids }
                        .filter { f == null || it.account.relationshipType == f }
                        .map {
                            AccountListItem(
                                account = it.account,
                                closingBalance = it.closingBalance,
                                lastTransactionDate = it.lastTransactionDate
                            )
                        }
                    if (sort) items.sortedByDescending {
                        kotlin.math.abs(it.closingBalance.paise)
                    } else items
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setQuery(q: String) {
        _query.value = q
    }

    fun setFilter(f: RelationshipType?) {
        _filter.value = f
    }

    fun toggleSort() {
        _sortByDues.value = !_sortByDues.value
    }

    suspend fun activeBusinessId(): Long? = settings.getActiveBusinessId()
}

@HiltViewModel
class AddEditAccountViewModel @Inject constructor(
    private val accounts: AccountRepository,
    private val settings: SettingsRepository,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val accountId: Long = savedStateHandle.get<Long>("accountId") ?: -1L
    val presetRelationship: String = savedStateHandle.get<String>("relationship").orEmpty()

    private val _existing = MutableStateFlow<Account?>(null)
    val existing: StateFlow<Account?> = _existing

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    /** Account type is locked once entries exist (it would flip history). */
    private val _hasTransactions = MutableStateFlow(false)
    val hasTransactions: StateFlow<Boolean> = _hasTransactions

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving

    init {
        if (accountId > 0) {
            viewModelScope.launch {
                _existing.value = accounts.getAccount(accountId)
                _hasTransactions.value = accounts.hasTransactions(accountId)
            }
        }
    }

    fun showError(message: String) {
        _error.value = message
    }

    fun save(
        name: String,
        relationship: RelationshipType,
        phone: String?,
        email: String?,
        address: String?,
        openingPaise: Long,
        notes: String?,
        onSaved: () -> Unit,
        dueDate: Long? = null
    ) {
        if (_saving.value) return
        _saving.value = true
        viewModelScope.launch {
            try {
                saveInternal(name, relationship, phone, email, address, openingPaise, notes, onSaved, dueDate)
            } finally {
                _saving.value = false
            }
        }
    }

    private suspend fun saveInternal(
        name: String,
        relationship: RelationshipType,
        phone: String?,
        email: String?,
        address: String?,
        openingPaise: Long,
        notes: String?,
        onSaved: () -> Unit,
        dueDate: Long?
    ) {
        run {
            val businessId = settings.getActiveBusinessId()
            if (businessId == null) {
                _error.value = "No active business"
                return
            }
            val current = _existing.value
            val result = accounts.saveAccount(
                Account(
                    id = current?.id ?: 0L,
                    uuid = current?.uuid ?: UUID.randomUUID().toString(),
                    businessId = current?.businessId ?: businessId,
                    name = name.trim(),
                    relationshipType = relationship,
                    phone = phone?.trim()?.ifBlank { null },
                    email = email?.trim()?.ifBlank { null },
                    address = address?.trim()?.ifBlank { null },
                    openingBalance = Money(openingPaise),
                    notes = notes?.trim()?.ifBlank { null },
                    isActive = true,
                    createdAt = current?.createdAt ?: System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis(),
                    dueDate = dueDate?.let { com.bahikhata.app.core.util.DateUtils.startOfDay(it) }
                )
            )
            when (result) {
                is Result.Success -> onSaved()
                is Result.Error -> _error.value = result.message
                Result.Loading -> Unit
            }
        }
    }

    suspend fun summary(): AccountSummary? {
        if (accountId <= 0) return null
        return (accounts.accountSummary(accountId) as? Result.Success)?.data
    }
}
