package com.swordfish.lemuroid.app.mobile.feature.settings.threeds

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsMenuLink
import com.swordfish.lemuroid.lib.threeds.ThreeDsConfigManager
import com.swordfish.lemuroid.lib.threeds.ThreeDsNandManager

data class ThreeDsUiState(
    val nicknameState: ThreeDsConfigManager.NicknameState? = null,
    val nandStatus: ThreeDsNandManager.NandStatus? = null,
    val isUpdatingFiles: Boolean = false,
)

@Composable
fun ThreeDsSystemSettingsSection(
    nicknameState: ThreeDsConfigManager.NicknameState?,
    nandStatus: ThreeDsNandManager.NandStatus?,
    isUpdating: Boolean,
    @StringRes savedToastResId: Int = R.string.threeds_nickname_saved,
    showRestartHintForSystemFiles: Boolean = false,
    onSaveNickname: (String, (ThreeDsConfigManager.SaveResult) -> Unit) -> Unit,
    onImportUris: (List<Uri>, (ThreeDsNandManager.ImportResult) -> Unit) -> Unit,
    onImportFolder: (Uri, (ThreeDsNandManager.ImportResult) -> Unit) -> Unit,
    onClearSystemFiles: ((Boolean) -> Unit) -> Unit,
) {
    if (nicknameState == null && nandStatus == null) return

    val context = LocalContext.current
    var showNicknameDialog by remember { mutableStateOf(false) }
    var showNandDialog by remember { mutableStateOf(false) }

    fun handleSaveResult(result: ThreeDsConfigManager.SaveResult) {
        when (result) {
            is ThreeDsConfigManager.SaveResult.Success -> {
                showNicknameDialog = false
                Toast.makeText(
                    context,
                    context.getString(savedToastResId, result.nickname),
                    Toast.LENGTH_LONG,
                ).show()
            }
            ThreeDsConfigManager.SaveResult.InvalidNickname -> Unit
            ThreeDsConfigManager.SaveResult.CorruptConfigFile -> {
                Toast.makeText(
                    context,
                    context.getString(
                        R.string.threeds_nickname_save_failed,
                        "Invalid 3DS config file",
                    ),
                    Toast.LENGTH_LONG,
                ).show()
            }
            is ThreeDsConfigManager.SaveResult.IoError -> {
                Toast.makeText(
                    context,
                    context.getString(R.string.threeds_nickname_save_failed, result.message),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    val importFilesLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenMultipleDocuments(),
        ) { uris ->
            if (uris.isNotEmpty()) {
                onImportUris(uris) { result ->
                    Toast.makeText(
                        context,
                        formatThreeDsImportMessage(
                            context = context,
                            result = result,
                            includeRestartHint = showRestartHintForSystemFiles,
                        ),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }

    val importFolderLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocumentTree(),
        ) { treeUri ->
            if (treeUri != null) {
                onImportFolder(treeUri) { result ->
                    Toast.makeText(
                        context,
                        formatThreeDsImportMessage(
                            context = context,
                            result = result,
                            includeRestartHint = showRestartHintForSystemFiles,
                        ),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }

    Spacer(modifier = Modifier.height(6.dp))
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 14.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
    )
    Text(
        text = stringResource(R.string.threeds_system_section_title),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
    )

    nicknameState?.let { state ->
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(R.string.threeds_nickname_title)) },
            subtitle = {
                val subtitleText =
                    if (state.isCustomConfigured) {
                        stringResource(R.string.threeds_nickname_summary_custom, state.nickname)
                    } else {
                        stringResource(R.string.threeds_nickname_summary_default, state.nickname)
                    }
                Text(text = subtitleText)
            },
            enabled = !isUpdating,
            onClick = { showNicknameDialog = true },
        )
    }

    nandStatus?.let { status ->
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(R.string.threeds_nand_title)) },
            subtitle = {
                val subtitleText =
                    if (isUpdating) {
                        stringResource(R.string.threeds_nand_importing)
                    } else {
                        formatThreeDsNandSummary(context, status)
                    }
                Text(text = subtitleText)
            },
            enabled = !isUpdating,
            onClick = { showNandDialog = true },
        )
    }

    if (showNicknameDialog && nicknameState != null) {
        ThreeDsNicknameDialog(
            initialNickname = nicknameState.nickname,
            isBusy = isUpdating,
            onSave = { entered ->
                onSaveNickname(entered, ::handleSaveResult)
            },
            onDismiss = { showNicknameDialog = false },
        )
    }

    if (showNandDialog && nandStatus != null) {
        ThreeDsSystemFilesDialog(
            status = nandStatus,
            isBusy = isUpdating,
            onImportArchivesOrFiles = {
                runCatching {
                    importFilesLauncher.launch(arrayOf("*/*"))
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
                    importFolderLauncher.launch(null)
                }.onFailure {
                    Toast.makeText(
                        context,
                        R.string.settings_bios_picker_unavailable,
                        Toast.LENGTH_LONG,
                    ).show()
                }
            },
            onClearSystemFiles = {
                onClearSystemFiles { cleared ->
                    val msgRes =
                        when {
                            cleared && showRestartHintForSystemFiles -> R.string.threeds_nand_cleared_restart_toast
                            cleared -> R.string.threeds_nand_cleared_toast
                            else -> R.string.threeds_nand_clear_failed_toast
                        }
                    Toast.makeText(context, msgRes, Toast.LENGTH_LONG).show()
                }
            },
            onDismiss = { showNandDialog = false },
        )
    }
}
