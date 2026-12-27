package com.swordfish.lemuroid.app.mobile.feature.settings.coresettings

import android.content.SharedPreferences
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavController
import com.alorma.compose.settings.storage.memory.rememberMemoryIntSettingState
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.coreoptions.ActiveCoreBanner
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.coreoptions.AllCoreOptionsHeader
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.coreoptions.CoreControllersOptions
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.coreoptions.CoreOptionsList
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.coreoptions.CoreOptionsSearchField
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.coreoptions.RawCoreOptionsList
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.coreoptions.defaultGraphicsApiForScope
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.coreoptions.rememberVitaInstalled
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.coreoptions.rendererOptionLocksForCore
import com.swordfish.lemuroid.app.mobile.feature.main.MainRoute
import com.swordfish.lemuroid.app.mobile.feature.main.navigateToSettingsRoute
import com.swordfish.lemuroid.app.mobile.feature.settings.SettingsManager
import com.swordfish.lemuroid.app.mobile.feature.settings.search.SettingsSearchIds
import com.swordfish.lemuroid.app.mobile.feature.settings.threeds.ThreeDsSystemSettingsSection
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.activeRendererLabel
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.vulkanUnavailableRes
import com.swordfish.lemuroid.app.mobile.shared.controller.RegisterControllerScrollTarget
import com.swordfish.lemuroid.app.mobile.shared.controller.trackControllerTextInputFocus
import com.swordfish.lemuroid.app.shared.coreoptions.HardcoreOptions
import com.swordfish.lemuroid.app.shared.settings.ControllerConfigsManager
import com.swordfish.lemuroid.app.shared.settings.GameProfileConfig
import com.swordfish.lemuroid.app.shared.settings.SettingsScope
import com.swordfish.lemuroid.app.shared.vulkan.GpuDriverSupport
import com.swordfish.lemuroid.app.shared.vulkan.VulkanCoreRegistry
import com.swordfish.lemuroid.app.shared.vulkan.VulkanDeviceState
import com.swordfish.lemuroid.app.utils.android.ComposableLifecycle
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsList
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsMenuLink
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsPage
import com.swordfish.lemuroid.app.utils.android.settings.settingsHighlightTarget
import com.swordfish.lemuroid.lib.core.CoreVariablesManager
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.vulkan.GpuDriverManager
import kotlinx.coroutines.delay

@Composable
fun CoreSettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: CoreSettingsViewModel,
    navController: NavController,
    highlightKey: String? = null,
) {
    val context = LocalContext.current
    val prefs = remember(context) { SharedPreferencesHelper.getSharedPreferences(context) }
    val hubState by viewModel.hubState.collectAsState()
    val isTransferOperating by viewModel.isTransferOperating.collectAsState()
    val transferController = rememberCoreSettingsTransferController(viewModel = viewModel)
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var modifiedOnly by rememberSaveable { mutableStateOf(false) }
    var showResetAllDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refreshHub()
    }

    ComposableLifecycle { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) {
            viewModel.refreshHub()
        }
    }

    DisposableEffect(prefs) {
        val listener =
            SharedPreferences.OnSharedPreferenceChangeListener { _, changedKey ->
                if (changedKey == null || isCoreRelatedPrefKey(changedKey)) {
                    viewModel.refreshHub()
                }
            }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    val trimmedQuery = searchQuery.trim()
    val filteredItems =
        remember(hubState.items, trimmedQuery, modifiedOnly, context) {
            hubState.items.filter { item ->
                if (modifiedOnly && !item.isModified) return@filter false
                if (trimmedQuery.isEmpty()) return@filter true
                val fullTitle = context.getString(item.system.titleResId)
                val shortTitle = context.getString(item.system.shortTitleResId)
                fullTitle.contains(trimmedQuery, ignoreCase = true) ||
                    shortTitle.contains(trimmedQuery, ignoreCase = true) ||
                    item.system.id.dbname.contains(trimmedQuery, ignoreCase = true) ||
                    item.installedCores.any {
                        it.coreID.coreDisplayName.contains(trimmedQuery, ignoreCase = true) ||
                            it.coreID.coreName.contains(trimmedQuery, ignoreCase = true)
                    }
            }
        }
    val modifiedCount = remember(hubState.items) { hubState.items.count { it.isModified } }

    if (hubState.isLoading) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    LemuroidSettingsPage(modifier = modifier) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 42.dp)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = stringResource(R.string.core_settings_hub_search_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle =
                            MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .trackControllerTextInputFocus(),
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { searchQuery = "" },
                        modifier = Modifier.size(24.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = !modifiedOnly,
                onClick = { modifiedOnly = false },
                label = {
                    Text(text = stringResource(R.string.core_settings_filter_all, hubState.items.size))
                },
            )
            FilterChip(
                selected = modifiedOnly,
                onClick = { modifiedOnly = true },
                label = {
                    Text(text = stringResource(R.string.core_settings_filter_modified, modifiedCount))
                },
            )
        }

        if (filteredItems.isEmpty()) {
            LemuroidCardSettingsGroup {
                Text(
                    text =
                        stringResource(
                            if (modifiedOnly) {
                                R.string.core_settings_hub_no_modified
                            } else {
                                R.string.core_settings_hub_empty
                            },
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            LemuroidCardSettingsGroup(
                title = { Text(text = stringResource(R.string.core_settings_installed_cores_header)) },
            ) {
                filteredItems.forEach { item ->
                    val systemTitle = stringResource(item.system.titleResId)
                    val subtitleParts =
                        buildList {
                            add(item.activeCore.coreID.coreDisplayName)
                            if (item.installedCores.size > 1) {
                                add(
                                    stringResource(
                                        R.string.core_settings_installed_count,
                                        item.installedCores.size,
                                    ),
                                )
                            }
                            if (item.hasSystemOverrides) {
                                add(stringResource(R.string.core_settings_badge_modified))
                            }
                            if (item.customizedGameCount > 0) {
                                add(
                                    stringResource(
                                        R.string.core_settings_badge_games_modified,
                                        item.customizedGameCount,
                                    ),
                                )
                            }
                        }
                    LemuroidSettingsMenuLink(
                        modifier =
                            if (item.system.id == SystemID.NINTENDO_3DS) {
                                Modifier.settingsHighlightTarget(SettingsSearchIds.THREE_DS_NICKNAME, highlightKey)
                            } else {
                                Modifier
                            },
                        icon = { Icon(imageVector = Icons.Default.Memory, contentDescription = null) },
                        title = { Text(text = systemTitle) },
                        subtitle = {
                            Text(
                                text = subtitleParts.joinToString(" • "),
                                color =
                                    if (item.isModified) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                            )
                        },
                        action = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        onClick = {
                            val route =
                                MainRoute.SETTINGS_CORE_SETTINGS_DETAIL.route
                                    .replace("{systemId}", item.system.id.dbname)
                                    .replace("{coreId}", item.activeCore.coreID.coreName)
                            navController.navigate(route) {
                                launchSingleTop = true
                            }
                        },
                    )
                }
            }
        }

        LemuroidCardSettingsGroup(
            title = { Text(text = stringResource(R.string.core_settings_transfer_group_title)) },
        ) {
            LemuroidSettingsMenuLink(
                icon = { Icon(imageVector = Icons.Default.FileUpload, contentDescription = null) },
                title = { Text(text = stringResource(R.string.core_settings_export_all_title)) },
                subtitle = { Text(text = stringResource(R.string.core_settings_export_all_subtitle)) },
                enabled = !isTransferOperating,
                onClick = transferController.startExport,
            )
            LemuroidSettingsMenuLink(
                icon = { Icon(imageVector = Icons.Default.FileDownload, contentDescription = null) },
                title = { Text(text = stringResource(R.string.core_settings_import_all_title)) },
                subtitle = { Text(text = stringResource(R.string.core_settings_import_all_subtitle)) },
                enabled = !isTransferOperating,
                onClick = transferController.startImport,
            )
        }

        OutlinedButton(
            onClick = { showResetAllDialog = true },
            enabled = !isTransferOperating,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
        ) {
            Icon(
                imageVector = Icons.Default.RestartAlt,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = stringResource(R.string.core_settings_reset_all_button))
        }
    }

    if (showResetAllDialog) {
        LemuroidAlertDialog(
            onDismissRequest = { showResetAllDialog = false },
            title = { Text(text = stringResource(R.string.core_settings_reset_all_title)) },
            text = { Text(text = stringResource(R.string.core_settings_reset_all_message)) },
            confirmButton = {
                Button(
                    onClick = {
                        showResetAllDialog = false
                        viewModel.resetAllCoresToDefaults {
                            Toast.makeText(
                                context,
                                context.getString(R.string.core_settings_reset_all_toast),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                ) {
                    Text(text = stringResource(R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetAllDialog = false }) {
                    Text(text = stringResource(R.string.cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoreSettingsDetailScreen(
    modifier: Modifier = Modifier,
    systemId: String,
    initialCoreName: String? = null,
    viewModel: CoreSettingsViewModel,
    navController: NavController? = null,
) {
    val context = LocalContext.current
    val prefs = remember(context) { SharedPreferencesHelper.getSharedPreferences(context) }
    val detailState by viewModel.detailState.collectAsState()
    var selectedCoreName by rememberSaveable(systemId) { mutableStateOf(initialCoreName) }

    LaunchedEffect(systemId, selectedCoreName) {
        viewModel.loadDetail(systemId, selectedCoreName)
    }

    var prefRevision by remember { mutableIntStateOf(0) }
    var syncRevision by remember { mutableIntStateOf(0) }
    var resetRevision by remember { mutableIntStateOf(0) }

    LaunchedEffect(prefRevision) {
        if (prefRevision > 0) {
            delay(250)
            syncRevision = prefRevision
        }
    }

    DisposableEffect(prefs, systemId) {
        val listener =
            SharedPreferences.OnSharedPreferenceChangeListener { _, changedKey ->
                if (changedKey == null || isCoreRelatedPrefKey(changedKey)) {
                    prefRevision++
                    viewModel.refreshCustomizedGames(systemId)
                }
            }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    if (detailState.invalidSystem) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.core_settings_invalid_system),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val system = detailState.system
    val selectedCore = detailState.selectedCore
    if (detailState.isLoadingCore || system == null || selectedCore == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val systemDbName = system.id.dbname
    var selectedScope by rememberSaveable(systemDbName) { mutableStateOf(SettingsScope.SYSTEM) }
    var selectedGameId by rememberSaveable(systemDbName) { mutableStateOf<Int?>(null) }

    LaunchedEffect(detailState.customizedGames) {
        val validIds = detailState.customizedGames.map { it.id }
        if (selectedScope == SettingsScope.GAME && (selectedGameId == null || selectedGameId !in validIds)) {
            if (validIds.isNotEmpty()) {
                selectedGameId = validIds.first()
            } else {
                selectedScope = SettingsScope.SYSTEM
                selectedGameId = null
            }
        }
    }

    val effectiveGameId = if (selectedScope == SettingsScope.GAME) selectedGameId else null
    val systemLabel = stringResource(system.shortTitleResId)
    val systemDefaultMap = detailState.systemDefaultMap

    val curatedOptions = detailState.bundle.curatedOptions
    val extraOptions = detailState.bundle.allCoreOptions
    var showAllCoreOptions by rememberSaveable(selectedCore.coreID.coreName) { mutableStateOf(false) }
    var autoExpandedForEmptyCurated by rememberSaveable(selectedCore.coreID.coreName) {
        mutableStateOf(false)
    }

    LaunchedEffect(selectedCore.coreID.coreName, curatedOptions.isEmpty(), extraOptions.isNotEmpty()) {
        if (!autoExpandedForEmptyCurated && curatedOptions.isEmpty() && extraOptions.isNotEmpty()) {
            showAllCoreOptions = true
            autoExpandedForEmptyCurated = true
        }
    }

    var searchQuery by rememberSaveable(selectedCore.coreID.coreName) { mutableStateOf("") }
    var showResetConfirm by remember { mutableStateOf(false) }
    var includeGameOverridesInReset by remember { mutableStateOf(true) }
    var vulkanBlockRevision by remember { mutableIntStateOf(0) }
    var gpuDriversRevision by remember { mutableIntStateOf(0) }
    val isTransferOperating by viewModel.isTransferOperating.collectAsState()
    val transferController =
        rememberCoreSettingsTransferController(
            viewModel = viewModel,
            systemId = systemDbName,
            coreName = selectedCore.coreID.coreName,
            onImportApplied = {
                resetRevision++
                vulkanBlockRevision++
            },
        )

    ComposableLifecycle { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) {
            gpuDriversRevision++
            if (system.id == SystemID.NINTENDO_3DS) {
                viewModel.refreshThreeDsState()
            }
        }
    }

    val globalDisplayKeys = remember(context) { SettingsManager.globalDisplayKeys(context) }
    val gpuDriverEligible = remember(context) { GpuDriverSupport.isDeviceEligible(context) }
    val installedGpuDrivers =
        remember(context, gpuDriverEligible, gpuDriversRevision, prefRevision, resetRevision) {
            if (gpuDriverEligible) GpuDriverManager(context).listDrivers() else emptyList()
        }
    val activeDriverKey =
        remember(prefRevision, resetRevision, selectedScope, effectiveGameId, installedGpuDrivers) {
            GpuDriverSupport.driverKeyForScope(context, prefs, selectedScope, effectiveGameId, systemDbName)
        }
    val resolvedDisplayProfile =
        remember(prefRevision, resetRevision, selectedScope, effectiveGameId, selectedCore.coreID, activeDriverKey) {
            GameProfileConfig.resolveDisplay(
                prefs = prefs,
                scope = selectedScope,
                gameId = effectiveGameId,
                systemId = systemDbName,
                globalKeys = globalDisplayKeys,
                defaultGraphicsApi =
                    defaultGraphicsApiForScope(context, selectedCore.coreID, selectedScope, activeDriverKey),
            )
        }
    val activeGpuDriver =
        remember(resolvedDisplayProfile.gpuDriverId, installedGpuDrivers) {
            installedGpuDrivers.firstOrNull { it.id == resolvedDisplayProfile.gpuDriverId }
        }
    val showVulkanSetting =
        remember(context, selectedCore.coreID, activeDriverKey) {
            VulkanCoreRegistry.isSettingVisible(context, selectedCore.coreID, activeDriverKey)
        }
    val vulkanAvailable =
        remember(context, activeDriverKey) {
            VulkanDeviceState.cachedProbeAvailable(context, activeDriverKey) != false
        }
    val vulkanBlocked =
        remember(context, selectedCore.coreID, activeDriverKey, vulkanBlockRevision, resetRevision) {
            VulkanDeviceState.isBlocked(context, selectedCore.coreID, activeDriverKey)
        }
    val vulkanOnly = remember(selectedCore.coreID) { VulkanCoreRegistry.isVulkanOnly(selectedCore.coreID) }
    val resolvedGraphicsApi =
        if (vulkanOnly) GameProfileConfig.GRAPHICS_API_VULKAN else resolvedDisplayProfile.graphicsApi
    val useVulkanSessionLabel =
        showVulkanSetting &&
            vulkanAvailable &&
            !vulkanBlocked &&
            resolvedGraphicsApi == GameProfileConfig.GRAPHICS_API_VULKAN
    val graphicsApiLockedKey =
        remember(selectedScope, effectiveGameId, selectedCore.coreID, useVulkanSessionLabel, activeDriverKey) {
            VulkanCoreRegistry.lockedOptionKey(
                context,
                selectedCore.coreID,
                useVulkanSessionLabel,
                activeDriverKey,
            )
        }
    val rendererLocks =
        remember(
            prefRevision,
            resetRevision,
            vulkanBlockRevision,
            selectedScope,
            effectiveGameId,
            selectedCore,
            detailState.bundle,
            activeDriverKey,
        ) {
            rendererOptionLocksForCore(
                context = context,
                prefs = prefs,
                systemId = systemDbName,
                coreConfig = selectedCore,
                gameId = effectiveGameId,
                scope = selectedScope,
                curatedOptions = curatedOptions,
                allCoreOptions = extraOptions,
                driverKey = activeDriverKey,
            )
        }

    val hardcoreLocks =
        remember(prefRevision, selectedCore) {
            HardcoreOptions.lockedKeys(context, selectedCore.coreID)
        }

    val uncataloguedOverrides =
        remember(
            prefRevision,
            resetRevision,
            selectedScope,
            effectiveGameId,
            curatedOptions,
            extraOptions,
            detailState.siblingExclusiveKeys,
            detailState.siblingPrefixes,
        ) {
            val knownKeys =
                buildSet {
                    curatedOptions.forEach { add(it.getKey()) }
                    extraOptions.forEach { add(it.variable.key) }
                }
            val currentMap =
                CoreVariablesManager.getCustomCoreVariablesSync(
                    sharedPreferences = prefs,
                    systemID = systemDbName,
                    gameId = effectiveGameId,
                    scope = selectedScope,
                )
            currentMap.entries
                .filter { (key, _) ->
                    key !in knownKeys &&
                        key !in detailState.siblingExclusiveKeys &&
                        detailState.siblingPrefixes.none { prefix ->
                            key.startsWith(prefix) && key !in knownKeys
                        }
                }
                .sortedBy { it.key }
                .map { it.key to it.value }
        }

    val isPreviewingInactiveCore =
        detailState.installedCores.size > 1 && selectedCore.coreID != detailState.activeCoreId
    val bannerLabel =
        if (isPreviewingInactiveCore) {
            stringResource(R.string.core_settings_selected_core_label)
        } else {
            stringResource(R.string.core_settings_active_core_label)
        }
    val activeCoreTitle =
        if (detailState.installedCores.size > 1 && selectedCore.coreID == detailState.activeCoreId) {
            val activeBadge = stringResource(R.string.core_settings_active_badge)
            "${selectedCore.coreID.coreDisplayName} ($activeBadge)"
        } else {
            selectedCore.coreID.coreDisplayName
        }

    val detailScrollState = rememberScrollState()
    RegisterControllerScrollTarget(detailScrollState)
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(detailScrollState),
    ) {
        ActiveCoreBanner(
            coreDisplayName = activeCoreTitle,
            rendererLabel =
                remember(
                    context,
                    useVulkanSessionLabel,
                    selectedCore.coreID,
                    activeDriverKey,
                    vulkanBlockRevision,
                    resetRevision,
                ) {
                    activeRendererLabel(
                        context = context,
                        useVulkan = useVulkanSessionLabel,
                        coreId = selectedCore.coreID,
                        activeDriverKey = activeDriverKey,
                    )
                },
            bannerLabel = bannerLabel,
            gpuDriverLabel = if (useVulkanSessionLabel) activeGpuDriver?.name else null,
        )

        if (detailState.isProbingOptions) {
            LinearProgressIndicator(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        if (detailState.installedCores.size > 1) {
            val activeBadge = stringResource(R.string.core_settings_active_badge)
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                detailState.installedCores.forEach { coreCandidate ->
                    val isViewing = coreCandidate.coreID == selectedCore.coreID
                    val isActive = coreCandidate.coreID == detailState.activeCoreId
                    val chipText =
                        if (isActive) {
                            "${coreCandidate.coreID.coreDisplayName} • $activeBadge"
                        } else {
                            coreCandidate.coreID.coreDisplayName
                        }
                    FilterChip(
                        selected = isViewing,
                        onClick = { selectedCoreName = coreCandidate.coreID.coreName },
                        label = { Text(text = chipText, maxLines = 1) },
                    )
                }
            }
            if (selectedCore.coreID != detailState.activeCoreId) {
                TextButton(
                    onClick = { viewModel.saveCoreSelection(system, selectedCore) },
                    modifier = Modifier.padding(horizontal = 10.dp),
                ) {
                    Text(
                        text =
                            stringResource(
                                R.string.core_settings_set_active_core,
                                selectedCore.coreID.coreDisplayName,
                            ),
                    )
                }
            }
        }

        if (detailState.customizedGames.isNotEmpty()) {
            FlowRow(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FilterChip(
                    selected = selectedScope == SettingsScope.SYSTEM,
                    onClick = {
                        selectedScope = SettingsScope.SYSTEM
                        selectedGameId = null
                    },
                    label = { Text(text = systemLabel) },
                )
                detailState.customizedGames.forEach { game ->
                    val isSelectedGame = selectedScope == SettingsScope.GAME && selectedGameId == game.id
                    FilterChip(
                        selected = isSelectedGame,
                        onClick = {
                            selectedScope = SettingsScope.GAME
                            selectedGameId = game.id
                        },
                        label = {
                            Text(
                                text = game.displayName(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }
            val hasGameCoreVars =
                effectiveGameId != null &&
                    remember(prefRevision, resetRevision, effectiveGameId) {
                        CoreVariablesManager.hasGameOverrides(prefs, effectiveGameId) ||
                            ControllerConfigsManager.hasGameControllerOverrides(prefs, effectiveGameId)
                    }
            if (selectedScope == SettingsScope.GAME && effectiveGameId != null && hasGameCoreVars) {
                TextButton(
                    onClick = {
                        CoreVariablesManager.promoteGameOverridesToSystem(prefs, systemDbName, effectiveGameId)
                        ControllerConfigsManager.promoteGameControllersToSystem(prefs, systemDbName, effectiveGameId)
                        resetRevision++
                        Toast.makeText(
                            context,
                            context.getString(R.string.profile_applied_toast, systemLabel),
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                    modifier = Modifier.padding(horizontal = 10.dp),
                ) {
                    Text(text = stringResource(R.string.profile_apply_to_system, systemLabel))
                }
            }
        }

        if (showVulkanSetting && !vulkanOnly) {
            val inheritedScope =
                if (selectedScope == SettingsScope.GAME) SettingsScope.SYSTEM else SettingsScope.GLOBAL
            val inheritedGraphicsApi =
                remember(prefRevision, resetRevision, inheritedScope, selectedCore.coreID, activeDriverKey) {
                    GameProfileConfig.resolveDisplay(
                        prefs = prefs,
                        scope = inheritedScope,
                        gameId = null,
                        systemId = systemDbName,
                        globalKeys = globalDisplayKeys,
                        defaultGraphicsApi =
                            VulkanCoreRegistry.defaultGraphicsApi(context, selectedCore.coreID, activeDriverKey),
                    ).graphicsApi
                }
            val inheritedApiLabel =
                if (inheritedGraphicsApi == GameProfileConfig.GRAPHICS_API_VULKAN) {
                    stringResource(R.string.core_settings_renderer_name_vulkan)
                } else {
                    stringResource(R.string.core_settings_renderer_name_opengl)
                }
            val hasGlobalOverride =
                selectedScope == SettingsScope.SYSTEM &&
                    prefs.getString(globalDisplayKeys.graphicsApiKey, null) != null
            val defaultChoiceLabel =
                if (hasGlobalOverride) {
                    stringResource(R.string.core_settings_renderer_global_label, inheritedApiLabel)
                } else {
                    stringResource(R.string.core_settings_renderer_default_label, inheritedApiLabel)
                }
            val hasExplicitApiOverride =
                remember(prefRevision, resetRevision, selectedScope, effectiveGameId) {
                    GameProfileConfig.hasGraphicsApiOverride(
                        prefs,
                        selectedScope,
                        effectiveGameId,
                        systemDbName,
                    )
                }
            val currentChoiceValue =
                if (!hasExplicitApiOverride) {
                    "default"
                } else if (resolvedGraphicsApi == GameProfileConfig.GRAPHICS_API_VULKAN) {
                    GameProfileConfig.GRAPHICS_API_VULKAN
                } else {
                    GameProfileConfig.GRAPHICS_API_OPENGL
                }
            val apiEntries =
                listOf(
                    defaultChoiceLabel,
                    stringResource(R.string.core_settings_renderer_name_opengl),
                    stringResource(R.string.core_settings_renderer_name_vulkan),
                )
            val apiValues =
                listOf(
                    "default",
                    GameProfileConfig.GRAPHICS_API_OPENGL,
                    GameProfileConfig.GRAPHICS_API_VULKAN,
                )
            val selectedIndex = apiValues.indexOf(currentChoiceValue).coerceAtLeast(0)
            val blockedMsg =
                if (vulkanBlocked) {
                    stringResource(
                        R.string.settings_graphics_api_blocked,
                        selectedCore.coreID.coreDisplayName,
                    )
                } else {
                    ""
                }
            val vulkanSubtitle: (@Composable () -> Unit)? =
                when {
                    !vulkanAvailable -> {
                        { Text(text = stringResource(vulkanUnavailableRes(activeDriverKey))) }
                    }
                    vulkanBlocked -> {
                        { Text(text = blockedMsg) }
                    }
                    else -> null
                }
            key(systemDbName, effectiveGameId, selectedScope, resetRevision, hasGlobalOverride, inheritedApiLabel) {
                val apiState = rememberMemoryIntSettingState(selectedIndex)
                LaunchedEffect(selectedIndex) {
                    if (apiState.value != selectedIndex) {
                        apiState.value = selectedIndex
                    }
                }
                LemuroidSettingsList(
                    enabled = vulkanAvailable,
                    title = { Text(text = stringResource(R.string.settings_title_graphics_api)) },
                    items = apiEntries,
                    state = apiState,
                    useSelectedValueAsSubtitle = vulkanAvailable && !vulkanBlocked,
                    subtitle = vulkanSubtitle,
                    onItemSelected = { index, _ ->
                        val picked = apiValues.getOrElse(index) { "default" }
                        if (picked == "default") {
                            GameProfileConfig.clearGraphicsApiOverride(
                                prefs,
                                selectedScope,
                                effectiveGameId,
                                systemDbName,
                            )
                        } else {
                            GameProfileConfig.saveGraphicsApi(
                                prefs,
                                selectedScope,
                                effectiveGameId,
                                systemDbName,
                                globalDisplayKeys.graphicsApiKey,
                                picked,
                            )
                        }
                        prefRevision++
                    },
                )
            }
        }
        if (showVulkanSetting && vulkanAvailable && vulkanBlocked) {
            val tryAgainTitle = stringResource(R.string.settings_graphics_api_try_again)
            val blockedSubtitle =
                if (vulkanOnly) {
                    stringResource(
                        R.string.settings_graphics_api_blocked,
                        selectedCore.coreID.coreDisplayName,
                    )
                } else {
                    null
                }
            LemuroidSettingsMenuLink(
                icon = { Icon(imageVector = Icons.Outlined.Refresh, contentDescription = tryAgainTitle) },
                title = { Text(text = tryAgainTitle) },
                subtitle = blockedSubtitle?.let { text -> { Text(text = text) } },
                onClick = {
                    VulkanDeviceState.clearBlock(context, selectedCore.coreID, activeDriverKey)
                    vulkanBlockRevision++
                },
            )
        }

        if (VulkanCoreRegistry.isEnabled(selectedCore.coreID)) {
            if (!gpuDriverEligible) {
                LemuroidSettingsMenuLink(
                    enabled = false,
                    title = { Text(text = stringResource(R.string.settings_title_gpu_drivers)) },
                    subtitle = { Text(text = stringResource(R.string.settings_gpu_driver_requires_adreno_64)) },
                    onClick = {},
                )
            } else {
                val inheritedScope =
                    if (selectedScope == SettingsScope.GAME) SettingsScope.SYSTEM else SettingsScope.GLOBAL
                val inheritedDriverId =
                    remember(prefRevision, resetRevision, inheritedScope, systemDbName) {
                        GameProfileConfig.resolveDisplay(
                            prefs = prefs,
                            scope = inheritedScope,
                            gameId = null,
                            systemId = systemDbName,
                            globalKeys = globalDisplayKeys,
                        ).gpuDriverId
                    }
                val systemDriverName = stringResource(R.string.settings_gpu_driver_system)
                val inheritedDriverLabel =
                    installedGpuDrivers.firstOrNull { it.id == inheritedDriverId }?.name ?: systemDriverName
                val inheritChoiceLabel =
                    if (selectedScope == SettingsScope.SYSTEM) {
                        stringResource(R.string.settings_gpu_driver_inherit_global_label, inheritedDriverLabel)
                    } else {
                        stringResource(R.string.settings_gpu_driver_inherit_label, inheritedDriverLabel)
                    }
                val hasExplicitDriverOverride =
                    remember(prefRevision, resetRevision, selectedScope, effectiveGameId, systemDbName) {
                        GameProfileConfig.hasGpuDriverOverride(
                            prefs,
                            selectedScope,
                            effectiveGameId,
                            systemDbName,
                        )
                    }
                val driverChoiceValues =
                    remember(installedGpuDrivers) {
                        listOf("default", GameProfileConfig.GPU_DRIVER_SYSTEM) + installedGpuDrivers.map { it.id }
                    }
                val driverChoiceLabels =
                    remember(installedGpuDrivers, inheritChoiceLabel, systemDriverName) {
                        listOf(inheritChoiceLabel, systemDriverName) + installedGpuDrivers.map { it.name }
                    }
                val currentDriverChoice =
                    if (!hasExplicitDriverOverride) {
                        "default"
                    } else {
                        resolvedDisplayProfile.gpuDriverId.takeIf { it in driverChoiceValues }
                            ?: GameProfileConfig.GPU_DRIVER_SYSTEM
                    }
                val selectedDriverIndex = driverChoiceValues.indexOf(currentDriverChoice).coerceAtLeast(0)
                key(
                    systemDbName,
                    effectiveGameId,
                    selectedScope,
                    resetRevision,
                    gpuDriversRevision,
                    inheritChoiceLabel,
                ) {
                    val driverState = rememberMemoryIntSettingState(selectedDriverIndex)
                    LaunchedEffect(selectedDriverIndex) {
                        if (driverState.value != selectedDriverIndex) {
                            driverState.value = selectedDriverIndex
                        }
                    }
                    LemuroidSettingsList(
                        title = { Text(text = stringResource(R.string.settings_title_gpu_drivers)) },
                        items = driverChoiceLabels,
                        state = driverState,
                        useSelectedValueAsSubtitle = true,
                        onItemSelected = { index, _ ->
                            val picked = driverChoiceValues.getOrElse(index) { "default" }
                            if (picked == "default") {
                                GameProfileConfig.clearGpuDriverOverride(
                                    prefs,
                                    selectedScope,
                                    effectiveGameId,
                                    systemDbName,
                                    commit = true,
                                )
                            } else {
                                GameProfileConfig.saveGpuDriver(
                                    prefs,
                                    selectedScope,
                                    effectiveGameId,
                                    systemDbName,
                                    globalDisplayKeys.gpuDriverKey,
                                    picked,
                                    commit = true,
                                )
                            }
                            prefRevision++
                        },
                    )
                }
                if (navController != null) {
                    LemuroidSettingsMenuLink(
                        title = { Text(text = stringResource(R.string.settings_gpu_driver_manage_link)) },
                        onClick = { navController.navigateToSettingsRoute(MainRoute.SETTINGS_GPU_DRIVERS) },
                    )
                }
            }
        }

        val vitaInstalled =
            rememberVitaInstalled(
                detailState.customizedGames.firstOrNull { it.id == effectiveGameId },
                resetRevision,
            )

        CoreOptionsList(
            systemID = systemDbName,
            gameId = effectiveGameId,
            scope = selectedScope,
            resetRevision = resetRevision,
            systemDefaultMap = systemDefaultMap,
            prefs = prefs,
            coreOptions = curatedOptions,
            context = context,
            lockedKey = graphicsApiLockedKey,
            rendererLocks = rendererLocks,
            hardcoreLocks = hardcoreLocks,
            coreKey = selectedCore.coreID.coreName,
            syncRevision = syncRevision,
            vitaInstalled = vitaInstalled,
        )

        if (selectedScope == SettingsScope.SYSTEM || effectiveGameId != null) {
            val portCount = (selectedCore.controllerConfigs.keys.maxOrNull() ?: 0) + 1
            CoreControllersOptions(
                systemID = systemDbName,
                coreConfig = selectedCore,
                connectedGamePads = portCount,
                context = context,
                resetRevision = resetRevision,
                gameId = effectiveGameId,
                scope = selectedScope,
                includeSharedSwitches = selectedScope == SettingsScope.SYSTEM,
            )
        }

        if (system.id == SystemID.NINTENDO_3DS && selectedScope == SettingsScope.SYSTEM) {
            ThreeDsSystemSettingsSection(
                nicknameState = detailState.threeDsNicknameState,
                nandStatus = detailState.threeDsNandStatus,
                isUpdating = detailState.isUpdatingThreeDsFiles,
                onSaveNickname = { rawNickname, onComplete ->
                    viewModel.saveThreeDsNickname(rawNickname, selectedCore.coreID, onComplete)
                },
                onImportUris = { uris, onComplete ->
                    viewModel.importThreeDsUris(uris, selectedCore.coreID, onComplete)
                },
                onImportFolder = { treeUri, onComplete ->
                    viewModel.importThreeDsFolder(treeUri, selectedCore.coreID, onComplete)
                },
                onClearSystemFiles = { onComplete ->
                    viewModel.clearThreeDsSystemFiles(selectedCore.coreID, onComplete)
                },
            )
        }

        if (uncataloguedOverrides.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 14.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )
            Text(
                text = stringResource(R.string.core_settings_uncatalogued_overrides_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            )
            uncataloguedOverrides.forEach { (rawKey, rawValue) ->
                val prefKey =
                    CoreVariablesManager.computeSharedPreferenceKey(
                        rawKey,
                        systemDbName,
                        effectiveGameId,
                        selectedScope,
                    )
                val removeSingle: () -> Unit = {
                    viewModel.clearSingleCustomOverride(systemDbName, prefKey) {
                        resetRevision++
                    }
                }
                LemuroidSettingsMenuLink(
                    title = { Text(text = rawKey, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    subtitle = { Text(text = rawValue) },
                    action = {
                        IconButton(onClick = removeSingle) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = stringResource(R.string.core_settings_reset_defaults),
                            )
                        }
                    },
                    onClick = removeSingle,
                )
            }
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
                    systemID = systemDbName,
                    gameId = effectiveGameId,
                    scope = selectedScope,
                    resetRevision = resetRevision,
                    systemDefaultMap = systemDefaultMap,
                    prefs = prefs,
                    coreOptions = filteredExtraOptions,
                    lockedKey = graphicsApiLockedKey,
                    rendererLocks = rendererLocks,
                    hardcoreLocks = hardcoreLocks,
                    coreKey = selectedCore.coreID.coreName,
                    syncRevision = syncRevision,
                    vitaInstalled = vitaInstalled,
                )
            }
        } else if (!detailState.isProbingOptions && (detailState.blockedByActiveGame || detailState.probeFailed)) {
            Text(
                text =
                    stringResource(
                        if (detailState.blockedByActiveGame) {
                            R.string.core_settings_probe_blocked_active_game
                        } else {
                            R.string.core_settings_probe_unavailable_hint
                        },
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = transferController.startExport,
                enabled = !isTransferOperating && !detailState.isUpdatingThreeDsFiles,
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.Default.FileUpload,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.core_settings_export_short),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            OutlinedButton(
                onClick = transferController.startImport,
                enabled = !isTransferOperating && !detailState.isUpdatingThreeDsFiles,
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.Default.FileDownload,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.core_settings_import_short),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        OutlinedButton(
            onClick = {
                includeGameOverridesInReset = true
                showResetConfirm = true
            },
            enabled = !isTransferOperating,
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

    if (showResetConfirm) {
        val targetDisplayName =
            if (selectedScope == SettingsScope.GAME) {
                detailState.customizedGames.firstOrNull { it.id == effectiveGameId }?.displayName()
                    ?: selectedCore.coreID.coreDisplayName
            } else {
                selectedCore.coreID.coreDisplayName
            }
        LemuroidAlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(text = stringResource(R.string.core_settings_reset_confirm_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text =
                            stringResource(
                                R.string.core_settings_reset_core_confirm_message,
                                targetDisplayName,
                            ),
                    )
                    if (selectedScope == SettingsScope.SYSTEM && detailState.customizedGames.isNotEmpty()) {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { includeGameOverridesInReset = !includeGameOverridesInReset }
                                    .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = includeGameOverridesInReset,
                                onCheckedChange = { includeGameOverridesInReset = it },
                            )
                            Text(
                                text =
                                    stringResource(
                                        R.string.core_settings_reset_include_game_overrides,
                                        detailState.customizedGames.size,
                                    ),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirm = false
                        viewModel.resetCoreToDefaults(
                            system = system,
                            coreConfig = selectedCore,
                            bundle = detailState.bundle,
                            scope = selectedScope,
                            selectedGameId = effectiveGameId,
                            customizedGameIds = detailState.customizedGames.map { it.id },
                            includeGameOverridesInSystemReset = includeGameOverridesInReset,
                            siblingExclusiveKeys = detailState.siblingExclusiveKeys,
                            siblingPrefixes = detailState.siblingPrefixes,
                            installedCores = detailState.installedCores,
                        ) {
                            resetRevision++
                            vulkanBlockRevision++
                            Toast.makeText(
                                context,
                                context.getString(R.string.core_settings_reset_toast),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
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

private fun isCoreRelatedPrefKey(key: String): Boolean =
    key.startsWith("cv_") ||
        key.startsWith("profile_display_") ||
        key.startsWith("pref_key_controller_type_") ||
        key.startsWith("pref_key_core_selection_") ||
        key == "graphics_api" ||
        key == "gpu_driver" ||
        key == "psx_left_joystick" ||
        key == "swap_3ds_dpad_joystick"
