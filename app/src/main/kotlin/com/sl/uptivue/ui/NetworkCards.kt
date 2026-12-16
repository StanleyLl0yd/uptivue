package com.sl.uptivue.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.sl.uptivue.R
import com.sl.uptivue.core.availability.AssessmentLimitation
import com.sl.uptivue.data.network.HttpsEndpoint

private fun NetworkUiState.selectedContract() = contracts.firstOrNull { it.id == selected }

internal fun NetworkUiState.busy() = notice == NetworkNotice.BUSY || checking

fun LazyListScope.networkOverview(state: NetworkUiState) {
    item("network-overview") {
        NetworkCard {
            Text(stringResource(R.string.network_manual_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.network_manual_coverage))
            val contract = state.selectedContract()
            val latest = state.history?.timeline?.latest
            if (state.notice == NetworkNotice.FAILED) {
                Text(stringResource(R.string.network_failed))
            } else if (contract == null || latest == null) {
                Text(stringResource(R.string.coverage_unknown))
                Text(stringResource(R.string.network_no_check))
            } else {
                Text(contract.address ?: stringResource(R.string.network_endpoint_unavailable))
                Text(stringResource(R.string.network_last_result, stringResource(latest.outcome.label())))
                if (latest.limitation == AssessmentLimitation.OVERLAPPING_OBSERVATIONS) {
                    Text(stringResource(R.string.network_overlapping_observations))
                }
                Text(formatTime(latest.latest.completedWallMillis))
                state.history?.latestRecord()?.let { ObservedPath(it) }
                    ?: Text(stringResource(R.string.network_observed_context_unknown))
                Text(
                    stringResource(
                        R.string.network_unresolved,
                        state.history
                            ?.timeline
                            ?.incidents
                            ?.count { it.recovery == null } ?: 0,
                    ),
                )
                IgnoredObservations(state.history)
            }
        }
    }
}

fun LazyListScope.networkContracts(
    state: NetworkUiState,
    model: AvailabilityViewModel,
) {
    networkSelection(state, model)
    item("network-create") {
        var address by remember { mutableStateOf("") }
        var grace by remember { mutableStateOf("0") }
        LaunchedEffect(state.notice) {
            if (state.notice == NetworkNotice.SAVED) address = ""
        }
        NetworkCard {
            Text(stringResource(R.string.network_add), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.network_contract_explanation))
            OutlinedTextField(
                value = address,
                onValueChange = { if (it.length <= HttpsEndpoint.MAX_ENDPOINT_LENGTH) address = it },
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.busy(),
                label = { Text(stringResource(R.string.network_address)) },
                placeholder = { Text("https://example.test/health") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
                singleLine = true,
            )
            OutlinedTextField(
                value = grace,
                onValueChange = {
                    if (it.length <= MAX_GRACE_SECONDS.toString().length &&
                        it.all(Char::isDigit)
                    ) {
                        grace = it
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.busy(),
                label = { Text(stringResource(R.string.network_grace)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
            )
            Button(enabled = !state.busy(), onClick = { model.create(address, grace) }) {
                Text(stringResource(R.string.network_save))
            }
            NetworkStatus(state)
        }
    }
    if (state.selected != null) {
        item("network-delete-contract") {
            ConfirmDelete(state, R.string.network_delete_contract, R.string.network_delete_contract_explanation, {
                model.delete(NetworkDeleteTarget.CONTRACT)
            })
        }
    }
}

fun LazyListScope.networkDiagnostics(
    state: NetworkUiState,
    model: AvailabilityViewModel,
) {
    networkSelection(state, model)
    item("network-diagnostics") {
        NetworkCard {
            Text(stringResource(R.string.network_manual_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.network_consent))
            Text(stringResource(R.string.network_manual_coverage))
            val contract = state.selectedContract()
            if (contract == null) {
                Text(stringResource(R.string.network_create_first))
            } else {
                Text(contract.address ?: stringResource(R.string.network_endpoint_unavailable))
                if (state.checking) {
                    OutlinedButton(onClick = { model.cancelCheck() }) { Text(stringResource(R.string.network_cancel)) }
                } else {
                    Button(enabled = !state.busy() && contract.address != null, onClick = model::check) {
                        Text(stringResource(R.string.network_check))
                    }
                }
            }
            NetworkStatus(state)
            state.history?.timeline?.latest?.let { latest ->
                Text(stringResource(R.string.network_last_result, stringResource(latest.outcome.label())))
                if (latest.limitation == AssessmentLimitation.OVERLAPPING_OBSERVATIONS) {
                    Text(stringResource(R.string.network_overlapping_observations))
                }
                Text(formatTime(latest.latest.completedWallMillis))
                Text(resultDescription(latest.latest.outcome))
                ObservedStages(latest.latest.stages)
                latest.latest.scopeGap?.let {
                    Text(stringResource(R.string.network_scope_gap, stringResource(it.label())))
                }
                state.history?.latestRecord()?.let { ObservedPath(it) }
                    ?: Text(stringResource(R.string.network_observed_context_unknown))
                IgnoredObservations(state.history)
            }
        }
    }
    passiveNetworkSnapshot()
}

fun LazyListScope.networkHistory(
    state: NetworkUiState,
    model: AvailabilityViewModel,
) {
    networkSelection(state, model)
    val records = state.history?.records.orEmpty()
    item("network-history-header") {
        Text(stringResource(R.string.network_history), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.network_manual_coverage))
        NetworkStatus(state)
        IgnoredObservations(state.history)
        if (records.isEmpty() && state.notice != NetworkNotice.FAILED && !state.busy()) {
            Text(stringResource(R.string.network_no_check))
        }
    }
    if (records.isNotEmpty()) {
        item("network-clear-history") {
            ConfirmDelete(state, R.string.network_clear_history, R.string.network_clear_history_explanation, {
                model.delete(NetworkDeleteTarget.HISTORY)
            })
        }
    }
    items(records.asReversed(), key = { "network-${it.evidenceId}" }) { record ->
        NetworkCard { ObservationDetails(record) }
    }
}

fun LazyListScope.networkIncidents(
    state: NetworkUiState,
    model: AvailabilityViewModel,
) {
    networkSelection(state, model)
    val history = state.history
    val incidents = history?.timeline?.incidents.orEmpty()
    item("network-incident-heading") {
        NetworkStatus(state)
        Text(stringResource(R.string.network_incident_explanation))
        if (incidents.isEmpty() && state.notice != NetworkNotice.FAILED && !state.busy()) {
            Text(stringResource(R.string.network_no_incident))
        }
    }
    if (history != null) {
        val byId = history.records.associateBy { it.evidenceId }
        items(incidents.asReversed(), key = { "incident-${it.confirmation.latest.id}" }) { incident ->
            NetworkCard {
                Text(
                    stringResource(
                        if (incident.recovery == null) {
                            R.string.network_incident_open
                        } else {
                            R.string.network_incident_recovered
                        },
                    ),
                    style = MaterialTheme.typography.titleMedium,
                )
                val first = byId[incident.firstFailureId.toString()]
                val confirmation =
                    byId[
                        incident.confirmation.latest.id
                            .toString(),
                    ]
                if (first != null) {
                    Text(stringResource(R.string.network_first_failure))
                    ObservationDetails(first)
                }
                if (confirmation != null && confirmation.evidenceId != first?.evidenceId) {
                    Text(stringResource(R.string.network_confirmation))
                    ObservationDetails(confirmation)
                }
                incident.recovery?.let { recovery ->
                    byId[recovery.id.toString()]?.let {
                        Text(stringResource(R.string.network_recovery))
                        ObservationDetails(it)
                    }
                }
                Text(
                    stringResource(
                        if (incident.recovery == null) {
                            R.string.network_retest_advice
                        } else {
                            R.string.network_recovery_limit
                        },
                    ),
                )
            }
        }
    }
}

private fun LazyListScope.networkSelection(
    state: NetworkUiState,
    model: AvailabilityViewModel,
) {
    item("network-selection") {
        var expanded by remember { mutableStateOf(false) }
        val selected = state.selectedContract()
        NetworkCard {
            Text(stringResource(R.string.network_selected), style = MaterialTheme.typography.titleMedium)
            Text(
                selected?.address
                    ?: stringResource(
                        if (selected == null) R.string.network_create_first else R.string.network_endpoint_unavailable,
                    ),
            )
            selected?.let { Text(stringResource(R.string.network_grace_value, it.graceMillis / MILLIS_PER_SECOND)) }
            if (state.contracts.size > 1) {
                Box {
                    OutlinedButton(enabled = !state.busy(), onClick = { expanded = true }) {
                        Text(stringResource(R.string.network_choose))
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        state.contracts.forEach { contract ->
                            DropdownMenuItem(
                                text = { Text(contract.address ?: contract.id.toString()) },
                                onClick = {
                                    expanded = false
                                    model.select(contract.id)
                                },
                            )
                        }
                    }
                }
            }
            if (state.notice == NetworkNotice.FAILED) {
                OutlinedButton(onClick = { model.select() }) { Text(stringResource(R.string.retry)) }
            }
        }
    }
}
