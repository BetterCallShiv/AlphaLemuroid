package com.swordfish.lemuroid.app.mobile.feature.settings.advanced

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.main.MainRoute
import com.swordfish.lemuroid.app.mobile.feature.main.navigateToRoute
import com.swordfish.lemuroid.app.mobile.feature.settings.search.SettingsSearchIds
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsList
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsMenuLink
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsPage
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSlider
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSwitch
import com.swordfish.lemuroid.app.utils.android.settings.booleanPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.indexPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.intPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.settingsHighlightTarget

@Composable
fun AdvancedSettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: AdvancedSettingsViewModel,
    navController: NavHostController,
    highlightKey: String? = null,
    onResetSettings: () -> Unit = {},
) {
    val uiState =
        viewModel.uiState
            .collectAsState()
            .value

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    viewModel.refreshLoggingStatus()
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LemuroidSettingsPage(
        modifier = modifier.fillMaxSize(),
    ) {
        if (uiState?.cache == null) {
            return@LemuroidSettingsPage
        }

        InputSettings(highlightKey = highlightKey)
        GeneralSettings(
            uiState.cache,
            viewModel,
            navController,
            highlightKey = highlightKey,
            onResetSettings = onResetSettings,
        )
        DiagnosticsSettings(
            viewModel = viewModel,
            navController = navController,
            highlightKey = highlightKey,
        )
    }
}

@Composable
private fun InputSettings(highlightKey: String? = null) {
    LemuroidCardSettingsGroup(
        title = { Text(text = stringResource(id = R.string.settings_category_input)) },
    ) {
        val rumbleEnabled = booleanPreferenceState(R.string.pref_key_enable_rumble, false)
        LemuroidSettingsSwitch(
            modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.RUMBLE, highlightKey),
            state = rumbleEnabled,
            title = { Text(text = stringResource(id = R.string.settings_title_enable_rumble)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_enable_rumble)) },
        )
        LemuroidSettingsSwitch(
            modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.DEVICE_RUMBLE, highlightKey),
            enabled = rumbleEnabled.value,
            state = booleanPreferenceState(R.string.pref_key_enable_device_rumble, false),
            title = { Text(text = stringResource(id = R.string.settings_title_enable_device_rumble)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_enable_device_rumble)) },
        )
        LemuroidSettingsSlider(
            modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.TILT_SENSITIVITY, highlightKey),
            state =
                intPreferenceState(
                    key = stringResource(id = R.string.pref_key_tilt_sensitivity_index),
                    default = 6,
                ),
            steps = 10,
            valueRange = 0f..10f,
            enabled = true,
            title = { Text(text = stringResource(R.string.settings_title_tilt_sensitivity)) },
        )
    }
}

@Composable
private fun GeneralSettings(
    cacheState: AdvancedSettingsViewModel.CacheState,
    viewModel: AdvancedSettingsViewModel,
    navController: NavController,
    highlightKey: String? = null,
    onResetSettings: () -> Unit = {},
) {
    val factoryResetDialogState = remember { mutableStateOf(false) }

    LemuroidCardSettingsGroup(
        title = { Text(text = stringResource(id = R.string.settings_category_general)) },
    ) {
        LemuroidSettingsSwitch(
            modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.LOW_LATENCY_AUDIO, highlightKey),
            state = booleanPreferenceState(R.string.pref_key_low_latency_audio, true),
            title = { Text(text = stringResource(id = R.string.settings_title_low_latency_audio)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_low_latency_audio)) },
        )
        LemuroidSettingsSwitch(
            modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.LOW_LATENCY_VIDEO, highlightKey),
            state = booleanPreferenceState(R.string.pref_key_low_latency_video, false),
            title = { Text(text = stringResource(id = R.string.settings_title_low_latency_video)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_low_latency_video)) },
        )
        LemuroidSettingsList(
            modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.MAX_CACHE_SIZE, highlightKey),
            title = { Text(text = stringResource(R.string.settings_title_maximum_cache_usage)) },
            items = cacheState.displayNames,
            state =
                indexPreferenceState(
                    R.string.pref_key_max_cache_size,
                    cacheState.default,
                    cacheState.values,
                ),
        )
        LemuroidSettingsSwitch(
            modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.DIRECT_GAME_LOAD, highlightKey),
            state = booleanPreferenceState(R.string.pref_key_allow_direct_game_load, true),
            title = { Text(text = stringResource(id = R.string.settings_title_direct_game_load)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_direct_game_load)) },
        )
        LemuroidSettingsMenuLink(
            modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.RESET_SETTINGS, highlightKey),
            title = { Text(text = stringResource(id = R.string.settings_title_reset_settings)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_reset_settings)) },
            onClick = { factoryResetDialogState.value = true },
        )
    }

    if (factoryResetDialogState.value) {
        FactoryResetDialog(factoryResetDialogState, viewModel, navController, onResetSettings)
    }
}

@Composable
private fun DiagnosticsSettings(
    viewModel: AdvancedSettingsViewModel,
    navController: NavHostController,
    highlightKey: String? = null,
) {
    val loggingStatus by viewModel.loggingStatus.collectAsState()

    LemuroidCardSettingsGroup(
        title = { Text(text = stringResource(id = R.string.settings_category_logging)) },
    ) {
        LemuroidSettingsMenuLink(
            modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.LOGGING_SESSION, highlightKey),
            title = { Text(text = stringResource(id = R.string.logging_session_title)) },
            subtitle = {
                Text(
                    text =
                        LoggingStatusLabel(
                            isLoggingEnabled = loggingStatus.isLoggingEnabled,
                            storedBytes = loggingStatus.storedBytes,
                            formatSize = viewModel::formatSize,
                        ),
                )
            },
            action = {
                LoggingStartStopButton(
                    isLoggingEnabled = loggingStatus.isLoggingEnabled,
                    onToggle = { viewModel.toggleLogging() },
                    focusable = false,
                )
            },
            onClick = { viewModel.toggleLogging() },
        )
        LemuroidSettingsMenuLink(
            modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.LIVE_LOGS, highlightKey),
            title = { Text(text = stringResource(id = R.string.settings_title_live_logs)) },
            onClick = { navController.navigateToRoute(MainRoute.SETTINGS_LOGS) },
        )
        LemuroidSettingsMenuLink(
            modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.VERBOSE_NATIVE_LOGGING, highlightKey),
            title = { Text(text = stringResource(id = R.string.logging_verbose_title)) },
            subtitle = { Text(text = stringResource(id = R.string.logging_verbose_subtitle)) },
            action = {
                Switch(
                    checked = loggingStatus.isVerboseNativeEnabled,
                    onCheckedChange = null,
                )
            },
            onClick = { viewModel.setVerboseNativeLogging(!loggingStatus.isVerboseNativeEnabled) },
        )
        LemuroidSettingsMenuLink(
            modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.CLEAR_LOGS, highlightKey),
            enabled = loggingStatus.storedBytes > 0L,
            title = { Text(text = stringResource(id = R.string.logging_clear_logs)) },
            subtitle = { Text(text = viewModel.formatSize(loggingStatus.storedBytes)) },
            onClick = { viewModel.clearStoredLogs() },
        )
    }
}

@Composable
private fun FactoryResetDialog(
    factoryResetDialogState: MutableState<Boolean>,
    viewModel: AdvancedSettingsViewModel,
    navController: NavController,
    onResetSettings: () -> Unit,
) {
    val onDismiss = {
        factoryResetDialogState.value = false
    }
    LemuroidAlertDialog(
        title = { Text(stringResource(id = R.string.reset_settings_warning_message_title)) },
        text = { Text(stringResource(id = R.string.reset_settings_warning_message_description)) },
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    viewModel.resetAllSettings()
                    onResetSettings()
                    navController.popBackStack(MainRoute.SETTINGS.route, false)
                },
            ) {
                Text(text = stringResource(id = R.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(id = R.string.cancel))
            }
        },
    )
}
