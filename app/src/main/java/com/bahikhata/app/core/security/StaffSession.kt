package com.bahikhata.app.core.security

import com.bahikhata.app.domain.model.ActiveUser
import dagger.hilt.android.scopes.ActivityRetainedScoped
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * In-memory sign-in state. The app always starts [ActiveUser.Locked];
 * the lock screen promotes exactly one user per unlock.
 */
@ActivityRetainedScoped
class StaffSession @Inject constructor() {

    private val _active = MutableStateFlow<ActiveUser>(ActiveUser.Locked)
    val active: StateFlow<ActiveUser> = _active

    fun signIn(user: ActiveUser) {
        _active.value = user
    }

    fun lock() {
        _active.value = ActiveUser.Locked
    }
}
