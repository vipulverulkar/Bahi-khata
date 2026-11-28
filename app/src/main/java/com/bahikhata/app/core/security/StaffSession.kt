package com.bahikhata.app.core.security

import com.bahikhata.app.domain.model.ActiveUser
import com.bahikhata.app.domain.model.ActorSource
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * In-memory sign-in state. The app always starts [ActiveUser.Locked];
 * the lock screen promotes exactly one user per unlock. A singleton so the
 * repositories enforce permissions against the same user the UI shows.
 */
@Singleton
class StaffSession @Inject constructor() : ActorSource {

    private val _active = MutableStateFlow<ActiveUser>(ActiveUser.Locked)
    val active: StateFlow<ActiveUser> = _active

    override fun current(): ActiveUser = _active.value

    fun signIn(user: ActiveUser) {
        _active.value = user
    }

    fun lock() {
        _active.value = ActiveUser.Locked
    }
}
