package com.swordfish.lemuroid.app.mobile.feature.settings.threeds

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.app.mobile.shared.controller.trackControllerTextInputFocus
import com.swordfish.lemuroid.lib.threeds.ThreeDsConfigManager
import com.swordfish.lemuroid.lib.threeds.ThreeDsNandManager

@Composable
fun ThreeDsSystemFilesDialog(
    status: ThreeDsNandManager.NandStatus,
    isBusy: Boolean,
    onImportArchivesOrFiles: () -> Unit,
    onImportFolder: () -> Unit,
    onClearSystemFiles: () -> Unit,
    onDismiss: () -> Unit,
) {
    var showClearConfirm by remember { mutableStateOf(false) }

    LemuroidAlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = { Text(text = stringResource(R.string.threeds_nand_dialog_title)) },
        text = {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ThreeDsReadinessBanner(status = status)

                Text(
                    text = stringResource(R.string.threeds_nand_dialog_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                val regionText = status.keyboardRegions.joinToString(", ")
                StatusChecklistRow(
                    label = stringResource(R.string.threeds_nand_row_swkbd),
                    value =
                        when {
                            status.hasEncryptedKeyboardContent ->
                                stringResource(R.string.threeds_nand_value_encrypted)
                            status.hasAnyKeyboardTitle ->
                                stringResource(R.string.threeds_nand_value_detected_regions, regionText)
                            else ->
                                stringResource(R.string.threeds_nand_value_not_detected)
                        },
                    isGood = status.hasAnyKeyboardTitle && !status.hasEncryptedKeyboardContent,
                    isWarning = status.hasEncryptedKeyboardContent,
                )

                StatusChecklistRow(
                    label = stringResource(R.string.threeds_nand_row_shared_font),
                    value =
                        if (status.hasAnySharedFont) {
                            stringResource(R.string.threeds_nand_value_detected)
                        } else {
                            stringResource(R.string.threeds_nand_value_missing)
                        },
                    isGood = status.hasAnySharedFont,
                    isWarning = status.hasAnyKeyboardTitle && !status.hasAnySharedFont,
                )

                if (status.hasConsoleUniqueData) {
                    StatusChecklistRow(
                        label = stringResource(R.string.threeds_nand_row_unique_data),
                        value = stringResource(R.string.threeds_nand_value_detected),
                        isGood = true,
                        isWarning = false,
                    )
                }

                if (isBusy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = stringResource(R.string.threeds_nand_importing),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                Button(
                    onClick = onImportArchivesOrFiles,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.UploadFile,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.threeds_nand_import_archive),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                OutlinedButton(
                    onClick = onImportFolder,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.threeds_nand_import_folder),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        dismissButton =
            if (status.hasClearableSystemFiles) {
                {
                    TextButton(
                        onClick = { showClearConfirm = true },
                        enabled = !isBusy,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.threeds_nand_clear_button),
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else {
                null
            },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isBusy,
            ) {
                Text(text = stringResource(R.string.ok))
            }
        },
    )

    if (showClearConfirm) {
        LemuroidAlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(text = stringResource(R.string.threeds_nand_clear_confirm_title)) },
            text = { Text(text = stringResource(R.string.threeds_nand_clear_confirm_message)) },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirm = false
                        onClearSystemFiles()
                    },
                ) {
                    Text(text = stringResource(R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(text = stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun ThreeDsReadinessBanner(status: ThreeDsNandManager.NandStatus) {
    val regions = status.keyboardRegions.joinToString(", ")
    val (containerColor, contentColor, icon, text) =
        when (status.readiness) {
            ThreeDsNandManager.KeyboardReadiness.READY ->
                BannerStyle(
                    MaterialTheme.colorScheme.primaryContainer,
                    MaterialTheme.colorScheme.onPrimaryContainer,
                    Icons.Outlined.CheckCircle,
                    stringResource(R.string.threeds_nand_banner_ready, regions),
                )
            ThreeDsNandManager.KeyboardReadiness.MISSING_SHARED_FONT ->
                BannerStyle(
                    MaterialTheme.colorScheme.tertiaryContainer,
                    MaterialTheme.colorScheme.onTertiaryContainer,
                    Icons.Outlined.WarningAmber,
                    stringResource(R.string.threeds_nand_banner_missing_font, regions),
                )
            ThreeDsNandManager.KeyboardReadiness.ENCRYPTED_DUMP ->
                BannerStyle(
                    MaterialTheme.colorScheme.errorContainer,
                    MaterialTheme.colorScheme.onErrorContainer,
                    Icons.Outlined.WarningAmber,
                    stringResource(R.string.threeds_nand_banner_encrypted, regions),
                )
            ThreeDsNandManager.KeyboardReadiness.NOT_INSTALLED ->
                BannerStyle(
                    MaterialTheme.colorScheme.surfaceVariant,
                    MaterialTheme.colorScheme.onSurfaceVariant,
                    Icons.Outlined.Info,
                    stringResource(R.string.threeds_nand_banner_not_installed),
                )
        }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor,
            )
        }
    }
}

private data class BannerStyle(
    val containerColor: androidx.compose.ui.graphics.Color,
    val contentColor: androidx.compose.ui.graphics.Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val text: String,
)

@Composable
private fun StatusChecklistRow(
    label: String,
    value: String,
    isGood: Boolean,
    isWarning: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(0.45f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.55f),
            color =
                when {
                    isWarning -> MaterialTheme.colorScheme.error
                    isGood -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
        )
    }
}

@Composable
fun ThreeDsNicknameDialog(
    initialNickname: String,
    isBusy: Boolean,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var input by remember(initialNickname) { mutableStateOf(initialNickname) }
    val sanitizedLength = ThreeDsConfigManager.sanitizeNickname(input).length

    LemuroidAlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = { Text(text = stringResource(R.string.threeds_nickname_dialog_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.threeds_nickname_dialog_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { next ->
                        val cleaned = next.replace("\r", "").replace("\n", "").replace("\u0000", "")
                        if (cleaned.length <= ThreeDsConfigManager.MAX_USERNAME_CHARS) {
                            input = cleaned
                        } else {
                            var truncated = cleaned.substring(0, ThreeDsConfigManager.MAX_USERNAME_CHARS)
                            if (Character.isHighSurrogate(truncated.last())) {
                                truncated = truncated.dropLast(1)
                            }
                            input = truncated
                        }
                    },
                    singleLine = true,
                    enabled = !isBusy,
                    label = { Text(text = stringResource(R.string.threeds_nickname_field_label)) },
                    supportingText = {
                        Text(
                            text =
                                stringResource(
                                    R.string.threeds_nickname_char_count,
                                    input.length,
                                    ThreeDsConfigManager.MAX_USERNAME_CHARS,
                                ),
                        )
                    },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .trackControllerTextInputFocus(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(input) },
                enabled = !isBusy && sanitizedLength > 0,
            ) {
                Text(text = stringResource(R.string.threeds_nickname_save))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isBusy,
            ) {
                Text(text = stringResource(R.string.cancel))
            }
        },
    )
}

fun formatThreeDsNandSummary(
    context: Context,
    status: ThreeDsNandManager.NandStatus,
): String {
    val regions = status.keyboardRegions.joinToString(", ")
    return when (status.readiness) {
        ThreeDsNandManager.KeyboardReadiness.READY ->
            context.getString(R.string.threeds_nand_status_ready, regions)
        ThreeDsNandManager.KeyboardReadiness.MISSING_SHARED_FONT ->
            context.getString(R.string.threeds_nand_status_missing_font, regions)
        ThreeDsNandManager.KeyboardReadiness.ENCRYPTED_DUMP ->
            context.getString(R.string.threeds_nand_status_encrypted, regions)
        ThreeDsNandManager.KeyboardReadiness.NOT_INSTALLED ->
            context.getString(R.string.threeds_nand_status_not_installed)
    }
}

fun formatThreeDsImportMessage(
    context: Context,
    result: ThreeDsNandManager.ImportResult,
    includeRestartHint: Boolean = false,
): String =
    when (result) {
        is ThreeDsNandManager.ImportResult.Success -> {
            val resId =
                if (includeRestartHint) {
                    R.string.threeds_nand_import_success_restart_hint
                } else {
                    R.string.threeds_nand_import_success
                }
            context.getString(resId, result.importedFileCount)
        }
        ThreeDsNandManager.ImportResult.NoValidFiles ->
            context.getString(R.string.threeds_nand_import_none_found)
        ThreeDsNandManager.ImportResult.BlockedByActiveGame ->
            context.getString(R.string.threeds_nand_import_blocked_game)
        is ThreeDsNandManager.ImportResult.Failure ->
            context.getString(R.string.threeds_nand_import_failed, result.message)
    }
