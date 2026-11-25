package com.bahikhata.app.feature.auth

import androidx.lifecycle.ViewModel
import com.bahikhata.app.core.security.PinManager
import com.bahikhata.app.core.security.PinResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

sealed interface ChangePinUiState {
    data object Idle : ChangePinUiState
    data class Error(val message: String) : ChangePinUiState
    data object Done : ChangePinUiState
}

@HiltViewModel
class ChangePinViewModel @Inject constructor(
    private val pinManager: PinManager
) : ViewModel() {

    private val _state = MutableStateFlow<ChangePinUiState>(ChangePinUiState.Idle)
    val state: StateFlow<ChangePinUiState> = _state

    val hasPin: Boolean get() = pinManager.isPinSet()

    fun submit(current: String, next: String, confirm: String) {
        if (hasPin) {
            when (val check = pinManager.verify(current)) {
                PinResult.Ok -> Unit
                PinResult.NotSet -> Unit
                is PinResult.Wrong -> {
                    _state.value = ChangePinUiState.Error(
                        "Wrong PIN (${check.remainingAttempts} left)"
                    )
                    return
                }
                is PinResult.Locked -> {
                    _state.value = ChangePinUiState.Error("locked")
                    return
                }
            }
        }
        if (next != confirm || !pinManager.setPin(next)) {
            _state.value = ChangePinUiState.Error("mismatch")
            return
        }
        _state.value = ChangePinUiState.Done
    }
}
