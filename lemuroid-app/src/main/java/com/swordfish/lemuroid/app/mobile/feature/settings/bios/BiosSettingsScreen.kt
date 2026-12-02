package com.swordfish.lemuroid.app.mobile.feature.settings.bios

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsMenuLink
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsPage
import com.swordfish.lemuroid.lib.bios.Bios

@Composable
fun BiosScreen(
    modifier: Modifier = Modifier,
    viewModel: BiosSettingsViewModel,
) {
    val context = LocalContext.current
    val uiState =
        viewModel.uiState
            .collectAsState()
            .value

    val importBiosLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenMultipleDocuments(),
        ) { uris ->
            if (uris.isNotEmpty()) {
                viewModel.importBiosUris(context, uris) { imported ->
                    val message = BiosSettingsViewModel.formatImportMessage(context, imported)
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                }
            }
        }

    LemuroidSettingsPage(modifier = modifier.fillMaxSize()) {
        LemuroidCardSettingsGroup(
            title = { Text(text = stringResource(id = R.string.settings_bios_category_actions)) },
        ) {
            LemuroidSettingsMenuLink(
                title = { Text(text = stringResource(id = R.string.settings_bios_import_title)) },
                subtitle = {
                    val subtitleRes =
                        if (uiState.isImporting) {
                            R.string.settings_bios_importing
                        } else {
                            R.string.settings_bios_import_description
                        }
                    Text(text = stringResource(id = subtitleRes))
                },
                enabled = !uiState.isImporting,
                onClick = {
                    runCatching {
                        importBiosLauncher.launch(arrayOf("*/*"))
                    }.onFailure {
                        Toast.makeText(
                            context,
                            R.string.settings_bios_picker_unavailable,
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                },
            )
        }
        if (uiState.detected.isNotEmpty()) {
            DetectedEntries(uiState.detected)
        }
        if (uiState.notDetected.isNotEmpty()) {
            SupportedEntries(uiState.notDetected)
        }
    }
}

@Composable
private fun DetectedEntries(detected: List<Bios>) {
    LemuroidCardSettingsGroup(
        title = { Text(text = stringResource(id = R.string.settings_bios_category_detected)) },
    ) {
        detected.forEach {
            BiosEntry(it, true)
        }
    }
}

@Composable
private fun SupportedEntries(supported: List<Bios>) {
    LemuroidCardSettingsGroup(
        title = { Text(text = stringResource(id = R.string.settings_bios_category_not_detected)) },
    ) {
        supported.forEach {
            BiosEntry(it, false)
        }
    }
}

@Composable
fun BiosEntry(
    bios: Bios,
    detected: Boolean,
) {
    val subtitleText =
        bios.externalCRC32?.let { crc ->
            "${bios.displayName()} • CRC32: $crc"
        } ?: bios.displayName()
    LemuroidSettingsMenuLink(
        title = { Text(text = bios.description) },
        subtitle = { Text(text = subtitleText) },
        enabled = detected,
        onClick = { },
    )
}
