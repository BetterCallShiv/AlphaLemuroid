package com.swordfish.lemuroid.app.mobile.feature.settings.coresettings

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.coreoptions.CoreOptionsProbeRepository
import com.swordfish.lemuroid.app.shared.game.GameProcessLock
import com.swordfish.lemuroid.app.shared.settings.ControllerConfigsManager
import com.swordfish.lemuroid.app.shared.settings.GameProfileConfig
import com.swordfish.lemuroid.app.shared.settings.SettingsScope
import com.swordfish.lemuroid.app.shared.vulkan.GpuDriverSupport
import com.swordfish.lemuroid.app.shared.vulkan.VulkanCoreRegistry
import com.swordfish.lemuroid.app.shared.vulkan.VulkanDeviceState
import com.swordfish.lemuroid.lib.core.CoreVariablesManager
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.threeds.ThreeDsConfigManager
import com.swordfish.lemuroid.lib.threeds.ThreeDsNandManager
import dagger.Lazy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CoreSettingsViewModel(
    context: Context,
    private val coresSelection: CoresSelection,
    private val directoriesManager: DirectoriesManager,
    private val retrogradeDb: RetrogradeDatabase,
) : ViewModel() {
    class Factory(
        private val context: Context,
        private val coresSelection: CoresSelection,
        private val directoriesManager: DirectoriesManager,
        private val retrogradeDb: RetrogradeDatabase,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CoreSettingsViewModel(context, coresSelection, directoriesManager, retrogradeDb) as T
        }
    }

    data class InstalledSystemItem(
        val system: GameSystem,
        val activeCore: SystemCoreConfig,
        val installedCores: List<SystemCoreConfig>,
        val hasSystemOverrides: Boolean,
        val customizedGameCount: Int,
    ) {
        val isModified: Boolean
            get() = hasSystemOverrides || customizedGameCount > 0
    }

    data class HubUiState(
        val isLoading: Boolean = true,
        val items: List<InstalledSystemItem> = emptyList(),
        val totalCustomizedGames: Int = 0,
    )

    data class DetailUiState(
        val isLoadingCore: Boolean = true,
        val isProbingOptions: Boolean = false,
        val system: GameSystem? = null,
        val installedCores: List<SystemCoreConfig> = emptyList(),
        val selectedCore: SystemCoreConfig? = null,
        val activeCoreId: CoreID? = null,
        val bundle: CoreOptionsProbeRepository.CoreOptionsBundle =
            CoreOptionsProbeRepository.CoreOptionsBundle(emptyList(), emptyList()),
        val systemDefaultMap: Map<String, String> = emptyMap(),
        val siblingExclusiveKeys: Set<String> = emptySet(),
        val siblingPrefixes: List<String> = emptyList(),
        val customizedGames: List<Game> = emptyList(),
        val probeFailed: Boolean = false,
        val blockedByActiveGame: Boolean = false,
        val invalidSystem: Boolean = false,
        val threeDsNicknameState: ThreeDsConfigManager.NicknameState? = null,
        val threeDsNandStatus: ThreeDsNandManager.NandStatus? = null,
        val isUpdatingThreeDsFiles: Boolean = false,
    )

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences = SharedPreferencesHelper.getSharedPreferences(appContext)
    private val coreVariablesManager = CoreVariablesManager(Lazy { prefs }, directoriesManager)
    private val probeRepository = CoreOptionsProbeRepository(appContext, directoriesManager)
    private val threeDsConfigManager = ThreeDsConfigManager(directoriesManager)
    private val threeDsNandManager = ThreeDsNandManager(directoriesManager)
    private val transferManager =
        CoreSettingsTransferManager(
            appContext = appContext,
            prefs = prefs,
            coresSelection = coresSelection,
            probeRepository = probeRepository,
            retrogradeDb = retrogradeDb,
            threeDsConfigManager = threeDsConfigManager,
        )

    private val _hubState = MutableStateFlow(HubUiState())
    val hubState: StateFlow<HubUiState> = _hubState.asStateFlow()

    private val _detailState = MutableStateFlow(DetailUiState())
    val detailState: StateFlow<DetailUiState> = _detailState.asStateFlow()

    private val _isTransferOperating = MutableStateFlow(false)
    val isTransferOperating: StateFlow<Boolean> = _isTransferOperating.asStateFlow()

    private var refreshHubJob: Job? = null
    private var loadDetailJob: Job? = null
    private var refreshCustomizedGamesJob: Job? = null

    fun refreshHub() {
        refreshHubJob?.cancel()
        refreshHubJob =
            viewModelScope.launch {
                val loaded =
                    withContext(Dispatchers.IO) {
                        val globalGraphicsApiKey = appContext.getString(R.string.pref_key_graphics_api)
                        val coreIdsWithCoreVars = CoreVariablesManager.findGamesWithCoreOverrides(prefs)
                        val gameIdsWithGraphicsApi = GameProfileConfig.findGamesWithGraphicsApiOverrides(prefs)
                        val gameIdsWithControllers = ControllerConfigsManager.findGamesWithControllerOverrides(prefs)
                        val allCandidateGameIds =
                            (coreIdsWithCoreVars + gameIdsWithGraphicsApi + gameIdsWithControllers).toList()
                        val candidateGamesBySystem =
                            if (allCandidateGameIds.isEmpty()) {
                                emptyMap()
                            } else {
                                retrogradeDb.gameDao().selectByIds(allCandidateGameIds).groupBy { it.systemId }
                            }

                        val systemsInLibrary = retrogradeDb.gameDao().selectSystems().toSet()
                        val installedByCoreId = HashMap<CoreID, Boolean>()
                        val items =
                            GameSystem.all().mapNotNull { system ->
                                val supported = CoresSelection.supportedCoreConfigs(system)
                                if (supported.isEmpty()) return@mapNotNull null
                                val installed =
                                    supported.filter { config ->
                                        installedByCoreId.getOrPut(config.coreID) {
                                            probeRepository.findInstalledCoreLibrary(config.coreID) != null
                                        }
                                    }
                                if (installed.isEmpty() && system.id.dbname !in systemsInLibrary) {
                                    return@mapNotNull null
                                }
                                val displayCores = installed.ifEmpty { supported }

                                val preferredCore = coresSelection.getCoreConfigForSystem(system)
                                val activeCore =
                                    displayCores.firstOrNull { it.coreID == preferredCore.coreID } ?: displayCores.first()
                                val systemId = system.id.dbname
                                val hasInstalledVulkanCore =
                                    displayCores.any { VulkanCoreRegistry.isSettingVisible(appContext, it.coreID) }
                                val vulkanCoreForApi =
                                    displayCores.firstOrNull {
                                        it.coreID == activeCore.coreID &&
                                            VulkanCoreRegistry.isSettingVisible(appContext, it.coreID)
                                    } ?: displayCores.firstOrNull {
                                        VulkanCoreRegistry.isSettingVisible(appContext, it.coreID)
                                    }

                                val hasGraphicsOverride =
                                    vulkanCoreForApi != null &&
                                        hasEffectiveSystemGraphicsOverride(
                                            systemId = systemId,
                                            coreID = vulkanCoreForApi.coreID,
                                            globalGraphicsApiKey = globalGraphicsApiKey,
                                        )
                                val hasPsxLeftJoystick =
                                    system.id == SystemID.PSX &&
                                        prefs.getBoolean(ControllerConfigsManager.KEY_PSX_LEFT_JOYSTICK, false)

                                val hasSwapThreeDsDpadJoystick =
                                    system.id == SystemID.NINTENDO_3DS &&
                                        prefs.getBoolean(ControllerConfigsManager.KEY_SWAP_3DS_DPAD_JOYSTICK, false)

                                val hasThreeDsNicknameOverride =
                                    system.id == SystemID.NINTENDO_3DS &&
                                        displayCores.any { cfg ->
                                            threeDsConfigManager.readNickname(cfg.coreID).isCustomConfigured
                                        }

                                val hasSystemOverride =
                                    CoreVariablesManager.hasSystemOverrides(prefs, systemId) ||
                                        hasGraphicsOverride ||
                                        displayCores.any { cfg ->
                                            ControllerConfigsManager.hasControllerOverridesForCore(
                                                prefs,
                                                systemId,
                                                cfg.coreID,
                                            )
                                        } ||
                                        hasPsxLeftJoystick ||
                                        hasSwapThreeDsDpadJoystick ||
                                        hasThreeDsNicknameOverride

                                val customizedCount =
                                    (candidateGamesBySystem[systemId].orEmpty()).count { game ->
                                        game.id in coreIdsWithCoreVars ||
                                            game.id in gameIdsWithControllers ||
                                            (hasInstalledVulkanCore && game.id in gameIdsWithGraphicsApi)
                                    }

                                InstalledSystemItem(
                                    system = system,
                                    activeCore = activeCore,
                                    installedCores = displayCores,
                                    hasSystemOverrides = hasSystemOverride,
                                    customizedGameCount = customizedCount,
                                )
                            }.sortedWith(
                                compareBy(String.CASE_INSENSITIVE_ORDER) {
                                    appContext.getString(it.system.titleResId)
                                },
                            )
                        val totalGames = items.sumOf { it.customizedGameCount }
                        HubUiState(
                            isLoading = false,
                            items = items,
                            totalCustomizedGames = totalGames,
                        )
                    }
                _hubState.value = loaded
            }
    }

    fun loadDetail(
        systemId: String,
        requestedCoreName: String? = null,
    ) {
        loadDetailJob?.cancel()
        loadDetailJob =
            viewModelScope.launch {
                val system = runCatching { GameSystem.findById(systemId) }.getOrNull()
                if (system == null) {
                    _detailState.value =
                        DetailUiState(
                            isLoadingCore = false,
                            isProbingOptions = false,
                            invalidSystem = true,
                        )
                    return@launch
                }

                val sameSystem = _detailState.value.system?.id == system.id
                if (!sameSystem) {
                    _detailState.update {
                        it.copy(
                            isLoadingCore = true,
                            isProbingOptions = true,
                            probeFailed = false,
                            blockedByActiveGame = false,
                            invalidSystem = false,
                        )
                    }
                } else {
                    _detailState.update {
                        it.copy(
                            isProbingOptions = true,
                            probeFailed = false,
                            blockedByActiveGame = false,
                            invalidSystem = false,
                        )
                    }
                }

                val supported = CoresSelection.supportedCoreConfigs(system)
                val installed =
                    withContext(Dispatchers.IO) {
                        supported.filter { probeRepository.findInstalledCoreLibrary(it.coreID) != null }
                    }
                val preferredCore = coresSelection.getCoreConfigForSystem(system)
                val effectiveInstalled = installed.ifEmpty { supported }
                val selectedCore =
                    requestedCoreName?.let { name ->
                        effectiveInstalled.firstOrNull { it.coreID.coreName == name }
                    }
                        ?: effectiveInstalled.firstOrNull { it.coreID == preferredCore.coreID }
                        ?: effectiveInstalled.firstOrNull()

                val systemDefaultMap =
                    if (selectedCore != null) {
                        coreVariablesManager.resolveDefaultSettings(system.id, selectedCore)
                    } else {
                        emptyMap()
                    }

                val siblingCores =
                    if (selectedCore != null) {
                        supported.filter { it.coreID != selectedCore.coreID }
                    } else {
                        emptyList()
                    }
                val siblingKeys =
                    withContext(Dispatchers.IO) {
                        buildSet {
                            siblingCores.forEach { sibling ->
                                sibling.exposedSettings.forEach { add(it.key) }
                                sibling.exposedAdvancedSettings.forEach { add(it.key) }
                                sibling.defaultSettings.forEach { add(it.key) }
                                probeRepository.loadCachedCoreOptions(sibling.coreID).forEach {
                                    add(it.variable.key)
                                }
                            }
                        }
                    }

                val canCustomizeGraphics =
                    selectedCore != null && VulkanCoreRegistry.isSettingVisible(appContext, selectedCore.coreID)
                val customizedGames = loadCustomizedGamesForSystem(system.id.dbname, canCustomizeGraphics)
                val initialBundle =
                    selectedCore?.let { probeRepository.buildCoreOptionsBundle(it, emptyList()) }
                        ?: CoreOptionsProbeRepository.CoreOptionsBundle(emptyList(), emptyList())
                val initialSelectedKeys =
                    selectedCore?.let { CoreSettingsKeyMatcher.collectCoreKeys(it, initialBundle) }.orEmpty()
                val initialSiblingExclusive = siblingKeys - initialSelectedKeys
                val initialOwnPrefixes =
                    selectedCore?.let { CoreSettingsKeyMatcher.deriveCorePrefixes(it.coreID, initialSelectedKeys) }.orEmpty()
                val siblingPrefixes =
                    CoreSettingsKeyMatcher.computeSiblingPrefixes(
                        selectedCore?.coreID,
                        siblingCores,
                        initialOwnPrefixes,
                    )
                val (threeDsNickname, threeDsNand) =
                    if (system.id == SystemID.NINTENDO_3DS && selectedCore != null) {
                        withContext(Dispatchers.IO) {
                            threeDsConfigManager.readNickname(selectedCore.coreID) to
                                threeDsNandManager.inspectStatus()
                        }
                    } else {
                        null to null
                    }

                _detailState.value =
                    DetailUiState(
                        isLoadingCore = false,
                        isProbingOptions = selectedCore != null,
                        system = system,
                        installedCores = installed,
                        selectedCore = selectedCore,
                        activeCoreId = preferredCore.coreID,
                        bundle = initialBundle,
                        systemDefaultMap = systemDefaultMap,
                        siblingExclusiveKeys = initialSiblingExclusive,
                        siblingPrefixes = siblingPrefixes,
                        customizedGames = customizedGames,
                        probeFailed = false,
                        blockedByActiveGame = false,
                        invalidSystem = false,
                        threeDsNicknameState = threeDsNickname,
                        threeDsNandStatus = threeDsNand,
                    )

                if (selectedCore != null) {
                    val probeResult = probeRepository.loadCoreOptions(selectedCore.coreID)
                    val fullBundle = probeRepository.buildCoreOptionsBundle(selectedCore, probeResult.options)
                    val fullSelectedKeys = CoreSettingsKeyMatcher.collectCoreKeys(selectedCore, fullBundle)
                    val ownPrefixes = CoreSettingsKeyMatcher.deriveCorePrefixes(selectedCore.coreID, fullSelectedKeys)
                    val updatedSiblingPrefixes =
                        CoreSettingsKeyMatcher.computeSiblingPrefixes(selectedCore.coreID, siblingCores, ownPrefixes)
                    _detailState.update { current ->
                        if (current.system?.id == system.id && current.selectedCore?.coreID == selectedCore.coreID) {
                            current.copy(
                                isProbingOptions = false,
                                bundle = fullBundle,
                                siblingExclusiveKeys = siblingKeys - fullSelectedKeys,
                                siblingPrefixes = updatedSiblingPrefixes,
                                probeFailed = probeResult.options.isEmpty() && !probeResult.blockedByActiveGame,
                                blockedByActiveGame = probeResult.blockedByActiveGame,
                            )
                        } else {
                            current
                        }
                    }
                }
            }
    }

    fun refreshCustomizedGames(systemId: String) {
        refreshCustomizedGamesJob?.cancel()
        refreshCustomizedGamesJob =
            viewModelScope.launch {
                val selectedCore = _detailState.value.selectedCore
                val includeGraphicsApi =
                    selectedCore != null && VulkanCoreRegistry.isSettingVisible(appContext, selectedCore.coreID)
                val games = loadCustomizedGamesForSystem(systemId, includeGraphicsApi)
                _detailState.update { current ->
                    if (current.system?.id?.dbname == systemId) {
                        current.copy(customizedGames = games)
                } else {
                    current
                }
            }
        }
    }

    private suspend fun loadCustomizedGamesForSystem(
        systemId: String,
        includeGraphicsApi: Boolean = true,
    ): List<Game> =
        withContext(Dispatchers.IO) {
            val ids =
                buildSet {
                    addAll(CoreVariablesManager.findGamesWithCoreOverrides(prefs))
                    addAll(ControllerConfigsManager.findGamesWithControllerOverrides(prefs))
                    if (includeGraphicsApi) {
                        addAll(GameProfileConfig.findGamesWithGraphicsApiOverrides(prefs))
                    }
                }.toList()
            if (ids.isEmpty()) return@withContext emptyList()
            retrogradeDb.gameDao().selectByIds(ids).filter { it.systemId == systemId }
        }

    fun saveCoreSelection(
        system: GameSystem,
        coreConfig: SystemCoreConfig,
    ) {
        viewModelScope.launch {
            coresSelection.updateCoreConfigForSystem(system, coreConfig.coreID)
            loadDetail(system.id.dbname, coreConfig.coreID.coreName)
        }
    }

    fun resetCoreToDefaults(
        system: GameSystem,
        coreConfig: SystemCoreConfig,
        bundle: CoreOptionsProbeRepository.CoreOptionsBundle,
        scope: SettingsScope,
        selectedGameId: Int?,
        customizedGameIds: List<Int>,
        includeGameOverridesInSystemReset: Boolean,
        siblingExclusiveKeys: Set<String> = emptySet(),
        siblingPrefixes: List<String> = emptyList(),
        installedCores: List<SystemCoreConfig> = emptyList(),
        onCompleted: () -> Unit = {},
    ) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val systemId = system.id.dbname
                val coreKeys = CoreSettingsKeyMatcher.collectCoreKeys(coreConfig, bundle)
                val corePrefixes = CoreSettingsKeyMatcher.deriveCorePrefixes(coreConfig.coreID, coreKeys)
                val clearAllForSystem = CoresSelection.supportedCoreConfigs(system).size <= 1
                val globalGraphicsApiKey = appContext.getString(R.string.pref_key_graphics_api)
                val handlesGraphicsApi = VulkanCoreRegistry.isEnabled(coreConfig.coreID)

                if (scope == SettingsScope.GAME && selectedGameId != null) {
                    CoreVariablesManager.clearCoreSpecificVariables(
                        sharedPreferences = prefs,
                        systemID = systemId,
                        coreKeys = coreKeys,
                        corePrefixes = corePrefixes,
                        excludedKeys = siblingExclusiveKeys,
                        siblingPrefixes = siblingPrefixes,
                        gameIds = listOf(selectedGameId),
                        includeSystemScope = false,
                        includeGameScope = true,
                        clearAllForSystemIfUnmatched = clearAllForSystem,
                    )
                    ControllerConfigsManager.clearGameControllerConfigs(
                        prefs,
                        listOf(selectedGameId),
                        coreConfig.coreID,
                    )
                    if (handlesGraphicsApi) {
                        GameProfileConfig.clearGraphicsApiOverride(
                            prefs,
                            SettingsScope.GAME,
                            selectedGameId,
                            systemId,
                            commit = true,
                        )
                    }
                } else {
                    CoreVariablesManager.clearCoreSpecificVariables(
                        sharedPreferences = prefs,
                        systemID = systemId,
                        coreKeys = coreKeys,
                        corePrefixes = corePrefixes,
                        excludedKeys = siblingExclusiveKeys,
                        siblingPrefixes = siblingPrefixes,
                        gameIds = customizedGameIds,
                        includeSystemScope = true,
                        includeGameScope = includeGameOverridesInSystemReset,
                        clearAllForSystemIfUnmatched = clearAllForSystem,
                    )
                    ControllerConfigsManager.clearControllerConfigsForCore(prefs, systemId, coreConfig.coreID)
                    if (includeGameOverridesInSystemReset) {
                        ControllerConfigsManager.clearGameControllerConfigs(
                            prefs,
                            customizedGameIds,
                            coreConfig.coreID,
                        )
                    }
                    val shouldClearPsxLeftJoystick =
                        system.id == SystemID.PSX &&
                            (
                                coreConfig.coreID == CoreID.SWANSTATION ||
                                    installedCores.none { it.coreID == CoreID.SWANSTATION }
                                )
                    if (shouldClearPsxLeftJoystick) {
                        prefs.edit().remove(ControllerConfigsManager.KEY_PSX_LEFT_JOYSTICK).commit()
                    }
                    val shouldClearSwapThreeDsDpadJoystick =
                        system.id == SystemID.NINTENDO_3DS &&
                            (
                                coreConfig.coreID == CoreID.AZAHAR ||
                                    installedCores.none { it.coreID == CoreID.AZAHAR }
                            )
                    if (shouldClearSwapThreeDsDpadJoystick) {
                        prefs.edit().remove(ControllerConfigsManager.KEY_SWAP_3DS_DPAD_JOYSTICK).commit()
                    }
                    if (handlesGraphicsApi) {
                        VulkanDeviceState.clearBlock(appContext, coreConfig.coreID)
                        if (includeGameOverridesInSystemReset) {
                            customizedGameIds.forEach { gameId ->
                                GameProfileConfig.clearGraphicsApiOverride(
                                    prefs,
                                    SettingsScope.GAME,
                                    gameId,
                                    systemId,
                                    commit = true,
                                )
                            }
                        }
                        restoreDefaultGraphicsApiForSystem(systemId, coreConfig.coreID, globalGraphicsApiKey)
                    }
                }
            }
            refreshCustomizedGames(system.id.dbname)
            refreshHub()
            onCompleted()
        }
    }

    fun resetAllCoresToDefaults(onCompleted: () -> Unit = {}) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                CoreVariablesManager.clearAllCoreOverrides(prefs)
                ControllerConfigsManager.clearAllControllerConfigs(prefs)
                GameProfileConfig.clearAllGraphicsApiOverrides(prefs)
                CoreID.entries.forEach { coreId ->
                    if (VulkanCoreRegistry.isEnabled(coreId)) {
                        VulkanDeviceState.clearBlock(appContext, coreId)
                    }
                }

                val globalGraphicsApiKey = appContext.getString(R.string.pref_key_graphics_api)
                if (prefs.contains(globalGraphicsApiKey)) {
                    GameSystem.all().forEach { system ->
                        val supported = CoresSelection.supportedCoreConfigs(system)
                        val preferred = coresSelection.getCoreConfigForSystem(system)
                        val targetVulkanCore =
                            supported.firstOrNull {
                                it.coreID == preferred.coreID && VulkanCoreRegistry.isEnabled(it.coreID)
                            } ?: supported.firstOrNull { VulkanCoreRegistry.isEnabled(it.coreID) }
                        if (targetVulkanCore != null) {
                            restoreDefaultGraphicsApiForSystem(
                                system.id.dbname,
                                targetVulkanCore.coreID,
                                globalGraphicsApiKey,
                            )
                        }
                    }
                }
            }
            refreshHub()
            onCompleted()
        }
    }

    fun clearSingleCustomOverride(
        systemId: String,
        prefKey: String,
        onCompleted: () -> Unit = {},
    ) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                CoreVariablesManager.removeCustomCoreVariable(prefs, prefKey)
            }
            refreshCustomizedGames(systemId)
            refreshHub()
            onCompleted()
        }
    }

    fun refreshThreeDsState() {
        val current = _detailState.value
        val selectedCore = current.selectedCore ?: return
        if (current.system?.id != SystemID.NINTENDO_3DS) return
        viewModelScope.launch {
            val (nickname, nand) =
                withContext(Dispatchers.IO) {
                    threeDsConfigManager.readNickname(selectedCore.coreID) to threeDsNandManager.inspectStatus()
                }
            _detailState.update { state ->
                if (state.system?.id == SystemID.NINTENDO_3DS) {
                    state.copy(threeDsNicknameState = nickname, threeDsNandStatus = nand)
                } else {
                    state
                }
            }
        }
    }

    fun saveThreeDsNickname(
        rawNickname: String,
        coreID: CoreID,
        onComplete: (ThreeDsConfigManager.SaveResult) -> Unit,
    ) = runThreeDsTask(
        coreID = coreID,
        action = {
            withContext(Dispatchers.IO) {
                if (GameProcessLock.isHeldByAnotherProcess(appContext)) {
                    ThreeDsConfigManager.SaveResult.IoError(
                        appContext.getString(R.string.threeds_nand_import_blocked_game),
                    )
                } else {
                    threeDsConfigManager.writeNickname(rawNickname, coreID)
                }
            }
        },
        onComplete = onComplete,
    )

    fun importThreeDsUris(
        uris: List<Uri>,
        coreID: CoreID,
        onComplete: (ThreeDsNandManager.ImportResult) -> Unit,
    ) {
        if (uris.isEmpty()) return
        runThreeDsTask(
            coreID = coreID,
            action = {
                threeDsNandManager.importFromUris(
                    context = appContext,
                    uris = uris,
                    isBlockedByActiveGame = GameProcessLock.isHeldByAnotherProcess(appContext),
                )
            },
            onComplete = onComplete,
        )
    }

    fun importThreeDsFolder(
        treeUri: Uri,
        coreID: CoreID,
        onComplete: (ThreeDsNandManager.ImportResult) -> Unit,
    ) = runThreeDsTask(
        coreID = coreID,
        action = {
            threeDsNandManager.importFromFolderUri(
                context = appContext,
                treeUri = treeUri,
                isBlockedByActiveGame = GameProcessLock.isHeldByAnotherProcess(appContext),
            )
        },
        onComplete = onComplete,
    )

    fun clearThreeDsSystemFiles(
        coreID: CoreID,
        onComplete: (Boolean) -> Unit,
    ) = runThreeDsTask(
        coreID = coreID,
        action = {
            threeDsNandManager.clearImportedSystemFiles(
                isBlockedByActiveGame = GameProcessLock.isHeldByAnotherProcess(appContext),
            )
        },
        onComplete = onComplete,
    )

    private inline fun <T> runThreeDsTask(
        coreID: CoreID,
        crossinline action: suspend () -> T,
        crossinline onComplete: (T) -> Unit,
    ) {
        if (_detailState.value.isUpdatingThreeDsFiles) return
        viewModelScope.launch {
            _detailState.update { it.copy(isUpdatingThreeDsFiles = true) }
            try {
                val result = action()
                val (nickname, nand) =
                    withContext(Dispatchers.IO) {
                        threeDsConfigManager.readNickname(coreID) to threeDsNandManager.inspectStatus()
                    }
                _detailState.update {
                    it.copy(
                        threeDsNicknameState = nickname,
                        threeDsNandStatus = nand,
                        isUpdatingThreeDsFiles = false,
                    )
                }
                onComplete(result)
            } finally {
                _detailState.update { it.copy(isUpdatingThreeDsFiles = false) }
            }
        }
    }

    private fun hasEffectiveSystemGraphicsOverride(
        systemId: String,
        coreID: CoreID,
        globalGraphicsApiKey: String,
    ): Boolean {
        if (!GameProfileConfig.hasGraphicsApiOverride(prefs, SettingsScope.SYSTEM, null, systemId)) {
            return false
        }
        val driverKey = GpuDriverSupport.driverKeyForScope(appContext, prefs, SettingsScope.SYSTEM, null, systemId)
        val appDefaultApi = VulkanCoreRegistry.defaultGraphicsApi(appContext, coreID, driverKey)
        val resolvedSystemApi =
            GameProfileConfig.resolveDisplay(
                prefs = prefs,
                scope = SettingsScope.SYSTEM,
                gameId = null,
                systemId = systemId,
                globalKeys =
                    GameProfileConfig.GlobalDisplayKeys(
                        shaderKey = "",
                        defaultShader = "",
                        hdModeKey = "",
                        casKey = "",
                        aspectRatioKey = "",
                        showFpsKey = "",
                        avoidCutoutKey = "",
                        graphicsApiKey = globalGraphicsApiKey,
                    ),
                defaultGraphicsApi = appDefaultApi,
            ).graphicsApi
        return resolvedSystemApi != appDefaultApi
    }

    private fun restoreDefaultGraphicsApiForSystem(
        systemId: String,
        coreID: CoreID,
        globalGraphicsApiKey: String,
    ) {
        if (!VulkanCoreRegistry.isSettingVisible(appContext, coreID)) {
            GameProfileConfig.clearGraphicsApiOverride(prefs, SettingsScope.SYSTEM, null, systemId, commit = true)
            return
        }
        val driverKey = GpuDriverSupport.driverKeyForScope(appContext, prefs, SettingsScope.SYSTEM, null, systemId)
        val appDefaultApi = VulkanCoreRegistry.defaultGraphicsApi(appContext, coreID, driverKey)
        val globalOverride = prefs.getString(globalGraphicsApiKey, null)
        if (globalOverride != null && globalOverride != appDefaultApi) {
            GameProfileConfig.saveGraphicsApi(
                prefs,
                SettingsScope.SYSTEM,
                null,
                systemId,
                globalGraphicsApiKey,
                appDefaultApi,
                commit = true,
            )
        } else {
            GameProfileConfig.clearGraphicsApiOverride(prefs, SettingsScope.SYSTEM, null, systemId, commit = true)
        }
    }

    fun prepareExportPreview(
        systemId: String? = null,
        coreName: String? = null,
        onReady: (CoreSettingsExportPreview) -> Unit,
    ) {
        if (_isTransferOperating.value) return
        viewModelScope.launch {
            _isTransferOperating.value = true
            try {
                val preview = transferManager.buildExportPreview(systemId, coreName)
                onReady(preview)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                onReady(CoreSettingsExportPreview(scope = CoreSettingsExportScope.ALL_CORES))
            } finally {
                _isTransferOperating.value = false
            }
        }
    }

    fun executeExport(
        uri: Uri,
        systemId: String?,
        coreName: String?,
        options: CoreSettingsExportOptions,
        onComplete: (Result<Int>) -> Unit,
    ) {
        if (_isTransferOperating.value) return
        viewModelScope.launch {
            _isTransferOperating.value = true
            try {
                val result = transferManager.exportToUri(uri, systemId, coreName, options)
                onComplete(result)
            } finally {
                _isTransferOperating.value = false
            }
        }
    }

    fun inspectImportUri(
        uri: Uri,
        targetSystemId: String? = null,
        targetCoreName: String? = null,
        onInspected: (CoreSettingsImportInspection) -> Unit,
    ) {
        if (_isTransferOperating.value) return
        viewModelScope.launch {
            _isTransferOperating.value = true
            try {
                val inspected = transferManager.inspectUri(uri, targetSystemId, targetCoreName)
                onInspected(inspected)
            } finally {
                _isTransferOperating.value = false
            }
        }
    }

    fun applyImport(
        inspection: CoreSettingsImportInspection.Ready,
        mode: CoreSettingsImportMode,
        includeGameOverrides: Boolean,
        restoreActiveCore: Boolean,
        onComplete: (CoreSettingsImportResult) -> Unit,
    ) {
        if (_isTransferOperating.value) return
        viewModelScope.launch {
            _isTransferOperating.value = true
            try {
                val result =
                    transferManager.applyImport(
                        inspection = inspection,
                        mode = mode,
                        includeGameOverrides = includeGameOverrides,
                        restoreActiveCore = restoreActiveCore,
                    )
                inspection.targetSystemId?.let { targetSys ->
                    val currentDetail = _detailState.value
                    if (currentDetail.system?.id?.dbname == targetSys) {
                        loadDetail(targetSys, currentDetail.selectedCore?.coreID?.coreName)
                    } else {
                        refreshCustomizedGames(targetSys)
                    }
                }
                refreshHub()
                onComplete(result)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                onComplete(CoreSettingsImportResult(errorMessage = t.message ?: "Import failed"))
            } finally {
                _isTransferOperating.value = false
            }
        }
    }
}
