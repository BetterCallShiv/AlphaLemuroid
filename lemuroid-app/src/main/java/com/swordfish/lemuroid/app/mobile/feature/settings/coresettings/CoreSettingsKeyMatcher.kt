package com.swordfish.lemuroid.app.mobile.feature.settings.coresettings

import com.swordfish.lemuroid.app.shared.coreoptions.CoreOption
import com.swordfish.lemuroid.app.shared.coreoptions.CoreOptionsProbeRepository
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemCoreConfig

internal data class CoreKeyAttribution(
    val coreKeys: Set<String>,
    val corePrefixes: List<String>,
    val siblingExclusiveKeys: Set<String>,
    val siblingPrefixes: List<String>,
    val clearAllForSystemIfUnmatched: Boolean,
) {
    fun matchesCore(rawKey: String): Boolean {
        if (rawKey in siblingExclusiveKeys) return false
        if (siblingPrefixes.any { rawKey.startsWith(it) && rawKey !in coreKeys }) return false
        if (clearAllForSystemIfUnmatched) return true
        if (rawKey in coreKeys) return true
        return corePrefixes.any { rawKey.startsWith(it) }
    }
}

internal object CoreSettingsKeyMatcher {
    fun collectCoreKeys(
        coreConfig: SystemCoreConfig,
        bundle: CoreOptionsProbeRepository.CoreOptionsBundle,
    ): Set<String> =
        buildSet {
            bundle.curatedOptions.forEach { add(it.getKey()) }
            bundle.allCoreOptions.forEach { add(it.variable.key) }
            coreConfig.exposedSettings.forEach { add(it.key) }
            coreConfig.exposedAdvancedSettings.forEach { add(it.key) }
            coreConfig.defaultSettings.forEach { add(it.key) }
        }

    fun collectCoreKeys(
        coreConfig: SystemCoreConfig,
        cachedOptions: List<CoreOption>,
    ): Set<String> =
        buildSet {
            cachedOptions.forEach { add(it.variable.key) }
            coreConfig.exposedSettings.forEach { add(it.key) }
            coreConfig.exposedAdvancedSettings.forEach { add(it.key) }
            coreConfig.defaultSettings.forEach { add(it.key) }
        }

    fun deriveCorePrefixes(
        coreID: CoreID,
        coreKeys: Set<String>,
    ): List<String> {
        val result = LinkedHashSet<String>()
        result.add("${coreID.coreName}_")
        result.add("${coreID.coreName}-")
        if (coreID == CoreID.AZAHAR || coreID == CoreID.CITRA) {
            result.add("citra_")
        }
        val counts = HashMap<String, Int>()
        coreKeys.forEach { key ->
            val underscore = key.indexOf('_')
            if (underscore > 0) {
                val p = key.substring(0, underscore + 1)
                counts[p] = (counts[p] ?: 0) + 1
            } else {
                val dash = key.indexOf('-')
                if (dash > 0) {
                    val p = key.substring(0, dash + 1)
                    counts[p] = (counts[p] ?: 0) + 1
                }
            }
        }
        counts.forEach { (prefix, count) ->
            if (count >= 2) {
                result.add(prefix)
            }
        }
        return result.toList()
    }

    fun computeSiblingPrefixes(
        selectedCoreId: CoreID?,
        siblingCores: List<SystemCoreConfig>,
        ownPrefixes: List<String>,
    ): List<String> {
        val ownSet = ownPrefixes.toSet()
        return buildList {
            siblingCores.forEach { sibling ->
                val p1 = "${sibling.coreID.coreName}_"
                val p2 = "${sibling.coreID.coreName}-"
                val sharesCitraNamespace =
                    (selectedCoreId == CoreID.AZAHAR || selectedCoreId == CoreID.CITRA) &&
                        p1 == "citra_"
                if (!sharesCitraNamespace && p1 !in ownSet) add(p1)
                if (!sharesCitraNamespace && p2 !in ownSet) add(p2)
            }
        }
    }

    fun buildAttribution(
        system: GameSystem,
        selectedCore: SystemCoreConfig,
        ownKeys: Set<String>,
        siblingKeys: Set<String>,
        siblingCores: List<SystemCoreConfig>,
    ): CoreKeyAttribution {
        val ownPrefixes = deriveCorePrefixes(selectedCore.coreID, ownKeys)
        val siblingPrefixes = computeSiblingPrefixes(selectedCore.coreID, siblingCores, ownPrefixes)
        return CoreKeyAttribution(
            coreKeys = ownKeys,
            corePrefixes = ownPrefixes,
            siblingExclusiveKeys = siblingKeys - ownKeys,
            siblingPrefixes = siblingPrefixes,
            clearAllForSystemIfUnmatched = CoresSelection.supportedCoreConfigs(system).size <= 1,
        )
    }

    suspend fun buildAttributionFromCache(
        system: GameSystem,
        selectedCore: SystemCoreConfig,
        probeRepository: CoreOptionsProbeRepository,
    ): CoreKeyAttribution {
        val supported = CoresSelection.supportedCoreConfigs(system)
        val ownKeys = collectCoreKeys(selectedCore, probeRepository.loadCachedCoreOptions(selectedCore.coreID))
        val siblingCores = supported.filter { it.coreID != selectedCore.coreID }
        val siblingKeys =
            buildSet {
                siblingCores.forEach { sibling ->
                    addAll(collectCoreKeys(sibling, probeRepository.loadCachedCoreOptions(sibling.coreID)))
                }
            }
        return buildAttribution(
            system = system,
            selectedCore = selectedCore,
            ownKeys = ownKeys,
            siblingKeys = siblingKeys,
            siblingCores = siblingCores,
        )
    }
}
