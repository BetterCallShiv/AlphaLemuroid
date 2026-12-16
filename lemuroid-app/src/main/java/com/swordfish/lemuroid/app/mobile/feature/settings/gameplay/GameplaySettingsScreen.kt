package com.swordfish.lemuroid.app.mobile.feature.settings.gameplay

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.settings.search.SettingsSearchIds
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsList
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsPage
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSwitch
import com.swordfish.lemuroid.app.utils.android.settings.booleanPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.indexPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.intIndexPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.settingsHighlightTarget
import com.swordfish.lemuroid.app.utils.android.stringListResource

@Composable
fun GameplaySettingsScreen(
    modifier: Modifier = Modifier,
    highlightKey: String? = null,
) {
    LemuroidSettingsPage(modifier = modifier) {
        LemuroidCardSettingsGroup(
            title = { Text(text = stringResource(id = R.string.settings_group_quick_play_speed)) },
        ) {
            LemuroidSettingsSwitch(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.AUTOSAVE, highlightKey),
                state = booleanPreferenceState(R.string.pref_key_autosave, true),
                title = { Text(text = stringResource(id = R.string.settings_title_enable_autosave)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_enable_autosave)) },
            )
            LemuroidSettingsSwitch(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.DIRECT_PLAY_ON_TAP, highlightKey),
                state = booleanPreferenceState(R.string.pref_key_direct_play_on_tap, false),
                title = { Text(text = stringResource(id = R.string.settings_title_direct_play_on_tap)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_direct_play_on_tap)) },
            )
            LemuroidSettingsSwitch(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.GRID_QUICK_PLAY, highlightKey),
                state = booleanPreferenceState(R.string.pref_key_grid_quick_play, false),
                title = { Text(text = stringResource(id = R.string.settings_title_grid_quick_play)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_grid_quick_play)) },
            )
            LemuroidSettingsSwitch(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.BACK_OPENS_MENU, highlightKey),
                state = booleanPreferenceState(R.string.pref_key_back_opens_menu, true),
                title = { Text(text = stringResource(id = R.string.settings_title_back_opens_menu)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_back_opens_menu)) },
            )
            LemuroidSettingsList(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.FAST_FORWARD_SPEED, highlightKey),
                state =
                    intIndexPreferenceState(
                        R.string.pref_key_fast_forward_speed,
                        2,
                        listOf(2, 3, 4, 5),
                    ),
                title = { Text(text = stringResource(id = R.string.settings_title_fast_forward_speed)) },
                items =
                    listOf(
                        stringResource(R.string.fast_forward_speed_2x),
                        stringResource(R.string.fast_forward_speed_3x),
                        stringResource(R.string.fast_forward_speed_4x),
                        stringResource(R.string.fast_forward_speed_5x),
                    ),
            )
        }

        val rewindEnabled = booleanPreferenceState(R.string.pref_key_rewind_enabled, false)
        LemuroidCardSettingsGroup(
            title = { Text(text = stringResource(id = R.string.settings_group_rewind)) },
        ) {
            LemuroidSettingsSwitch(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.REWIND_ENABLED, highlightKey),
                state = rewindEnabled,
                title = { Text(text = stringResource(id = R.string.settings_title_enable_rewind)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_enable_rewind)) },
            )
            LemuroidSettingsList(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.REWIND_MODE, highlightKey),
                enabled = rewindEnabled.value,
                state =
                    indexPreferenceState(
                        R.string.pref_key_rewind_mode,
                        "hold",
                        stringListResource(R.array.pref_key_rewind_mode_values),
                    ),
                title = { Text(text = stringResource(id = R.string.settings_title_rewind_mode)) },
                items = stringListResource(R.array.pref_key_rewind_mode_display_names),
            )
            LemuroidSettingsList(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.REWIND_SPEED, highlightKey),
                enabled = rewindEnabled.value,
                state =
                    indexPreferenceState(
                        R.string.pref_key_rewind_speed,
                        "1",
                        stringListResource(R.array.pref_key_rewind_speed_values),
                    ),
                title = { Text(text = stringResource(id = R.string.settings_title_rewind_speed)) },
                items = stringListResource(R.array.pref_key_rewind_speed_display_names),
            )
            LemuroidSettingsList(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.REWIND_BUFFER, highlightKey),
                enabled = rewindEnabled.value,
                state =
                    indexPreferenceState(
                        R.string.pref_key_rewind_buffer_mb,
                        "64",
                        stringListResource(R.array.pref_key_rewind_buffer_values),
                    ),
                title = { Text(text = stringResource(id = R.string.settings_title_rewind_buffer)) },
                items = stringListResource(R.array.pref_key_rewind_buffer_display_names),
            )
        }
    }
}
