package com.swordfish.lemuroid.app.mobile.feature.gamemenu

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Publish
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.settings.SettingsScope

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScopeSelector(
    selectedScope: SettingsScope,
    availableScopes: List<SettingsScope> = SettingsScope.entries,
    systemLabel: String,
    hasGameOverride: Boolean,
    hasSystemOverride: Boolean,
    statusLabel: String? = null,
    onSelectScope: (SettingsScope) -> Unit,
    onApplyToSystem: (() -> Unit)? = null,
    onApplyToGlobal: (() -> Unit)? = null,
    onClearScope: (() -> Unit)? = null,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                availableScopes.forEach { scopeOption ->
                    val label =
                        when (scopeOption) {
                            SettingsScope.GAME -> stringResource(R.string.profile_scope_game)
                            SettingsScope.SYSTEM -> systemLabel
                            SettingsScope.GLOBAL -> stringResource(R.string.profile_scope_global)
                        }
                    val showDot =
                        when (scopeOption) {
                            SettingsScope.GAME -> hasGameOverride
                            SettingsScope.SYSTEM -> hasSystemOverride
                            SettingsScope.GLOBAL -> false
                        }
                    val isSelected = selectedScope == scopeOption
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color =
                            if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                Color.Transparent
                            },
                        modifier =
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSelectScope(scopeOption) },
                    ) {
                        Row(
                            modifier =
                                Modifier.padding(
                                    horizontal = if (compact) 4.dp else 6.dp,
                                    vertical = if (compact) 6.dp else 7.dp,
                                ),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = label,
                                fontSize = if (compact) 11.sp else 12.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color =
                                    if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (showDot) {
                                Spacer(modifier = Modifier.size(if (compact) 3.dp else 4.dp))
                                Box(
                                    modifier =
                                        Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isSelected) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.primary
                                                },
                                            ),
                                )
                            }
                        }
                    }
                }
            }
        }

        val showActions = onApplyToSystem != null || onApplyToGlobal != null || onClearScope != null
        if (statusLabel != null || showActions) {
            if (statusLabel != null) {
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
            }
            if (showActions) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
                ) {
                    if (onApplyToSystem != null) {
                        ScopeActionButton(
                            label = stringResource(R.string.profile_apply_to_system, systemLabel),
                            isPromote = true,
                            compact = compact,
                            onClick = onApplyToSystem,
                        )
                    }
                    if (onApplyToGlobal != null) {
                        ScopeActionButton(
                            label = stringResource(R.string.profile_apply_to_global),
                            isPromote = true,
                            compact = compact,
                            onClick = onApplyToGlobal,
                        )
                    }
                    if (onClearScope != null) {
                        ScopeActionButton(
                            label = stringResource(R.string.profile_clear_overrides),
                            isPromote = false,
                            compact = compact,
                            onClick = onClearScope,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScopeActionButton(
    label: String,
    isPromote: Boolean,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        contentPadding = PaddingValues(horizontal = if (compact) 8.dp else 10.dp, vertical = 2.dp),
        modifier = Modifier.height(if (compact) 26.dp else 30.dp),
    ) {
        Icon(
            imageVector = if (isPromote) Icons.Outlined.Publish else Icons.Outlined.Clear,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
        )
        Spacer(modifier = Modifier.size(4.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
