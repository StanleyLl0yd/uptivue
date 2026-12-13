package com.sl.uptivue.data.network

import com.sl.uptivue.core.availability.CoverageGap
import com.sl.uptivue.core.availability.DefaultPathSnapshot
import com.sl.uptivue.core.availability.DefaultPathStatus
import com.sl.uptivue.core.availability.ProbeOutcome
import com.sl.uptivue.core.availability.ProbeStages
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal data class CapturedProbe(
    val before: DefaultPathSnapshot,
    val startedElapsedMillis: Long,
    val completedElapsedMillis: Long,
    val completedWallMillis: Long,
    val outcome: ProbeOutcome,
    val scopeGap: CoverageGap?,
    val stages: ProbeStages? = null,
)

internal class ProbeClock(
    val elapsed: () -> Long,
    val wall: () -> Long,
)

internal class ProbePathSource(
    val initial: DefaultPathSnapshot,
    val prepare: suspend () -> DefaultPathSnapshot,
    val snapshot: () -> DefaultPathSnapshot,
)

internal suspend fun captureManualProbe(
    path: ProbePathSource,
    clock: ProbeClock,
    check: suspend () -> ProbeMeasurement,
    onCancelled: suspend (CapturedProbe) -> Unit,
): CapturedProbe {
    var before = path.initial
    var started = clock.elapsed()

    fun capture(
        outcome: ProbeOutcome,
        gap: CoverageGap? = null,
        stages: ProbeStages? = null,
    ) = CapturedProbe(before, started, clock.elapsed(), clock.wall(), outcome, gap, stages)

    return try {
        before = path.prepare()
        currentCoroutineContext().ensureActive()
        val unavailable =
            when (before.status) {
                DefaultPathStatus.NO_DEFAULT_NETWORK -> CoverageGap.NO_DEFAULT_NETWORK
                DefaultPathStatus.RESTRICTED -> CoverageGap.RESTRICTED
                DefaultPathStatus.UNKNOWN -> CoverageGap.UNAVAILABLE
                DefaultPathStatus.OBSERVED -> null
            }
        if (unavailable != null) {
            capture(ProbeOutcome.Unobserved(unavailable))
        } else {
            started = clock.elapsed()
            val measurement = check()
            val after = path.snapshot()
            val gap =
                when {
                    after.status == DefaultPathStatus.RESTRICTED -> CoverageGap.RESTRICTED

                    after.status != DefaultPathStatus.OBSERVED ||
                        !before.context.comparableTo(after.context) -> CoverageGap.PATH_CHANGED

                    else -> null
                }
            capture(measurement.outcome, gap, measurement.stages)
        }
    } catch (cancelled: CancellationException) {
        val observation = capture(ProbeOutcome.Unobserved(CoverageGap.CANCELLED))
        withContext(NonCancellable) { onCancelled(observation) }
        throw cancelled
    }
}
