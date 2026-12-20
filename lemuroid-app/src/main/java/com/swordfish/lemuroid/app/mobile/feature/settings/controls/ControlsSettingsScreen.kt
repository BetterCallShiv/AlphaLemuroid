package com.swordfish.lemuroid.app.mobile.feature.settings.controls

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.main.MainRoute
import com.swordfish.lemuroid.app.mobile.feature.main.navigateToRoute
import com.swordfish.lemuroid.app.mobile.feature.settings.search.SettingsSearchIds
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsList
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsMenuLink
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsPage
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSwitch
import com.swordfish.lemuroid.app.utils.android.settings.booleanPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.indexPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.settingsHighlightTarget
import com.swordfish.lemuroid.app.utils.android.stringListResource

@Composable
fun ControlsSettingsScreen(
    modifier: Modifier = Modifier,
    navController: NavController,
    highlightKey: String? = null,
) {
    LemuroidSettingsPage(modifier = modifier) {
        LemuroidCardSettingsGroup(
            title = { Text(text = stringResource(id = R.string.settings_group_touch_controls)) },
        ) {
            LemuroidSettingsList(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.TOUCH_HUD_STYLE, highlightKey),
                state =
                    indexPreferenceState(
                        R.string.pref_key_touch_hud_style,
                        "default",
                        stringListResource(R.array.pref_key_touch_hud_style_values),
                    ),
                title = {
                    Text(text = stringResource(id = R.string.settings_title_touch_hud_style))
                },
                items = stringListResource(R.array.pref_key_touch_hud_style_display_names),
            )
            LemuroidSettingsList(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.HAPTIC_FEEDBACK, highlightKey),
                state =
                    indexPreferenceState(
                        R.string.pref_key_haptic_feedback_mode,
                        "press",
                        stringListResource(R.array.pref_key_haptic_feedback_mode_values),
                    ),
                title = {
                    Text(text = stringResource(id = R.string.settings_title_enable_touch_feedback))
                },
                items = stringListResource(R.array.pref_key_haptic_feedback_mode_display_names),
            )
            LemuroidSettingsSwitch(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.HIDE_SCREENSHOT_BUTTON, highlightKey),
                state = booleanPreferenceState(R.string.pref_key_hide_screenshot_button, false),
                title = {
                    Text(text = stringResource(id = R.string.settings_title_hide_screenshot_button))
                },
                subtitle = {
                    Text(text = stringResource(id = R.string.settings_description_hide_screenshot_button))
                },
            )
            LemuroidSettingsSwitch(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.BEAN_LR_BUTTONS, highlightKey),
                state = booleanPreferenceState(R.string.pref_key_bean_lr_buttons, false),
                title = {
                    Text(text = stringResource(id = R.string.settings_title_bean_lr_buttons))
                },
                subtitle = {
                    Text(text = stringResource(id = R.string.settings_description_bean_lr_buttons))
                },
            )
            LemuroidSettingsSwitch(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.PSX_LEFT_JOYSTICK, highlightKey),
                state = booleanPreferenceState(R.string.pref_key_psx_left_joystick, false),
                title = {
                    Text(text = stringResource(id = R.string.settings_title_psx_left_joystick))
                },
            )
            LemuroidSettingsSwitch(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.SWAP_3DS_DPAD_JOYSTICK, highlightKey),
                state = booleanPreferenceState(R.string.pref_key_swap_3ds_dpad_joystick, false),
                title = {
                    Text(text = stringResource(id = R.string.settings_title_swap_3ds_dpad_joystick))
                },
            )
            LemuroidSettingsMenuLink(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.OVERLAYS, highlightKey),
                title = { Text(text = stringResource(id = R.string.settings_title_overlays)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_overlays)) },
                onClick = { navController.navigateToRoute(MainRoute.SETTINGS_OVERLAYS) },
            )
        }

        LemuroidCardSettingsGroup(
            title = { Text(text = stringResource(id = R.string.settings_group_controllers_devices)) },
        ) {
            LemuroidSettingsMenuLink(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.GAMEPAD_INPUT, highlightKey),
                title = { Text(text = stringResource(id = R.string.settings_title_gamepad_settings)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_gamepad_settings)) },
                onClick = { navController.navigateToRoute(MainRoute.SETTINGS_INPUT_DEVICES) },
            )
        }
    }
}
