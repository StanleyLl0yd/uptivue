package com.sl.uptivue.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sl.uptivue.data.system.PowerSnapshot
import com.sl.uptivue.data.system.PowerSnapshotRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class PowerNotice { UNOBSERVED, BUSY, SAVED, HISTORY, FULL, DELETED, FAILED }

data class PowerUiState(
    val notice: PowerNotice = PowerNotice.UNOBSERVED,
    val snapshots: List<PowerSnapshot> = emptyList(),
    val showHistory: Boolean = false,
)

@HiltViewModel
class PowerDiagnosticsViewModel
    @Inject
    constructor(
        private val repository: PowerSnapshotRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(PowerUiState())
        val state = _state.asStateFlow()
        private var pending: Job? = null

        fun refresh() =
            execute {
                val saved = repository.capture()
                PowerUiState(
                    if (saved) PowerNotice.SAVED else PowerNotice.FULL,
                    repository.history(),
                    _state.value.showHistory,
                )
            }

        fun loadHistory() =
            execute {
                PowerUiState(PowerNotice.HISTORY, repository.history(), showHistory = true)
            }

        fun deleteHistory() =
            execute {
                repository.deleteHistory()
                PowerUiState(PowerNotice.DELETED, showHistory = true)
            }

        fun clear() {
            pending?.cancel()
            pending = null
            _state.value = PowerUiState()
        }

        private fun execute(operation: suspend () -> PowerUiState) {
            if (pending?.isActive == true) return
            _state.value = _state.value.copy(notice = PowerNotice.BUSY)
            pending =
                viewModelScope.launch {
                    try {
                        _state.value = operation()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        _state.value = PowerUiState(PowerNotice.FAILED)
                    }
                }
        }
    }
