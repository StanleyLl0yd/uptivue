package com.sl.uptivue.ui

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.sl.uptivue.R
import com.sl.uptivue.data.system.ObservedFlag
import com.sl.uptivue.data.system.PowerObservation
import com.sl.uptivue.data.system.PowerSnapshot
import java.text.DateFormat
import java.util.Date

internal fun LazyListScope.powerDiagnostics(
    state: PowerUiState,
    model: PowerDiagnosticsViewModel,
) {
    item("power-diagnostics-description") {
        NetworkCard {
            Text(stringResource(R.string.power_diagnostics_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.power_diagnostics_limit))
        }
    }
    item("power-diagnostics") { PowerControls(state, model) }
    if (state.notice == PowerNotice.FAILED || state.notice == PowerNotice.BUSY) return
    if (state.snapshots.isEmpty() && !state.showHistory) return
    item("power-history-summary") { PowerHistorySummary(state) }
    val visible = if (state.showHistory) state.snapshots else state.snapshots.take(1)
    items(visible, key = { "power-snapshot-${it.sequence}" }) { snapshot ->
        NetworkCard { PowerDetails(snapshot) }
    }
}

@Suppress("FunctionNaming")
@Composable
private fun PowerControls(
    state: PowerUiState,
    model: PowerDiagnosticsViewModel,
) {
    val enabled = state.notice != PowerNotice.BUSY
    NetworkCard {
        Text(stringResource(state.notice.label()))
        OutlinedButton(enabled = enabled, onClick = model::refresh) {
            Text(stringResource(R.string.power_read))
        }
        OutlinedButton(enabled = enabled, onClick = model::loadHistory) {
            Text(stringResource(R.string.power_history_load))
        }
        PowerDelete(enabled, model::deleteHistory)
    }
}

@Suppress("FunctionNaming")
@Composable
private fun PowerDelete(
    enabled: Boolean,
    action: () -> Unit,
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedButton(enabled = enabled, onClick = { visible = true }) {
        Text(stringResource(R.string.power_history_delete))
    }
    if (visible) {
        AlertDialog(
            onDismissRequest = { visible = false },
            title = { Text(stringResource(R.string.power_history_delete)) },
            text = { Text(stringResource(R.string.power_history_delete_prompt)) },
            confirmButton = {
                TextButton(onClick = {
                    visible = false
                    action()
                }) { Text(stringResource(R.string.network_delete_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { visible = false }) { Text(stringResource(R.string.network_cancel)) }
            },
        )
    }
}

@Suppress("FunctionNaming")
@Composable
private fun PowerHistorySummary(state: PowerUiState) {
    NetworkCard {
        Text(stringResource(R.string.power_history_count, state.snapshots.size))
        if (state.snapshots.size >= 2) {
            val comparison = comparePowerSnapshots(state.snapshots[1].observation, state.snapshots[0].observation)
            if (comparison.comparable == 0) {
                Text(stringResource(R.string.power_comparison_unknown))
            } else {
                Text(stringResource(R.string.power_comparison, comparison.changed, comparison.comparable))
            }
        }
    }
}

private fun PowerNotice.label(): Int =
    when (this) {
        PowerNotice.UNOBSERVED -> R.string.power_unobserved
        PowerNotice.BUSY -> R.string.working
        PowerNotice.SAVED -> R.string.power_snapshot_saved
        PowerNotice.HISTORY -> R.string.power_history_loaded
        PowerNotice.FULL -> R.string.power_history_full
        PowerNotice.DELETED -> R.string.power_history_deleted
        PowerNotice.FAILED -> R.string.power_history_failed
    }

internal data class PowerComparison(
    val changed: Int,
    val comparable: Int,
)

internal fun comparePowerSnapshots(
    before: PowerObservation,
    after: PowerObservation,
): PowerComparison {
    val pairs =
        listOf(
            before.powerSave to after.powerSave,
            before.deviceIdle to after.deviceIdle,
            before.backgroundRestricted to after.backgroundRestricted,
            before.powerAllowlisted to after.powerAllowlisted,
        )
    val known = pairs.filter { (old, new) -> old != ObservedFlag.UNKNOWN && new != ObservedFlag.UNKNOWN }
    return PowerComparison(known.count { (old, new) -> old != new }, known.size)
}

@Suppress("FunctionNaming")
@Composable
private fun PowerDetails(snapshot: PowerSnapshot) {
    val observation = snapshot.observation
    val captured = DateFormat.getDateTimeInstance().format(Date(observation.capturedWallMillis))
    Text(
        stringResource(R.string.power_snapshot_number, snapshot.sequence),
        style = MaterialTheme.typography.titleMedium,
    )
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
