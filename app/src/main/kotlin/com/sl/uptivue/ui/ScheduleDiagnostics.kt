package com.sl.uptivue.ui

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sl.uptivue.R
import com.sl.uptivue.data.system.ScheduleProbe
import com.sl.uptivue.data.system.ScheduleProbeState

internal fun LazyListScope.scheduleDiagnostics(
    receipts: CallbackHistoryState,
    model: CallbackHistoryViewModel,
) {
    item("schedule-diagnostics-description") {
        NetworkCard {
            Text(stringResource(R.string.schedule_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.schedule_limit))
        }
    }
    item("schedule-diagnostics-controls") {
        val context = LocalContext.current.applicationContext
        val state by ScheduleProbe.state.collectAsStateWithLifecycle()
        val current = state
        NetworkCard {
            Text(stringResource(current.title()))
            OutlinedButton(
                enabled = current is ScheduleProbeState.Pending,
                onClick = { ScheduleProbe.cancel(context) },
            ) {
                Text(stringResource(R.string.schedule_cancel))
            }
            OutlinedButton(
                enabled = current !is ScheduleProbeState.Pending,
                onClick = { ScheduleProbe.schedule(context) },
            ) {
                Text(stringResource(R.string.schedule_start))
            }
            if (current is ScheduleProbeState.Observed) {
                Text(stringResource(R.string.schedule_offset, current.offsetMillis))
                SaveCallbackReceipt(current.receipt, receipts, model)
            }
        }
    }
}

internal fun ScheduleProbeState.title(): Int =
    when (this) {
        ScheduleProbeState.Unknown -> R.string.schedule_unknown
        ScheduleProbeState.Unavailable -> R.string.schedule_unavailable
        ScheduleProbeState.Cancelled -> R.string.schedule_cancelled
        is ScheduleProbeState.Pending -> R.string.schedule_pending
        is ScheduleProbeState.Observed -> R.string.schedule_observed
    }
