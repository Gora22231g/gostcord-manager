// Modified by Gorik, 2026 (gostcord fork)
// Copyright (c) 2026 Gorik
package app.revenge.manager.ui.screen.about

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import app.revenge.manager.R

/**
 * Displays the exact license texts shipped with the manager and the notices
 * for the other gostcord artifacts (loader GPL-3.0, bundle BSD-3-Clause).
 */
class LicensesScreen : Screen {

    @Composable
    @OptIn(ExperimentalMaterial3Api::class)
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current

        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.title_licenses)) },
                    navigationIcon = {
                        IconButton(onClick = { navigator.pop() }) {
                            Icon(
                                imageVector = Icons.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.action_back)
                            )
                        }
                    }
                )
            },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) { padding ->
            Column(
                modifier = Modifier
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Text(
                    text = stringResource(R.string.about_license_summary),
                    style = MaterialTheme.typography.bodyMedium,
                )

                LicenseBlock(
                    title = "Gost Manager — OSL-3.0",
                    text = context.resources.openRawResource(R.raw.gostcord_license)
                        .bufferedReader().use { it.readText() },
                )
                LicenseBlock(
                    title = "Gostcord loader — GPL-3.0",
                    text = context.resources.openRawResource(R.raw.gostcord_loader_license)
                        .bufferedReader().use { it.readText() },
                )
                LicenseBlock(
                    title = "Gostcord bundle — BSD-3-Clause",
                    text = context.resources.openRawResource(R.raw.gostcord_bundle_license)
                        .bufferedReader().use { it.readText() },
                )
                LicenseBlock(
                    title = "Third-party notices",
                    text = context.resources.openRawResource(R.raw.gostcord_third_party_notices)
                        .bufferedReader().use { it.readText() },
                )
            }
        }
    }

    @Composable
    private fun LicenseBlock(title: String, text: String) {
        Column(modifier = Modifier.fillMaxWidth().padding(top = 20.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
