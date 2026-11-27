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

@HiltViewModel
class InvoiceEditorViewModel @Inject constructor(
    private val createInvoice: CreateInvoiceUseCase,
    private val accounts: AccountRepository,
    private val settings: SettingsRepository,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val presetAccountId: Long = savedStateHandle.get<Long>("accountId") ?: -1L

    @OptIn(ExperimentalCoroutinesApi::class)
    val accountOptions: StateFlow<List<Account>> =
        settings.observeActiveBusinessId().flatMapLatest { businessId ->
            if (businessId == null) flowOf(emptyList())
            else accounts.observeAccounts(businessId)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _savedId = MutableStateFlow<Long?>(null)
    val savedId: StateFlow<Long?> = _savedId

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    fun preselectedAccount(options: List<Account>): Account? =
        options.firstOrNull { it.id == presetAccountId }

    fun save(
        accountId: Long?,
        issueDate: Long,
        dueDate: Long?,
        placeOfSupply: String?,
        isInterState: Boolean,
        notes: String?,
        items: List<InvoiceItem>,
        invalidMessage: String
    ) {
        if (items.isEmpty()) {
            _error.value = invalidMessage
            return
        }
        viewModelScope.launch {
            val businessId = settings.getActiveBusinessId()
            if (businessId == null) {
                _error.value = invalidMessage
                return@launch
            }
            when (val result = createInvoice(
                businessId = businessId,
                accountId = accountId,
                issueDate = issueDate,
                dueDate = dueDate,
                placeOfSupply = placeOfSupply?.ifBlank { null },
                isInterState = isInterState,
                notes = notes?.ifBlank { null },
                items = items
            )) {
                is Result.Success -> _savedId.value = result.data
                is Result.Error -> _error.value = result.message
                Result.Loading -> Unit
            }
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
    val sharedFile: java.io.File? = null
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
