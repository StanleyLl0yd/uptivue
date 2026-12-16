package com.sl.uptivue.ui

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.sl.uptivue.R
import com.sl.uptivue.data.network.PassiveNetworkState
import com.sl.uptivue.data.network.readPassiveNetwork

internal fun LazyListScope.passiveNetworkSnapshot() {
    item("passive-network-snapshot") {
        val context = LocalContext.current.applicationContext
        var reading by remember { mutableStateOf<Pair<Long, PassiveNetworkState>?>(null) }
        NetworkCard {
            Text(stringResource(R.string.passive_network_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.passive_network_limit))
            OutlinedButton(onClick = {
                val state = readPassiveNetwork(context)
                reading = System.currentTimeMillis() to state
            }) {
                Text(stringResource(R.string.passive_network_read))
            }
            val current = reading
            if (current == null) {
                Text(stringResource(R.string.passive_network_not_read))
            } else {
                Text(stringResource(R.string.passive_network_read_at, formatTime(current.first)))
                when (val state = current.second) {
                    PassiveNetworkState.NoAccessibleDefault -> Text(stringResource(R.string.network_no_path))
                    PassiveNetworkState.Unavailable -> Text(stringResource(R.string.network_context_unknown))
                    is PassiveNetworkState.Observed -> PathCapabilityDetails(state.capabilities)
                }
            }
        }
    }
}
