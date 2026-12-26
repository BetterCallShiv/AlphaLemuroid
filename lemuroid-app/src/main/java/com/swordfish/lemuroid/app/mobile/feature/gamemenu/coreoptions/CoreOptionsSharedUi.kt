package com.swordfish.lemuroid.app.mobile.feature.gamemenu.coreoptions

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.coreoptions.CoreOption
import com.swordfish.lemuroid.app.shared.coreoptions.CoreOptionsPreferenceHelper
import com.swordfish.lemuroid.app.shared.coreoptions.LemuroidCoreOption
import com.swordfish.lemuroid.app.shared.coreoptions.RendererOnlyOptions
import com.swordfish.lemuroid.app.shared.settings.ControllerConfigsManager
import com.swordfish.lemuroid.app.shared.settings.SettingsScope
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsList
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSwitch
import com.swordfish.lemuroid.app.utils.android.settings.booleanPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.indexPreferenceState
import com.swordfish.lemuroid.lib.core.CoreVariablesManager
import com.swordfish.lemuroid.lib.game.JavaGameFiles
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.VitaInstallation
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun ActiveCoreBanner(
    coreDisplayName: String,
    rendererLabel: String,
    bannerLabel: String = stringResource(R.string.core_settings_active_core_label),
    gpuDriverLabel: String? = null,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Memory,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = bannerLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = coreDisplayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                ) {
                    Text(
                        text = rendererLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            if (!gpuDriverLabel.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                ) {
                    Text(
                        text = gpuDriverLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun AllCoreOptionsHeader(
    count: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onToggle)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.core_settings_all_options_title, count),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.core_settings_all_options_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun CoreOptionsSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        placeholder = { Text(text = stringResource(R.string.core_settings_search_hint)) },
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        },
        trailingIcon =
            if (query.isNotEmpty()) {
                {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            } else {
                null
            },
        shape = RoundedCornerShape(12.dp),
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
    )
}

@Composable
fun CoreOptionsList(
    systemID: String,
    gameId: Int?,
    scope: SettingsScope,
    resetRevision: Int,
    systemDefaultMap: Map<String, String>,
    prefs: SharedPreferences,
    coreOptions: List<LemuroidCoreOption>,
    context: Context,
    lockedKey: String?,
    rendererLocks: Map<String, Set<RendererOnlyOptions.Renderer>>,
    hardcoreLocks: Set<String>,
    coreKey: String = "",
    syncRevision: Int = 0,
    vitaInstalled: Boolean = false,
) {
    if (coreOptions.isEmpty()) {
        return
    }

    for (coreOption in coreOptions) {
        val rawKey = coreOption.getKey()
        key(systemID, coreKey, gameId, scope, resetRevision, syncRevision, rawKey) {
            val prefKey = CoreVariablesManager.computeSharedPreferenceKey(rawKey, systemID, gameId, scope)
            val systemPrefKey = CoreVariablesManager.computeSharedPreferenceKey(rawKey, systemID)
            val hasGameKeyOverride =
                gameId != null &&
                    readCoreOptionValue(
                        prefs,
                        CoreVariablesManager.computeSharedPreferenceKey(rawKey, systemID, gameId, SettingsScope.GAME),
                    ) != null
            val baseDefault =
                systemDefaultMap[rawKey]
                    ?: (if (!hasGameKeyOverride) coreOption.getCurrentValue().takeIf { it.isNotEmpty() } else null)
                    ?: coreOption.getEntriesValues().firstOrNull()
                    ?: ""
            val fallbackValue =
                if (scope == SettingsScope.GAME) {
                    readCoreOptionValue(prefs, systemPrefKey) ?: baseDefault
                } else {
                    baseDefault
                }

            val rendererOnly = rendererLocks[rawKey]
            val hardcoreLocked = rawKey in hardcoreLocks
            if (coreOption.getEntriesValues().toSet() == CoreOptionsPreferenceHelper.BOOLEAN_SET) {
                LemuroidSettingsSwitch(
                    enabled = rendererOnly == null && !hardcoreLocked,
                    state = booleanPreferenceState(prefKey, fallbackValue == "enabled"),
                    title = { Text(text = coreOption.getDisplayName(context)) },
                    subtitle = lockSubtitle(false, rendererOnly, hardcoreLocked),
                )
            } else {
                val entriesValues = coreOption.getEntriesValues()
                if (entriesValues.isNotEmpty()) {
                    val defaultValue = fallbackValue.takeIf { it in entriesValues } ?: entriesValues.first()
                    val apiLocked = rawKey == lockedKey
                    val locked = apiLocked || rendererOnly != null || hardcoreLocked
                    val entries = coreOption.getEntries(context)
                    val items =
                        if (vitaInstalled && scope == SettingsScope.GAME && rawKey == VitaInstallation.RUN_MODE_KEY) {
                            entries.mapIndexed { index, label ->
                                if (entriesValues.getOrNull(index) == VitaInstallation.RUN_MODE_INSTALL) {
                                    stringResource(R.string.vita_run_mode_installed)
                                } else {
                                    label
                                }
                            }
                        } else {
                            entries
                        }
                    if (rawKey == JavaGameFiles.SCREEN_KEY) {
                        JavaScreenSizeOption(
                            prefs = prefs,
                            prefKey = prefKey,
                            fallbackValue = fallbackValue,
                            listedValues = entriesValues,
                            listedItems = items,
                            enabled = !locked,
                            title = { Text(text = coreOption.getDisplayName(context)) },
                            subtitle = lockSubtitle(apiLocked, rendererOnly, hardcoreLocked),
                        )
                    } else {
                        LemuroidSettingsList(
                            enabled = !locked,
                            title = { Text(text = coreOption.getDisplayName(context)) },
                            items = items,
                            state = indexPreferenceState(prefKey, defaultValue, entriesValues),
                            useSelectedValueAsSubtitle = !locked,
                            subtitle = lockSubtitle(apiLocked, rendererOnly, hardcoreLocked),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun rememberVitaInstalled(
    game: Game?,
    revision: Int,
): Boolean {
    val context = LocalContext.current
    val installed by produceState(false, game?.id, game?.fileUri, revision) {
        value =
            game != null &&
            VitaInstallation.isVita(game) &&
            withContext(Dispatchers.IO) {
                runCatching {
                    VitaInstallation.isInstalled(
                        DirectoriesManager(context.applicationContext).getSystemDirectory(),
                        VitaInstallation.readTitleId(context.applicationContext, game),
                    )
                }.getOrDefault(false)
            }
    }
    return installed
}

@Composable
fun RawCoreOptionsList(
    systemID: String,
    gameId: Int?,
    scope: SettingsScope,
    resetRevision: Int,
    systemDefaultMap: Map<String, String>,
    prefs: SharedPreferences,
    coreOptions: List<CoreOption>,
    lockedKey: String?,
    rendererLocks: Map<String, Set<RendererOnlyOptions.Renderer>>,
    hardcoreLocks: Set<String>,
    coreKey: String = "",
    syncRevision: Int = 0,
    vitaInstalled: Boolean = false,
) {
    for (coreOption in coreOptions) {
        val entriesValues = coreOption.optionValues
        if (entriesValues.size < 2) continue
        val rawKey = coreOption.variable.key
        key(systemID, coreKey, gameId, scope, resetRevision, syncRevision, rawKey) {
            val prefKey = CoreVariablesManager.computeSharedPreferenceKey(rawKey, systemID, gameId, scope)
            val systemPrefKey = CoreVariablesManager.computeSharedPreferenceKey(rawKey, systemID)
            val hasGameKeyOverride =
                gameId != null &&
                    readCoreOptionValue(
                        prefs,
                        CoreVariablesManager.computeSharedPreferenceKey(rawKey, systemID, gameId, SettingsScope.GAME),
                    ) != null
            val baseDefault =
                systemDefaultMap[rawKey]
                    ?: (if (!hasGameKeyOverride) coreOption.variable.value.takeIf { it.isNotEmpty() } else null)
                    ?: entriesValues.first()
            val fallbackValue =
                if (scope == SettingsScope.GAME) {
                    readCoreOptionValue(prefs, systemPrefKey) ?: baseDefault
                } else {
                    baseDefault
                }

            val rendererOnly = rendererLocks[rawKey]
            val hardcoreLocked = rawKey in hardcoreLocks
            if (entriesValues.toSet() == CoreOptionsPreferenceHelper.BOOLEAN_SET) {
                LemuroidSettingsSwitch(
                    enabled = rendererOnly == null && !hardcoreLocked,
                    state = booleanPreferenceState(prefKey, fallbackValue == "enabled"),
                    title = { Text(text = coreOption.name) },
                    subtitle = lockSubtitle(false, rendererOnly, hardcoreLocked),
                )
            } else {
                val defaultValue = fallbackValue.takeIf { it in entriesValues } ?: entriesValues.first()
                val formattedItems =
                    remember(entriesValues) {
                        entriesValues.map { raw ->
                            raw.replace('_', ' ').replaceFirstChar { ch ->
                                if (ch.isLowerCase()) ch.titlecase(Locale.getDefault()) else ch.toString()
                            }
                        }
                    }
                val items =
                    if (vitaInstalled && scope == SettingsScope.GAME && rawKey == VitaInstallation.RUN_MODE_KEY) {
                        formattedItems.mapIndexed { index, label ->
                            if (entriesValues.getOrNull(index) == VitaInstallation.RUN_MODE_INSTALL) {
                                stringResource(R.string.vita_run_mode_installed)
                            } else {
                                label
                            }
                        }
                    } else {
                        formattedItems
                    }
                val apiLocked = rawKey == lockedKey
                val locked = apiLocked || rendererOnly != null || hardcoreLocked
                LemuroidSettingsList(
                    enabled = !locked,
                    title = { Text(text = coreOption.name) },
                    items = items,
                    state = indexPreferenceState(prefKey, defaultValue, entriesValues),
                    useSelectedValueAsSubtitle = !locked,
                    subtitle = lockSubtitle(apiLocked, rendererOnly, hardcoreLocked),
                )
            }
        }
    }
}

@Composable
fun CoreControllersOptions(
    systemID: String,
    coreConfig: SystemCoreConfig,
    connectedGamePads: Int,
    context: Context,
    resetRevision: Int = 0,
    includeHeader: Boolean = true,
    gameId: Int? = null,
    scope: SettingsScope = SettingsScope.SYSTEM,
    includeSharedSwitches: Boolean = true,
) {
    val prefs = remember(context) { SharedPreferencesHelper.getSharedPreferences(context) }
    val controllers = coreConfig.controllerConfigs
    val showPsxLeftJoystick = includeSharedSwitches && systemID == SystemID.PSX.dbname
    val showSwapThreeDsDpadJoystick = includeSharedSwitches && systemID == SystemID.NINTENDO_3DS.dbname
    val visibleControllers =
        (0 until maxOf(1, connectedGamePads))
            .map { it to controllers[it] }
            .filter { (_, list) -> list != null && list.size >= 2 }

    if (visibleControllers.isEmpty() && !showPsxLeftJoystick && !showSwapThreeDsDpadJoystick) {
        return
    }

    val content: @Composable () -> Unit = {
        visibleControllers.forEach { (port, controllerConfigs) ->
            key(systemID, coreConfig.coreID, port, gameId, scope, resetRevision) {
                val controllerTitle = context.getString(R.string.core_settings_controller, (port + 1).toString())
                LemuroidSettingsList(
                    title = { Text(text = controllerTitle) },
                    items = controllerConfigs!!.map { stringResource(id = it.displayName) },
                    state =
                        indexPreferenceState(
                            ControllerConfigsManager.getSharedPreferencesId(
                                systemID,
                                coreConfig.coreID,
                                port,
                                gameId,
                                scope,
                            ),
                            ControllerConfigsManager.resolveControllerConfig(
                                prefs,
                                systemID,
                                coreConfig.coreID,
                                port,
                                controllerConfigs,
                            ).name,
                            controllerConfigs.map { it.name },
                        ),
                )
            }
        }
        if (showPsxLeftJoystick) {
            key(systemID, resetRevision, "psx_left_joystick") {
                LemuroidSettingsSwitch(
                    state = booleanPreferenceState(R.string.pref_key_psx_left_joystick, false),
                    title = { Text(text = stringResource(id = R.string.settings_title_psx_left_joystick)) },
                )
            }
        }
        if (showSwapThreeDsDpadJoystick) {
            key(systemID, resetRevision, "swap_3ds_dpad_joystick") {
                LemuroidSettingsSwitch(
                    state = booleanPreferenceState(R.string.pref_key_swap_3ds_dpad_joystick, false),
                    title = { Text(text = stringResource(id = R.string.settings_title_swap_3ds_dpad_joystick)) },
                )
            }
        }
    }

    if (includeHeader) {
        LemuroidSettingsGroup(
            title = { Text(text = stringResource(R.string.core_settings_category_controllers)) },
        ) {
            content()
        }
    } else {
        content()
    }
}

fun lockSubtitle(
    apiLocked: Boolean,
    rendererOnly: Set<RendererOnlyOptions.Renderer>?,
    hardcoreLocked: Boolean,
): (@Composable () -> Unit)? =
    when {
        hardcoreLocked -> {
            { Text(text = stringResource(R.string.game_menu_disabled_in_hardcore)) }
        }
        apiLocked -> {
            { Text(text = stringResource(R.string.core_settings_controlled_by_graphics_api)) }
        }
        rendererOnly != null -> {
            { Text(text = RendererOnlyOptions.subtitle(LocalContext.current, rendererOnly)) }
        }
        else -> null
    }
