package com.sl.uptivue

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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

private const val LIGHT_PRIMARY = 0xFF2856B8
private const val LIGHT_SECONDARY = 0xFF087F76
private const val LIGHT_BACKGROUND = 0xFFF4F7FB
private const val LIGHT_TEXT = 0xFF152337
private const val LIGHT_MUTED = 0xFF52647A
private const val DARK_PRIMARY = 0xFF8CACFF
private const val DARK_ON_PRIMARY = 0xFF102349
private const val DARK_SECONDARY = 0xFF5ED9BC
private const val DARK_BACKGROUND = 0xFF101722
private const val DARK_SURFACE = 0xFF1B2839
private const val DARK_TEXT = 0xFFE5EDF8
private const val DARK_MUTED = 0xFF94A3B8

private val light =
    lightColorScheme(
        primary = Color(LIGHT_PRIMARY),
        onPrimary = Color.White,
        secondary = Color(LIGHT_SECONDARY),
        background = Color(LIGHT_BACKGROUND),
        surface = Color.White,
        onSurface = Color(LIGHT_TEXT),
        onBackground = Color(LIGHT_TEXT),
        onSurfaceVariant = Color(LIGHT_MUTED),
    )

private val dark =
    darkColorScheme(
        primary = Color(DARK_PRIMARY),
        onPrimary = Color(DARK_ON_PRIMARY),
        secondary = Color(DARK_SECONDARY),
        background = Color(DARK_BACKGROUND),
        surface = Color(DARK_SURFACE),
        onSurface = Color(DARK_TEXT),
        onBackground = Color(DARK_TEXT),
        onSurfaceVariant = Color(DARK_MUTED),
    )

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
    var timelineOpen by rememberSaveable(destination, settings) { mutableStateOf(false) }
    val settingsState by model.settingsState.collectAsStateWithLifecycle()
    val settingsSaving by model.settingsSaving.collectAsStateWithLifecycle()
    val settingsWriteFailed by model.settingsWriteFailed.collectAsStateWithLifecycle()
    val theme = (settingsState as? SettingsState.Ready)?.theme ?: ThemePreference.SYSTEM
    val history by model.history.collectAsStateWithLifecycle()
    val networkState by network.state.collectAsStateWithLifecycle()
    val session by network.session.collectAsStateWithLifecycle()
    val powerState by power.state.collectAsStateWithLifecycle()
    val callbackState by callbacks.state.collectAsStateWithLifecycle()
    val write by model.writeState.collectAsStateWithLifecycle()
    val listState = key(destination, settings) { rememberLazyListState() }
    val darkTheme = theme == ThemePreference.DARK || (theme == ThemePreference.SYSTEM && isSystemInDarkTheme())
    MaterialTheme(colorScheme = if (darkTheme) dark else light) {
        Scaffold(
            topBar = {
                UptivueTopBar(settings) {
                    if (!settings) network.cancelCheck(sessionOnly = true)
                    settings = !settings
                }
            },
            bottomBar = {
                if (!settings) {
                    DestinationNavigation(destination) {
                        if (it != Destination.DIAGNOSTICS) network.cancelCheck(sessionOnly = true)
                        destination = it
                    }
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
                    if (destination == Destination.HISTORY) {
                        item("timeline-open") {
                            OutlinedButton(onClick = { timelineOpen = true }) {
                                Text(stringResource(R.string.timeline_open))
                            }
                        }
                    }
                    destinationItems(destination, history, write, model, NetworkScreen(networkState, network))
                    if (destination == Destination.DIAGNOSTICS) {
                        powerDiagnostics(powerState, power)
                        notificationDiagnostics(callbackState, callbacks)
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
