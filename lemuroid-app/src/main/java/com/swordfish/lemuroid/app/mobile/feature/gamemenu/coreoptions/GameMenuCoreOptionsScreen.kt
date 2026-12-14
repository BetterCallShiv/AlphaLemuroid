package com.swordfish.lemuroid.app.mobile.feature.gamemenu.coreoptions

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.GameMenuActivity
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.SettingsScopeSelector
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.vulkanSessionLabel
import com.swordfish.lemuroid.app.shared.GameMenuContract
import com.swordfish.lemuroid.app.shared.coreoptions.CoreOption
import com.swordfish.lemuroid.app.shared.coreoptions.CoreOptionsPreferenceHelper
import com.swordfish.lemuroid.app.shared.coreoptions.LemuroidCoreOption
import com.swordfish.lemuroid.app.shared.coreoptions.RendererOnlyOptions
import com.swordfish.lemuroid.app.shared.settings.ControllerConfigsManager
import com.swordfish.lemuroid.app.shared.settings.SettingsScope
import com.swordfish.lemuroid.app.shared.vulkan.VulkanCoreRegistry
import com.swordfish.lemuroid.app.utils.android.getGLSLVersion
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsList
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSwitch
import com.swordfish.lemuroid.app.utils.android.settings.booleanPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.indexPreferenceState
import com.swordfish.lemuroid.lib.core.CoreVariablesManager
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import java.util.Locale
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
    val isGles3 = remember(context) { context.getGLSLVersion() >= 3 }
    val connectedGamePads by viewModel.connectedGamePads.collectAsState(0)

    var selectedScope by rememberSaveable { mutableStateOf(SettingsScope.GAME) }
    var coreRevision by remember { mutableIntStateOf(0) }
    var resetRevision by remember { mutableIntStateOf(0) }

    DisposableEffect(prefs) {
        val listener =
            SharedPreferences.OnSharedPreferenceChangeListener { _, changedKey ->
                if (changedKey != null && changedKey.startsWith("cv_")) {
                    coreRevision++
                    onProfileChanged()
                }
            }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    val hasGameOverride =
        remember(coreRevision, gameId) {
            CoreVariablesManager.hasGameOverrides(prefs, gameId)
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
    var showAllCoreOptions by remember(curatedOptions.isEmpty()) {
        mutableStateOf(curatedOptions.isEmpty() && extraOptions.isNotEmpty())
    }
    var searchQuery by remember { mutableStateOf("") }
    var showResetConfirm by remember { mutableStateOf(false) }
    val graphicsApiLockedKey =
        remember(selectedScope, gameMenuRequest) {
            VulkanCoreRegistry.lockedOptionKey(
                context,
                gameMenuRequest.coreConfig.coreID,
                isVulkanSelectedForMenu(context, prefs, gameMenuRequest, selectedScope),
            )
        }
    val rendererLocks =
        remember(selectedScope, gameMenuRequest, coreRevision, resetRevision) {
            rendererOptionLocks(context, prefs, gameMenuRequest, selectedScope)
        }

    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        ActiveCoreBanner(
            coreDisplayName = gameMenuRequest.coreConfig.coreID.coreDisplayName,
            rendererLabel =
                if (gameMenuRequest.vulkanSession) {
                    remember(context) { vulkanSessionLabel(context) }
                } else {
                    stringResource(
                        if (isGles3) R.string.core_settings_renderer_gles3 else R.string.core_settings_renderer_gles2,
                    )
                },
        )

        if (curatedOptions.isNotEmpty() || extraOptions.isNotEmpty()) {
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

        CoreOptions(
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
        )
        ControllersOptions(gameMenuRequest, maxOf(1, connectedGamePads), context)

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
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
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
                            if (searchQuery.isNotEmpty()) {
                                {
                                    IconButton(onClick = { searchQuery = "" }) {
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
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp),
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

                RawCoreOptions(
                    systemID = systemId,
                    gameId = gameId,
                    scope = selectedScope,
                    resetRevision = resetRevision,
                    systemDefaultMap = systemDefaultMap,
                    prefs = prefs,
                    coreOptions = filteredExtraOptions,
                    lockedKey = graphicsApiLockedKey,
                    rendererLocks = rendererLocks,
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

@Composable
private fun ActiveCoreBanner(
    coreDisplayName: String,
    rendererLabel: String,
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
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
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
                    text = stringResource(R.string.core_settings_active_core_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun AllCoreOptionsHeader(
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

private fun readPrefCoreValue(
    prefs: SharedPreferences,
    prefKey: String,
): String? =
    when (val value = prefs.all[prefKey]) {
        is Boolean -> if (value) "enabled" else "disabled"
        is String -> value
        else -> null
    }

@Composable
private fun CoreOptions(
    systemID: String,
    gameId: Int,
    scope: SettingsScope,
    resetRevision: Int,
    systemDefaultMap: Map<String, String>,
    prefs: SharedPreferences,
    coreOptions: List<LemuroidCoreOption>,
    context: Context,
    lockedKey: String?,
    rendererLocks: Map<String, Set<RendererOnlyOptions.Renderer>>,
) {
    if (coreOptions.isEmpty()) {
        return
    }

    for (coreOption in coreOptions) {
        val rawKey = coreOption.getKey()
        key(scope, resetRevision, rawKey) {
            val prefKey = CoreVariablesManager.computeSharedPreferenceKey(rawKey, systemID, gameId, scope)
            val systemPrefKey = CoreVariablesManager.computeSharedPreferenceKey(rawKey, systemID)
            val gamePrefKey = CoreVariablesManager.computeSharedPreferenceKey(rawKey, systemID, gameId, SettingsScope.GAME)
            val hasGameKeyOverride = readPrefCoreValue(prefs, gamePrefKey) != null
            val baseDefault =
                systemDefaultMap[rawKey]
                    ?: (if (!hasGameKeyOverride) coreOption.getCurrentValue().takeIf { it.isNotEmpty() } else null)
                    ?: coreOption.getEntriesValues().firstOrNull()
                    ?: ""
            val fallbackValue =
                if (scope == SettingsScope.GAME) {
                    readPrefCoreValue(prefs, systemPrefKey) ?: baseDefault
                } else {
                    baseDefault
                }

            val rendererOnly = rendererLocks[rawKey]
            if (coreOption.getEntriesValues().toSet() == CoreOptionsPreferenceHelper.BOOLEAN_SET) {
                LemuroidSettingsSwitch(
                    enabled = rendererOnly == null,
                    state = booleanPreferenceState(prefKey, fallbackValue == "enabled"),
                    title = { Text(text = coreOption.getDisplayName(context)) },
                    subtitle = lockSubtitle(false, rendererOnly),
                )
            } else {
                val entriesValues = coreOption.getEntriesValues()
                if (entriesValues.isNotEmpty()) {
                    val defaultValue = fallbackValue.takeIf { it in entriesValues } ?: entriesValues.first()
                    val apiLocked = rawKey == lockedKey
                    val locked = apiLocked || rendererOnly != null
                    LemuroidSettingsList(
                        enabled = !locked,
                        title = { Text(text = coreOption.getDisplayName(context)) },
                        items = coreOption.getEntries(context),
                        state = indexPreferenceState(prefKey, defaultValue, entriesValues),
                        useSelectedValueAsSubtitle = !locked,
                        subtitle = lockSubtitle(apiLocked, rendererOnly),
                    )
                }
            }
        }
    }
}

@Composable
private fun RawCoreOptions(
    systemID: String,
    gameId: Int,
    scope: SettingsScope,
    resetRevision: Int,
    systemDefaultMap: Map<String, String>,
    prefs: SharedPreferences,
    coreOptions: List<CoreOption>,
    lockedKey: String?,
    rendererLocks: Map<String, Set<RendererOnlyOptions.Renderer>>,
) {
    for (coreOption in coreOptions) {
        val entriesValues = coreOption.optionValues
        if (entriesValues.size < 2) continue
        val rawKey = coreOption.variable.key
        key(scope, resetRevision, rawKey) {
            val prefKey = CoreVariablesManager.computeSharedPreferenceKey(rawKey, systemID, gameId, scope)
            val systemPrefKey = CoreVariablesManager.computeSharedPreferenceKey(rawKey, systemID)
            val gamePrefKey = CoreVariablesManager.computeSharedPreferenceKey(rawKey, systemID, gameId, SettingsScope.GAME)
            val hasGameKeyOverride = readPrefCoreValue(prefs, gamePrefKey) != null
            val baseDefault =
                systemDefaultMap[rawKey]
                    ?: (if (!hasGameKeyOverride) coreOption.variable.value.takeIf { it.isNotEmpty() } else null)
                    ?: entriesValues.first()
            val fallbackValue =
                if (scope == SettingsScope.GAME) {
                    readPrefCoreValue(prefs, systemPrefKey) ?: baseDefault
                } else {
                    baseDefault
                }

            val rendererOnly = rendererLocks[rawKey]
            if (entriesValues.toSet() == CoreOptionsPreferenceHelper.BOOLEAN_SET) {
                LemuroidSettingsSwitch(
                    enabled = rendererOnly == null,
                    state = booleanPreferenceState(prefKey, fallbackValue == "enabled"),
                    title = { Text(text = coreOption.name) },
                    subtitle = lockSubtitle(false, rendererOnly),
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
                val apiLocked = rawKey == lockedKey
                val locked = apiLocked || rendererOnly != null
                LemuroidSettingsList(
                    enabled = !locked,
                    title = { Text(text = coreOption.name) },
                    items = formattedItems,
                    state = indexPreferenceState(prefKey, defaultValue, entriesValues),
                    useSelectedValueAsSubtitle = !locked,
                    subtitle = lockSubtitle(apiLocked, rendererOnly),
                )
            }
        }
    }
}

private fun lockSubtitle(
    apiLocked: Boolean,
    rendererOnly: Set<RendererOnlyOptions.Renderer>?,
): (@Composable () -> Unit)? =
    when {
        apiLocked -> {
            { Text(text = stringResource(R.string.core_settings_controlled_by_graphics_api)) }
        }
        rendererOnly != null -> {
            { Text(text = RendererOnlyOptions.subtitle(LocalContext.current, rendererOnly)) }
        }
        else -> null
    }

@Composable
private fun ControllersOptions(
    gameMenuRequest: GameMenuActivity.GameMenuRequest,
    connectedGamePads: Int,
    context: Context,
) {
    val controllers = gameMenuRequest.coreConfig.controllerConfigs

    val showPsxLeftJoystick = gameMenuRequest.game.systemId == SystemID.PSX.dbname
    val visibleControllers =
        (0 until connectedGamePads)
            .map { it to controllers[it] }
            .filter { (_, controllers) -> controllers != null && controllers.size >= 2 }

    if (visibleControllers.isEmpty() && !showPsxLeftJoystick) {
        return
    }

    LemuroidSettingsGroup(
        title = { Text(text = stringResource(R.string.core_settings_category_controllers)) },
    ) {
        visibleControllers.forEach { (port, controllerConfigs) ->
            LemuroidSettingsList(
                title = { Text(text = context.getString(R.string.core_settings_controller, (port + 1).toString())) },
                items = controllerConfigs!!.map { stringResource(id = it.displayName) },
                state =
                    indexPreferenceState(
                        ControllerConfigsManager.getSharedPreferencesId(
                            gameMenuRequest.game.systemId,
                            gameMenuRequest.coreConfig.coreID,
                            port,
                        ),
                        controllerConfigs.map { it.name }.first(),
                        controllerConfigs.map { it.name },
                    ),
            )
        }
        if (showPsxLeftJoystick) {
            LemuroidSettingsSwitch(
                state = booleanPreferenceState(R.string.pref_key_psx_left_joystick, false),
                title = { Text(text = stringResource(id = R.string.settings_title_psx_left_joystick)) },
            )
        }
    }
}
