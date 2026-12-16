package com.sl.uptivue.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sl.uptivue.R
import com.sl.uptivue.core.availability.CoverageGap
import com.sl.uptivue.data.TIMELINE_SEARCH_LIMIT
import com.sl.uptivue.data.TIMELINE_VISIBLE_LIMIT
import com.sl.uptivue.data.TimelineFilter
import com.sl.uptivue.data.TimelineRow
import com.sl.uptivue.data.callbackOffset
import com.sl.uptivue.data.canonicalEvidenceId
import com.sl.uptivue.data.networkOutcome

internal fun LazyListScope.timelineEntry(open: () -> Unit) {
    item("timeline-open") {
        OutlinedButton(onClick = open) { Text(stringResource(R.string.timeline_open)) }
    }
}

sealed interface TimelineState {
    data object Loading : TimelineState

    data object Unavailable : TimelineState

    data class Ready(
        val rows: List<TimelineRow>,
    ) : TimelineState
}

@Suppress("FunctionNaming")
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TimelineScreen(
    model: EvidenceViewModel,
    padding: PaddingValues,
    close: () -> Unit,
) {
    BackHandler(onBack = close)
    var filter by remember { mutableStateOf(TimelineFilter.ALL) }
    var attempt by remember { mutableStateOf(0) }
    var draft by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    val state by key(filter, search, attempt) {
        val rows = remember(model, filter, search, attempt) { model.timeline(filter, search) }
        rows.collectAsStateWithLifecycle(initialValue = TimelineState.Loading)
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item("timeline-controls") {
            NetworkCard {
                Text(stringResource(R.string.timeline_title), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.timeline_scope))
                OutlinedButton(onClick = close) { Text(stringResource(R.string.timeline_close)) }
            }
        }
        item("timeline-filter") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TimelineFilter.entries.forEach { option ->
                    FilterChip(
                        selected = filter == option,
                        onClick = { filter = option },
                        label = { Text(stringResource(option.title())) },
                    )
                }
            }
        }
        item("timeline-search") {
            TimelineSearchControls(
                draft,
                search,
                onDraftChange = { if (it.length <= TIMELINE_SEARCH_LIMIT) draft = it },
                onApply = { search = draft.trim() },
                onClear = {
                    draft = ""
                    search = ""
                },
            )
        }
        when (val current = state) {
            TimelineState.Loading -> {
                item { Text(stringResource(R.string.working)) }
            }

            TimelineState.Unavailable -> {
                item {
                    Text(stringResource(R.string.timeline_unavailable))
                    OutlinedButton(onClick = { attempt += 1 }) { Text(stringResource(R.string.retry)) }
                }
            }

            is TimelineState.Ready -> {
                val visible = current.rows.take(TIMELINE_VISIBLE_LIMIT)
                item {
                    Text(stringResource(R.string.timeline_count, visible.size))
                    if (current.rows.size > visible.size) Text(stringResource(R.string.timeline_more))
                    if (visible.isEmpty()) Text(stringResource(R.string.timeline_empty))
                }
                items(visible, key = { "timeline-${it.kind}-${it.sequence}" }) { TimelineEntry(it) }
            }
        }
    }
}

@Suppress("FunctionNaming")
@Composable
private fun TimelineSearchControls(
    draft: String,
    search: String,
    onDraftChange: (String) -> Unit,
    onApply: () -> Unit,
    onClear: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val applySearch = {
        onApply()
        focusManager.clearFocus()
    }
    NetworkCard {
        OutlinedTextField(
            value = draft,
            onValueChange = onDraftChange,
            label = { Text(stringResource(R.string.timeline_search)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { applySearch() }),
        )
        Text(stringResource(R.string.timeline_search_hint))
        OutlinedButton(enabled = draft.trim() != search, onClick = applySearch) {
            Text(stringResource(R.string.timeline_search_apply))
        }
        if (draft.isNotEmpty() || search.isNotEmpty()) {
            OutlinedButton(onClick = onClear) { Text(stringResource(R.string.timeline_search_clear)) }
        }
        if (search.isNotEmpty()) Text(stringResource(R.string.timeline_search_active, search))
    }
}

private fun TimelineFilter.title(): Int =
    when (this) {
        TimelineFilter.ALL -> R.string.timeline_all
        TimelineFilter.NETWORK -> R.string.timeline_network
        TimelineFilter.POWER -> R.string.timeline_power
        TimelineFilter.CALLBACK -> R.string.timeline_callback
        TimelineFilter.TEST -> R.string.timeline_test
    }

private fun TimelineRow.title(): Int =
    when (kind) {
        "NETWORK" -> {
            R.string.timeline_network
        }

        "POWER" -> {
            R.string.timeline_power
        }

        "TEST" -> {
            R.string.timeline_test
        }

        "CALLBACK" -> {
            when (outcome) {
                "SELECTED_NOTIFICATION_POST" -> R.string.callback_notification
                "OWN_SCHEDULED_WORK" -> R.string.callback_schedule
                else -> R.string.timeline_callback
            }
        }

        else -> {
            R.string.network_unknown
        }
    }

@Suppress("FunctionNaming")
@Composable
private fun TimelineEntry(row: TimelineRow) {
    NetworkCard {
        Text(stringResource(row.title()), style = MaterialTheme.typography.titleMedium)
        Text(formatTime(row.wallTimeMillis))
        row.canonicalEvidenceId()?.let { id ->
            SelectionContainer { Text(stringResource(R.string.timeline_evidence_id, id)) }
        }
        when (row.kind) {
            "NETWORK" -> TimelineNetworkResult(row)
            "CALLBACK" -> TimelineCallbackResult(row)
            "TEST", "POWER" -> Text(stringResource(R.string.timeline_point))
            else -> Text(stringResource(R.string.network_unknown))
        }
    }
}

@Suppress("FunctionNaming")
@Composable
private fun TimelineNetworkResult(row: TimelineRow) {
    val result = row.networkOutcome()
    Text(result?.let { resultDescription(it) } ?: stringResource(R.string.network_unknown))
    if (row.contextGap != null) {
        val label =
            runCatching { CoverageGap.valueOf(row.contextGap).label() }
                .getOrDefault(R.string.network_context_unknown)
        Text(stringResource(R.string.network_scope_gap, stringResource(label)))
    }
}

@Suppress("FunctionNaming")
@Composable
private fun TimelineCallbackResult(row: TimelineRow) {
    val label =
        when (row.outcome) {
            "SELECTED_NOTIFICATION_POST" -> R.string.notification_elapsed
            "OWN_SCHEDULED_WORK" -> R.string.schedule_offset
            else -> null
        }
    val value = row.callbackOffset()
    Text(
        if (label != null && value != null) {
            stringResource(label, value)
        } else {
            stringResource(R.string.network_unknown)
        },
    )
}
