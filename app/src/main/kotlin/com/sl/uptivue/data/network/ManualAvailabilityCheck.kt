package com.sl.uptivue.data.network

import android.os.SystemClock
import com.sl.uptivue.core.availability.ProbeEvidence
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

enum class ManualCheckResult { RECORDED, FULL, CONTRACT_UNAVAILABLE }

@Singleton
class ManualAvailabilityCheck
    @Inject
    constructor(
        private val store: AvailabilityStore,
        private val observer: DefaultNetworkObserver,
        private val probe: HttpsProbe,
    ) {
        fun stopObservation() = observer.stop()

        suspend fun run(id: UUID): ManualCheckResult {
            if (!store.canRecord()) return ManualCheckResult.FULL
            return store.load(id)?.let { runLoaded(it) } ?: ManualCheckResult.CONTRACT_UNAVAILABLE
        }

        private suspend fun runLoaded(contract: SavedAvailabilityContract): ManualCheckResult {
            val evidenceId = UUID.randomUUID()

            suspend fun persist(observation: CapturedProbe): ManualCheckResult {
                val evidence =
                    ProbeEvidence(
                        evidenceId,
                        contract.rule.id,
                        contract.rule.revision,
                        1,
                        observation.completedWallMillis,
                        observation.startedElapsedMillis,
                        observation.completedElapsedMillis,
                        observation.before.context,
                        observation.outcome,
                        observation.scopeGap,
                        observation.stages,
                    )
                return when (store.record(evidence, observation.before.capabilities)) {
                    AppendResult.RECORDED -> ManualCheckResult.RECORDED
                    AppendResult.FULL -> ManualCheckResult.FULL
                    AppendResult.CONTRACT_CHANGED -> ManualCheckResult.CONTRACT_UNAVAILABLE
                }
            }

            val observation =
                captureManualProbe(
                    path =
                        ProbePathSource(
                            initial = observer.snapshot(),
                            prepare = { if (observer.start()) observer.awaitSnapshot() else observer.snapshot() },
                            snapshot = observer::snapshot,
                        ),
                    clock = ProbeClock(SystemClock::elapsedRealtime, System::currentTimeMillis),
                    check = { probe.measure(contract.endpoint) },
                    onCancelled = { persist(it) },
                )
            return withContext(NonCancellable) { persist(observation) }
        }
    }
