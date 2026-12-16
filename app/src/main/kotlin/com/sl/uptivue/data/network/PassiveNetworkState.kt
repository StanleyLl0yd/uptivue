package com.sl.uptivue.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.sl.uptivue.core.availability.NetworkTransport
import com.sl.uptivue.core.availability.PathCapabilities

internal sealed interface PassiveNetworkState {
    data object NoAccessibleDefault : PassiveNetworkState

    data object Unavailable : PassiveNetworkState

    data class Observed(
        val capabilities: PathCapabilities,
    ) : PassiveNetworkState
}

internal fun readPassiveNetwork(context: Context): PassiveNetworkState =
    try {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        if (manager == null) {
            PassiveNetworkState.Unavailable
        } else {
            readDefaultCapabilities(
                { manager.activeNetwork },
                { manager.getNetworkCapabilities(it)?.pathCapabilities() },
            )
        }
    } catch (_: RuntimeException) {
        PassiveNetworkState.Unavailable
    }

internal fun <N : Any> readDefaultCapabilities(
    active: () -> N?,
    capabilities: (N) -> PathCapabilities?,
): PassiveNetworkState {
    val first = active()
    val result = first?.let(capabilities)
    return when {
        first != active() -> PassiveNetworkState.Unavailable
        first == null -> PassiveNetworkState.NoAccessibleDefault
        result == null -> PassiveNetworkState.Unavailable
        else -> PassiveNetworkState.Observed(result)
    }
}

internal fun NetworkCapabilities.pathCapabilities(): PathCapabilities {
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
