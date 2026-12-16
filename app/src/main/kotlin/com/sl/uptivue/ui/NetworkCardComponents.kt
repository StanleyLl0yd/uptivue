package com.sl.uptivue.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sl.uptivue.R
import com.sl.uptivue.core.availability.PathCapabilities
import com.sl.uptivue.data.network.AvailabilityObservationRow
import com.sl.uptivue.data.network.ContractHistory

@Suppress("FunctionNaming")
@Composable
internal fun ConfirmDelete(
    state: NetworkUiState,
    title: Int,
    explanation: Int,
    action: () -> Unit,
) {
    var visible by remember(state.selected) { mutableStateOf(false) }
    OutlinedButton(enabled = !state.busy(), onClick = { visible = true }) { Text(stringResource(title)) }
    if (visible) {
        AlertDialog(
            onDismissRequest = { visible = false },
            title = { Text(stringResource(title)) },
            text = { Text(stringResource(explanation)) },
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
internal fun NetworkCard(content: @Composable ColumnScope.() -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Suppress("FunctionNaming")
@Composable
internal fun NetworkStatus(state: NetworkUiState) {
    val label =
        when (state.notice) {
            NetworkNotice.IDLE -> return
            NetworkNotice.BUSY -> R.string.working
            NetworkNotice.SAVED -> R.string.network_saved
            NetworkNotice.INVALID -> R.string.network_invalid
            NetworkNotice.FULL -> R.string.network_full
            NetworkNotice.RECORDED -> R.string.network_recorded
            NetworkNotice.CANCELLED -> R.string.network_cancelled
            NetworkNotice.DELETED -> R.string.network_deleted
            NetworkNotice.FAILED -> R.string.network_failed
        }
    Text(stringResource(label))
}

@Suppress("FunctionNaming")
@Composable
internal fun ObservationDetails(row: AvailabilityObservationRow) {
    val evidence = row.evidence()
    Text(stringResource(R.string.network_evidence_number, row.sequence))
    Text(formatTime(row.completedWallMillis))
    Text(resultDescription(evidence.outcome))
    evidence.scopeGap?.let { Text(stringResource(R.string.network_scope_gap, stringResource(it.label()))) }
    Text(stringResource(R.string.network_duration, row.completedElapsedMillis - row.startedElapsedMillis))
    ObservedStages(evidence.stages)
    ObservedPath(row)
}

@Suppress("FunctionNaming")
@Composable
internal fun IgnoredObservations(history: ContractHistory?) {
    val count = history?.timeline?.ignoredObservations ?: 0
    if (count > 0) Text(stringResource(R.string.network_ignored_observations, count))
}

@Suppress("FunctionNaming")
@Composable
internal fun ObservedPath(row: AvailabilityObservationRow) {
    val context = row.pathCapabilities()
    if (context == null) {
        Text(stringResource(R.string.network_observed_context_unknown))
        return
    }
    PathCapabilityDetails(context)
    Text(stringResource(R.string.network_context_limit))
}

@Suppress("FunctionNaming")
@Composable
internal fun PathCapabilityDetails(context: PathCapabilities) {
    val names = mutableListOf<String>()
    for (transport in context.transports.sortedBy { it.ordinal }) {
        names += stringResource(transport.label())
    }
    Text(stringResource(R.string.network_observed_transports, names.joinToString(", ")))
    Text(
        stringResource(
            if (context.validatedByPlatform) {
                R.string.network_platform_validated
            } else {
                R.string.network_platform_not_validated
            },
        ),
    )
    Text(stringResource(if (context.metered) R.string.network_metered else R.string.network_unmetered))
}
