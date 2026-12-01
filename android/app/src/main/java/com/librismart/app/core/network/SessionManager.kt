package com.librismart.app.core.network

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Global manager for observing and broadcasting user authentication session events,
 * such as token expiration (HTTP 401 Unauthorized).
 */
object SessionManager {

    private val _sessionExpiredEvent = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val sessionExpiredEvent = _sessionExpiredEvent.asSharedFlow()

    fun triggerSessionExpired(reason: String = "Your session has expired. Please sign in again.") {
        _sessionExpiredEvent.tryEmit(reason)
    }
}
