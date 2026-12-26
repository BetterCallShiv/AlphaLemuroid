package com.swordfish.lemuroid.app.mobile.feature.gamemenu.cheats

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidDialog
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LocalAmoledBlack
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.amoledOverlayBorder
import com.swordfish.lemuroid.lib.cheats.cht.CandidateStatus
import com.swordfish.lemuroid.lib.cheats.cht.ChtImportManager
import com.swordfish.lemuroid.lib.cheats.cht.ImportCandidate
import com.swordfish.lemuroid.lib.cheats.cht.ImportMode
import com.swordfish.lemuroid.lib.cheats.cht.ImportPreview

@Composable
fun ChtImportPreviewDialog(
    preview: ImportPreview,
    existingCheatsCount: Int,
    onDismiss: () -> Unit,
    onConfirmImport: (ImportMode, Set<Int>) -> Unit,
) {
    var selectedMode by remember { mutableStateOf(ImportMode.MERGE) }
    var showReplaceConfirmation by remember { mutableStateOf(false) }
    var filterQuery by remember(preview) { mutableStateOf("") }

    val stats =
        remember(preview) {
            var valid = 0
            var duplicates = 0
            var issues = 0
            for (candidate in preview.candidates) {
                when (candidate.status) {
                    CandidateStatus.VALID -> valid++
                    CandidateStatus.DUPLICATE -> duplicates++
                    CandidateStatus.UNSUPPORTED, CandidateStatus.INVALID -> issues++
                }
            }
            Triple(valid, duplicates, issues)
        }
    val (validCount, duplicateCount, issuesCount) = stats

    var showIssues by remember(preview) { mutableStateOf(validCount == 0 && duplicateCount == 0) }

    var selectedIndices by
        remember(preview) {
            mutableStateOf(
                preview.candidates
                    .mapIndexedNotNull { idx, c ->
                        if (c.status == CandidateStatus.VALID || c.status == CandidateStatus.DUPLICATE) idx else null
                    }.toSet(),
            )
        }

    val orderedCandidates =
        remember(preview) {
            preview.candidates
                .mapIndexed { idx, candidate -> idx to candidate }
                .sortedBy { (_, candidate) ->
                    when (candidate.status) {
                        CandidateStatus.VALID -> 0
                        CandidateStatus.DUPLICATE -> 1
                        CandidateStatus.UNSUPPORTED -> 2
                        CandidateStatus.INVALID -> 3
                    }
                }
        }

    val displayedCandidates =
        remember(orderedCandidates, filterQuery, showIssues) {
            val query = filterQuery.trim()
            orderedCandidates.filter { (_, candidate) ->
                val isIssue =
                    candidate.status == CandidateStatus.UNSUPPORTED ||
                        candidate.status == CandidateStatus.INVALID
                if (isIssue && !showIssues) {
                    false
                } else if (query.isEmpty()) {
                    true
                } else {
                    candidate.title.contains(query, ignoreCase = true) ||
                        candidate.code.contains(query, ignoreCase = true)
                }
            }
        }

    val toImportCount =
        remember(preview, selectedMode, selectedIndices) {
            ChtImportManager.filterImportableCandidates(preview, selectedMode, selectedIndices).size
        }

    val isAmoled = LocalAmoledBlack.current
    LemuroidDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier =
                Modifier
                    .fillMaxWidth(0.92f)
                    .heightIn(max = 640.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = if (isAmoled) 0.dp else 6.dp,
            border = amoledOverlayBorder(),
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.FileDownload,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.cheat_import),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = preview.systemId.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Text(
                    text = preview.fileName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                preview.versionMismatch?.let { mismatch ->
                    Text(
                        text = stringResource(R.string.cheat_import_other_version, mismatch.cheatsFor, mismatch.game),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                val showSearchInput = preview.candidates.size > 12
                val hasSelectable = validCount > 0 || (selectedMode == ImportMode.REPLACE && duplicateCount > 0)
                val chipCount = listOf(validCount > 0, duplicateCount > 0, issuesCount > 0).count { it }
                val inlineSelectionActions = hasSelectable && !showSearchInput && chipCount <= 2

                val onSelectAllFiltered = {
                    val filteredSelectable =
                        displayedCandidates.mapNotNull { (idx, c) ->
                            val selectable =
                                c.status == CandidateStatus.VALID ||
                                    (selectedMode == ImportMode.REPLACE && c.status == CandidateStatus.DUPLICATE)
                            if (selectable) idx else null
                        }
                    selectedIndices = selectedIndices + filteredSelectable
                }

                if (chipCount > 0 || inlineSelectionActions) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (validCount > 0) {
                            CompactStatChip(
                                label = stringResource(R.string.cheat_import_stat_valid, validCount),
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        if (duplicateCount > 0) {
                            CompactStatChip(
                                label = stringResource(R.string.cheat_import_stat_dups, duplicateCount),
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                        if (issuesCount > 0) {
                            CompactStatChip(
                                label = stringResource(R.string.cheat_import_stat_issues, issuesCount),
                                containerColor =
                                    if (showIssues) {
                                        MaterialTheme.colorScheme.errorContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    },
                                contentColor =
                                    if (showIssues) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                onClick =
                                    if (validCount > 0 || duplicateCount > 0) {
                                        { showIssues = !showIssues }
                                    } else {
                                        null
                                    },
                            )
                        }
                        if (inlineSelectionActions) {
                            Spacer(modifier = Modifier.weight(1f))
                            SelectionActionButtons(
                                onSelectAll = onSelectAllFiltered,
                                onClear = { selectedIndices = emptySet() },
                                canClear = selectedIndices.isNotEmpty(),
                            )
                        }
                    }
                }

                if (existingCheatsCount > 0) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            ModeSegment(
                                selected = selectedMode == ImportMode.MERGE,
                                label = stringResource(R.string.cheat_import_mode_merge),
                                onClick = { selectedMode = ImportMode.MERGE },
                                modifier = Modifier.weight(1f),
                            )
                            ModeSegment(
                                selected = selectedMode == ImportMode.REPLACE,
                                label = stringResource(R.string.cheat_import_mode_replace),
                                onClick = { selectedMode = ImportMode.REPLACE },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                if (showSearchInput || (hasSelectable && !inlineSelectionActions)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (showSearchInput) {
                            CompactSearchInput(
                                value = filterQuery,
                                onValueChange = { filterQuery = it },
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                        if (hasSelectable) {
                            SelectionActionButtons(
                                onSelectAll = onSelectAllFiltered,
                                onClear = { selectedIndices = emptySet() },
                                canClear = selectedIndices.isNotEmpty(),
                            )
                        }
                    }
                }

                Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                if (displayedCandidates.isEmpty()) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.cheat_search_online_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .heightIn(max = 380.dp),
                    ) {
                        items(displayedCandidates, key = { it.first }) { (idx, candidate) ->
                            val isSelectable =
                                candidate.status == CandidateStatus.VALID ||
                                    (selectedMode == ImportMode.REPLACE && candidate.status == CandidateStatus.DUPLICATE)
                            CandidateRowItem(
                                candidate = candidate,
                                isSelectable = isSelectable,
                                selected = isSelectable && idx in selectedIndices,
                                onToggle = {
                                    selectedIndices =
                                        if (idx in selectedIndices) {
                                            selectedIndices - idx
                                        } else {
                                            selectedIndices + idx
                                        }
                                },
                            )
                            Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(text = stringResource(R.string.cancel))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Button(
                        onClick = {
                            if (selectedMode == ImportMode.REPLACE && existingCheatsCount > 0) {
                                showReplaceConfirmation = true
                            } else {
                                onConfirmImport(selectedMode, selectedIndices)
                            }
                        },
                        enabled = toImportCount > 0,
                    ) {
                        Text(text = stringResource(R.string.cheat_import_action) + " ($toImportCount)")
                    }
                }
            }
        }
    }

    if (showReplaceConfirmation) {
        LemuroidAlertDialog(
            onDismissRequest = { showReplaceConfirmation = false },
            title = { Text(text = stringResource(R.string.cheat_import_confirm_replace_title)) },
            text = { Text(text = stringResource(R.string.cheat_import_confirm_replace_msg, existingCheatsCount)) },
            confirmButton = {
                Button(
                    onClick = {
                        showReplaceConfirmation = false
                        onConfirmImport(ImportMode.REPLACE, selectedIndices)
                    },
                ) {
                    Text(text = stringResource(R.string.cheat_import_mode_replace))
                }
            },
            dismissButton = {
                TextButton(onClick = { showReplaceConfirmation = false }) {
                    Text(text = stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun CompactStatChip(
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: (() -> Unit)? = null,
) {
    Surface(
        modifier =
            if (onClick != null) {
                Modifier.clickable(onClick = onClick)
            } else {
                Modifier
            },
        shape = RoundedCornerShape(6.dp),
        color = containerColor,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun ModeSegment(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.height(30.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color =
                    if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
            )
        }
    }
}

@Composable
private fun SelectionActionButtons(
    onSelectAll: () -> Unit,
    onClear: () -> Unit,
    canClear: Boolean,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        TextButton(
            onClick = onSelectAll,
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
            modifier = Modifier.height(30.dp),
        ) {
            Text(
                text = stringResource(R.string.cheat_import_select_all),
                style = MaterialTheme.typography.labelMedium,
            )
        }
        TextButton(
            onClick = onClear,
            enabled = canClear,
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
            modifier = Modifier.height(30.dp),
        ) {
            Text(
                text = stringResource(R.string.search_recent_clear),
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

@Composable
internal fun CompactSearchInput(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholderText: String = stringResource(R.string.title_search),
    enabled: Boolean = true,
) {
    Surface(
        modifier = modifier.height(36.dp),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholderText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    enabled = enabled,
                    singleLine = true,
                    textStyle =
                        MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (value.isNotEmpty() && enabled) {
                IconButton(
                    onClick = { onValueChange("") },
                    modifier = Modifier.size(24.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.search_recent_clear),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CandidateRowItem(
    candidate: ImportCandidate,
    isSelectable: Boolean,
    selected: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .then(
                    if (isSelectable) {
                        Modifier.clickable(onClick = onToggle)
                    } else {
                        Modifier
                    },
                ).padding(vertical = 6.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isSelectable) {
            Checkbox(
                checked = selected,
                onCheckedChange = null,
                modifier = Modifier.size(32.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = candidate.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (candidate.status != CandidateStatus.VALID) {
                    Spacer(modifier = Modifier.width(6.dp))
                    StatusTag(candidate.status)
                }
            }
            val parsedDesc = ChtImportManager.formatEntryDescription(candidate.entry)
            if (parsedDesc != null && candidate.status == CandidateStatus.VALID) {
                Text(
                    text = parsedDesc,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (candidate.code.isNotEmpty()) {
                Text(
                    text = candidate.code.replace('\n', ' '),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val reason = candidate.reason
            if (reason != null && candidate.status != CandidateStatus.VALID) {
                Text(
                    text = reason,
                    style = MaterialTheme.typography.labelSmall,
                    color =
                        when (candidate.status) {
                            CandidateStatus.DUPLICATE -> MaterialTheme.colorScheme.tertiary
                            CandidateStatus.UNSUPPORTED -> MaterialTheme.colorScheme.onSurfaceVariant
                            CandidateStatus.INVALID -> MaterialTheme.colorScheme.error
                            CandidateStatus.VALID -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun StatusTag(status: CandidateStatus) {
    val (label, containerColor, contentColor) =
        when (status) {
            CandidateStatus.VALID ->
                Triple(
                    stringResource(R.string.cheat_status_valid),
                    MaterialTheme.colorScheme.primaryContainer,
                    MaterialTheme.colorScheme.onPrimaryContainer,
                )
            CandidateStatus.DUPLICATE ->
                Triple(
                    stringResource(R.string.cheat_status_duplicate),
                    MaterialTheme.colorScheme.tertiaryContainer,
                    MaterialTheme.colorScheme.onTertiaryContainer,
                )
            CandidateStatus.UNSUPPORTED ->
                Triple(
                    stringResource(R.string.cheat_status_unsupported),
                    MaterialTheme.colorScheme.surfaceVariant,
                    MaterialTheme.colorScheme.onSurfaceVariant,
                )
            CandidateStatus.INVALID ->
                Triple(
                    stringResource(R.string.cheat_status_invalid),
                    MaterialTheme.colorScheme.errorContainer,
                    MaterialTheme.colorScheme.onErrorContainer,
                )
        }

    Text(
        text = label,
        color = contentColor,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        modifier =
            Modifier
                .background(containerColor, RoundedCornerShape(4.dp))
                .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}
