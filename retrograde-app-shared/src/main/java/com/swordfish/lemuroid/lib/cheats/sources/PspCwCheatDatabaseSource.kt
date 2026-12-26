package com.swordfish.lemuroid.lib.cheats.sources

import com.swordfish.lemuroid.lib.cheats.GameIdentity
import com.swordfish.lemuroid.lib.cheats.cht.CheatEntryFormat
import com.swordfish.lemuroid.lib.cheats.cht.OnlineCheatEntry
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.scraper.ScreenScraperClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.util.Locale

class PspCwCheatDatabaseSource(
    private val cacheDirProvider: () -> File,
    private val okHttpClient: OkHttpClient,
    private val rawDbUrl: String = CWCHEAT_DB_URL,
) : CheatSourceProvider {
    override val sourceLabel: String = SOURCE_LABEL

    internal data class IndexEntry(
        val serial: String,
        val normalizedSerial: String,
        val title: String,
        val byteOffset: Long,
        val byteLength: Int,
    )

    companion object {
        const val SOURCE_LABEL = "CWCheat DB+"
        const val CWCHEAT_DB_URL =
            "https://raw.githubusercontent.com/Saramagrean/CWCheat-Database-Plus-/master/cheat.db"
        private const val CACHE_TTL_MS = 7L * 24L * 60L * 60L * 1000L
        private const val DB_FILE_NAME = "psp_cwcheat_plus.db"
        private const val IDX_FILE_NAME = "psp_cwcheat_plus.idx"
        private const val MAX_SEARCH_RESULTS = 40
        private val SERIAL_STRIP_REGEX = Regex("[^A-Z0-9]")

        @Volatile
        private var cachedIndex: List<IndexEntry>? = null

        @Volatile
        private var cachedDbStamp: String? = null

        internal fun clearMemoryCache() {
            cachedIndex = null
            cachedDbStamp = null
        }

        internal fun normalizeSerial(serial: String): String =
            serial.uppercase(Locale.ROOT).replace(SERIAL_STRIP_REGEX, "")

        internal fun buildIndexFromFile(dbFile: File): List<IndexEntry> {
            val entries = ArrayList<IndexEntry>(4096)
            val fileLength = dbFile.length()
            if (fileLength <= 0L) return entries

            var currentSerial: String? = null
            var currentTitle: String? = null
            var currentStartOffset = -1L
            var hasCheatBody = false

            fun flush(endOffset: Long) {
                val serial = currentSerial
                if (serial != null && currentStartOffset >= 0L && hasCheatBody) {
                    val lengthLong = endOffset - currentStartOffset
                    if (lengthLong > 0L && lengthLong <= Int.MAX_VALUE) {
                        val displayTitle = currentTitle?.takeIf { it.isNotBlank() } ?: serial
                        entries.add(
                            IndexEntry(
                                serial = serial,
                                normalizedSerial = normalizeSerial(serial),
                                title = displayTitle,
                                byteOffset = currentStartOffset,
                                byteLength = lengthLong.toInt(),
                            ),
                        )
                    }
                }
                currentSerial = null
                currentTitle = null
                currentStartOffset = -1L
                hasCheatBody = false
            }

            BufferedInputStream(FileInputStream(dbFile), 64 * 1024).use { input ->
                val lineBuf = ByteArrayOutputStream(256)
                var offset = 0L
                var lineStart = 0L
                var isFirstLine = true

                fun processLine(endOfLineOffset: Long) {
                    val rawBytes = lineBuf.toByteArray()
                    lineBuf.reset()
                    var startIdx = 0
                    if (isFirstLine &&
                        rawBytes.size >= 3 &&
                        (rawBytes[0].toInt() and 0xFF) == 0xEF &&
                        (rawBytes[1].toInt() and 0xFF) == 0xBB &&
                        (rawBytes[2].toInt() and 0xFF) == 0xBF
                    ) {
                        startIdx = 3
                    }
                    isFirstLine = false

                    var endIdx = rawBytes.size
                    if (endIdx > startIdx && rawBytes[endIdx - 1] == '\r'.code.toByte()) {
                        endIdx--
                    }
                    while (startIdx < endIdx && (rawBytes[startIdx] == ' '.code.toByte() || rawBytes[startIdx] == '\t'.code.toByte())) {
                        startIdx++
                    }
                    val len = endIdx - startIdx
                    if (len < 2 || rawBytes[startIdx] != '_'.code.toByte()) return

                    val tag = rawBytes[startIdx + 1].toInt().toChar().uppercaseChar()
                    when (tag) {
                        'S' -> {
                            val rest =
                                String(rawBytes, startIdx + 2, len - 2, Charsets.UTF_8)
                                    .trim()
                                    .substringBefore(' ')
                                    .substringBefore('\t')
                                    .trim()
                            if (rest.isNotEmpty()) {
                                flush(lineStart)
                                currentSerial = rest
                                currentTitle = null
                                currentStartOffset = lineStart
                                hasCheatBody = false
                            }
                        }
                        'G' -> {
                            if (currentSerial != null && currentTitle == null) {
                                val title =
                                    String(rawBytes, startIdx + 2, len - 2, Charsets.UTF_8)
                                        .trim()
                                        .replace('\t', ' ')
                                        .replace('\r', ' ')
                                        .replace('\n', ' ')
                                if (title.isNotEmpty()) {
                                    currentTitle = title
                                }
                            }
                        }
                        'C', 'L' -> {
                            if (currentSerial != null) {
                                hasCheatBody = true
                            }
                        }
                    }
                }

                val chunk = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(chunk)
                    if (read <= 0) break
                    for (i in 0 until read) {
                        val b = chunk[i]
                        offset++
                        if (b == '\n'.code.toByte()) {
                            processLine(offset)
                            lineStart = offset
                        } else if (lineBuf.size() < 4096) {
                            lineBuf.write(b.toInt() and 0xFF)
                        }
                    }
                }
                if (lineBuf.size() > 0) {
                    processLine(offset)
                }
                flush(fileLength)
            }
            return entries
        }
    }

    override fun supportsSystem(systemId: String): Boolean =
        systemId.equals(SystemID.PSP.dbname, ignoreCase = true)

    private fun baseDir(): File = File(cacheDirProvider(), "online_cheats")
    private fun dbFile(): File = File(baseDir(), DB_FILE_NAME)
    private fun idxFile(): File = File(baseDir(), IDX_FILE_NAME)

    override suspend fun prepareIndex(
        systemId: String,
        game: Game?,
        identity: GameIdentity?,
        forceRefresh: Boolean,
    ): Boolean =
        withContext(Dispatchers.IO) {
            if (!supportsSystem(systemId)) return@withContext false
            val db = dbFile()
            val idx = idxFile()
            val now = System.currentTimeMillis()
            val dbFresh = db.isFile && db.length() > 0L && (now - db.lastModified() < CACHE_TTL_MS)

            if (!forceRefresh && dbFresh) {
                val stamp = "${db.length()}:${db.lastModified()}"
                if (cachedDbStamp == stamp && !cachedIndex.isNullOrEmpty()) {
                    return@withContext true
                }
                val loaded = loadDiskIndex(idx, stamp)
                if (!loaded.isNullOrEmpty()) {
                    cachedIndex = loaded
                    cachedDbStamp = stamp
                    return@withContext true
                }
            }

            if (forceRefresh || !dbFresh) {
                val downloaded =
                    runCatching { downloadDb(db) }
                        .onFailure { Timber.w(it, "Failed downloading PSP CWCheat DB+") }
                        .getOrDefault(false)
                if (!downloaded && (!db.isFile || db.length() == 0L)) {
                    throw IOException("Unable to download PSP CWCheat Database Plus")
                }
            }

            val stamp = "${db.length()}:${db.lastModified()}"
            val built = buildIndexFromFile(db)
            if (built.isEmpty()) return@withContext false

            saveDiskIndex(idx, stamp, built)
            cachedIndex = built
            cachedDbStamp = stamp
            Timber.i("Indexed %d PSP games from CWCheat DB+", built.size)
            true
        }

    override fun search(
        systemId: String,
        query: String,
        game: Game?,
        identity: GameIdentity?,
    ): List<OnlineCheatEntry> {
        if (!supportsSystem(systemId)) return emptyList()
        val entries = cachedIndex ?: return emptyList()

        val targetNormSerial = identity?.serial?.let(::normalizeSerial)?.takeIf { it.isNotEmpty() }
        val trimmedQuery = query.trim()
        val normalizedQuery =
            ScreenScraperClient.normalizeComparable(trimmedQuery)
                .ifBlank { trimmedQuery.lowercase(Locale.ROOT) }
        val queryTokens = normalizedQuery.split(' ').filter { it.isNotBlank() }
        val queryNormSerial = normalizeSerial(trimmedQuery)
        val rawQueryLower = trimmedQuery.lowercase(Locale.ROOT)

        val defaultGameQuery =
            game?.let {
                ScreenScraperClient.normalizeComparable(
                    ScreenScraperClient.cleanSearchTitle(it.customName ?: it.title),
                )
            }.orEmpty()
        val boostGameSerial =
            targetNormSerial != null &&
                (normalizedQuery.isEmpty() || normalizedQuery == defaultGameQuery || queryNormSerial == targetNormSerial)

        val scored = ArrayList<OnlineCheatEntry>()
        for (entry in entries) {
            val isExactGameSerial = targetNormSerial != null && entry.normalizedSerial == targetNormSerial
            val isQuerySerial = queryNormSerial.length >= 6 && entry.normalizedSerial == queryNormSerial
            val normTitle = ScreenScraperClient.normalizeComparable(entry.title)
            val titleLower = entry.title.lowercase(Locale.ROOT)

            var score =
                when {
                    isExactGameSerial && boostGameSerial -> 165
                    isQuerySerial -> 155
                    queryTokens.isEmpty() -> 0
                    normTitle.isNotEmpty() && normTitle == normalizedQuery -> 108
                    normTitle.isNotEmpty() && normTitle.startsWith(normalizedQuery) -> 90
                    queryTokens.all { token -> normTitle.contains(token) } -> 78
                    titleLower.contains(rawQueryLower) -> 64
                    entry.serial.lowercase(Locale.ROOT).contains(rawQueryLower) -> 60
                    else -> 0
                }

            if (score > 0 && isExactGameSerial && !boostGameSerial) {
                score = maxOf(score, 150)
            }

            if (score > 0) {
                scored.add(
                    OnlineCheatEntry(
                        fileName = "${entry.serial}.ini",
                        displayTitle = "${entry.title} [${entry.serial}]",
                        systemFolder = "CWCheat-Database-Plus",
                        rawUrl = rawDbUrl,
                        matchScore = score,
                        sourceLabel = SOURCE_LABEL,
                        format = CheatEntryFormat.CWCHEAT_INI,
                        resolvedGameCode = entry.serial,
                        byteOffset = entry.byteOffset,
                        byteLength = entry.byteLength,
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
            val db = dbFile()
            if (!db.isFile || entry.byteOffset < 0L || entry.byteLength <= 0) {
                throw IOException("Cached CWCheat DB+ file is unavailable")
            }
            val bytes = ByteArray(entry.byteLength)
            RandomAccessFile(db, "r").use { raf ->
                raf.seek(entry.byteOffset)
                raf.readFully(bytes)
            }
            String(bytes, Charsets.UTF_8)
        }

    private fun downloadDb(targetFile: File): Boolean {
        val dir = targetFile.parentFile
        dir?.mkdirs()
        val tempFile = File(dir, "${targetFile.name}.tmp")
        val request = Request.Builder().url(rawDbUrl).get().build()
        try {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code} downloading CWCheat DB+")
                }
                val body = response.body ?: throw IOException("Empty CWCheat DB+ body")
                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        input.copyTo(output, bufferSize = 32 * 1024)
                    }
                }
            }
            if (tempFile.length() <= 0L) {
                tempFile.delete()
                return false
            }
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
            return true
        } finally {
            if (tempFile.exists()) {
                tempFile.delete()
            }
        }
    }

    private fun loadDiskIndex(
        idxFile: File,
        expectedStamp: String,
    ): List<IndexEntry>? {
        if (!idxFile.isFile) return null
        return runCatching {
            val lines = idxFile.readLines(Charsets.UTF_8)
            if (lines.firstOrNull() != "#v1:$expectedStamp") return@runCatching null
            val list = ArrayList<IndexEntry>(lines.size)
            for (i in 1 until lines.size) {
                val parts = lines[i].split('\t')
                if (parts.size != 4) continue
                val offset = parts[2].toLongOrNull() ?: continue
                val length = parts[3].toIntOrNull() ?: continue
                list.add(
                    IndexEntry(
                        serial = parts[0],
                        normalizedSerial = normalizeSerial(parts[0]),
                        title = parts[1],
                        byteOffset = offset,
                        byteLength = length,
                    ),
                )
            }
            list
        }.getOrNull()
    }

    private fun saveDiskIndex(
        idxFile: File,
        stamp: String,
        entries: List<IndexEntry>,
    ) {
        runCatching {
            idxFile.parentFile?.mkdirs()
            val tempFile = File(idxFile.parentFile, "${idxFile.name}.tmp")
            tempFile.bufferedWriter(Charsets.UTF_8).use { writer ->
                writer.write("#v1:$stamp\n")
                for (entry in entries) {
                    writer.write("${entry.serial}\t${entry.title}\t${entry.byteOffset}\t${entry.byteLength}\n")
                }
            }
            if (!tempFile.renameTo(idxFile)) {
                tempFile.copyTo(idxFile, overwrite = true)
                tempFile.delete()
            }
        }.onFailure {
            Timber.w(it, "Failed persisting PSP CWCheat DB+ index")
        }
    }
}
