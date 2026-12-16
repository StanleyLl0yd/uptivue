package com.sl.uptivue.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sl.uptivue.core.resource.MonitoringIntensity
import com.sl.uptivue.data.EvidenceRepository
import com.sl.uptivue.data.RetainedSourcePoint
import com.sl.uptivue.data.SettingsRepository
import com.sl.uptivue.data.TestEvidenceRow
import com.sl.uptivue.data.ThemePreference
import com.sl.uptivue.data.TimelineFilter
import com.sl.uptivue.data.TimelineRepository
import com.sl.uptivue.data.TimelineRow
import com.sl.uptivue.data.UserSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val FLOW_STOP_TIMEOUT_MS = 5_000L

sealed interface HistoryState {
    data object Loading : HistoryState

    data object Unavailable : HistoryState

    data class Ready(
        val rows: List<TestEvidenceRow>,
    ) : HistoryState
}

enum class WriteState { IDLE, BUSY, RECORDED, FULL, DELETED, FAILED }

sealed interface SettingsState {
    data object Loading : SettingsState

    data object Unavailable : SettingsState

    data class Ready(
        val theme: ThemePreference,
        val intensity: MonitoringIntensity,
    ) : SettingsState
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class EvidenceViewModel
    @Inject
    constructor(
        private val repository: EvidenceRepository,
        private val settings: SettingsRepository,
        private val timelineRepository: TimelineRepository,
    ) : ViewModel() {
        private val historyAttempt = MutableStateFlow(0)
        val history: StateFlow<HistoryState> =
            historyAttempt
                .flatMapLatest {
                    repository.history
                        .map<List<TestEvidenceRow>, HistoryState> { HistoryState.Ready(it) }
                        .onStart { emit(HistoryState.Loading) }
                        .catch { emit(HistoryState.Unavailable) }
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(FLOW_STOP_TIMEOUT_MS), HistoryState.Loading)

        private val settingsAttempt = MutableStateFlow(0)
        val settingsState: StateFlow<SettingsState> =
            settingsAttempt
                .flatMapLatest {
                    settings.preferences
                        .map<UserSettings?, SettingsState> {
                            if (it == null) SettingsState.Unavailable else SettingsState.Ready(it.theme, it.intensity)
                        }.onStart { emit(SettingsState.Loading) }
                        .catch { error ->
                            Log.w("UptivueSettings", "Read failed: " + error.javaClass.simpleName)
                            emit(SettingsState.Unavailable)
                        }
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(FLOW_STOP_TIMEOUT_MS), SettingsState.Loading)

        private val _settingsSaving = MutableStateFlow(false)
        val settingsSaving = _settingsSaving.asStateFlow()
        private val _settingsWriteFailed = MutableStateFlow(false)
        val settingsWriteFailed = _settingsWriteFailed.asStateFlow()

        val retainedSourcePoints: Flow<IntegrityHistoryState> =
            timelineRepository.retainedSourcePoints
                .map<List<RetainedSourcePoint>, IntegrityHistoryState> { IntegrityHistoryState.Ready(it) }
                .onStart { emit(IntegrityHistoryState.Loading) }
                .catch { emit(IntegrityHistoryState.Unavailable) }

        fun timeline(
            filter: TimelineFilter,
            search: String = "",
        ): Flow<TimelineState> =
            timelineRepository
                .rows(filter, search)
                .map<List<TimelineRow>, TimelineState> { TimelineState.Ready(it) }
                .catch { emit(TimelineState.Unavailable) }

        fun retryHistory() {
            historyAttempt.value += 1
        }

        fun retrySettings() {
            settingsAttempt.value += 1
        }

        fun setTheme(theme: ThemePreference) = saveSettings { settings.setTheme(theme) }

        fun setIntensity(intensity: MonitoringIntensity) = saveSettings { settings.setIntensity(intensity) }

        // Fail closed at the UI boundary; cancellation still propagates.
        @Suppress("TooGenericExceptionCaught")
        private fun saveSettings(operation: suspend () -> Unit) {
            if (_settingsSaving.value || settingsState.value !is SettingsState.Ready) return
            _settingsSaving.value = true
            _settingsWriteFailed.value = false
            viewModelScope.launch {
                try {
                    operation()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w("UptivueSettings", "Write failed: " + error.javaClass.simpleName)
                    _settingsWriteFailed.value = true
                } finally {
                    _settingsSaving.value = false
                }
            }
        }

        private val _writeState = MutableStateFlow(WriteState.IDLE)
        val writeState = _writeState.asStateFlow()

        fun record() = write { if (repository.recordTest()) WriteState.RECORDED else WriteState.FULL }

        fun delete() =
            write {
                repository.deleteTests()
                WriteState.DELETED
            }

        private fun write(operation: suspend () -> WriteState) {
            if (_writeState.value == WriteState.BUSY) return
            _writeState.value = WriteState.BUSY
            viewModelScope.launch {
                try {
                    _writeState.value = operation()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    _writeState.value = WriteState.FAILED
                }
            }
        }
    }
