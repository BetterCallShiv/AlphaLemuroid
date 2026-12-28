package com.swordfish.lemuroid.app.mobile.feature.gamemenu

import android.content.Intent
import android.content.res.Configuration
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Deblur
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FitScreen
import androidx.compose.material.icons.outlined.Hd
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.alorma.compose.settings.storage.memory.rememberMemoryBooleanSettingState
import com.alorma.compose.settings.storage.memory.rememberMemoryIntSettingState
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.coreoptions.menuDefaultGraphicsApi
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.coreoptions.rendererOptionLocks
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.tilt.TiltConfigurationMenuEntry
import com.swordfish.lemuroid.app.mobile.feature.settings.SettingsManager
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.GraphicsApiSetting
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.graphicsApiIndex
import com.swordfish.lemuroid.app.mobile.shared.controller.focusReturnGroup
import com.swordfish.lemuroid.app.mobile.shared.controller.focusReturnItem
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.DisplayFilterSheet
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.app.shared.GameMenuContract
import com.swordfish.lemuroid.app.shared.coreoptions.RendererOnlyOptions
import com.swordfish.lemuroid.app.shared.retroachievements.RetroAchievementsPreferences
import com.swordfish.lemuroid.app.shared.settings.DisplayFilterCatalog
import com.swordfish.lemuroid.app.shared.settings.GameProfileConfig
import com.swordfish.lemuroid.app.shared.settings.GameSpeed
import com.swordfish.lemuroid.app.shared.settings.OverscanCropConfig
import com.swordfish.lemuroid.app.shared.settings.SettingsScope
import com.swordfish.lemuroid.app.shared.vulkan.GpuDriverSupport
import com.swordfish.lemuroid.app.shared.vulkan.VulkanCoreRegistry
import com.swordfish.lemuroid.app.shared.vulkan.VulkanDeviceState
import com.swordfish.lemuroid.app.utils.android.getGLSLVersion
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsList
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsMenuLink
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSwitch
import com.swordfish.lemuroid.app.utils.android.settings.indexPreferenceState
import com.swordfish.lemuroid.app.utils.android.stringListResource
import com.swordfish.lemuroid.lib.cheats.CheatSupport
import com.swordfish.lemuroid.lib.core.CoreVariablesManager
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.overlay.OverlayPreferences
import com.swordfish.lemuroid.lib.overlay.OverlayRepository
import com.swordfish.lemuroid.lib.patch.PatchManager
import com.swordfish.lemuroid.lib.patch.PatchSource
import com.swordfish.lemuroid.lib.patch.RomPatch
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.vulkan.GpuDriverManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.reflect.KFunction1

private val RESOLUTION_CORE_OPTION_KEYS =
    listOf(
        "swanstation_GPU_ResolutionScale",
        "mupen64plus-43screensize",
        "ppsspp_internal_resolution",
        "citra_resolution_factor",
        "reicast_internal_resolution",
        "yabasanshiro_resolution_mode",
        "virtualjaguar_internal_resolution",
    )

private val DIGIT_RESOLUTION_CORE_OPTION_KEYS =
    setOf(
        "swanstation_GPU_ResolutionScale",
        "citra_resolution_factor",
    )

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GameMenuHomeScreen(
    navController: NavController,
    gameMenuRequest: GameMenuActivity.GameMenuRequest,
    onResult: KFunction1<Intent.() -> Unit, Unit>,
    onProfileChanged: () -> Unit = {},
    showBottomQuit: Boolean = true,
) {
    val context = LocalContext.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val prefs = remember { SharedPreferencesHelper.getSharedPreferences(context) }
    val gameplayKeys = remember { SettingsManager.globalGameplayKeys(context) }
    val systemLabel =
        remember(gameMenuRequest.game.systemId) {
            GameSystem.findById(gameMenuRequest.game.systemId)
        }?.let { stringResource(it.shortTitleResId) } ?: gameMenuRequest.game.systemId.uppercase()
    val isGles3 = remember(context) { context.getGLSLVersion() >= 3 }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showRewindOptionsDialog by remember { mutableStateOf(false) }
    var currentSpeed by remember { mutableIntStateOf(gameMenuRequest.fastForwardSpeed) }
    var currentRewindSpeed by remember { mutableIntStateOf(gameMenuRequest.rewindSpeed) }
    var currentRewindMode by remember { mutableStateOf(gameMenuRequest.rewindMode) }
    var isMuted by remember { mutableStateOf(!gameMenuRequest.audioEnabled) }
    var isFastForward by remember { mutableStateOf(gameMenuRequest.fastForwardEnabled) }
    var isRewindEnabled by remember { mutableStateOf(gameMenuRequest.rewindEnabled) }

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
        RetroAchievementsPreferences(context).isHardcoreActiveFor(gameMenuRequest.game.systemId)
    }

    val statesSupported = gameMenuRequest.statesSupported

    val overlayRevision by OverlayPreferences.revision.collectAsState()
    val activeOverlayName by produceState<String?>(
        initialValue = null,
        key1 = gameMenuRequest.game.id,
        key2 = overlayRevision,
    ) {
        value =
            resolveActiveOverlaySummary(
                context = context,
                gameId = gameMenuRequest.game.id,
                systemId = gameMenuRequest.game.systemId,
            )
    }

    val activeFilterOption = DisplayFilterCatalog.resolveOption(gameMenuRequest.screenFilter, isGles3)
    val aspectLabel =
        stringResource(
            when (gameMenuRequest.aspectRatioMode) {
                "stretch" -> R.string.aspect_ratio_mode_stretch
                "4_3" -> R.string.aspect_ratio_mode_4_3
                "16_9" -> R.string.aspect_ratio_mode_16_9
                else -> R.string.aspect_ratio_mode_original
            },
        )
    val displaySummary =
        buildList {
            if (gameMenuRequest.hdMode) {
                add(stringResource(R.string.settings_title_hd_mode))
            } else {
                add(stringResource(activeFilterOption.labelRes))
            }
            if (isGles3 && gameMenuRequest.casSharpening) {
                add("CAS")
            }
            if (gameMenuRequest.showFps) {
                add("FPS")
            }
            if (!activeOverlayName.isNullOrBlank()) {
                add(activeOverlayName!!)
            }
            add(aspectLabel)
            gameMenuRequest.overscanCrop.formatShortSummary()?.let { add(it) }
        }.joinToString(" · ")

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .focusReturnGroup()
                    .verticalScroll(rememberScrollState()),
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = if (isLandscape) 8.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(if (isLandscape) 6.dp else 8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    QuickMenuActionTile(
                        label = stringResource(R.string.game_menu_save),
                        icon = painterResource(R.drawable.ic_menu_save),
                        enabled = statesSupported,
                        compact = isLandscape,
                        modifier = Modifier.weight(1f),
                        onClick = { navController.navigateToRoute(GameMenuRoute.SAVE) },
                    )
                    QuickMenuActionTile(
                        label = stringResource(R.string.game_menu_load),
                        icon = painterResource(R.drawable.ic_menu_load),
                        enabled = statesSupported && !isHardcore,
                        compact = isLandscape,
                        modifier = Modifier.weight(1f),
                        onClick = { navController.navigateToRoute(GameMenuRoute.LOAD) },
                    )
                    QuickMenuActionTile(
                        label = stringResource(R.string.game_menu_restart),
                        icon = painterResource(R.drawable.ic_menu_restart),
                        enabled = true,
                        compact = isLandscape,
                        modifier = Modifier.weight(1f),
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
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    QuickMenuToggleTile(
                        label = stringResource(R.string.game_menu_mute_audio),
                        icon = painterResource(R.drawable.ic_menu_mute),
                        checked = isMuted,
                        enabled = true,
                        compact = isLandscape,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val next = !isMuted
                            isMuted = next
                            onResult { putExtra(GameMenuContract.RESULT_ENABLE_AUDIO, !next) }
                        },
                    )
                    if (gameMenuRequest.fastForwardSupported) {
                        QuickMenuToggleTile(
                            label = if (isFastForward) GameSpeed.label(currentSpeed) else stringResource(R.string.game_menu_fast_forward),
                            icon = painterResource(R.drawable.ic_menu_fast_forward),
                            checked = isFastForward,
                            enabled = true,
                            compact = isLandscape,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val next = !isFastForward
                                if (next && isHardcore && GameSpeed.isSlow(currentSpeed)) {
                                    Toast.makeText(context, R.string.game_menu_disabled_in_hardcore, Toast.LENGTH_SHORT).show()
                                } else {
                                    isFastForward = next
                                    onResult { putExtra(GameMenuContract.RESULT_ENABLE_FAST_FORWARD, next) }
                                }
                            },
                            onLongClick = { showSpeedDialog = true },
                        )
                    }
                    if (gameMenuRequest.rewindSupported) {
                        QuickMenuToggleTile(
                            label = stringResource(R.string.game_menu_rewind),
                            icon = painterResource(R.drawable.ic_menu_rewind),
                            checked = isRewindEnabled && !isHardcore,
                            enabled = !isHardcore,
                            compact = isLandscape,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val next = !isRewindEnabled
                                isRewindEnabled = next
                                onResult { putExtra(GameMenuContract.RESULT_ENABLE_REWIND, next) }
                            },
                            onLongClick = { showRewindOptionsDialog = true },
                        )
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 14.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )

            LemuroidSettingsMenuLink(
                title = { Text(text = stringResource(id = R.string.game_menu_display)) },
                subtitle = {
                    Text(
                        text = displaySummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = stringResource(id = R.string.game_menu_display),
                    )
                },
                onClick = { navController.navigateToRoute(GameMenuRoute.DISPLAY) },
            )

            val quickResolutionOption =
                remember(gameMenuRequest) {
                    RESOLUTION_CORE_OPTION_KEYS.firstNotNullOfOrNull { targetKey ->
                        gameMenuRequest.allCoreOptions.firstOrNull {
                            it.variable.key == targetKey && it.optionValues.size >= 2
                        }
                    }
                }
            if (quickResolutionOption != null) {
                val rawKey = quickResolutionOption.variable.key
                val entriesValues = quickResolutionOption.optionValues
                val curatedOption =
                    remember(gameMenuRequest, rawKey) {
                        (gameMenuRequest.coreOptions + gameMenuRequest.advancedCoreOptions)
                            .firstOrNull { it.getKey() == rawKey }
                    }
                val curatedLabelMap =
                    remember(curatedOption, context) {
                        if (curatedOption != null) {
                            curatedOption.getEntriesValues()
                                .zip(curatedOption.getEntries(context))
                                .toMap()
                        } else {
                            emptyMap()
                        }
                    }
                val itemLabels =
                    remember(rawKey, entriesValues, curatedLabelMap) {
                        entriesValues.map { raw ->
                            curatedLabelMap[raw]
                                ?: if (rawKey in DIGIT_RESOLUTION_CORE_OPTION_KEYS && raw.all { it.isDigit() }) {
                                    "${raw}x"
                                } else {
                                    raw.replace('_', ' ').replaceFirstChar { ch ->
                                        if (ch.isLowerCase()) ch.titlecase(Locale.getDefault()) else ch.toString()
                                    }
                                }
                        }
                    }
                val systemDefaultMap =
                    remember(gameMenuRequest) {
                        gameMenuRequest.coreConfig.defaultSettings.associate { it.key to it.value }
                    }
                val systemId = gameMenuRequest.game.systemId
                val gameId = gameMenuRequest.game.id
                val prefKey = CoreVariablesManager.computeSharedPreferenceKey(rawKey, systemId, gameId, SettingsScope.GAME)
                val systemPrefKey = CoreVariablesManager.computeSharedPreferenceKey(rawKey, systemId)
                val hasGameKeyOverride = (prefs.all[prefKey] as? String) != null
                val baseDefault =
                    systemDefaultMap[rawKey]
                        ?: (if (!hasGameKeyOverride) quickResolutionOption.variable.value.takeIf { it.isNotEmpty() } else null)
                        ?: entriesValues.first()
                val fallbackValue = (prefs.all[systemPrefKey] as? String) ?: baseDefault
                val defaultValue = fallbackValue.takeIf { it in entriesValues } ?: entriesValues.first()
                val titleText = curatedOption?.getDisplayName(context) ?: quickResolutionOption.name
                val rendererOnly =
                    remember(gameMenuRequest, rawKey) {
                        rendererOptionLocks(context, prefs, gameMenuRequest, SettingsScope.GAME)[rawKey]
                    }

                LemuroidSettingsList(
                    enabled = rendererOnly == null,
                    title = { Text(text = titleText) },
                    items = itemLabels,
                    icon = {
                        Icon(
                            imageVector = Icons.Outlined.Hd,
                            contentDescription = titleText,
                        )
                    },
                    state = indexPreferenceState(prefKey, defaultValue, entriesValues),
                    useSelectedValueAsSubtitle = rendererOnly == null,
                    subtitle = rendererOnly?.let { renderers -> { Text(text = RendererOnlyOptions.subtitle(context, renderers)) } },
                    onItemSelected = { _, _ -> onProfileChanged() },
                )
            }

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

            if (
                gameMenuRequest.advancedCoreOptions.isNotEmpty() ||
                gameMenuRequest.coreOptions.isNotEmpty() ||
                gameMenuRequest.allCoreOptions.isNotEmpty() ||
                gameMenuRequest.game.systemId == com.swordfish.lemuroid.lib.library.SystemID.NINTENDO_3DS.dbname
            ) {
                LemuroidSettingsMenuLink(
                    title = { Text(text = stringResource(id = R.string.game_menu_settings)) },
                    subtitle = { Text(text = gameMenuRequest.coreConfig.coreID.coreDisplayName) },
                    icon = {
                        Icon(
                            painterResource(R.drawable.ic_menu_settings),
                            contentDescription = stringResource(id = R.string.game_menu_settings),
                        )
                    },
                    onClick = { navController.navigateToRoute(GameMenuRoute.OPTIONS) },
                )
            }
        }

        if (showBottomQuit) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Surface(
                    onClick = {
                        onResult { putExtra(GameMenuContract.RESULT_QUIT, true) }
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 11.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_menu_quit),
                            contentDescription = stringResource(id = R.string.game_menu_quit),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(id = R.string.game_menu_quit),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }

    if (showSpeedDialog) {
        val gameId = gameMenuRequest.game.id
        val systemId = gameMenuRequest.game.systemId
        var ffScope by remember(showSpeedDialog) { mutableStateOf(SettingsScope.GAME) }
        var ffRevision by remember(showSpeedDialog) { mutableIntStateOf(0) }
        val resolvedSpeed =
            remember(ffScope, ffRevision, showSpeedDialog) {
                GameProfileConfig.resolveGameplay(prefs, ffScope, gameId, systemId, gameplayKeys).fastForwardSpeed
            }
        val hasGameOverride =
            remember(ffRevision, showSpeedDialog) {
                GameProfileConfig.hasFastForwardSpeedOverride(prefs, SettingsScope.GAME, gameId, systemId)
            }
        val hasSystemOverride =
            remember(ffRevision, showSpeedDialog) {
                GameProfileConfig.hasFastForwardSpeedOverride(prefs, SettingsScope.SYSTEM, gameId, systemId)
            }

        LemuroidAlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            title = { Text(text = stringResource(R.string.settings_title_fast_forward_speed)) },
            text = {
                Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                    SettingsScopeSelector(
                        selectedScope = ffScope,
                        systemLabel = systemLabel,
                        hasGameOverride = hasGameOverride,
                        hasSystemOverride = hasSystemOverride,
                        compact = true,
                        onSelectScope = { ffScope = it },
                        onApplyToSystem =
                            if (ffScope == SettingsScope.GAME) {
                                {
                                    GameProfileConfig.saveFastForwardSpeed(
                                        prefs,
                                        SettingsScope.SYSTEM,
                                        gameId,
                                        systemId,
                                        gameplayKeys.fastForwardSpeedKey,
                                        resolvedSpeed,
                                    )
                                    ffRevision++
                                    onProfileChanged()
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.profile_applied_toast, systemLabel),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            } else {
                                null
                            },
                        onApplyToGlobal =
                            if (ffScope != SettingsScope.GLOBAL) {
                                {
                                    GameProfileConfig.saveFastForwardSpeed(
                                        prefs,
                                        SettingsScope.GLOBAL,
                                        gameId,
                                        systemId,
                                        gameplayKeys.fastForwardSpeedKey,
                                        resolvedSpeed,
                                    )
                                    ffRevision++
                                    onProfileChanged()
                                    Toast.makeText(
                                        context,
                                        context.getString(
                                            R.string.profile_applied_toast,
                                            context.getString(R.string.profile_scope_global),
                                        ),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            } else {
                                null
                            },
                        onClearScope =
                            when {
                                ffScope == SettingsScope.GAME && hasGameOverride -> {
                                    {
                                        GameProfileConfig.clearFastForwardSpeedOverride(
                                            prefs,
                                            SettingsScope.GAME,
                                            gameId,
                                            systemId,
                                        )
                                        currentSpeed =
                                            GameProfileConfig.resolveGameplay(
                                                prefs,
                                                SettingsScope.GAME,
                                                gameId,
                                                systemId,
                                                gameplayKeys,
                                            ).fastForwardSpeed
                                        showSpeedDialog = false
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.profile_cleared_toast),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                        onResult { putExtra(GameMenuContract.RESULT_GAME_PROFILE_CHANGED, true) }
                                    }
                                }
                                ffScope == SettingsScope.SYSTEM && hasSystemOverride -> {
                                    {
                                        GameProfileConfig.clearFastForwardSpeedOverride(
                                            prefs,
                                            SettingsScope.SYSTEM,
                                            gameId,
                                            systemId,
                                        )
                                        currentSpeed =
                                            GameProfileConfig.resolveGameplay(
                                                prefs,
                                                SettingsScope.GAME,
                                                gameId,
                                                systemId,
                                                gameplayKeys,
                                            ).fastForwardSpeed
                                        showSpeedDialog = false
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.profile_cleared_toast),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                        onResult { putExtra(GameMenuContract.RESULT_GAME_PROFILE_CHANGED, true) }
                                    }
                                }
                                else -> null
                            },
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    GameSpeed.OPTIONS.forEach { speedValue ->
                        val isSpeedEnabled = !isHardcore || !GameSpeed.isSlow(speedValue)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 38.dp)
                                .alpha(if (isSpeedEnabled) 1f else 0.38f)
                                .selectable(
                                    selected = resolvedSpeed == speedValue,
                                    enabled = isSpeedEnabled,
                                    onClick = {
                                        GameProfileConfig.saveFastForwardSpeed(
                                            prefs,
                                            ffScope,
                                            gameId,
                                            systemId,
                                            gameplayKeys.fastForwardSpeedKey,
                                            speedValue,
                                        )
                                        currentSpeed =
                                            GameProfileConfig.resolveGameplay(
                                                prefs,
                                                SettingsScope.GAME,
                                                gameId,
                                                systemId,
                                                gameplayKeys,
                                            ).fastForwardSpeed
                                        showSpeedDialog = false
                                        onResult {
                                            putExtra(GameMenuContract.RESULT_GAME_PROFILE_CHANGED, true)
                                        }
                                    },
                                    role = Role.RadioButton,
                                )
                                .padding(vertical = 4.dp, horizontal = 4.dp),
                        ) {
                            RadioButton(
                                selected = resolvedSpeed == speedValue,
                                onClick = null,
                            )
                            Text(
                                text = GameSpeed.label(speedValue),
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
        val gameId = gameMenuRequest.game.id
        val systemId = gameMenuRequest.game.systemId
        var rewindScope by remember(showRewindOptionsDialog) { mutableStateOf(SettingsScope.GAME) }
        var rewindRevision by remember(showRewindOptionsDialog) { mutableIntStateOf(0) }
        val resolvedRewind =
            remember(rewindScope, rewindRevision, showRewindOptionsDialog) {
                GameProfileConfig.resolveGameplay(prefs, rewindScope, gameId, systemId, gameplayKeys)
            }
        val hasGameOverride =
            remember(rewindRevision, showRewindOptionsDialog) {
                GameProfileConfig.hasRewindOverride(prefs, SettingsScope.GAME, gameId, systemId)
            }
        val hasSystemOverride =
            remember(rewindRevision, showRewindOptionsDialog) {
                GameProfileConfig.hasRewindOverride(prefs, SettingsScope.SYSTEM, gameId, systemId)
            }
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
            onDismissRequest = {
                showRewindOptionsDialog = false
                val effectiveRewind =
                    GameProfileConfig.resolveGameplay(
                        prefs,
                        SettingsScope.GAME,
                        gameId,
                        systemId,
                        gameplayKeys,
                    )
                currentRewindMode = effectiveRewind.rewindMode
                currentRewindSpeed = effectiveRewind.rewindSpeed
            },
            title = { Text(text = stringResource(R.string.game_menu_rewind_options_title)) },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsScopeSelector(
                        selectedScope = rewindScope,
                        systemLabel = systemLabel,
                        hasGameOverride = hasGameOverride,
                        hasSystemOverride = hasSystemOverride,
                        compact = true,
                        onSelectScope = { rewindScope = it },
                        onApplyToSystem =
                            if (rewindScope == SettingsScope.GAME) {
                                {
                                    GameProfileConfig.saveRewindSpeed(
                                        prefs,
                                        SettingsScope.SYSTEM,
                                        gameId,
                                        systemId,
                                        gameplayKeys.rewindSpeedKey,
                                        resolvedRewind.rewindSpeed,
                                    )
                                    GameProfileConfig.saveRewindMode(
                                        prefs,
                                        SettingsScope.SYSTEM,
                                        gameId,
                                        systemId,
                                        gameplayKeys.rewindModeKey,
                                        resolvedRewind.rewindMode,
                                    )
                                    rewindRevision++
                                    onProfileChanged()
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.profile_applied_toast, systemLabel),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            } else {
                                null
                            },
                        onApplyToGlobal =
                            if (rewindScope != SettingsScope.GLOBAL) {
                                {
                                    GameProfileConfig.saveRewindSpeed(
                                        prefs,
                                        SettingsScope.GLOBAL,
                                        gameId,
                                        systemId,
                                        gameplayKeys.rewindSpeedKey,
                                        resolvedRewind.rewindSpeed,
                                    )
                                    GameProfileConfig.saveRewindMode(
                                        prefs,
                                        SettingsScope.GLOBAL,
                                        gameId,
                                        systemId,
                                        gameplayKeys.rewindModeKey,
                                        resolvedRewind.rewindMode,
                                    )
                                    rewindRevision++
                                    onProfileChanged()
                                    Toast.makeText(
                                        context,
                                        context.getString(
                                            R.string.profile_applied_toast,
                                            context.getString(R.string.profile_scope_global),
                                        ),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            } else {
                                null
                            },
                        onClearScope =
                            when {
                                rewindScope == SettingsScope.GAME && hasGameOverride -> {
                                    {
                                        GameProfileConfig.clearRewindOverrides(
                                            prefs,
                                            SettingsScope.GAME,
                                            gameId,
                                            systemId,
                                        )
                                        rewindRevision++
                                        onProfileChanged()
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.profile_cleared_toast),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                                rewindScope == SettingsScope.SYSTEM && hasSystemOverride -> {
                                    {
                                        GameProfileConfig.clearRewindOverrides(
                                            prefs,
                                            SettingsScope.SYSTEM,
                                            gameId,
                                            systemId,
                                        )
                                        rewindRevision++
                                        onProfileChanged()
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.profile_cleared_toast),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                                else -> null
                            },
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    Column(
                        modifier =
                            Modifier
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState()),
                    ) {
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
                                    .heightIn(min = 34.dp)
                                    .selectable(
                                        selected = resolvedRewind.rewindMode == modeValue,
                                        onClick = {
                                            GameProfileConfig.saveRewindMode(
                                                prefs,
                                                rewindScope,
                                                gameId,
                                                systemId,
                                                gameplayKeys.rewindModeKey,
                                                modeValue,
                                            )
                                            rewindRevision++
                                            onProfileChanged()
                                        },
                                        role = Role.RadioButton,
                                    )
                                    .padding(vertical = 2.dp, horizontal = 4.dp),
                            ) {
                                RadioButton(
                                    selected = resolvedRewind.rewindMode == modeValue,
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
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                        )
                        rewindSpeeds.forEach { (speedValue, label) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 34.dp)
                                    .selectable(
                                        selected = resolvedRewind.rewindSpeed == speedValue,
                                        onClick = {
                                            GameProfileConfig.saveRewindSpeed(
                                                prefs,
                                                rewindScope,
                                                gameId,
                                                systemId,
                                                gameplayKeys.rewindSpeedKey,
                                                speedValue,
                                            )
                                            rewindRevision++
                                            onProfileChanged()
                                        },
                                        role = Role.RadioButton,
                                    )
                                    .padding(vertical = 2.dp, horizontal = 4.dp),
                            ) {
                                RadioButton(
                                    selected = resolvedRewind.rewindSpeed == speedValue,
                                    onClick = null,
                                )
                                Text(
                                    text = label,
                                    modifier = Modifier.padding(start = 16.dp),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRewindOptionsDialog = false
                        val effectiveRewind =
                            GameProfileConfig.resolveGameplay(
                                prefs,
                                SettingsScope.GAME,
                                gameId,
                                systemId,
                                gameplayKeys,
                            )
                        currentRewindMode = effectiveRewind.rewindMode
                        currentRewindSpeed = effectiveRewind.rewindSpeed
                        onResult {
                            putExtra(GameMenuContract.RESULT_GAME_PROFILE_CHANGED, true)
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

@Composable
private fun QuickMenuTileContent(
    label: String,
    icon: Painter,
    contentColor: Color,
    fontWeight: FontWeight,
    compact: Boolean,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = if (compact) 5.dp else 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painter = icon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(if (compact) 17.dp else 20.dp),
        )
        Spacer(modifier = Modifier.height(if (compact) 2.dp else 5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = fontWeight,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun QuickMenuActionTile(
    label: String,
    icon: Painter,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(if (compact) 11.dp else 14.dp)
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier.focusReturnItem().alpha(if (enabled) 1f else 0.38f),
    ) {
        QuickMenuTileContent(
            label = label,
            icon = icon,
            contentColor = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
            compact = compact,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickMenuToggleTile(
    label: String,
    icon: Painter,
    checked: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val containerColor =
        if (checked) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.40f)
        }
    val contentColor =
        if (checked) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
    val borderColor =
        if (checked) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
        }
    val shape = RoundedCornerShape(if (compact) 11.dp else 14.dp)

    Surface(
        shape = shape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier =
            modifier
                .alpha(if (enabled) 1f else 0.38f)
                .clip(shape)
                .combinedClickable(
                    enabled = enabled,
                    role = Role.Switch,
                    onClick = onClick,
                    onLongClick = onLongClick,
                ),
    ) {
        QuickMenuTileContent(
            label = label,
            icon = icon,
            contentColor = contentColor,
            fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Medium,
            compact = compact,
        )
    }
}

private suspend fun resolveActiveOverlaySummary(
    context: android.content.Context,
    gameId: Int,
    systemId: String,
): String? {
    val appContext = context.applicationContext
    val prefs = OverlayPreferences(appContext)
    val repo = OverlayRepository(appContext, DirectoriesManager(appContext))
    repo.ensureMigrated(prefs)
    val resolved = prefs.resolveStackForGame(gameId, systemId)
    if (!resolved.settings.enabled || resolved.activeIds.isEmpty()) {
        return null
    }
    val names =
        resolved.activeIds.mapNotNull { id ->
            repo.loadOverlay(id)?.displayName
        }
    return names.takeIf { it.isNotEmpty() }?.joinToString(" + ")
}

@Composable
fun GameMenuDisplayScreen(
    navController: NavController,
    gameMenuRequest: GameMenuActivity.GameMenuRequest,
    onResult: KFunction1<Intent.() -> Unit, Unit>,
    onProfileChanged: () -> Unit = {},
) {
    val context = LocalContext.current
    val prefs = remember { SharedPreferencesHelper.getSharedPreferences(context) }
    val globalKeys = remember { SettingsManager.globalDisplayKeys(context) }
    val gameId = gameMenuRequest.game.id
    val systemId = gameMenuRequest.game.systemId
    val systemLabel =
        remember(systemId) {
            GameSystem.findById(systemId)
        }?.let { stringResource(it.shortTitleResId) } ?: systemId.uppercase()
    val isGles3 = remember(context) { context.getGLSLVersion() >= 3 }
    var selectedScope by rememberSaveable { mutableStateOf(SettingsScope.GAME) }
    var profileRevision by remember { mutableIntStateOf(0) }
    var showDisplayFilterSheet by remember { mutableStateOf(false) }
    var showAspectRatioDialog by remember { mutableStateOf(false) }
    var showOverscanCropDialog by remember { mutableStateOf(false) }
    var currentOverscanCrop by remember { mutableStateOf(gameMenuRequest.overscanCrop) }

    val hasGameOverride =
        remember(profileRevision, gameId) {
            GameProfileConfig.hasAnyDisplayOverride(prefs, SettingsScope.GAME, gameId, systemId)
        }
    val hasSystemOverride =
        remember(profileRevision, systemId) {
            GameProfileConfig.hasAnyDisplayOverride(prefs, SettingsScope.SYSTEM, gameId, systemId)
        }
    val scopeValues =
        remember(selectedScope, profileRevision) {
            GameProfileConfig.resolveDisplay(
                prefs,
                selectedScope,
                gameId,
                systemId,
                globalKeys,
                menuDefaultGraphicsApi(context, prefs, gameMenuRequest, selectedScope),
            )
        }
    val statusLabel =
        when (selectedScope) {
            SettingsScope.GAME ->
                when {
                    hasGameOverride -> stringResource(R.string.profile_status_custom_game)
                    hasSystemOverride -> stringResource(R.string.profile_status_inherit_system, systemLabel)
                    else -> stringResource(R.string.profile_status_inherit_global)
                }
            SettingsScope.SYSTEM ->
                if (hasSystemOverride) {
                    stringResource(R.string.profile_status_custom_system, systemLabel)
                } else {
                    stringResource(R.string.profile_status_inherit_global)
                }
            SettingsScope.GLOBAL -> null
        }

    val overlayRevision by OverlayPreferences.revision.collectAsState()
    val activeOverlayLabel by produceState<String?>(
        initialValue = null,
        key1 = gameId,
        key2 = overlayRevision,
    ) {
        value =
            resolveActiveOverlaySummary(
                context = context,
                gameId = gameId,
                systemId = systemId,
            )
    }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .focusReturnGroup()
                .verticalScroll(rememberScrollState()),
    ) {
        SettingsScopeSelector(
            selectedScope = selectedScope,
            systemLabel = systemLabel,
            hasGameOverride = hasGameOverride,
            hasSystemOverride = hasSystemOverride,
            statusLabel = statusLabel,
            onSelectScope = { selectedScope = it },
            onApplyToSystem =
                if (selectedScope == SettingsScope.GAME) {
                    {
                        GameProfileConfig.promoteDisplayToScope(
                            prefs,
                            SettingsScope.SYSTEM,
                            systemId,
                            globalKeys,
                            scopeValues,
                        )
                        profileRevision++
                        onProfileChanged()
                        Toast.makeText(
                            context,
                            context.getString(R.string.profile_applied_toast, systemLabel),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                } else {
                    null
                },
            onApplyToGlobal =
                if (selectedScope != SettingsScope.GLOBAL) {
                    {
                        GameProfileConfig.promoteDisplayToScope(
                            prefs,
                            SettingsScope.GLOBAL,
                            systemId,
                            globalKeys,
                            scopeValues,
                        )
                        profileRevision++
                        onProfileChanged()
                        Toast.makeText(
                            context,
                            context.getString(
                                R.string.profile_applied_toast,
                                context.getString(R.string.profile_scope_global),
                            ),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                } else {
                    null
                },
            onClearScope =
                when {
                    selectedScope == SettingsScope.GAME && hasGameOverride -> {
                        {
                            GameProfileConfig.clearDisplayOverrides(prefs, SettingsScope.GAME, gameId, systemId)
                            Toast.makeText(
                                context,
                                context.getString(R.string.profile_cleared_toast),
                                Toast.LENGTH_SHORT,
                            ).show()
                            onResult { putExtra(GameMenuContract.RESULT_GAME_PROFILE_CHANGED, true) }
                        }
                    }
                    selectedScope == SettingsScope.SYSTEM && hasSystemOverride -> {
                        {
                            GameProfileConfig.clearDisplayOverrides(prefs, SettingsScope.SYSTEM, gameId, systemId)
                            Toast.makeText(
                                context,
                                context.getString(R.string.profile_cleared_toast),
                                Toast.LENGTH_SHORT,
                            ).show()
                            onResult { putExtra(GameMenuContract.RESULT_GAME_PROFILE_CHANGED, true) }
                        }
                    }
                    else -> null
                },
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        )

        key(selectedScope, profileRevision) {
            val hdModeState = rememberMemoryBooleanSettingState(scopeValues.hdMode)
            LemuroidSettingsSwitch(
                state = hdModeState,
                title = { Text(text = stringResource(id = R.string.settings_title_hd_mode)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_hd_mode)) },
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.Hd,
                        contentDescription = stringResource(id = R.string.settings_title_hd_mode),
                    )
                },
                onCheckedChange = { enabled ->
                    GameProfileConfig.saveHdMode(
                        prefs,
                        selectedScope,
                        gameId,
                        systemId,
                        globalKeys.hdModeKey,
                        enabled,
                    )
                    onResult { putExtra(GameMenuContract.RESULT_GAME_PROFILE_CHANGED, true) }
                },
            )

            val activeFilterOption = DisplayFilterCatalog.resolveOption(scopeValues.shader, isGles3)
            LemuroidSettingsMenuLink(
                enabled = !scopeValues.hdMode,
                title = { Text(text = stringResource(id = R.string.game_menu_display_filter)) },
                subtitle = {
                    Text(
                        text =
                            if (scopeValues.hdMode) {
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

            if (isGles3) {
                val casState = rememberMemoryBooleanSettingState(scopeValues.casSharpening)
                LemuroidSettingsSwitch(
                    state = casState,
                    title = { Text(text = stringResource(id = R.string.settings_title_cas_sharpening)) },
                    icon = {
                        Icon(
                            imageVector = Icons.Outlined.Deblur,
                            contentDescription = stringResource(id = R.string.settings_title_cas_sharpening),
                        )
                    },
                    onCheckedChange = { enabled ->
                        GameProfileConfig.saveCas(
                            prefs,
                            selectedScope,
                            gameId,
                            systemId,
                            globalKeys.casKey,
                            enabled,
                        )
                        onResult { putExtra(GameMenuContract.RESULT_GAME_PROFILE_CHANGED, true) }
                    },
                )
            }

            val aspectRatioSubtitleRes =
                when (scopeValues.aspectRatioMode) {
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

            val overscanSummary =
                when {
                    currentOverscanCrop.isZero -> stringResource(R.string.overscan_crop_off)
                    currentOverscanCrop.isUniform ->
                        stringResource(R.string.overscan_crop_summary_uniform, currentOverscanCrop.left)
                    else ->
                        stringResource(
                            R.string.overscan_crop_summary_edges,
                            currentOverscanCrop.left,
                            currentOverscanCrop.top,
                            currentOverscanCrop.right,
                            currentOverscanCrop.bottom,
                        )
                }
            LemuroidSettingsMenuLink(
                title = { Text(text = stringResource(id = R.string.game_menu_overscan_crop)) },
                subtitle = { Text(text = overscanSummary) },
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.Crop,
                        contentDescription = stringResource(id = R.string.game_menu_overscan_crop),
                    )
                },
                onClick = { showOverscanCropDialog = true },
            )

            val avoidCutoutState = rememberMemoryBooleanSettingState(scopeValues.avoidDisplayCutout)
            LemuroidSettingsSwitch(
                state = avoidCutoutState,
                title = { Text(text = stringResource(id = R.string.settings_title_avoid_display_cutout)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_avoid_display_cutout)) },
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.FitScreen,
                        contentDescription = stringResource(id = R.string.settings_title_avoid_display_cutout),
                    )
                },
                onCheckedChange = { enabled ->
                    GameProfileConfig.saveAvoidCutout(
                        prefs,
                        selectedScope,
                        gameId,
                        systemId,
                        globalKeys.avoidCutoutKey,
                        enabled,
                    )
                    onResult { putExtra(GameMenuContract.RESULT_GAME_PROFILE_CHANGED, true) }
                },
            )

            val screenRotationTitle = stringResource(id = R.string.settings_title_screen_rotation)
            val screenRotationValues = stringListResource(R.array.pref_key_screen_rotation_values)
            LemuroidSettingsList(
                title = { Text(text = screenRotationTitle) },
                items = stringListResource(R.array.pref_key_screen_rotation_display_names),
                state =
                    rememberMemoryIntSettingState(
                        screenRotationValues.indexOf(scopeValues.screenRotation).coerceAtLeast(0),
                    ),
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.ScreenRotation,
                        contentDescription = screenRotationTitle,
                    )
                },
                onItemSelected = { index, _ ->
                    GameProfileConfig.saveScreenRotation(
                        prefs,
                        selectedScope,
                        gameId,
                        systemId,
                        globalKeys.screenRotationKey,
                        screenRotationValues[index],
                    )
                    onResult { putExtra(GameMenuContract.RESULT_GAME_PROFILE_CHANGED, true) }
                },
            )

            val graphicsApiCoreId = gameMenuRequest.coreConfig.coreID
            val selectedDriverKey =
                remember(profileRevision, scopeValues.gpuDriverId, gameMenuRequest.activeGpuDriverKey) {
                    if (scopeValues.gpuDriverId == GameProfileConfig.GPU_DRIVER_SYSTEM) {
                        VulkanDeviceState.SYSTEM_DRIVER_KEY
                    } else {
                        GpuDriverManager(context).findDriver(scopeValues.gpuDriverId)?.cacheKey
                            ?: gameMenuRequest.activeGpuDriverKey
                    }
                }
            val graphicsApiVisible =
                remember(graphicsApiCoreId, selectedDriverKey) {
                    VulkanCoreRegistry.isApiChoiceVisible(context, graphicsApiCoreId, selectedDriverKey)
                }
            if (graphicsApiVisible) {
                val graphicsApiState = rememberMemoryIntSettingState(graphicsApiIndex(scopeValues.graphicsApi))
                GraphicsApiSetting(
                    state = graphicsApiState,
                    coreId = graphicsApiCoreId,
                    driverKey = selectedDriverKey,
                    showIcon = true,
                    onSelected = { value ->
                        GameProfileConfig.saveGraphicsApi(
                            prefs,
                            selectedScope,
                            gameId,
                            systemId,
                            globalKeys.graphicsApiKey,
                            value,
                        )
                        onResult { putExtra(GameMenuContract.RESULT_GAME_PROFILE_CHANGED, true) }
                    },
                    onRetryVulkan = {
                        onResult { putExtra(GameMenuContract.RESULT_VULKAN_RETRY, true) }
                    },
                )
            }

            if (remember(graphicsApiCoreId) { VulkanCoreRegistry.isEnabled(graphicsApiCoreId) }) {
                val gpuDriverEligible = remember(context) { GpuDriverSupport.isDeviceEligible(context) }
                val gpuDriverTitle = stringResource(id = R.string.settings_title_gpu_drivers)
                if (!gpuDriverEligible) {
                    LemuroidSettingsMenuLink(
                        enabled = false,
                        title = { Text(text = gpuDriverTitle) },
                        subtitle = { Text(text = stringResource(id = R.string.settings_gpu_driver_requires_adreno_64)) },
                        icon = {
                            Icon(
                                imageVector = Icons.Outlined.Memory,
                                contentDescription = gpuDriverTitle,
                            )
                        },
                        onClick = {},
                    )
                } else {
                    val installedDrivers = remember(profileRevision) { GpuDriverManager(context).listDrivers() }
                    val systemDriverLabel = stringResource(id = R.string.settings_gpu_driver_system)
                    val driverIds = remember(installedDrivers) {
                        listOf(GameProfileConfig.GPU_DRIVER_SYSTEM) + installedDrivers.map { it.id }
                    }
                    val driverLabels = remember(installedDrivers, systemDriverLabel) {
                        listOf(systemDriverLabel) + installedDrivers.map { it.name }
                    }
                    val selectedDriverIndex = driverIds.indexOf(scopeValues.gpuDriverId).coerceAtLeast(0)
                    val gpuDriverState = rememberMemoryIntSettingState(selectedDriverIndex)
                    LaunchedEffect(selectedDriverIndex) {
                        if (gpuDriverState.value != selectedDriverIndex) {
                            gpuDriverState.value = selectedDriverIndex
                        }
                    }
                    LemuroidSettingsList(
                        title = { Text(text = gpuDriverTitle) },
                        items = driverLabels,
                        state = gpuDriverState,
                        useSelectedValueAsSubtitle = true,
                        icon = {
                            Icon(
                                imageVector = Icons.Outlined.Memory,
                                contentDescription = gpuDriverTitle,
                            )
                        },
                        onItemSelected = { index, _ ->
                            val pickedId = driverIds.getOrElse(index) { GameProfileConfig.GPU_DRIVER_SYSTEM }
                            GameProfileConfig.saveGpuDriver(
                                prefs,
                                selectedScope,
                                gameId,
                                systemId,
                                globalKeys.gpuDriverKey,
                                pickedId,
                                commit = true,
                            )
                            onResult { putExtra(GameMenuContract.RESULT_GAME_PROFILE_CHANGED, true) }
                        },
                    )
                }
            }

            val fpsState = rememberMemoryBooleanSettingState(scopeValues.showFps)
            LemuroidSettingsSwitch(
                state = fpsState,
                title = { Text(text = stringResource(id = R.string.settings_title_show_fps)) },
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.Speed,
                        contentDescription = stringResource(id = R.string.settings_title_show_fps),
                    )
                },
                onCheckedChange = { enabled ->
                    GameProfileConfig.saveShowFps(
                        prefs,
                        selectedScope,
                        gameId,
                        systemId,
                        globalKeys.showFpsKey,
                        enabled,
                    )
                    onResult { putExtra(GameMenuContract.RESULT_GAME_PROFILE_CHANGED, true) }
                },
            )

            LemuroidSettingsMenuLink(
                title = { Text(text = stringResource(id = R.string.game_menu_overlay)) },
                subtitle = {
                    Text(
                        text = activeOverlayLabel ?: stringResource(id = R.string.overlay_none),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.Layers,
                        contentDescription = stringResource(id = R.string.game_menu_overlay),
                    )
                },
                onClick = { navController.navigateToRoute(GameMenuRoute.OVERLAY) },
            )
        }
    }

    if (showDisplayFilterSheet) {
        DisplayFilterSheet(
            selectedKey = DisplayFilterCatalog.resolveOption(scopeValues.shader, isGles3).key,
            isGles3 = isGles3,
            onSelect = { selectedKey ->
                GameProfileConfig.saveShader(
                    prefs,
                    selectedScope,
                    gameId,
                    systemId,
                    globalKeys.shaderKey,
                    selectedKey,
                )
                onResult { putExtra(GameMenuContract.RESULT_GAME_PROFILE_CHANGED, true) }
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
                                        selected = scopeValues.aspectRatioMode == modeValue,
                                        onClick = {
                                            showAspectRatioDialog = false
                                            GameProfileConfig.saveAspectRatio(
                                                prefs,
                                                selectedScope,
                                                gameId,
                                                systemId,
                                                globalKeys.aspectRatioKey,
                                                modeValue,
                                            )
                                            onResult {
                                                putExtra(GameMenuContract.RESULT_GAME_PROFILE_CHANGED, true)
                                            }
                                        },
                                        role = Role.RadioButton,
                                    )
                                    .padding(horizontal = 8.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = scopeValues.aspectRatioMode == modeValue,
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

    if (showOverscanCropDialog) {
        OverscanCropDialog(
            initialCrop = currentOverscanCrop,
            systemId = systemId,
            onDismiss = { showOverscanCropDialog = false },
            onApply = { updated, applyToSystem ->
                currentOverscanCrop = updated
                showOverscanCropDialog = false
                if (applyToSystem) {
                    OverscanCropConfig.saveForSystem(prefs, systemId, updated)
                }
                OverscanCropConfig.saveForGame(
                    prefs,
                    gameId,
                    systemId,
                    updated,
                )
                onResult {
                    putExtra(GameMenuContract.RESULT_CHANGE_OVERSCAN_CROP, updated.serialize())
                }
            },
        )
    }
}

@Composable
private fun OverscanCropDialog(
    initialCrop: OverscanCropConfig,
    systemId: String,
    onDismiss: () -> Unit,
    onApply: (OverscanCropConfig, Boolean) -> Unit,
) {
    var linkEdges by remember(initialCrop) {
        mutableStateOf(initialCrop.isUniform)
    }
    var left by remember(initialCrop) { mutableIntStateOf(initialCrop.left) }
    var top by remember(initialCrop) { mutableIntStateOf(initialCrop.top) }
    var right by remember(initialCrop) { mutableIntStateOf(initialCrop.right) }
    var bottom by remember(initialCrop) { mutableIntStateOf(initialCrop.bottom) }
    var applyToSystem by remember { mutableStateOf(false) }

    val currentConfig =
        OverscanCropConfig(left = left, top = top, right = right, bottom = bottom).clamped()
    val onToggleLink: (Boolean) -> Unit = { checked ->
        linkEdges = checked
        if (checked) {
            val unified = maxOf(left, top, right, bottom)
            left = unified
            top = unified
            right = unified
            bottom = unified
        }
    }

    LemuroidAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.game_menu_overscan_crop)) },
        text = {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.overscan_crop_dialog_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onToggleLink(!linkEdges) }
                            .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.overscan_crop_link_edges),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Switch(
                        checked = linkEdges,
                        onCheckedChange = onToggleLink,
                    )
                }

                if (linkEdges) {
                    OverscanEdgeSlider(
                        label = stringResource(R.string.overscan_crop_all_edges_label, left),
                        value = left,
                        onValueChange = { v ->
                            left = v
                            top = v
                            right = v
                            bottom = v
                        },
                    )
                } else {
                    OverscanEdgeSlider(
                        label = stringResource(R.string.overscan_crop_top_label, top),
                        value = top,
                        onValueChange = { top = it },
                    )
                    OverscanEdgeSlider(
                        label = stringResource(R.string.overscan_crop_bottom_label, bottom),
                        value = bottom,
                        onValueChange = { bottom = it },
                    )
                    OverscanEdgeSlider(
                        label = stringResource(R.string.overscan_crop_left_label, left),
                        value = left,
                        onValueChange = { left = it },
                    )
                    OverscanEdgeSlider(
                        label = stringResource(R.string.overscan_crop_right_label, right),
                        value = right,
                        onValueChange = { right = it },
                    )
                }

                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { applyToSystem = !applyToSystem }
                            .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = applyToSystem,
                        onCheckedChange = { applyToSystem = it },
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text =
                            stringResource(
                                R.string.overscan_crop_apply_system,
                                systemId.uppercase(),
                            ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    onClick = {
                        left = 0
                        top = 0
                        right = 0
                        bottom = 0
                    },
                ) {
                    Text(text = stringResource(R.string.overscan_crop_reset))
                }
                Button(onClick = { onApply(currentConfig, applyToSystem) }) {
                    Text(text = stringResource(R.string.ok))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun OverscanEdgeSlider(
    label: String,
    value: Int,
    onValueChange: (Int) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
        )
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(kotlin.math.round(it).toInt().coerceIn(0, OverscanCropConfig.MAX_CROP_PERCENT)) },
            valueRange = 0f..OverscanCropConfig.MAX_CROP_PERCENT.toFloat(),
            steps = OverscanCropConfig.MAX_CROP_PERCENT - 1,
        )
    }
}
