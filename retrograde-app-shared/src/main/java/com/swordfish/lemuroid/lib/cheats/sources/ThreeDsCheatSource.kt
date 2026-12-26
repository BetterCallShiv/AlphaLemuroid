package com.swordfish.lemuroid.lib.cheats.sources

import com.swordfish.lemuroid.lib.cheats.GameIdentity
import com.swordfish.lemuroid.lib.cheats.cht.CheatEntryFormat
import com.swordfish.lemuroid.lib.cheats.cht.GatewayCheatParser
import com.swordfish.lemuroid.lib.cheats.cht.OnlineCheatEntry
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Game
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

private object ThreeDsSearchHelpers {
    private val TITLE_ID_REGEX = Regex("""^[0-9A-Fa-f]{16}$""")
    private val NON_ALNUM_REGEX = Regex("[^a-z0-9\\s]+")
    private val MULTI_SPACE_REGEX = Regex("\\s+")
    private val DIACRITICS_REGEX = Regex("\\p{Mn}+")
    private val PAREN_TAG_REGEX = Regex("\\s*[\\(\\[][^\\)\\]]*[\\)\\]]")

    fun supportsThreeDs(systemId: String): Boolean =
        systemId.equals(SystemID.NINTENDO_3DS.dbname, ignoreCase = true)

    fun isValidTitleId(value: String?): Boolean =
        !value.isNullOrBlank() && TITLE_ID_REGEX.matches(value.trim())

    fun normalizeText(text: String): String {
        val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD).replace(DIACRITICS_REGEX, "")
        return decomposed
            .lowercase(Locale.ROOT)
            .replace(NON_ALNUM_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    fun stripTags(text: String): String = text.replace(PAREN_TAG_REGEX, " ").trim()

    fun encodeGithubPath(path: String): String {
        return path.split('/').joinToString("/") { segment ->
            URLEncoder.encode(segment, "UTF-8")
                .replace("+", "%20")
                .replace("%28", "(")
                .replace("%29", ")")
        }
    }

    fun scoreCandidate(
        titleId: String,
        folderTitle: String?,
        query: String,
        game: Game?,
        identity: GameIdentity?,
        exactIdBoost: Int = 190,
    ): Int {
        val upperId = titleId.uppercase(Locale.ROOT)
        val targetId = identity?.threeDsTitleId?.trim()?.uppercase(Locale.ROOT)
        val cleanQuery = query.trim().uppercase(Locale.ROOT)
        val normQuery = normalizeText(query)

        var score = 0
        if (targetId != null && upperId == targetId) {
            score = maxOf(score, exactIdBoost)
        }
        if (cleanQuery.length >= 6) {
            if (upperId == cleanQuery) {
                score = maxOf(score, exactIdBoost)
            } else if (upperId.endsWith(cleanQuery) || upperId.contains(cleanQuery)) {
                score = maxOf(score, 150)
            }
        }

        val normFolder = folderTitle?.let { normalizeText(stripTags(it)) }.orEmpty()
        val normFolderFull = folderTitle?.let { normalizeText(it) }.orEmpty()
        if (normFolder.isNotEmpty() && normQuery.isNotEmpty()) {
            val queryTokens = normQuery.split(" ").filter { it.length >= 2 }
            val titleTokens = normFolderFull.split(" ").filter { it.isNotEmpty() }.toSet()
            when {
                normFolder == normQuery -> score = maxOf(score, 175)
                normFolder.startsWith(normQuery) -> score = maxOf(score, 150)
                normFolder.contains(normQuery) -> score = maxOf(score, 130)
                queryTokens.isNotEmpty() && queryTokens.all { q -> titleTokens.any { it.startsWith(q) } } -> {
                    score = maxOf(score, 115)
                }
                queryTokens.size >= 2 -> {
                    val matched = queryTokens.count { q -> titleTokens.any { it.startsWith(q) } }
                    if (matched >= 2 && matched * 2 >= queryTokens.size) {
                        score = maxOf(score, 70 + matched * 12)
                    }
                }
            }
        }

        if (normQuery.isEmpty() && score == 0 && game != null && normFolder.isNotEmpty()) {
            val gameNorm = normalizeText(stripTags(game.title))
            if (gameNorm.isNotEmpty() && (normFolder == gameNorm || normFolder.contains(gameNorm))) {
                score = 120
            }
        }

        return score
    }
}

abstract class BaseThreeDsGitTreeSource(
    private val cacheDirProvider: () -> File,
    private val okHttpClient: OkHttpClient,
    private val treeApiUrl: String,
    private val rawBaseUrl: String,
    private val treeCacheFileName: String,
    private val exactIdScore: Int,
) : CheatSourceProvider {
    companion object {
        private const val TREE_CACHE_TTL_MS = 7L * 24 * 60 * 60 * 1000
        private const val MAX_RESULTS = 25
    }

    protected abstract fun getMemoryPaths(): List<String>

    protected abstract fun setMemoryPaths(paths: List<String>)

    override fun supportsSystem(systemId: String): Boolean =
        ThreeDsSearchHelpers.supportsThreeDs(systemId)

    override suspend fun prepareIndex(
        systemId: String,
        game: Game?,
        identity: GameIdentity?,
        forceRefresh: Boolean,
    ): Boolean =
        withContext(Dispatchers.IO) {
            if (!supportsSystem(systemId)) return@withContext false
            loadTree(forceRefresh).isNotEmpty()
        }

    override fun search(
        systemId: String,
        query: String,
        game: Game?,
        identity: GameIdentity?,
    ): List<OnlineCheatEntry> {
        if (!supportsSystem(systemId)) return emptyList()
        val paths = getMemoryPaths()
        if (paths.isEmpty()) return emptyList()

        val results = mutableListOf<OnlineCheatEntry>()
        for (path in paths) {
            val fileName = path.substringAfterLast('/')
            val titleId = fileName.substringBeforeLast('.').uppercase(Locale.ROOT)
            if (!ThreeDsSearchHelpers.isValidTitleId(titleId)) continue
            val folderTitle =
                path.removePrefix("Cheats/").substringBeforeLast('/', "").trim()
                    .takeIf { it.isNotEmpty() }
            val score =
                ThreeDsSearchHelpers.scoreCandidate(
                    titleId = titleId,
                    folderTitle = folderTitle,
                    query = query,
                    game = game,
                    identity = identity,
                    exactIdBoost = exactIdScore,
                )
            if (score <= 0) continue

            val displayTitle =
                if (folderTitle != null) {
                    "$folderTitle ($titleId)"
                } else {
                    titleId
                }

            results.add(
                OnlineCheatEntry(
                    fileName = fileName,
                    displayTitle = displayTitle,
                    systemFolder = systemId,
                    rawUrl = "$rawBaseUrl${ThreeDsSearchHelpers.encodeGithubPath(path)}",
                    matchScore = score,
                    sourceLabel = sourceLabel,
                    format = CheatEntryFormat.N3DS_GATEWAY_TXT,
                    isOfflineBundled = false,
                    resolvedGameCode = titleId,
                ),
            )
        }

        return results
            .sortedWith(compareByDescending<OnlineCheatEntry> { it.matchScore }.thenBy { it.displayTitle })
            .take(MAX_RESULTS)
    }

    override suspend fun loadContent(entry: OnlineCheatEntry): String =
        withContext(Dispatchers.IO) {
            val request = Request.Builder().url(entry.rawUrl).get().build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code} downloading ${entry.fileName}")
                }
                response.body?.string() ?: throw IOException("Empty response body for ${entry.fileName}")
            }
        }

    private fun loadTree(forceRefresh: Boolean): List<String> {
        if (!forceRefresh) {
            val existing = getMemoryPaths()
            if (existing.isNotEmpty()) return existing
        }

        val cacheDir = File(cacheDirProvider(), "cheats_cache").apply { mkdirs() }
        val cacheFile = File(cacheDir, treeCacheFileName)
        if (!forceRefresh && cacheFile.isFile && (System.currentTimeMillis() - cacheFile.lastModified()) < TREE_CACHE_TTL_MS) {
            val disk = runCatching { cacheFile.readLines().filter { it.isNotBlank() } }.getOrDefault(emptyList())
            if (disk.isNotEmpty()) {
                setMemoryPaths(disk)
                return disk
            }
        }

        return try {
            val request =
                Request.Builder()
                    .url(treeApiUrl)
                    .header("Accept", "application/vnd.github+json")
                    .get()
                    .build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("GitHub API returned HTTP ${response.code} for $sourceLabel")
                }
                val json = JSONObject(response.body?.string().orEmpty())
                val tree = json.optJSONArray("tree")
                val paths = mutableListOf<String>()
                if (tree != null) {
                    for (i in 0 until tree.length()) {
                        val item = tree.optJSONObject(i) ?: continue
                        if (item.optString("type") != "blob") continue
                        val path = item.optString("path")
                        if (path.startsWith("Cheats/", ignoreCase = true) && path.endsWith(".txt", ignoreCase = true)) {
                            paths.add(path)
                        }
                    }
                }
                if (paths.isNotEmpty()) {
                    setMemoryPaths(paths)
                    runCatching { cacheFile.writeText(paths.joinToString("\n"), Charsets.UTF_8) }
                }
                paths
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Failed to fetch %s git tree", sourceLabel)
            if (cacheFile.isFile) {
                val stale = runCatching { cacheFile.readLines().filter { it.isNotBlank() } }.getOrDefault(emptyList())
                if (stale.isNotEmpty()) {
                    setMemoryPaths(stale)
                    return stale
                }
            }
            emptyList()
        }
    }
}

class ThreeDs60FpsSource(
    cacheDirProvider: () -> File,
    okHttpClient: OkHttpClient,
    treeApiUrl: String = DEFAULT_TREE_API_URL,
    rawBaseUrl: String = DEFAULT_RAW_BASE_URL,
) : BaseThreeDsGitTreeSource(
    cacheDirProvider = cacheDirProvider,
    okHttpClient = okHttpClient,
    treeApiUrl = treeApiUrl,
    rawBaseUrl = rawBaseUrl,
    treeCacheFileName = "n3ds_60fps_tree_v1.txt",
    exactIdScore = 200,
) {
    companion object {
        const val SOURCE_LABEL = "3DS 60 FPS"
        private const val DEFAULT_TREE_API_URL =
            "https://api.github.com/repos/Reshiban/60FPS-AR-CHEATS-3DS/git/trees/master?recursive=1"
        private const val DEFAULT_RAW_BASE_URL =
            "https://raw.githubusercontent.com/Reshiban/60FPS-AR-CHEATS-3DS/master/"

        @Volatile
        private var cachedPaths: List<String> = emptyList()

        internal fun clearMemoryCache() {
            cachedPaths = emptyList()
        }
    }

    override val sourceLabel: String = SOURCE_LABEL

    override fun getMemoryPaths(): List<String> = cachedPaths

    override fun setMemoryPaths(paths: List<String>) {
        cachedPaths = paths
    }
}

class ThreeDsCtrpfSource(
    cacheDirProvider: () -> File,
    okHttpClient: OkHttpClient,
    treeApiUrl: String = DEFAULT_TREE_API_URL,
    rawBaseUrl: String = DEFAULT_RAW_BASE_URL,
) : BaseThreeDsGitTreeSource(
    cacheDirProvider = cacheDirProvider,
    okHttpClient = okHttpClient,
    treeApiUrl = treeApiUrl,
    rawBaseUrl = rawBaseUrl,
    treeCacheFileName = "n3ds_ctrpf_tree_v1.txt",
    exactIdScore = 190,
) {
    companion object {
        const val SOURCE_LABEL = "CTRPF Cheats"
        private const val DEFAULT_TREE_API_URL =
            "https://api.github.com/repos/JourneyOver/CTRPF-AR-CHEAT-CODES/git/trees/master?recursive=1"
        private const val DEFAULT_RAW_BASE_URL =
            "https://raw.githubusercontent.com/JourneyOver/CTRPF-AR-CHEAT-CODES/master/"

        @Volatile
        private var cachedPaths: List<String> = emptyList()

        internal fun clearMemoryCache() {
            cachedPaths = emptyList()
        }
    }

    override val sourceLabel: String = SOURCE_LABEL

    override fun getMemoryPaths(): List<String> = cachedPaths

    override fun setMemoryPaths(paths: List<String>) {
        cachedPaths = paths
    }
}

class ThreeDsSharkiveSource(
    private val cacheDirProvider: () -> File,
    private val okHttpClient: OkHttpClient,
    private val rawBaseUrl: String = DEFAULT_RAW_BASE_URL,
) : CheatSourceProvider {
    companion object {
        const val SOURCE_LABEL = "Sharkive"
        private const val DEFAULT_RAW_BASE_URL =
            "https://raw.githubusercontent.com/FlagBrew/Sharkive/master/3ds/"
        private const val CACHE_TTL_MS = 24L * 60 * 60 * 1000

        private val cachedBodies = ConcurrentHashMap<String, String>()
        private val missingIds = ConcurrentHashMap.newKeySet<String>()

        internal fun clearMemoryCache() {
            cachedBodies.clear()
            missingIds.clear()
        }
    }

    override val sourceLabel: String = SOURCE_LABEL

    override fun supportsSystem(systemId: String): Boolean =
        ThreeDsSearchHelpers.supportsThreeDs(systemId)

    override suspend fun prepareIndex(
        systemId: String,
        game: Game?,
        identity: GameIdentity?,
        forceRefresh: Boolean,
    ): Boolean =
        withContext(Dispatchers.IO) {
            if (!supportsSystem(systemId)) return@withContext false
            val titleId =
                identity?.threeDsTitleId?.trim()?.uppercase(Locale.ROOT)
                    ?.takeIf { ThreeDsSearchHelpers.isValidTitleId(it) }
                    ?: return@withContext false
            fetchOrLoadCached(titleId, forceRefresh) != null
        }

    override fun search(
        systemId: String,
        query: String,
        game: Game?,
        identity: GameIdentity?,
    ): List<OnlineCheatEntry> {
        if (!supportsSystem(systemId)) return emptyList()
        val results = mutableListOf<OnlineCheatEntry>()
        for ((titleId, _) in cachedBodies) {
            val isCurrentGame = titleId.equals(identity?.threeDsTitleId, ignoreCase = true)
            val displayGameTitle = if (isCurrentGame) game?.displayName() else null
            val score =
                ThreeDsSearchHelpers.scoreCandidate(
                    titleId = titleId,
                    folderTitle = displayGameTitle,
                    query = query,
                    game = game,
                    identity = identity,
                    exactIdBoost = 195,
                )
            if (score <= 0) continue

            val label =
                if (!displayGameTitle.isNullOrBlank()) {
                    "$displayGameTitle ($titleId)"
                } else {
                    titleId
                }

            results.add(
                OnlineCheatEntry(
                    fileName = "$titleId.txt",
                    displayTitle = label,
                    systemFolder = systemId,
                    rawUrl = "$rawBaseUrl$titleId.txt",
                    matchScore = score,
                    sourceLabel = SOURCE_LABEL,
                    format = CheatEntryFormat.N3DS_GATEWAY_TXT,
                    isOfflineBundled = false,
                    resolvedGameCode = titleId,
                ),
            )
        }
        return results.sortedByDescending { it.matchScore }
    }

    override suspend fun loadContent(entry: OnlineCheatEntry): String =
        withContext(Dispatchers.IO) {
            val titleId =
                entry.resolvedGameCode?.uppercase(Locale.ROOT)
                    ?: entry.fileName.substringBeforeLast('.').uppercase(Locale.ROOT)
            cachedBodies[titleId]?.let { return@withContext it }
            fetchOrLoadCached(titleId, forceRefresh = false)
                ?: throw IOException("Failed to fetch Sharkive cheats for $titleId")
        }

    private fun fetchOrLoadCached(
        titleId: String,
        forceRefresh: Boolean,
    ): String? {
        if (!forceRefresh) {
            cachedBodies[titleId]?.let { return it }
            if (missingIds.contains(titleId)) return null
        } else {
            missingIds.remove(titleId)
        }

        val cacheDir = File(cacheDirProvider(), "cheats_cache").apply { mkdirs() }
        val cacheFile = File(cacheDir, "n3ds_sharkive_$titleId.txt")
        if (!forceRefresh && cacheFile.isFile && (System.currentTimeMillis() - cacheFile.lastModified()) < CACHE_TTL_MS) {
            val text = runCatching { cacheFile.readText(Charsets.UTF_8) }.getOrNull()
            if (!text.isNullOrBlank() && GatewayCheatParser.parse(text).entries.isNotEmpty()) {
                cachedBodies[titleId] = text
                return text
            }
        }

        val request = Request.Builder().url("$rawBaseUrl$titleId.txt").get().build()
        return try {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    if (response.code == 404) missingIds.add(titleId)
                    return@use null
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank() || GatewayCheatParser.parse(body).entries.isEmpty()) {
                    missingIds.add(titleId)
                    return@use null
                }
                cachedBodies[titleId] = body
                runCatching { cacheFile.writeText(body, Charsets.UTF_8) }
                body
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Failed to fetch Sharkive cheats for %s", titleId)
            null
        }
    }
}
