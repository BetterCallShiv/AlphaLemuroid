package com.swordfish.lemuroid.app.mobile.feature.settings.coreselection

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import com.alorma.compose.settings.storage.memory.rememberMemoryIntSettingState
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.settings.coreselection.CoresSelectionViewModel.CoreManagerItem
import com.swordfish.lemuroid.app.mobile.feature.settings.coreselection.CoresSelectionViewModel.CoreStatus
import com.swordfish.lemuroid.app.mobile.feature.settings.coreselection.CoresSelectionViewModel.CoreUpdatesUiState
import com.swordfish.lemuroid.app.mobile.feature.settings.coreselection.CoresSelectionViewModel.RemoteCoreStatus
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LocalAmoledBlack
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.amoledOverlayBorder
import com.swordfish.lemuroid.app.utils.android.ComposableLifecycle
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsList
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsPage
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.library.CoreID
import kotlin.math.roundToInt

private const val TAB_SWITCH_CORES = 0
private const val TAB_UPDATES = 1

@Composable
fun CoresSelectionScreen(
    modifier: Modifier = Modifier,
    viewModel: CoresSelectionViewModel,
    initialTab: Int = TAB_SWITCH_CORES,
) {
    val context = LocalContext.current
    val applicationContext = context.applicationContext
    val selectedCores by viewModel.getSelectedCores().collectAsState(emptyList())
    val cores =
        remember(selectedCores, context) {
            selectedCores.sortedWith(
                compareBy(String.CASE_INSENSITIVE_ORDER) { context.getString(it.system.titleResId) },
            )
        }
    val remoteCoreStates by viewModel.remoteCoreStates.collectAsState()
    val updatesState by viewModel.updatesState.collectAsState()
    val indexingInProgress by viewModel.indexingInProgress.collectAsState(false)

    ComposableLifecycle { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) {
            viewModel.refreshGameRunningState()
        }
    }

    if (!viewModel.supportsInAppUpdates) {
        LemuroidSettingsPage(modifier = modifier.fillMaxWidth()) {
            SwitchCoresTabContent(
                cores = cores,
                remoteCoreStates = remoteCoreStates,
                updatesState = updatesState,
                indexingInProgress = indexingInProgress,
                onDownloadClick = { viewModel.downloadRemoteCore(it, applicationContext) },
                onDeleteClick = { viewModel.deleteRemoteCore(it) },
                onChangeCore = { system, config -> viewModel.changeCore(system, config, applicationContext) },
                onOpenUpdatesTab = {},
            )
        }
        return
    }

    var selectedTab by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(TAB_SWITCH_CORES, TAB_UPDATES)) }
    var changelogCoreItem by remember { mutableStateOf<CoreManagerItem?>(null) }
    val updateCount = updatesState.updateCount

    Column(modifier = modifier.fillMaxSize()) {
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = if (LocalAmoledBlack.current) Color.Black else MaterialTheme.colorScheme.surface,
        ) {
            Tab(
                selected = selectedTab == TAB_SWITCH_CORES,
                onClick = { selectedTab = TAB_SWITCH_CORES },
                text = {
                    Text(
                        text = stringResource(R.string.settings_core_manager_tab_switch),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
            Tab(
                selected = selectedTab == TAB_UPDATES,
                onClick = { selectedTab = TAB_UPDATES },
                text = {
                    val label =
                        if (updateCount > 0) {
                            stringResource(R.string.settings_core_manager_tab_updates_count, updateCount)
                        } else {
                            stringResource(R.string.settings_core_manager_tab_updates)
                        }
                    Text(
                        text = label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }

        LemuroidSettingsPage(modifier = Modifier.fillMaxWidth().weight(1f)) {
            when (selectedTab) {
                TAB_SWITCH_CORES -> {
                    SwitchCoresTabContent(
                        cores = cores,
                        remoteCoreStates = remoteCoreStates,
                        updatesState = updatesState,
                        indexingInProgress = indexingInProgress,
                        onDownloadClick = { viewModel.downloadRemoteCore(it, applicationContext) },
                        onDeleteClick = { viewModel.deleteRemoteCore(it) },
                        onChangeCore = { system, config -> viewModel.changeCore(system, config, applicationContext) },
                        onOpenUpdatesTab = { selectedTab = TAB_UPDATES },
                    )
                }
                TAB_UPDATES -> {
                    CoreUpdatesTabContent(
                        state = updatesState,
                        indexingInProgress = indexingInProgress,
                        onCheckForUpdates = { viewModel.checkForUpdates() },
                        onUpdateAll = { viewModel.updateAll() },
                        onUpdateCore = { viewModel.updateCore(it) },
                        onRevertCore = { viewModel.revertBundledCore(it) },
                        onDeleteCore = { viewModel.deleteRemoteCore(it) },
                        onShowChangelog = { changelogCoreItem = it },
                    )
                }
            }
        }
    }

    changelogCoreItem?.let { item ->
        CoreChangelogDialog(
            item = item,
            actionsEnabled = !indexingInProgress && !updatesState.isGameRunning && !updatesState.isUpdatingAll,
            onDismiss = { changelogCoreItem = null },
            onUpdateClick = {
                changelogCoreItem = null
                viewModel.updateCore(item.coreID)
            },
        )
    }
}

@Composable
private fun SwitchCoresTabContent(
    cores: List<CoresSelection.SelectedCore>,
    remoteCoreStates: Map<com.swordfish.lemuroid.lib.library.CoreID, RemoteCoreStatus>,
    updatesState: CoreUpdatesUiState,
    indexingInProgress: Boolean,
    onDownloadClick: (com.swordfish.lemuroid.lib.library.CoreID) -> Unit,
    onDeleteClick: (com.swordfish.lemuroid.lib.library.CoreID) -> Unit,
    onChangeCore: (com.swordfish.lemuroid.lib.library.GameSystem, com.swordfish.lemuroid.lib.library.SystemCoreConfig) -> Unit,
    onOpenUpdatesTab: () -> Unit,
) {
    val updatesByCore = updatesState.items.associateBy { it.coreID }
    LemuroidCardSettingsGroup {
        cores.forEach { selected ->
            val system = selected.system
            val core = selected.coreConfig
            val coreConfigs = CoresSelection.supportedCoreConfigs(system)
            val state = rememberMemoryIntSettingState(coreConfigs.indexOf(core))
            val remoteCoreId = core.coreID.takeIf { updatesByCore[it]?.isRemoteOnly == true }
            val hasActiveCoreUpdate = updatesByCore[core.coreID]?.status is CoreStatus.UpdateAvailable

            LemuroidSettingsList(
                state = state,
                title = { Text(text = stringResource(system.titleResId)) },
                items = coreConfigs.map { it.coreID.coreDisplayName },
                enabled = !indexingInProgress && !updatesState.isUpdatingAll,
                action =
                    when {
                        remoteCoreId != null -> {
                            {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    if (hasActiveCoreUpdate) {
                                        UpdateBadgeChip(onClick = onOpenUpdatesTab)
                                    }
                                    RemoteCoreAction(
                                        status = remoteCoreStates[remoteCoreId] ?: RemoteCoreStatus.NotDownloaded,
                                        enabled =
                                            !indexingInProgress &&
                                                !updatesState.isGameRunning &&
                                                !updatesState.isUpdatingAll,
                                        onDownloadClick = { onDownloadClick(remoteCoreId) },
                                        onDeleteClick = { onDeleteClick(remoteCoreId) },
                                    )
                                }
                            }
                        }
                        hasActiveCoreUpdate -> {
                            { UpdateBadgeChip(onClick = onOpenUpdatesTab) }
                        }
                        else -> null
                    },
                onItemSelected = { index, _ ->
                    onChangeCore(system, coreConfigs[index])
                },
            )
        }
    }
}

@Composable
private fun CoreUpdatesTabContent(
    state: CoreUpdatesUiState,
    indexingInProgress: Boolean,
    onCheckForUpdates: () -> Unit,
    onUpdateAll: () -> Unit,
    onUpdateCore: (com.swordfish.lemuroid.lib.library.CoreID) -> Unit,
    onRevertCore: (com.swordfish.lemuroid.lib.library.CoreID) -> Unit,
    onDeleteCore: (com.swordfish.lemuroid.lib.library.CoreID) -> Unit,
    onShowChangelog: (CoreManagerItem) -> Unit,
) {
    val context = LocalContext.current
    val actionsEnabled = !indexingInProgress && !state.isGameRunning
    val isAmoled = LocalAmoledBlack.current

    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = RoundedCornerShape(16.dp),
        colors =
            CardDefaults.cardColors(
                containerColor =
                    if (isAmoled) {
                        Color.Black
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
            ),
        border = amoledOverlayBorder(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val hasInstalledCores = state.items.any { it.isBundled || it.isDownloaded }
            val summaryText =
                when {
                    state.updateCount > 0 && state.totalUpdateBytes > 0L ->
                        stringResource(
                            R.string.settings_core_updates_summary_available_size,
                            state.updateCount,
                            Formatter.formatShortFileSize(context, state.totalUpdateBytes),
                        )
                    state.updateCount > 0 ->
                        stringResource(R.string.settings_core_updates_summary_available, state.updateCount)
                    state.items.isNotEmpty() && !hasInstalledCores ->
                        stringResource(R.string.settings_core_updates_summary_no_installed)
                    state.manifestLoaded ->
                        stringResource(R.string.settings_core_updates_summary_none)
                    else ->
                        stringResource(R.string.settings_core_updates_summary_not_checked)
                }
            Text(
                text = summaryText,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )

            state.lastCheckedAtMs?.let { timestamp ->
                val relative =
                    if (System.currentTimeMillis() - timestamp < DateUtils.MINUTE_IN_MILLIS) {
                        stringResource(R.string.settings_core_updates_just_now)
                    } else {
                        DateUtils.getRelativeTimeSpanString(
                            timestamp,
                            System.currentTimeMillis(),
                            DateUtils.MINUTE_IN_MILLIS,
                        ).toString()
                    }
                Text(
                    text = stringResource(R.string.settings_core_updates_last_checked, relative),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (state.isGameRunning) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.settings_core_updates_blocked_game_running),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }

            state.checkError?.let { errorText ->
                Text(
                    text = errorText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val hasUpdates = state.updateCount > 0
                val isCompactWidth = maxWidth < 420.dp
                val buttonPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        modifier = if (hasUpdates) Modifier.weight(1f) else Modifier,
                        enabled = !state.isChecking && !state.anyDownloading,
                        contentPadding = buttonPadding,
                        onClick = onCheckForUpdates,
                    ) {
                        if (state.isChecking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.settings_core_action_checking),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text =
                                    stringResource(
                                        if (hasUpdates && isCompactWidth) {
                                            R.string.settings_core_action_check_short
                                        } else {
                                            R.string.settings_core_action_check_updates
                                        },
                                    ),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (hasUpdates) {
                        Button(
                            modifier = Modifier.weight(1f),
                            enabled = actionsEnabled && !state.isChecking && !state.anyDownloading,
                            contentPadding = buttonPadding,
                            onClick = onUpdateAll,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CloudDownload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.settings_core_action_update_all),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }

    val updatesAvailable =
        state.items.filter {
            it.status is CoreStatus.UpdateAvailable ||
                (it.status as? CoreStatus.Downloading)?.isUpdate == true
        }
    val installedItems =
        state.items.filter {
            it.status !is CoreStatus.UpdateAvailable &&
                (it.status as? CoreStatus.Downloading)?.isUpdate != true &&
                it.status !is CoreStatus.NotDownloaded &&
                (it.isBundled || it.isDownloaded)
        }
    val downloadableNotInstalled =
        state.items.filter {
            it.status is CoreStatus.NotDownloaded ||
                (
                    it.isRemoteOnly &&
                        !it.isDownloaded &&
                        it.status !is CoreStatus.UpdateAvailable &&
                        (it.status as? CoreStatus.Downloading)?.isUpdate != true
                )
        }

    if (updatesAvailable.isNotEmpty()) {
        CoreUpdatesSection(
            title = stringResource(R.string.settings_core_updates_section_available),
            items = updatesAvailable,
            manifestLoaded = state.manifestLoaded,
            actionsEnabled = actionsEnabled && !state.isUpdatingAll,
            onUpdateCore = onUpdateCore,
            onRevertCore = onRevertCore,
            onDeleteCore = onDeleteCore,
            onShowChangelog = onShowChangelog,
        )
    }

    if (installedItems.isNotEmpty()) {
        CoreUpdatesSection(
            title = stringResource(R.string.settings_core_updates_section_installed),
            items = installedItems,
            manifestLoaded = state.manifestLoaded,
            actionsEnabled = actionsEnabled && !state.isUpdatingAll,
            onUpdateCore = onUpdateCore,
            onRevertCore = onRevertCore,
            onDeleteCore = onDeleteCore,
            onShowChangelog = onShowChangelog,
        )
    }

    if (downloadableNotInstalled.isNotEmpty()) {
        CoreUpdatesSection(
            title = stringResource(R.string.settings_core_updates_section_downloadable),
            items = downloadableNotInstalled,
            manifestLoaded = state.manifestLoaded,
            actionsEnabled = actionsEnabled && !state.isUpdatingAll,
            onUpdateCore = onUpdateCore,
            onRevertCore = onRevertCore,
            onDeleteCore = onDeleteCore,
            onShowChangelog = onShowChangelog,
        )
    }
}

@Composable
private fun CoreUpdatesSection(
    title: String,
    items: List<CoreManagerItem>,
    manifestLoaded: Boolean,
    actionsEnabled: Boolean,
    onUpdateCore: (com.swordfish.lemuroid.lib.library.CoreID) -> Unit,
    onRevertCore: (com.swordfish.lemuroid.lib.library.CoreID) -> Unit,
    onDeleteCore: (com.swordfish.lemuroid.lib.library.CoreID) -> Unit,
    onShowChangelog: (CoreManagerItem) -> Unit,
) {
    LemuroidCardSettingsGroup(
        title = { Text(text = title) },
    ) {
        items.forEach { item ->
            CoreUpdateRow(
                item = item,
                manifestLoaded = manifestLoaded,
                actionsEnabled = actionsEnabled,
                onUpdateCore = onUpdateCore,
                onRevertCore = onRevertCore,
                onDeleteCore = onDeleteCore,
                onShowChangelog = onShowChangelog,
            )
        }
    }
}

@Composable
private fun CoreUpdateRow(
    item: CoreManagerItem,
    manifestLoaded: Boolean,
    actionsEnabled: Boolean,
    onUpdateCore: (com.swordfish.lemuroid.lib.library.CoreID) -> Unit,
    onRevertCore: (com.swordfish.lemuroid.lib.library.CoreID) -> Unit,
    onDeleteCore: (com.swordfish.lemuroid.lib.library.CoreID) -> Unit,
    onShowChangelog: (CoreManagerItem) -> Unit,
) {
    val context = LocalContext.current
    val updatedOverrideLabel = stringResource(R.string.settings_core_status_updated_override)
    val updateTransitionLabel =
        remember(item.installedVersionLabel, item.remoteVersionLabel, updatedOverrideLabel) {
            val oldLabel =
                item.installedVersionLabel
                    ?.takeIf { it.isNotBlank() && it != updatedOverrideLabel }
            val newLabel = item.remoteVersionLabel
            when {
                oldLabel != null && newLabel != null && oldLabel != newLabel -> "$oldLabel → $newLabel"
                newLabel != null -> newLabel
                else -> null
            }
        }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = item.coreID.coreDisplayName,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    val tagText =
                        when {
                            item.status is CoreStatus.UpdateAvailable ||
                                (item.status as? CoreStatus.Downloading)?.isUpdate == true -> null
                            item.hasOverride -> stringResource(R.string.settings_core_status_updated_override)
                            item.isBundled -> stringResource(R.string.settings_core_status_bundled)
                            else -> null
                        }
                    if (tagText != null) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        ) {
                            Text(
                                text = tagText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }

                val metaParts = buildList {
                    when (val status = item.status) {
                        is CoreStatus.Error ->
                            add(status.message ?: context.getString(R.string.settings_core_status_error))
                        is CoreStatus.UpdateAvailable -> {
                            updateTransitionLabel?.let(::add)
                            if (item.downloadSizeBytes > 0L) {
                                add(Formatter.formatShortFileSize(context, item.downloadSizeBytes))
                            }
                        }
                        is CoreStatus.NotDownloaded -> {
                            add(context.getString(R.string.settings_core_status_not_downloaded))
                            if (item.downloadSizeBytes > 0L) {
                                add(Formatter.formatShortFileSize(context, item.downloadSizeBytes))
                            }
                        }
                        is CoreStatus.UpToDate -> {
                            if (manifestLoaded && item.remoteArtifact != null) {
                                add(context.getString(R.string.settings_core_status_up_to_date))
                            }
                            item.installedVersionLabel?.takeIf { it.isNotBlank() }?.let(::add)
                        }
                        is CoreStatus.Downloading -> {
                            status.progress?.let { progress ->
                                add(
                                    context.getString(
                                        R.string.settings_core_updates_download_progress,
                                        (progress * 100f).roundToInt(),
                                    ),
                                )
                            }
                        }
                    }
                }
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color =
                            if (item.status is CoreStatus.Error) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (item.coreID == CoreID.ARMSX2 && item.status is CoreStatus.UpdateAvailable) {
                    Text(
                        text = stringResource(R.string.settings_core_updates_ps2_states_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                val showWhatsNew = item.hasChangelog && item.status !is CoreStatus.Downloading
                val showSecondaryRevert = item.status is CoreStatus.UpdateAvailable && item.canRevert
                val showSecondaryDelete = item.status is CoreStatus.UpdateAvailable && !item.canRevert && item.canDeleteRemote
                if (showWhatsNew || showSecondaryRevert || showSecondaryDelete) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.padding(top = 2.dp),
                    ) {
                        if (showWhatsNew) {
                            Text(
                                text = stringResource(R.string.settings_core_action_whats_new),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.clickable { onShowChangelog(item) },
                            )
                        }
                        if (showSecondaryRevert) {
                            Text(
                                text = stringResource(R.string.settings_core_action_revert),
                                style = MaterialTheme.typography.labelMedium,
                                color =
                                    if (actionsEnabled) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                                    },
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                                modifier =
                                    Modifier.clickable(enabled = actionsEnabled) {
                                        onRevertCore(item.coreID)
                                    },
                            )
                        } else if (showSecondaryDelete) {
                            Text(
                                text = stringResource(R.string.settings_core_action_delete),
                                style = MaterialTheme.typography.labelMedium,
                                color =
                                    if (actionsEnabled) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.error.copy(alpha = 0.38f)
                                    },
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                                modifier =
                                    Modifier.clickable(enabled = actionsEnabled) {
                                        onDeleteCore(item.coreID)
                                    },
                            )
                        }
                    }
                }
            }

            when (val status = item.status) {
                is CoreStatus.Downloading -> {
                    if (status.progress != null) {
                        CircularProgressIndicator(
                            progress = { status.progress },
                            modifier = Modifier.padding(horizontal = 12.dp).size(22.dp),
                            strokeWidth = 2.5.dp,
                        )
                    } else {
                        CircularProgressIndicator(
                            modifier = Modifier.padding(horizontal = 12.dp).size(22.dp),
                            strokeWidth = 2.5.dp,
                        )
                    }
                }
                is CoreStatus.UpdateAvailable -> {
                    FilledTonalButton(
                        enabled = actionsEnabled,
                        onClick = { onUpdateCore(item.coreID) },
                    ) {
                        Text(
                            text = stringResource(R.string.settings_core_action_update),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                is CoreStatus.NotDownloaded -> {
                    TextButton(
                        enabled = actionsEnabled,
                        onClick = { onUpdateCore(item.coreID) },
                    ) {
                        Text(
                            text = stringResource(R.string.settings_core_action_download),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                is CoreStatus.UpToDate -> {
                    when {
                        item.canRevert -> {
                            TextButton(
                                enabled = actionsEnabled,
                                onClick = { onRevertCore(item.coreID) },
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Restore,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.settings_core_action_revert),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                        item.canDeleteRemote -> {
                            TextButton(
                                enabled = actionsEnabled,
                                onClick = { onDeleteCore(item.coreID) },
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.settings_core_action_delete),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
                is CoreStatus.Error -> {
                    TextButton(
                        enabled = actionsEnabled,
                        onClick = { onUpdateCore(item.coreID) },
                    ) {
                        Text(
                            text = stringResource(R.string.settings_core_action_retry),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }

        if (item.status is CoreStatus.Downloading) {
            if (item.status.progress != null) {
                LinearProgressIndicator(
                    progress = { item.status.progress },
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                )
            }
        }
    }
}

@Composable
private fun CoreChangelogDialog(
    item: CoreManagerItem,
    actionsEnabled: Boolean,
    onDismiss: () -> Unit,
    onUpdateClick: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val entry = item.remoteEntry ?: return
    val safeUrl = entry.changelogUrl?.takeIf { it.startsWith("https://", ignoreCase = true) }
    val updatedOverrideLabel = stringResource(R.string.settings_core_status_updated_override)
    val oldLabel =
        item.installedVersionLabel?.takeIf { it.isNotBlank() && it != updatedOverrideLabel }
    val versionLine =
        when {
            oldLabel != null &&
                !item.remoteVersionLabel.isNullOrBlank() &&
                oldLabel != item.remoteVersionLabel &&
                item.status is CoreStatus.UpdateAvailable ->
                "$oldLabel → ${item.remoteVersionLabel}"
            !item.remoteVersionLabel.isNullOrBlank() -> item.remoteVersionLabel
            else -> null
        }

    LemuroidAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.settings_core_changelog_title, item.coreID.coreDisplayName),
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (versionLine != null) {
                    Text(
                        text = versionLine,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (entry.changes.isNotEmpty()) {
                    entry.changes.forEach { change ->
                        Text(
                            text = "• $change",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.settings_core_changelog_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        dismissButton = {
            if (safeUrl != null) {
                TextButton(onClick = { runCatching { uriHandler.openUri(safeUrl) } }) {
                    Text(
                        text = stringResource(R.string.settings_core_changelog_open_github),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.settings_core_changelog_close),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        },
        confirmButton =
            if (item.status is CoreStatus.UpdateAvailable) {
                {
                    Button(
                        enabled = actionsEnabled,
                        onClick = onUpdateClick,
                    ) {
                        Text(
                            text = stringResource(R.string.settings_core_action_update),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            } else {
                null
            },
    )
}

@Composable
private fun UpdateBadgeChip(onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = stringResource(R.string.settings_core_status_update_badge),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun RemoteCoreAction(
    status: RemoteCoreStatus,
    enabled: Boolean,
    onDownloadClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    when (status) {
        RemoteCoreStatus.Downloading -> {
            CircularProgressIndicator(
                modifier = Modifier.padding(horizontal = 12.dp).size(20.dp),
                strokeWidth = 2.dp,
            )
        }
        RemoteCoreStatus.Downloaded -> {
            TextButton(enabled = enabled, onClick = onDeleteClick) {
                Text(text = stringResource(R.string.settings_core_action_delete))
            }
        }
        RemoteCoreStatus.NotDownloaded -> {
            TextButton(enabled = enabled, onClick = onDownloadClick) {
                Text(text = stringResource(R.string.settings_core_action_download))
            }
        }
        RemoteCoreStatus.Error -> {
            TextButton(enabled = enabled, onClick = onDownloadClick) {
                Text(text = stringResource(R.string.settings_core_action_retry))
            }
        }
    }
}
