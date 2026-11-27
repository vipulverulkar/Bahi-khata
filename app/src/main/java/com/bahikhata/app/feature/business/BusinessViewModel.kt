package com.bahikhata.app.feature.business

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bahikhata.app.core.common.Result
import com.bahikhata.app.domain.model.Business
import com.bahikhata.app.domain.model.BusinessMode
import com.bahikhata.app.domain.repository.BusinessRepository
import com.bahikhata.app.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class BusinessViewModel @Inject constructor(
    private val businesses: BusinessRepository,
    private val settings: SettingsRepository
) : ViewModel() {

    val businessList: StateFlow<List<Business>> =
        businesses.observeBusinesses()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activeBusinessId: StateFlow<Long?> =
        settings.observeActiveBusinessId()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    fun selectBusiness(id: Long, onSelected: () -> Unit) {
        viewModelScope.launch {
            settings.setActiveBusinessId(id)
            onSelected()
        }
    }

    fun createBusiness(name: String, mode: BusinessMode, userId: Long = 0L) {
        viewModelScope.launch {
            val result = businesses.saveBusiness(
                Business(
                    uuid = UUID.randomUUID().toString(),
                    userId = userId,
                    name = name.trim(),
                    mode = mode
                )
            )
            _message.value = when (result) {
                is Result.Success -> {
                    settings.setActiveBusinessId(result.data)
                    null
                }
                is Result.Error -> result.message
                Result.Loading -> null
            }
        }
    }

    fun archiveBusiness(id: Long) {
        viewModelScope.launch {
            val remaining = businesses.listBusinesses().filter { it.id != id }
            if (remaining.isEmpty()) {
                _message.value = "Create another business before archiving the last one"
                return@launch
            }
            when (val result = businesses.archiveBusiness(id)) {
                is Result.Success -> {
                    // Never leave an archived business selected.
                    if (settings.getActiveBusinessId() == id) {
                        settings.setActiveBusinessId(remaining.first().id)
                    }
                }
                is Result.Error -> _message.value = result.message
                Result.Loading -> Unit
            }
        }
    }

    fun consumeMessage() {
        _message.value = null
    }
}
