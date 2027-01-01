package com.swordfish.lemuroid.app.mobile.feature.settings.inputdevices

import android.content.Intent
import android.view.InputDevice
import android.view.KeyEvent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.input.GamePadBindingActivity
import com.swordfish.lemuroid.app.mobile.feature.input.GamePadShortcutBindingActivity
import com.swordfish.lemuroid.app.mobile.feature.settings.search.SettingsSearchIds
import com.swordfish.lemuroid.app.mobile.shared.controller.ControllerInputMath
import com.swordfish.lemuroid.app.mobile.shared.controller.ControllerScrollStickMode
import com.swordfish.lemuroid.app.shared.input.GamepadComboMapping
import com.swordfish.lemuroid.app.shared.input.InputBindingUpdater
import com.swordfish.lemuroid.app.shared.input.InputKey
import com.swordfish.lemuroid.app.shared.input.JavaPhoneKeys
import com.swordfish.lemuroid.app.shared.input.ShortcutBindingUpdater
import com.swordfish.lemuroid.app.shared.input.hasGamePadSignal
import com.swordfish.lemuroid.app.shared.input.lemuroiddevice.getLemuroidInputDevice
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsList
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsMenuLink
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsPage
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSwitch
import com.swordfish.lemuroid.app.utils.android.settings.booleanPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.indexPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.settingsHighlightTarget
import com.swordfish.lemuroid.app.utils.android.stringListResource

private sealed interface ComboEditorTarget {
    val device: InputDevice

    data class Create(override val device: InputDevice) : ComboEditorTarget

    data class Edit(
        override val device: InputDevice,
        val combo: GamepadComboMapping,
    ) : ComboEditorTarget
}

@Composable
fun InputDevicesSettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: InputDevicesSettingsViewModel,
    highlightKey: String? = null,
) {
    val state =
        viewModel.uiState
            .collectAsState(InputDevicesSettingsViewModel.State())
            .value
    val hudTemplates by viewModel.hudComboTemplates.collectAsState()
    var comboEditorTarget by remember { mutableStateOf<ComboEditorTarget?>(null) }

    LemuroidSettingsPage(modifier = modifier.fillMaxSize()) {
        EnabledDeviceCategory(state)
        state.bindings.forEach { (device, bindings) ->
            DeviceBindingCategory(
                device = device,
                bindings = bindings,
            )
        }
        state.bindings.forEach { (device, bindings) ->
            if (ControllerInputMath.isGamepadOrJoystick(device.sources) || device.hasGamePadSignal()) {
                JavaPhoneKeysCategory(device, bindings)
            }
        }
        state.bindings.forEach { (device, bindings) ->
            if (ControllerInputMath.isGamepadOrJoystick(device.sources) || device.hasGamePadSignal()) {
                GamepadCombosCategory(
                    device = device,
                    combos = bindings.combos,
                    onAddCombo = {
                        viewModel.refreshHudComboTemplates()
                        comboEditorTarget = ComboEditorTarget.Create(device)
                    },
                    onEditCombo = { combo ->
                        viewModel.refreshHudComboTemplates()
                        comboEditorTarget = ComboEditorTarget.Edit(device, combo)
                    },
                )
            }
        }
        state.bindings.forEach { (device, bindings) ->
            if (bindings.uiShortcuts.isNotEmpty()) {
                UiNavigationBindingsCategory(device, bindings)
            }
        }
        GeneralOptionsCategory(viewModel, highlightKey.takeIf { state.isLoaded })
    }

    comboEditorTarget?.let { target ->
        GamepadComboEditorDialog(
            device = target.device,
            initialCombo = (target as? ComboEditorTarget.Edit)?.combo,
            hudTemplates = hudTemplates,
            onDismiss = { comboEditorTarget = null },
            onDelete = { comboId ->
                viewModel.deleteComboMapping(target.device, comboId)
                comboEditorTarget = null
            },
            onConfirm = { mapping, clearConflicts ->
                viewModel.saveComboMapping(target.device, mapping, clearConflicts)
                comboEditorTarget = null
            },
        )
    }
}

@Composable
private fun DeviceBindingCategory(
    device: InputDevice,
    bindings: InputDevicesSettingsViewModel.BindingsView,
) {
    val context = LocalContext.current
    val customizableKeys = device.getLemuroidInputDevice().getCustomizableKeys()

    LemuroidCardSettingsGroup(title = { Text(text = device.name) }) {
        customizableKeys.forEach { retroKey ->
            val inputKey = bindings.keys[retroKey] ?: InputKey(KeyEvent.KEYCODE_UNKNOWN)

            LemuroidSettingsMenuLink(
                title = { Text(text = retroKey.displayName(LocalContext.current)) },
                subtitle = { Text(text = inputKey.displayName()) },
                onClick = {
                    val intent =
                        Intent(context, GamePadBindingActivity::class.java).apply {
                            putExtra(InputBindingUpdater.REQUEST_DEVICE, device)
                            putExtra(InputBindingUpdater.REQUEST_RETRO_KEY, retroKey.keyCode)
                        }
                    context.startActivity(intent)
                },
            )
        }

        if (bindings.shortcuts.isNotEmpty()) {
            Text(
                text = stringResource(R.string.section_in_game_shortcuts),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp),
            )
            bindings.shortcuts.forEach {
                DeviceShortcutBinding(
                    title = it.type.displayName(context),
                    subtitle = it.name.ifBlank { context.getString(R.string.none) },
                    onClick = {
                        val intent =
                            Intent(context, GamePadShortcutBindingActivity::class.java).apply {
                                putExtra(ShortcutBindingUpdater.REQUEST_DEVICE, device)
                                putExtra(ShortcutBindingUpdater.REQUEST_SHORTCUT_TYPE, it.type.name)
                            }
                        context.startActivity(intent)
                    },
                )
            }
        }
    }
}

@Composable
private fun JavaPhoneKeysCategory(
    device: InputDevice,
    bindings: InputDevicesSettingsViewModel.BindingsView,
) {
    val context = LocalContext.current
    LemuroidCardSettingsGroup(
        title = {
            Text(text = "${stringResource(R.string.section_java_phone_keys)} — ${device.name}")
        },
    ) {
        JavaPhoneKeys.ALL.forEach { phoneKey ->
            val inputKey = bindings.javaPhoneKeys[phoneKey] ?: InputKey(KeyEvent.KEYCODE_UNKNOWN)

            LemuroidSettingsMenuLink(
                title = { Text(text = JavaPhoneKeys.displayName(context, phoneKey)) },
                subtitle = { Text(text = inputKey.displayName()) },
                onClick = {
                    val intent =
                        Intent(context, GamePadBindingActivity::class.java).apply {
                            putExtra(InputBindingUpdater.REQUEST_DEVICE, device)
                            putExtra(InputBindingUpdater.REQUEST_RETRO_KEY, phoneKey.keyCode)
                            putExtra(InputBindingUpdater.REQUEST_JAVA_PHONE_KEY, true)
                        }
                    context.startActivity(intent)
                },
            )
        }
    }
}

@Composable
private fun GamepadCombosCategory(
    device: InputDevice,
    combos: List<GamepadComboMapping>,
    onAddCombo: () -> Unit,
    onEditCombo: (GamepadComboMapping) -> Unit,
) {
    LemuroidCardSettingsGroup(
        title = {
            Text(text = "${stringResource(R.string.section_gamepad_combos)} — ${device.name}")
        },
    ) {
        combos.forEach { combo ->
            LemuroidSettingsMenuLink(
                title = { Text(text = combo.displayTitle()) },
                subtitle = {
                    Text(
                        text =
                            if (combo.isBound) {
                                combo.inputKeyDisplayName()
                            } else {
                                stringResource(R.string.gamepad_combo_unassigned)
                            },
                    )
                },
                onClick = { onEditCombo(combo) },
            )
        }
        LemuroidSettingsMenuLink(
            icon = {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                )
            },
            title = { Text(text = stringResource(R.string.gamepad_combo_add)) },
            onClick = onAddCombo,
        )
    }
}

@Composable
private fun UiNavigationBindingsCategory(
    device: InputDevice,
    bindings: InputDevicesSettingsViewModel.BindingsView,
) {
    val context = LocalContext.current
    LemuroidCardSettingsGroup(
        title = {
            Text(text = "${stringResource(R.string.section_ui_navigation_shortcuts)} — ${device.name}")
        },
    ) {
        bindings.uiShortcuts.forEach { shortcut ->
            DeviceShortcutBinding(
                title = shortcut.type.displayName(context),
                subtitle = shortcut.name.ifBlank { context.getString(R.string.none) },
                onClick = {
                    val intent =
                        Intent(context, GamePadShortcutBindingActivity::class.java).apply {
                            putExtra(ShortcutBindingUpdater.REQUEST_DEVICE, device)
                            putExtra(ShortcutBindingUpdater.REQUEST_SHORTCUT_TYPE, shortcut.type.name)
                        }
                    context.startActivity(intent)
                },
            )
        }
    }
}

@Composable
private fun DeviceShortcutBinding(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    LemuroidSettingsMenuLink(
        title = { Text(text = title) },
        subtitle = { Text(text = subtitle) },
        onClick = onClick,
    )
}

@Composable
private fun EnabledDeviceCategory(state: InputDevicesSettingsViewModel.State) {
    LemuroidCardSettingsGroup(title = { Text(text = stringResource(R.string.settings_gamepad_category_enabled)) }) {
        state.devices.forEach { device ->
            LemuroidSettingsSwitch(
                state = booleanPreferenceState(key = device.key, default = device.enabledByDefault),
                title = { Text(text = device.name) },
            )
        }
    }
}

@Composable
private fun GeneralOptionsCategory(
    viewModel: InputDevicesSettingsViewModel,
    highlightKey: String?,
) {
    LemuroidCardSettingsGroup(title = { Text(text = stringResource(R.string.settings_gamepad_category_general)) }) {
        LemuroidSettingsList(
            state =
                indexPreferenceState(
                    R.string.pref_key_controller_scroll_stick,
                    ControllerScrollStickMode.RIGHT.prefValue,
                    stringListResource(R.array.pref_key_controller_scroll_stick_values),
                ),
            title = { Text(text = stringResource(R.string.settings_title_controller_scroll_stick)) },
            items = stringListResource(R.array.pref_key_controller_scroll_stick_display_names),
        )
        LemuroidSettingsSwitch(
            modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.SWAP_MENU_BUTTONS, highlightKey),
            state = booleanPreferenceState(R.string.pref_key_swap_menu_buttons, false),
            title = { Text(text = stringResource(R.string.settings_title_swap_menu_buttons)) },
            subtitle = { Text(text = stringResource(R.string.settings_description_swap_menu_buttons)) },
        )
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(R.string.settings_gamepad_title_reset_bindings)) },
            onClick = { viewModel.resetAllBindings() },
        )
    }
}
