package com.bahikhata.app.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bahikhata.app.core.datastore.PreferencesManager
import com.bahikhata.app.core.security.PinManager
import com.bahikhata.app.data.local.entity.BusinessEntity
import com.bahikhata.app.data.local.entity.UserEntity
import com.bahikhata.app.core.database.BahiKhataDatabase
import com.bahikhata.app.domain.model.BusinessMode
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

sealed interface SplashDecision {
    data object Loading : SplashDecision
    data object Onboarding : SplashDecision
    data object Locked : SplashDecision
    data object Home : SplashDecision
}

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val prefs: PreferencesManager,
    private val pinManager: PinManager,
    private val db: BahiKhataDatabase,
    private val session: com.bahikhata.app.core.security.StaffSession
) : ViewModel() {

    private val _decision = MutableStateFlow<SplashDecision>(SplashDecision.Loading)
    val decision: StateFlow<SplashDecision> = _decision

    init {
        viewModelScope.launch {
            val done = prefs.observeOnboardingDone().first()
            _decision.value = when {
                !done -> SplashDecision.Onboarding
                pinManager.isPinSet() -> SplashDecision.Locked
                else -> {
                    // No PIN means nothing to unlock: the owner is signed in,
                    // otherwise every permission-gated action stays hidden.
                    session.signIn(com.bahikhata.app.domain.model.ActiveUser.Owner)
                    SplashDecision.Home
                }
            }
        }
    }

    suspend fun setLanguage(code: String) = prefs.setLanguage(code)

    suspend fun currentLanguage(): String = prefs.observeLanguage().first()

    suspend fun createProfile(
        userName: String,
        businessName: String,
        mode: BusinessMode,
        mobile: String?,
        address: String?
    ): Long {
        val userId = prefs.getUserId() ?: db.userDao().insert(
            UserEntity(name = userName, mobile = mobile)
        ).also { prefs.setUserId(it) }
        val businessId = db.businessDao().insert(
            BusinessEntity(
                uuid = UUID.randomUUID().toString(),
                userId = userId,
                name = businessName.ifBlank { userName },
                mode = mode.name
            )
        )
        prefs.setActiveBusinessId(businessId)
        return businessId
    }

    suspend fun finishOnboarding() {
        prefs.setOnboardingDone(true)
        // The person who just set up the app is the owner.
        session.signIn(com.bahikhata.app.domain.model.ActiveUser.Owner)
    }

    fun savePin(pin: String): Boolean = pinManager.setPin(pin)
}
