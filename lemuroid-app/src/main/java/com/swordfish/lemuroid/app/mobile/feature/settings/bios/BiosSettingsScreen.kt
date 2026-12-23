package com.swordfish.lemuroid.app.mobile.feature.settings.bios

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.settings.search.SettingsSearchIds
import com.swordfish.lemuroid.app.mobile.feature.settings.threeds.ThreeDsSystemFilesDialog
import com.swordfish.lemuroid.app.mobile.feature.settings.threeds.formatThreeDsImportMessage
import com.swordfish.lemuroid.app.mobile.feature.settings.threeds.formatThreeDsNandSummary
import com.swordfish.lemuroid.app.utils.android.ComposableLifecycle
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsMenuLink
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsPage
import com.swordfish.lemuroid.app.utils.android.settings.settingsHighlightTarget
import com.swordfish.lemuroid.lib.bios.Bios

@Composable
fun BiosScreen(
    modifier: Modifier = Modifier,
    viewModel: BiosSettingsViewModel,
    highlightKey: String? = null,
) {
    val context = LocalContext.current
    val uiState =
        viewModel.uiState
            .collectAsState()
            .value
    var showThreeDsDialog by remember { mutableStateOf(false) }

    ComposableLifecycle { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) {
            viewModel.refreshBiosInfo()
        }
    }

    val importBiosLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenMultipleDocuments(),
        ) { uris ->
            if (uris.isNotEmpty()) {
                viewModel.importBiosUris(context, uris) { result, threeDsResults ->
                    val message = BiosSettingsViewModel.formatImportMessage(context, result, threeDsResults)
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                }
            }
        }

    val importThreeDsFilesLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenMultipleDocuments(),
        ) { uris ->
            if (uris.isNotEmpty()) {
                viewModel.importThreeDsUris(context, uris) { result ->
                    val message = formatThreeDsImportMessage(context, result)
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                }
            }
        }

    val importThreeDsFolderLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocumentTree(),
        ) { treeUri ->
            if (treeUri != null) {
                viewModel.importThreeDsFolder(context, treeUri) { result ->
                    val message = formatThreeDsImportMessage(context, result)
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
                enabled = !uiState.isImporting && !uiState.isImportingThreeDs,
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
        uiState.threeDsNandStatus?.let { nandStatus ->
            LemuroidCardSettingsGroup(
                title = { Text(text = stringResource(id = R.string.threeds_nand_bios_category)) },
            ) {
                LemuroidSettingsMenuLink(
                    modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.THREE_DS_NAND, highlightKey),
                    title = { Text(text = stringResource(id = R.string.threeds_nand_title)) },
                    subtitle = {
                        val subtitleText =
                            if (uiState.isImportingThreeDs) {
                                stringResource(id = R.string.threeds_nand_importing)
                            } else {
                                formatThreeDsNandSummary(context, nandStatus)
                            }
                        Text(text = subtitleText)
                    },
                    enabled = !uiState.isImportingThreeDs && !uiState.isImporting,
                    onClick = { showThreeDsDialog = true },
                )
            }
        }
        if (uiState.detected.isNotEmpty()) {
            DetectedEntries(uiState.detected)
        }
        if (uiState.notDetected.isNotEmpty()) {
            SupportedEntries(uiState.notDetected)
        }
    }

    val currentNandStatus = uiState.threeDsNandStatus
    if (showThreeDsDialog && currentNandStatus != null) {
        ThreeDsSystemFilesDialog(
            status = currentNandStatus,
            isBusy = uiState.isImportingThreeDs,
            onImportArchivesOrFiles = {
                runCatching {
                    importThreeDsFilesLauncher.launch(arrayOf("*/*"))
                }.onFailure {
                    Toast.makeText(
                        context,
                        R.string.settings_bios_picker_unavailable,
                        Toast.LENGTH_LONG,
                    ).show()
                }
            },
            onImportFolder = {
                runCatching {
                    importThreeDsFolderLauncher.launch(null)
                }.onFailure {
                    Toast.makeText(
                        context,
                        R.string.settings_bios_picker_unavailable,
                        Toast.LENGTH_LONG,
                    ).show()
                }
            },
            onClearSystemFiles = {
                viewModel.clearThreeDsSystemFiles(context) { cleared ->
                    val msgRes =
                        if (cleared) {
                            R.string.threeds_nand_cleared_toast
                        } else {
                            R.string.threeds_nand_clear_failed_toast
                        }
                    Toast.makeText(context, msgRes, Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { showThreeDsDialog = false },
        )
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
