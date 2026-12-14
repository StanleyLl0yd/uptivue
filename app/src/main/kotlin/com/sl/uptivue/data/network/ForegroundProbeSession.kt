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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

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
        while (progress.end == null && budget.decision(clock()) == BudgetDecision.READY) {
            progress = attempt(budget, progress, update)
            update(progress)
            if (progress.end == null && budget.attempts < mode.maxChecks &&
                budget.remainingMillis(clock()) > mode.intervalMillis
            ) {
                wait(mode.intervalMillis)
            } else {
                break
            }
        }
        val end =
            progress.end ?: if (budget.decision(clock()) == BudgetDecision.CLOCK_UNKNOWN) {
                SessionEnd.UNAVAILABLE
            } else {
                SessionEnd.LIMIT
            }
        return progress.copy(end = end)
    }

    private suspend fun attempt(
        budget: SessionBudget,
        progress: ProbeSessionProgress,
        update: (ProbeSessionProgress) -> Unit,
    ): ProbeSessionProgress {
        val limitation = sample().limit()
        currentCoroutineContext().ensureActive()
        val now = clock()
        return when {
            limitation != null -> {
                progress.copy(end = SessionEnd.DEFERRED, resourceLimit = limitation)
            }

            !budget.admit(now) -> {
                val end =
                    if (budget.decision(now) == BudgetDecision.CLOCK_UNKNOWN) {
                        SessionEnd.UNAVAILABLE
                    } else {
                        SessionEnd.LIMIT
                    }
                progress.copy(end = end)
            }

            else -> {
                val admitted = progress.copy(attempted = budget.attempts)
                update(admitted)
                when (withTimeoutOrNull(budget.remainingMillis(now)) { probe() }) {
                    ManualCheckResult.RECORDED -> admitted.copy(recorded = admitted.recorded + 1)
                    ManualCheckResult.FULL -> admitted.copy(end = SessionEnd.FULL)
                    ManualCheckResult.CONTRACT_UNAVAILABLE -> admitted.copy(end = SessionEnd.UNAVAILABLE)
                    null -> admitted.copy(end = SessionEnd.LIMIT)
                }
            }
        }
    }
}

@Singleton
class ForegroundProbeSession
    @Inject
    constructor(
        private val checks: ManualAvailabilityCheck,
        private val contextReader: ResourceContextReader,
    ) {
        private val gate = Mutex()

        suspend fun run(
            id: UUID,
            mode: MonitoringIntensity,
            update: (ProbeSessionProgress) -> Unit,
        ): ProbeSessionProgress {
            if (!gate.tryLock()) return ProbeSessionProgress(mode, end = SessionEnd.UNAVAILABLE)
            return try {
                SessionRunner(
                    clock = SystemClock::elapsedRealtime,
                    sample = contextReader::read,
                    wait = { delay(it) },
                    probe = { checks.run(id) },
                ).run(mode, update)
            } finally {
                try {
                    checks.stopObservation()
                } finally {
                    gate.unlock()
                }
            }
        }
    }
