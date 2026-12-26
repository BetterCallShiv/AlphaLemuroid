package com.swordfish.lemuroid.app.mobile.feature.settings.coresettings

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.coreoptions.CoreOptionsProbeRepository
import com.swordfish.lemuroid.app.shared.game.GameProcessLock
import com.swordfish.lemuroid.app.shared.settings.ControllerConfigsManager
import com.swordfish.lemuroid.app.shared.settings.GameProfileConfig
import com.swordfish.lemuroid.app.shared.settings.SettingsScope
import com.swordfish.lemuroid.app.shared.vulkan.GpuDriverSupport
import com.swordfish.lemuroid.app.shared.vulkan.VulkanCoreRegistry
import com.swordfish.lemuroid.lib.core.CoreVariablesManager
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.LibraryGameArchiveManager
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.threeds.ThreeDsConfigManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CoreSettingsTransferManager internal constructor(
    private val appContext: Context,
    private val prefs: SharedPreferences,
    private val coresSelection: CoresSelection,
    private val probeRepository: CoreOptionsProbeRepository,
    private val retrogradeDb: RetrogradeDatabase,
    private val threeDsConfigManager: ThreeDsConfigManager,
    private val activeGameRunningCheck: () -> Boolean = {
        GameProcessLock.isHeldByAnotherProcess(appContext)
    },
) {
    private val json =
        Json {
            prettyPrint = true
            encodeDefaults = false
            ignoreUnknownKeys = true
        }

    suspend fun buildExportPreview(
        systemId: String?,
        coreName: String?,
    ): CoreSettingsExportPreview =
        withContext(Dispatchers.IO) {
            val allCandidateGameIds =
                (
                    CoreVariablesManager.findGamesWithCoreOverrides(prefs) +
                        ControllerConfigsManager.findGamesWithControllerOverrides(prefs) +
                        GameProfileConfig.findGamesWithGraphicsApiOverrides(prefs)
                ).toList()
            val gamesBySystem =
                if (allCandidateGameIds.isEmpty()) {
                    emptyMap()
                } else {
                    retrogradeDb.gameDao().selectByIds(allCandidateGameIds).groupBy { it.systemId }
                }

            if (systemId != null && coreName != null) {
                val system = runCatching { GameSystem.findById(systemId) }.getOrNull()
                val supported = system?.let { CoresSelection.supportedCoreConfigs(it) }.orEmpty()
                val coreConfig = supported.firstOrNull { it.coreID.coreName == coreName }
                if (system == null || coreConfig == null) {
                    return@withContext CoreSettingsExportPreview(scope = CoreSettingsExportScope.SINGLE_CORE)
                }
                val attribution =
                    CoreSettingsKeyMatcher.buildAttributionFromCache(
                        system = system,
                        selectedCore = coreConfig,
                        probeRepository = probeRepository,
                    )
                val installedCores = supported
                val systemGames = gamesBySystem[systemId].orEmpty()
                val entry =
                    exportCoreEntry(
                        system = system,
                        coreConfig = coreConfig,
                        attribution = attribution,
                        installedSystemCores = installedCores,
                        systemGames = systemGames,
                        includeGameOverrides = true,
                    )
                val overrideCount = countSystemOverrides(entry)
                return@withContext CoreSettingsExportPreview(
                    scope = CoreSettingsExportScope.SINGLE_CORE,
                    systemId = system.id.dbname,
                    systemTitle = appContext.getString(system.titleResId),
                    coreName = coreConfig.coreID.coreName,
                    coreDisplayName = coreConfig.coreID.coreDisplayName,
                    totalInstalledCores = 1,
                    modifiedCoresCount = if (hasAnyOverrides(entry)) 1 else 0,
                    systemOverrideCoresCount = if (overrideCount > 0) 1 else 0,
                    systemOverrideCount = overrideCount,
                    customizedGameCount = entry.gameOverrides.size,
                )
            }

            var installedCount = 0
            var modifiedCount = 0
            var systemOverrideCoresCount = 0
            val modifiedGameIds = HashSet<Int>()
            var activeSelections = 0

            for (system in GameSystem.all()) {
                val supported = CoresSelection.supportedCoreConfigs(system)
                val installed = supported
                if (installed.isEmpty()) continue
                if (installed.size > 1 && coresSelection.hasExplicitSelection(system)) {
                    activeSelections++
                }
                val systemGames = gamesBySystem[system.id.dbname].orEmpty()
                for (coreConfig in installed) {
                    installedCount++
                    val attribution =
                        CoreSettingsKeyMatcher.buildAttributionFromCache(
                            system = system,
                            selectedCore = coreConfig,
                            probeRepository = probeRepository,
                        )
                    val entry =
                        exportCoreEntry(
                            system = system,
                            coreConfig = coreConfig,
                            attribution = attribution,
                            installedSystemCores = installed,
                            systemGames = systemGames,
                            includeGameOverrides = true,
                        )
                    if (countSystemOverrides(entry) > 0) {
                        systemOverrideCoresCount++
                    }
                    if (hasAnyOverrides(entry)) {
                        modifiedCount++
                        systemGames.forEach { game ->
                            val hasVars =
                                CoreVariablesManager.getTypedCoreVariablesSync(
                                    prefs,
                                    system.id.dbname,
                                    game.id,
                                    SettingsScope.GAME,
                                ).keys.any { attribution.matchesCore(it) }
                            val hasApi =
                                VulkanCoreRegistry.isSettingVisible(appContext, coreConfig.coreID) &&
                                    GameProfileConfig.hasGraphicsApiOverride(
                                        prefs,
                                        SettingsScope.GAME,
                                        game.id,
                                        system.id.dbname,
                                    )
                            val hasControllers =
                                ControllerConfigsManager.hasGameControllerOverrides(
                                    prefs,
                                    game.id,
                                    coreConfig.coreID,
                                )
                            if (hasVars || hasApi || hasControllers) {
                                modifiedGameIds.add(game.id)
                            }
                        }
                    }
                }
            }

            CoreSettingsExportPreview(
                scope = CoreSettingsExportScope.ALL_CORES,
                totalInstalledCores = installedCount,
                modifiedCoresCount = modifiedCount,
                systemOverrideCoresCount = systemOverrideCoresCount,
                customizedGameCount = modifiedGameIds.size,
                hasActiveCoreSelections = activeSelections > 0,
            )
        }

    suspend fun buildExportFile(
        systemId: String?,
        coreName: String?,
        options: CoreSettingsExportOptions,
    ): CoreSettingsExportFile =
        withContext(Dispatchers.IO) {
            val allCandidateGameIds =
                if (options.includeGameOverrides) {
                    (
                        CoreVariablesManager.findGamesWithCoreOverrides(prefs) +
                            ControllerConfigsManager.findGamesWithControllerOverrides(prefs) +
                            GameProfileConfig.findGamesWithGraphicsApiOverrides(prefs)
                    ).toList()
                } else {
                    emptyList()
                }
            val gamesBySystem =
                if (allCandidateGameIds.isEmpty()) {
                    emptyMap()
                } else {
                    retrogradeDb.gameDao().selectByIds(allCandidateGameIds).groupBy { it.systemId }
                }

            val exportedEntries = ArrayList<ExportedCoreEntry>()
            val scope: CoreSettingsExportScope
            if (systemId != null && coreName != null) {
                scope = CoreSettingsExportScope.SINGLE_CORE
                val system = GameSystem.findById(systemId)
                val supported = CoresSelection.supportedCoreConfigs(system)
                val installed = supported
                val coreConfig = supported.first { it.coreID.coreName == coreName }
                val attribution =
                    CoreSettingsKeyMatcher.buildAttributionFromCache(
                        system = system,
                        selectedCore = coreConfig,
                        probeRepository = probeRepository,
                    )
                val entry =
                    exportCoreEntry(
                        system = system,
                        coreConfig = coreConfig,
                        attribution = attribution,
                        installedSystemCores = installed,
                        systemGames = gamesBySystem[systemId].orEmpty(),
                        includeGameOverrides = options.includeGameOverrides,
                        includeActiveCoreSelection = options.includeActiveCoreSelection,
                    )
                exportedEntries.add(entry)
            } else {
                scope = CoreSettingsExportScope.ALL_CORES
                for (system in GameSystem.all()) {
                    val supported = CoresSelection.supportedCoreConfigs(system)
                    val installed = supported
                    if (installed.isEmpty()) continue
                    val preferredCore = coresSelection.getCoreConfigForSystem(system)
                    val systemGames = gamesBySystem[system.id.dbname].orEmpty()
                    for (coreConfig in installed) {
                        val attribution =
                            CoreSettingsKeyMatcher.buildAttributionFromCache(
                                system = system,
                                selectedCore = coreConfig,
                                probeRepository = probeRepository,
                            )
                        val isActive =
                            if (options.includeActiveCoreSelection &&
                                installed.size > 1 &&
                                coresSelection.hasExplicitSelection(system)
                            ) {
                                coreConfig.coreID == preferredCore.coreID
                            } else {
                                null
                            }
                        val entry =
                            exportCoreEntry(
                                system = system,
                                coreConfig = coreConfig,
                                attribution = attribution,
                                installedSystemCores = installed,
                                systemGames = systemGames,
                                includeGameOverrides = options.includeGameOverrides,
                                explicitActiveFlag = isActive,
                            )
                        val includeEntry =
                            options.includeUnmodifiedCores ||
                                hasAnyOverrides(entry) ||
                                (isActive == true)
                        if (includeEntry) {
                            exportedEntries.add(entry)
                        }
                    }
                }
            }

            CoreSettingsExportFile(
                formatVersion = CoreSettingsExportFile.CURRENT_FORMAT_VERSION,
                scope = scope,
                appVersion = readAppVersionName(),
                exportedAt = System.currentTimeMillis(),
                cores = exportedEntries,
            )
        }

    suspend fun exportToUri(
        uri: Uri,
        systemId: String?,
        coreName: String?,
        options: CoreSettingsExportOptions,
    ): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val exportFile = buildExportFile(systemId, coreName, options)
                val payload = json.encodeToString(CoreSettingsExportFile.serializer(), exportFile)
                val out =
                    appContext.contentResolver.openOutputStream(uri)
                        ?: error("Unable to open destination file.")
                out.use { stream ->
                    stream.write(payload.toByteArray(Charsets.UTF_8))
                }
                Timber.i("Exported settings for %d core(s) (scope=%s)", exportFile.cores.size, exportFile.scope)
                exportFile.cores.size
            }.onFailure { err ->
                if (err is CancellationException) throw err
                Timber.e(err, "Failed exporting core settings (system=%s, core=%s)", systemId, coreName)
            }
        }

    suspend fun inspectUri(
        uri: Uri,
        targetSystemId: String? = null,
        targetCoreName: String? = null,
    ): CoreSettingsImportInspection =
        withContext(Dispatchers.IO) {
            val rawJson =
                runCatching {
                    val input =
                        appContext.contentResolver.openInputStream(uri)
                            ?: error("Unable to read selected file.")
                    input.use { readUtf8Bounded(it, MAX_IMPORT_JSON_BYTES) }
                }.getOrElse { err ->
                    if (err is CancellationException) throw err
                    if (err is FileTooLargeException) {
                        return@withContext CoreSettingsImportInspection.Invalid(
                            reason = ImportInvalidReason.INVALID_FORMAT,
                            detail = err.message,
                        )
                    }
                    Timber.w(err, "Failed reading core settings import URI")
                    return@withContext CoreSettingsImportInspection.Invalid(
                        reason = ImportInvalidReason.READ_ERROR,
                        detail = err.message,
                    )
                }

            inspectJson(rawJson, targetSystemId, targetCoreName)
        }

    internal suspend fun inspectJson(
        rawJson: String,
        targetSystemId: String? = null,
        targetCoreName: String? = null,
    ): CoreSettingsImportInspection {
        val exportFile =
            runCatching {
                json.decodeFromString(CoreSettingsExportFile.serializer(), rawJson)
            }.getOrElse { err ->
                Timber.w(err, "Invalid core settings export JSON")
                return CoreSettingsImportInspection.Invalid(
                    reason = ImportInvalidReason.INVALID_FORMAT,
                    detail = err.message,
                )
            }

        if (exportFile.formatVersion < 1) {
            return CoreSettingsImportInspection.Invalid(
                reason = ImportInvalidReason.INVALID_FORMAT,
                detail = exportFile.formatVersion.toString(),
            )
        }
        if (exportFile.formatVersion > CoreSettingsExportFile.CURRENT_FORMAT_VERSION) {
            return CoreSettingsImportInspection.Invalid(
                reason = ImportInvalidReason.UNSUPPORTED_VERSION,
                detail = exportFile.formatVersion.toString(),
            )
        }
        if (exportFile.cores.isEmpty()) {
            return CoreSettingsImportInspection.Invalid(reason = ImportInvalidReason.INVALID_FORMAT)
        }

        val targetEntries = exportFile.cores
        val systemIdsNeeded = targetEntries.map { it.systemId }.distinct()
        val gamesBySystem =
            if (systemIdsNeeded.isEmpty()) {
                emptyMap()
            } else {
                retrogradeDb.gameDao().selectAllBySystems(systemIdsNeeded).groupBy { it.systemId }
            }
        val lookupBySystem = gamesBySystem.mapValues { (_, list) -> GameLookup(list) }

        val matched = ArrayList<MatchedImportCore>()
        val skipped = ArrayList<SkippedImportCore>()

        if (targetSystemId != null && targetCoreName != null) {
            val exactEntry =
                targetEntries.firstOrNull {
                    it.systemId == targetSystemId && it.coreName == targetCoreName
                }
            val fallbackEntry =
                if (exactEntry == null && targetSystemId == SystemID.NINTENDO_3DS.dbname) {
                    targetEntries.firstOrNull {
                        it.systemId == targetSystemId &&
                            (it.coreName == CoreID.CITRA.coreName || it.coreName == CoreID.AZAHAR.coreName)
                    }
                } else {
                    null
                }
            val chosenEntry = exactEntry ?: fallbackEntry
            if (chosenEntry == null) {
                return CoreSettingsImportInspection.Invalid(
                    reason = ImportInvalidReason.NO_MATCHING_CORE,
                    detail = targetEntries.joinToString(", ") { it.coreDisplayName.ifBlank { it.coreName } },
                )
            }
            val system = runCatching { GameSystem.findById(targetSystemId) }.getOrNull()
            val targetCoreConfig =
                system?.let { CoresSelection.supportedCoreConfigs(it) }
                    ?.firstOrNull { it.coreID.coreName == targetCoreName }
            if (system == null || targetCoreConfig == null) {
                return CoreSettingsImportInspection.Invalid(reason = ImportInvalidReason.NO_MATCHING_CORE)
            }
            val lookup = lookupBySystem[targetSystemId]
            val matchedGames =
                chosenEntry.gameOverrides.count { lookup?.findMatch(it.fileName, it.baseName, it.title) != null }
            matched.add(
                MatchedImportCore(
                    entry = chosenEntry,
                    targetCoreName = targetCoreConfig.coreID.coreName,
                    targetCoreDisplayName = targetCoreConfig.coreID.coreDisplayName,
                    systemTitle = appContext.getString(system.titleResId),
                    isCompatibleSiblingFallback = exactEntry == null,
                    matchedGameCount = matchedGames,
                ),
            )
            targetEntries.forEach { entry ->
                if (entry !== chosenEntry) {
                    skipped.add(SkippedImportCore(entry, SkippedCoreReason.NOT_TARGET_CORE))
                }
            }
        } else {
            val handledTargets = HashSet<Pair<String, String>>()
            val deferredFallbackEntries = ArrayList<Triple<ExportedCoreEntry, GameSystem, SystemCoreConfig>>()
            for (entry in targetEntries) {
                val system = runCatching { GameSystem.findById(entry.systemId) }.getOrNull()
                if (system == null) {
                    skipped.add(SkippedImportCore(entry, SkippedCoreReason.UNKNOWN_SYSTEM))
                    continue
                }
                val supported = CoresSelection.supportedCoreConfigs(system)
                val exactCore =
                    supported.firstOrNull {
                        it.coreID.coreName == entry.coreName
                    }
                if (exactCore != null) {
                    val targetPair = system.id.dbname to exactCore.coreID.coreName
                    if (!handledTargets.add(targetPair)) {
                        skipped.add(SkippedImportCore(entry, SkippedCoreReason.NOT_TARGET_CORE))
                        continue
                    }
                    val lookup = lookupBySystem[system.id.dbname]
                    val matchedGames =
                        entry.gameOverrides.count { lookup?.findMatch(it.fileName, it.baseName, it.title) != null }
                    matched.add(
                        MatchedImportCore(
                            entry = entry,
                            targetCoreName = exactCore.coreID.coreName,
                            targetCoreDisplayName = exactCore.coreID.coreDisplayName,
                            systemTitle = appContext.getString(system.titleResId),
                            isCompatibleSiblingFallback = false,
                            matchedGameCount = matchedGames,
                        ),
                    )
                    continue
                }
                val compatible3dsCore =
                    if (entry.systemId == SystemID.NINTENDO_3DS.dbname &&
                        (entry.coreName == CoreID.CITRA.coreName || entry.coreName == CoreID.AZAHAR.coreName)
                    ) {
                        supported.firstOrNull {
                            it.coreID == CoreID.AZAHAR || it.coreID == CoreID.CITRA
                        }
                    } else {
                        null
                    }
                if (compatible3dsCore == null) {
                    skipped.add(SkippedImportCore(entry, SkippedCoreReason.NOT_INSTALLED))
                } else {
                    deferredFallbackEntries.add(Triple(entry, system, compatible3dsCore))
                }
            }
            for ((entry, system, compatibleCore) in deferredFallbackEntries) {
                val targetPair = system.id.dbname to compatibleCore.coreID.coreName
                if (!handledTargets.add(targetPair)) {
                    skipped.add(SkippedImportCore(entry, SkippedCoreReason.NOT_INSTALLED))
                    continue
                }
                val lookup = lookupBySystem[system.id.dbname]
                val matchedGames =
                    entry.gameOverrides.count { lookup?.findMatch(it.fileName, it.baseName, it.title) != null }
                matched.add(
                    MatchedImportCore(
                        entry = entry,
                        targetCoreName = compatibleCore.coreID.coreName,
                        targetCoreDisplayName = compatibleCore.coreID.coreDisplayName,
                        systemTitle = appContext.getString(system.titleResId),
                        isCompatibleSiblingFallback = true,
                        matchedGameCount = matchedGames,
                    ),
                )
            }
            if (matched.isEmpty()) {
                return CoreSettingsImportInspection.Invalid(
                    reason = ImportInvalidReason.NO_MATCHING_CORE,
                )
            }
        }

        val totalSystemOverrides = matched.sumOf { countSystemOverrides(it.entry) }
        val matchedGamesTotal = matched.sumOf { it.matchedGameCount }
        val totalGamesCount = matched.sumOf { it.entry.gameOverrides.size }

        return CoreSettingsImportInspection.Ready(
            file = exportFile,
            targetSystemId = targetSystemId,
            targetCoreName = targetCoreName,
            matchedEntries = matched,
            skippedEntries = skipped,
            totalSystemOverrides = totalSystemOverrides,
            matchedGameOverridesCount = matchedGamesTotal,
            totalGameOverridesCount = totalGamesCount,
            hasActiveCoreSelections = matched.any { it.entry.isActiveCoreForSystem == true },
            hasThreeDsNickname = matched.any { !it.entry.threeDsNickname.isNullOrBlank() },
        )
    }

    suspend fun applyImport(
        inspection: CoreSettingsImportInspection.Ready,
        mode: CoreSettingsImportMode,
        includeGameOverrides: Boolean,
        restoreActiveCore: Boolean,
    ): CoreSettingsImportResult =
        withContext(Dispatchers.IO) {
            try {
                val globalGraphicsApiKey = appContext.getString(R.string.pref_key_graphics_api)
                val systemIds = inspection.matchedEntries.map { it.entry.systemId }.distinct()
                val gamesBySystem =
                    if ((mode == CoreSettingsImportMode.REPLACE || includeGameOverrides) && systemIds.isNotEmpty()) {
                        retrogradeDb.gameDao().selectAllBySystems(systemIds).groupBy { it.systemId }
                    } else {
                        emptyMap()
                    }
                val lookupBySystem = gamesBySystem.mapValues { (_, games) -> GameLookup(games) }

                var importedCores = 0
                var gamesRestored = 0
                var gamesUnmatched = 0
                var activeCoresUpdated = 0
                var threeDsNicknameSkipped = false
                var firstError: String? = null

                val hasSwanStationPsxLeftJoystick =
                    inspection.matchedEntries.any {
                        it.entry.systemId == SystemID.PSX.dbname &&
                            it.targetCoreName == CoreID.SWANSTATION.coreName &&
                            it.entry.psxLeftJoystick != null
                    }

                for (matchedCore in inspection.matchedEntries) {
                    val entry = matchedCore.entry
                    val system = runCatching { GameSystem.findById(entry.systemId) }.getOrNull() ?: continue
                    val supported = CoresSelection.supportedCoreConfigs(system)
                    val targetCore =
                        supported.firstOrNull { it.coreID.coreName == matchedCore.targetCoreName }
                            ?: continue
                    val attribution =
                        CoreSettingsKeyMatcher.buildAttributionFromCache(
                            system = system,
                            selectedCore = targetCore,
                            probeRepository = probeRepository,
                        )
                    val installedCores = supported
                    val handlesGraphicsApi = VulkanCoreRegistry.isSettingVisible(appContext, targetCore.coreID)
                    var appliedAnythingToCore = mode == CoreSettingsImportMode.REPLACE

                    if (mode == CoreSettingsImportMode.REPLACE) {
                        val systemGameIds = gamesBySystem[system.id.dbname]?.map { it.id }?.toSet().orEmpty()
                        val existingCustomizedGameIds =
                            if (includeGameOverrides && systemGameIds.isNotEmpty()) {
                                val gameApiIds =
                                    if (handlesGraphicsApi) {
                                        GameProfileConfig.findGamesWithGraphicsApiOverrides(prefs)
                                    } else {
                                        emptySet()
                                    }
                                val gameControllerIds = ControllerConfigsManager.findGamesWithControllerOverrides(prefs)
                                (CoreVariablesManager.findGamesWithCoreOverrides(prefs) + gameApiIds + gameControllerIds)
                                    .filter { it in systemGameIds }
                            } else {
                                emptyList()
                            }
                        CoreVariablesManager.clearCoreSpecificVariables(
                            sharedPreferences = prefs,
                            systemID = system.id.dbname,
                            coreKeys = attribution.coreKeys,
                            corePrefixes = attribution.corePrefixes,
                            excludedKeys = attribution.siblingExclusiveKeys,
                            siblingPrefixes = attribution.siblingPrefixes,
                            gameIds = existingCustomizedGameIds,
                            includeSystemScope = true,
                            includeGameScope = includeGameOverrides,
                            clearAllForSystemIfUnmatched = attribution.clearAllForSystemIfUnmatched,
                        )
                        if (!matchedCore.isCompatibleSiblingFallback) {
                            ControllerConfigsManager.clearControllerConfigsForCore(
                                prefs,
                                system.id.dbname,
                                targetCore.coreID,
                            )
                            ControllerConfigsManager.clearGameControllerConfigs(
                                prefs,
                                existingCustomizedGameIds,
                                targetCore.coreID,
                            )
                        }
                        if (system.id == SystemID.PSX &&
                            (
                                targetCore.coreID == CoreID.SWANSTATION ||
                                    installedCores.none { it.coreID == CoreID.SWANSTATION }
                            )
                        ) {
                            prefs.edit().remove(ControllerConfigsManager.KEY_PSX_LEFT_JOYSTICK).commit()
                        }
                        if (system.id == SystemID.NINTENDO_3DS &&
                            !matchedCore.isCompatibleSiblingFallback &&
                            (
                                targetCore.coreID == CoreID.AZAHAR ||
                                    installedCores.none { it.coreID == CoreID.AZAHAR }
                            )
                        ) {
                            prefs.edit().remove(ControllerConfigsManager.KEY_SWAP_3DS_DPAD_JOYSTICK).commit()
                        }
                        if (handlesGraphicsApi) {
                            if (includeGameOverrides) {
                                existingCustomizedGameIds.forEach { gameId ->
                                    GameProfileConfig.clearGraphicsApiOverride(
                                        prefs,
                                        SettingsScope.GAME,
                                        gameId,
                                        system.id.dbname,
                                        commit = true,
                                    )
                                }
                            }
                            GameProfileConfig.clearGraphicsApiOverride(
                                prefs,
                                SettingsScope.SYSTEM,
                                null,
                                system.id.dbname,
                                commit = true,
                            )
                        }
                    }

                    val typedSystemVars =
                        filterAndNormalizeCoreVariables(
                            rawVariables = entry.systemCoreVariables,
                            system = system,
                            targetCoreId = targetCore.coreID,
                            attribution = attribution,
                            isCompatibleSiblingFallback = matchedCore.isCompatibleSiblingFallback,
                        )
                    if (typedSystemVars.isNotEmpty()) {
                        CoreVariablesManager.putTypedCoreVariables(
                            sharedPreferences = prefs,
                            systemID = system.id.dbname,
                            scope = SettingsScope.SYSTEM,
                            entries = typedSystemVars,
                            commit = true,
                        )
                        appliedAnythingToCore = true
                    }

                    if (!matchedCore.isCompatibleSiblingFallback &&
                        writeControllerTypes(entry.controllerTypes, system, targetCore)
                    ) {
                        appliedAnythingToCore = true
                    }

                    if (entry.psxLeftJoystick != null &&
                        system.id == SystemID.PSX &&
                        (
                            targetCore.coreID == CoreID.SWANSTATION ||
                                !hasSwanStationPsxLeftJoystick
                        )
                    ) {
                        prefs.edit()
                            .putBoolean(ControllerConfigsManager.KEY_PSX_LEFT_JOYSTICK, entry.psxLeftJoystick)
                            .commit()
                        appliedAnythingToCore = true
                    }

                    if (entry.swapThreeDsDpadJoystick != null && system.id == SystemID.NINTENDO_3DS) {
                        prefs.edit()
                            .putBoolean(
                                ControllerConfigsManager.KEY_SWAP_3DS_DPAD_JOYSTICK,
                                entry.swapThreeDsDpadJoystick,
                            )
                            .commit()
                        appliedAnythingToCore = true
                    }

                    val importedApi = entry.graphicsApi
                    val isSupportedApi =
                        importedApi == GameProfileConfig.GRAPHICS_API_OPENGL ||
                            importedApi == GameProfileConfig.GRAPHICS_API_VULKAN
                    if (handlesGraphicsApi && isSupportedApi && importedApi != null) {
                        GameProfileConfig.saveGraphicsApi(
                            prefs = prefs,
                            scope = SettingsScope.SYSTEM,
                            gameId = null,
                            systemId = system.id.dbname,
                            globalKey = globalGraphicsApiKey,
                            value = importedApi,
                            commit = true,
                        )
                        appliedAnythingToCore = true
                    }

                    if (includeGameOverrides && entry.gameOverrides.isNotEmpty()) {
                        val lookup = lookupBySystem[system.id.dbname]
                        entry.gameOverrides.forEach { gameOverride ->
                            val matchedGame =
                                lookup?.findMatch(
                                    fileName = gameOverride.fileName,
                                    baseName = gameOverride.baseName,
                                    title = gameOverride.title,
                                )
                            if (matchedGame == null) {
                                gamesUnmatched++
                                return@forEach
                            }
                            val typedGameVars =
                                filterAndNormalizeCoreVariables(
                                    rawVariables = gameOverride.coreVariables,
                                    system = system,
                                    targetCoreId = targetCore.coreID,
                                    attribution = attribution,
                                    isCompatibleSiblingFallback = matchedCore.isCompatibleSiblingFallback,
                                )
                            var gameApplied = false
                            if (typedGameVars.isNotEmpty()) {
                                CoreVariablesManager.putTypedCoreVariables(
                                    sharedPreferences = prefs,
                                    systemID = system.id.dbname,
                                    gameId = matchedGame.id,
                                    scope = SettingsScope.GAME,
                                    entries = typedGameVars,
                                    commit = true,
                                )
                                gameApplied = true
                            }
                            val gameApi = gameOverride.graphicsApi
                            val isGameApiSupported =
                                gameApi == GameProfileConfig.GRAPHICS_API_OPENGL ||
                                    gameApi == GameProfileConfig.GRAPHICS_API_VULKAN
                            if (handlesGraphicsApi && isGameApiSupported && gameApi != null) {
                                GameProfileConfig.saveGraphicsApi(
                                    prefs = prefs,
                                    scope = SettingsScope.GAME,
                                    gameId = matchedGame.id,
                                    systemId = system.id.dbname,
                                    globalKey = globalGraphicsApiKey,
                                    value = gameApi,
                                    commit = true,
                                )
                                gameApplied = true
                            }
                            if (!matchedCore.isCompatibleSiblingFallback &&
                                writeControllerTypes(
                                    gameOverride.controllerTypes,
                                    system,
                                    targetCore,
                                    matchedGame.id,
                                    SettingsScope.GAME,
                                )
                            ) {
                                gameApplied = true
                            }
                            if (gameApplied) {
                                gamesRestored++
                                appliedAnythingToCore = true
                            }
                        }
                    }

                    val nickname = entry.threeDsNickname?.trim()
                    if (!nickname.isNullOrEmpty() && system.id == SystemID.NINTENDO_3DS) {
                        if (activeGameRunningCheck()) {
                            threeDsNicknameSkipped = true
                        } else {
                            when (val saveResult = threeDsConfigManager.writeNickname(nickname, targetCore.coreID)) {
                                is ThreeDsConfigManager.SaveResult.Success -> {
                                    appliedAnythingToCore = true
                                }
                                ThreeDsConfigManager.SaveResult.InvalidNickname -> {
                                    firstError = firstError ?: "Invalid 3DS nickname in import file"
                                }
                                ThreeDsConfigManager.SaveResult.CorruptConfigFile -> {
                                    firstError = firstError ?: "3DS config file could not be parsed"
                                }
                                is ThreeDsConfigManager.SaveResult.IoError -> {
                                    firstError = firstError ?: saveResult.message
                                }
                            }
                        }
                    }

                    if (restoreActiveCore && entry.isActiveCoreForSystem == true && supported.size > 1) {
                        coresSelection.updateCoreConfigForSystem(system, targetCore.coreID)
                        activeCoresUpdated++
                        appliedAnythingToCore = true
                    }

                    if (appliedAnythingToCore) {
                        importedCores++
                    }
                }

                Timber.i(
                    "Imported core settings: cores=%d skipped=%d games=%d/%d activeCores=%d threeDsSkipped=%b",
                    importedCores,
                    inspection.skippedEntries.size,
                    gamesRestored,
                    gamesRestored + gamesUnmatched,
                    activeCoresUpdated,
                    threeDsNicknameSkipped,
                )

                CoreSettingsImportResult(
                    importedCoreCount = importedCores,
                    skippedCoreCount = inspection.skippedEntries.size,
                    gameOverridesRestored = gamesRestored,
                    gameOverridesUnmatched = gamesUnmatched,
                    activeCoresUpdated = activeCoresUpdated,
                    threeDsNicknameSkippedActiveGame = threeDsNicknameSkipped,
                    errorMessage = firstError,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Timber.e(t, "Failed applying core settings import")
                CoreSettingsImportResult(errorMessage = t.message ?: "Import failed")
            }
        }

    private fun writeControllerTypes(
        controllerTypes: Map<Int, String>,
        system: GameSystem,
        targetCore: SystemCoreConfig,
        gameId: Int? = null,
        scope: SettingsScope = SettingsScope.SYSTEM,
    ): Boolean {
        val validTypes =
            controllerTypes.filter { (port, controllerName) ->
                targetCore.controllerConfigs[port].orEmpty().any { it.name == controllerName }
            }
        if (validTypes.isEmpty()) return false
        val editor = prefs.edit()
        validTypes.forEach { (port, controllerName) ->
            editor.putString(
                ControllerConfigsManager.getSharedPreferencesId(
                    system.id.dbname,
                    targetCore.coreID,
                    port,
                    gameId,
                    scope,
                ),
                controllerName,
            )
        }
        editor.commit()
        return true
    }

    private fun readControllerTypes(
        systemId: String,
        coreConfig: SystemCoreConfig,
        gameId: Int? = null,
        scope: SettingsScope = SettingsScope.SYSTEM,
    ): Map<Int, String> {
        val result = LinkedHashMap<Int, String>()
        coreConfig.controllerConfigs.keys.sorted().forEach { port ->
            val prefId =
                ControllerConfigsManager.getSharedPreferencesId(systemId, coreConfig.coreID, port, gameId, scope)
            val savedName = prefs.getString(prefId, null)
            if (!savedName.isNullOrBlank()) {
                result[port] = savedName
            }
        }
        return result
    }

    private fun filterAndNormalizeCoreVariables(
        rawVariables: Map<String, ExportedPrefValue>,
        system: GameSystem,
        targetCoreId: CoreID,
        attribution: CoreKeyAttribution,
        isCompatibleSiblingFallback: Boolean,
    ): Map<String, Any> {
        val result = LinkedHashMap<String, Any>()
        rawVariables.forEach { (rawKey, encoded) ->
            val raw = encoded.toRawOrNull() ?: return@forEach
            val (mappedKey, mappedVal) =
                if (isCompatibleSiblingFallback && system.id == SystemID.NINTENDO_3DS) {
                    CoreVariablesManager.normalize3dsCoreVariableEntry(targetCoreId, rawKey, raw)
                } else {
                    rawKey to raw
                }
            if (mappedKey.isNotBlank() && attribution.matchesCore(mappedKey)) {
                result[mappedKey] = mappedVal
            }
        }
        return result
    }

    private fun countSystemOverrides(entry: ExportedCoreEntry): Int =
        entry.systemCoreVariables.size +
            entry.controllerTypes.size +
            (if (entry.graphicsApi != null) 1 else 0) +
            (if (entry.psxLeftJoystick != null) 1 else 0) +
            (if (entry.swapThreeDsDpadJoystick != null) 1 else 0) +
            (if (!entry.threeDsNickname.isNullOrBlank()) 1 else 0)

    private fun exportCoreEntry(
        system: GameSystem,
        coreConfig: SystemCoreConfig,
        attribution: CoreKeyAttribution,
        installedSystemCores: List<SystemCoreConfig>,
        systemGames: List<Game>,
        includeGameOverrides: Boolean,
        includeActiveCoreSelection: Boolean = true,
        explicitActiveFlag: Boolean? = null,
    ): ExportedCoreEntry {
        val systemId = system.id.dbname
        val rawSystemVars =
            CoreVariablesManager.getTypedCoreVariablesSync(
                sharedPreferences = prefs,
                systemID = systemId,
                scope = SettingsScope.SYSTEM,
            )
        val filteredSystemVars = LinkedHashMap<String, ExportedPrefValue>()
        rawSystemVars.forEach { (rawKey, rawVal) ->
            if (attribution.matchesCore(rawKey)) {
                ExportedPrefValue.fromRaw(rawVal)?.let { filteredSystemVars[rawKey] = it }
            }
        }

        val controllerTypes = readControllerTypes(systemId, coreConfig)

        val handlesGraphicsApi = VulkanCoreRegistry.isSettingVisible(appContext, coreConfig.coreID)
        val systemGraphicsApi =
            if (handlesGraphicsApi &&
                GameProfileConfig.hasGraphicsApiOverride(prefs, SettingsScope.SYSTEM, null, systemId)
            ) {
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
                            graphicsApiKey = appContext.getString(R.string.pref_key_graphics_api),
                        ),
                    defaultGraphicsApi =
                        VulkanCoreRegistry.defaultGraphicsApi(
                            appContext,
                            coreConfig.coreID,
                            GpuDriverSupport.driverKeyForScope(appContext, prefs, SettingsScope.SYSTEM, null, systemId),
                        ),
                ).graphicsApi
            } else {
                null
            }

        val psxLeftJoystick =
            if (system.id == SystemID.PSX &&
                (
                    coreConfig.coreID == CoreID.SWANSTATION ||
                        installedSystemCores.none { it.coreID == CoreID.SWANSTATION }
                ) &&
                prefs.getBoolean(ControllerConfigsManager.KEY_PSX_LEFT_JOYSTICK, false)
            ) {
                true
            } else {
                null
            }

        val swapThreeDsDpadJoystick =
            if (system.id == SystemID.NINTENDO_3DS &&
                (
                    coreConfig.coreID == CoreID.AZAHAR ||
                        installedSystemCores.none { it.coreID == CoreID.AZAHAR }
                ) &&
                prefs.getBoolean(ControllerConfigsManager.KEY_SWAP_3DS_DPAD_JOYSTICK, false)
            ) {
                true
            } else {
                null
            }

        val threeDsNickname =
            if (system.id == SystemID.NINTENDO_3DS) {
                val state = threeDsConfigManager.readNickname(coreConfig.coreID)
                state.nickname.trim().takeIf { state.isCustomConfigured && it.isNotEmpty() }
            } else {
                null
            }

        val exportedGames =
            if (includeGameOverrides) {
                systemGames.mapNotNull { game ->
                    val rawGameVars =
                        CoreVariablesManager.getTypedCoreVariablesSync(
                            sharedPreferences = prefs,
                            systemID = systemId,
                            gameId = game.id,
                            scope = SettingsScope.GAME,
                        )
                    val filteredGameVars = LinkedHashMap<String, ExportedPrefValue>()
                    rawGameVars.forEach { (rawKey, rawVal) ->
                        if (attribution.matchesCore(rawKey)) {
                            ExportedPrefValue.fromRaw(rawVal)?.let { filteredGameVars[rawKey] = it }
                        }
                    }
                    val gameGraphicsApi =
                        if (handlesGraphicsApi &&
                            GameProfileConfig.hasGraphicsApiOverride(prefs, SettingsScope.GAME, game.id, systemId)
                        ) {
                            GameProfileConfig.resolveDisplay(
                                prefs = prefs,
                                scope = SettingsScope.GAME,
                                gameId = game.id,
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
                                        graphicsApiKey = appContext.getString(R.string.pref_key_graphics_api),
                                    ),
                                defaultGraphicsApi =
                                    VulkanCoreRegistry.defaultGraphicsApi(
                                        appContext,
                                        coreConfig.coreID,
                                        GpuDriverSupport.driverKeyForScope(
                                            appContext,
                                            prefs,
                                            SettingsScope.GAME,
                                            game.id,
                                            systemId,
                                        ),
                                    ),
                            ).graphicsApi
                        } else {
                            null
                        }
                    val gameControllerTypes =
                        readControllerTypes(systemId, coreConfig, game.id, SettingsScope.GAME)
                    if (filteredGameVars.isEmpty() && gameGraphicsApi == null && gameControllerTypes.isEmpty()) {
                        null
                    } else {
                        ExportedGameCoreOverrides(
                            fileName = LibraryGameArchiveManager.identityName(game),
                            baseName = LibraryGameArchiveManager.identityBase(game),
                            title = game.title,
                            graphicsApi = gameGraphicsApi,
                            coreVariables = filteredGameVars,
                            controllerTypes = gameControllerTypes,
                        )
                    }
                }
            } else {
                emptyList()
            }

        val activeFlag =
            explicitActiveFlag ?: if (
                includeActiveCoreSelection &&
                CoresSelection.supportedCoreConfigs(system).size > 1
            ) {
                prefs.getString(
                    CoresSelection.computeSystemPreferenceKey(system.id),
                    null,
                ) == coreConfig.coreID.coreName
            } else {
                null
            }

        return ExportedCoreEntry(
            systemId = systemId,
            coreName = coreConfig.coreID.coreName,
            coreDisplayName = coreConfig.coreID.coreDisplayName,
            isActiveCoreForSystem = activeFlag,
            graphicsApi = systemGraphicsApi,
            psxLeftJoystick = psxLeftJoystick,
            swapThreeDsDpadJoystick = swapThreeDsDpadJoystick,
            threeDsNickname = threeDsNickname,
            systemCoreVariables = filteredSystemVars,
            controllerTypes = controllerTypes,
            gameOverrides = exportedGames,
        )
    }

    private fun hasAnyOverrides(entry: ExportedCoreEntry): Boolean =
        entry.systemCoreVariables.isNotEmpty() ||
            entry.controllerTypes.isNotEmpty() ||
            entry.graphicsApi != null ||
            entry.psxLeftJoystick != null ||
            entry.swapThreeDsDpadJoystick != null ||
            !entry.threeDsNickname.isNullOrBlank() ||
            entry.gameOverrides.isNotEmpty()

    private class FileTooLargeException(message: String) : Exception(message)

    private fun readUtf8Bounded(
        input: InputStream,
        maxBytes: Int,
    ): String {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw FileTooLargeException("Selected file is larger than 16 MB.")
            }
            out.write(buf, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun readAppVersionName(): String =
        runCatching {
            appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName.orEmpty()
        }.getOrDefault("")

    internal class GameLookup(games: List<Game>) {
        private val javaByFileNameAndTitle =
            games.filter { it.systemId == SystemID.J2ME.dbname }.associateBy { it.fileName to it.title }
        private val byFileName = games.filter { it.fileName.isNotBlank() }.associateBy { LibraryGameArchiveManager.identityName(it) }
        private val byBaseName =
            games.mapNotNull { game ->
                val base = LibraryGameArchiveManager.identityBase(game)
                if (base.isNotBlank()) base to game else null
            }.toMap()
        private val byTitle =
            games.mapNotNull { game ->
                val normalizedTitle = game.title.lowercase(Locale.ROOT).trim()
                if (normalizedTitle.isNotEmpty()) normalizedTitle to game else null
            }.toMap()
        private val byNormalized =
            games.mapNotNull { game ->
                val norm = normalizeName(LibraryGameArchiveManager.identityBase(game))
                if (norm.isNotEmpty()) norm to game else null
            }.toMap()

        fun findMatch(
            fileName: String,
            baseName: String,
            title: String,
        ): Game? =
            javaByFileNameAndTitle[fileName to title]
                ?: fileName.takeIf { it.isNotBlank() }?.let { byFileName[it] }
                ?: baseName.takeIf { it.isNotBlank() }?.let { byBaseName[it] }
                ?: title.lowercase(Locale.ROOT).trim().takeIf { it.isNotEmpty() }?.let { byTitle[it] }
                ?: normalizeName(baseName).takeIf { it.isNotEmpty() }?.let { byNormalized[it] }

        private fun normalizeName(raw: String): String = raw.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
    }

    companion object {
        private const val MAX_IMPORT_JSON_BYTES = 16 * 1024 * 1024

        fun suggestExportFileName(
            systemId: String? = null,
            coreName: String? = null,
        ): String {
            val stamp = SimpleDateFormat("yyyyMMddHHmm", Locale.US).format(Date())
            return if (systemId != null && coreName != null) {
                "AlphaLemuroid-core-settings-$systemId-$coreName-$stamp.json"
            } else {
                "AlphaLemuroid-core-settings-all-$stamp.json"
            }
        }
    }
}
