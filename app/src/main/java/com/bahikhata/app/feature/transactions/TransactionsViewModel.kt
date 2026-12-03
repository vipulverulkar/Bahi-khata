package com.bahikhata.app.feature.transactions

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bahikhata.app.core.common.Result
import com.bahikhata.app.core.util.Money
import com.bahikhata.app.core.util.ShareHelper
import com.bahikhata.app.domain.model.Account
import com.bahikhata.app.domain.model.Attachment
import com.bahikhata.app.domain.model.BusinessPrefs
import com.bahikhata.app.domain.model.LedgerTransaction
import com.bahikhata.app.domain.model.PaymentMode
import com.bahikhata.app.domain.model.TransactionType
import com.bahikhata.app.domain.repository.AccountRepository
import com.bahikhata.app.domain.repository.BusinessRepository
import com.bahikhata.app.domain.repository.SettingsRepository
import com.bahikhata.app.domain.repository.TransactionRepository
import com.bahikhata.app.domain.usecase.EditTransactionUseCase
import com.bahikhata.app.domain.usecase.RecordTransactionUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class AddTransactionViewModel @Inject constructor(
    private val recordTransaction: RecordTransactionUseCase,
    private val editTransaction: EditTransactionUseCase,
    private val accounts: AccountRepository,
    private val transactions: TransactionRepository,
    private val businesses: BusinessRepository,
    private val settings: SettingsRepository,
    @ApplicationContext private val appContext: Context,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    val routeMode: TransactionType =
        runCatching {
            TransactionType.valueOf(savedStateHandle.get<String>("mode") ?: "RECEIVED")
        }.getOrDefault(TransactionType.RECEIVED)

    private val presetAccountId: Long = savedStateHandle.get<Long>("accountId") ?: -1L
    private val editId: Long = savedStateHandle.get<Long>("editId") ?: -1L

    val isEditMode: Boolean = editId > 0

    private val _existing = MutableStateFlow<LedgerTransaction?>(null)
    val existing: StateFlow<LedgerTransaction?> = _existing

    private val _attachments = MutableStateFlow<List<Attachment>>(emptyList())
    val attachments: StateFlow<List<Attachment>> = _attachments

    private val _pendingFiles = MutableStateFlow<List<File>>(emptyList())
    val pendingFiles: StateFlow<List<File>> = _pendingFiles

    private var cameraFile: File? = null

    private val _defaultMode = MutableStateFlow(PaymentMode.CASH)
    val defaultMode: StateFlow<PaymentMode> = _defaultMode

    init {
        viewModelScope.launch {
            settings.observeActiveBusinessId().collect { id ->
                _defaultMode.value = if (id == null) PaymentMode.CASH
                else businesses.getBusinessPrefs(id).defaultPaymentMode
            }
        }
        if (isEditMode) {
            viewModelScope.launch {
                _existing.value = transactions.getTransaction(editId)
                transactions.observeAttachments(editId).collect { _attachments.value = it }
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val accountOptions: StateFlow<List<Account>> =
        settings.observeActiveBusinessId().flatMapLatest { businessId ->
            if (businessId == null) flowOf(emptyList())
            else accounts.observeAccounts(businessId)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _saved = MutableStateFlow(false)
    val saved: StateFlow<Boolean> = _saved

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving

    /**
     * One idempotency key per form: a double tap (or a retry after a slow
     * save) maps to the same key, so only one entry is ever written.
     */
    private val formKey: String = java.util.UUID.randomUUID().toString()

    /**
     * The account opened from a ledger, or the only account. Never guesses
     * between several accounts: the user must pick one.
     */
    fun preselectedAccount(options: List<Account>): Account? =
        options.firstOrNull { it.id == presetAccountId } ?: options.singleOrNull()

    fun save(
        account: Account?,
        type: TransactionType,
        amountInput: String,
        transactionDate: Long,
        paymentMode: PaymentMode,
        description: String?,
        reference: String?,
        notes: String?,
        errorAmount: String,
        errorAccount: String
    ) {
        if (_saving.value || _saved.value) return
        if (account == null) {
            _error.value = errorAccount
            return
        }
        val amount = Money.parseInput(amountInput)
        if (amount == null) {
            _error.value = errorAmount
            return
        }
        _saving.value = true
        viewModelScope.launch {
            val result = recordTransaction(
                businessId = account.businessId,
                accountId = account.id,
                type = type,
                amount = amount,
                paymentMode = paymentMode,
                transactionDate = transactionDate,
                description = description?.ifBlank { null },
                referenceNumber = reference?.ifBlank { null },
                notes = notes?.ifBlank { null },
                idempotencyKey = formKey
            )
            when (result) {
                is Result.Success -> {
                    attachPending(result.data)
                    _saved.value = true
                }
                is Result.Error -> _error.value = result.message
                Result.Loading -> Unit
            }
            _saving.value = false
        }
    }

    private fun receiptsDir(): File =
        File(appContext.filesDir, "receipts").apply { mkdirs() }

    /** Creates the private file the camera app should write into. */
    fun prepareCameraFile(): Uri {
        val file = File(receiptsDir(), "REC_${System.currentTimeMillis()}.jpg")
        cameraFile = file
        return ShareHelper.sharedFileUri(appContext, file)
    }

    fun confirmCameraPhoto() {
        cameraFile?.takeIf { it.exists() }?.let {
            _pendingFiles.value = _pendingFiles.value + it
        }
        cameraFile = null
    }

    fun importGallery(uri: Uri, failedMessage: String) {
        viewModelScope.launch {
            val dest = withContext(Dispatchers.IO) {
                runCatching {
                    val mime = appContext.contentResolver.getType(uri)
                        ?: "application/octet-stream"
                    val ext = MimeTypeMap.getSingleton()
                        .getExtensionFromMimeType(mime) ?: "bin"
                    val out = File(receiptsDir(), "REC_${System.currentTimeMillis()}.$ext")
                    appContext.contentResolver.openInputStream(uri)?.use { input ->
                        out.outputStream().use { input.copyTo(it) }
                    } ?: throw IllegalStateException("Cannot read file")
                    out
                }.getOrNull()
            }
            if (dest != null) {
                _pendingFiles.value = _pendingFiles.value + dest
            } else {
                _error.value = failedMessage
            }
        }
    }

    fun removePending(file: File) {
        _pendingFiles.value = _pendingFiles.value - file
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { file.delete() }
        }
    }

    fun removeAttachment(attachment: Attachment) {
        viewModelScope.launch {
            transactions.removeAttachment(attachment.id)
        }
    }

    fun mimeOf(file: File): String = when (file.extension.lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "pdf" -> "application/pdf"
        else -> "application/octet-stream"
    }

    private suspend fun attachPending(transactionId: Long) {
        val pending = _pendingFiles.value
        if (pending.isEmpty()) return
        for (file in pending) {
            if (file.exists()) {
                transactions.addAttachment(transactionId, file.absolutePath, mimeOf(file))
            }
        }
        _pendingFiles.value = emptyList()
    }

    fun saveEdit(
        type: TransactionType,
        amountInput: String,
        transactionDate: Long,
        paymentMode: PaymentMode,
        description: String?,
        reference: String?,
        notes: String?,
        reason: String?,
        errorAmount: String
    ) {
        if (_saving.value || _saved.value) return
        val amount = Money.parseInput(amountInput)
        if (amount == null) {
            _error.value = errorAmount
            return
        }
        _saving.value = true
        viewModelScope.launch {
            val result = editTransaction(
                transactionId = editId,
                amount = amount,
                type = type,
                paymentMode = paymentMode,
                transactionDate = transactionDate,
                description = description?.ifBlank { null },
                referenceNumber = reference?.ifBlank { null },
                notes = notes?.ifBlank { null },
                reason = reason?.ifBlank { null }
            )
            when (result) {
                is Result.Success -> {
                    attachPending(editId)
                    _saved.value = true
                }
                is Result.Error -> _error.value = result.message
                Result.Loading -> Unit
            }
            _saving.value = false
        }
    }

    /** Receipt files picked on a form that was never saved are deleted. */
    override fun onCleared() {
        val leftovers = _pendingFiles.value + listOfNotNull(cameraFile)
        if (leftovers.isNotEmpty()) {
            Thread { leftovers.forEach { runCatching { it.delete() } } }.start()
        }
        super.onCleared()
    }
}

/** Date presets for the Entries list. */
enum class EntryRange { ALL, TODAY, WEEK, MONTH }

@HiltViewModel
class EntriesViewModel @Inject constructor(
    private val transactions: TransactionRepository,
    private val businesses: BusinessRepository,
    private val settings: SettingsRepository
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query

    private val _type = MutableStateFlow<TransactionType?>(null)
    val type: StateFlow<TransactionType?> = _type

    private val _mode = MutableStateFlow<PaymentMode?>(null)
    val mode: StateFlow<PaymentMode?> = _mode

    private val _range = MutableStateFlow(EntryRange.ALL)
    val range: StateFlow<EntryRange> = _range

    private val _limit = MutableStateFlow(PAGE)
    val limit: StateFlow<Int> = _limit

    private val filter = kotlinx.coroutines.flow.combine(
        _query.debounce(250), _type, _mode, _range
    ) { q, t, m, r ->
        val (from, to) = rangeBounds(r)
        com.bahikhata.app.domain.model.EntryFilter(q, t, m, from, to)
    }

    @OptIn(ExperimentalCoroutinesApi::class, kotlinx.coroutines.FlowPreview::class)
    val entries: StateFlow<List<com.bahikhata.app.domain.model.EntryListItem>> =
        kotlinx.coroutines.flow.combine(settings.observeActiveBusinessId(), filter, _limit) { b, f, l ->
            Triple(b, f, l)
        }.flatMapLatest { (businessId, f, l) ->
            if (businessId == null) flowOf(emptyList())
            else transactions.observeEntries(businessId, f, l)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** True while any filter narrows the list. */
    val filtered: StateFlow<Boolean> =
        kotlinx.coroutines.flow.combine(_query, _type, _mode, _range) { q, t, m, r ->
            q.isNotBlank() || t != null || m != null || r != EntryRange.ALL
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _format = MutableStateFlow(BusinessPrefs())
    val format: StateFlow<BusinessPrefs> = _format

    init {
        viewModelScope.launch {
            settings.observeActiveBusinessId().collect { id ->
                _format.value = if (id == null) BusinessPrefs()
                else businesses.getBusinessPrefs(id)
                _limit.value = PAGE
            }
        }
    }

    fun setQuery(value: String) { _query.value = value; _limit.value = PAGE }
    fun setType(value: TransactionType?) { _type.value = value; _limit.value = PAGE }
    fun setMode(value: PaymentMode?) { _mode.value = value; _limit.value = PAGE }
    fun setRange(value: EntryRange) { _range.value = value; _limit.value = PAGE }
    fun loadMore() { _limit.value += PAGE }

    fun clearFilters() {
        _query.value = ""
        _type.value = null
        _mode.value = null
        _range.value = EntryRange.ALL
        _limit.value = PAGE
    }

    companion object {
        const val PAGE = 50

        fun rangeBounds(range: EntryRange, now: Long = System.currentTimeMillis()): Pair<Long, Long> {
            val end = com.bahikhata.app.core.util.DateUtils.endOfDay(now)
            val today = com.bahikhata.app.core.util.DateUtils.startOfDay(now)
            return when (range) {
                EntryRange.ALL -> 0L to Long.MAX_VALUE
                EntryRange.TODAY -> today to end
                EntryRange.WEEK -> com.bahikhata.app.core.util.DateUtils.startOfDay(now - 6L * 86_400_000L) to end
                EntryRange.MONTH -> java.util.Calendar.getInstance().apply {
                    timeInMillis = today
                    set(java.util.Calendar.DAY_OF_MONTH, 1)
                }.timeInMillis to end
            }
        }
    }
}
