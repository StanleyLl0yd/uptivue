package com.sl.uptivue.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sl.uptivue.core.resource.MonitoringIntensity
import com.sl.uptivue.data.SettingsRepository
import com.sl.uptivue.data.network.AvailabilityStore
import com.sl.uptivue.data.network.ContractHistory
import com.sl.uptivue.data.network.ForegroundProbeSession
import com.sl.uptivue.data.network.HttpsEndpoint
import com.sl.uptivue.data.network.ManualAvailabilityCheck
import com.sl.uptivue.data.network.ManualCheckResult
import com.sl.uptivue.data.network.ProbeSessionProgress
import com.sl.uptivue.data.network.SessionEnd
import com.sl.uptivue.data.network.StoredContractSummary
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import javax.inject.Inject

internal const val MAX_GRACE_SECONDS = 86_400L
internal const val MILLIS_PER_SECOND = 1000L

enum class NetworkDeleteTarget { CONTRACT, HISTORY }

enum class NetworkNotice { IDLE, BUSY, SAVED, INVALID, FULL, RECORDED, CANCELLED, DELETED, FAILED }

data class NetworkUiState(
    val contracts: List<StoredContractSummary> = emptyList(),
    val selected: UUID? = null,
    val history: ContractHistory? = null,
    val notice: NetworkNotice = NetworkNotice.IDLE,
    val checking: Boolean = false,
)

@HiltViewModel
class AvailabilityViewModel
    @Inject
    constructor(
        private val store: AvailabilityStore,
        private val checks: ManualAvailabilityCheck,
        private val sessions: ForegroundProbeSession,
        private val settings: SettingsRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(NetworkUiState())
        val state = _state.asStateFlow()
        private var task: Job? = null
        private val _session = MutableStateFlow<ProbeSessionProgress?>(null)
        val session = _session.asStateFlow()

        init {
            refresh()
        }

        fun refresh() = execute { load(_state.value.selected, NetworkNotice.IDLE) }

        fun select(id: UUID) = execute {
            _session.value = null
            load(id, NetworkNotice.IDLE)
        }

        fun create(
            address: String,
            graceSeconds: String,
        ) {
            if (task?.isActive == true) return
            val endpoint = HttpsEndpoint.parse(address)
            val seconds = graceSeconds.toLongOrNull()
            if (endpoint == null || seconds == null || seconds !in 0L..MAX_GRACE_SECONDS) {
                _state.value = _state.value.copy(notice = NetworkNotice.INVALID)
                return
            }
            execute {
                val id = store.create(endpoint, seconds * MILLIS_PER_SECOND)
                if (id != null) _session.value = null
                load(id ?: _state.value.selected, if (id == null) NetworkNotice.FULL else NetworkNotice.SAVED)
            }
        }

        fun check() {
            val id = _state.value.selected ?: return
            execute(checking = true) {
                val notice =
                    when (checks.run(id)) {
                        ManualCheckResult.RECORDED -> NetworkNotice.RECORDED
                        ManualCheckResult.FULL -> NetworkNotice.FULL
                        ManualCheckResult.CONTRACT_UNAVAILABLE -> NetworkNotice.FAILED
                    }
                load(id, notice)
            }
        }

        fun startSession(mode: MonitoringIntensity) {
            val id = _state.value.selected ?: return
            if (task?.isActive == true) return
            _session.value = ProbeSessionProgress(mode)
            execute(checking = true) {
                try {
                    val persisted = withTimeoutOrNull(2_000) { settings.preferences.first() }
                    if (persisted?.intensity != mode) {
                        finishSession(id, ProbeSessionProgress(mode, end = SessionEnd.UNAVAILABLE))
                    } else {
                        finishSession(id, sessions.run(id, mode) { _session.value = it })
                    }
                } catch (cancelled: CancellationException) {
                    _session.value = _session.value?.copy(end = SessionEnd.CANCELLED)
                    throw cancelled
                } catch (failure: Exception) {
                    _session.value = _session.value?.copy(end = SessionEnd.FAILED)
                    throw failure
                }
            }
        }

        private suspend fun finishSession(
            id: UUID,
            progress: ProbeSessionProgress,
        ) {
            _session.value = progress
            val notice =
                when (progress.end) {
                    SessionEnd.FULL -> NetworkNotice.FULL
                    SessionEnd.UNAVAILABLE, SessionEnd.FAILED -> NetworkNotice.FAILED
                    SessionEnd.CANCELLED -> NetworkNotice.CANCELLED
                    else -> if (progress.recorded > 0) NetworkNotice.RECORDED else NetworkNotice.IDLE
                }
            load(id, notice)
        }

        fun cancelSession() {
            if (_session.value?.let { it.end == null } == true) cancelCheck()
        }

        fun delete(target: NetworkDeleteTarget) {
            val id = _state.value.selected ?: return
            execute {
                _session.value = null
                val selection =
                    when (target) {
                        NetworkDeleteTarget.CONTRACT -> {
                            store.delete(id)
                            null
                        }

                        NetworkDeleteTarget.HISTORY -> {
                            store.clearHistory(id)
                            id
                        }
                    }
                load(selection, NetworkNotice.DELETED)
            }
        }

        fun cancelCheck() {
            if (_state.value.checking) task?.cancel()
        }

        fun pause() {
            cancelCheck()
            checks.stopObservation()
        }

        override fun onCleared() {
            checks.stopObservation()
            super.onCleared()
        }

        private fun execute(
            checking: Boolean = false,
            action: suspend () -> Unit,
        ) {
            if (task?.isActive == true) return
            _state.value = _state.value.copy(notice = NetworkNotice.BUSY, checking = checking)
            task =
                viewModelScope.launch {
                    try {
                        action()
                    } catch (cancelled: CancellationException) {
                        if (checking) {
                            withContext(NonCancellable) {
                                try {
                                    load(_state.value.selected, NetworkNotice.CANCELLED)
                                } catch (_: Exception) {
                                    _state.value =
                                        _state.value.copy(
                                            history = null,
                                            notice = NetworkNotice.FAILED,
                                            checking = false,
                                        )
                                }
                            }
                        }
                        throw cancelled
                    } catch (_: Exception) {
                        _state.value =
                            _state.value.copy(
                                history = null,
                                notice = NetworkNotice.FAILED,
                                checking = false,
                            )
                    }
                }
        }

        private suspend fun load(
            requested: UUID?,
            notice: NetworkNotice,
        ) {
            val contracts = store.contracts()
            val selected = requested?.takeIf { id -> contracts.any { it.id == id } } ?: contracts.firstOrNull()?.id
            val history = selected?.let { store.history(it) }
            _state.value = NetworkUiState(contracts, selected, history, notice)
        }
    }
