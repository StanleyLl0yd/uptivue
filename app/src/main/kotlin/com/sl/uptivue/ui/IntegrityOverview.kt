package com.sl.uptivue.ui

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sl.uptivue.R
import com.sl.uptivue.data.RetainedSourcePoint
import com.sl.uptivue.data.notification.NotificationObservation
import com.sl.uptivue.data.system.ScheduleProbe

sealed interface IntegrityHistoryState {
    data object Loading : IntegrityHistoryState

    data object Unavailable : IntegrityHistoryState

    data class Ready(
        val points: List<RetainedSourcePoint>,
    ) : IntegrityHistoryState
}

internal fun LazyListScope.integrityOverview(model: EvidenceViewModel) {
    item("integrity-overview") {
        var attempt by remember { mutableStateOf(0) }
        val history by key(attempt) {
            model.retainedSourcePoints.collectAsStateWithLifecycle(initialValue = IntegrityHistoryState.Loading)
        }
        val access by NotificationObservation.access.collectAsStateWithLifecycle()
        val schedule by ScheduleProbe.state.collectAsStateWithLifecycle()
        NetworkCard {
            Text(stringResource(R.string.integrity_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.integrity_access_heading), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(access.title()))
            Text(stringResource(schedule.title()))
            Text(stringResource(R.string.integrity_access_limit))
            Text(stringResource(R.string.integrity_limit))
            when (val current = history) {
                IntegrityHistoryState.Loading -> {
                    Text(stringResource(R.string.working))
                }

                IntegrityHistoryState.Unavailable -> {
                    Text(stringResource(R.string.integrity_unavailable))
                    OutlinedButton(onClick = { attempt += 1 }) { Text(stringResource(R.string.retry)) }
                }

                is IntegrityHistoryState.Ready -> {
                    RetainedSourcePoints(current.points)
                }
            }
        }
    }
}

private val integritySources =
    mapOf(
        "NETWORK" to R.string.integrity_network,
        "POWER" to R.string.integrity_power,
        "NOTIFICATION" to R.string.integrity_notification,
        "SCHEDULE" to R.string.integrity_schedule,
        "TEST" to R.string.integrity_test,
    )

@Suppress("FunctionNaming")
@Composable
private fun RetainedSourcePoints(points: List<RetainedSourcePoint>) {
    val bySource = points.associateBy { it.source }
    if (points.size != integritySources.size || bySource.keys != integritySources.keys) {
        Text(stringResource(R.string.integrity_unavailable))
        return
    }
    for ((source, title) in integritySources) {
        val name = stringResource(title)
        val time = bySource.getValue(source).wallTimeMillis
        val label =
            when {
                time == null -> stringResource(R.string.integrity_no_point, name)
                time <= 0L -> stringResource(R.string.integrity_unknown_time, name)
                else -> stringResource(R.string.integrity_last_point, name, formatTime(time))
            }
        Text(label)
    }
}
