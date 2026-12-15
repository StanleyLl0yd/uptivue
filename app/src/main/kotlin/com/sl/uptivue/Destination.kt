package com.sl.uptivue

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

internal enum class Destination(
    val title: Int,
    val symbol: String,
) {
    OVERVIEW(R.string.overview, "◫"),
    CONTRACTS(R.string.contracts, "≡"),
    INCIDENTS(R.string.incidents, "◇"),
    HISTORY(R.string.history, "◷"),
    DIAGNOSTICS(R.string.diagnostics, "⊕"),
}

@Suppress("FunctionNaming")
@Composable
internal fun UptivueScaffold(
    settings: Boolean,
    destination: Destination,
    colorScheme: ColorScheme,
    toggleSettings: () -> Unit,
    select: (Destination) -> Unit,
    content: @Composable (PaddingValues) -> Unit,
) {
    MaterialTheme(colorScheme = colorScheme) {
        Scaffold(
            topBar = { UptivueTopBar(settings, toggleSettings) },
            bottomBar = { UptivueNavigation(settings, destination, select) },
            content = content,
        )
    }
}

@Suppress("FunctionNaming")
@Composable
private fun UptivueNavigation(
    settings: Boolean,
    destination: Destination,
    select: (Destination) -> Unit,
) {
    if (!settings) DestinationNavigation(destination, select)
}

@Suppress("FunctionNaming")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UptivueTopBar(
    settings: Boolean,
    toggleSettings: () -> Unit,
) {
    TopAppBar(
        title = {
            Text(stringResource(if (settings) R.string.settings else R.string.app_name))
        },
        actions = {
            TextButton(onClick = toggleSettings) {
                Text(stringResource(if (settings) R.string.back else R.string.settings))
            }
        },
    )
}

@Suppress("FunctionNaming")
@Composable
private fun DestinationNavigation(
    destination: Destination,
    select: (Destination) -> Unit,
) {
    NavigationBar {
        Destination.entries.forEach { item ->
            NavigationBarItem(
                selected = item == destination,
                onClick = { select(item) },
                icon = { Text(item.symbol) },
                label = { Text(stringResource(item.title)) },
            )
        }
    }
}
