package com.sl.uptivue.data.system

import org.junit.Assert.assertEquals
import org.junit.Test

class SystemPowerReaderTest {
    @Test
    fun explicitFalseIsNotUnknown() {
        assertEquals(ObservedFlag.YES, readFlag { true })
        assertEquals(ObservedFlag.NO, readFlag { false })
        assertEquals(ObservedFlag.UNKNOWN, readFlag { null })
    }

    @Test
    fun unavailableOrRestrictedServiceDoesNotInventState() {
        assertEquals(ObservedFlag.UNKNOWN, readFlag { throw SecurityException("fixture") })
        assertEquals(ObservedFlag.UNKNOWN, readFlag { throw IllegalStateException("fixture") })
    }
}
