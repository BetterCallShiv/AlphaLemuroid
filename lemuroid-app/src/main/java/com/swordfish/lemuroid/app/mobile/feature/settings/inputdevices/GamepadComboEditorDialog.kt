package com.swordfish.lemuroid.app.mobile.feature.settings.inputdevices

import android.app.Activity
import android.content.Intent
import android.view.InputDevice
import android.view.KeyEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.input.GamePadComboBindingActivity
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.app.shared.input.ComboBindingUpdater
import com.swordfish.lemuroid.app.shared.input.GamepadComboMapping
import com.swordfish.lemuroid.app.shared.input.GamepadComboTriggerMode
import com.swordfish.lemuroid.app.shared.input.InputKey
import com.swordfish.touchinput.radial.settings.MAX_COMBO_CUSTOM_LABEL_LENGTH
import com.swordfish.touchinput.radial.settings.MAX_COMBO_MEMBER_KEYS
import com.swordfish.touchinput.radial.settings.TouchControllerID
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager.Companion.TURBO_SPEED_MAX
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager.Companion.TURBO_SPEED_MIN
import com.swordfish.touchinput.radial.settings.minMemberKeysForCombo
import com.swordfish.touchinput.radial.settings.turboRateHz
import java.util.Locale
import java.util.UUID
import com.swordfish.touchinput.controller.R as TouchR

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GamepadComboEditorDialog(
    device: InputDevice,
    initialCombo: GamepadComboMapping?,
    hudTemplates: List<TouchControllerSettingsManager.SavedHudComboTemplate>,
    onDismiss: () -> Unit,
    onDelete: ((String) -> Unit)? = null,
    onConfirm: (mapping: GamepadComboMapping, clearConflicts: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val comboId =
        rememberSaveable(initialCombo?.id) {
            initialCombo?.id ?: "pad_combo_${UUID.randomUUID().toString().take(8)}"
        }
    var selectedKeys by rememberSaveable(comboId) {
        mutableStateOf(
            initialCombo?.outputKeyCodes
                ?.mapNotNull(GamepadComboMapping::normalizeGamepadOutputKeyCode)
                ?.distinct()
                ?: listOf(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B),
        )
    }
    var triggerModeName by rememberSaveable(comboId) {
        mutableStateOf((initialCombo?.triggerMode ?: GamepadComboTriggerMode.HOLD).name)
    }
    var turboEnabled by rememberSaveable(comboId) {
        mutableStateOf(initialCombo?.turboEnabled ?: false)
    }
    var turboSpeed by rememberSaveable(comboId) {
        mutableFloatStateOf(
            TouchControllerSettingsManager.quantizeTurboSpeed(
                initialCombo?.turboSpeed ?: TouchControllerSettingsManager.DEFAULT_TURBO_SPEED,
            ),
        )
    }
    var customLabel by rememberSaveable(comboId) {
        mutableStateOf(initialCombo?.customLabel.orEmpty())
    }
    var boundKeyCode by rememberSaveable(comboId) {
        mutableIntStateOf(initialCombo?.inputKeyCode ?: KeyEvent.KEYCODE_UNKNOWN)
    }
    var pendingClearConflicts by rememberSaveable(comboId) {
        mutableStateOf(false)
    }
    var showMoreOutputs by rememberSaveable(comboId) {
        mutableStateOf(
            initialCombo?.outputKeyCodes?.any {
                GamepadComboMapping.normalizeGamepadOutputKeyCode(it) in GamepadComboMapping.SECONDARY_OUTPUT_KEY_CODES
            } == true,
        )
    }
    var showHudImportPicker by remember { mutableStateOf(false) }

    val triggerMode =
        GamepadComboTriggerMode.entries.firstOrNull { it.name == triggerModeName } ?: GamepadComboTriggerMode.HOLD
    val minKeys = minMemberKeysForCombo(turboEnabled)
    val canConfirm = selectedKeys.size in minKeys..MAX_COMBO_MEMBER_KEYS

    val previewMapping =
        remember(comboId, boundKeyCode, selectedKeys, triggerMode, turboEnabled, turboSpeed, customLabel) {
            GamepadComboMapping(
                id = comboId,
                inputKeyCode = boundKeyCode,
                outputKeyCodes = selectedKeys,
                triggerMode = triggerMode,
                turboEnabled = turboEnabled,
                turboSpeed = turboSpeed,
                customLabel = customLabel,
            ).sanitized()
        }

    val previewBadgeText =
        remember(previewMapping) {
            val clean = previewMapping.customLabel
            if (!clean.isNullOrEmpty()) {
                clean
            } else {
                previewMapping.outputKeyCodes.take(2).joinToString("+") {
                    GamepadComboMapping.formatGamepadComboOutputLabel(it)
                }.ifEmpty { "+" }
            }
        }

    val keyBindingLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { activityResult ->
            if (activityResult.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
            val data = activityResult.data ?: return@rememberLauncherForActivityResult
            val capturedKey = data.getIntExtra(ComboBindingUpdater.RESULT_INPUT_KEY_CODE, KeyEvent.KEYCODE_UNKNOWN)
            val clearConflicts = data.getBooleanExtra(ComboBindingUpdater.RESULT_CLEAR_CONFLICTS, false)
            boundKeyCode = capturedKey
            pendingClearConflicts = clearConflicts
        }

    val launchCapture = {
        val intent =
            Intent(context, GamePadComboBindingActivity::class.java).apply {
                putExtra(ComboBindingUpdater.REQUEST_DEVICE, device)
                putExtra(ComboBindingUpdater.REQUEST_COMBO_ID, comboId)
                putExtra(ComboBindingUpdater.REQUEST_COMBO_TITLE, previewMapping.displayTitle())
            }
        keyBindingLauncher.launch(intent)
    }

    val toggleOutputKey: (Int) -> Unit = { keyCode ->
        selectedKeys =
            if (keyCode in selectedKeys) {
                selectedKeys.filterNot { it == keyCode }
            } else if (selectedKeys.size < MAX_COMBO_MEMBER_KEYS) {
                selectedKeys + keyCode
            } else {
                selectedKeys
            }
    }

    LemuroidAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = previewBadgeText,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text =
                            stringResource(
                                if (initialCombo != null) {
                                    TouchR.string.touch_hud_editor_combo_edit_title
                                } else {
                                    TouchR.string.touch_hud_editor_combo_create_title
                                },
                            ),
                    )
                    Text(
                        text =
                            stringResource(
                                if (turboEnabled) {
                                    TouchR.string.touch_hud_editor_combo_turbo_buttons_hint
                                } else {
                                    TouchR.string.touch_hud_editor_combo_buttons_hint
                                },
                            ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        text = {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (hudTemplates.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { showHudImportPicker = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.gamepad_combo_import_hud),
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }

                Text(
                    text = stringResource(TouchR.string.touch_hud_editor_combo_primary_section),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    GamepadComboMapping.PRIMARY_OUTPUT_KEY_CODES.forEach { keyCode ->
                        val selected = keyCode in selectedKeys
                        val enabled = selected || selectedKeys.size < MAX_COMBO_MEMBER_KEYS
                        ComboOutputChip(
                            label = GamepadComboMapping.formatGamepadComboOutputLabel(keyCode),
                            selected = selected,
                            enabled = enabled,
                            onClick = { toggleOutputKey(keyCode) },
                        )
                    }
                }

                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { showMoreOutputs = !showMoreOutputs }
                            .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(TouchR.string.touch_hud_editor_combo_more_section),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = if (showMoreOutputs) "−" else "+",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                if (showMoreOutputs) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        GamepadComboMapping.SECONDARY_OUTPUT_KEY_CODES.forEach { keyCode ->
                            val selected = keyCode in selectedKeys
                            val enabled = selected || selectedKeys.size < MAX_COMBO_MEMBER_KEYS
                            ComboOutputChip(
                                label = GamepadComboMapping.formatGamepadComboOutputLabel(keyCode),
                                selected = selected,
                                enabled = enabled,
                                onClick = { toggleOutputKey(keyCode) },
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(TouchR.string.touch_hud_editor_combo_trigger_mode),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = triggerMode == GamepadComboTriggerMode.HOLD,
                            onClick = { triggerModeName = GamepadComboTriggerMode.HOLD.name },
                            label = { Text(text = stringResource(TouchR.string.touch_hud_editor_combo_mode_hold)) },
                        )
                        FilterChip(
                            selected = triggerMode == GamepadComboTriggerMode.TOGGLE,
                            onClick = { triggerModeName = GamepadComboTriggerMode.TOGGLE.name },
                            label = { Text(text = stringResource(TouchR.string.touch_hud_editor_combo_mode_toggle)) },
                        )
                    }
                }

                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { turboEnabled = !turboEnabled }
                            .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(TouchR.string.touch_hud_editor_combo_turbo_rapid_fire),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Switch(
                        checked = turboEnabled,
                        onCheckedChange = { turboEnabled = it },
                    )
                }

                if (turboEnabled) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(TouchR.string.touch_hud_editor_combo_turbo_speed),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text =
                                    stringResource(
                                        TouchR.string.touch_hud_editor_combo_turbo_rate_taps_per_sec,
                                        turboRateHz(turboSpeed),
                                    ),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Slider(
                            value = turboSpeed,
                            onValueChange = { turboSpeed = TouchControllerSettingsManager.quantizeTurboSpeed(it) },
                            valueRange = TURBO_SPEED_MIN..TURBO_SPEED_MAX,
                            steps = 3,
                        )
                    }
                }

                OutlinedTextField(
                    value = customLabel,
                    onValueChange = { value -> customLabel = value.take(MAX_COMBO_CUSTOM_LABEL_LENGTH) },
                    singleLine = true,
                    label = { Text(text = stringResource(TouchR.string.touch_hud_editor_combo_custom_label)) },
                    modifier = Modifier.fillMaxWidth(),
                )

                Surface(
                    onClick = launchCapture,
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Gamepad,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.gamepad_combo_bind_button),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text =
                                    if (boundKeyCode != KeyEvent.KEYCODE_UNKNOWN) {
                                        InputKey(boundKeyCode).displayName()
                                    } else {
                                        stringResource(R.string.gamepad_combo_tap_to_bind)
                                    },
                                style = MaterialTheme.typography.bodySmall,
                                color =
                                    if (boundKeyCode != KeyEvent.KEYCODE_UNKNOWN) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                            )
                        }
                    }
                }

                if (initialCombo != null && onDelete != null) {
                    TextButton(
                        onClick = { onDelete(initialCombo.id) },
                        modifier = Modifier.align(Alignment.Start),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(TouchR.string.touch_hud_editor_combo_delete),
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(android.R.string.cancel))
            }
        },
        confirmButton = {
            TextButton(
                enabled = canConfirm,
                onClick = { onConfirm(previewMapping, pendingClearConflicts) },
            ) {
                Text(
                    text =
                        stringResource(
                            if (initialCombo != null) {
                                android.R.string.ok
                            } else {
                                TouchR.string.touch_hud_editor_combo_add_action
                            },
                        ),
                )
            }
        },
    )

    if (showHudImportPicker) {
        HudComboImportDialog(
            templates = hudTemplates,
            onDismiss = { showHudImportPicker = false },
            onSelect = { template ->
                val normalized =
                    GamepadComboMapping.normalizeGamepadComboOutputKeys(
                        template.config.memberKeys,
                        template.config.isTurboEnabled,
                    )
                if (normalized.isNotEmpty()) {
                    selectedKeys = normalized
                    triggerModeName =
                        if (template.config.effectiveTriggerMode ==
                            TouchControllerSettingsManager.HudComboHoldMode.TOGGLE
                        ) {
                            GamepadComboTriggerMode.TOGGLE.name
                        } else {
                            GamepadComboTriggerMode.HOLD.name
                        }
                    turboEnabled = template.config.isTurboEnabled
                    turboSpeed = TouchControllerSettingsManager.quantizeTurboSpeed(template.config.turboSpeed)
                    customLabel = template.config.customLabel.orEmpty().take(MAX_COMBO_CUSTOM_LABEL_LENGTH)
                    if (normalized.any { it in GamepadComboMapping.SECONDARY_OUTPUT_KEY_CODES }) {
                        showMoreOutputs = true
                    }
                }
                showHudImportPicker = false
            },
        )
    }
}

@Composable
private fun ComboOutputChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        colors =
            FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            )
        },
    )
}

@Composable
private fun HudComboImportDialog(
    templates: List<TouchControllerSettingsManager.SavedHudComboTemplate>,
    onDismiss: () -> Unit,
    onSelect: (TouchControllerSettingsManager.SavedHudComboTemplate) -> Unit,
) {
    LemuroidAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.gamepad_combo_import_title)) },
        text = {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                templates.forEach { template ->
                    val normalizedKeys =
                        GamepadComboMapping.normalizeGamepadComboOutputKeys(
                            template.config.memberKeys,
                            template.config.isTurboEnabled,
                        )
                    val preview =
                        GamepadComboMapping(
                            id = template.config.id,
                            outputKeyCodes = normalizedKeys,
                            triggerMode =
                                if (template.config.effectiveTriggerMode ==
                                    TouchControllerSettingsManager.HudComboHoldMode.TOGGLE
                                ) {
                                    GamepadComboTriggerMode.TOGGLE
                                } else {
                                    GamepadComboTriggerMode.HOLD
                                },
                            turboEnabled = template.config.isTurboEnabled,
                            turboSpeed = template.config.turboSpeed,
                            customLabel = template.config.customLabel,
                        )
                    Surface(
                        onClick = { onSelect(template) },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Text(
                                text = preview.displayTitle(),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = formatControllerIdLabel(template.controllerId),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(android.R.string.cancel))
            }
        },
    )
}

private fun formatControllerIdLabel(controllerId: TouchControllerID): String =
    controllerId.name
        .split('_')
        .joinToString(" ") { part ->
            when (part) {
                "PSX", "PSP", "N64", "NES", "SNES", "GBA", "GB",
                "SMS", "GG", "PCE", "NGP", "DOS", "VB", "MSX", "WS",
                -> part
                "GAMECUBE" -> "GameCube"
                "PSVITA" -> "PS Vita"
                "PS2" -> "PlayStation 2"
                "J2ME" -> part
                else -> part.lowercase(Locale.ENGLISH).replaceFirstChar { it.titlecase(Locale.ENGLISH) }
            }
        }
