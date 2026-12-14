package com.sl.uptivue.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import com.sl.uptivue.core.availability.DefaultPathSnapshot
import com.sl.uptivue.core.availability.DefaultPathStatus
import com.sl.uptivue.core.availability.NetworkTransport
import com.sl.uptivue.core.availability.PathCapabilities
import com.sl.uptivue.core.availability.PathEpochTracker
import com.sl.uptivue.core.availability.ProbeContext
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultNetworkObserver
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) {
        private val manager = context.getSystemService(ConnectivityManager::class.java)
        private val lock = Any()
        private val unavailableSession = UUID.randomUUID()
        private var registration: Registration? = null
        private val changes = MutableStateFlow(0L)

        private fun signal() {
            changes.value += 1
        }

        suspend fun awaitSnapshot(): DefaultPathSnapshot {
            withTimeoutOrNull(SNAPSHOT_TIMEOUT_MILLIS) {
                changes.first { snapshot().status != DefaultPathStatus.UNKNOWN }
            }
            return snapshot()
        }

        fun start(): Boolean =
            synchronized(lock) {
                if (registration != null) return@synchronized true
                val connectivity = manager ?: return@synchronized false
                val next = Registration()
                registration = next
                try {
                    connectivity.registerDefaultNetworkCallback(next)
                    true
                } catch (_: RuntimeException) {
                    registration = null
                    false
                }
            }

        fun stop() {
            val previous =
                synchronized(lock) {
                    registration.also {
                        registration = null
                        signal()
                    }
                } ?: return
            try {
                manager?.unregisterNetworkCallback(previous)
            } catch (_: RuntimeException) {
                // Stale callbacks cannot publish after registration is cleared.
            }
        }

        fun snapshot(): DefaultPathSnapshot =
            synchronized(lock) {
                val current =
                    registration ?: return@synchronized DefaultPathSnapshot(
                        ProbeContext(unavailableSession, null),
                        DefaultPathStatus.UNKNOWN,
                        null,
                    )
                try {
                    current.tracker.snapshot(manager?.activeNetwork)
                } catch (_: RuntimeException) {
                    current.tracker.unavailable()
                }
            }

        private inner class Registration : ConnectivityManager.NetworkCallback() {
            val tracker = PathEpochTracker<Network>(UUID.randomUUID())

            override fun onAvailable(network: Network) =
                synchronized(lock) {
                    if (registration === this) {
                        tracker.available(network)
                        signal()
                    }
                }

            override fun onCapabilitiesChanged(
                network: Network,
                capabilities: NetworkCapabilities,
            ) = synchronized(lock) {
                if (registration === this) {
                    tracker.capabilitiesChanged(network, capabilities.snapshot())
                    signal()
                }
            }

            override fun onLinkPropertiesChanged(
                network: Network,
                linkProperties: LinkProperties,
            ) = synchronized(lock) {
                if (registration === this) {
                    tracker.linkChanged(network)
                    signal()
                }
            }

            override fun onBlockedStatusChanged(
                network: Network,
                blocked: Boolean,
            ) = synchronized(lock) {
                if (registration === this) {
                    tracker.blockedChanged(network, blocked)
                    signal()
                }
            }

            override fun onLost(network: Network) =
                synchronized(lock) {
                    if (registration === this) {
                        tracker.lost(network)
                        signal()
                    }
                }
        }

        private companion object {
            const val SNAPSHOT_TIMEOUT_MILLIS = 2000L
        }

        private fun NetworkCapabilities.snapshot(): PathCapabilities {
            val transports =
                buildSet {
                    if (hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) add(NetworkTransport.WIFI)
                    if (hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) add(NetworkTransport.CELLULAR)
                    if (hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) add(NetworkTransport.ETHERNET)
                    if (hasTransport(NetworkCapabilities.TRANSPORT_VPN)) add(NetworkTransport.VPN)
                    if (isEmpty()) add(NetworkTransport.OTHER)
                }
            return PathCapabilities(
                transports,
                hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
                hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
                !hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
            )
        }
    }
