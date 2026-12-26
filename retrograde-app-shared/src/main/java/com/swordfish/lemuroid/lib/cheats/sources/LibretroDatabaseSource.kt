package com.swordfish.lemuroid.lib.cheats.sources

import com.swordfish.lemuroid.lib.cheats.GameIdentity
import com.swordfish.lemuroid.lib.cheats.cht.CheatEntryFormat
import com.swordfish.lemuroid.lib.cheats.cht.OnlineCheatEntry
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.scraper.ScreenScraperClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class LibretroDatabaseSource(
    private val cacheDirProvider: () -> File,
    private val okHttpClient: OkHttpClient,
) : CheatSourceProvider {
    override val sourceLabel: String = SOURCE_LABEL

    companion object {
        const val SOURCE_LABEL = "Libretro"
        private const val CACHE_TTL_MS = 7L * 24L * 60L * 60L * 1000L
        private const val FILE_CACHE_TTL_MS = 24L * 60L * 60L * 1000L
        private const val MAX_SEARCH_RESULTS = 60

        private val SYSTEM_FOLDERS =
            mapOf(
                SystemID.NES.dbname to "Nintendo - Nintendo Entertainment System",
                SystemID.SNES.dbname to "Nintendo - Super Nintendo Entertainment System",
                SystemID.GB.dbname to "Nintendo - Game Boy",
                SystemID.GBC.dbname to "Nintendo - Game Boy Color",
                SystemID.GBA.dbname to "Nintendo - Game Boy Advance",
                SystemID.GENESIS.dbname to "Sega - Mega Drive - Genesis",
                SystemID.SEGACD.dbname to "Sega - Mega-CD - Sega CD",
                SystemID.SMS.dbname to "Sega - Master System - Mark III",
                SystemID.GG.dbname to "Sega - Game Gear",
                SystemID.PSX.dbname to "Sony - PlayStation",
                SystemID.N64.dbname to "Nintendo - Nintendo 64",
                SystemID.NDS.dbname to "Nintendo - Nintendo DS",
                SystemID.PSP.dbname to "Sony - PlayStation Portable",
                SystemID.SATURN.dbname to "Sega - Saturn",
                SystemID.SEGA_32X.dbname to "Sega - 32X",
                SystemID.SG1000.dbname to "Sega - SG-1000",
                SystemID.SUPERGRAFX.dbname to "NEC - PC Engine SuperGrafx",
            )

        private val memoryIndexCache = ConcurrentHashMap<String, List<String>>()
        private val gameFilesCache = ConcurrentHashMap<String, List<String>>()

        internal fun clearMemoryCache() {
            memoryIndexCache.clear()
            gameFilesCache.clear()
        }

        fun getSystemFolder(systemId: String): String? =
            SYSTEM_FOLDERS[systemId.lowercase(Locale.ROOT)]

        fun buildRawChtUrl(
            systemFolder: String,
            fileName: String,
        ): String {
            return HttpUrl.Builder()
                .scheme("https")
                .host("raw.githubusercontent.com")
                .addPathSegments("libretro/libretro-database/master/cht")
                .addPathSegment(systemFolder)
                .addPathSegment(fileName)
                .build()
                .toString()
        }

        internal fun cacheKey(url: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(url.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }

    override fun supportsSystem(systemId: String): Boolean =
        getSystemFolder(systemId) != null

    override suspend fun prepareIndex(
        systemId: String,
        game: Game?,
        identity: GameIdentity?,
        forceRefresh: Boolean,
    ): Boolean =
        withContext(Dispatchers.IO) {
            val files = loadSystemCheatFiles(systemId, game, forceRefresh)
            files.isNotEmpty()
        }

    suspend fun loadSystemCheatFiles(
        systemId: String,
        game: Game? = null,
        forceRefresh: Boolean = false,
    ): List<String> =
        withContext(Dispatchers.IO) {
            val folder = getSystemFolder(systemId) ?: return@withContext emptyList()
            val key = systemId.lowercase(Locale.ROOT)

            if (!forceRefresh) {
                memoryIndexCache[key]?.let { if (it.isNotEmpty()) return@withContext it }
            }

            val cacheFile = File(File(cacheDirProvider(), "online_cheats"), "$key.txt")
            val now = System.currentTimeMillis()
            if (!forceRefresh && cacheFile.exists() && now - cacheFile.lastModified() < CACHE_TTL_MS) {
                val cached =
                    runCatching {
                        cacheFile.readLines(Charsets.UTF_8).filter { it.endsWith(".cht", ignoreCase = true) }
                    }.getOrDefault(emptyList())
                if (cached.isNotEmpty()) {
                    memoryIndexCache[key] = cached
                    return@withContext cached
                }
            }

            val fetched =
                runCatching { fetchSystemTree(folder) }
                    .onFailure {
                        if (it is CancellationException) throw it
                        Timber.w(it, "Failed fetching online cheat tree for %s", folder)
                    }
                    .getOrNull()

            if (!fetched.isNullOrEmpty()) {
                memoryIndexCache[key] = fetched
                runCatching {
                    cacheFile.parentFile?.mkdirs()
                    cacheFile.writeText(fetched.joinToString("\n"), Charsets.UTF_8)
                }
                return@withContext fetched
            }

            if (cacheFile.exists()) {
                val stale =
                    runCatching {
                        cacheFile.readLines(Charsets.UTF_8).filter { it.endsWith(".cht", ignoreCase = true) }
                    }.getOrDefault(emptyList())
                if (stale.isNotEmpty()) {
                    memoryIndexCache[key] = stale
                    return@withContext stale
                }
            }

            if (game != null) {
                val gameKey = gameKey(key, game)
                val directCandidates = gameFilesCache[gameKey] ?: probeDirectRawCandidates(folder, game)
                if (directCandidates.isNotEmpty()) {
                    gameFilesCache[gameKey] = directCandidates
                    return@withContext directCandidates
                }
            }

            throw IOException("Unable to load online cheat index for ${systemId.uppercase(Locale.ROOT)}")
        }

    override fun search(
        systemId: String,
        query: String,
        game: Game?,
        identity: GameIdentity?,
    ): List<OnlineCheatEntry> {
        val key = systemId.lowercase(Locale.ROOT)
        val allFileNames = memoryIndexCache[key] ?: game?.let { gameFilesCache[gameKey(key, it)] }.orEmpty()
        return searchEntries(systemId, allFileNames, query, game)
    }

    private fun gameKey(
        systemKey: String,
        game: Game,
    ): String = "$systemKey:${game.fileName}:${game.customName ?: game.title}"

    fun searchEntries(
        systemId: String,
        allFileNames: List<String>,
        query: String,
        game: Game? = null,
    ): List<OnlineCheatEntry> {
        val folder = getSystemFolder(systemId) ?: return emptyList()
        val romBaseName = game?.fileName?.substringBeforeLast('.')?.trim().orEmpty()
        val trimmedQuery = query.trim()
        val normalizedQuery =
            ScreenScraperClient.normalizeComparable(trimmedQuery)
                .ifBlank { trimmedQuery.lowercase(Locale.ROOT) }
        val queryTokens = normalizedQuery.split(' ').filter { it.isNotBlank() }

        if (queryTokens.isEmpty()) {
            return allFileNames
                .take(MAX_SEARCH_RESULTS)
                .map { fileName ->
                    OnlineCheatEntry(
                        fileName = fileName,
                        displayTitle = fileName.removeSuffix(".cht"),
                        systemFolder = folder,
                        rawUrl = buildRawChtUrl(folder, fileName),
                        sourceLabel = SOURCE_LABEL,
                        format = CheatEntryFormat.LIBRETRO_CHT,
                    )
                }
        }

        val rawQueryLower = trimmedQuery.lowercase(Locale.ROOT)
        val scored = ArrayList<OnlineCheatEntry>()

        for (fileName in allFileNames) {
            val noExt = fileName.removeSuffix(".cht")
            val cleanedTitle = ScreenScraperClient.cleanSearchTitle(noExt)
            val normTitle = ScreenScraperClient.normalizeComparable(noExt)
            val fullLower = noExt.lowercase(Locale.ROOT)

            var score =
                when {
                    romBaseName.isNotEmpty() && noExt.equals(romBaseName, ignoreCase = true) -> 120
                    normTitle.isNotEmpty() && normTitle == normalizedQuery -> 100
                    normTitle.isNotEmpty() && normTitle.startsWith(normalizedQuery) -> 85
                    queryTokens.all { token -> normTitle.contains(token) } -> 72
                    fullLower.contains(rawQueryLower) -> 58
                    queryTokens.all { token -> fullLower.contains(token) } -> 50
                    else -> 0
                }

            if (score > 0) {
                if (fileName.contains("(USA", ignoreCase = true) || fileName.contains("(World", ignoreCase = true)) {
                    score += 5
                }
                if (cleanedTitle.length == normTitle.length && normTitle == normalizedQuery) {
                    score += 3
                }
                scored.add(
                    OnlineCheatEntry(
                        fileName = fileName,
                        displayTitle = noExt,
                        systemFolder = folder,
                        rawUrl = buildRawChtUrl(folder, fileName),
                        matchScore = score,
                        sourceLabel = SOURCE_LABEL,
                        format = CheatEntryFormat.LIBRETRO_CHT,
                    ),
                )
            }
        }

        return scored
            .sortedWith(
                compareByDescending<OnlineCheatEntry> { it.matchScore }
                    .thenBy { it.displayTitle.length }
                    .thenBy { it.displayTitle.lowercase(Locale.ROOT) },
            )
            .take(MAX_SEARCH_RESULTS)
    }

    override suspend fun loadContent(entry: OnlineCheatEntry): String =
        withContext(Dispatchers.IO) {
            val filesDir = File(File(cacheDirProvider(), "online_cheats"), "files")
            val cacheFile = File(filesDir, "${cacheKey(entry.rawUrl)}.cht")
            val now = System.currentTimeMillis()
            if (cacheFile.exists() && now - cacheFile.lastModified() < FILE_CACHE_TTL_MS) {
                val cached = runCatching { cacheFile.readText(Charsets.UTF_8) }.getOrNull()
                if (!cached.isNullOrEmpty()) return@withContext cached
            }

            val request =
                Request.Builder()
                    .url(entry.rawUrl)
                    .get()
                    .build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Timber.w("Cheat download failed HTTP %d for %s", response.code, entry.fileName)
                    throw IOException("HTTP ${response.code} while downloading cheat file")
                }
                val rawBody = response.body?.string() ?: throw IOException("Empty cheat response")
                val content = if (rawBody.startsWith("\uFEFF")) rawBody.substring(1) else rawBody
                runCatching {
                    filesDir.mkdirs()
                    cacheFile.writeText(content, Charsets.UTF_8)
                }
                content
            }
        }

    private fun fetchSystemTree(folder: String): List<String> {
        val url =
            HttpUrl.Builder()
                .scheme("https")
                .host("api.github.com")
                .addPathSegments("repos/libretro/libretro-database/git/trees")
                .addPathSegment("HEAD:cht/$folder")
                .build()

        val request =
            Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .get()
                .build()

        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("GitHub API HTTP ${response.code}")
            }
            val body = response.body?.string() ?: throw IOException("Empty GitHub tree response")
            val json = JSONObject(body)
            val tree = json.optJSONArray("tree") ?: return emptyList()
            val files = ArrayList<String>(tree.length())
            for (i in 0 until tree.length()) {
                val obj = tree.optJSONObject(i) ?: continue
                if (obj.optString("type") == "blob") {
                    val path = obj.optString("path").trim()
                    if (path.endsWith(".cht", ignoreCase = true)) {
                        files.add(path)
                    }
                }
            }
            return files.sortedBy { it.lowercase(Locale.ROOT) }
        }
    }

    private fun probeDirectRawCandidates(
        folder: String,
        game: Game,
    ): List<String> {
        val romBase = game.fileName.substringBeforeLast('.').trim()
        val cleanTitle = ScreenScraperClient.cleanSearchTitle(game.customName ?: game.title)
        val candidates = linkedSetOf<String>()
        if (romBase.isNotEmpty()) candidates.add("$romBase.cht")
        if (cleanTitle.isNotEmpty()) {
            candidates.add("$cleanTitle (USA).cht")
            candidates.add("$cleanTitle (USA, Europe).cht")
            candidates.add("$cleanTitle (World).cht")
            candidates.add("$cleanTitle (Europe).cht")
            candidates.add("$cleanTitle.cht")
        }

        val hits = mutableListOf<String>()
        for (fileName in candidates) {
            val rawUrl = buildRawChtUrl(folder, fileName)
            val exists =
                runCatching {
                    val req = Request.Builder().url(rawUrl).head().build()
                    okHttpClient.newCall(req).execute().use { it.isSuccessful }
                }.getOrDefault(false)
            if (exists) hits.add(fileName)
        }
        return hits
    }
}
