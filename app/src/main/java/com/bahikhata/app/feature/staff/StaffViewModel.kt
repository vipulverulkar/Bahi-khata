package com.bahikhata.app.feature.staff

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bahikhata.app.core.common.Result
import com.bahikhata.app.core.security.StaffSession
import com.bahikhata.app.domain.model.StaffMember
import com.bahikhata.app.domain.model.StaffRole
import com.bahikhata.app.domain.model.assignableRoles
import com.bahikhata.app.domain.repository.SettingsRepository
import com.bahikhata.app.domain.repository.StaffRepository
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
class StaffViewModel @Inject constructor(
    private val staff: StaffRepository,
    private val settings: SettingsRepository,
    val session: StaffSession
) : ViewModel() {

    @OptIn(ExperimentalCoroutinesApi::class)
    val list: StateFlow<List<StaffMember>> =
        settings.observeActiveBusinessId().flatMapLatest { businessId ->
            if (businessId == null) flowOf(emptyList())
            else staff.observeStaff(businessId)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun archive(id: Long) {
        viewModelScope.launch { staff.archiveStaff(id) }
    }
}

@HiltViewModel
class StaffEditorViewModel @Inject constructor(
    private val staff: StaffRepository,
    private val settings: SettingsRepository,
    val session: StaffSession,
    savedStateHandle: androidx.lifecycle.SavedStateHandle
) : ViewModel() {

    private val staffId: Long = savedStateHandle.get<Long>("staffId") ?: -1L
    val isEditMode: Boolean = staffId > 0

    private val _existing = MutableStateFlow<StaffMember?>(null)
    val existing: StateFlow<StaffMember?> = _existing

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _saved = MutableStateFlow(false)
    val saved: StateFlow<Boolean> = _saved

    init {
        if (isEditMode) {
            viewModelScope.launch {
                _existing.value = staff.getStaff(staffId)
            }
        }
    }

    fun assignableRoles(): Set<StaffRole> =
        assignableRoles(session.active.value)

    fun save(
        name: String,
        phone: String?,
        role: StaffRole,
        pin: String,
        confirmPin: String,
        invalidMessage: String
    ) {
        viewModelScope.launch {
            val businessId = settings.getActiveBusinessId()
            if (businessId == null) {
                _error.value = invalidMessage
                return@launch
            }
            val allowed = assignableRoles(session.active.value)
            val result = if (isEditMode) {
                val current = _existing.value
                if (current == null) {
                    _error.value = invalidMessage
                    return@launch
                }
                val updated = staff.updateStaff(
                    staffId, name, phone, role, allowed
                )
                if (updated is Result.Success && pin.isNotBlank()) {
                    if (pin != confirmPin) {
                        _error.value = invalidMessage
                        return@launch
                    }
                    staff.resetPin(staffId, pin)
                } else {
                    updated
                }
            } else {
                if (pin.isBlank() || pin != confirmPin) {
                    _error.value = invalidMessage
                    return@launch
                }
                staff.createStaff(businessId, name, phone, role, pin, allowed)
            }
            when (result) {
                is Result.Success -> _saved.value = true
                is Result.Error -> _error.value = result.message
                Result.Loading -> Unit
            }
        }
    }
}
