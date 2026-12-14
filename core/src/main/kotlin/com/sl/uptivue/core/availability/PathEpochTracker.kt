package com.sl.uptivue.core.availability

import java.util.UUID

enum class NetworkTransport { WIFI, CELLULAR, ETHERNET, VPN, OTHER }

enum class DefaultPathStatus { OBSERVED, NO_DEFAULT_NETWORK, RESTRICTED, UNKNOWN }

data class PathCapabilities(
    val transports: Set<NetworkTransport>,
    val internetCapability: Boolean,
    val validatedByPlatform: Boolean,
    val metered: Boolean,
)

data class DefaultPathSnapshot(
    val context: ProbeContext,
    val status: DefaultPathStatus,
    val capabilities: PathCapabilities?,
)

class PathEpochTracker<N : Any>(
    private val sessionId: UUID,
) {
    private var network: N? = null
    private var capabilities: PathCapabilities? = null
    private var linkObserved = false
    private var blocked: Boolean? = null
    private var token: UUID? = null

    fun available(value: N) {
        network = value
        capabilities = null
        linkObserved = false
        blocked = null
        token = null
    }

    fun capabilitiesChanged(
        value: N,
        updated: PathCapabilities,
    ) {
        if (value != network || updated == capabilities) return
        capabilities = updated.copy(transports = updated.transports.toSet())
        renew()
    }

    fun linkChanged(value: N) {
        if (value != network) return
        linkObserved = true
        renew()
    }

    fun blockedChanged(
        value: N,
        updated: Boolean,
    ) {
        if (value != network || blocked == updated) return
        blocked = updated
        renew()
    }

    fun lost(value: N) {
        if (value != network) return
        network = null
        capabilities = null
        linkObserved = false
        blocked = null
        token = null
    }

    fun snapshot(actual: N?): DefaultPathSnapshot {
        val current = token
        return when {
            actual == null -> unknown(DefaultPathStatus.NO_DEFAULT_NETWORK)
            actual == network && blocked == true -> unknown(DefaultPathStatus.RESTRICTED)
            actual != network || current == null -> unknown(DefaultPathStatus.UNKNOWN)
            else -> DefaultPathSnapshot(ProbeContext(sessionId, current), DefaultPathStatus.OBSERVED, capabilities)
        }
    }

    fun unavailable(): DefaultPathSnapshot = unknown(DefaultPathStatus.UNKNOWN)

    private fun renew() {
        token = if (capabilities != null && linkObserved && blocked == false) UUID.randomUUID() else null
    }

    private fun unknown(status: DefaultPathStatus) = DefaultPathSnapshot(ProbeContext(sessionId, null), status, null)
}
