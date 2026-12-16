package com.sl.uptivue.data.network

import com.sl.uptivue.core.availability.NetworkTransport
import com.sl.uptivue.core.availability.PathCapabilities
import org.junit.Assert.assertEquals
import org.junit.Test

class PassiveNetworkSnapshotTest {
    private val wifi = PathCapabilities(setOf(NetworkTransport.WIFI), true, true, false)

    @Test
    fun absentDefaultDoesNotInventCapabilities() {
        assertEquals(
            PassiveNetworkState.NoAccessibleDefault,
            readDefaultCapabilities<String>({ null }, { error("No network to inspect") }),
        )
    }

    @Test
    fun missingCapabilitiesAreUnknown() {
        assertEquals(
            PassiveNetworkState.Unavailable,
            readDefaultCapabilities({ "network" }, { null }),
        )
    }

    @Test
    fun changedNetworkDuringReadIsUnknownEvenWithKnownCapabilities() {
        val active = listOf("before", "after").iterator()
        assertEquals(
            PassiveNetworkState.Unavailable,
            readDefaultCapabilities({ active.next() }, { network ->
                assertEquals("before", network)
                wifi
            }),
        )
    }

    @Test
    fun sameNetworkReturnsOnlyTheObservedCapabilities() {
        var reads = 0
        val result =
            readDefaultCapabilities({ "network" }, { network ->
                assertEquals("network", network)
                reads++
                wifi
            })
        assertEquals(1, reads)
        assertEquals(PassiveNetworkState.Observed(wifi), result)
    }

    @Test
    fun newlyAvailableDefaultIsNotReportedAsAbsent() {
        val active = listOf(null, "network").iterator()
        assertEquals(
            PassiveNetworkState.Unavailable,
            readDefaultCapabilities({ active.next() }, { error("No initial network to inspect") }),
        )
    }
}
