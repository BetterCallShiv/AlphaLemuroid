package com.swordfish.lemuroid.app.mobile.feature.gamemenu

import android.content.Intent
import android.text.format.Formatter
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.alorma.compose.settings.storage.memory.rememberMemoryBooleanSettingState
import com.alorma.compose.settings.storage.memory.rememberMemoryIntSettingState
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.tilt.TiltConfigurationMenuEntry
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.DisplayFilterSheet
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.app.shared.GameMenuContract
import com.swordfish.lemuroid.app.shared.retroachievements.RetroAchievementsPreferences
import com.swordfish.lemuroid.app.shared.settings.DisplayFilterCatalog
import com.swordfish.lemuroid.app.utils.android.getGLSLVersion
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsList
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsMenuLink
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSwitch
import com.swordfish.lemuroid.lib.cheats.CheatSupport
import com.swordfish.lemuroid.lib.library.SaveStateSupportMode
import com.swordfish.lemuroid.lib.patch.PatchManager
import com.swordfish.lemuroid.lib.patch.PatchSource
import com.swordfish.lemuroid.lib.patch.RomPatch
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.reflect.KFunction1

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GameMenuHomeScreen(
    navController: NavController,
    gameMenuRequest: GameMenuActivity.GameMenuRequest,
    onResult: KFunction1<Intent.() -> Unit, Unit>,
) {
    val context = LocalContext.current
    val isGles3 = remember(context) { context.getGLSLVersion() >= 3 }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showRewindOptionsDialog by remember { mutableStateOf(false) }
    var showDisplayFilterSheet by remember { mutableStateOf(false) }
    var showAspectRatioDialog by remember { mutableStateOf(false) }
    var currentSpeed by remember { mutableIntStateOf(gameMenuRequest.fastForwardSpeed) }
    var currentRewindSpeed by remember { mutableIntStateOf(gameMenuRequest.rewindSpeed) }
    var currentRewindMode by remember { mutableStateOf(gameMenuRequest.rewindMode) }
    var currentFilterKey by remember { mutableStateOf(gameMenuRequest.screenFilter) }
    var currentAspectRatioMode by remember { mutableStateOf(gameMenuRequest.aspectRatioMode) }

    val availablePatches by produceState<List<RomPatch>>(
        initialValue = emptyList(),
        key1 = gameMenuRequest.game.id,
    ) {
        value = withContext(Dispatchers.IO) {
            PatchManager.discoverPatches(context, gameMenuRequest.game)
        }
    }
    var showPatchesDialog by remember { mutableStateOf(false) }
    val initialPatchIds = remember(gameMenuRequest.game.id) {
        PatchManager.getEnabledPatchIds(context, gameMenuRequest.game.id)
    }
    var enabledPatchIds by remember(gameMenuRequest.game.id) {
        mutableStateOf(initialPatchIds)
    }
    val patchesChanged = enabledPatchIds != initialPatchIds

    val isHardcore = remember {
        val prefs = RetroAchievementsPreferences(context)
        prefs.enabled && prefs.hardcore
    }

    val statesSupported = gameMenuRequest.statesSupported
    val experimentalStates =
        statesSupported &&
            gameMenuRequest.coreConfig.saveStateSupportMode == SaveStateSupportMode.RUNTIME_PROBED
    val unsupportedReasonId =
        if (gameMenuRequest.coreConfig.saveStateSupportMode == SaveStateSupportMode.RUNTIME_PROBED) {
            R.string.game_menu_states_unsupported_mame
        } else {
            R.string.game_menu_states_unsupported_core
        }
    val saveSubtitleId =
        when {
            !statesSupported -> unsupportedReasonId
            experimentalStates -> R.string.game_menu_states_experimental_mame
            else -> null
        }
    val loadSubtitleId =
        when {
            !statesSupported -> unsupportedReasonId
            isHardcore -> R.string.game_menu_disabled_in_hardcore
            experimentalStates -> R.string.game_menu_states_experimental_mame
            else -> null
        }

    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.game_menu_save)) },
            subtitle = saveSubtitleId?.let { { Text(text = stringResource(id = it)) } },
            enabled = statesSupported,
            icon = {
                Icon(
                    painterResource(R.drawable.ic_menu_save),
                    contentDescription = stringResource(id = R.string.game_menu_save),
                )
            },
            onClick = { if (statesSupported) navController.navigateToRoute(GameMenuRoute.SAVE) },
        )

        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.game_menu_load)) },
            subtitle = loadSubtitleId?.let { { Text(text = stringResource(id = it)) } },
            enabled = statesSupported && !isHardcore,
            icon = {
                Icon(
                    painterResource(R.drawable.ic_menu_load),
                    contentDescription = stringResource(id = R.string.game_menu_load),
                )
            },
            onClick = { if (statesSupported && !isHardcore) navController.navigateToRoute(GameMenuRoute.LOAD) },
        )

        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.game_menu_restart)) },
            icon = {
                Icon(
                    painterResource(R.drawable.ic_menu_restart),
                    contentDescription = stringResource(id = R.string.game_menu_restart),
                )
            },
            onClick = {
                onResult {
                    if (patchesChanged) {
                        putExtra(GameMenuContract.RESULT_RELOAD_GAME, true)
                    } else {
                        putExtra(GameMenuContract.RESULT_RESET, true)
                    }
                }
            },
        )

        LemuroidSettingsSwitch(
            title = { Text(text = stringResource(id = R.string.game_menu_mute_audio)) },
            icon = {
                Icon(
                    painterResource(R.drawable.ic_menu_mute),
                    contentDescription = stringResource(id = R.string.game_menu_mute_audio),
                )
            },
            state = rememberMemoryBooleanSettingState(!gameMenuRequest.audioEnabled),
            onCheckedChange = {
                onResult { putExtra(GameMenuContract.RESULT_ENABLE_AUDIO, !it) }
            },
        )

        if (gameMenuRequest.fastForwardSupported) {
            var isFastForward by remember { mutableStateOf(gameMenuRequest.fastForwardEnabled) }

            ListItem(
                headlineContent = {
                    Text(text = stringResource(id = R.string.game_menu_fast_forward))
                },
                leadingContent = {
                    Icon(
                        painter = painterResource(R.drawable.ic_menu_fast_forward),
                        contentDescription = stringResource(id = R.string.game_menu_fast_forward),
                    )
                },
                trailingContent = {
                    Switch(
                        checked = isFastForward,
                        onCheckedChange = null,
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        role = Role.Switch,
                        onClick = {
                            val next = !isFastForward
                            isFastForward = next
                            onResult { putExtra(GameMenuContract.RESULT_ENABLE_FAST_FORWARD, next) }
                        },
                        onLongClick = {
                            showSpeedDialog = true
                        },
                    ),
            )
        }

        if (gameMenuRequest.rewindSupported) {
            var isRewindEnabled by remember { mutableStateOf(gameMenuRequest.rewindEnabled) }

            ListItem(
                headlineContent = {
                    Text(text = stringResource(id = R.string.game_menu_rewind))
                },
                supportingContent =
                    if (isHardcore) {
                        { Text(text = stringResource(id = R.string.game_menu_disabled_in_hardcore)) }
                    } else {
                        null
                    },
                leadingContent = {
                    Icon(
                        painter = painterResource(R.drawable.ic_menu_rewind),
                        contentDescription = stringResource(id = R.string.game_menu_rewind),
                    )
                },
                trailingContent = {
                    Switch(
                        checked = isRewindEnabled && !isHardcore,
                        enabled = !isHardcore,
                        onCheckedChange = null,
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        enabled = !isHardcore,
                        role = Role.Switch,
                        onClick = {
                            val next = !isRewindEnabled
                            isRewindEnabled = next
                            onResult { putExtra(GameMenuContract.RESULT_ENABLE_REWIND, next) }
                        },
                        onLongClick = {
                            showRewindOptionsDialog = true
                        },
                    ),
            )
        }

        if (gameMenuRequest.numDisks > 1) {
            LemuroidSettingsList(
                title = { Text(text = stringResource(id = R.string.game_menu_change_disk_button)) },
                items = (1..gameMenuRequest.numDisks).map { stringResource(R.string.game_menu_change_disk_disk, it) },
                useSelectedValueAsSubtitle = false,
                icon = {
                    Icon(
                        painterResource(R.drawable.ic_menu_disk),
                        contentDescription = stringResource(id = R.string.game_menu_change_disk_button),
                    )
                },
                state = rememberMemoryIntSettingState(gameMenuRequest.currentDisk),
                onItemSelected = { index, _ ->
                    onResult { putExtra(GameMenuContract.RESULT_CHANGE_DISK, index) }
                },
            )
        }

        val activeFilterOption = DisplayFilterCatalog.resolveOption(currentFilterKey, isGles3)
        LemuroidSettingsMenuLink(
            enabled = !gameMenuRequest.hdMode,
            title = { Text(text = stringResource(id = R.string.game_menu_display_filter)) },
            subtitle = {
                Text(
                    text =
                        if (gameMenuRequest.hdMode) {
                            stringResource(id = R.string.game_menu_display_filter_hd_disabled)
                        } else {
                            "${stringResource(id = activeFilterOption.labelRes)} " +
                                "(${stringResource(id = activeFilterOption.category.titleRes)})"
                        },
                )
            },
            icon = {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = stringResource(id = R.string.game_menu_display_filter),
                )
            },
            onClick = { showDisplayFilterSheet = true },
        )

        val aspectRatioSubtitleRes =
            when (currentAspectRatioMode) {
                "stretch" -> R.string.aspect_ratio_mode_stretch
                "4_3" -> R.string.aspect_ratio_mode_4_3
                "16_9" -> R.string.aspect_ratio_mode_16_9
                else -> R.string.aspect_ratio_mode_original
            }
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.game_menu_aspect_ratio)) },
            subtitle = { Text(text = stringResource(id = aspectRatioSubtitleRes)) },
            icon = {
                Icon(
                    imageVector = Icons.Outlined.AspectRatio,
                    contentDescription = stringResource(id = R.string.game_menu_aspect_ratio),
                )
            },
            onClick = { showAspectRatioDialog = true },
        )

        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.game_menu_edit_touch_controls)) },
            icon = {
                Icon(
                    painterResource(R.drawable.ic_menu_controls),
                    contentDescription = stringResource(id = R.string.game_menu_edit_touch_controls),
                )
            },
            onClick = {
                onResult { putExtra(GameMenuContract.RESULT_EDIT_TOUCH_CONTROLS, true) }
            },
        )

        if (CheatSupport.isSystemSupported(gameMenuRequest.game.systemId)) {
            LemuroidSettingsMenuLink(
                title = { Text(text = stringResource(id = R.string.game_menu_cheats)) },
                subtitle = if (isHardcore) { { Text(text = stringResource(id = R.string.game_menu_disabled_in_hardcore)) } } else null,
                enabled = !isHardcore,
                icon = {
                    Icon(
                        painterResource(R.drawable.ic_menu_cheat),
                        contentDescription = stringResource(id = R.string.game_menu_cheats),
                    )
                },
                onClick = { if (!isHardcore) navController.navigateToRoute(GameMenuRoute.CHEATS) },
            )
        }

        if (availablePatches.isNotEmpty()) {
            val activeCount = enabledPatchIds.count { id -> availablePatches.any { it.id == id && it.isValid } }
            LemuroidSettingsMenuLink(
                title = { Text(text = stringResource(id = R.string.game_menu_patches)) },
                subtitle = {
                    Text(
                        text = stringResource(
                            R.string.game_menu_patches_subtitle_format,
                            activeCount,
                            availablePatches.size,
                        ),
                    )
                },
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.Extension,
                        contentDescription = stringResource(id = R.string.game_menu_patches),
                    )
                },
                onClick = {
                    showPatchesDialog = true
                },
            )
        }

        if (gameMenuRequest.advancedCoreOptions.isNotEmpty() || gameMenuRequest.coreOptions.isNotEmpty()) {
            LemuroidSettingsMenuLink(
                title = { Text(text = stringResource(id = R.string.game_menu_settings)) },
                icon = {
                    Icon(
                        painterResource(R.drawable.ic_menu_settings),
                        contentDescription = stringResource(id = R.string.game_menu_settings),
                    )
                },
                onClick = { navController.navigateToRoute(GameMenuRoute.OPTIONS) },
            )
        }

        if (gameMenuRequest.allTiltConfigurations.isNotEmpty()) {
            val tiltConfigurationEntries =
                gameMenuRequest.allTiltConfigurations
                    .map { TiltConfigurationMenuEntry.fromTiltConfiguration(it) }

            val selectedIndex =
                gameMenuRequest.allTiltConfigurations
                    .indexOf(gameMenuRequest.currentTiltConfiguration)

            LemuroidSettingsList(
                title = { Text(text = stringResource(id = R.string.game_menu_tilt_sensor)) },
                items = tiltConfigurationEntries.map { stringResource(it.descriptionId) },
                useSelectedValueAsSubtitle = false,
                icon = {
                    Icon(
                        imageVector = Icons.Default.Sensors,
                        contentDescription = stringResource(id = R.string.game_menu_tilt_sensor),
                    )
                },
                state = rememberMemoryIntSettingState(selectedIndex),
                onItemSelected = { index, _ ->
                    onResult {
                        putExtra(
                            GameMenuContract.RESULT_CHANGE_TILT_CONFIG,
                            tiltConfigurationEntries[index].configuration,
                        )
                    }
                },
            )
        }

        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.game_menu_quit)) },
            icon = {
                Icon(
                    painterResource(R.drawable.ic_menu_quit),
                    contentDescription = stringResource(id = R.string.game_menu_quit),
                )
            },
            onClick = {
                onResult { putExtra(GameMenuContract.RESULT_QUIT, true) }
            },
        )
    }

    if (showDisplayFilterSheet) {
        DisplayFilterSheet(
            selectedKey = DisplayFilterCatalog.resolveOption(currentFilterKey, isGles3).key,
            isGles3 = isGles3,
            onSelect = { selectedKey ->
                currentFilterKey = selectedKey
                SharedPreferencesHelper.getSharedPreferences(context)
                    .edit()
                    .putString(context.getString(R.string.pref_key_shader_filter), selectedKey)
                    .apply()
                onResult { putExtra(GameMenuContract.RESULT_CHANGE_SCREEN_FILTER, selectedKey) }
            },
            onDismiss = { showDisplayFilterSheet = false },
        )
    }

    if (showAspectRatioDialog) {
        val aspectRatioOptions =
            listOf(
                "original" to stringResource(R.string.aspect_ratio_mode_original),
                "stretch" to stringResource(R.string.aspect_ratio_mode_stretch),
                "4_3" to stringResource(R.string.aspect_ratio_mode_4_3),
                "16_9" to stringResource(R.string.aspect_ratio_mode_16_9),
            )

        LemuroidAlertDialog(
            onDismissRequest = { showAspectRatioDialog = false },
            title = { Text(text = stringResource(R.string.game_menu_aspect_ratio)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    aspectRatioOptions.forEach { (modeValue, label) ->
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .selectable(
                                        selected = currentAspectRatioMode == modeValue,
                                        onClick = {
                                            currentAspectRatioMode = modeValue
                                            showAspectRatioDialog = false
                                            SharedPreferencesHelper.getSharedPreferences(context)
                                                .edit()
                                                .putString(context.getString(R.string.pref_key_aspect_ratio_mode), modeValue)
                                                .apply()
                                            onResult {
                                                putExtra(GameMenuContract.RESULT_CHANGE_ASPECT_RATIO_MODE, modeValue)
                                            }
                                        },
                                        role = Role.RadioButton,
                                    )
                                    .padding(horizontal = 8.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = currentAspectRatioMode == modeValue,
                                onClick = null,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAspectRatioDialog = false }) {
                    Text(text = stringResource(R.string.ok))
                }
            },
        )
    }

    if (showSpeedDialog) {
        val speedOptions =
            listOf(
                2 to stringResource(R.string.fast_forward_speed_2x),
                3 to stringResource(R.string.fast_forward_speed_3x),
                4 to stringResource(R.string.fast_forward_speed_4x),
                5 to stringResource(R.string.fast_forward_speed_5x),
            )

        LemuroidAlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            title = { Text(text = stringResource(R.string.settings_title_fast_forward_speed)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    speedOptions.forEach { (speedValue, label) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 38.dp)
                                .selectable(
                                    selected = currentSpeed == speedValue,
                                    onClick = {
                                        currentSpeed = speedValue
                                        val prefs = SharedPreferencesHelper.getSharedPreferences(context)
                                        prefs.edit()
                                            .putInt(context.getString(R.string.pref_key_fast_forward_speed), speedValue)
                                            .apply()
                                        onResult {
                                            putExtra(GameMenuContract.RESULT_CHANGE_FAST_FORWARD_SPEED, speedValue)
                                        }
                                        showSpeedDialog = false
                                    },
                                    role = Role.RadioButton,
                                )
                                .padding(vertical = 4.dp, horizontal = 4.dp),
                        ) {
                            RadioButton(
                                selected = currentSpeed == speedValue,
                                onClick = null,
                            )
                            Text(
                                text = label,
                                modifier = Modifier.padding(start = 16.dp),
                            )
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showSpeedDialog = false }) {
                    Text(text = stringResource(android.R.string.cancel))
                }
            },
        )
    }

    if (showRewindOptionsDialog) {
        val rewindSpeeds =
            listOf(
                1 to stringResource(R.string.rewind_speed_1x),
                2 to stringResource(R.string.rewind_speed_2x),
                3 to stringResource(R.string.rewind_speed_3x),
            )
        val rewindModes =
            listOf(
                "hold" to stringResource(R.string.settings_rewind_mode_hold),
                "toggle" to stringResource(R.string.settings_rewind_mode_toggle),
            )

        LemuroidAlertDialog(
            onDismissRequest = { showRewindOptionsDialog = false },
            title = { Text(text = stringResource(R.string.game_menu_rewind_options_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = stringResource(R.string.settings_title_rewind_mode),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                    rewindModes.forEach { (modeValue, label) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 36.dp)
                                .selectable(
                                    selected = currentRewindMode == modeValue,
                                    onClick = {
                                        currentRewindMode = modeValue
                                        val prefs = SharedPreferencesHelper.getSharedPreferences(context)
                                        prefs.edit()
                                            .putString(context.getString(R.string.pref_key_rewind_mode), modeValue)
                                            .apply()
                                    },
                                    role = Role.RadioButton,
                                )
                                .padding(vertical = 4.dp, horizontal = 4.dp),
                        ) {
                            RadioButton(
                                selected = currentRewindMode == modeValue,
                                onClick = null,
                            )
                            Text(
                                text = label,
                                modifier = Modifier.padding(start = 16.dp),
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.settings_title_rewind_speed),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
                    )
                    rewindSpeeds.forEach { (speedValue, label) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 36.dp)
                                .selectable(
                                    selected = currentRewindSpeed == speedValue,
                                    onClick = {
                                        currentRewindSpeed = speedValue
                                        val prefs = SharedPreferencesHelper.getSharedPreferences(context)
                                        prefs.edit()
                                            .putString(
                                                context.getString(R.string.pref_key_rewind_speed),
                                                speedValue.toString(),
                                            )
                                            .apply()
                                    },
                                    role = Role.RadioButton,
                                )
                                .padding(vertical = 4.dp, horizontal = 4.dp),
                        ) {
                            RadioButton(
                                selected = currentRewindSpeed == speedValue,
                                onClick = null,
                            )
                            Text(
                                text = label,
                                modifier = Modifier.padding(start = 16.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRewindOptionsDialog = false
                        onResult {
                            putExtra(GameMenuContract.RESULT_CHANGE_REWIND_MODE, currentRewindMode)
                            putExtra(GameMenuContract.RESULT_CHANGE_REWIND_SPEED, currentRewindSpeed)
                        }
                    },
                ) {
                    Text(text = stringResource(R.string.ok))
                }
            },
        )
    }

    if (showPatchesDialog) {
        LemuroidAlertDialog(
            onDismissRequest = { showPatchesDialog = false },
            title = { Text(text = stringResource(id = R.string.game_menu_patches_title)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (patchesChanged) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.game_menu_patches_restart_prompt),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }

                    availablePatches.forEach { patch ->
                        val isEnabled = patch.id in enabledPatchIds && patch.isValid
                        val sourceLabel = if (patch.source == PatchSource.IN_ZIP) {
                            stringResource(R.string.game_menu_patches_source_zip)
                        } else {
                            stringResource(R.string.game_menu_patches_source_folder)
                        }
                        val formattedSize = Formatter.formatFileSize(context, patch.sizeBytes)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = patch.isValid) {
                                    val updated = if (patch.id in enabledPatchIds) {
                                        enabledPatchIds - patch.id
                                    } else {
                                        enabledPatchIds + patch.id
                                    }
                                    enabledPatchIds = updated
                                    PatchManager.setEnabledPatchIds(context, gameMenuRequest.game.id, updated)
                                }
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = patch.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "$sourceLabel • $formattedSize",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (!patch.isValid) {
                                    Text(
                                        text = patch.validationError ?: stringResource(R.string.game_menu_patches_invalid_patch),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }

                            Switch(
                                checked = isEnabled,
                                onCheckedChange = { checked ->
                                    val updated = if (checked) {
                                        enabledPatchIds + patch.id
                                    } else {
                                        enabledPatchIds - patch.id
                                    }
                                    enabledPatchIds = updated
                                    PatchManager.setEnabledPatchIds(context, gameMenuRequest.game.id, updated)
                                },
                                enabled = patch.isValid,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (patchesChanged) {
                    Button(
                        onClick = {
                            showPatchesDialog = false
                            onResult { putExtra(GameMenuContract.RESULT_RELOAD_GAME, true) }
                        },
                    ) {
                        Text(text = stringResource(R.string.game_menu_patches_restart_action))
                    }
                } else {
                    TextButton(onClick = { showPatchesDialog = false }) {
                        Text(text = stringResource(R.string.close))
                    }
                }
            },
            dismissButton = if (patchesChanged) {
                {
                    TextButton(onClick = { showPatchesDialog = false }) {
                        Text(text = stringResource(R.string.close))
                    }
                }
            } else null,
        )
    }
}
