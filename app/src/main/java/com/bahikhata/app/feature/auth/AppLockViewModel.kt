package com.bahikhata.app.feature.auth

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import com.bahikhata.app.core.security.PinManager
import com.bahikhata.app.core.security.StaffSession
import com.bahikhata.app.domain.model.ActiveUser
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

/**
 * App-wide lock policy: re-locks after the app has been in the background
 * longer than [GRACE_MILLIS]. The short grace keeps quick trips to the
 * camera, UPI app or WhatsApp from forcing a PIN entry.
 */
@HiltViewModel
class AppLockViewModel @Inject constructor(
    private val session: StaffSession,
    private val pinManager: PinManager
) : ViewModel() {

    val active: StateFlow<ActiveUser> = session.active

    private var backgroundedAt = 0L

    /** A lock only means something when a PIN exists. */
    fun lockEnabled(): Boolean = pinManager.isPinSet()

    fun onBackgrounded() {
        backgroundedAt = SystemClock.elapsedRealtime()
    }

    fun onForegrounded() {
        val since = backgroundedAt
        backgroundedAt = 0L
        if (since == 0L || !lockEnabled()) return
        if (SystemClock.elapsedRealtime() - since >= GRACE_MILLIS &&
            session.active.value != ActiveUser.Locked
        ) {
            session.lock()
        }
    }

    /** "Lock / switch user" from settings. */
    fun lockNow() {
        if (lockEnabled()) session.lock()
    }

    companion object {
        const val GRACE_MILLIS = 30_000L
    }
}
