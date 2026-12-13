package com.sl.uptivue.data.network

import com.sl.uptivue.core.availability.CoverageGap
import com.sl.uptivue.core.availability.DefaultPathSnapshot
import com.sl.uptivue.core.availability.DefaultPathStatus
import com.sl.uptivue.core.availability.ProbeContext
import com.sl.uptivue.core.availability.ProbeOutcome
import com.sl.uptivue.core.availability.ProbeStages
import com.sl.uptivue.core.availability.StageObservation
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class ManualProbeCaptureTest {
    private val scope = ProbeContext(UUID(1, 1), UUID(2, 1))
    private val observed = DefaultPathSnapshot(scope, DefaultPathStatus.OBSERVED, null)
    private val unknown = DefaultPathSnapshot(scope.copy(pathToken = null), DefaultPathStatus.UNKNOWN, null)

    @Test
    fun unavailableContextNeverDispatchesNetworkRequest() =
        runBlocking {
            for ((status, gap) in listOf(
                DefaultPathStatus.UNKNOWN to CoverageGap.UNAVAILABLE,
                DefaultPathStatus.NO_DEFAULT_NETWORK to CoverageGap.NO_DEFAULT_NETWORK,
                DefaultPathStatus.RESTRICTED to CoverageGap.RESTRICTED,
            )) {
                var dispatched = false
                val result =
                    captureManualProbe(
                        ProbePathSource(
                            unknown,
                            { unknown.copy(status = status) },
                            { error("No request issued") },
                        ),
                        ProbeClock({ 10L }, { 20L }),
                        {
                            dispatched = true
                            ProbeMeasurement(ProbeOutcome.HttpResponse(200))
                        },
                        { error("Unexpected cancellation") },
                    )
                assertFalse(dispatched)
                assertEquals(ProbeOutcome.Unobserved(gap), result.outcome)
            }
        }

    @Test
    fun observedRequestExcludesPreparationTimeAndRetainsRawResponseAfterPathChange() =
        runBlocking {
            var time = 10L
            val completed = StageObservation.COMPLETION_OBSERVED
            val stages = ProbeStages(completed, completed, completed, completed)
            val result =
                captureManualProbe(
                    ProbePathSource(
                        unknown,
                        {
                            time = 20L
                            observed
                        },
                        { observed.copy(context = scope.copy(pathToken = UUID(2, 2))) },
                    ),
                    ProbeClock({ time }, { 42L }),
                    {
                        time = 30L
                        ProbeMeasurement(ProbeOutcome.HttpResponse(204), stages)
                    },
                    { error("Unexpected cancellation") },
                )
            assertEquals(20L, result.startedElapsedMillis)
            assertEquals(30L, result.completedElapsedMillis)
            assertEquals(42L, result.completedWallMillis)
            assertEquals(ProbeOutcome.HttpResponse(204), result.outcome)
            assertEquals(CoverageGap.PATH_CHANGED, result.scopeGap)
            assertEquals(stages, result.stages)
            assertEquals(observed, result.before)
        }

    @Test
    fun stablePathPreservesComparableResponse() =
        runBlocking {
            val result =
                captureManualProbe(
                    ProbePathSource(unknown, { observed }, { observed }),
                    ProbeClock({ 10L }, { 20L }),
                    { ProbeMeasurement(ProbeOutcome.HttpResponse(503)) },
                    { error("Unexpected cancellation") },
                )
            assertEquals(ProbeOutcome.HttpResponse(503), result.outcome)
            assertNull(result.scopeGap)
        }

    @Test
    fun cancellationDuringPreparationAndRequestIsRecordedExactlyOnce() =
        runBlocking {
            for (cancelDuringPrepare in listOf(true, false)) {
                val records = mutableListOf<CapturedProbe>()
                var dispatched = false
                val job =
                    launch(start = CoroutineStart.UNDISPATCHED) {
                        captureManualProbe(
                            ProbePathSource(
                                unknown,
                                { if (cancelDuringPrepare) awaitCancellation() else observed },
                                { error("Cancelled request cannot have after snapshot") },
                            ),
                            ProbeClock({ 10L }, { 20L }),
                            {
                                dispatched = true
                                awaitCancellation()
                            },
                            { records += it },
                        )
                        error("Cancellation must propagate")
                    }
                job.cancelAndJoin()
                assertTrue(job.isCancelled)
                assertEquals(!cancelDuringPrepare, dispatched)
                val record = records.single()
                assertEquals(ProbeOutcome.Unobserved(CoverageGap.CANCELLED), record.outcome)
                assertNull(record.stages)
                assertEquals(if (cancelDuringPrepare) unknown else observed, record.before)
            }
        }
}
