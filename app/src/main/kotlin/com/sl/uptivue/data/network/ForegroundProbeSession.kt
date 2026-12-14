package com.sl.uptivue.data.network

import android.os.SystemClock
import com.sl.uptivue.core.resource.BudgetDecision
import com.sl.uptivue.core.resource.MonitoringIntensity
import com.sl.uptivue.core.resource.ResourceLimit
import com.sl.uptivue.core.resource.ResourceSnapshot
import com.sl.uptivue.core.resource.SessionBudget
import com.sl.uptivue.data.system.ResourceContextReader
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import javax.inject.Inject

enum class SessionEnd { LIMIT, DEFERRED, FULL, UNAVAILABLE, CANCELLED, FAILED }

data class ProbeSessionProgress(
    val intensity: MonitoringIntensity,
    val attempted: Int = 0,
    val recorded: Int = 0,
    val end: SessionEnd? = null,
    val resourceLimit: ResourceLimit? = null,
)

internal class SessionRunner(
    private val clock: () -> Long,
    private val sample: suspend () -> ResourceSnapshot,
    private val wait: suspend (Long) -> Unit,
    private val probe: suspend () -> ManualCheckResult,
) {
    suspend fun run(
        mode: MonitoringIntensity,
        update: (ProbeSessionProgress) -> Unit,
    ): ProbeSessionProgress {
        val budget = SessionBudget(mode, clock())
        var progress = ProbeSessionProgress(mode)
        update(progress)
        while (budget.decision(clock()) == BudgetDecision.READY) {
            val limitation = sample().limit()
            currentCoroutineContext().ensureActive()
            if (limitation != null) {
                return progress.copy(end = SessionEnd.DEFERRED, resourceLimit = limitation)
            }
            val now = clock()
            if (!budget.admit(now)) break
            progress = progress.copy(attempted = budget.attempts)
            update(progress)
            val remaining = budget.remainingMillis(now)
            val result = withTimeoutOrNull(remaining) { probe() }
            progress =
                when (result) {
                    ManualCheckResult.RECORDED -> progress.copy(recorded = progress.recorded + 1)
                    ManualCheckResult.FULL -> return progress.copy(end = SessionEnd.FULL)
                    ManualCheckResult.CONTRACT_UNAVAILABLE -> return progress.copy(end = SessionEnd.UNAVAILABLE)
                    null -> return progress.copy(end = SessionEnd.LIMIT)
                }
            update(progress)
            if (budget.attempts >= mode.maxChecks) break
            val remainingAfter = budget.remainingMillis(clock())
            if (remainingAfter <= mode.intervalMillis) break
            wait(mode.intervalMillis)
        }
        val end =
            if (budget.decision(clock()) == BudgetDecision.CLOCK_UNKNOWN) SessionEnd.UNAVAILABLE else SessionEnd.LIMIT
        return progress.copy(end = end)
    }
}

class ForegroundProbeSession
    @Inject
    constructor(
        private val checks: ManualAvailabilityCheck,
        private val contextReader: ResourceContextReader,
    ) {
        suspend fun run(
            id: UUID,
            mode: MonitoringIntensity,
            update: (ProbeSessionProgress) -> Unit,
        ): ProbeSessionProgress =
            try {
                SessionRunner(
                    clock = SystemClock::elapsedRealtime,
                    sample = contextReader::read,
                    wait = { delay(it) },
                    probe = { checks.run(id) },
                ).run(mode, update)
            } finally {
                checks.stopObservation()
            }
    }
