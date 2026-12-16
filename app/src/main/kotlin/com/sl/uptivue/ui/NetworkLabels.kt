package com.sl.uptivue.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.sl.uptivue.R
import com.sl.uptivue.core.availability.ContractOutcome
import com.sl.uptivue.core.availability.CoverageGap
import com.sl.uptivue.core.availability.NetworkTransport
import com.sl.uptivue.core.availability.ProbeFailure
import com.sl.uptivue.core.availability.ProbeOutcome
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal fun NetworkTransport.label(): Int =
    when (this) {
        NetworkTransport.WIFI -> R.string.network_wifi
        NetworkTransport.CELLULAR -> R.string.network_cellular
        NetworkTransport.ETHERNET -> R.string.network_ethernet
        NetworkTransport.VPN -> R.string.network_vpn
        NetworkTransport.OTHER -> R.string.network_other
    }

@Composable
internal fun resultDescription(outcome: ProbeOutcome): String =
    when (outcome) {
        is ProbeOutcome.HttpResponse -> stringResource(R.string.network_http, outcome.statusCode)
        is ProbeOutcome.Failed -> stringResource(R.string.network_failure, stringResource(outcome.failure.label()))
        is ProbeOutcome.Unobserved -> stringResource(R.string.network_unobserved, stringResource(outcome.gap.label()))
    }

internal fun ContractOutcome.label(): Int =
    when (this) {
        ContractOutcome.UNKNOWN -> R.string.network_unknown
        ContractOutcome.OBSERVED_SUCCESS -> R.string.network_success
        ContractOutcome.GRACE_PENDING -> R.string.network_pending
        ContractOutcome.CONFIRMED_VIOLATION -> R.string.network_violation
    }

private fun ProbeFailure.label(): Int =
    when (this) {
        ProbeFailure.DNS -> R.string.network_dns
        ProbeFailure.CONNECTION -> R.string.network_connection
        ProbeFailure.TLS -> R.string.network_tls
        ProbeFailure.TIMEOUT -> R.string.network_timeout
        ProbeFailure.IO -> R.string.network_io
    }

internal fun CoverageGap.label(): Int =
    when (this) {
        CoverageGap.NO_DEFAULT_NETWORK -> R.string.network_no_path
        CoverageGap.PATH_CHANGED -> R.string.network_path_changed
        CoverageGap.CANCELLED -> R.string.network_cancelled_gap
        CoverageGap.RESTRICTED -> R.string.network_restricted
        CoverageGap.UNAVAILABLE -> R.string.network_context_unknown
    }

internal fun formatTime(millis: Long): String =
    DateTimeFormatter
        .ofLocalizedDateTime(FormatStyle.MEDIUM)
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(millis))
