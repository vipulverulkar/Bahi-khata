package com.bahikhata.app.feature.business

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bahikhata.app.core.common.Result
import com.bahikhata.app.core.util.ShareHelper
import com.bahikhata.app.domain.accounting.GstEngine
import com.bahikhata.app.domain.model.Business
import com.bahikhata.app.domain.repository.BusinessRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class BusinessEditorViewModel @Inject constructor(
    private val businesses: BusinessRepository,
    @ApplicationContext private val context: Context,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val businessId: Long = savedStateHandle.get<Long>("businessId") ?: -1L

    private val _existing = MutableStateFlow<Business?>(null)
    val existing: StateFlow<Business?> = _existing

    private val _logoPath = MutableStateFlow<String?>(null)
    val logoPath: StateFlow<String?> = _logoPath

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _saved = MutableStateFlow(false)
    val saved: StateFlow<Boolean> = _saved

    init {
        viewModelScope.launch {
            val business = businesses.getBusiness(businessId)
            _existing.value = business
            _logoPath.value = business?.logoPath
        }
    }

    fun importLogo(uri: Uri, failedMessage: String) {
        viewModelScope.launch {
            val dest = withContext(Dispatchers.IO) {
                runCatching {
                    val mime = context.contentResolver.getType(uri)
                        ?: "image/jpeg"
                    val ext = MimeTypeMap.getSingleton()
                        .getExtensionFromMimeType(mime) ?: "jpg"
                    val dir = File(context.filesDir, "logos").apply { mkdirs() }
                    val out = File(dir, "logo_${System.currentTimeMillis()}.$ext")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        out.outputStream().use { input.copyTo(it) }
                    } ?: throw IllegalStateException("Cannot read file")
                    out
                }.getOrNull()
            }
            if (dest != null) {
                _logoPath.value?.let { runCatching { File(it).delete() } }
                _logoPath.value = dest.absolutePath
            } else {
                _error.value = failedMessage
            }
        }
    }

    fun removeLogo() {
        _logoPath.value?.let { runCatching { File(it).delete() } }
        _logoPath.value = null
    }

    fun logoUri(): android.net.Uri? =
        _logoPath.value?.let { ShareHelper.sharedFileUri(context, File(it)) }

    fun save(
        name: String,
        address: String?,
        gstin: String?,
        invalidGstinMessage: String,
        invalidMessage: String
    ) {
        viewModelScope.launch {
            val current = _existing.value
            if (current == null || name.isBlank()) {
                _error.value = invalidMessage
                return@launch
            }
            val cleanGstin = gstin?.trim()?.uppercase().orEmpty()
            if (cleanGstin.isNotEmpty() && !GstEngine.isValidGstin(cleanGstin)) {
                _error.value = invalidGstinMessage
                return@launch
            }
            when (val result = businesses.saveBusiness(
                current.copy(
                    name = name.trim(),
                    address = address?.trim()?.ifBlank { null },
                    gstin = cleanGstin.ifBlank { null },
                    logoPath = _logoPath.value,
                    updatedAt = System.currentTimeMillis()
                )
            )) {
                is Result.Success -> _saved.value = true
                is Result.Error -> _error.value = result.message
                Result.Loading -> Unit
            }
        }
    }
}
