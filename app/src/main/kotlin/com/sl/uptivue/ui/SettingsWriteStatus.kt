package com.sl.uptivue.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
internal fun settingsWriteStatus(model: EvidenceViewModel): Pair<Boolean, Boolean> {
    val saving by model.settingsSaving.collectAsStateWithLifecycle()
    val failed by model.settingsWriteFailed.collectAsStateWithLifecycle()
    return saving to failed
}
