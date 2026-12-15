package com.sl.uptivue

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sl.uptivue.core.resource.MonitoringIntensity
import com.sl.uptivue.data.ThemePreference
import com.sl.uptivue.data.notification.NotificationObservation
import com.sl.uptivue.ui.AvailabilityViewModel
import com.sl.uptivue.ui.CallbackHistoryViewModel
import com.sl.uptivue.ui.EvidenceViewModel
import com.sl.uptivue.ui.HistoryState
import com.sl.uptivue.ui.NetworkUiState
import com.sl.uptivue.ui.PowerDiagnosticsViewModel
import com.sl.uptivue.ui.SettingsState
import com.sl.uptivue.ui.TimelineScreen
import com.sl.uptivue.ui.WriteState
import com.sl.uptivue.ui.callbackHistory
import com.sl.uptivue.ui.currentColorScheme
import com.sl.uptivue.ui.intensityTitle
import com.sl.uptivue.ui.networkContracts
import com.sl.uptivue.ui.networkDiagnostics
import com.sl.uptivue.ui.networkHistory
import com.sl.uptivue.ui.networkIncidents
import com.sl.uptivue.ui.networkOverview
import com.sl.uptivue.ui.notificationDiagnostics
import com.sl.uptivue.ui.powerDiagnostics
import com.sl.uptivue.ui.resourceSessionItems
import com.sl.uptivue.ui.scheduleDiagnostics
import com.sl.uptivue.ui.settingsWriteStatus
import com.sl.uptivue.ui.timelineEntry
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val model: EvidenceViewModel by viewModels()
    private val network: AvailabilityViewModel by viewModels()
    private val power: PowerDiagnosticsViewModel by viewModels()
    private val callbacks: CallbackHistoryViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { Uptivue(model, network, power, callbacks) }
    }

    override fun onResume() {
        super.onResume()
        NotificationObservation.refresh(applicationContext)
    }

    override fun onStop() {
        network.pause()
        power.clear()
        super.onStop()
    }
}

private enum class Destination(
    val title: Int,
    val symbol: String,
) {
    OVERVIEW(R.string.overview, "◫"),
    CONTRACTS(R.string.contracts, "≡"),
    INCIDENTS(R.string.incidents, "◇"),
    HISTORY(R.string.history, "◷"),
    DIAGNOSTICS(R.string.diagnostics, "⊕"),
}

private fun ThemePreference.title(): Int =
    when (this) {
        ThemePreference.SYSTEM -> R.string.system_theme
        ThemePreference.LIGHT -> R.string.light_theme
        ThemePreference.DARK -> R.string.dark_theme
    }

@Suppress("FunctionNaming")
@Composable
private fun Uptivue(
    model: EvidenceViewModel,
    network: AvailabilityViewModel,
    power: PowerDiagnosticsViewModel,
    callbacks: CallbackHistoryViewModel,
) {
    var destination by rememberSaveable { mutableStateOf(Destination.OVERVIEW) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var notificationSource by remember(destination, settings) { mutableStateOf("") }
    var timelineOpen by rememberSaveable(destination, settings) { mutableStateOf(false) }
    val settingsState by model.settingsState.collectAsStateWithLifecycle()
    val (settingsSaving, settingsWriteFailed) = settingsWriteStatus(model)
    val history by model.history.collectAsStateWithLifecycle()
    val networkState by network.state.collectAsStateWithLifecycle()
    val session by network.session.collectAsStateWithLifecycle()
    val powerState by power.state.collectAsStateWithLifecycle()
    val callbackState by callbacks.state.collectAsStateWithLifecycle()
    val write by model.writeState.collectAsStateWithLifecycle()
    val listState = key(destination, settings) { rememberLazyListState() }
    MaterialTheme(colorScheme = currentColorScheme(settingsState)) {
        Scaffold(
            topBar = {
                UptivueTopBar(settings) {
                    if (!settings) network.cancelCheck(sessionOnly = true)
                    settings = !settings
                }
            },
            bottomBar = {
                UptivueNavigation(settings, destination) {
                    if (it != Destination.DIAGNOSTICS) network.cancelCheck(sessionOnly = true)
                    destination = it
                }
            },
        ) { padding ->
            if (destination == Destination.HISTORY && !settings && timelineOpen) {
                TimelineScreen(model, padding) { timelineOpen = false }
                return@Scaffold
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (settings) {
                    settingsItems(settingsState, settingsSaving, settingsWriteFailed, model)
                } else {
                    if (destination == Destination.HISTORY) timelineEntry { timelineOpen = true }
                    destinationItems(destination, history, write, model, NetworkScreen(networkState, network))
                    if (destination == Destination.DIAGNOSTICS) {
                        powerDiagnostics(powerState, power)
                        notificationDiagnostics(callbackState, callbacks, notificationSource) {
                            notificationSource = it
                        }
                        scheduleDiagnostics(callbackState, callbacks)
                        resourceSessionItems(
                            networkState,
                            (settingsState as? SettingsState.Ready)?.intensity,
                            session,
                            network,
                        )
                    }
                    if (destination == Destination.HISTORY) callbackHistory(callbackState, callbacks)
                }
            }
        }
    }
}

@Suppress("FunctionNaming")
@Composable
private fun UptivueNavigation(
    settings: Boolean,
    destination: Destination,
    select: (Destination) -> Unit,
) {
    if (!settings) DestinationNavigation(destination, select)
}

@Suppress("FunctionNaming")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UptivueTopBar(
    settings: Boolean,
    toggleSettings: () -> Unit,
) {
    TopAppBar(
        title = {
            Text(stringResource(if (settings) R.string.settings else R.string.app_name))
        },
        actions = {
            TextButton(onClick = toggleSettings) {
                Text(stringResource(if (settings) R.string.back else R.string.settings))
            }
        },
    )
}

@Suppress("FunctionNaming")
@Composable
private fun DestinationNavigation(
    destination: Destination,
    select: (Destination) -> Unit,
) {
    NavigationBar {
        Destination.entries.forEach { item ->
            NavigationBarItem(
                selected = item == destination,
                onClick = { select(item) },
                icon = { Text(item.symbol) },
                label = { Text(stringResource(item.title)) },
            )
        }
    }
}

private fun LazyListScope.settingsItems(
    state: SettingsState,
    saving: Boolean,
    writeFailed: Boolean,
    model: EvidenceViewModel,
) {
    item { Text(stringResource(R.string.theme), style = MaterialTheme.typography.titleLarge) }
    when (state) {
        SettingsState.Loading -> {
            item { Text(stringResource(R.string.working)) }
        }

        SettingsState.Unavailable -> {
            item { Text(stringResource(R.string.settings_unavailable)) }
            item {
                OutlinedButton(onClick = model::retrySettings) {
                    Text(stringResource(R.string.retry))
                }
            }
        }

        is SettingsState.Ready -> {
            items(ThemePreference.entries) { mode ->
                FilterChip(
                    selected = state.theme == mode,
                    enabled = !saving,
                    onClick = { model.setTheme(mode) },
                    label = { Text(stringResource(mode.title())) },
                )
            }
            item { Text(stringResource(R.string.monitoring_intensity), style = MaterialTheme.typography.titleLarge) }
            item { Text(stringResource(R.string.monitoring_intensity_explanation)) }
            items(MonitoringIntensity.entries) { intensity ->
                FilterChip(
                    selected = state.intensity == intensity,
                    enabled = !saving,
                    onClick = { model.setIntensity(intensity) },
                    label = { Text(stringResource(intensity.intensityTitle())) },
                )
            }
        }
    }
    if (writeFailed) item { Text(stringResource(R.string.settings_save_failed)) }
}

private data class NetworkScreen(
    val state: NetworkUiState,
    val model: AvailabilityViewModel,
)

private fun LazyListScope.destinationItems(
    destination: Destination,
    history: HistoryState,
    write: WriteState,
    model: EvidenceViewModel,
    network: NetworkScreen,
) {
    item { Text(stringResource(destination.title), style = MaterialTheme.typography.headlineSmall) }
    when (destination) {
        Destination.OVERVIEW -> {
            networkOverview(network.state)
            item { InfoCard(R.string.local_only, R.string.foundation_description) }
        }

        Destination.CONTRACTS -> {
            networkContracts(network.state, network.model)
        }

        Destination.INCIDENTS -> {
            networkIncidents(network.state, network.model)
        }

        Destination.DIAGNOSTICS -> {
            networkDiagnostics(network.state, network.model)
            diagnosticsItems(write, model)
        }

        Destination.HISTORY -> {
            networkHistory(network.state, network.model)
            historyItems(history, write, model)
        }
    }
}

private fun LazyListScope.diagnosticsItems(
    write: WriteState,
    model: EvidenceViewModel,
) {
    item { InfoCard(R.string.storage_test, R.string.test_explanation) }
    item {
        Button(enabled = write != WriteState.BUSY, onClick = model::record) {
            Text(stringResource(R.string.record_test))
        }
    }
    item { Text(stringResource(write.title())) }
}

private fun WriteState.title(): Int =
    when (this) {
        WriteState.IDLE -> R.string.test_idle
        WriteState.BUSY -> R.string.working
        WriteState.RECORDED -> R.string.test_recorded
        WriteState.FULL -> R.string.test_full
        WriteState.DELETED -> R.string.tests_deleted
        WriteState.FAILED -> R.string.storage_unavailable
    }

private fun LazyListScope.historyItems(
    state: HistoryState,
    write: WriteState,
    model: EvidenceViewModel,
) {
    item { Text(stringResource(R.string.test_explanation)) }
    when (state) {
        HistoryState.Loading -> {
            item { Text(stringResource(R.string.working)) }
        }

        HistoryState.Unavailable -> {
            item { Text(stringResource(R.string.storage_unavailable)) }
            item {
                OutlinedButton(onClick = model::retryHistory) {
                    Text(stringResource(R.string.retry))
                }
            }
        }

        is HistoryState.Ready -> {
            if (state.rows.isEmpty()) {
                item { Text(stringResource(R.string.no_tests)) }
            } else {
                item {
                    OutlinedButton(enabled = write != WriteState.BUSY, onClick = model::delete) {
                        Text(stringResource(R.string.delete_tests))
                    }
                }
                if (write == WriteState.FAILED) item { Text(stringResource(R.string.storage_unavailable)) }
                items(state.rows, key = { it.evidenceId }) { row -> HistoryRowCard(row) }
            }
        }
    }
}
