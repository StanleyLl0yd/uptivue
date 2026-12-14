package com.sl.uptivue.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.sl.uptivue.R
import com.sl.uptivue.core.availability.ConnectionFamilies
import com.sl.uptivue.core.availability.ProbeStages
import com.sl.uptivue.core.availability.StageObservation

@Suppress("FunctionNaming")
@Composable
internal fun ObservedStages(stages: ProbeStages?) {
    Text(stringResource(R.string.network_stages_title))
    if (stages == null) {
        Text(stringResource(R.string.network_stages_unavailable))
        return
    }
    for ((label, result) in listOf(
        R.string.network_stage_dns to stages.dns,
        R.string.network_stage_connection to stages.connection,
        R.string.network_stage_tls to stages.tls,
        R.string.network_stage_http to stages.http,
    )) {
        Text(stringResource(R.string.network_stage_result, stringResource(label), stringResource(result.label())))
    }
    Text(stringResource(R.string.network_stages_limit))
    FamilyDetails(stages.connectionFamilies)
}

@Suppress("FunctionNaming")
@Composable
private fun FamilyDetails(families: ConnectionFamilies?) {
    if (families == null) {
        Text(stringResource(R.string.network_family_unavailable))
    } else {
        for ((label, result) in listOf(
            R.string.network_family_ipv4 to families.ipv4,
            R.string.network_family_ipv6 to families.ipv6,
            R.string.network_family_unclassified to families.unclassified,
        )) {
            Text(stringResource(R.string.network_stage_result, stringResource(label), stringResource(result.label())))
        }
        Text(stringResource(R.string.network_family_limit))
    }
}

private fun StageObservation.label(): Int =
    when (this) {
        StageObservation.NOT_OBSERVED -> R.string.network_stage_not_observed
        StageObservation.STARTED_ONLY -> R.string.network_stage_started
        StageObservation.COMPLETION_OBSERVED -> R.string.network_stage_completed
        StageObservation.FAILURE_OBSERVED -> R.string.network_stage_failed
        StageObservation.COMPLETION_AND_FAILURE -> R.string.network_stage_mixed
    }
