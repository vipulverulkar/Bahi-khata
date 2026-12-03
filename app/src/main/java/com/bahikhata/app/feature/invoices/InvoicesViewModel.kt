package com.bahikhata.app.feature.invoices

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bahikhata.app.core.common.Result
import com.bahikhata.app.domain.model.Account
import com.bahikhata.app.domain.model.Invoice
import com.bahikhata.app.domain.model.InvoiceItem
import com.bahikhata.app.domain.model.InvoiceStatus
import com.bahikhata.app.domain.model.InvoiceSummary
import com.bahikhata.app.domain.repository.AccountRepository
import com.bahikhata.app.domain.repository.BusinessRepository
import com.bahikhata.app.domain.repository.InvoiceRepository
import com.bahikhata.app.domain.repository.SettingsRepository
import com.bahikhata.app.domain.usecase.CreateInvoiceUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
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
class InvoicesViewModel @Inject constructor(
    invoices: InvoiceRepository,
    settings: SettingsRepository,
    val session: com.bahikhata.app.core.security.StaffSession
) : ViewModel() {

    @OptIn(ExperimentalCoroutinesApi::class)
    val list: StateFlow<List<InvoiceSummary>> =
        settings.observeActiveBusinessId().flatMapLatest { businessId ->
            if (businessId == null) flowOf(emptyList())
            else invoices.observeInvoices(businessId)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

enum class EditorMode { NEW, EDIT, CREDIT_NOTE }

@HiltViewModel
class InvoiceEditorViewModel @Inject constructor(
    private val createInvoice: CreateInvoiceUseCase,
    private val invoices: InvoiceRepository,
    private val accounts: AccountRepository,
    private val stock: com.bahikhata.app.domain.repository.StockRepository,
    private val settings: SettingsRepository,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val presetAccountId: Long = savedStateHandle.get<Long>("accountId") ?: -1L
    private val editId: Long = savedStateHandle.get<Long>("invoiceId") ?: -1L
    private val creditFor: Long = savedStateHandle.get<Long>("creditFor") ?: -1L

    val mode: EditorMode = when {
        editId > 0 -> EditorMode.EDIT
        creditFor > 0 -> EditorMode.CREDIT_NOTE
        else -> EditorMode.NEW
    }

    /** The invoice being edited, or the one being credited. */
    private val _source = MutableStateFlow<Invoice?>(null)
    val source: StateFlow<Invoice?> = _source

    @OptIn(ExperimentalCoroutinesApi::class)
    val accountOptions: StateFlow<List<Account>> =
        settings.observeActiveBusinessId().flatMapLatest { businessId ->
            if (businessId == null) flowOf(emptyList())
            else accounts.observeAccounts(businessId)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val stockOptions: StateFlow<List<com.bahikhata.app.domain.model.StockItem>> =
        settings.observeActiveBusinessId().flatMapLatest { businessId ->
            if (businessId == null) flowOf(emptyList())
            else stock.observeItems(businessId)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _savedId = MutableStateFlow<Long?>(null)
    val savedId: StateFlow<Long?> = _savedId

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving

    init {
        val sourceId = if (mode == EditorMode.EDIT) editId else creditFor
        if (sourceId > 0) {
            viewModelScope.launch { _source.value = invoices.getInvoice(sourceId) }
        }
    }

    fun preselectedAccount(options: List<Account>): Account? =
        options.firstOrNull { it.id == (_source.value?.accountId ?: presetAccountId) }

    fun save(
        accountId: Long?,
        issueDate: Long,
        dueDate: Long?,
        placeOfSupply: String?,
        isInterState: Boolean,
        notes: String?,
        items: List<InvoiceItem>,
        invalidMessage: String,
        kind: com.bahikhata.app.domain.model.InvoiceKind =
            com.bahikhata.app.domain.model.InvoiceKind.INVOICE
    ) {
        if (_saving.value || _savedId.value != null) return
        if (items.isEmpty()) {
            _error.value = invalidMessage
            return
        }
        _saving.value = true
        viewModelScope.launch {
            val result: Result<Long> = when (mode) {
                EditorMode.EDIT -> when (val r = invoices.updateInvoice(
                    editId, issueDate, dueDate, placeOfSupply?.ifBlank { null },
                    isInterState, notes?.ifBlank { null }, items
                )) {
                    is Result.Success -> Result.Success(editId)
                    is Result.Error -> r
                    Result.Loading -> Result.Loading
                }
                EditorMode.CREDIT_NOTE -> invoices.createCreditNote(
                    creditFor, issueDate, notes?.ifBlank { null }, items
                )
                EditorMode.NEW -> {
                    val businessId = settings.getActiveBusinessId()
                    if (businessId == null) Result.Error(invalidMessage)
                    else createInvoice(
                        businessId = businessId,
                        accountId = accountId,
                        issueDate = issueDate,
                        dueDate = dueDate,
                        placeOfSupply = placeOfSupply?.ifBlank { null },
                        isInterState = isInterState,
                        notes = notes?.ifBlank { null },
                        items = items,
                        kind = kind
                    )
                }
            }
            when (result) {
                is Result.Success -> _savedId.value = result.data
                is Result.Error -> _error.value = result.message
                Result.Loading -> Unit
            }
            _saving.value = false
        }
    }
}

data class InvoiceDetailUiState(
    val invoice: Invoice? = null,
    val businessName: String = "",
    val businessGstin: String? = null,
    val currencyCode: String = "INR",
    val isLoading: Boolean = true,
    val error: String? = null,
    /** Non-fatal message, e.g. a rejected status change. */
    val message: String? = null,
    val sharedFile: java.io.File? = null,
    val creditNotes: List<InvoiceSummary> = emptyList()
)

@HiltViewModel
class InvoiceDetailViewModel @Inject constructor(
    private val invoices: InvoiceRepository,
    private val businesses: BusinessRepository,
    val session: com.bahikhata.app.core.security.StaffSession,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val invoiceId: Long = savedStateHandle.get<Long>("invoiceId") ?: -1L

    private val _state = MutableStateFlow(InvoiceDetailUiState())
    val state: StateFlow<InvoiceDetailUiState> = _state

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.value = InvoiceDetailUiState(isLoading = true)
            val invoice = invoices.getInvoice(invoiceId)
            if (invoice == null) {
                _state.value = InvoiceDetailUiState(isLoading = false, error = "Invoice not found")
                return@launch
            }
            val business = businesses.getBusiness(invoice.businessId)
            _state.value = InvoiceDetailUiState(
                invoice = invoice,
                creditNotes = invoices.creditNotes(invoice.id),
                businessName = business?.name.orEmpty(),
                businessGstin = business?.gstin,
                currencyCode = business?.currencyCode ?: "INR",
                isLoading = false
            )
        }
    }

    fun setStatus(status: InvoiceStatus) {
        viewModelScope.launch {
            val businessId = _state.value.invoice?.businessId
            val mode = businessId?.let { businesses.getBusinessPrefs(it).defaultPaymentMode }
                ?: com.bahikhata.app.domain.model.PaymentMode.CASH
            val result = invoices.setStatus(invoiceId, status, mode)
            refresh()
            if (result is Result.Error) {
                _state.value = _state.value.copy(message = result.message)
            }
        }
    }

    fun sharePdf(context: android.content.Context) {
        viewModelScope.launch {
            val current = _state.value
            val invoice = current.invoice ?: return@launch
            val business = businesses.getBusiness(invoice.businessId) ?: return@launch
            val file = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.bahikhata.app.core.util.PdfGenerator.generateInvoice(
                    context, business, invoice
                )
            }
            _state.value = current.copy(sharedFile = file)
        }
    }

    fun consumeFile() {
        _state.value = _state.value.copy(sharedFile = null)
    }
}
