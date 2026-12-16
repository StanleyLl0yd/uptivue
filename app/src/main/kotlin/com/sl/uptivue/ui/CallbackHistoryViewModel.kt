package com.sl.uptivue.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sl.uptivue.data.CallbackReceipt
import com.sl.uptivue.data.CallbackReceiptRepository
import com.sl.uptivue.data.ReceiptSave
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

enum class ReceiptNotice { IDLE, BUSY, SAVED, ALREADY_SAVED, FULL, LOADED, DELETED, FAILED }

data class CallbackHistoryState(
    val rows: List<CallbackReceipt> = emptyList(),
    val notice: ReceiptNotice = ReceiptNotice.IDLE,
    val target: UUID? = null,
    val historyKnown: Boolean = false,
)

@HiltViewModel
class CallbackHistoryViewModel
    @Inject
    constructor(
        private val repository: CallbackReceiptRepository,
    ) : ViewModel() {
        private val mutableState = MutableStateFlow(CallbackHistoryState())
        val state = mutableState.asStateFlow()

        fun save(receipt: CallbackReceipt) =
            execute(receipt.evidenceId) {
                val result =
                    when (repository.save(receipt)) {
                        ReceiptSave.SAVED -> ReceiptNotice.SAVED
                        ReceiptSave.ALREADY_SAVED -> ReceiptNotice.ALREADY_SAVED
                        ReceiptSave.FULL -> ReceiptNotice.FULL
                    }
                CallbackHistoryState(repository.history(), result, receipt.evidenceId, historyKnown = true)
            }

        fun load() =
            execute {
                CallbackHistoryState(repository.history(), ReceiptNotice.LOADED, historyKnown = true)
            }

        fun delete() =
            execute {
                repository.deleteHistory()
                CallbackHistoryState(repository.history(), ReceiptNotice.DELETED, historyKnown = true)
            }

        private fun execute(
            target: UUID? = null,
            operation: suspend () -> CallbackHistoryState,
        ) {
            if (state.value.notice == ReceiptNotice.BUSY) return
            mutableState.value = CallbackHistoryState(notice = ReceiptNotice.BUSY, target = target)
            viewModelScope.launch {
                try {
                    mutableState.value = operation()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    mutableState.value = CallbackHistoryState(notice = ReceiptNotice.FAILED, target = target)
                }
            }
        }
    }
