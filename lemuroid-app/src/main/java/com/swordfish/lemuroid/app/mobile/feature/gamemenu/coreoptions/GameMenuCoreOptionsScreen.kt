package com.swordfish.lemuroid.app.mobile.feature.gamemenu.coreoptions

import android.content.Intent
import android.content.SharedPreferences
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.GameMenuActivity
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.SettingsScopeSelector
import com.swordfish.lemuroid.app.mobile.feature.settings.threeds.ThreeDsSystemSettingsSection
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.activeRendererLabel
import com.swordfish.lemuroid.app.shared.GameMenuContract
import com.swordfish.lemuroid.app.shared.coreoptions.HardcoreOptions
import com.swordfish.lemuroid.app.shared.settings.ControllerConfigsManager
import com.swordfish.lemuroid.app.shared.settings.SettingsScope
import com.swordfish.lemuroid.app.shared.vulkan.VulkanCoreRegistry
import com.swordfish.lemuroid.lib.core.CoreVariablesManager
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import kotlinx.coroutines.delay
import kotlin.reflect.KFunction1

@Composable
fun GameMenuCoreOptionsScreen(
    viewModel: GameMenuCoreOptionsViewModel,
    gameMenuRequest: GameMenuActivity.GameMenuRequest,
    onResult: KFunction1<Intent.() -> Unit, Unit>,
    onProfileChanged: () -> Unit = {},
) {
    val context = LocalContext.current
    val prefs = remember { SharedPreferencesHelper.getSharedPreferences(context) }
    val gameId = gameMenuRequest.game.id
    val systemId = gameMenuRequest.game.systemId
    val systemLabel =
        remember(systemId) {
            GameSystem.findById(systemId)
        }?.let { stringResource(it.shortTitleResId) } ?: systemId.uppercase()
    val systemDefaultMap =
        remember(gameMenuRequest) {
            gameMenuRequest.coreConfig.defaultSettings.associate { it.key to it.value }
        }
    val connectedGamePads by viewModel.connectedGamePads.collectAsState(0)

    var selectedScope by rememberSaveable { mutableStateOf(SettingsScope.GAME) }
    var coreRevision by remember { mutableIntStateOf(0) }
    var syncRevision by remember { mutableIntStateOf(0) }
    var resetRevision by remember { mutableIntStateOf(0) }

    LaunchedEffect(coreRevision) {
        if (coreRevision > 0) {
            delay(250)
            syncRevision = coreRevision
        }
    }

    DisposableEffect(prefs) {
        val listener =
            SharedPreferences.OnSharedPreferenceChangeListener { _, changedKey ->
                if (changedKey != null && changedKey.startsWith("cv_")) {
                    coreRevision++
                    onProfileChanged()
                } else if (changedKey != null && changedKey.startsWith(ControllerConfigsManager.CONTROLLER_PREFIX)) {
                    coreRevision++
                }
            }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    val hasGameOverride =
        remember(coreRevision, gameId) {
            CoreVariablesManager.hasGameOverrides(prefs, gameId) ||
                ControllerConfigsManager.hasGameControllerOverrides(prefs, gameId)
        }
    val hasSystemOverride =
        remember(coreRevision, systemId) {
            CoreVariablesManager.hasSystemOverrides(prefs, systemId)
        }
    val statusLabel =
        when (selectedScope) {
            SettingsScope.GAME ->
                when {
                    hasGameOverride -> stringResource(R.string.profile_status_custom_game)
                    hasSystemOverride -> stringResource(R.string.profile_status_inherit_system, systemLabel)
                    else -> stringResource(R.string.profile_status_inherit_core)
                }
            else ->
                if (hasSystemOverride) {
                    stringResource(R.string.profile_status_custom_system, systemLabel)
                } else {
                    stringResource(R.string.profile_status_inherit_core)
                }
        }

    val curatedOptions =
        remember(gameMenuRequest) {
            gameMenuRequest.coreOptions + gameMenuRequest.advancedCoreOptions
        }
    val extraOptions = gameMenuRequest.allCoreOptions
    val hasControllerChoice =
        remember(gameMenuRequest) {
            gameMenuRequest.coreConfig.controllerConfigs.values.any { it.size >= 2 }
        }
    var showAllCoreOptions by remember(curatedOptions.isEmpty()) {
        mutableStateOf(curatedOptions.isEmpty() && extraOptions.isNotEmpty())
    }
    var searchQuery by remember { mutableStateOf("") }
    var showResetConfirm by remember { mutableStateOf(false) }
    val graphicsApiLockedKey =
        remember(selectedScope, gameMenuRequest, coreRevision, resetRevision) {
            VulkanCoreRegistry.lockedOptionKey(
                context,
                gameMenuRequest.coreConfig.coreID,
                isVulkanSelectedForMenu(context, prefs, gameMenuRequest, selectedScope),
                gameMenuRequest.activeGpuDriverKey,
            )
        }
    val rendererLocks =
        remember(selectedScope, gameMenuRequest, coreRevision, resetRevision) {
            rendererOptionLocks(context, prefs, gameMenuRequest, selectedScope)
        }
    val hardcoreLocks =
        remember(gameMenuRequest) {
            HardcoreOptions.lockedKeys(context, gameMenuRequest.coreConfig.coreID)
        }

    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        ActiveCoreBanner(
            coreDisplayName = gameMenuRequest.coreConfig.coreID.coreDisplayName,
            rendererLabel =
                remember(
                    context,
                    gameMenuRequest.vulkanSession,
                    gameMenuRequest.coreConfig.coreID,
                    gameMenuRequest.activeGpuDriverKey,
                ) {
                    activeRendererLabel(
                        context = context,
                        useVulkan = gameMenuRequest.vulkanSession,
                        coreId = gameMenuRequest.coreConfig.coreID,
                        activeDriverKey = gameMenuRequest.activeGpuDriverKey,
                    )
                },
            gpuDriverLabel = if (gameMenuRequest.vulkanSession) gameMenuRequest.activeGpuDriverName else null,
        )

        if (curatedOptions.isNotEmpty() || extraOptions.isNotEmpty() || hasControllerChoice) {
            SettingsScopeSelector(
                selectedScope = selectedScope,
                availableScopes = listOf(SettingsScope.GAME, SettingsScope.SYSTEM),
                systemLabel = systemLabel,
                hasGameOverride = hasGameOverride,
                hasSystemOverride = hasSystemOverride,
                statusLabel = statusLabel,
                onSelectScope = { selectedScope = it },
                onApplyToSystem =
                    if (selectedScope == SettingsScope.GAME && hasGameOverride) {
                        {
                            CoreVariablesManager.promoteGameOverridesToSystem(prefs, systemId, gameId)
                            ControllerConfigsManager.promoteGameControllersToSystem(prefs, systemId, gameId)
                            resetRevision++
                            coreRevision++
                            Toast.makeText(
                                context,
                                context.getString(R.string.profile_applied_toast, systemLabel),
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
                                CoreVariablesManager.clearCustomCoreVariables(
                                    prefs,
                                    systemId,
                                    gameId,
                                    SettingsScope.GAME,
                                )
                                ControllerConfigsManager.clearGameControllerConfigs(prefs, listOf(gameId))
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.profile_cleared_toast),
                                    Toast.LENGTH_SHORT,
                                ).show()
                                onResult { putExtra(GameMenuContract.RESULT_RESET_CORE_OPTIONS, true) }
                            }
                        }
                        selectedScope == SettingsScope.SYSTEM && hasSystemOverride -> {
                            {
                                CoreVariablesManager.clearCustomCoreVariables(
                                    prefs,
                                    systemId,
                                    gameId,
                                    SettingsScope.SYSTEM,
                                )
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.profile_cleared_toast),
                                    Toast.LENGTH_SHORT,
                                ).show()
                                onResult { putExtra(GameMenuContract.RESULT_RESET_CORE_OPTIONS, true) }
                            }
                        }
                        else -> null
                    },
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
            )
        }

        val vitaInstalled = rememberVitaInstalled(gameMenuRequest.game, resetRevision)

        CoreOptionsList(
            systemID = systemId,
            gameId = gameId,
            scope = selectedScope,
            resetRevision = resetRevision,
            systemDefaultMap = systemDefaultMap,
            prefs = prefs,
            coreOptions = curatedOptions,
            context = context,
            lockedKey = graphicsApiLockedKey,
            rendererLocks = rendererLocks,
            hardcoreLocks = hardcoreLocks,
            coreKey = gameMenuRequest.coreConfig.coreID.coreName,
            syncRevision = syncRevision,
            vitaInstalled = vitaInstalled,
        )
        CoreControllersOptions(
            systemID = systemId,
            coreConfig = gameMenuRequest.coreConfig,
            connectedGamePads = connectedGamePads,
            context = context,
            resetRevision = resetRevision,
            gameId = gameId,
            scope = selectedScope,
        )

        if (systemId == SystemID.NINTENDO_3DS.dbname) {
            val coreId = gameMenuRequest.coreConfig.coreID
            LaunchedEffect(coreId) {
                viewModel.loadThreeDsState(coreId)
            }
            val threeDsState = viewModel.threeDsUiState.collectAsState().value
            ThreeDsSystemSettingsSection(
                nicknameState = threeDsState.nicknameState,
                nandStatus = threeDsState.nandStatus,
                isUpdating = threeDsState.isUpdatingFiles,
                savedToastResId = R.string.threeds_nickname_saved_restart_hint,
                showRestartHintForSystemFiles = true,
                onSaveNickname = { rawNickname, onComplete ->
                    viewModel.saveThreeDsNickname(rawNickname, coreId, onComplete)
                },
                onImportUris = { uris, onComplete ->
                    viewModel.importThreeDsUris(uris, coreId, onComplete)
                },
                onImportFolder = { treeUri, onComplete ->
                    viewModel.importThreeDsFolder(treeUri, coreId, onComplete)
                },
                onClearSystemFiles = { onComplete ->
                    viewModel.clearThreeDsSystemFiles(coreId, onComplete)
                },
            )
        }

        if (extraOptions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 14.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )
            AllCoreOptionsHeader(
                count = extraOptions.size,
                expanded = showAllCoreOptions,
                onToggle = { showAllCoreOptions = !showAllCoreOptions },
            )
            if (showAllCoreOptions) {
                if (extraOptions.size >= 8) {
                    CoreOptionsSearchField(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                    )
                }

                val trimmedQuery = searchQuery.trim()
                val filteredExtraOptions =
                    remember(extraOptions, trimmedQuery) {
                        if (trimmedQuery.isEmpty()) {
                            extraOptions
                        } else {
                            extraOptions.filter { option ->
                                option.name.contains(trimmedQuery, ignoreCase = true) ||
                                    option.variable.key.contains(trimmedQuery, ignoreCase = true)
                            }
                        }
                    }

                RawCoreOptionsList(
                    systemID = systemId,
                    gameId = gameId,
                    scope = selectedScope,
                    resetRevision = resetRevision,
                    systemDefaultMap = systemDefaultMap,
                    prefs = prefs,
                    coreOptions = filteredExtraOptions,
                    lockedKey = graphicsApiLockedKey,
                    rendererLocks = rendererLocks,
                    hardcoreLocks = hardcoreLocks,
                    coreKey = gameMenuRequest.coreConfig.coreID.coreName,
                    syncRevision = syncRevision,
                    vitaInstalled = vitaInstalled,
                )
            }
        }

        if (curatedOptions.isNotEmpty() || extraOptions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = { showResetConfirm = true },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.RestartAlt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(R.string.core_settings_reset_defaults))
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (showResetConfirm) {
        LemuroidAlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(text = stringResource(R.string.core_settings_reset_confirm_title)) },
            text = {
                Text(
                    text =
                        stringResource(
                            R.string.core_settings_reset_confirm_message,
                            gameMenuRequest.coreConfig.coreID.coreDisplayName,
                        ),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirm = false
                        CoreVariablesManager.clearCustomCoreVariables(
                            prefs,
                            systemId,
                            gameId,
                            selectedScope,
                        )
                        if (selectedScope == SettingsScope.GAME) {
                            ControllerConfigsManager.clearGameControllerConfigs(prefs, listOf(gameId))
                        }
                        Toast.makeText(
                            context,
                            context.getString(R.string.core_settings_reset_toast),
                            Toast.LENGTH_SHORT,
                        ).show()
                        onResult { putExtra(GameMenuContract.RESULT_RESET_CORE_OPTIONS, true) }
                    },
                ) {
                    Text(text = stringResource(R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text(text = stringResource(R.string.cancel))
                }
            },
        )
    }
}
