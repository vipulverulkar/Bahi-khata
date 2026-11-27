package com.bahikhata.app.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bahikhata.app.core.security.BiometricHelper
import com.bahikhata.app.core.security.PinManager
import com.bahikhata.app.core.security.PinResult
import com.bahikhata.app.core.security.StaffSession
import com.bahikhata.app.domain.model.ActiveUser
import com.bahikhata.app.domain.model.StaffMember
import com.bahikhata.app.domain.repository.SettingsRepository
import com.bahikhata.app.domain.repository.StaffRepository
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

sealed interface LockState {
    data object Idle : LockState
    data class Error(val message: String) : LockState
    data class LockedOut(val retryInMillis: Long) : LockState
    data object Unlocked : LockState
    /** Owner proved identity with biometrics and must choose a new PIN. */
    data object ChooseNewPin : LockState
}

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val pinManager: PinManager,
    val biometricHelper: BiometricHelper,
    private val staff: StaffRepository,
    private val settings: SettingsRepository,
    private val session: StaffSession
) : ViewModel() {

    private val _state = MutableStateFlow<LockState>(LockState.Idle)
    val state: StateFlow<LockState> = _state

    /** null = owner, otherwise the chosen staff member id. */
    private val _selectedStaffId = MutableStateFlow<Long?>(null)
    val selectedStaffId: StateFlow<Long?> = _selectedStaffId

    @OptIn(ExperimentalCoroutinesApi::class)
    val staffList: StateFlow<List<StaffMember>> =
        settings.observeActiveBusinessId().flatMapLatest { businessId ->
            if (businessId == null) flowOf(emptyList())
            else staff.observeStaff(businessId)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val isPinSet: Boolean get() = pinManager.isPinSet()
    val hasStaff: StateFlow<Boolean> =
        staffList.combine(flowOf(Unit)) { list, _ -> list.isNotEmpty() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Hardware support AND the user's opt-in both required; owner only. */
    val canUseBiometric: StateFlow<Boolean> =
        combine(
            settings.observeBiometricEnabled(),
            flowOf(biometricHelper.canAuthenticate()),
            _selectedStaffId
        ) { enabled, supported, selected ->
            enabled && supported && selected == null
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun selectUser(staffId: Long?) {
        _selectedStaffId.value = staffId
        _state.value = LockState.Idle
    }

    fun unlock(pin: String, wrongMsg: String) {
        val staffId = _selectedStaffId.value
        if (staffId == null) {
            unlockOwner(pin, wrongMsg)
        } else {
            unlockStaff(staffId, pin, wrongMsg)
        }
    }

    private fun unlockOwner(pin: String, wrongMsg: String) {
        viewModelScope.launch {
            _state.value = when (val result = pinManager.verify(pin)) {
                PinResult.Ok -> {
                    session.signIn(ActiveUser.Owner)
                    LockState.Unlocked
                }
                PinResult.NotSet -> {
                    session.signIn(ActiveUser.Owner)
                    LockState.Unlocked
                }
                is PinResult.Wrong -> LockState.Error(
                    "$wrongMsg (${result.remainingAttempts})"
                )
                is PinResult.Locked -> LockState.LockedOut(result.retryInMillis)
            }
        }
    }

    private fun unlockStaff(staffId: Long, pin: String, wrongMsg: String) {
        viewModelScope.launch {
            pinManager.staffLockedFor(staffId)?.let {
                _state.value = LockState.LockedOut(it)
                return@launch
            }
            val member = staff.getStaff(staffId)
            if (member == null || !member.isActive) {
                _state.value = LockState.Error(wrongMsg)
                return@launch
            }
            val ok = staff.verifyPin(staffId, pin)
            when (val result = pinManager.recordStaffResult(staffId, ok)) {
                PinResult.Ok -> {
                    session.signIn(
                        ActiveUser.Staff(
                            id = member.id,
                            name = member.name,
                            role = member.role,
                            businessId = member.businessId
                        )
                    )
                    _state.value = LockState.Unlocked
                }
                is PinResult.Wrong -> _state.value =
                    LockState.Error("$wrongMsg (${result.remainingAttempts})")
                is PinResult.Locked -> _state.value = LockState.LockedOut(result.retryInMillis)
                PinResult.NotSet -> _state.value = LockState.Error(wrongMsg)
            }
        }
    }

    /** Biometric re-authentication for a forgotten owner PIN. */
    fun biometricResetSuccess() {
        _state.value = LockState.ChooseNewPin
    }

    /** Only reachable after [biometricResetSuccess]. */
    fun setNewPin(pin: String, confirm: String, mismatchMsg: String) {
        if (_state.value != LockState.ChooseNewPin) return
        if (pin != confirm || !pinManager.setPin(pin)) {
            _state.value = LockState.ChooseNewPin
            _resetError.value = mismatchMsg
            return
        }
        _resetError.value = null
        session.signIn(ActiveUser.Owner)
        _state.value = LockState.Unlocked
    }

    private val _resetError = MutableStateFlow<String?>(null)
    val resetError: StateFlow<String?> = _resetError

    /** Last resort for a forgotten PIN: wipes all app data (process exits). */
    fun eraseAllData(context: android.content.Context) {
        val am = context.getSystemService(android.content.Context.ACTIVITY_SERVICE)
            as android.app.ActivityManager
        am.clearApplicationUserData()
    }

    /** Lets the lock screen restart cleanly after a relock. */
    fun reset() {
        _state.value = LockState.Idle
        _selectedStaffId.value = null
    }

    fun biometricSuccess() {
        session.signIn(ActiveUser.Owner)
        _state.value = LockState.Unlocked
    }

    fun biometricError(message: String) {
        _state.value = LockState.Error(message)
    }
}
