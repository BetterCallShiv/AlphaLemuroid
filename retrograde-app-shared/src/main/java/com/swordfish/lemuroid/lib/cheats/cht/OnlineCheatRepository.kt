package com.swordfish.lemuroid.lib.cheats.cht

import android.content.Context
import com.swordfish.lemuroid.lib.cheats.GameIdentity
import com.swordfish.lemuroid.lib.cheats.sources.CheatSourceProvider
import com.swordfish.lemuroid.lib.cheats.sources.DolphinGeckoDbSource
import com.swordfish.lemuroid.lib.cheats.sources.DolphinOfficialSource
import com.swordfish.lemuroid.lib.cheats.sources.DolphinTitleCatalog
import com.swordfish.lemuroid.lib.cheats.sources.GeckoArchiveSource
import com.swordfish.lemuroid.lib.cheats.sources.LibretroDatabaseSource
import com.swordfish.lemuroid.lib.cheats.sources.OnlinePs2PnachSource
import com.swordfish.lemuroid.lib.cheats.sources.PspCwCheatDatabaseSource
import com.swordfish.lemuroid.lib.cheats.sources.ThreeDs60FpsSource
import com.swordfish.lemuroid.lib.cheats.sources.ThreeDsCtrpfSource
import com.swordfish.lemuroid.lib.cheats.sources.ThreeDsSharkiveSource
import com.swordfish.lemuroid.lib.library.db.entity.Game
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class CheatEntryFormat {
    LIBRETRO_CHT,
    CWCHEAT_INI,
    PS2_PNACH,
    DOLPHIN_INI,
    DOLPHIN_WIIRD_TXT,
    N3DS_GATEWAY_TXT,
}

data class OnlineCheatEntry(
    val fileName: String,
    val displayTitle: String,
    val systemFolder: String,
    val rawUrl: String,
    val matchScore: Int = 0,
    val sourceLabel: String = LibretroDatabaseSource.SOURCE_LABEL,
    val format: CheatEntryFormat = CheatEntryFormat.LIBRETRO_CHT,
    val isOfflineBundled: Boolean = false,
    val resolvedGameCode: String? = null,
    val byteOffset: Long = -1L,
    val byteLength: Int = -1,
) {
    val uniqueId: String
        get() = "$sourceLabel|$rawUrl|$fileName|$byteOffset"
}

class OnlineCheatRepository internal constructor(
    private val cacheDirProvider: () -> File,
    private val okHttpClient: OkHttpClient = sharedHttpClient,
    private val providers: List<CheatSourceProvider>,
) {
    constructor(
        context: Context,
        okHttpClient: OkHttpClient = sharedHttpClient,
    ) : this(
        cacheDirProvider = { context.cacheDir },
        okHttpClient = okHttpClient,
        providers =
            listOf(
                OnlinePs2PnachSource(context.applicationContext, { context.cacheDir }, okHttpClient),
                DolphinGeckoDbSource(context.applicationContext, { context.cacheDir }, okHttpClient),
                DolphinOfficialSource(context.applicationContext, { context.cacheDir }, okHttpClient),
                GeckoArchiveSource(context.applicationContext, { context.cacheDir }, okHttpClient),
                ThreeDs60FpsSource({ context.cacheDir }, okHttpClient),
                ThreeDsSharkiveSource({ context.cacheDir }, okHttpClient),
                ThreeDsCtrpfSource({ context.cacheDir }, okHttpClient),
                PspCwCheatDatabaseSource({ context.cacheDir }, okHttpClient),
                LibretroDatabaseSource({ context.cacheDir }, okHttpClient),
            ),
    )

    internal constructor(
        cacheDirProvider: () -> File,
        okHttpClient: OkHttpClient = sharedHttpClient,
    ) : this(
        cacheDirProvider = cacheDirProvider,
        okHttpClient = okHttpClient,
        providers =
            listOf(
                OnlinePs2PnachSource(null, cacheDirProvider, okHttpClient),
                DolphinGeckoDbSource(null, cacheDirProvider, okHttpClient),
                DolphinOfficialSource(null, cacheDirProvider, okHttpClient),
                GeckoArchiveSource(null, cacheDirProvider, okHttpClient),
                ThreeDs60FpsSource(cacheDirProvider, okHttpClient),
                ThreeDsSharkiveSource(cacheDirProvider, okHttpClient),
                ThreeDsCtrpfSource(cacheDirProvider, okHttpClient),
                PspCwCheatDatabaseSource(cacheDirProvider, okHttpClient),
                LibretroDatabaseSource(cacheDirProvider, okHttpClient),
            ),
    )

    companion object {
        private const val MAX_COMBINED_RESULTS = 60

        internal fun clearMemoryCache() {
            LibretroDatabaseSource.clearMemoryCache()
            PspCwCheatDatabaseSource.clearMemoryCache()
            OnlinePs2PnachSource.clearMemoryCache()
            DolphinTitleCatalog.clearMemoryCache()
            DolphinGeckoDbSource.clearMemoryCache()
            DolphinOfficialSource.clearMemoryCache()
            GeckoArchiveSource.clearMemoryCache()
            ThreeDs60FpsSource.clearMemoryCache()
            ThreeDsSharkiveSource.clearMemoryCache()
            ThreeDsCtrpfSource.clearMemoryCache()
        }

        private val sharedHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val req =
                        chain.request().newBuilder()
                            .header("User-Agent", "AlphaLemuroid")
                            .build()
                    chain.proceed(req)
                }
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(45, TimeUnit.SECONDS)
                .build()
        }

        fun getSystemFolder(systemId: String): String? =
            LibretroDatabaseSource.getSystemFolder(systemId)

        fun buildRawChtUrl(
            systemFolder: String,
            fileName: String,
        ): String = LibretroDatabaseSource.buildRawChtUrl(systemFolder, fileName)
    }

    fun hasSourcesForSystem(systemId: String): Boolean =
        providers.any { it.supportsSystem(systemId) }

    fun hasOfflineSourcesForSystem(systemId: String): Boolean =
        providers.any { it.isOfflineOnly && it.supportsSystem(systemId) }

    suspend fun prepareOfflineSources(
        systemId: String,
        game: Game? = null,
        identity: GameIdentity? = null,
        forceRefresh: Boolean = false,
    ): Boolean =
        withContext(Dispatchers.IO) {
            val offlineProviders = providers.filter { it.isOfflineOnly && it.supportsSystem(systemId) }
            if (offlineProviders.isEmpty()) return@withContext false
            var anyReady = false
            for (provider in offlineProviders) {
                runCatching {
                    if (provider.prepareIndex(systemId, game, identity, forceRefresh)) {
                        anyReady = true
                    }
                }.onFailure {
                    if (it is CancellationException) throw it
                    Timber.w(it, "Offline cheat provider %s failed", provider.sourceLabel)
                }
            }
            anyReady
        }

    suspend fun prepareOnlineSources(
        systemId: String,
        game: Game? = null,
        identity: GameIdentity? = null,
        forceRefresh: Boolean = false,
    ): Boolean =
        withContext(Dispatchers.IO) {
            val onlineProviders = providers.filter { !it.isOfflineOnly && it.supportsSystem(systemId) }
            if (onlineProviders.isEmpty()) return@withContext false

            var anySucceeded = false
            var lastError: Throwable? = null

            coroutineScope {
                val results =
                    onlineProviders.map { provider ->
                        async {
                            try {
                                provider.prepareIndex(systemId, game, identity, forceRefresh) to null
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Throwable) {
                                Timber.w(e, "Online cheat provider %s failed for %s", provider.sourceLabel, systemId)
                                false to e
                            }
                        }
                    }.awaitAll()

                for ((ok, err) in results) {
                    if (ok) anySucceeded = true
                    if (err != null) lastError = err
                }
            }

            if (!anySucceeded && lastError != null && !hasOfflineSourcesForSystem(systemId)) {
                throw lastError as Throwable
            }
            anySucceeded
        }

    fun search(
        systemId: String,
        query: String,
        game: Game? = null,
        identity: GameIdentity? = null,
    ): List<OnlineCheatEntry> {
        val matchingProviders = providers.filter { it.supportsSystem(systemId) }
        if (matchingProviders.isEmpty()) return emptyList()

        val combined = LinkedHashMap<String, OnlineCheatEntry>()
        for (provider in matchingProviders) {
            val entries =
                runCatching { provider.search(systemId, query, game, identity) }
                    .onFailure { Timber.w(it, "Search failed in provider %s", provider.sourceLabel) }
                    .getOrDefault(emptyList())
            for (entry in entries) {
                val existing = combined[entry.uniqueId]
                if (existing == null || entry.matchScore > existing.matchScore) {
                    combined[entry.uniqueId] = entry
                }
            }
        }

        return combined.values
            .sortedWith(
                compareByDescending<OnlineCheatEntry> { it.matchScore }
                    .thenByDescending { it.isOfflineBundled }
                    .thenBy { it.displayTitle.length }
                    .thenBy { it.displayTitle.lowercase(Locale.ROOT) },
            )
            .take(MAX_COMBINED_RESULTS)
    }

    suspend fun downloadChtContent(entry: OnlineCheatEntry): String =
        withContext(Dispatchers.IO) {
            val owner =
                providers.firstOrNull { it.ownsEntry(entry) }
                    ?: throw IOException("No provider found for cheat source '${entry.sourceLabel}'")
            owner.loadContent(entry)
        }

    suspend fun getSystemCheatFiles(
        systemId: String,
        game: Game? = null,
        forceRefresh: Boolean = false,
    ): List<String> {
        val libretro = providers.filterIsInstance<LibretroDatabaseSource>().firstOrNull() ?: return emptyList()
        return libretro.loadSystemCheatFiles(systemId, game, forceRefresh)
    }

    fun searchEntries(
        systemId: String,
        allFileNames: List<String>,
        query: String,
        game: Game? = null,
    ): List<OnlineCheatEntry> {
        val libretro = providers.filterIsInstance<LibretroDatabaseSource>().firstOrNull() ?: return emptyList()
        return libretro.searchEntries(systemId, allFileNames, query, game)
    }
}
