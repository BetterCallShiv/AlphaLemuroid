package com.swordfish.lemuroid.app.shared.coreoptions

import android.content.Context
import com.swordfish.lemuroid.app.shared.game.GameProcessLock
import com.swordfish.lemuroid.lib.core.CatalogOptionDescriptor
import com.swordfish.lemuroid.lib.core.CoreOptionCatalog
import com.swordfish.lemuroid.lib.core.CoreUpdater
import com.swordfish.lemuroid.lib.core.CoreVariable
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.ExposedSetting
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.logging.AppLoggingManager
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.libretrodroid.LibretroDroid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import timber.log.Timber

class CoreOptionsProbeRepository(
    context: Context,
    private val directoriesManager: DirectoriesManager,
) {
    private val appContext = context.applicationContext

    data class CoreOptionsBundle(
        val curatedOptions: List<LemuroidCoreOption>,
        val allCoreOptions: List<CoreOption>,
    )

    data class ProbeLoadResult(
        val options: List<CoreOption>,
        val blockedByActiveGame: Boolean = false,
    )

    suspend fun findInstalledCoreLibrary(coreID: CoreID): File? =
        CoreUpdater.findBundledLibrary(appContext, coreID)
            ?: CoreUpdater.findDownloadedLibrary(directoriesManager, coreID)

    suspend fun loadCachedCoreOptions(coreID: CoreID): List<CoreOption> =
        withContext(Dispatchers.IO) {
            val libraryFile = findInstalledCoreLibrary(coreID) ?: return@withContext emptyList()
            CoreOptionCatalog.getCachedOptions(appContext, coreID, libraryFile).orEmpty().toCoreOptions()
        }

    suspend fun loadCoreOptions(coreID: CoreID): ProbeLoadResult =
        withContext(Dispatchers.IO) {
            val libraryFile =
                findInstalledCoreLibrary(coreID) ?: run {
                    Timber.w("Core library not found for probing: %s", coreID.coreName)
                    return@withContext ProbeLoadResult(emptyList())
                }
            val cached = CoreOptionCatalog.getCachedOptions(appContext, coreID, libraryFile)
            if (!cached.isNullOrEmpty()) {
                return@withContext ProbeLoadResult(cached.toCoreOptions())
            }
            if (GameProcessLock.isHeldByAnotherProcess(appContext)) {
                Timber.i("Skipping live probe for %s while game process is active", coreID.coreName)
                return@withContext ProbeLoadResult(emptyList(), blockedByActiveGame = true)
            }
            val probed =
                probeMutex.withLock {
                    CoreOptionCatalog.getCachedOptions(appContext, coreID, libraryFile)
                        ?: run {
                            if (GameProcessLock.isHeldByAnotherProcess(appContext)) {
                                Timber.i("Skipping live probe for %s: game process acquired lock", coreID.coreName)
                                return@withLock null
                            }
                            val systemDirFile = directoriesManager.getSystemDirectory().apply { mkdirs() }
                            val savesDirFile = directoriesManager.getSavesDirectory().apply { mkdirs() }
                            val language = Locale.getDefault().language.ifBlank { "en" }
                            AppLoggingManager.ensureNativeLoggingConfigured(appContext)
                            val variables =
                                runCatching {
                                    LibretroDroid.probeVariables(
                                        libraryFile.absolutePath,
                                        systemDirFile.absolutePath,
                                        savesDirFile.absolutePath,
                                        language,
                                    )
                                }.onFailure { err ->
                                    Timber.e(err, "Failed probing core variables for %s", coreID.coreName)
                                }.getOrNull()
                            val saved = CoreOptionCatalog.saveVariables(appContext, coreID, variables, libraryFile)
                            Timber.i("Probed %d options for core %s", saved.size, coreID.coreName)
                            saved
                        }
                }
            if (probed == null) {
                ProbeLoadResult(emptyList(), blockedByActiveGame = true)
            } else {
                ProbeLoadResult(probed.toCoreOptions())
            }
        }

    fun buildCoreOptionsBundle(
        coreConfig: SystemCoreConfig,
        probedOptions: List<CoreOption>,
    ): CoreOptionsBundle {
        val defaultMap = coreConfig.defaultSettings.associate { it.key to it.value }
        val probedByKey = probedOptions.associateBy { it.variable.key }

        fun resolveExposed(setting: ExposedSetting): LemuroidCoreOption? {
            val existing = probedByKey[setting.key]
            if (existing != null) {
                return LemuroidCoreOption(setting, existing)
            }
            if (setting.values.isEmpty()) return null
            val fallbackValues = setting.values.map { it.key }
            val defaultVal = defaultMap[setting.key]?.takeIf { it in fallbackValues } ?: fallbackValues.first()
            return LemuroidCoreOption(
                setting,
                CoreOption(
                    variable = CoreVariable(setting.key, defaultVal),
                    name = "",
                    optionValues = fallbackValues,
                ),
            )
        }

        val curated =
            (coreConfig.exposedSettings + coreConfig.exposedAdvancedSettings)
                .mapNotNull(::resolveExposed)
        val extra =
            probedOptions.filter { it.optionValues.size >= 2 && !coreConfig.isOptionHidden(it.variable.key) }
        return CoreOptionsBundle(
            curatedOptions = curated,
            allCoreOptions = extra,
        )
    }

    private fun List<CatalogOptionDescriptor>.toCoreOptions(): List<CoreOption> =
        map { descriptor ->
            CoreOption(
                variable = CoreVariable(descriptor.key, descriptor.defaultValue),
                name = descriptor.name,
                optionValues = descriptor.values,
            )
        }

    companion object {
        private val probeMutex = Mutex()
    }
}
