package com.swordfish.lemuroid.lib.cheats.sources

import android.content.Context
import com.swordfish.lemuroid.lib.cheats.GameIdentity
import com.swordfish.lemuroid.lib.cheats.cht.CheatEntryFormat
import com.swordfish.lemuroid.lib.cheats.cht.OnlineCheatEntry
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.scraper.ScreenScraperClient
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import timber.log.Timber
import java.io.BufferedReader
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

internal data class Ps2TitleMeta(
    val entryName: String,
    val serial: String?,
    val crc: String?,
    val gameTitle: String?,
    val sectionTags: String?,
)

internal class Ps2TitleCatalog(
    private val context: Context?,
    private val cacheDirProvider: () -> File,
    private val zipFileProvider: () -> File? = {
        context?.let {
            File(DirectoriesManager(it).getSystemDirectory(), "pcsx2/resources/patches.zip")
                .takeIf { file -> file.isFile }
        }
    },
    private val assetStreamProvider: () -> InputStream? = {
        context?.assets?.open(ASSET_ZIP_NAME)
    },
) {
    companion object {
        private const val ASSET_ZIP_NAME = "armsx2-patches.zip"
        private const val INDEX_FILE_NAME = "ps2_titles_v1.idx"
        private const val INDEX_HEADER = "#v1"
        private val SERIAL_CRC_REGEX =
            Regex("""^([A-Z]{4}-\d{5})_([0-9A-Fa-f]{8})\.pnach$""", RegexOption.IGNORE_CASE)
        private val CRC_ONLY_REGEX =
            Regex("""^([0-9A-Fa-f]{8})\.pnach$""", RegexOption.IGNORE_CASE)
        private val NOTABLE_SECTION_REGEX =
            Regex("""(fps|widescreen|no-interlac|blur|dof|480p|60hz|50hz)""", RegexOption.IGNORE_CASE)

        @Volatile
        private var memoryByCrc: Map<String, Ps2TitleMeta> = emptyMap()

        @Volatile
        private var memoryBySerial: Map<String, List<Ps2TitleMeta>> = emptyMap()

        @Volatile
        private var loaded: Boolean = false

        internal fun clearMemoryCache() {
            loaded = false
            memoryByCrc = emptyMap()
            memoryBySerial = emptyMap()
        }

        private fun setMemoryIndex(entries: List<Ps2TitleMeta>) {
            val byCrc = HashMap<String, Ps2TitleMeta>(entries.size)
            val bySerial = HashMap<String, MutableList<Ps2TitleMeta>>(entries.size)
            for (meta in entries) {
                meta.crc?.let { byCrc.putIfAbsent(it.uppercase(Locale.ROOT), meta) }
                meta.serial?.let { serial ->
                    bySerial.getOrPut(serial.uppercase(Locale.ROOT)) { mutableListOf() }.add(meta)
                }
            }
            memoryByCrc = byCrc
            memoryBySerial = bySerial
            loaded = entries.isNotEmpty()
        }

        internal fun parseEntryName(entryName: String): Pair<String?, String?> {
            val simple = entryName.substringAfterLast('/')
            SERIAL_CRC_REGEX.matchEntire(simple)?.let {
                return it.groupValues[1].uppercase(Locale.ROOT) to it.groupValues[2].uppercase(Locale.ROOT)
            }
            CRC_ONLY_REGEX.matchEntire(simple)?.let {
                return null to it.groupValues[1].uppercase(Locale.ROOT)
            }
            return null to null
        }

        internal fun lookupMeta(
            serial: String?,
            crc: String?,
        ): Ps2TitleMeta? {
            val normSerial = serial?.uppercase(Locale.ROOT)
            val normCrc = crc?.uppercase(Locale.ROOT)
            if (normSerial != null && normCrc != null) {
                memoryBySerial[normSerial]?.firstOrNull { it.crc.equals(normCrc, ignoreCase = true) }?.let { return it }
            }
            if (normCrc != null) {
                memoryByCrc[normCrc]?.let { return it }
            }
            if (normSerial != null) {
                memoryBySerial[normSerial]?.firstOrNull()?.let { return it }
            }
            return null
        }

        internal fun knownCrcsForSerial(serial: String?): List<String> {
            val normSerial = serial?.uppercase(Locale.ROOT) ?: return emptyList()
            return memoryBySerial[normSerial]?.mapNotNull { it.crc }?.distinct().orEmpty()
        }

        internal fun formatDisplayTitle(
            meta: Ps2TitleMeta?,
            baseName: String,
            includeTags: Boolean = false,
        ): String {
            val cleanTitle =
                meta?.gameTitle
                    ?.replace(meta.serial.orEmpty(), "", ignoreCase = true)
                    ?.replace(meta.crc.orEmpty(), "", ignoreCase = true)
                    ?.replace("*", " ")
                    ?.replace(Regex("\\s+"), " ")
                    ?.trim(' ', '-', '_', '(', ')')
                    ?.takeIf { it.isNotEmpty() }
            val base =
                if (cleanTitle != null) {
                    "$cleanTitle ($baseName)"
                } else {
                    baseName
                }
            return if (includeTags && !meta?.sectionTags.isNullOrBlank()) {
                "$base • ${meta!!.sectionTags}"
            } else {
                base
            }
        }

        internal fun extractMetadataFromStream(
            entryName: String,
            stream: InputStream,
        ): Ps2TitleMeta {
            val (serial, crc) = parseEntryName(entryName)
            var gameTitle: String? = null
            val tags = LinkedHashSet<String>()
            val reader = BufferedReader(InputStreamReader(stream, Charsets.UTF_8))
            var linesRead = 0
            while (linesRead < 160) {
                val raw = reader.readLine() ?: break
                linesRead++
                val line = raw.trim()
                if (line.isEmpty()) continue
                if (gameTitle == null && line.startsWith("gametitle=", ignoreCase = true)) {
                    gameTitle =
                        line.substringAfter('=')
                            .trim()
                            .replace('\t', ' ')
                            .takeIf { it.isNotEmpty() }
                } else if (line.length > 2 && line.startsWith("[") && line.endsWith("]")) {
                    val section = line.substring(1, line.length - 1).trim()
                    if (section.isNotEmpty() && NOTABLE_SECTION_REGEX.containsMatchIn(section) && tags.size < 3) {
                        tags.add(section.replace('\t', ' '))
                    }
                }
            }
            return Ps2TitleMeta(
                entryName = entryName,
                serial = serial,
                crc = crc,
                gameTitle = gameTitle,
                sectionTags = tags.takeIf { it.isNotEmpty() }?.joinToString(", "),
            )
        }
    }

    private fun indexFile(): File = File(File(cacheDirProvider(), "online_cheats"), INDEX_FILE_NAME)

    fun ensureLoaded() {
        if (loaded) return
        val diskIdx = indexFile()
        if (diskIdx.isFile) {
            val fromDisk = loadDiskIndex(diskIdx)
            if (!fromDisk.isNullOrEmpty()) {
                setMemoryIndex(fromDisk)
                return
            }
        }
        val built = buildIndex()
        if (built.isNotEmpty()) {
            setMemoryIndex(built)
            saveDiskIndex(diskIdx, built)
            Timber.d("Loaded %d PS2 title mappings for online search", built.size)
        }
    }

    private fun buildIndex(): List<Ps2TitleMeta> {
        val list = ArrayList<Ps2TitleMeta>(4800)
        val zipOnDisk = zipFileProvider()
        if (zipOnDisk != null && zipOnDisk.isFile) {
            runCatching {
                ZipFile(zipOnDisk).use { zip ->
                    val entries = zip.entries()
                    while (entries.hasMoreElements()) {
                        val ze = entries.nextElement()
                        if (!ze.isDirectory && ze.name.endsWith(".pnach", ignoreCase = true)) {
                            zip.getInputStream(ze).use { stream ->
                                list.add(extractMetadataFromStream(ze.name, stream))
                            }
                        }
                    }
                }
            }.onFailure {
                list.clear()
            }
        }
        if (list.isNotEmpty()) return list

        runCatching {
            assetStreamProvider()?.use { raw ->
                ZipInputStream(raw.buffered()).use { zis ->
                    var ze = zis.nextEntry
                    while (ze != null) {
                        if (!ze.isDirectory && ze.name.endsWith(".pnach", ignoreCase = true)) {
                            val bytes = zis.readBytes()
                            list.add(extractMetadataFromStream(ze.name, bytes.inputStream()))
                        }
                        ze = zis.nextEntry
                    }
                }
            }
        }
        return list
    }

    private fun loadDiskIndex(file: File): List<Ps2TitleMeta>? {
        return runCatching {
            val lines = file.readLines(Charsets.UTF_8)
            if (lines.firstOrNull() != INDEX_HEADER) return@runCatching null
            val list = ArrayList<Ps2TitleMeta>(lines.size)
            for (i in 1 until lines.size) {
                val parts = lines[i].split('\t')
                if (parts.size < 5) continue
                list.add(
                    Ps2TitleMeta(
                        entryName = parts[0],
                        serial = parts[1].ifEmpty { null },
                        crc = parts[2].ifEmpty { null },
                        gameTitle = parts[3].ifEmpty { null },
                        sectionTags = parts[4].ifEmpty { null },
                    ),
                )
            }
            list
        }.getOrNull()
    }

    private fun saveDiskIndex(
        file: File,
        entries: List<Ps2TitleMeta>,
    ) {
        runCatching {
            file.parentFile?.mkdirs()
            val temp = File(file.parentFile, "${file.name}.tmp")
            temp.bufferedWriter(Charsets.UTF_8).use { writer ->
                writer.write("$INDEX_HEADER\n")
                for (m in entries) {
                    writer.write(
                        "${m.entryName}\t${m.serial.orEmpty()}\t${m.crc.orEmpty()}\t" +
                            "${m.gameTitle.orEmpty()}\t${m.sectionTags.orEmpty()}\n",
                    )
                }
            }
            if (!temp.renameTo(file)) {
                temp.copyTo(file, overwrite = true)
                temp.delete()
            }
        }
    }
}

class OnlinePs2PnachSource internal constructor(
    private val cacheDirProvider: () -> File,
    private val okHttpClient: OkHttpClient,
    private val titleCatalog: Ps2TitleCatalog,
) : CheatSourceProvider {
    constructor(
        context: Context?,
        cacheDirProvider: () -> File,
        okHttpClient: OkHttpClient,
    ) : this(
        cacheDirProvider = cacheDirProvider,
        okHttpClient = okHttpClient,
        titleCatalog = Ps2TitleCatalog(context, cacheDirProvider),
    )

    override val sourceLabel: String = LABEL_PCSX2_PATCHES

    private data class RepoSpec(
        val id: String,
        val owner: String,
        val repo: String,
        val branch: String,
        val pathPrefix: String,
        val label: String,
        val exactMatchBoost: Int,
        val includeCatalogTags: Boolean,
    )

    companion object {
        const val LABEL_PCSX2_PATCHES = "PCSX2 Patches"
        const val LABEL_PS2_CHEATS = "PS2 Cheats"
        const val LABEL_PNACH_CHEATS = "PNACH Cheats"

        private val OWNED_LABELS = setOf(LABEL_PCSX2_PATCHES, LABEL_PS2_CHEATS, LABEL_PNACH_CHEATS)
        private const val CACHE_TTL_MS = 7L * 24L * 60L * 60L * 1000L
        private const val FILE_CACHE_TTL_MS = 24L * 60L * 60L * 1000L
        private const val MAX_SEARCH_RESULTS = 60

        private val REPOS =
            listOf(
                RepoSpec(
                    id = "pcsx2_patches",
                    owner = "PCSX2",
                    repo = "pcsx2_patches",
                    branch = "main",
                    pathPrefix = "patches/",
                    label = LABEL_PCSX2_PATCHES,
                    exactMatchBoost = 195,
                    includeCatalogTags = true,
                ),
                RepoSpec(
                    id = "xs1l3n7x_cheats",
                    owner = "xs1l3n7x",
                    repo = "pcsx2_cheats_collection",
                    branch = "main",
                    pathPrefix = "cheats/",
                    label = LABEL_PS2_CHEATS,
                    exactMatchBoost = 190,
                    includeCatalogTags = false,
                ),
                RepoSpec(
                    id = "shadowninja_pnach",
                    owner = "shadowninja826",
                    repo = "pcsx2_pnach_cheats",
                    branch = "main",
                    pathPrefix = "",
                    label = LABEL_PNACH_CHEATS,
                    exactMatchBoost = 188,
                    includeCatalogTags = false,
                ),
            )

        private val repoTreeCache = ConcurrentHashMap<String, List<String>>()
        private val directHitsCache = ConcurrentHashMap<String, List<OnlineCheatEntry>>()

        internal fun clearMemoryCache() {
            repoTreeCache.clear()
            directHitsCache.clear()
            Ps2TitleCatalog.clearMemoryCache()
        }

        private fun buildRawUrl(
            spec: RepoSpec,
            repoPath: String,
        ): String {
            val builder =
                HttpUrl.Builder()
                    .scheme("https")
                    .host("raw.githubusercontent.com")
                    .addPathSegment(spec.owner)
                    .addPathSegment(spec.repo)
                    .addPathSegment(spec.branch)
            for (segment in repoPath.split('/').filter { it.isNotEmpty() }) {
                builder.addPathSegment(segment)
            }
            return builder.build().toString()
        }
    }

    override fun supportsSystem(systemId: String): Boolean =
        systemId.equals(SystemID.PS2.dbname, ignoreCase = true)

    override fun ownsEntry(entry: OnlineCheatEntry): Boolean = entry.sourceLabel in OWNED_LABELS

    override suspend fun prepareIndex(
        systemId: String,
        game: Game?,
        identity: GameIdentity?,
        forceRefresh: Boolean,
    ): Boolean =
        withContext(Dispatchers.IO) {
            if (!supportsSystem(systemId)) return@withContext false

            titleCatalog.ensureLoaded()
            var anySucceeded = false

            coroutineScope {
                val directJob =
                    async {
                        val hits = probeDirectCandidates(identity, forceRefresh)
                        if (hits.isNotEmpty()) {
                            anySucceeded = true
                        }
                    }

                val treeJobs =
                    REPOS.map { spec ->
                        async {
                            runCatching { loadRepoTree(spec, forceRefresh) }
                                .onSuccess { files ->
                                    if (files.isNotEmpty()) anySucceeded = true
                                }
                                .onFailure {
                                    if (it is CancellationException) throw it
                                    Timber.w(it, "Failed loading PS2 repo tree for %s/%s", spec.owner, spec.repo)
                                }
                        }
                    }

                directJob.await()
                treeJobs.awaitAll()
            }

            anySucceeded
        }

    override fun search(
        systemId: String,
        query: String,
        game: Game?,
        identity: GameIdentity?,
    ): List<OnlineCheatEntry> {
        if (!supportsSystem(systemId)) return emptyList()

        val targetSerial = identity?.serial?.uppercase(Locale.ROOT)
        val targetCrc = identity?.ps2ElfCrc?.uppercase(Locale.ROOT)
        val trimmedQuery = query.trim()
        val normalizedQuery =
            ScreenScraperClient.normalizeComparable(trimmedQuery)
                .ifBlank { trimmedQuery.lowercase(Locale.ROOT) }
        val queryTokens = normalizedQuery.split(' ').filter { it.isNotBlank() }
        val rawQueryLower = trimmedQuery.lowercase(Locale.ROOT)
        val defaultGameQuery =
            game?.let {
                ScreenScraperClient.normalizeComparable(
                    ScreenScraperClient.cleanSearchTitle(it.customName ?: it.title),
                )
            }.orEmpty()
        val boostIdentity =
            (targetSerial != null || targetCrc != null) &&
                (normalizedQuery.isEmpty() ||
                    normalizedQuery == defaultGameQuery ||
                    (targetSerial != null && rawQueryLower.contains(targetSerial.lowercase(Locale.ROOT))) ||
                    (targetCrc != null && rawQueryLower.contains(targetCrc.lowercase(Locale.ROOT))))

        val byUrl = LinkedHashMap<String, OnlineCheatEntry>()

        if (boostIdentity) {
            val idKey = "${targetSerial.orEmpty()}_${targetCrc.orEmpty()}"
            directHitsCache[idKey].orEmpty().forEach { entry ->
                byUrl[entry.rawUrl] = entry
            }
        }

        for (spec in REPOS) {
            val paths = repoTreeCache[spec.id].orEmpty()
            for (repoPath in paths) {
                val fileName = repoPath.substringAfterLast('/')
                val noExt = fileName.removeSuffix(".pnach")
                val (parsedSerial, parsedCrc) = Ps2TitleCatalog.parseEntryName(fileName)
                val catalogMeta = Ps2TitleCatalog.lookupMeta(parsedSerial, parsedCrc)
                val resolvedSerial = parsedSerial ?: catalogMeta?.serial
                val resolvedCrc = parsedCrc ?: catalogMeta?.crc

                val pathLower = repoPath.lowercase(Locale.ROOT)
                val serialMatch =
                    targetSerial != null &&
                        (resolvedSerial.equals(targetSerial, ignoreCase = true) ||
                            fileName.contains(targetSerial, ignoreCase = true))
                val crcMatch =
                    targetCrc != null &&
                        (resolvedCrc.equals(targetCrc, ignoreCase = true) ||
                            noExt.endsWith("_$targetCrc", ignoreCase = true) ||
                            noExt.equals(targetCrc, ignoreCase = true))

                val searchable = repoPath.removePrefix(spec.pathPrefix).removeSuffix(".pnach")
                val metaTitle = catalogMeta?.gameTitle.orEmpty()
                val normMetaTitle = ScreenScraperClient.normalizeComparable(metaTitle)
                val normSearchable = ScreenScraperClient.normalizeComparable(searchable)
                val combinedLower = "$pathLower ${metaTitle.lowercase(Locale.ROOT)}"

                var score =
                    when {
                        boostIdentity && serialMatch && crcMatch -> spec.exactMatchBoost
                        boostIdentity && crcMatch -> spec.exactMatchBoost - 10
                        boostIdentity && serialMatch -> spec.exactMatchBoost - 18
                        queryTokens.isEmpty() -> 0
                        noExt.equals(trimmedQuery, ignoreCase = true) -> 160
                        targetSerial != null && rawQueryLower == targetSerial.lowercase(Locale.ROOT) && serialMatch -> 160
                        resolvedSerial?.equals(trimmedQuery, ignoreCase = true) == true -> 155
                        resolvedCrc?.equals(trimmedQuery, ignoreCase = true) == true -> 155
                        normMetaTitle.isNotEmpty() && normMetaTitle == normalizedQuery -> 114
                        normMetaTitle.isNotEmpty() && normMetaTitle.startsWith(normalizedQuery) -> 94
                        normMetaTitle.isNotEmpty() && queryTokens.all { token -> normMetaTitle.contains(token) } -> 84
                        normSearchable.isNotEmpty() && normSearchable == normalizedQuery -> 105
                        queryTokens.all { token -> normSearchable.contains(token) } -> 75
                        combinedLower.contains(rawQueryLower) -> 64
                        queryTokens.all { token -> combinedLower.contains(token) } -> 54
                        else -> 0
                    }

                if (score > 0) {
                    if (serialMatch && crcMatch) score = maxOf(score, spec.exactMatchBoost)
                    else if (crcMatch) score = maxOf(score, spec.exactMatchBoost - 10)
                    else if (serialMatch) score = maxOf(score, spec.exactMatchBoost - 18)

                    val rawUrl = buildRawUrl(spec, repoPath)
                    val display =
                        if (catalogMeta != null) {
                            Ps2TitleCatalog.formatDisplayTitle(
                                meta = catalogMeta,
                                baseName = noExt,
                                includeTags = spec.includeCatalogTags,
                            )
                        } else {
                            searchable.replace('/', ' ').trim().ifEmpty { noExt }
                        }
                    val candidate =
                        OnlineCheatEntry(
                            fileName = fileName,
                            displayTitle = display,
                            systemFolder = "${spec.owner}/${spec.repo}",
                            rawUrl = rawUrl,
                            matchScore = score,
                            sourceLabel = spec.label,
                            format = CheatEntryFormat.PS2_PNACH,
                            isOfflineBundled = false,
                            resolvedGameCode = resolvedSerial ?: resolvedCrc,
                        )
                    val existing = byUrl[rawUrl]
                    if (existing == null || candidate.matchScore > existing.matchScore) {
                        byUrl[rawUrl] = candidate
                    }
                }
            }
        }

        return byUrl.values
            .sortedWith(
                compareByDescending<OnlineCheatEntry> { it.matchScore }
                    .thenBy { it.displayTitle.lowercase(Locale.ROOT) },
            )
            .take(MAX_SEARCH_RESULTS)
    }

    override suspend fun loadContent(entry: OnlineCheatEntry): String =
        withContext(Dispatchers.IO) {
            val filesDir = File(File(cacheDirProvider(), "online_cheats"), "files")
            val cacheFile = File(filesDir, "${LibretroDatabaseSource.cacheKey(entry.rawUrl)}.pnach")
            val now = System.currentTimeMillis()
            if (cacheFile.exists() && now - cacheFile.lastModified() < FILE_CACHE_TTL_MS) {
                val cached = runCatching { cacheFile.readText(Charsets.UTF_8) }.getOrNull()
                if (!cached.isNullOrEmpty()) return@withContext cached
            }

            val request = Request.Builder().url(entry.rawUrl).get().build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code} while downloading ${entry.fileName}")
                }
                val rawBody = response.body?.string() ?: throw IOException("Empty PS2 patch response")
                val content = if (rawBody.startsWith("\uFEFF")) rawBody.substring(1) else rawBody
                runCatching {
                    filesDir.mkdirs()
                    cacheFile.writeText(content, Charsets.UTF_8)
                }
                content
            }
        }

    private suspend fun probeDirectCandidates(
        identity: GameIdentity?,
        forceRefresh: Boolean,
    ): List<OnlineCheatEntry> =
        coroutineScope {
            val serial = identity?.serial?.uppercase(Locale.ROOT)
            val crc = identity?.ps2ElfCrc?.uppercase(Locale.ROOT)
            if (serial == null && crc == null) return@coroutineScope emptyList()

            val idKey = "${serial.orEmpty()}_${crc.orEmpty()}"
            if (!forceRefresh) {
                directHitsCache[idKey]?.let { return@coroutineScope it }
            }

            val crcsToProbe =
                buildList {
                    if (crc != null) add(crc)
                    else if (serial != null) addAll(Ps2TitleCatalog.knownCrcsForSerial(serial).take(2))
                }

            val probes = mutableListOf<Pair<RepoSpec, String>>()
            val pcsx2 = REPOS[0]
            val xs = REPOS[1]
            val shadow = REPOS[2]

            for (probeCrc in crcsToProbe) {
                if (serial != null) {
                    probes.add(pcsx2 to "${pcsx2.pathPrefix}${serial}_${probeCrc}.pnach")
                    probes.add(xs to "${xs.pathPrefix}${serial}_${probeCrc}.pnach")
                    probes.add(shadow to "${serial}_${probeCrc}.pnach")
                }
                probes.add(pcsx2 to "${pcsx2.pathPrefix}${probeCrc}.pnach")
                probes.add(xs to "${xs.pathPrefix}${probeCrc}.pnach")
                probes.add(shadow to "${probeCrc}.pnach")
            }

            val hits =
                probes.map { (spec, path) ->
                    async(Dispatchers.IO) {
                        val url = buildRawUrl(spec, path)
                        val exists =
                            runCatching {
                                val req = Request.Builder().url(url).head().build()
                                okHttpClient.newCall(req).execute().use { it.isSuccessful }
                            }.getOrDefault(false)
                        if (exists) {
                            val fileName = path.substringAfterLast('/')
                            val noExt = fileName.removeSuffix(".pnach")
                            val (parsedSerial, parsedCrc) = Ps2TitleCatalog.parseEntryName(fileName)
                            val meta = Ps2TitleCatalog.lookupMeta(parsedSerial ?: serial, parsedCrc ?: crc)
                            OnlineCheatEntry(
                                fileName = fileName,
                                displayTitle =
                                    Ps2TitleCatalog.formatDisplayTitle(
                                        meta = meta,
                                        baseName = noExt,
                                        includeTags = spec.includeCatalogTags,
                                    ),
                                systemFolder = "${spec.owner}/${spec.repo}",
                                rawUrl = url,
                                matchScore = spec.exactMatchBoost,
                                sourceLabel = spec.label,
                                format = CheatEntryFormat.PS2_PNACH,
                                isOfflineBundled = false,
                                resolvedGameCode = serial ?: parsedSerial ?: crc ?: parsedCrc,
                            )
                        } else {
                            null
                        }
                    }
                }.awaitAll().filterNotNull()

            directHitsCache[idKey] = hits
            hits
        }

    private fun loadRepoTree(
        spec: RepoSpec,
        forceRefresh: Boolean,
    ): List<String> {
        if (!forceRefresh) {
            repoTreeCache[spec.id]?.let { if (it.isNotEmpty()) return it }
        }

        val cacheFile = File(File(cacheDirProvider(), "online_cheats"), "ps2_tree_${spec.id}.txt")
        val now = System.currentTimeMillis()
        if (!forceRefresh && cacheFile.exists() && now - cacheFile.lastModified() < CACHE_TTL_MS) {
            val cached =
                runCatching {
                    cacheFile.readLines(Charsets.UTF_8).filter { it.endsWith(".pnach", ignoreCase = true) }
                }.getOrDefault(emptyList())
            if (cached.isNotEmpty()) {
                repoTreeCache[spec.id] = cached
                return cached
            }
        }

        val fetched =
            runCatching { fetchGitTree(spec) }
                .onFailure {
                    if (it is CancellationException) throw it
                    Timber.w(it, "Failed GitHub tree fetch for %s/%s", spec.owner, spec.repo)
                }
                .getOrNull()

        if (!fetched.isNullOrEmpty()) {
            repoTreeCache[spec.id] = fetched
            runCatching {
                cacheFile.parentFile?.mkdirs()
                cacheFile.writeText(fetched.joinToString("\n"), Charsets.UTF_8)
            }
            return fetched
        }

        if (cacheFile.exists()) {
            val stale =
                runCatching {
                    cacheFile.readLines(Charsets.UTF_8).filter { it.endsWith(".pnach", ignoreCase = true) }
                }.getOrDefault(emptyList())
            if (stale.isNotEmpty()) {
                repoTreeCache[spec.id] = stale
                return stale
            }
        }

        return emptyList()
    }

    private fun fetchGitTree(spec: RepoSpec): List<String> {
        val url =
            HttpUrl.Builder()
                .scheme("https")
                .host("api.github.com")
                .addPathSegments("repos/${spec.owner}/${spec.repo}/git/trees/${spec.branch}")
                .addQueryParameter("recursive", "1")
                .build()

        val request =
            Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .get()
                .build()

        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("GitHub API HTTP ${response.code} for ${spec.owner}/${spec.repo}")
            }
            val body = response.body?.string() ?: throw IOException("Empty tree response")
            val json = JSONObject(body)
            val tree = json.optJSONArray("tree") ?: return emptyList()
            val files = ArrayList<String>(tree.length())
            for (i in 0 until tree.length()) {
                val obj = tree.optJSONObject(i) ?: continue
                if (obj.optString("type") == "blob") {
                    val path = obj.optString("path").trim()
                    if (path.endsWith(".pnach", ignoreCase = true) &&
                        (spec.pathPrefix.isEmpty() || path.startsWith(spec.pathPrefix, ignoreCase = true))
                    ) {
                        files.add(path)
                    }
                }
            }
            return files.sortedBy { it.lowercase(Locale.ROOT) }
        }
    }
}
