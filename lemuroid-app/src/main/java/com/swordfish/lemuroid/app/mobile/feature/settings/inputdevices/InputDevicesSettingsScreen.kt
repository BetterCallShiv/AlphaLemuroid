package com.swordfish.lemuroid.app.mobile.feature.settings.inputdevices

import android.content.Intent
import android.view.InputDevice
import android.view.KeyEvent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.input.GamePadBindingActivity
import com.swordfish.lemuroid.app.mobile.feature.input.GamePadShortcutBindingActivity
import com.swordfish.lemuroid.app.shared.input.InputBindingUpdater
import com.swordfish.lemuroid.app.shared.input.InputKey
import com.swordfish.lemuroid.app.shared.input.ShortcutBindingUpdater
import com.swordfish.lemuroid.app.shared.input.lemuroiddevice.getLemuroidInputDevice
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsList
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsMenuLink
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsPage
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSwitch
import com.swordfish.lemuroid.app.utils.android.settings.booleanPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.indexPreferenceState
import com.swordfish.lemuroid.app.utils.android.stringListResource
import com.swordfish.lemuroid.app.mobile.shared.controller.ControllerScrollStickMode

@Composable
fun InputDevicesSettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: InputDevicesSettingsViewModel,
) {
    val state =
        viewModel.uiState
            .collectAsState(InputDevicesSettingsViewModel.State())
            .value

    LemuroidSettingsPage(modifier = modifier.fillMaxSize()) {
        EnabledDeviceCategory(state)
        state.bindings.forEach { (device, bindings) ->
            DeviceBindingCategory(device, bindings)
        }
        state.bindings.forEach { (device, bindings) ->
            if (bindings.uiShortcuts.isNotEmpty()) {
                UiNavigationBindingsCategory(device, bindings)
            }
        }
        GeneralOptionsCategory(viewModel)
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
                    title = it.type.displayName(),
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
                title = shortcut.type.displayName(),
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
private fun GeneralOptionsCategory(viewModel: InputDevicesSettingsViewModel) {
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
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(R.string.settings_gamepad_title_reset_bindings)) },
            onClick = { viewModel.resetAllBindings() },
        )
    }
}
