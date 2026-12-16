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
import com.sl.uptivue.data.CallbackReceipt
import com.sl.uptivue.data.CallbackSource
import java.text.DateFormat
import java.util.Date

@Suppress("FunctionNaming")
@Composable
internal fun SaveCallbackReceipt(
    receipt: CallbackReceipt?,
    state: CallbackHistoryState,
    model: CallbackHistoryViewModel,
) {
    if (receipt == null) return
    val retained = state.historyKnown && state.rows.any { it.evidenceId == receipt.evidenceId }
    Text(stringResource(R.string.callback_save_scope))
    OutlinedButton(
        enabled = state.notice != ReceiptNotice.BUSY && !retained,
        onClick = { model.save(receipt) },
    ) {
        Text(stringResource(if (retained) R.string.callback_saved else R.string.callback_save))
    }
    if (!retained && state.target == receipt.evidenceId) {
        Text(stringResource(state.notice.title()))
    }
}

internal fun LazyListScope.callbackHistory(
    state: CallbackHistoryState,
    model: CallbackHistoryViewModel,
) {
    item("callback-history-controls") {
        NetworkCard {
            Text(stringResource(R.string.callback_history_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.callback_history_scope))
            OutlinedButton(enabled = state.notice != ReceiptNotice.BUSY, onClick = model::load) {
                Text(stringResource(R.string.callback_load))
            }
            if (state.historyKnown) {
                Text(stringResource(R.string.callback_count, state.rows.size))
                if (state.rows.isNotEmpty()) DeleteCallbackHistory(model)
            }
            if (state.notice != ReceiptNotice.IDLE) Text(stringResource(state.notice.title()))
        }
    }
    items(state.rows, key = { "callback-${it.evidenceId}" }) { receipt ->
        NetworkCard {
            Text(
                stringResource(receipt.source.title()),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(DateFormat.getDateTimeInstance().format(Date(receipt.wallTimeMillis)))
            Text(
                stringResource(
                    if (receipt.source == CallbackSource.SELECTED_NOTIFICATION_POST) {
                        R.string.notification_elapsed
                    } else {
                        R.string.schedule_offset
                    },
                    receipt.offsetMillis,
                ),
            )
        }
    }
}

@Suppress("FunctionNaming")
@Composable
private fun DeleteCallbackHistory(model: CallbackHistoryViewModel) {
    var confirm by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { confirm = true }) {
        Text(stringResource(R.string.callback_delete))
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.callback_delete)) },
            text = { Text(stringResource(R.string.callback_delete_prompt)) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    model.delete()
                }) { Text(stringResource(R.string.network_delete_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.network_cancel)) }
            },
        )
    }
}

private fun ReceiptNotice.title(): Int =
    when (this) {
        ReceiptNotice.IDLE -> R.string.callback_not_loaded
        ReceiptNotice.BUSY -> R.string.working
        ReceiptNotice.SAVED, ReceiptNotice.ALREADY_SAVED -> R.string.callback_saved
        ReceiptNotice.FULL -> R.string.callback_full
        ReceiptNotice.LOADED -> R.string.callback_loaded
        ReceiptNotice.DELETED -> R.string.callback_deleted
        ReceiptNotice.FAILED -> R.string.callback_failed
    }

private fun CallbackSource.title(): Int =
    when (this) {
        CallbackSource.SELECTED_NOTIFICATION_POST -> R.string.callback_notification
        CallbackSource.OWN_SCHEDULED_WORK -> R.string.callback_schedule
    }
