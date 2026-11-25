package com.bahikhata.app.feature.payments

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bahikhata.app.core.common.Result
import com.bahikhata.app.core.util.UpiHelper
import com.bahikhata.app.domain.repository.BusinessRepository
import com.bahikhata.app.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class UpiViewModel @Inject constructor(
    private val businesses: BusinessRepository,
    private val settings: SettingsRepository
) : ViewModel() {

    private val _upiId = MutableStateFlow("")
    val upiId: StateFlow<String> = _upiId

    private val _merchantName = MutableStateFlow("")
    val merchantName: StateFlow<String> = _merchantName

    private val _qr = MutableStateFlow<Bitmap?>(null)
    val qr: StateFlow<Bitmap?> = _qr

    private val _saved = MutableStateFlow(false)
    val saved: StateFlow<Boolean> = _saved

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    init {
        viewModelScope.launch {
            val businessId = settings.getActiveBusinessId() ?: return@launch
            val business = businesses.getBusiness(businessId)
            val config = businesses.getUpiConfig(businessId)
            _upiId.value = config?.upiId.orEmpty()
            _merchantName.value = config?.merchantName
                ?: business?.name.orEmpty()
        }
    }

    fun setUpiId(value: String) {
        _upiId.value = value.trim()
        _saved.value = false
    }

    fun setMerchantName(value: String) {
        _merchantName.value = value
        _saved.value = false
    }

    fun saveConfig(invalidMessage: String) {
        viewModelScope.launch {
            val businessId = settings.getActiveBusinessId()
            if (businessId == null) {
                _error.value = invalidMessage
                return@launch
            }
            if (!UpiHelper.isValidUpiId(_upiId.value)) {
                _error.value = invalidMessage
                return@launch
            }
            when (val result = businesses.saveUpiConfig(
                businessId, _upiId.value, _merchantName.value
            )) {
                is Result.Success -> {
                    _saved.value = true
                    _error.value = null
                }
                is Result.Error -> _error.value = result.message
                Result.Loading -> Unit
            }
        }
    }

    fun generateQr(amountInput: String, note: String) {
        viewModelScope.launch {
            val amount = amountInput.trim().ifEmpty { null }
            val uri = UpiHelper.buildUpiUri(
                upiId = _upiId.value,
                merchantName = _merchantName.value.ifBlank { "Bahi Khata" },
                amount = amount ?: "0",
                note = note.ifBlank { "Payment" }
            ).toString()
            _qr.value = withContext(Dispatchers.Default) {
                UpiHelper.qrBitmap(uri)
            }
        }
    }
}
