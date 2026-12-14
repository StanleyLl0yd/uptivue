package com.sl.uptivue.data.network

import com.sl.uptivue.core.resource.MonitoringIntensity
import com.sl.uptivue.core.resource.ResourceLimit
import com.sl.uptivue.core.resource.ResourceSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ForegroundProbeSessionTest {
    private val clear = ResourceSnapshot(false, false, false, false, false, false)

    @Test
    fun balancedSessionStopsBeforeTrafficWhenMeteringChanges() =
        runBlocking {
            var now = 0L
            var calls = 0
            var samples = 0
            val result =
                SessionRunner(
                    clock = { now },
                    sample = { if (++samples == 1) clear else clear.copy(metered = true) },
                    wait = { now += it },
                    probe = {
                        calls += 1
                        ManualCheckResult.RECORDED
                    },
                ).run(MonitoringIntensity.BALANCED) {}
            assertEquals(1, calls)
            assertEquals(1, result.recorded)
            assertEquals(SessionEnd.DEFERRED, result.end)
            assertEquals(ResourceLimit.METERED, result.resourceLimit)
        }

    @Test
    fun unknownInitialConditionsNeverInvokeProbe() =
        runBlocking {
            val result =
                SessionRunner(
                    clock = { 0 },
                    sample = { clear.copy(thermal = null) },
                    wait = { error("Unexpected wait") },
                    probe = { error("Unexpected traffic") },
                ).run(MonitoringIntensity.ENHANCED) {}
            assertEquals(0, result.attempted)
            assertEquals(ResourceLimit.UNKNOWN, result.resourceLimit)
        }

    @Test
    fun ecoSessionUsesExactBudgetAndCancellationPropagates() =
        runBlocking {
            var now = 0L
            var calls = 0
            val runner =
                SessionRunner(
                    clock = { now },
                    sample = { clear },
                    wait = { now += it },
                    probe = {
                        calls += 1
                        ManualCheckResult.RECORDED
                    },
                )
            assertEquals(2, runner.run(MonitoringIntensity.ECO) {}.recorded)
            assertEquals(2, calls)
            assertEquals(60_000L, now)
            val cancelled =
                SessionRunner(
                    clock = { now },
                    sample = { clear },
                    wait = { throw CancellationException("fixture") },
                    probe = { ManualCheckResult.RECORDED },
                )
            val failure = runCatching { cancelled.run(MonitoringIntensity.ECO) {} }.exceptionOrNull()
            assertTrue(failure is CancellationException)
        }
}
