package com.swordfish.lemuroid.lib.cheats.sources

import android.content.Context
import com.swordfish.lemuroid.lib.cheats.GameIdentity
import com.swordfish.lemuroid.lib.cheats.cht.CheatEntryFormat
import com.swordfish.lemuroid.lib.cheats.cht.DolphinIniParser
import com.swordfish.lemuroid.lib.cheats.cht.OnlineCheatEntry
import com.swordfish.lemuroid.lib.cheats.cht.WiiRdTxtParser
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream

internal class DolphinTitleCatalog(
    private val context: Context?,
    private val cacheDirProvider: () -> File,
    private val extractedDirProvider: () -> File? = {
        context?.let {
            File(DirectoriesManager(it).getSystemDirectory(), "dolphin-emu/Sys/GameSettings")
                .takeIf { dir -> dir.isDirectory }
        }
    },
    private val assetStreamProvider: () -> InputStream? = {
        context?.assets?.open(ASSET_ZIP_NAME)
    },
) {
    companion object {
        private const val ASSET_ZIP_NAME = "dolphin-sys.zip"
        private const val INDEX_FILE_NAME = "dolphin_titles_v1.idx"
        private const val INDEX_HEADER = "#v1"
        private val HEADER_COMMENT_REGEX = Regex("""^#\s*([A-Z0-9,\s]+?)\s*-\s*(.+)$""")
        private val GAME_ID_TOKEN_REGEX = Regex("""^[A-Z0-9]{3,6}$""")

        @Volatile
        private var titleByGameId: Map<String, String> = emptyMap()

        @Volatile
        private var loaded: Boolean = false

        internal fun clearMemoryCache() {
            loaded = false
            titleByGameId = emptyMap()
        }

        internal fun lookupTitle(gameId: String): String? {
            val upper = gameId.trim().uppercase(Locale.ROOT)
            if (upper.isEmpty()) return null
            titleByGameId[upper]?.let { return it }
            if (upper.length >= 4) {
                titleByGameId[upper.substring(0, 4)]?.let { return it }
            }
            if (upper.length >= 3) {
                titleByGameId[upper.substring(0, 3)]?.let { return it }
            }
            return null
        }

        internal fun parseHeaderLine(
            fileBaseName: String,
            firstLine: String,
        ): List<Pair<String, String>> {
            val trimmed = firstLine.trim()
            val match = HEADER_COMMENT_REGEX.matchEntire(trimmed) ?: return emptyList()
            val title = match.groupValues[2].trim().takeIf { it.isNotEmpty() } ?: return emptyList()
            val ids =
                match.groupValues[1]
                    .split(',')
                    .map { it.trim().uppercase(Locale.ROOT) }
                    .filter { GAME_ID_TOKEN_REGEX.matches(it) }
                    .toMutableSet()
            val baseUpper = fileBaseName.trim().uppercase(Locale.ROOT)
            if (GAME_ID_TOKEN_REGEX.matches(baseUpper)) {
                ids.add(baseUpper)
            }
            return ids.map { it to title }
        }
    }

    suspend fun ensureLoaded() =
        withContext(Dispatchers.IO) {
            if (loaded && titleByGameId.isNotEmpty()) return@withContext
            val cacheDir = File(cacheDirProvider(), "cheats_cache").apply { mkdirs() }
            val idxFile = File(cacheDir, INDEX_FILE_NAME)

            if (idxFile.isFile && idxFile.length() > 0L) {
                val parsed = readIndexFile(idxFile)
                if (parsed.isNotEmpty()) {
                    titleByGameId = parsed
                    loaded = true
                    return@withContext
                }
            }

            val built = LinkedHashMap<String, String>()
            val extractedDir = runCatching { extractedDirProvider() }.getOrNull()
            if (extractedDir != null && extractedDir.isDirectory) {
                extractedDir.listFiles()?.forEach { file ->
                    if (file.isFile && file.name.endsWith(".ini", ignoreCase = true)) {
                        val firstLine =
                            runCatching { file.bufferedReader(Charsets.UTF_8).use { it.readLine() } }
                                .getOrNull()
                        if (!firstLine.isNullOrBlank()) {
                            parseHeaderLine(file.nameWithoutExtension, firstLine).forEach { (id, title) ->
                                built.putIfAbsent(id, title)
                            }
                        }
                    }
                }
            } else {
                val stream = runCatching { assetStreamProvider() }.getOrNull()
                if (stream != null) {
                    runCatching {
                        ZipInputStream(stream.buffered()).use { zis ->
                            while (true) {
                                val entry = zis.nextEntry ?: break
                                val name = entry.name
                                if (!entry.isDirectory &&
                                    name.contains("GameSettings/", ignoreCase = true) &&
                                    name.endsWith(".ini", ignoreCase = true)
                                ) {
                                    val baseName = name.substringAfterLast('/').substringBeforeLast('.')
                                    val firstLine = readFirstLineWithoutClosing(zis)
                                    if (!firstLine.isNullOrBlank()) {
                                        parseHeaderLine(baseName, firstLine).forEach { (id, title) ->
                                            built.putIfAbsent(id, title)
                                        }
                                    }
                                }
                                zis.closeEntry()
                            }
                        }
                    }.onFailure {
                        Timber.w(it, "Failed to read Dolphin title catalog from asset zip")
                    }
                }
            }

            if (built.isNotEmpty()) {
                titleByGameId = built
                loaded = true
                runCatching { writeIndexFile(idxFile, built) }
            }
        }

    private fun readFirstLineWithoutClosing(stream: InputStream): String? {
        val sb = StringBuilder(128)
        while (sb.length < 256) {
            val ch = stream.read()
            if (ch == -1 || ch == '\n'.code) break
            if (ch != '\r'.code) sb.append(ch.toChar())
        }
        return sb.toString().takeIf { it.isNotBlank() }
    }

    private fun readIndexFile(file: File): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        runCatching {
            file.bufferedReader(Charsets.UTF_8).useLines { lines ->
                val iter = lines.iterator()
                if (!iter.hasNext() || iter.next() != INDEX_HEADER) return@useLines
                while (iter.hasNext()) {
                    val line = iter.next()
                    val tab = line.indexOf('\t')
                    if (tab > 0 && tab + 1 < line.length) {
                        map[line.substring(0, tab)] = line.substring(tab + 1)
                    }
                }
            }
        }
        return map
    }

    private fun writeIndexFile(
        file: File,
        map: Map<String, String>,
    ) {
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.write(INDEX_HEADER)
            writer.newLine()
            for ((id, title) in map) {
                writer.write(id)
                writer.write('\t'.code)
                writer.write(title.replace('\t', ' ').replace('\n', ' '))
                writer.newLine()
            }
        }
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }
}

private object DolphinSearchHelpers {
    private val NON_ALNUM_REGEX = Regex("[^a-z0-9\\s]+")
    private val MULTI_SPACE_REGEX = Regex("\\s+")
    private val DIACRITICS_REGEX = Regex("\\p{Mn}+")
    private val PAREN_TAG_REGEX = Regex("\\s*[\\(\\[][^\\)\\]]*[\\)\\]]")

    fun supportsDolphinSystem(systemId: String): Boolean {
        return systemId.equals(SystemID.GAMECUBE.dbname, ignoreCase = true) ||
            systemId.equals(SystemID.WII.dbname, ignoreCase = true)
    }

    fun normalizeText(text: String): String {
        val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD).replace(DIACRITICS_REGEX, "")
        return decomposed
            .lowercase(Locale.ROOT)
            .replace(NON_ALNUM_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    fun stripTags(text: String): String = text.replace(PAREN_TAG_REGEX, " ").trim()

    fun isGameCubeId(id: String): Boolean {
        val first = id.firstOrNull()?.uppercaseChar() ?: return false
        return first in setOf('G', 'D', 'P', 'U')
    }

    fun isWiiId(id: String): Boolean {
        val first = id.firstOrNull()?.uppercaseChar() ?: return false
        return first in setOf('R', 'S', 'W', 'C', 'E', 'F', 'H', 'J', 'L', 'M', 'N', 'P', 'Q', 'X')
    }

    fun systemMatchesId(
        systemId: String,
        gameId: String,
    ): Boolean {
        val upper = gameId.uppercase(Locale.ROOT)
        if (upper.isEmpty()) return true
        return when (systemId.lowercase(Locale.ROOT)) {
            SystemID.GAMECUBE.dbname -> isGameCubeId(upper)
            SystemID.WII.dbname -> isWiiId(upper)
            else -> true
        }
    }

    fun scoreCandidate(
        candidateId: String,
        candidateTitle: String?,
        query: String,
        game: Game?,
        identity: GameIdentity?,
    ): Int {
        val upperId = candidateId.uppercase(Locale.ROOT)
        val normQuery = normalizeText(query)
        val cleanQuery = query.trim().uppercase(Locale.ROOT)
        val targetId6 = identity?.nintendoGameId6?.trim()?.uppercase(Locale.ROOT)
        val targetId4 = targetId6?.take(4)
        val targetId3 = targetId6?.take(3)

        var score = 0
        if (targetId6 != null) {
            when {
                upperId == targetId6 -> score = maxOf(score, 195)
                targetId4 != null && upperId == targetId4 -> score = maxOf(score, 185)
                targetId3 != null && upperId == targetId3 -> score = maxOf(score, 175)
                upperId.length >= 4 && targetId4 != null && upperId.startsWith(targetId4) -> score = maxOf(score, 165)
                upperId.length >= 3 && targetId3 != null && upperId.startsWith(targetId3) -> score = maxOf(score, 145)
            }
        }

        if (cleanQuery.isNotEmpty()) {
            when {
                upperId == cleanQuery -> score = maxOf(score, 190)
                cleanQuery.length >= 3 && upperId.startsWith(cleanQuery) -> score = maxOf(score, 160)
                cleanQuery.length >= 3 && upperId.contains(cleanQuery) -> score = maxOf(score, 130)
            }
        }

        val normCandidateTitle = candidateTitle?.let { normalizeText(stripTags(it)) }.orEmpty()
        if (normCandidateTitle.isNotEmpty() && normQuery.isNotEmpty()) {
            val queryTokens = normQuery.split(" ").filter { it.length >= 2 }
            val titleTokens = normCandidateTitle.split(" ").filter { it.isNotEmpty() }.toSet()
            when {
                normCandidateTitle == normQuery -> score = maxOf(score, 175)
                normCandidateTitle.startsWith(normQuery) -> score = maxOf(score, 150)
                normCandidateTitle.contains(normQuery) -> score = maxOf(score, 130)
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

        if (normQuery.isEmpty() && score == 0 && game != null && normCandidateTitle.isNotEmpty()) {
            val gameNorm = normalizeText(stripTags(game.title))
            if (gameNorm.isNotEmpty() && (normCandidateTitle == gameNorm || normCandidateTitle.contains(gameNorm))) {
                score = 120
            }
        }

        return score
    }

    fun formatTitle(
        gameId: String,
        catalogTitle: String?,
    ): String {
        val upper = gameId.uppercase(Locale.ROOT)
        return if (!catalogTitle.isNullOrBlank()) "$catalogTitle ($upper)" else upper
    }
}

class DolphinGeckoDbSource(
    private val context: Context?,
    private val cacheDirProvider: () -> File,
    private val okHttpClient: OkHttpClient,
    private val baseUrl: String = DEFAULT_BASE_URL,
) : CheatSourceProvider {
    private val titleCatalog = DolphinTitleCatalog(context, cacheDirProvider)

    companion object {
        const val SOURCE_LABEL = "Dolphin Gecko DB"
        private const val DEFAULT_BASE_URL = "https://codes.rc24.xyz/txt.php?txt="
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
        DolphinSearchHelpers.supportsDolphinSystem(systemId)

    override suspend fun prepareIndex(
        systemId: String,
        game: Game?,
        identity: GameIdentity?,
        forceRefresh: Boolean,
    ): Boolean =
        withContext(Dispatchers.IO) {
            if (!supportsSystem(systemId)) return@withContext false
            titleCatalog.ensureLoaded()
            val id6 = identity?.nintendoGameId6?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.length == 6 }
                ?: return@withContext false

            val candidates = listOfNotNull(id6, id6.take(4).takeIf { it != id6 })
            var foundAny = false
            for (id in candidates) {
                val body = fetchOrLoadCached(id, forceRefresh)
                if (body != null && WiiRdTxtParser.parse(body).entries.isNotEmpty()) {
                    foundAny = true
                    break
                }
            }
            foundAny
        }

    override fun search(
        systemId: String,
        query: String,
        game: Game?,
        identity: GameIdentity?,
    ): List<OnlineCheatEntry> {
        if (!supportsSystem(systemId)) return emptyList()
        val results = mutableListOf<OnlineCheatEntry>()
        for ((id, body) in cachedBodies) {
            if (!DolphinSearchHelpers.systemMatchesId(systemId, id) &&
                !id.equals(identity?.nintendoGameId6, ignoreCase = true)
            ) {
                continue
            }
            val titleFromBody = extractTitleFromWiiRdBody(body) ?: DolphinTitleCatalog.lookupTitle(id)
            val score = DolphinSearchHelpers.scoreCandidate(id, titleFromBody, query, game, identity)
            if (score <= 0) continue
            results.add(
                OnlineCheatEntry(
                    fileName = "$id.txt",
                    displayTitle = DolphinSearchHelpers.formatTitle(id, titleFromBody),
                    systemFolder = systemId,
                    rawUrl = "$baseUrl$id",
                    matchScore = score + 5,
                    sourceLabel = SOURCE_LABEL,
                    format = CheatEntryFormat.DOLPHIN_WIIRD_TXT,
                    isOfflineBundled = false,
                    resolvedGameCode = id,
                ),
            )
        }
        return results.sortedByDescending { it.matchScore }
    }

    override suspend fun loadContent(entry: OnlineCheatEntry): String =
        withContext(Dispatchers.IO) {
            val id = entry.resolvedGameCode?.uppercase(Locale.ROOT)
                ?: entry.fileName.substringBeforeLast('.').uppercase(Locale.ROOT)
            cachedBodies[id]?.let { return@withContext it }
            fetchOrLoadCached(id, forceRefresh = false)
                ?: throw IOException("Failed to fetch Dolphin Gecko DB codes for $id")
        }

    private fun fetchOrLoadCached(
        gameId: String,
        forceRefresh: Boolean,
    ): String? {
        if (!forceRefresh) {
            cachedBodies[gameId]?.let { return it }
            if (missingIds.contains(gameId)) return null
        } else {
            missingIds.remove(gameId)
        }

        val cacheDir = File(cacheDirProvider(), "cheats_cache").apply { mkdirs() }
        val cacheFile = File(cacheDir, "dolphin_rc24_$gameId.txt")
        if (!forceRefresh && cacheFile.isFile && (System.currentTimeMillis() - cacheFile.lastModified()) < CACHE_TTL_MS) {
            val text = runCatching { cacheFile.readText(Charsets.UTF_8) }.getOrNull()
            if (!text.isNullOrBlank()) {
                cachedBodies[gameId] = text
                return text
            }
        }

        val request = Request.Builder().url("$baseUrl$gameId").get().build()
        return try {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    if (response.code == 404) missingIds.add(gameId)
                    return@use null
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank() || WiiRdTxtParser.parse(body).entries.isEmpty()) {
                    missingIds.add(gameId)
                    return@use null
                }
                cachedBodies[gameId] = body
                runCatching { cacheFile.writeText(body, Charsets.UTF_8) }
                body
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Failed to fetch Dolphin Gecko DB for %s", gameId)
            null
        }
    }

    private fun extractTitleFromWiiRdBody(body: String): String? {
        val nonEmpty = body.lines().map { it.trim() }.filter { it.isNotEmpty() }
        return nonEmpty.getOrNull(1)?.takeIf { it.length in 2..120 && !it.startsWith("0") }
    }
}

class DolphinOfficialSource(
    private val context: Context?,
    private val cacheDirProvider: () -> File,
    private val okHttpClient: OkHttpClient,
    private val rawBaseUrl: String = DEFAULT_RAW_BASE_URL,
) : CheatSourceProvider {
    private val titleCatalog = DolphinTitleCatalog(context, cacheDirProvider)

    companion object {
        const val SOURCE_LABEL = "Dolphin Official"
        private const val DEFAULT_RAW_BASE_URL =
            "https://raw.githubusercontent.com/dolphin-emu/dolphin/master/Data/Sys/GameSettings/"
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
        DolphinSearchHelpers.supportsDolphinSystem(systemId)

    override suspend fun prepareIndex(
        systemId: String,
        game: Game?,
        identity: GameIdentity?,
        forceRefresh: Boolean,
    ): Boolean =
        withContext(Dispatchers.IO) {
            if (!supportsSystem(systemId)) return@withContext false
            titleCatalog.ensureLoaded()
            val id6 = identity?.nintendoGameId6?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.length == 6 }
                ?: return@withContext false

            val candidates = linkedSetOf(id6, id6.take(4), id6.take(3))
            var foundAny = false
            for (id in candidates) {
                val body = fetchOrLoadCached(id, forceRefresh)
                if (body != null) {
                    foundAny = true
                }
            }
            foundAny
        }

    override fun search(
        systemId: String,
        query: String,
        game: Game?,
        identity: GameIdentity?,
    ): List<OnlineCheatEntry> {
        if (!supportsSystem(systemId)) return emptyList()
        val results = mutableListOf<OnlineCheatEntry>()
        for ((id, body) in cachedBodies) {
            val headerTitle =
                body.lineSequence().firstOrNull()?.let { firstLine ->
                    DolphinTitleCatalog.parseHeaderLine(id, firstLine).firstOrNull()?.second
                } ?: DolphinTitleCatalog.lookupTitle(id)
            val score = DolphinSearchHelpers.scoreCandidate(id, headerTitle, query, game, identity)
            if (score <= 0) continue
            results.add(
                OnlineCheatEntry(
                    fileName = "$id.ini",
                    displayTitle = DolphinSearchHelpers.formatTitle(id, headerTitle),
                    systemFolder = systemId,
                    rawUrl = "$rawBaseUrl$id.ini",
                    matchScore = score,
                    sourceLabel = SOURCE_LABEL,
                    format = CheatEntryFormat.DOLPHIN_INI,
                    isOfflineBundled = false,
                    resolvedGameCode = identity?.nintendoGameId6 ?: id,
                ),
            )
        }
        return results.sortedByDescending { it.matchScore }
    }

    override suspend fun loadContent(entry: OnlineCheatEntry): String =
        withContext(Dispatchers.IO) {
            val id = entry.fileName.substringBeforeLast('.').uppercase(Locale.ROOT)
            cachedBodies[id]?.let { return@withContext it }
            fetchOrLoadCached(id, forceRefresh = false)
                ?: throw IOException("Failed to fetch Dolphin Official GameSettings for $id")
        }

    private fun fetchOrLoadCached(
        gameId: String,
        forceRefresh: Boolean,
    ): String? {
        if (!forceRefresh) {
            cachedBodies[gameId]?.let { return it }
            if (missingIds.contains(gameId)) return null
        } else {
            missingIds.remove(gameId)
        }

        val cacheDir = File(cacheDirProvider(), "cheats_cache").apply { mkdirs() }
        val cacheFile = File(cacheDir, "dolphin_official_$gameId.ini")
        if (!forceRefresh && cacheFile.isFile && (System.currentTimeMillis() - cacheFile.lastModified()) < CACHE_TTL_MS) {
            val text = runCatching { cacheFile.readText(Charsets.UTF_8) }.getOrNull()
            if (!text.isNullOrBlank() && DolphinIniParser.parse(text).entries.isNotEmpty()) {
                cachedBodies[gameId] = text
                return text
            }
        }

        val request = Request.Builder().url("$rawBaseUrl$gameId.ini").get().build()
        return try {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    if (response.code == 404) missingIds.add(gameId)
                    return@use null
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank() || DolphinIniParser.parse(body).entries.isEmpty()) {
                    missingIds.add(gameId)
                    return@use null
                }
                cachedBodies[gameId] = body
                runCatching { cacheFile.writeText(body, Charsets.UTF_8) }
                body
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Failed to fetch Dolphin Official INI for %s", gameId)
            null
        }
    }
}

class GeckoArchiveSource(
    private val context: Context?,
    private val cacheDirProvider: () -> File,
    private val okHttpClient: OkHttpClient,
    private val treeApiUrl: String = DEFAULT_TREE_API_URL,
    private val rawBaseUrl: String = DEFAULT_RAW_BASE_URL,
) : CheatSourceProvider {
    private val titleCatalog = DolphinTitleCatalog(context, cacheDirProvider)

    companion object {
        const val SOURCE_LABEL = "GeckoArchive"
        private const val DEFAULT_TREE_API_URL =
            "https://api.github.com/repos/SpaceXCheeseWheel/GeckoArchive/git/trees/main?recursive=1"
        private const val DEFAULT_RAW_BASE_URL =
            "https://raw.githubusercontent.com/SpaceXCheeseWheel/GeckoArchive/main/"
        private const val TREE_CACHE_FILE = "dolphin_gecko_archive_tree_v1.txt"
        private const val TREE_CACHE_TTL_MS = 7L * 24 * 60 * 60 * 1000
        private const val MAX_RESULTS = 25

        @Volatile
        private var cachedPaths: List<String> = emptyList()

        private val directFallbackIds = ConcurrentHashMap.newKeySet<String>()

        internal fun clearMemoryCache() {
            cachedPaths = emptyList()
            directFallbackIds.clear()
        }
    }

    override val sourceLabel: String = SOURCE_LABEL

    override fun supportsSystem(systemId: String): Boolean =
        DolphinSearchHelpers.supportsDolphinSystem(systemId)

    override suspend fun prepareIndex(
        systemId: String,
        game: Game?,
        identity: GameIdentity?,
        forceRefresh: Boolean,
    ): Boolean =
        withContext(Dispatchers.IO) {
            if (!supportsSystem(systemId)) return@withContext false
            titleCatalog.ensureLoaded()
            val treeLoaded = loadTree(forceRefresh).isNotEmpty()
            if (treeLoaded) return@withContext true

            val id6 = identity?.nintendoGameId6?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.length == 6 }
                ?: return@withContext false
            for (id in listOf(id6, id6.take(4))) {
                val url = "${rawBaseUrl}codes/$id.txt"
                val ok =
                    runCatching {
                        okHttpClient.newCall(Request.Builder().url(url).head().build()).execute().use { it.isSuccessful }
                    }.getOrDefault(false)
                if (ok) {
                    directFallbackIds.add(id)
                    return@withContext true
                }
            }
            false
        }

    override fun search(
        systemId: String,
        query: String,
        game: Game?,
        identity: GameIdentity?,
    ): List<OnlineCheatEntry> {
        if (!supportsSystem(systemId)) return emptyList()
        val paths =
            if (cachedPaths.isNotEmpty()) {
                cachedPaths
            } else {
                directFallbackIds.map { "codes/$it.txt" }
            }
        if (paths.isEmpty()) return emptyList()

        val scored = mutableListOf<OnlineCheatEntry>()
        for (path in paths) {
            val fileName = path.substringAfterLast('/')
            val id = fileName.substringBeforeLast('.').uppercase(Locale.ROOT)
            if (id.length !in 4..6) continue
            if (!DolphinSearchHelpers.systemMatchesId(systemId, id) &&
                !id.equals(identity?.nintendoGameId6, ignoreCase = true)
            ) {
                continue
            }
            val catalogTitle = DolphinTitleCatalog.lookupTitle(id)
            val score = DolphinSearchHelpers.scoreCandidate(id, catalogTitle, query, game, identity)
            if (score <= 0) continue
            scored.add(
                OnlineCheatEntry(
                    fileName = fileName,
                    displayTitle = DolphinSearchHelpers.formatTitle(id, catalogTitle),
                    systemFolder = systemId,
                    rawUrl = "$rawBaseUrl$path",
                    matchScore = score,
                    sourceLabel = SOURCE_LABEL,
                    format = CheatEntryFormat.DOLPHIN_WIIRD_TXT,
                    isOfflineBundled = false,
                    resolvedGameCode = id,
                ),
            )
        }
        return scored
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
        if (!forceRefresh && cachedPaths.isNotEmpty()) return cachedPaths

        val cacheDir = File(cacheDirProvider(), "cheats_cache").apply { mkdirs() }
        val cacheFile = File(cacheDir, TREE_CACHE_FILE)
        if (!forceRefresh && cacheFile.isFile && (System.currentTimeMillis() - cacheFile.lastModified()) < TREE_CACHE_TTL_MS) {
            val disk = runCatching { cacheFile.readLines().filter { it.isNotBlank() } }.getOrDefault(emptyList())
            if (disk.isNotEmpty()) {
                cachedPaths = disk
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
                    throw IOException("GitHub API returned HTTP ${response.code} for GeckoArchive tree")
                }
                val json = JSONObject(response.body?.string().orEmpty())
                val tree = json.optJSONArray("tree")
                val paths = mutableListOf<String>()
                if (tree != null) {
                    for (i in 0 until tree.length()) {
                        val item = tree.optJSONObject(i) ?: continue
                        if (item.optString("type") != "blob") continue
                        val path = item.optString("path")
                        if (path.startsWith("codes/", ignoreCase = true) && path.endsWith(".txt", ignoreCase = true)) {
                            paths.add(path)
                        }
                    }
                }
                if (paths.isNotEmpty()) {
                    cachedPaths = paths
                    runCatching { cacheFile.writeText(paths.joinToString("\n"), Charsets.UTF_8) }
                }
                paths
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Failed to fetch GeckoArchive git tree")
            if (cacheFile.isFile) {
                val stale = runCatching { cacheFile.readLines().filter { it.isNotBlank() } }.getOrDefault(emptyList())
                if (stale.isNotEmpty()) {
                    cachedPaths = stale
                    return stale
                }
            }
            emptyList()
        }
    }
}
