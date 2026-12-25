package com.swordfish.lemuroid.app.mobile.feature.main

import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidDialog
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LocalAmoledBlack
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.amoledOverlayBorder
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.lemuroidFocusPopOut
import com.swordfish.lemuroid.app.shared.core.CoreDownloadMessages
import com.swordfish.lemuroid.lib.core.CoreDownloadFailure
import com.swordfish.lemuroid.lib.core.MissingCoreInfo
import com.swordfish.lemuroid.lib.library.CoreID

@Composable
fun MissingCoresDialog(
    missingCores: List<MissingCoreInfo>,
    manifestError: String?,
    onDownload: (selected: List<CoreID>, unselected: List<CoreID>) -> Unit,
    onLater: () -> Unit,
    onRetryManifest: () -> Unit,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val inputModeManager = LocalInputModeManager.current
    val isCompactHeight = configuration.screenHeightDp < 500
    val isAmoled = LocalAmoledBlack.current
    val maxDialogWidth = if (isCompactHeight) 560.dp else 420.dp
    val maxDialogHeight = (configuration.screenHeightDp * (if (isCompactHeight) 0.90f else 0.80f)).dp
    val containerColor = AlertDialogDefaults.containerColor
    val fadeColor = MaterialTheme.colorScheme.surfaceContainerLow
    val scrollbarColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    val scrollState = rememberScrollState()
    val coreNamesKey = remember(missingCores) { missingCores.map { it.coreID.coreName } }
    var selectedCoreNames by remember(coreNamesKey) { mutableStateOf(coreNamesKey.toSet()) }

    val selectedCores =
        remember(missingCores, selectedCoreNames) {
            missingCores.filter { it.coreID.coreName in selectedCoreNames }
        }
    val totalBytes = remember(selectedCores) { selectedCores.sumOf { it.downloadSizeBytes } }
    val hasAnyKnownSize = remember(missingCores) { missingCores.any { it.downloadSizeBytes > 0L } }
    val allSelected = selectedCores.size == missingCores.size && missingCores.isNotEmpty()
    val hasToggleRow = missingCores.size > 1

    val downloadFocus = remember { FocusRequester() }
    val laterFocus = remember { FocusRequester() }
    val selectToggleFocus = remember { FocusRequester() }
    val firstRowFocus = remember { FocusRequester() }
    val actionTargetFocus = if (selectedCores.isNotEmpty()) downloadFocus else laterFocus
    val topListFocus = if (hasToggleRow) selectToggleFocus else firstRowFocus

    LaunchedEffect(Unit) {
        runCatching { downloadFocus.requestFocus() }
    }

    LemuroidDialog(
        onDismissRequest = {},
        properties =
            DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
            ),
    ) {
        Surface(
            modifier =
                Modifier
                    .padding(horizontal = if (isCompactHeight) 24.dp else 20.dp, vertical = 12.dp)
                    .widthIn(max = maxDialogWidth)
                    .fillMaxWidth()
                    .heightIn(max = maxDialogHeight),
            shape = RoundedCornerShape(24.dp),
            color = containerColor,
            tonalElevation = if (isAmoled) 0.dp else AlertDialogDefaults.TonalElevation,
            border = amoledOverlayBorder(),
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(
                            start = if (isCompactHeight) 18.dp else 20.dp,
                            end = if (isCompactHeight) 18.dp else 20.dp,
                            top = if (isCompactHeight) 14.dp else 20.dp,
                            bottom = if (isCompactHeight) 10.dp else 14.dp,
                        ),
                verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 8.dp else 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        modifier = Modifier.size(if (isCompactHeight) 36.dp else 40.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.CloudDownload,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(if (isCompactHeight) 20.dp else 22.dp),
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 0.dp else 2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.missing_cores_dialog_title),
                            style = if (isCompactHeight) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(R.string.missing_cores_dialog_message),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (hasToggleRow) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text =
                                stringResource(
                                    R.string.missing_cores_dialog_selected_count,
                                    selectedCores.size,
                                    missingCores.size,
                                ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Box(
                            modifier =
                                Modifier
                                    .focusRequester(selectToggleFocus)
                                    .focusProperties {
                                        up = actionTargetFocus
                                        down = firstRowFocus
                                    }
                                    .lemuroidFocusPopOut(
                                        focusedScale = 1.05f,
                                        focusedElevation = 0.dp,
                                        shape = RoundedCornerShape(8.dp),
                                    )
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        selectedCoreNames =
                                            if (allSelected) emptySet() else coreNamesKey.toSet()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text =
                                    stringResource(
                                        if (allSelected) {
                                            R.string.missing_cores_dialog_clear
                                        } else {
                                            R.string.missing_cores_dialog_select_all
                                        },
                                    ),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(scrollState)
                                    .drawWithContent {
                                        drawContent()
                                        if (scrollState.maxValue > 0) {
                                            val viewportHeight = size.height
                                            val contentHeight = viewportHeight + scrollState.maxValue
                                            val thumbHeight =
                                                (viewportHeight * (viewportHeight / contentHeight))
                                                    .coerceAtLeast(24.dp.toPx())
                                            val scrollFraction =
                                                scrollState.value.toFloat() / scrollState.maxValue.toFloat()
                                            val thumbOffsetY =
                                                scrollFraction * (viewportHeight - thumbHeight)
                                            val barWidth = 3.dp.toPx()
                                            val barPadding = 3.dp.toPx()
                                            drawRoundRect(
                                                color = scrollbarColor,
                                                topLeft = Offset(size.width - barWidth - barPadding, thumbOffsetY),
                                                size = Size(barWidth, thumbHeight),
                                                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                                            )
                                        }
                                    },
                        ) {
                            missingCores.forEachIndexed { index, info ->
                                val coreName = info.coreID.coreName
                                val checked = coreName in selectedCoreNames
                                val systemsLabel =
                                    info.systems.joinToString(", ") { context.getString(it.titleResId) }
                                val sizeLabel =
                                    if (info.downloadSizeBytes > 0L) {
                                        Formatter.formatShortFileSize(context, info.downloadSizeBytes)
                                    } else {
                                        null
                                    }
                                var rowFocused by remember { mutableStateOf(false) }
                                val showRowFocus = rowFocused && inputModeManager.inputMode != InputMode.Touch
                                val rowShape = RoundedCornerShape(10.dp)

                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                            .then(
                                                if (index == 0) {
                                                    Modifier.focusRequester(firstRowFocus)
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .focusProperties {
                                                right = actionTargetFocus
                                                if (index == 0 && !hasToggleRow) {
                                                    up = actionTargetFocus
                                                }
                                            }
                                            .onFocusChanged { rowFocused = it.hasFocus }
                                            .clip(rowShape)
                                            .then(
                                                if (showRowFocus) {
                                                    Modifier
                                                        .background(
                                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                                            rowShape,
                                                        )
                                                        .border(2.dp, MaterialTheme.colorScheme.primary, rowShape)
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .clickable {
                                                selectedCoreNames =
                                                    if (checked) {
                                                        selectedCoreNames - coreName
                                                    } else {
                                                        selectedCoreNames + coreName
                                                    }
                                            }
                                            .padding(
                                                start = 6.dp,
                                                end = 10.dp,
                                                top = if (isCompactHeight) 6.dp else 8.dp,
                                                bottom = if (isCompactHeight) 6.dp else 8.dp,
                                            ),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = null,
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(1.dp),
                                    ) {
                                        Text(
                                            text = info.displayName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (systemsLabel.isNotBlank()) {
                                            Text(
                                                text = systemsLabel,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    if (sizeLabel != null) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                        ) {
                                            Text(
                                                text = sizeLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            )
                                        }
                                    }
                                }
                                if (index < missingCores.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 52.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                    )
                                }
                            }
                        }

                        if (scrollState.canScrollBackward) {
                            Box(
                                modifier =
                                    Modifier
                                        .align(Alignment.TopCenter)
                                        .fillMaxWidth()
                                        .height(14.dp)
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(fadeColor.copy(alpha = 0.9f), Color.Transparent),
                                            ),
                                        ),
                            )
                        }

                        if (scrollState.canScrollForward) {
                            Box(
                                modifier =
                                    Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(22.dp)
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(Color.Transparent, fadeColor.copy(alpha = 0.92f)),
                                            ),
                                        ),
                            )
                        }
                    }
                }

                if (manifestError != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = manifestError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f).padding(end = 4.dp),
                            )
                            FocusRingPill {
                                TextButton(
                                    onClick = onRetryManifest,
                                    shape = CircleShape,
                                    modifier = Modifier.height(40.dp),
                                ) {
                                    Text(text = stringResource(R.string.retry))
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                    ) {
                        if (hasAnyKnownSize && totalBytes > 0L) {
                            Text(
                                text = stringResource(R.string.missing_cores_dialog_total_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = Formatter.formatShortFileSize(context, totalBytes),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FocusRingPill {
                            TextButton(
                                onClick = onLater,
                                shape = CircleShape,
                                modifier =
                                    Modifier
                                        .height(40.dp)
                                        .focusRequester(laterFocus)
                                        .focusProperties { down = topListFocus },
                            ) {
                                Text(text = stringResource(R.string.missing_cores_dialog_action_later))
                            }
                        }
                        FocusRingPill(enabled = selectedCores.isNotEmpty()) {
                            Button(
                                enabled = selectedCores.isNotEmpty(),
                                shape = CircleShape,
                                onClick = {
                                    val selected = selectedCores.map { it.coreID }
                                    val unselected = missingCores.filter { it.coreID.coreName !in selectedCoreNames }.map { it.coreID }
                                    onDownload(selected, unselected)
                                },
                                modifier =
                                    Modifier
                                        .height(40.dp)
                                        .focusRequester(downloadFocus)
                                        .focusProperties { down = topListFocus },
                            ) {
                                Text(text = stringResource(R.string.missing_cores_dialog_action_download))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FocusRingPill(
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    var hasFocus by remember { mutableStateOf(false) }
    val inputModeManager = LocalInputModeManager.current
    val showRing = enabled && hasFocus && inputModeManager.inputMode != InputMode.Touch
    Box(
        modifier =
            Modifier
                .onFocusChanged { hasFocus = it.hasFocus }
                .then(
                    if (showRing) {
                        Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                    } else {
                        Modifier
                    },
                )
                .padding(3.dp),
    ) {
        content()
    }
}

@Composable
fun CoreDownloadFailuresDialog(
    failures: List<CoreDownloadFailure>,
    onRetry: (List<CoreID>) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val listMaxHeightDp = remember(screenHeightDp) { (screenHeightDp * 0.36f).coerceIn(120f, 280f).dp }
    val scrollState = rememberScrollState()

    LemuroidAlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(horizontal = 20.dp).widthIn(max = 420.dp).fillMaxWidth(),
        icon = {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )
        },
        title = {
            Text(text = stringResource(R.string.core_download_failed_title))
        },
        text = {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = listMaxHeightDp)
                        .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                failures.forEach { failure ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = failure.coreID.coreDisplayName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = CoreDownloadMessages.messageForError(context, failure.error),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.close))
            }
        },
        confirmButton = {
            Button(
                onClick = { onRetry(failures.map { it.coreID }) },
            ) {
                Text(text = stringResource(R.string.retry))
            }
        },
    )
}
