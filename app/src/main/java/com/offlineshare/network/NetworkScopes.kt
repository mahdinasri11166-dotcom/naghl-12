package com.offlineshare.network

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import java.util.concurrent.atomic.AtomicReference

/**
 * Shared IO scopes for long-running network work outside Activities.
 * Prefer lifecycleScope / viewModelScope in UI; use these for Service-level tasks.
 */
object NetworkScopes {
    private val serviceJob = AtomicReference(SupervisorJob())

    /** Fresh scope bound to TransferService lifetime-like work. */
    fun serviceScope(): CoroutineScope =
        CoroutineScope(serviceJob.get() + Dispatchers.IO)

    fun resetServiceScope() {
        serviceJob.getAndSet(SupervisorJob()).cancel()
    }

    val appIo: CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO)
}
