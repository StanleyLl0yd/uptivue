package com.sl.uptivue.data.system

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.os.PersistableBundle
import android.os.SystemClock
import androidx.annotation.MainThread
import com.sl.uptivue.data.CallbackReceipt
import com.sl.uptivue.data.CallbackReceiptFactory
import com.sl.uptivue.data.CallbackSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

internal sealed interface ScheduleProbeState {
    data object Unknown : ScheduleProbeState

    data object Unavailable : ScheduleProbeState

    data object Cancelled : ScheduleProbeState

    data class Pending(
        val token: String,
        val requestedAt: Long,
        val earliestAt: Long,
    ) : ScheduleProbeState

    data class Observed(
        val offsetMillis: Long,
        val receipt: CallbackReceipt? = null,
    ) : ScheduleProbeState
}

internal fun observeScheduleCallback(
    state: ScheduleProbeState,
    token: String?,
    elapsedMillis: Long,
): ScheduleProbeState =
    when {
        state !is ScheduleProbeState.Pending || state.token != token -> state
        elapsedMillis < state.requestedAt -> ScheduleProbeState.Unavailable
        else -> ScheduleProbeState.Observed(elapsedMillis - state.earliestAt)
    }

internal object ScheduleProbe {
    const val JOB_ID = 87013
    const val TOKEN = "schedule-probe-token"
    private const val MINIMUM_DELAY_MILLIS = 15_000L
    private val mutableState = MutableStateFlow<ScheduleProbeState>(ScheduleProbeState.Unknown)
    val state = mutableState.asStateFlow()

    @MainThread
    fun schedule(context: Context) {
        if (state.value is ScheduleProbeState.Pending) return
        val token = UUID.randomUUID().toString()
        val accepted =
            try {
                val scheduler = context.getSystemService(JobScheduler::class.java)
                val extras = PersistableBundle().apply { putString(TOKEN, token) }
                val job =
                    JobInfo
                        .Builder(JOB_ID, ComponentName(context, ScheduleProbeService::class.java))
                        .setMinimumLatency(MINIMUM_DELAY_MILLIS)
                        .setExtras(extras)
                        .build()
                val now = SystemClock.elapsedRealtime()
                val pending = ScheduleProbeState.Pending(token, now, now + MINIMUM_DELAY_MILLIS)
                if (scheduler?.schedule(job) == JobScheduler.RESULT_SUCCESS) pending else null
            } catch (_: RuntimeException) {
                null
            }
        mutableState.value = accepted ?: ScheduleProbeState.Unavailable
    }

    @MainThread
    fun cancel(context: Context) {
        if (state.value !is ScheduleProbeState.Pending) return
        mutableState.value =
            try {
                val scheduler = requireNotNull(context.getSystemService(JobScheduler::class.java))
                scheduler.cancel(JOB_ID)
                ScheduleProbeState.Cancelled
            } catch (_: RuntimeException) {
                ScheduleProbeState.Unavailable
            }
    }

    @MainThread
    fun observe(token: String?) {
        val before = state.value
        val now = SystemClock.elapsedRealtime()
        val observed = observeScheduleCallback(before, token, now)
        mutableState.value =
            if (before is ScheduleProbeState.Pending && observed is ScheduleProbeState.Observed) {
                observed.copy(
                    receipt =
                        CallbackReceiptFactory.capture(
                            CallbackSource.OWN_SCHEDULED_WORK,
                            System.currentTimeMillis(),
                            before.requestedAt,
                            before.earliestAt,
                            now,
                        ),
                )
            } else {
                observed
            }
    }
}
