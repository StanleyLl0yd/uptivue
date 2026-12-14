package com.sl.uptivue.ui

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sl.uptivue.R
import com.sl.uptivue.data.system.ObservedFlag
import com.sl.uptivue.data.system.PowerObservation
import java.text.DateFormat
import java.util.Date

internal fun LazyListScope.powerDiagnostics(model: PowerDiagnosticsViewModel) {
    item("power-diagnostics") {
        val state by model.state.collectAsStateWithLifecycle()
        NetworkCard {
            Text(stringResource(R.string.power_diagnostics_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.power_diagnostics_limit))
            OutlinedButton(enabled = state != PowerUiState.Reading, onClick = model::refresh) {
                Text(stringResource(R.string.power_read))
            }
            when (val current = state) {
                PowerUiState.Unobserved -> Text(stringResource(R.string.power_unobserved))
                PowerUiState.Reading -> Text(stringResource(R.string.working))
                is PowerUiState.Observed -> PowerDetails(current.observation)
            }
        }
    }
}

@Suppress("FunctionNaming")
@Composable
private fun PowerDetails(observation: PowerObservation) {
    val captured = DateFormat.getDateTimeInstance().format(Date(observation.capturedWallMillis))
    Text(stringResource(R.string.power_read_time, captured))
    for ((label, flag) in listOf(
        R.string.power_saver to observation.powerSave,
        R.string.power_idle to observation.deviceIdle,
        R.string.power_background_restriction to observation.backgroundRestricted,
        R.string.power_allowlist to observation.powerAllowlisted,
    )) {
        val status =
            when (flag) {
                ObservedFlag.YES -> R.string.power_yes
                ObservedFlag.NO -> R.string.power_no
                ObservedFlag.UNKNOWN -> R.string.power_unknown
            }
        Text(stringResource(R.string.power_flag_value, stringResource(label), stringResource(status)))
    }
}
