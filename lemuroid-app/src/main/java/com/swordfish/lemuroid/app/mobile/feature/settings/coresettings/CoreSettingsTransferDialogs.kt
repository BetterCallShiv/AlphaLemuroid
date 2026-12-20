@file:Suppress("ktlint:standard:filename")

package com.swordfish.lemuroid.app.mobile.feature.settings.coresettings

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.app.mobile.shared.controller.AcquireControllerModalBlock
import java.text.DateFormat
import java.util.Date

internal class CoreSettingsTransferController(
    val startExport: () -> Unit,
    val startImport: () -> Unit,
)

@Composable
internal fun rememberCoreSettingsTransferController(
    viewModel: CoreSettingsViewModel,
    systemId: String? = null,
    coreName: String? = null,
    onImportApplied: () -> Unit = {},
): CoreSettingsTransferController {
    val context = LocalContext.current

    var exportPreview by remember { mutableStateOf<CoreSettingsExportPreview?>(null) }
    var pendingExportOptions by
        rememberSaveable(
            stateSaver =
                listSaver(
                    save = {
                        listOf(
                            it.includeGameOverrides,
                            it.includeUnmodifiedCores,
                            it.includeActiveCoreSelection,
                        )
                    },
                    restore = {
                        CoreSettingsExportOptions(
                            includeGameOverrides = it.getOrElse(0) { true },
                            includeUnmodifiedCores = it.getOrElse(1) { false },
                            includeActiveCoreSelection = it.getOrElse(2) { true },
                        )
                    },
                ),
        ) {
            mutableStateOf(CoreSettingsExportOptions())
        }
    var importInspection by remember { mutableStateOf<CoreSettingsImportInspection?>(null) }

    val createDocumentLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/json"),
        ) { uri ->
            if (uri != null) {
                viewModel.executeExport(
                    uri = uri,
                    systemId = systemId,
                    coreName = coreName,
                    options = pendingExportOptions,
                ) { result ->
                    result
                        .onSuccess { count ->
                            Toast.makeText(
                                context,
                                context.getString(R.string.core_settings_export_success, count),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                        .onFailure { err ->
                            Toast.makeText(
                                context,
                                context.getString(
                                    R.string.core_settings_export_failed,
                                    err.message ?: context.getString(R.string.core_settings_import_error_read),
                                ),
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                }
            }
        }

    val openDocumentLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                viewModel.inspectImportUri(
                    uri = uri,
                    targetSystemId = systemId,
                    targetCoreName = coreName,
                ) { inspected ->
                    importInspection = inspected
                }
            }
        }

    exportPreview?.let { preview ->
        CoreSettingsExportDialog(
            preview = preview,
            onDismiss = { exportPreview = null },
            onConfirm = { options ->
                pendingExportOptions = options
                exportPreview = null
                runCatching {
                    createDocumentLauncher.launch(
                        CoreSettingsTransferManager.suggestExportFileName(systemId, coreName),
                    )
                }.onFailure { err ->
                    Toast.makeText(
                        context,
                        context.getString(
                            R.string.core_settings_export_failed,
                            err.message ?: context.getString(R.string.core_settings_import_error_read),
                        ),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            },
        )
    }

    when (val inspected = importInspection) {
        is CoreSettingsImportInspection.Ready -> {
            CoreSettingsImportDialog(
                inspection = inspected,
                isSingleCoreTarget = systemId != null && coreName != null,
                onDismiss = { importInspection = null },
                onConfirm = { mode, includeGames, restoreActive ->
                    importInspection = null
                    viewModel.applyImport(
                        inspection = inspected,
                        mode = mode,
                        includeGameOverrides = includeGames,
                        restoreActiveCore = restoreActive,
                    ) { result ->
                        onImportApplied()
                        Toast.makeText(
                            context,
                            formatImportSuccessToast(context, result),
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                },
            )
        }

        is CoreSettingsImportInspection.Invalid -> {
            AcquireControllerModalBlock(true)
            LemuroidAlertDialog(
                onDismissRequest = { importInspection = null },
                title = { Text(text = stringResource(R.string.core_settings_import_error_title)) },
                text = {
                    val message =
                        when (inspected.reason) {
                            ImportInvalidReason.READ_ERROR ->
                                stringResource(R.string.core_settings_import_error_read)
                            ImportInvalidReason.INVALID_FORMAT ->
                                stringResource(R.string.core_settings_import_error_format)
                            ImportInvalidReason.UNSUPPORTED_VERSION ->
                                stringResource(
                                    R.string.core_settings_import_error_version,
                                    inspected.detail.orEmpty(),
                                )
                            ImportInvalidReason.NO_MATCHING_CORE ->
                                if (!inspected.detail.isNullOrBlank()) {
                                    stringResource(
                                        R.string.core_settings_import_error_no_match_detail,
                                        inspected.detail,
                                    )
                                } else {
                                    stringResource(R.string.core_settings_import_error_no_match)
                                }
                        }
                    Text(text = message)
                },
                confirmButton = {
                    Button(onClick = { importInspection = null }) {
                        Text(text = stringResource(R.string.ok))
                    }
                },
            )
        }

        null -> Unit
    }

    return remember(viewModel, systemId, coreName) {
        CoreSettingsTransferController(
            startExport = {
                viewModel.prepareExportPreview(systemId, coreName) { preview ->
                    exportPreview = preview
                }
            },
            startImport = {
                runCatching {
                    openDocumentLauncher.launch(
                        arrayOf("application/json", "text/json", "text/plain", "*/*"),
                    )
                }.onFailure {
                    Toast.makeText(
                        context,
                        context.getString(R.string.core_settings_import_error_read),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            },
        )
    }
}

@Composable
private fun CoreSettingsExportDialog(
    preview: CoreSettingsExportPreview,
    onDismiss: () -> Unit,
    onConfirm: (CoreSettingsExportOptions) -> Unit,
) {
    AcquireControllerModalBlock(true)
    var includeGames by remember(preview) { mutableStateOf(preview.customizedGameCount > 0) }
    var includeUnmodified by remember(preview) { mutableStateOf(false) }

    val canExport =
        preview.scope == CoreSettingsExportScope.SINGLE_CORE ||
            includeUnmodified ||
            preview.hasActiveCoreSelections ||
            (if (includeGames) preview.modifiedCoresCount > 0 else preview.systemOverrideCoresCount > 0)

    LemuroidAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text =
                    if (preview.scope == CoreSettingsExportScope.SINGLE_CORE) {
                        stringResource(
                            R.string.core_settings_export_dialog_core_title,
                            preview.coreDisplayName.orEmpty(),
                        )
                    } else {
                        stringResource(R.string.core_settings_export_dialog_all_title)
                    },
            )
        },
        text = {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text =
                        if (preview.scope == CoreSettingsExportScope.SINGLE_CORE) {
                            stringResource(
                                R.string.core_settings_export_summary_core,
                                preview.systemTitle.orEmpty(),
                                preview.systemOverrideCount,
                            )
                        } else {
                            stringResource(
                                R.string.core_settings_export_summary_all,
                                preview.modifiedCoresCount,
                                preview.totalInstalledCores,
                            )
                        },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (preview.customizedGameCount > 0) {
                        CompactCheckRow(
                            checked = includeGames,
                            onCheckedChange = { includeGames = it },
                            label =
                                stringResource(
                                    R.string.core_settings_export_include_games,
                                    preview.customizedGameCount,
                                ),
                        )
                    }

                    if (preview.scope == CoreSettingsExportScope.ALL_CORES &&
                        preview.totalInstalledCores > preview.modifiedCoresCount
                    ) {
                        CompactCheckRow(
                            checked = includeUnmodified,
                            onCheckedChange = { includeUnmodified = it },
                            label =
                                stringResource(
                                    R.string.core_settings_export_include_unmodified,
                                    preview.totalInstalledCores,
                                ),
                        )
                    }
                }

                if (!canExport) {
                    Text(
                        text = stringResource(R.string.core_settings_export_nothing_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = canExport,
                onClick = {
                    onConfirm(
                        CoreSettingsExportOptions(
                            includeGameOverrides = includeGames,
                            includeUnmodifiedCores = includeUnmodified,
                            includeActiveCoreSelection = true,
                        ),
                    )
                },
            ) {
                Text(text = stringResource(R.string.core_settings_export_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun CoreSettingsImportDialog(
    inspection: CoreSettingsImportInspection.Ready,
    isSingleCoreTarget: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (CoreSettingsImportMode, Boolean, Boolean) -> Unit,
) {
    AcquireControllerModalBlock(true)
    var importMode by remember(inspection) { mutableStateOf(CoreSettingsImportMode.REPLACE) }
    var includeGames by remember(inspection) { mutableStateOf(inspection.matchedGameOverridesCount > 0) }
    var restoreActive by remember(inspection) {
        mutableStateOf(!isSingleCoreTarget && inspection.hasActiveCoreSelections)
    }

    val formattedDate =
        remember(inspection.file.exportedAt) {
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                .format(Date(inspection.file.exportedAt))
        }
    val skippedNotInstalledCount =
        inspection.skippedEntries.count { it.reason == SkippedCoreReason.NOT_INSTALLED }
    val skippedUnknownCount =
        inspection.skippedEntries.count { it.reason == SkippedCoreReason.UNKNOWN_SYSTEM }
    val siblingFallbacks = inspection.matchedEntries.filter { it.isCompatibleSiblingFallback }

    LemuroidAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.core_settings_import_dialog_title)) },
        text = {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text =
                        stringResource(
                            R.string.core_settings_import_meta,
                            inspection.matchedEntries.size,
                            formattedDate,
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(max = 112.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        inspection.matchedEntries.forEach { matched ->
                            val e = matched.entry
                            val settingCount =
                                e.systemCoreVariables.size +
                                    e.controllerTypes.size +
                                    (if (e.graphicsApi != null) 1 else 0) +
                                    (if (e.psxLeftJoystick != null) 1 else 0) +
                                    (if (e.swapThreeDsDpadJoystick != null) 1 else 0) +
                                    (if (!e.threeDsNickname.isNullOrBlank()) 1 else 0)
                            val rightSummary =
                                buildList {
                                    if (settingCount > 0 || e.gameOverrides.isEmpty()) {
                                        add(
                                            stringResource(
                                                R.string.core_settings_import_core_row_summary,
                                                settingCount,
                                            ),
                                        )
                                    }
                                    if (e.gameOverrides.isNotEmpty()) {
                                        add(
                                            stringResource(
                                                R.string.core_settings_import_core_row_games,
                                                matched.matchedGameCount,
                                                e.gameOverrides.size,
                                            ),
                                        )
                                    }
                                }.joinToString(" • ")

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = matched.targetCoreDisplayName,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = rightSummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                siblingFallbacks.forEach { fallback ->
                    Text(
                        text =
                            stringResource(
                                R.string.core_settings_import_sibling_notice,
                                fallback.entry.coreDisplayName.ifBlank { fallback.entry.coreName },
                                fallback.targetCoreDisplayName,
                            ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                if (skippedNotInstalledCount > 0) {
                    Text(
                        text = stringResource(R.string.core_settings_import_skipped_notice, skippedNotInstalledCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (skippedUnknownCount > 0) {
                    Text(
                        text =
                            stringResource(
                                R.string.core_settings_import_error_no_match_detail,
                                inspection.skippedEntries
                                    .filter { it.reason == SkippedCoreReason.UNKNOWN_SYSTEM }
                                    .joinToString(", ") { it.entry.systemId },
                            ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = importMode == CoreSettingsImportMode.REPLACE,
                        onClick = { importMode = CoreSettingsImportMode.REPLACE },
                        label = { Text(text = stringResource(R.string.core_settings_import_mode_replace)) },
                    )
                    FilterChip(
                        selected = importMode == CoreSettingsImportMode.MERGE,
                        onClick = { importMode = CoreSettingsImportMode.MERGE },
                        label = { Text(text = stringResource(R.string.core_settings_import_mode_merge)) },
                    )
                }
                Text(
                    text =
                        stringResource(
                            if (importMode == CoreSettingsImportMode.REPLACE) {
                                R.string.core_settings_import_mode_replace_desc
                            } else {
                                R.string.core_settings_import_mode_merge_desc
                            },
                        ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                val hasExtraControls =
                    inspection.totalGameOverridesCount > 0 ||
                        (!isSingleCoreTarget && inspection.hasActiveCoreSelections)
                if (hasExtraControls) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (inspection.totalGameOverridesCount > 0) {
                            CompactCheckRow(
                                checked = includeGames,
                                enabled = inspection.matchedGameOverridesCount > 0,
                                onCheckedChange = { includeGames = it },
                                label =
                                    stringResource(
                                        R.string.core_settings_import_include_games,
                                        inspection.matchedGameOverridesCount,
                                        inspection.totalGameOverridesCount,
                                    ),
                            )
                        }

                        if (!isSingleCoreTarget && inspection.hasActiveCoreSelections) {
                            CompactCheckRow(
                                checked = restoreActive,
                                onCheckedChange = { restoreActive = it },
                                label = stringResource(R.string.core_settings_import_restore_active_core),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(importMode, includeGames, restoreActive) },
            ) {
                Text(text = stringResource(R.string.core_settings_import_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun CompactCheckRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    enabled: Boolean = true,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = enabled) { onCheckedChange(!checked) }
                .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            enabled = enabled,
            onCheckedChange = null,
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            color =
                if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
        )
    }
}

private fun formatImportSuccessToast(
    context: Context,
    result: CoreSettingsImportResult,
): String {
    if (!result.errorMessage.isNullOrBlank()) {
        return context.getString(R.string.core_settings_export_failed, result.errorMessage)
    }
    val base =
        if (result.gameOverridesRestored > 0) {
            context.getString(
                R.string.core_settings_import_success_games,
                result.importedCoreCount,
                result.gameOverridesRestored,
            )
        } else {
            context.getString(
                R.string.core_settings_import_success,
                result.importedCoreCount,
            )
        }
    return if (result.threeDsNicknameSkippedActiveGame) {
        "$base (${context.getString(R.string.core_settings_import_3ds_active_game_hint)})"
    } else {
        base
    }
}
