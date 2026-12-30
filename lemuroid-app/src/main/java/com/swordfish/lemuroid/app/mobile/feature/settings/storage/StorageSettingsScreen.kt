package com.swordfish.lemuroid.app.mobile.feature.settings.storage

import android.net.Uri
import android.provider.DocumentsContract
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavController
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.main.MainRoute
import com.swordfish.lemuroid.app.mobile.feature.main.navigateToRoute
import com.swordfish.lemuroid.app.mobile.feature.settings.general.SettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.search.SettingsSearchIds
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidDialog
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LocalAmoledBlack
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.amoledOverlayBorder
import com.swordfish.lemuroid.app.shared.library.LibraryIndexScheduler
import com.swordfish.lemuroid.app.utils.android.ComposableLifecycle
import com.swordfish.lemuroid.app.utils.android.rememberAllFilesAccessLauncher
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsMenuLink
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsPage
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSwitch
import com.swordfish.lemuroid.app.utils.android.settings.booleanPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.settingsHighlightTarget
import com.swordfish.lemuroid.lib.storage.DataFolderMigrationManager
import com.swordfish.lemuroid.lib.storage.DirectoriesManager

@Composable
fun StorageSettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel,
    navController: NavController,
    highlightKey: String? = null,
) {
    val state = viewModel.uiState.collectAsState(SettingsViewModel.State()).value
    val scanInProgress = viewModel.directoryScanInProgress.collectAsState(false).value
    val indexingInProgress = viewModel.indexingInProgress.collectAsState(false).value
    val anyOperationInProgress = viewModel.anyBackgroundOperationInProgress.collectAsState(false).value
    val isUpdatingPlayHistory by viewModel.isUpdatingPlayHistory.collectAsState()
    val dataFolderState by viewModel.dataFolderUiState.collectAsState()
    val context = LocalContext.current

    val dataFolderPickerLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocumentTree(),
        ) { pickedUri ->
            if (pickedUri != null) {
                viewModel.onChangeDataFolderPicked(pickedUri)
            }
        }

    LaunchedEffect(dataFolderState.successMessage) {
        val message = dataFolderState.successMessage
        if (!message.isNullOrBlank()) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            viewModel.consumeSuccessMessage()
        }
    }

    ComposableLifecycle { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) {
            viewModel.updatePermissions()
        }
    }

    val requestAllFilesAccess =
        rememberAllFilesAccessLauncher {
            viewModel.updatePermissions()
        }

    LemuroidSettingsPage(modifier = modifier) {
        RomsSettings(
            state = state,
            onAddFolder = { viewModel.changeLocalStorageFolder() },
            onRemoveFolder = { viewModel.removeFolder(it) },
            onAllFilesAccessClick = requestAllFilesAccess,
            indexingInProgress = indexingInProgress,
            scanInProgress = scanInProgress,
            highlightKey = highlightKey,
        )

        DataFolderSettings(
            state = state,
            isBusy = anyOperationInProgress || dataFolderState.isInspecting || dataFolderState.isMigrating,
            onChangeFolderClick = {
                if (!state.hasAllFilesAccess) {
                    viewModel.requestAllFilesDialog()
                } else {
                    runCatching { dataFolderPickerLauncher.launch(null) }
                        .onFailure { viewModel.onDataFolderPickerUnavailable() }
                }
            },
            onResetFolderClick = { viewModel.requestResetDataFolderToDefault() },
            onResolveWarningClick = requestAllFilesAccess,
            highlightKey = highlightKey,
        )

        PlayHistorySettings(
            operationsInProgress = anyOperationInProgress,
            isUpdatingPlayHistory = isUpdatingPlayHistory,
            onResetTotalPlayTime = { viewModel.resetTotalPlayTime() },
            onClearRecentPlayHistory = { viewModel.clearRecentPlayHistory() },
            highlightKey = highlightKey,
        )

        LemuroidCardSettingsGroup(
            title = { Text(text = stringResource(id = R.string.settings_group_cloud_backups)) },
        ) {
            if (state.isSaveSyncSupported) {
                LemuroidSettingsMenuLink(
                    modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.SAVE_SYNC, highlightKey),
                    icon = { Icon(imageVector = Icons.Outlined.CloudSync, contentDescription = null) },
                    title = { Text(text = stringResource(id = R.string.settings_title_save_sync)) },
                    subtitle = { Text(text = stringResource(id = R.string.settings_description_save_sync)) },
                    onClick = { navController.navigateToRoute(MainRoute.SETTINGS_SAVE_SYNC) },
                )
            }
            LemuroidSettingsMenuLink(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.BACKUP_RESTORE, highlightKey),
                icon = { Icon(imageVector = Icons.Outlined.Backup, contentDescription = null) },
                title = { Text(text = stringResource(id = R.string.settings_title_backup_restore)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_backup_restore)) },
                onClick = { navController.navigateToRoute(MainRoute.SETTINGS_BACKUP_RESTORE) },
            )
        }
    }

    DataFolderDialogs(
        uiState = dataFolderState,
        onGrantAllFilesAccess = {
            viewModel.dismissAllFilesDialog()
            requestAllFilesAccess()
        },
        onDismissAllFilesDialog = { viewModel.dismissAllFilesDialog() },
        onConfirmMove = { resolution -> viewModel.confirmPendingMigration(resolution) },
        onConfirmUnreachableSwitch = { viewModel.confirmUnreachableSwitch() },
        onCancelMove = { viewModel.cancelPendingMigration() },
        onCancelRunningMigration = { viewModel.cancelRunningMigration() },
        onDismissError = { viewModel.dismissError() },
    )
}

private fun formatFolderUri(folderUri: String): String {
    return runCatching {
        val uri = Uri.parse(folderUri)
        if (uri.scheme == "file") {
            uri.path ?: folderUri
        } else {
            val docId = DocumentsContract.getTreeDocumentId(uri)
            val colonIdx = docId.indexOf(':')
            if (colonIdx >= 0) {
                val vol = docId.substring(0, colonIdx)
                val rel = docId.substring(colonIdx + 1)
                if (vol.equals("primary", ignoreCase = true)) {
                    rel.ifEmpty { vol }
                } else if (rel.isEmpty()) {
                    vol
                } else {
                    "$vol/$rel"
                }
            } else {
                docId
            }
        }
    }.getOrDefault(folderUri)
}

@Composable
private fun RomsSettings(
    state: SettingsViewModel.State,
    onAddFolder: () -> Unit,
    onRemoveFolder: (String) -> Unit,
    onAllFilesAccessClick: () -> Unit,
    indexingInProgress: Boolean,
    scanInProgress: Boolean,
    highlightKey: String?,
) {
    val context = LocalContext.current
    val folders = state.currentDirectories.toList()
    var folderToRemove by remember { mutableStateOf<Pair<String, String>?>(null) }
    var isExpanded by rememberSaveable { mutableStateOf(false) }

    LemuroidCardSettingsGroup(title = { Text(text = stringResource(id = R.string.roms)) }) {
        if (folders.isEmpty()) {
            LemuroidSettingsMenuLink(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.ROM_FOLDERS, highlightKey),
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.Folder,
                        contentDescription = null,
                    )
                },
                title = { Text(text = stringResource(id = R.string.directory)) },
                subtitle = { Text(text = stringResource(id = R.string.none)) },
                onClick = onAddFolder,
                enabled = !indexingInProgress,
            )
        } else {
            val folderSummary = remember(folders) {
                if (folders.size == 1) {
                    formatFolderUri(folders.first())
                } else {
                    folders.joinToString(", ") { formatFolderUri(it).substringAfterLast('/') }
                }
            }

            LemuroidSettingsMenuLink(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.ROM_FOLDERS, highlightKey),
                icon = {
                    Icon(
                        imageVector = if (isExpanded) Icons.Outlined.FolderOpen else Icons.Outlined.Folder,
                        contentDescription = null,
                    )
                },
                title = { Text(text = stringResource(id = R.string.rom_folders_count, folders.size)) },
                subtitle = { Text(text = folderSummary) },
                action = {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = stringResource(if (isExpanded) R.string.action_collapse else R.string.action_expand),
                    )
                },
                onClick = { isExpanded = !isExpanded },
                enabled = !indexingInProgress,
            )

            AnimatedVisibility(visible = isExpanded) {
                Column {
                    folders.forEach { folderUri ->
                        val formattedPath = remember(folderUri) { formatFolderUri(folderUri) }
                        val folderName = remember(folderUri, formattedPath) {
                            runCatching {
                                DocumentFile.fromTreeUri(context, Uri.parse(folderUri))?.name
                            }.getOrNull()?.takeIf { it.isNotBlank() } ?: formattedPath.substringAfterLast('/')
                        }

                        LemuroidSettingsMenuLink(
                            modifier = Modifier.padding(start = 12.dp),
                            icon = {
                                Icon(
                                    imageVector = Icons.Outlined.Folder,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            title = { Text(text = folderName) },
                            subtitle = { Text(text = formattedPath) },
                            action = {
                                IconButton(
                                    onClick = { folderToRemove = folderUri to folderName },
                                    enabled = !indexingInProgress,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = stringResource(id = R.string.remove_rom_folder_confirm),
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            },
                            onClick = {},
                            enabled = !indexingInProgress,
                        )
                    }

                    LemuroidSettingsMenuLink(
                        modifier = Modifier.padding(start = 12.dp),
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        title = { Text(text = stringResource(id = R.string.add_rom_folder)) },
                        onClick = onAddFolder,
                        enabled = !indexingInProgress,
                    )
                }
            }
        }

        LemuroidSettingsMenuLink(
            modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.ALL_FILES_ACCESS, highlightKey),
            icon = {
                if (state.hasAllFilesAccess) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.FolderOpen,
                        contentDescription = null,
                    )
                }
            },
            title = { Text(text = stringResource(id = R.string.settings_title_all_files_access)) },
            subtitle = {
                Text(
                    text =
                        stringResource(
                            id =
                                if (state.hasAllFilesAccess) {
                                    R.string.settings_description_all_files_access_granted
                                } else {
                                    R.string.home_all_files_message
                                },
                        ),
                )
            },
            onClick = onAllFilesAccessClick,
            enabled = !indexingInProgress,
        )

        if (scanInProgress) {
            LemuroidSettingsMenuLink(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.RESCAN_LIBRARY, highlightKey),
                icon = {
                    Icon(
                        imageVector = Icons.Default.Stop,
                        contentDescription = null,
                    )
                },
                title = { Text(text = stringResource(id = R.string.stop)) },
                onClick = { LibraryIndexScheduler.cancelLibrarySync(context) },
            )
        } else {
            LemuroidSettingsMenuLink(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.RESCAN_LIBRARY, highlightKey),
                icon = {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                    )
                },
                title = { Text(text = stringResource(id = R.string.rescan)) },
                onClick = { LibraryIndexScheduler.scheduleLibrarySync(context) },
                enabled = !indexingInProgress,
            )
        }
    }

    folderToRemove?.let { (uri, name) ->
        LemuroidAlertDialog(
            onDismissRequest = { folderToRemove = null },
            title = { Text(text = stringResource(id = R.string.remove_rom_folder_title)) },
            text = {
                Text(text = stringResource(id = R.string.remove_rom_folder_message, name))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRemoveFolder(uri)
                        folderToRemove = null
                    },
                ) {
                    Text(
                        text = stringResource(id = R.string.remove_rom_folder_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { folderToRemove = null }) {
                    Text(text = stringResource(id = R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun DataFolderSettings(
    state: SettingsViewModel.State,
    isBusy: Boolean,
    onChangeFolderClick: () -> Unit,
    onResetFolderClick: () -> Unit,
    onResolveWarningClick: () -> Unit,
    highlightKey: String?,
) {
    val activePath = state.customDataFolderPath
    val isWarningStatus =
        state.dataRootStatus == DirectoriesManager.DataRootStatus.CUSTOM_MISSING_ALL_FILES_ACCESS ||
            state.dataRootStatus == DirectoriesManager.DataRootStatus.CUSTOM_UNAVAILABLE

    val statusText =
        when (state.dataRootStatus) {
            DirectoriesManager.DataRootStatus.DEFAULT ->
                "${stringResource(R.string.settings_data_folder_default)}\n${stringResource(R.string.settings_data_folder_description)}"
            DirectoriesManager.DataRootStatus.CUSTOM_ACCESSIBLE ->
                activePath ?: stringResource(R.string.settings_data_folder_default)
            DirectoriesManager.DataRootStatus.CUSTOM_MISSING_ALL_FILES_ACCESS ->
                stringResource(R.string.settings_data_folder_status_missing_permission, activePath.orEmpty())
            DirectoriesManager.DataRootStatus.CUSTOM_UNAVAILABLE ->
                stringResource(R.string.settings_data_folder_status_unavailable, activePath.orEmpty())
        }

    LemuroidCardSettingsGroup(title = { Text(text = stringResource(id = R.string.settings_category_data_folder)) }) {
        LemuroidSettingsMenuLink(
            modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.DATA_FOLDER, highlightKey),
            icon = {
                Icon(
                    imageVector = if (isWarningStatus) Icons.Outlined.Warning else Icons.Outlined.Storage,
                    contentDescription = null,
                    tint = if (isWarningStatus) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            title = { Text(text = stringResource(id = R.string.settings_title_data_folder)) },
            subtitle = { Text(text = statusText) },
            onClick = {
                if (state.dataRootStatus == DirectoriesManager.DataRootStatus.CUSTOM_MISSING_ALL_FILES_ACCESS) {
                    onResolveWarningClick()
                }
            },
        )
        LemuroidSettingsMenuLink(
            modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.CHANGE_DATA_FOLDER, highlightKey),
            icon = {
                Icon(
                    imageVector = Icons.Outlined.FolderOpen,
                    contentDescription = null,
                )
            },
            title = { Text(text = stringResource(id = R.string.settings_data_folder_change)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_data_folder_change_subtitle)) },
            enabled = !isBusy,
            onClick = onChangeFolderClick,
        )
        if (activePath != null) {
            LemuroidSettingsMenuLink(
                icon = {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                    )
                },
                title = { Text(text = stringResource(id = R.string.settings_data_folder_reset)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_data_folder_reset_subtitle)) },
                enabled = !isBusy,
                onClick = onResetFolderClick,
            )
        }
    }
}

@Composable
private fun PlayHistorySettings(
    operationsInProgress: Boolean,
    isUpdatingPlayHistory: Boolean,
    onResetTotalPlayTime: () -> Unit,
    onClearRecentPlayHistory: () -> Unit,
    highlightKey: String?,
) {
    var showResetPlayTimeDialog by rememberSaveable { mutableStateOf(false) }
    var showClearHistoryDialog by rememberSaveable { mutableStateOf(false) }

    val canModifyPlayHistory = !operationsInProgress && !isUpdatingPlayHistory

    LemuroidCardSettingsGroup(
        title = { Text(text = stringResource(id = R.string.settings_group_play_history)) },
    ) {
        LemuroidSettingsSwitch(
            modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.RECORD_PLAY_ACTIVITY, highlightKey),
            state = booleanPreferenceState(R.string.pref_key_record_play_activity, true),
            icon = {
                Icon(
                    imageVector = Icons.Outlined.Timer,
                    contentDescription = null,
                )
            },
            title = { Text(text = stringResource(id = R.string.settings_title_record_play_activity)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_record_play_activity)) },
        )
        LemuroidSettingsMenuLink(
            modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.RESET_TOTAL_PLAYTIME, highlightKey),
            enabled = canModifyPlayHistory,
            icon = {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                )
            },
            title = { Text(text = stringResource(id = R.string.settings_title_reset_total_playtime)) },
            subtitle = {
                Text(
                    text =
                        stringResource(
                            id =
                                if (operationsInProgress) {
                                    R.string.settings_play_history_busy_background
                                } else {
                                    R.string.settings_description_reset_total_playtime
                                },
                        ),
                )
            },
            onClick = { showResetPlayTimeDialog = true },
        )
        LemuroidSettingsMenuLink(
            modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.CLEAR_RECENT_HISTORY, highlightKey),
            enabled = canModifyPlayHistory,
            icon = {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = null,
                )
            },
            title = { Text(text = stringResource(id = R.string.settings_title_clear_recent_history)) },
            subtitle = {
                Text(
                    text =
                        stringResource(
                            id =
                                if (operationsInProgress) {
                                    R.string.settings_play_history_busy_background
                                } else {
                                    R.string.settings_description_clear_recent_history
                                },
                        ),
                )
            },
            onClick = { showClearHistoryDialog = true },
        )
    }

    if (showResetPlayTimeDialog) {
        LemuroidAlertDialog(
            onDismissRequest = { showResetPlayTimeDialog = false },
            title = { Text(text = stringResource(R.string.settings_reset_total_playtime_confirm_title)) },
            text = { Text(text = stringResource(R.string.settings_reset_total_playtime_confirm_message)) },
            confirmButton = {
                TextButton(
                    enabled = canModifyPlayHistory,
                    onClick = {
                        showResetPlayTimeDialog = false
                        onResetTotalPlayTime()
                    },
                ) {
                    Text(
                        text = stringResource(R.string.settings_reset_total_playtime_action),
                        color = if (canModifyPlayHistory) MaterialTheme.colorScheme.error else Color.Unspecified,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetPlayTimeDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showClearHistoryDialog) {
        LemuroidAlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            title = { Text(text = stringResource(R.string.settings_clear_recent_history_confirm_title)) },
            text = { Text(text = stringResource(R.string.settings_clear_recent_history_confirm_message)) },
            confirmButton = {
                TextButton(
                    enabled = canModifyPlayHistory,
                    onClick = {
                        showClearHistoryDialog = false
                        onClearRecentPlayHistory()
                    },
                ) {
                    Text(
                        text = stringResource(R.string.settings_clear_recent_history_action),
                        color = if (canModifyPlayHistory) MaterialTheme.colorScheme.error else Color.Unspecified,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun DataFolderDialogs(
    uiState: SettingsViewModel.DataFolderUiState,
    onGrantAllFilesAccess: () -> Unit,
    onDismissAllFilesDialog: () -> Unit,
    onConfirmMove: (DataFolderMigrationManager.ConflictResolution) -> Unit,
    onConfirmUnreachableSwitch: () -> Unit,
    onCancelMove: () -> Unit,
    onCancelRunningMigration: () -> Unit,
    onDismissError: () -> Unit,
) {
    val context = LocalContext.current

    if (uiState.showAllFilesRequiredDialog) {
        LemuroidAlertDialog(
            onDismissRequest = onDismissAllFilesDialog,
            title = { Text(stringResource(R.string.data_folder_all_files_required_title)) },
            text = { Text(stringResource(R.string.data_folder_all_files_required_message)) },
            confirmButton = {
                TextButton(onClick = onGrantAllFilesAccess) {
                    Text(stringResource(R.string.data_folder_grant_permission))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissAllFilesDialog) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    uiState.pendingUnreachableSwitch?.let { unreachable ->
        val targetDisplay =
            unreachable.targetCustomPath ?: stringResource(R.string.settings_data_folder_default)
        LemuroidAlertDialog(
            onDismissRequest = onCancelMove,
            title = { Text(stringResource(R.string.data_folder_unreachable_source_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.data_folder_unreachable_source_message,
                        unreachable.unavailablePath,
                        targetDisplay,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = onConfirmUnreachableSwitch) {
                    Text(
                        text = stringResource(R.string.data_folder_action_switch_anyway),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = onCancelMove) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    uiState.pendingPlan?.let { plan ->
        val isResetToDefault = plan.targetCustomPath == null
        val targetDisplay =
            plan.targetCustomPath ?: stringResource(R.string.settings_data_folder_default)
        val sizeStr = Formatter.formatShortFileSize(context, plan.sourceTotalBytes)
        val freeStr = Formatter.formatShortFileSize(context, plan.destinationAvailableBytes)
        val baseMessage =
            stringResource(
                R.string.data_folder_confirm_message,
                targetDisplay,
                plan.sourceFileCount,
                sizeStr,
                freeStr,
            )

        LemuroidAlertDialog(
            onDismissRequest = onCancelMove,
            title = {
                Text(
                    stringResource(
                        if (isResetToDefault) {
                            R.string.data_folder_confirm_reset_title
                        } else {
                            R.string.data_folder_confirm_title
                        },
                    ),
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = baseMessage,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (plan.usedAutoSubfolder) {
                        Text(
                            text = stringResource(R.string.data_folder_auto_subfolder_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (plan.conflictingFileCount > 0) {
                        Text(
                            text =
                                stringResource(
                                    R.string.data_folder_conflict_notice,
                                    plan.destinationExistingFileCount,
                                    plan.conflictingFileCount,
                                ),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            TextButton(
                                onClick = { onConfirmMove(DataFolderMigrationManager.ConflictResolution.KEEP_EXISTING) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.data_folder_action_keep_existing))
                            }
                            TextButton(
                                onClick = { onConfirmMove(DataFolderMigrationManager.ConflictResolution.OVERWRITE_FROM_SOURCE) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = stringResource(R.string.data_folder_action_overwrite),
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (plan.conflictingFileCount == 0) {
                    TextButton(
                        onClick = { onConfirmMove(DataFolderMigrationManager.ConflictResolution.OVERWRITE_FROM_SOURCE) },
                    ) {
                        Text(stringResource(R.string.data_folder_action_move))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = onCancelMove) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (uiState.isInspecting) {
        val statusText =
            if (uiState.inspectingFileCount > 0) {
                stringResource(R.string.data_folder_checking_count, uiState.inspectingFileCount)
            } else {
                stringResource(R.string.data_folder_checking_message)
            }
        DataFolderOperationProgressDialog(
            title = stringResource(R.string.data_folder_checking_title),
            subtitle = statusText,
            icon = Icons.Outlined.FolderOpen,
            showLinearBar = false,
            determinateProgress = null,
            sizeText = null,
            estimatedRemainingSeconds = -1L,
            isCancelling = false,
            showKeepOpenNotice = false,
            dismissOnBackPress = true,
            cancelLabel = stringResource(R.string.cancel),
            onCancel = onCancelMove,
        )
    }

    if (uiState.isMigrating) {
        val progress = uiState.migrationProgress
        val phase = progress?.phase
        val canCancelPhase =
            phase == null ||
                phase == DataFolderMigrationManager.MigrationPhase.PREPARING ||
                phase == DataFolderMigrationManager.MigrationPhase.COPYING ||
                phase == DataFolderMigrationManager.MigrationPhase.VERIFYING
        val isShowingCancelling =
            phase == DataFolderMigrationManager.MigrationPhase.CANCELLING ||
                (uiState.isCancellingMigration && canCancelPhase)
        val phaseLabel =
            when {
                isShowingCancelling ->
                    stringResource(R.string.data_folder_phase_cancelling)
                phase == DataFolderMigrationManager.MigrationPhase.PREPARING || phase == null ->
                    stringResource(R.string.data_folder_phase_preparing)
                phase == DataFolderMigrationManager.MigrationPhase.COPYING ->
                    stringResource(
                        R.string.data_folder_phase_copying,
                        (progress.processedFiles + 1).coerceAtMost(progress.totalFiles.coerceAtLeast(1)),
                        progress.totalFiles.coerceAtLeast(1),
                        progress.currentFileName,
                    )
                phase == DataFolderMigrationManager.MigrationPhase.VERIFYING ->
                    stringResource(R.string.data_folder_phase_verifying)
                phase == DataFolderMigrationManager.MigrationPhase.UPDATING_DATABASE ->
                    stringResource(R.string.data_folder_phase_updating_db)
                phase == DataFolderMigrationManager.MigrationPhase.CLEANING_OLD ->
                    stringResource(R.string.data_folder_phase_cleaning)
                else ->
                    stringResource(R.string.data_folder_phase_preparing)
            }
        val phaseIcon =
            when {
                isShowingCancelling -> Icons.Outlined.Close
                phase == DataFolderMigrationManager.MigrationPhase.COPYING -> Icons.Outlined.CreateNewFolder
                phase == DataFolderMigrationManager.MigrationPhase.VERIFYING -> Icons.Outlined.CheckCircle
                phase == DataFolderMigrationManager.MigrationPhase.CLEANING_OLD -> Icons.Outlined.DeleteOutline
                else -> Icons.Outlined.Storage
            }
        val copyingProgress =
            progress?.takeIf {
                !isShowingCancelling &&
                    phase == DataFolderMigrationManager.MigrationPhase.COPYING &&
                    it.totalBytes > 0L
            }
        val determinateFraction = copyingProgress?.fraction
        val sizeText = copyingProgress?.let { Formatter.formatFileSize(context, it.totalBytes) }

        DataFolderOperationProgressDialog(
            title = stringResource(R.string.data_folder_moving_title),
            subtitle = phaseLabel,
            icon = phaseIcon,
            showLinearBar = true,
            determinateProgress = determinateFraction,
            sizeText = sizeText,
            estimatedRemainingSeconds = if (copyingProgress != null) uiState.estimatedRemainingSeconds else -1L,
            isCancelling = isShowingCancelling,
            showKeepOpenNotice = true,
            dismissOnBackPress = false,
            cancelLabel =
                if (canCancelPhase || isShowingCancelling) {
                    if (isShowingCancelling) {
                        stringResource(R.string.data_folder_action_cancelling)
                    } else {
                        stringResource(R.string.cancel)
                    }
                } else {
                    null
                },
            onCancel = onCancelRunningMigration,
        )
    }

    uiState.errorMessage?.let { message ->
        LemuroidAlertDialog(
            onDismissRequest = onDismissError,
            title = { Text(stringResource(R.string.data_folder_error_title)) },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = onDismissError) {
                    Text(stringResource(R.string.ok))
                }
            },
        )
    }
}

@Composable
private fun DataFolderOperationProgressDialog(
    title: String,
    subtitle: String,
    icon: ImageVector,
    showLinearBar: Boolean,
    determinateProgress: Float?,
    sizeText: String?,
    estimatedRemainingSeconds: Long,
    isCancelling: Boolean,
    showKeepOpenNotice: Boolean,
    dismissOnBackPress: Boolean,
    cancelLabel: String?,
    onCancel: () -> Unit,
) {
    val animatedProgress by animateFloatAsState(
        targetValue = (determinateProgress ?: 0f).coerceIn(0f, 1f),
        animationSpec = ProgressIndicatorDefaults.ProgressAnimationSpec,
        label = "dataFolderMigrationProgress",
    )

    val isAmoled = LocalAmoledBlack.current
    val isCompactHeight = LocalConfiguration.current.screenHeightDp < 480

    LemuroidDialog(
        onDismissRequest = { if (dismissOnBackPress) onCancel() },
        properties =
            DialogProperties(
                dismissOnBackPress = dismissOnBackPress,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = !isCompactHeight,
            ),
    ) {
        Surface(
            modifier =
                if (isCompactHeight) {
                    Modifier
                        .padding(horizontal = 24.dp)
                        .widthIn(max = 480.dp)
                        .fillMaxWidth()
                } else {
                    Modifier.fillMaxWidth()
                },
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = if (isAmoled) 0.dp else 8.dp,
            border = amoledOverlayBorder(),
        ) {
            if (isCompactHeight) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DataFolderProgressBadge(
                        icon = icon,
                        progress = animatedProgress.takeIf { determinateProgress != null },
                    )

                    Spacer(modifier = Modifier.width(20.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )

                        if (subtitle.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (showLinearBar) {
                            Spacer(modifier = Modifier.height(12.dp))
                            DataFolderProgressBar(
                                progress = animatedProgress.takeIf { determinateProgress != null },
                                sizeText = sizeText,
                                centerContent = { DataFolderRemainingTime(estimatedRemainingSeconds) },
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (showKeepOpenNotice) stringResource(R.string.backup_keep_open_notice) else "",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline,
                            )

                            if (cancelLabel != null) {
                                TextButton(
                                    onClick = onCancel,
                                    enabled = !isCancelling,
                                ) {
                                    Text(text = cancelLabel)
                                }
                            }
                        }
                    }
                }
            } else {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    DataFolderProgressBadge(
                        icon = icon,
                        progress = animatedProgress.takeIf { determinateProgress != null },
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )

                    if (subtitle.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            minLines = if (showLinearBar) 2 else 1,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (showLinearBar) {
                        Spacer(modifier = Modifier.height(20.dp))
                        DataFolderProgressBar(
                            progress = animatedProgress.takeIf { determinateProgress != null },
                            sizeText = sizeText,
                        )

                        if (estimatedRemainingSeconds > 0L) {
                            Spacer(modifier = Modifier.height(8.dp))
                            DataFolderRemainingTime(estimatedRemainingSeconds)
                        }
                    }

                    if (showKeepOpenNotice) {
                        Spacer(modifier = Modifier.height(18.dp))

                        Text(
                            text = stringResource(R.string.backup_keep_open_notice),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline,
                            textAlign = TextAlign.Center,
                        )
                    }

                    if (cancelLabel != null) {
                        Spacer(modifier = Modifier.height(if (showKeepOpenNotice) 12.dp else 18.dp))

                        TextButton(
                            onClick = onCancel,
                            enabled = !isCancelling,
                        ) {
                            Text(text = cancelLabel)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DataFolderProgressBadge(
    icon: ImageVector,
    progress: Float?,
) {
    val accentColor = MaterialTheme.colorScheme.primary
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(72.dp),
    ) {
        if (progress != null) {
            CircularProgressIndicator(
                progress = { progress },
                modifier = Modifier.size(72.dp),
                strokeWidth = 4.dp,
                color = accentColor,
                trackColor = accentColor.copy(alpha = 0.2f),
            )
        } else {
            CircularProgressIndicator(
                modifier = Modifier.size(72.dp),
                strokeWidth = 4.dp,
                color = accentColor,
                trackColor = accentColor.copy(alpha = 0.2f),
            )
        }
        Box(
            modifier =
                Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

@Composable
private fun DataFolderProgressBar(
    progress: Float?,
    sizeText: String?,
    centerContent: @Composable () -> Unit = {},
) {
    val accentColor = MaterialTheme.colorScheme.primary
    val barModifier =
        Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))

    if (progress == null) {
        LinearProgressIndicator(
            modifier = barModifier,
            color = accentColor,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
        return
    }

    LinearProgressIndicator(
        progress = { progress },
        modifier = barModifier,
        color = accentColor,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
    )

    Spacer(modifier = Modifier.height(10.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "${(progress * 100).toInt()}%",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = accentColor,
        )

        centerContent()

        if (sizeText != null) {
            Text(
                text = sizeText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DataFolderRemainingTime(estimatedRemainingSeconds: Long) {
    if (estimatedRemainingSeconds <= 0L) return

    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Outlined.Timer,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = MaterialTheme.colorScheme.outline,
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text =
                if (estimatedRemainingSeconds >= 60L) {
                    stringResource(
                        R.string.backup_remaining_time_minutes,
                        estimatedRemainingSeconds / 60L,
                        estimatedRemainingSeconds % 60L,
                    )
                } else {
                    stringResource(R.string.backup_remaining_time_seconds, estimatedRemainingSeconds)
                },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
        )
    }
}
