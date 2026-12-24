package com.swordfish.lemuroid.lib.core

import android.content.Context
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class MissingCoreInfo(
    val coreID: CoreID,
    val displayName: String,
    val systems: List<GameSystem>,
    val downloadSizeBytes: Long,
)

object MissingCores {
    suspend fun find(
        context: Context,
        retrogradeDatabase: RetrogradeDatabase,
        coresSelection: CoresSelection,
        directoriesManager: DirectoriesManager,
        manifest: CoreUpdateManifest? = null,
    ): List<MissingCoreInfo> =
        withContext(Dispatchers.IO) {
            val systemIds = retrogradeDatabase.gameDao().selectSystems()
            if (systemIds.isEmpty()) return@withContext emptyList()

            val effectiveManifest =
                manifest ?: CoreUpdateStorage.loadCachedManifest(context, directoriesManager)?.first
            val abi = CoreUpdater.resolveProcessAbi()

            val systemsByCore = LinkedHashMap<CoreID, MutableList<GameSystem>>()
            for (systemId in systemIds) {
                val system = runCatching { GameSystem.findById(systemId) }.getOrNull() ?: continue
                val coreConfig = coresSelection.getCoreConfigForSystem(system)
                if (!CoresSelection.isCoreConfigSupportedOnDevice(coreConfig)) continue
                systemsByCore.getOrPut(coreConfig.coreID) { mutableListOf() }.add(system)
            }

            val missing = ArrayList<MissingCoreInfo>()
            for ((coreID, systems) in systemsByCore) {
                val isInstalled =
                    CoreUpdater.findBundledLibrary(context, coreID) != null ||
                        CoreUpdater.findDownloadedLibrary(directoriesManager, coreID) != null
                if (isInstalled) continue
                val sizeBytes =
                    effectiveManifest
                        ?.cores
                        ?.get(coreID.coreName)
                        ?.abis
                        ?.get(abi)
                        ?.downloadSize
                        ?: 0L
                missing.add(
                    MissingCoreInfo(
                        coreID = coreID,
                        displayName = coreID.coreDisplayName,
                        systems = systems.sortedBy { it.id.dbname },
                        downloadSizeBytes = sizeBytes,
                    ),
                )
            }
            missing.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.displayName })
        }
}
