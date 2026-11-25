package com.bahikhata.app.feature.inventory

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bahikhata.app.core.common.Result
import com.bahikhata.app.domain.accounting.GstEngine
import com.bahikhata.app.domain.model.StockItem
import com.bahikhata.app.domain.model.StockMovement
import com.bahikhata.app.domain.repository.SettingsRepository
import com.bahikhata.app.domain.repository.StockRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class InventoryViewModel @Inject constructor(
    private val stock: StockRepository,
    private val settings: SettingsRepository
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query

    @OptIn(ExperimentalCoroutinesApi::class)
    val searched: StateFlow<List<StockItem>> =
        kotlinx.coroutines.flow.combine(
            settings.observeActiveBusinessId(), _query
        ) { businessId, q -> businessId to q }
            .flatMapLatest { (businessId, q) ->
                if (businessId == null) flowOf(emptyList())
                else if (q.isBlank()) stock.observeItems(businessId)
                else stock.searchItems(businessId, q.trim())
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setQuery(q: String) {
        _query.value = q
    }
}

@HiltViewModel
class StockEditorViewModel @Inject constructor(
    private val stock: StockRepository,
    private val settings: SettingsRepository,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val itemId: Long = savedStateHandle.get<Long>("itemId") ?: -1L
    val isEditMode: Boolean = itemId > 0

    private val _existing = MutableStateFlow<StockItem?>(null)
    val existing: StateFlow<StockItem?> = _existing

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _saved = MutableStateFlow(false)
    val saved: StateFlow<Boolean> = _saved

    init {
        if (isEditMode) {
            viewModelScope.launch {
                _existing.value = stock.getItem(itemId)
            }
        }
    }

    fun save(
        name: String,
        sku: String?,
        unit: String,
        reorderInput: String,
        rateInput: String,
        notes: String?,
        invalidMessage: String
    ) {
        viewModelScope.launch {
            val businessId = settings.getActiveBusinessId()
            if (businessId == null) {
                _error.value = invalidMessage
                return@launch
            }
            if (name.isBlank() || unit.isBlank()) {
                _error.value = invalidMessage
                return@launch
            }
            val reorder = reorderInput.trim().ifEmpty { "0" }.let {
                GstEngine.parseQuantity(it)
            }
            val rate = rateInput.trim().ifEmpty { "0" }.let {
                com.bahikhata.app.core.util.Money.parseInput(it)
            }
            if (reorder == null || rate == null) {
                _error.value = invalidMessage
                return@launch
            }
            val current = _existing.value
            val result = stock.saveItem(
                StockItem(
                    id = current?.id ?: 0L,
                    uuid = current?.uuid ?: UUID.randomUUID().toString(),
                    businessId = current?.businessId ?: businessId,
                    name = name.trim(),
                    sku = sku?.trim()?.ifBlank { null },
                    unit = unit.trim(),
                    quantityMilli = current?.quantityMilli ?: 0L,
                    reorderLevelMilli = reorder,
                    saleRateMinor = rate.paise,
                    notes = notes?.trim()?.ifBlank { null },
                    isActive = true
                )
            )
            when (result) {
                is Result.Success -> _saved.value = true
                is Result.Error -> _error.value = result.message
                Result.Loading -> Unit
            }
        }
    }
}

data class StockDetailUiState(
    val item: StockItem? = null,
    val movements: List<StockMovement> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null
)

@HiltViewModel
class StockDetailViewModel @Inject constructor(
    private val stock: StockRepository,
    val session: com.bahikhata.app.core.security.StaffSession,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val itemId: Long = savedStateHandle.get<Long>("itemId") ?: -1L

    private val _state = MutableStateFlow(StockDetailUiState())
    val state: StateFlow<StockDetailUiState> = _state

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.value = StockDetailUiState(isLoading = true)
            val item = stock.getItem(itemId)
            if (item == null) {
                _state.value = StockDetailUiState(isLoading = false, error = "Item not found")
                return@launch
            }
            _state.value = StockDetailUiState(
                item = item,
                movements = stock.movements(itemId),
                isLoading = false
            )
        }
    }

    fun adjust(deltaMilli: Long, reason: String?, onError: (String) -> Unit) {
        viewModelScope.launch {
            when (val result = stock.adjustStock(itemId, deltaMilli, reason)) {
                is Result.Success -> refresh()
                is Result.Error -> onError(result.message)
                Result.Loading -> Unit
            }
        }
    }

    fun archive(onDone: () -> Unit) {
        viewModelScope.launch {
            stock.archiveItem(itemId)
            onDone()
        }
    }
}
