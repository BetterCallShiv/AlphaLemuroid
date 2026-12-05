package com.swordfish.lemuroid.lib.scraper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.storage.NomediaManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext
import kotlin.random.Random

class MediaStorageManager(
    private val context: Context,
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val original = chain.request()
            val authorizedUrl = ScreenScraperClient.attachCredentialsIfNeeded(
                url = original.url,
                context = context,
            )
            val request = original.newBuilder()
                .url(authorizedUrl)
                .header("User-Agent", "AlphaLemuroid")
                .build()
            val response = chain.proceed(request)
            if (authorizedUrl.host.contains("screenscraper.fr", ignoreCase = true) && response.isSuccessful) {
                val contentType = response.header("Content-Type")
                if (contentType != null && contentType.contains("text/html", ignoreCase = true)) {
                    response.close()
                    return@addInterceptor response.newBuilder()
                        .code(404)
                        .message("No media available")
                        .body(ByteArray(0).toResponseBody(null))
                        .build()
                }
            }
            response
        }
        .dispatcher(
            Dispatcher().apply {
                maxRequests = 64
                maxRequestsPerHost = 12
            },
        )
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build(),
) {
    private suspend fun downloadBytesWithRetry(url: String): ByteArray? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "AlphaLemuroid")
            .build()
        var refreshedCreds = false
        for (attempt in 0..2) {
            var retryDelayMs: Long? = null
            try {
                okHttpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        return response.body?.bytes()
                    }
                    if (response.code == 403 && !refreshedCreds) {
                        refreshedCreds = true
                        ScreenScraperClient.invalidateCachedDevCreds(context)
                        retryDelayMs = 150L
                    } else if (response.code !in setOf(429, 503) || attempt == 2) {
                        return null
                    } else {
                        val retryAfterSec = response.header("Retry-After")?.toLongOrNull()
                        retryDelayMs = retryAfterSec?.times(1000L)?.coerceIn(400L, 5000L)
                            ?: (700L * (attempt + 1) + Random.nextLong(100L, 350L))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (attempt == 2) return null
                retryDelayMs = 300L * (attempt + 1)
            }
            if (retryDelayMs != null) {
                delay(retryDelayMs)
            }
        }
        return null
    }
    enum class MediaType(val folderName: String) {
        BOXART("boxart"),
        BOXART_BACK("boxart_back"),
        BANNERS("banners"),
        FANART("fanart"),
        LOGOS("logos"),
        SCREENSHOTS("screenshots"),
        TITLES("titles"),
        VIDEOS("videos"),
        MANUALS("manuals"),
    }

    private val directoriesManager by lazy { DirectoriesManager(context) }

    val rootMediaDir: File
        get() = directoriesManager.getMediaDirectory()

    fun getSystemDir(systemId: String): File {
        val cleanSystem = sanitizeFilename(systemId.lowercase())
        return File(rootMediaDir, cleanSystem).apply { mkdirs() }
    }

    fun getCategoryDir(systemId: String, type: MediaType): File {
        return File(getSystemDir(systemId), type.folderName).apply { mkdirs() }
    }

    fun getRomMediaDir(systemId: String, type: MediaType, romBasename: String): File {
        val cleanRom = sanitizeFilename(romBasename)
        return File(getCategoryDir(systemId, type), cleanRom).apply { mkdirs() }
    }

    fun deleteMediaForGame(systemId: String, romBasename: String) {
        deleteMediaFilesForGame(rootMediaDir, systemId, romBasename)
    }

    fun getTargetFile(
        systemId: String,
        type: MediaType,
        romBasename: String,
        index: Int? = null,
        extension: String = "webp",
    ): File {
        val cleanRom = sanitizeFilename(romBasename)
        return when (type) {
            MediaType.SCREENSHOTS -> {
                val dir = getRomMediaDir(systemId, type, cleanRom)
                val idxStr = index?.let { String.format(java.util.Locale.ROOT, "%02d", it) } ?: "01"
                File(dir, "ss_$idxStr.$extension")
            }
            MediaType.TITLES -> {
                val dir = getRomMediaDir(systemId, type, cleanRom)
                val idxStr = index?.let { String.format(java.util.Locale.ROOT, "%02d", it) } ?: "01"
                File(dir, "title_$idxStr.$extension")
            }
            MediaType.VIDEOS -> {
                File(getCategoryDir(systemId, type), "$cleanRom.mp4")
            }
            else -> {
                File(getCategoryDir(systemId, type), "$cleanRom.$extension")
            }
        }
    }

    suspend fun saveOrDownloadMedia(
        url: String,
        systemId: String,
        type: MediaType,
        romBasename: String,
        downloadedUrlMap: MutableMap<String, File>,
        index: Int? = null,
        overwrite: Boolean = false,
    ): File? = withContext(Dispatchers.IO) {
        if (url.isBlank()) return@withContext null

        downloadedUrlMap[url]?.let { existingFile ->
            if (existingFile.exists() && existingFile.length() > 0) {
                return@withContext existingFile
            }
        }

        val isVideo = type == MediaType.VIDEOS
        val targetFile = getTargetFile(
            systemId = systemId,
            type = type,
            romBasename = romBasename,
            index = index,
            extension = if (isVideo) "mp4" else "webp",
        )

        if (!overwrite && targetFile.exists() && targetFile.length() > 0) {
            downloadedUrlMap[url] = targetFile
            return@withContext targetFile
        }

        val fallbackPng = File(targetFile.parentFile, targetFile.nameWithoutExtension + ".png")
        val fallbackJpg = File(targetFile.parentFile, targetFile.nameWithoutExtension + ".jpg")
        if (!overwrite && !isVideo) {
            if (fallbackPng.exists() && fallbackPng.length() > 0) {
                downloadedUrlMap[url] = fallbackPng
                return@withContext fallbackPng
            }
            if (fallbackJpg.exists() && fallbackJpg.length() > 0) {
                downloadedUrlMap[url] = fallbackJpg
                return@withContext fallbackJpg
            }
        }

        val downloadedBytes = downloadBytesWithRetry(url) ?: return@withContext null

        if (downloadedBytes.isEmpty()) return@withContext null

        val finalFile = if (isVideo) {
            saveBytesAtomically(downloadedBytes, targetFile)
        } else {
            saveImageWithAdaptiveCompression(downloadedBytes, targetFile)
        }

        if (finalFile != null && finalFile.exists() && finalFile.length() > 0) {
            if (overwrite && !isVideo) {
                listOf(targetFile, fallbackPng, fallbackJpg)
                    .filter { it != finalFile && it.exists() }
                    .forEach { it.delete() }
            }
            downloadedUrlMap[url] = finalFile
        }
        finalFile
    }

    private fun isWebp(bytes: ByteArray): Boolean {
        return bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() &&
            bytes[11] == 'P'.code.toByte()
    }

    private fun saveImageWithAdaptiveCompression(rawBytes: ByteArray, targetWebpFile: File): File? {
    
        if (isWebp(rawBytes)) {
            return saveBytesAtomically(rawBytes, targetWebpFile)
        }

        val bitmap = runCatching {
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
        }.getOrNull()

        if (bitmap == null) {
    
            return saveBytesAtomically(rawBytes, targetWebpFile)
        }

        val webpBytes = try {
            ByteArrayOutputStream().use { stream ->
                val format = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                val success = bitmap.compress(format, 80, stream)
                if (success) stream.toByteArray() else null
            }
        } finally {
            bitmap.recycle()
        }

        return if (webpBytes != null && webpBytes.isNotEmpty()) {
            saveBytesAtomically(webpBytes, targetWebpFile)
        } else {
            val rawFile = File(targetWebpFile.parentFile, targetWebpFile.nameWithoutExtension + ".png")
            saveBytesAtomically(rawBytes, rawFile)
        }
    }

    private fun saveBytesAtomically(bytes: ByteArray, destination: File): File? {
        destination.parentFile?.mkdirs()
        val tempFile = File(destination.parentFile, "${destination.name}.tmp")
        return try {
            FileOutputStream(tempFile).use { it.write(bytes) }
            if (tempFile.renameTo(destination)) {
                destination
            } else {
                tempFile.copyTo(destination, overwrite = true)
                tempFile.delete()
                destination
            }
        } catch (e: Throwable) {
            tempFile.delete()
            null
        }
    }

    fun getManualTargetFile(
        systemId: String,
        romBasename: String,
        region: String,
    ): File {
        val cleanRom = sanitizeFilename(romBasename)
        val cleanRegion = sanitizeFilename(region.lowercase()).ifBlank { "wor" }
        return File(getCategoryDir(systemId, MediaType.MANUALS), "${cleanRom}_${cleanRegion}.pdf")
    }

    fun getLocalManualFile(
        systemId: String,
        romBasename: String,
        region: String,
    ): File? {
        val file = getManualTargetFile(systemId, romBasename, region)
        return file.takeIf { it.exists() && it.length() > 0L }
    }

    private fun isValidPdfBytes(bytes: ByteArray): Boolean {
        if (bytes.size < 8) return false
        val limit = minOf(bytes.size - 4, 1024)
        for (i in 0..limit) {
            if (bytes[i] == '%'.code.toByte() &&
                bytes[i + 1] == 'P'.code.toByte() &&
                bytes[i + 2] == 'D'.code.toByte() &&
                bytes[i + 3] == 'F'.code.toByte()
            ) {
                return true
            }
        }
        return false
    }

    suspend fun saveOrDownloadManual(
        url: String,
        systemId: String,
        romBasename: String,
        region: String,
    ): File? = withContext(Dispatchers.IO) {
        if (url.isBlank()) return@withContext null
        val targetFile = getManualTargetFile(systemId, romBasename, region)
        if (targetFile.exists() && targetFile.length() > 0L) {
            return@withContext targetFile
        }
        val downloadedBytes = downloadBytesWithRetry(url) ?: return@withContext null
        if (!isValidPdfBytes(downloadedBytes)) return@withContext null
        saveBytesAtomically(downloadedBytes, targetFile)
    }

    fun toFileUri(file: File?): String? {
        if (file == null || !file.exists() || file.length() == 0L) return null
        return Uri.fromFile(file).toString()
    }

    fun isMediaUriValid(uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        return if (uriString.startsWith("file://")) {
            runCatching {
                val path = Uri.parse(uriString).path
                !path.isNullOrBlank() && File(path).let { it.exists() && it.length() > 0L }
            }.getOrDefault(false)
        } else {
            true
        }
    }

    fun hasLocalMedia(systemId: String, type: MediaType, romBasename: String): Boolean {
        val cleanSystem = sanitizeFilename(systemId.lowercase())
        val categoryDir = File(File(rootMediaDir, cleanSystem), type.folderName)
        if (!categoryDir.exists()) return false
        val cleanRom = sanitizeFilename(romBasename)
        return when (type) {
            MediaType.SCREENSHOTS, MediaType.TITLES -> {
                val romDir = File(categoryDir, cleanRom)
                romDir.exists() && romDir.listFiles()?.any {
                    it.isFile && !NomediaManager.isNomediaFile(it) && it.length() > 0L
                } == true
            }
            else -> {
                categoryDir.listFiles()?.any { file ->
                    file.isFile && !NomediaManager.isNomediaFile(file) && file.length() > 0L &&
                        (file.name == cleanRom || file.name.startsWith("$cleanRom."))
                } == true
            }
        }
    }

    fun sanitizeFilename(name: String): String = Companion.sanitizeFilename(name)

    private data class SystemScanResult(
        val systemName: String,
        val totalBytes: Long,
        val fileCount: Int,
        val typeBytes: Map<MediaType, Long>,
    )

    private val typeByFolderName = MediaType.values().associateBy { it.folderName }

    data class MediaStorageStats(
        val totalBytes: Long = 0L,
        val fileCount: Int = 0,
        val perSystemBytes: Map<String, Long> = emptyMap(),
        val perSystemTypeBytes: Map<String, Map<MediaType, Long>> = emptyMap(),
        val perTypeBytes: Map<MediaType, Long> = emptyMap(),
    )

    fun hasAnyMedia(): Boolean {
        val mediaRoot = rootMediaDir
        if (!mediaRoot.exists() || !mediaRoot.isDirectory) return false
        val stack = ArrayDeque<File>()
        stack.addLast(mediaRoot)
        while (stack.isNotEmpty()) {
            val dir = stack.removeLast()
            val children = dir.listFiles() ?: continue
            for (child in children) {
                if (NomediaManager.isNomediaFile(child)) continue
                if (child.isDirectory) {
                    stack.addLast(child)
                } else if (child.isFile) {
                    return true
                }
            }
        }
        return false
    }

    fun calculateStorageStats(): MediaStorageStats {
        val mediaRoot = rootMediaDir
        if (!mediaRoot.exists()) return MediaStorageStats()
        val children = mediaRoot.listFiles().orEmpty()
        val rootFileStats = scanRootEntries(children)
        val systemResults =
            children.filter { it.isDirectory }.map { systemDir ->
                scanSystemDirSinglePass(systemDir)
            }
        return aggregateStats(rootFileStats.first, rootFileStats.second, systemResults)
    }

    suspend fun calculateStorageStatsAsync(): MediaStorageStats =
        withContext(Dispatchers.IO) {
            val mediaRoot = rootMediaDir
            if (!mediaRoot.exists()) return@withContext MediaStorageStats()
            val children = mediaRoot.listFiles().orEmpty()
            val rootFileStats = scanRootEntries(children)
            val systemDirs = children.filter { it.isDirectory }
            val systemResults =
                coroutineScope {
                    systemDirs.map { systemDir ->
                        async(Dispatchers.IO) {
                            coroutineContext.ensureActive()
                            scanSystemDirSinglePass(systemDir)
                        }
                    }.awaitAll()
                }
            aggregateStats(rootFileStats.first, rootFileStats.second, systemResults)
        }

    private fun scanRootEntries(children: Array<out File>): Pair<Long, Int> {
        var rootBytes = 0L
        var rootCount = 0
        for (child in children) {
            if (!child.isDirectory && child.isFile && !NomediaManager.isNomediaFile(child)) {
                rootBytes += child.length()
                rootCount++
            }
        }
        return rootBytes to rootCount
    }

    private fun scanSystemDirSinglePass(systemDir: File): SystemScanResult {
        var sysBytes = 0L
        var sysFiles = 0
        val typeBytes = linkedMapOf<MediaType, Long>()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val rootPath = systemDir.toPath()
            val rootNameCount = rootPath.nameCount
            runCatching {
                Files.walkFileTree(
                    rootPath,
                    object : SimpleFileVisitor<Path>() {
                        override fun visitFile(
                            file: Path,
                            attrs: BasicFileAttributes,
                        ): FileVisitResult {
                            if (attrs.isRegularFile && file.fileName?.toString() != NomediaManager.NOMEDIA_FILE_NAME) {
                                val len = attrs.size()
                                sysBytes += len
                                sysFiles++
                                if (file.nameCount > rootNameCount + 1) {
                                    val subFolder = file.getName(rootNameCount).toString()
                                    val mediaType = typeByFolderName[subFolder]
                                    if (mediaType != null) {
                                        typeBytes[mediaType] = (typeBytes[mediaType] ?: 0L) + len
                                    }
                                }
                            }
                            return FileVisitResult.CONTINUE
                        }

                        override fun visitFileFailed(
                            file: Path,
                            exc: java.io.IOException?,
                        ): FileVisitResult = FileVisitResult.CONTINUE
                    },
                )
            }
        } else {
            val stack = ArrayDeque<Pair<File, MediaType?>>()
            systemDir.listFiles()?.forEach { child ->
                if (child.isDirectory) {
                    stack.addLast(child to typeByFolderName[child.name])
                } else if (child.isFile && !NomediaManager.isNomediaFile(child)) {
                    sysBytes += child.length()
                    sysFiles++
                }
            }
            while (stack.isNotEmpty()) {
                val (dir, mediaType) = stack.removeLast()
                val entries = dir.listFiles() ?: continue
                for (entry in entries) {
                    if (entry.isDirectory) {
                        stack.addLast(entry to mediaType)
                    } else if (entry.isFile && !NomediaManager.isNomediaFile(entry)) {
                        val len = entry.length()
                        sysBytes += len
                        sysFiles++
                        if (mediaType != null) {
                            typeBytes[mediaType] = (typeBytes[mediaType] ?: 0L) + len
                        }
                    }
                }
            }
        }

        return SystemScanResult(
            systemName = systemDir.name,
            totalBytes = sysBytes,
            fileCount = sysFiles,
            typeBytes = typeBytes,
        )
    }

    private fun aggregateStats(
        initialBytes: Long,
        initialCount: Int,
        systemResults: List<SystemScanResult>,
    ): MediaStorageStats {
        var totalBytes = initialBytes
        var fileCount = initialCount
        val perSystem = linkedMapOf<String, Long>()
        val perSystemType = linkedMapOf<String, Map<MediaType, Long>>()
        val perType = linkedMapOf<MediaType, Long>()

        for (sys in systemResults) {
            totalBytes += sys.totalBytes
            fileCount += sys.fileCount
            if (sys.totalBytes > 0L) {
                perSystem[sys.systemName] = sys.totalBytes
                if (sys.typeBytes.isNotEmpty()) {
                    perSystemType[sys.systemName] =
                        sys.typeBytes.entries
                            .sortedByDescending { it.value }
                            .associate { it.key to it.value }
                    sys.typeBytes.forEach { (type, bytes) ->
                        perType[type] = (perType[type] ?: 0L) + bytes
                    }
                }
            }
        }

        val sortedPerSystem =
            perSystem.entries
                .sortedByDescending { it.value }
                .associate { it.key to it.value }

        return MediaStorageStats(
            totalBytes = totalBytes,
            fileCount = fileCount,
            perSystemBytes = sortedPerSystem,
            perSystemTypeBytes = perSystemType,
            perTypeBytes = perType.entries.sortedByDescending { it.value }.associate { it.key to it.value },
        )
    }

    fun clearMediaType(systemId: String?, type: MediaType): Boolean {
        val mediaRoot = rootMediaDir
        if (!mediaRoot.exists()) return true
        val systemDirs = if (systemId != null) {
            listOf(File(mediaRoot, sanitizeFilename(systemId.lowercase())))
        } else {
            mediaRoot.listFiles()?.filter { it.isDirectory }.orEmpty()
        }
        var allDeleted = true
        systemDirs.forEach { systemDir ->
            val typeDir = File(systemDir, type.folderName)
            if (typeDir.exists() && !typeDir.deleteRecursively()) {
                allDeleted = false
            }
        }
        return allDeleted
    }

    fun clearAllMedia(): Boolean {
        val mediaRoot = rootMediaDir
        if (!mediaRoot.exists()) return true
        var allDeleted = true
        mediaRoot.listFiles()?.forEach { child ->
            if (NomediaManager.isNomediaFile(child)) return@forEach
            if (!child.deleteRecursively()) {
                allDeleted = false
            }
        }
        NomediaManager.ensureNomediaInDirectory(mediaRoot)
        return allDeleted
    }

    suspend fun clearAllMediaAsync(): Boolean =
        withContext(Dispatchers.IO) {
            val mediaRoot = rootMediaDir
            if (!mediaRoot.exists()) return@withContext true
            val targets = mediaRoot.listFiles()?.filter { !NomediaManager.isNomediaFile(it) }.orEmpty()
            val allDeleted =
                coroutineScope {
                    targets.map { child ->
                        async(Dispatchers.IO) { child.deleteRecursively() }
                    }.awaitAll().all { it }
                }
            NomediaManager.ensureNomediaInDirectory(mediaRoot)
            allDeleted
        }

    fun clearSystemMedia(systemId: String): Boolean {
        val cleanSystem = sanitizeFilename(systemId.lowercase())
        val systemDir = File(rootMediaDir, cleanSystem)
        return !systemDir.exists() || systemDir.deleteRecursively()
    }

    companion object {
        internal fun sanitizeFilename(name: String): String {
            return name.replace(Regex("[^a-zA-Z0-9._\\-()]"), "_")
                .replace(Regex("_+"), "_")
                .trim('_')
        }

        internal fun deleteMediaFilesForGame(
            rootMediaDir: File,
            systemId: String,
            romBasename: String,
        ) {
            val cleanSystem = sanitizeFilename(systemId.lowercase())
            val systemDir = File(rootMediaDir, cleanSystem)
            if (!systemDir.exists()) return
            val cleanRom = sanitizeFilename(romBasename)

            MediaType.values().forEach { type ->
                val categoryDir = File(systemDir, type.folderName)
                if (!categoryDir.exists()) return@forEach

                when (type) {
                    MediaType.SCREENSHOTS, MediaType.TITLES -> {
                        val romDir = File(categoryDir, cleanRom)
                        if (romDir.exists()) {
                            romDir.deleteRecursively()
                        }
                    }
                    MediaType.MANUALS -> {
                        val manualPrefix = "${cleanRom}_"
                        categoryDir.listFiles()?.forEach { file ->
                            val regionSuffix =
                                if (file.name.startsWith(manualPrefix) && file.name.endsWith(".pdf", ignoreCase = true)) {
                                    file.name.substring(manualPrefix.length, file.name.length - 4)
                                } else {
                                    null
                                }
                            val matchesManual = !regionSuffix.isNullOrEmpty() && !regionSuffix.contains('_')
                            val matchesExact = file.name == cleanRom || file.name.startsWith("$cleanRom.")
                            if (file.isFile && (matchesExact || matchesManual)) {
                                file.delete()
                            }
                        }
                    }
                    else -> {
                        categoryDir.listFiles()?.forEach { file ->
                            if (file.isFile && (file.name == cleanRom || file.name.startsWith("$cleanRom."))) {
                                file.delete()
                            }
                        }
                    }
                }
            }
        }
    }
}
