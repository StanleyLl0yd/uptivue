package com.sl.uptivue.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sl.uptivue.data.system.PowerObservation
import com.sl.uptivue.data.system.SystemPowerReader
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

sealed interface PowerUiState {
    data object Unobserved : PowerUiState

    data object Reading : PowerUiState

    data class Observed(
        val observation: PowerObservation,
    ) : PowerUiState
}

@HiltViewModel
class PowerDiagnosticsViewModel
    @Inject
    constructor(
        private val reader: SystemPowerReader,
    ) : ViewModel() {
        private val _state = MutableStateFlow<PowerUiState>(PowerUiState.Unobserved)
        val state = _state.asStateFlow()
        private var pending: Job? = null

        fun refresh() {
            if (_state.value == PowerUiState.Reading) return
            _state.value = PowerUiState.Reading
            pending =
                viewModelScope.launch {
                    val observation = withContext(Dispatchers.IO) { reader.read() }
                    _state.value = PowerUiState.Observed(observation)
                }
        }

        fun clear() {
            pending?.cancel()
            pending = null
            _state.value = PowerUiState.Unobserved
        }
    }
