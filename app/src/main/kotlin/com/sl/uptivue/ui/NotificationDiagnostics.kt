package com.sl.uptivue.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sl.uptivue.R
import com.sl.uptivue.data.notification.ListenerAccess
import com.sl.uptivue.data.notification.MAX_PACKAGE_LENGTH
import com.sl.uptivue.data.notification.NotificationCheck
import com.sl.uptivue.data.notification.NotificationObservation
import com.sl.uptivue.data.notification.validNotificationSource

internal fun LazyListScope.notificationDiagnostics(
    state: CallbackHistoryState,
    model: CallbackHistoryViewModel,
    source: String,
    updateSource: (String) -> Unit,
) {
    item("notification-diagnostics-description") {
        NetworkCard {
            Text(stringResource(R.string.notification_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.notification_limit))
        }
    }
    item("notification-diagnostics") {
        NotificationCard(state, model, source, updateSource)
    }
}

@Suppress("FunctionNaming")
@Composable
private fun NotificationCard(
    state: CallbackHistoryState,
    model: CallbackHistoryViewModel,
    source: String,
    updateSource: (String) -> Unit,
) {
    val context = LocalContext.current
    val access by NotificationObservation.access.collectAsStateWithLifecycle()
    val check by NotificationObservation.check.collectAsStateWithLifecycle()
    val current = check
    var settingsUnavailable by remember { mutableStateOf(false) }
    val valid = validNotificationSource(source)
    NetworkCard {
        Text(stringResource(access.title()))
        OutlinedButton(onClick = { settingsUnavailable = !openNotificationSettings(context) }) {
            Text(stringResource(R.string.notification_settings))
        }
        if (settingsUnavailable) Text(stringResource(R.string.notification_settings_unavailable))
        OutlinedButton(onClick = { NotificationObservation.refresh(context.applicationContext) }) {
            Text(stringResource(R.string.notification_refresh))
        }
        NotificationSourceField(source, current, valid, updateSource)
        OutlinedButton(
            enabled = valid && access == ListenerAccess.CONNECTED && current !is NotificationCheck.Waiting,
            onClick = { NotificationObservation.start(context.applicationContext, source) },
        ) {
            Text(stringResource(R.string.notification_start))
        }
        if (current is NotificationCheck.Waiting) {
            OutlinedButton(onClick = NotificationObservation::stop) {
                Text(stringResource(R.string.notification_stop))
            }
        }
        NotificationResult(current)
        if (current is NotificationCheck.Observed) SaveCallbackReceipt(current.receipt, state, model)
        if (current !is NotificationCheck.Idle && current !is NotificationCheck.Waiting) {
            OutlinedButton(onClick = NotificationObservation::clear) {
                Text(stringResource(R.string.notification_clear))
            }
        }
    }
}

private fun openNotificationSettings(context: Context): Boolean =
    try {
        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        true
    } catch (_: RuntimeException) {
        false
    }

@Suppress("FunctionNaming")
@Composable
private fun NotificationSourceField(
    source: String,
    check: NotificationCheck,
    valid: Boolean,
    update: (String) -> Unit,
) {
    OutlinedTextField(
        value = source,
        onValueChange = { update(it.take(MAX_PACKAGE_LENGTH)) },
        label = { Text(stringResource(R.string.notification_source)) },
        placeholder = { Text(stringResource(R.string.notification_source_hint)) },
        enabled = check !is NotificationCheck.Waiting,
        isError = source.isNotEmpty() && !valid,
        singleLine = true,
    )
    if (source.isNotEmpty() && !valid) Text(stringResource(R.string.notification_source_invalid))
}

private fun ListenerAccess.title(): Int =
    when (this) {
        ListenerAccess.UNKNOWN -> R.string.notification_access_unknown
        ListenerAccess.DENIED -> R.string.notification_access_denied
        ListenerAccess.GRANTED_NOT_CONNECTED -> R.string.notification_access_waiting
        ListenerAccess.CONNECTED -> R.string.notification_access_connected
    }

@Suppress("FunctionNaming")
@Composable
private fun NotificationResult(check: NotificationCheck) {
    when (check) {
        NotificationCheck.Idle -> {
            Text(stringResource(R.string.notification_idle))
        }

        NotificationCheck.Expired -> {
            Text(stringResource(R.string.notification_expired))
        }

        NotificationCheck.Interrupted -> {
            Text(stringResource(R.string.notification_interrupted))
        }

        is NotificationCheck.Waiting -> {
            Text(stringResource(R.string.notification_waiting, check.source))
        }

        is NotificationCheck.Observed -> {
            Text(stringResource(R.string.notification_observed, check.source))
            Text(stringResource(R.string.notification_elapsed, check.elapsedMillis))
        }
    }
}
