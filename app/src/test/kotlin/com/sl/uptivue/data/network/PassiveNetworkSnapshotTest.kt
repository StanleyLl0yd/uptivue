package com.sl.uptivue.data.network

import org.junit.Assert.assertEquals
import org.junit.Test

class PassiveNetworkSnapshotTest {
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
    fun changedNetworkDuringReadIsUnknown() {
        val active = listOf("before", "after").iterator()
        assertEquals(
            PassiveNetworkState.Unavailable,
            readDefaultCapabilities({ active.next() }, { null }),
        )
    }
}
