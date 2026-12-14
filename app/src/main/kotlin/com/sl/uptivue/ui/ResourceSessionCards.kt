package com.sl.uptivue.ui

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.sl.uptivue.R
import com.sl.uptivue.core.resource.MonitoringIntensity
import com.sl.uptivue.core.resource.ResourceLimit
import com.sl.uptivue.data.network.ProbeSessionProgress
import com.sl.uptivue.data.network.SessionEnd

internal fun MonitoringIntensity.intensityTitle(): Int =
    when (this) {
        MonitoringIntensity.ECO -> R.string.monitoring_eco
        MonitoringIntensity.BALANCED -> R.string.monitoring_balanced
        MonitoringIntensity.ENHANCED -> R.string.monitoring_enhanced
    }

internal fun LazyListScope.resourceSessionItems(
    state: NetworkUiState,
    mode: MonitoringIntensity?,
    progress: ProbeSessionProgress?,
    model: AvailabilityViewModel,
) {
    item("resource-session-description") {
        NetworkCard {
            Text(stringResource(R.string.resource_session_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.resource_session_consent))
            Text(stringResource(R.string.resource_session_no_coverage))
        }
    }
    item("resource-session-controls") {
        NetworkCard {
            val contract = state.contracts.firstOrNull { it.id == state.selected }
            Text(contract?.address ?: stringResource(R.string.network_create_first))
            if (mode == null) {
                Text(stringResource(R.string.resource_session_settings_unknown))
            } else {
                Text(
                    stringResource(
                        R.string.resource_session_plan,
                        stringResource(mode.intensityTitle()),
                        mode.maxChecks,
                        mode.intervalMillis / MILLIS_PER_SECOND,
                    ),
                )
            }
            if (progress != null && progress.end == null) {
                OutlinedButton(onClick = { model.cancelCheck(sessionOnly = true) }) {
                    Text(stringResource(R.string.resource_session_stop))
                }
            } else {
                OutlinedButton(
                    enabled = mode != null && contract?.address != null && !state.busy(),
                    onClick = { mode?.let(model::startSession) },
                ) {
                    Text(stringResource(R.string.resource_session_start))
                }
            }
        }
    }
    if (progress != null) {
        item("resource-session-result") {
            NetworkCard {
                SessionResult(progress)
            }
        }
    }
}

@Suppress("FunctionNaming")
@Composable
private fun SessionResult(progress: ProbeSessionProgress) {
    Text(
        stringResource(
            R.string.resource_session_progress,
            stringResource(progress.intensity.intensityTitle()),
            progress.attempted,
            progress.recorded,
        ),
    )
    Text(
        stringResource(
            when (progress.end) {
                null -> R.string.resource_session_running
                SessionEnd.LIMIT -> R.string.resource_session_limit
                SessionEnd.DEFERRED -> R.string.resource_session_deferred
                SessionEnd.FULL -> R.string.resource_session_full
                SessionEnd.UNAVAILABLE -> R.string.resource_session_unavailable
                SessionEnd.CANCELLED -> R.string.resource_session_cancelled
                SessionEnd.FAILED -> R.string.resource_session_failed
            },
        ),
    )
    progress.resourceLimit?.let { Text(stringResource(it.title())) }
}

private fun ResourceLimit.title(): Int =
    when (this) {
        ResourceLimit.LOW_BATTERY -> R.string.resource_limit_battery
        ResourceLimit.POWER_SAVE -> R.string.resource_limit_saver
        ResourceLimit.DEVICE_IDLE -> R.string.resource_limit_idle
        ResourceLimit.THERMAL -> R.string.resource_limit_thermal
        ResourceLimit.BACKGROUND_RESTRICTED -> R.string.resource_limit_background
        ResourceLimit.METERED -> R.string.resource_limit_metered
        ResourceLimit.UNKNOWN -> R.string.resource_limit_unknown
    }
