package com.swordfish.lemuroid.lib.scraper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.storage.NomediaManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt
import kotlin.random.Random
import timber.log.Timber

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
    private fun isHttpUrl(url: String): Boolean =
        url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)

    private fun isTempMediaFile(fileName: String?): Boolean =
        fileName?.endsWith(".tmp", ignoreCase = true) == true

    private suspend fun downloadBytesWithRetry(url: String): ByteArray? {
        if (!isHttpUrl(url)) return null
        val request =
            runCatching {
                Request.Builder()
                    .url(url)
                    .header("User-Agent", "AlphaLemuroid")
                    .build()
            }.getOrNull() ?: return null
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
                        Timber.w("Media download HTTP %d from %s", response.code, request.url.host)
                        return null
                    } else {
                        val retryAfterSec = response.header("Retry-After")?.toLongOrNull()
                        retryDelayMs = retryAfterSec?.times(1000L)?.coerceIn(400L, 5000L)
                            ?: (700L * (attempt + 1) + Random.nextLong(100L, 350L))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (attempt == 2) {
                    Timber.w("Media download failed from %s: %s", request.url.host, t.javaClass.simpleName)
                    return null
                }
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

    fun findExistingMediaFile(
        systemId: String,
        type: MediaType,
        romBasename: String,
        index: Int? = null,
    ): File? {
        val baseFile =
            getTargetFile(
                systemId = systemId,
                type = type,
                romBasename = romBasename,
                index = index,
                extension = if (type == MediaType.VIDEOS) "mp4" else "webp",
            )
        if (baseFile.exists() && baseFile.length() > 0L) return baseFile
        if (type == MediaType.VIDEOS) return null
        val pngFile = File(baseFile.parentFile, "${baseFile.nameWithoutExtension}.png")
        if (pngFile.exists() && pngFile.length() > 0L) return pngFile
        val jpgFile = File(baseFile.parentFile, "${baseFile.nameWithoutExtension}.jpg")
        if (jpgFile.exists() && jpgFile.length() > 0L) return jpgFile
        return null
    }

    data class ScrapedMediaBundle(
        val boxArtUri: String?,
        val backBoxArtUri: String?,
        val bannerUri: String?,
        val logoUri: String?,
        val screenshotUris: List<String>,
        val videoUri: String?,
    )

    private fun mediaCacheKey(type: MediaType, url: String): String = "${type.name}|$url"

    suspend fun saveOrDownloadMedia(
        url: String,
        systemId: String,
        type: MediaType,
        romBasename: String,
        downloadedUrlMap: MutableMap<String, File>,
        index: Int? = null,
        overwrite: Boolean = false,
        quality: MediaQuality = MediaQuality.DEFAULT,
        compressionPercent: Int? = null,
        downscaleByPercent: Boolean = false,
    ): File? =
        saveMediaFromCandidates(
            candidates = listOf(url),
            systemId = systemId,
            type = type,
            romBasename = romBasename,
            downloadedUrlMap = downloadedUrlMap,
            index = index,
            overwrite = overwrite,
            quality = quality,
            compressionPercent = compressionPercent,
            downscaleByPercent = downscaleByPercent,
        )

    suspend fun saveMediaFromCandidates(
        candidates: List<String>,
        systemId: String,
        type: MediaType,
        romBasename: String,
        downloadedUrlMap: MutableMap<String, File>,
        index: Int? = null,
        overwrite: Boolean = false,
        quality: MediaQuality = MediaQuality.DEFAULT,
        compressionPercent: Int? = null,
        downscaleByPercent: Boolean = false,
        sharedDownloadCache: ConcurrentHashMap<String, Deferred<ByteArray?>>? = null,
        sharedDownloadScope: CoroutineScope? = null,
    ): File? = withContext(Dispatchers.IO) {
        val validCandidates = candidates.filter { it.isNotBlank() }.distinct()
        if (validCandidates.isEmpty()) return@withContext null

        for (candidateUrl in validCandidates) {
            downloadedUrlMap[mediaCacheKey(type, candidateUrl)]?.let { existingFile ->
                if (existingFile.exists() && existingFile.length() > 0L) {
                    return@withContext existingFile
                }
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

        if (!overwrite) {
            findExistingMediaFile(systemId, type, romBasename, index)?.let { existing ->
                downloadedUrlMap[mediaCacheKey(type, validCandidates.first())] = existing
                return@withContext existing
            }
        }

        for (candidateUrl in validCandidates) {
            val downloadedBytes = fetchCandidateBytes(candidateUrl, sharedDownloadCache, sharedDownloadScope) ?: continue
            if (downloadedBytes.isEmpty()) continue

            val finalFile =
                if (isVideo) {
                    saveBytesAtomically(downloadedBytes, targetFile)
                } else {
                    saveImageWithQuality(
                        rawBytes = downloadedBytes,
                        targetWebpFile = targetFile,
                        quality = quality,
                        type = type,
                        compressionPercent = compressionPercent,
                        downscaleByPercent = downscaleByPercent,
                    )
                }

            if (finalFile != null && finalFile.exists() && finalFile.length() > 0L) {
                if (overwrite && !isVideo) {
                    cleanUpSiblingExtensions(finalFile)
                }
                downloadedUrlMap[mediaCacheKey(type, candidateUrl)] = finalFile
                return@withContext finalFile
            }
        }

        null
    }

    suspend fun resolveAndDownloadImage(
        type: MediaType,
        igdbImageUrl: String?,
        screenScraperImageUrl: String?,
        fallbackRemoteUrl: String?,
        preferIgdb: Boolean,
        quality: MediaQuality,
        systemId: String,
        romBasename: String,
        downloadedUrlMap: MutableMap<String, File>,
        overwrite: Boolean = false,
        boxArtFormat: String = "2D",
        compressionPercent: Int? = null,
        downscaleByPercent: Boolean = false,
        sharedDownloadCache: ConcurrentHashMap<String, Deferred<ByteArray?>>? = null,
        sharedDownloadScope: CoroutineScope? = null,
        keepPreferredSource: Boolean = false,
    ): String? = withContext(Dispatchers.IO) {
        if (!overwrite) {
            findExistingMediaFile(systemId, type, romBasename)?.let { existing ->
                return@withContext toFileUri(existing)
            }
        }

        val target = qualityTargetForType(type)
        val igdbCandidates = AlphaLemuroidClient.buildIgdbImageCandidates(igdbImageUrl, quality, target)
        val ssCandidates = listOfNotNull(screenScraperImageUrl?.takeIf { it.isNotBlank() })
        val remoteFallback = fallbackRemoteUrl?.takeIf { it.isNotBlank() && !it.startsWith("file://") }

        val distinctPrimary = (if (preferIgdb) igdbCandidates else ssCandidates).filter { it.isNotBlank() }.distinct()
        val distinctSecondary =
            ((if (preferIgdb) ssCandidates else igdbCandidates) + listOfNotNull(remoteFallback))
                .filter { it.isNotBlank() && it !in distinctPrimary }
                .distinct()

        val targetBase =
            getTargetFile(
                systemId = systemId,
                type = type,
                romBasename = romBasename,
                extension = "webp",
            )

        val primaryIsScreenScraper = !preferIgdb && ssCandidates.isNotEmpty()
        val primary = downloadFirstValidCandidate(distinctPrimary, sharedDownloadCache, sharedDownloadScope)
        val shouldTrySecondary =
            !(keepPreferredSource && primary != null) &&
                shouldTrySecondaryImage(
                    type = type,
                    primaryWidth = primary?.width,
                    primaryHeight = primary?.height,
                    hasSecondary = distinctSecondary.isNotEmpty(),
                    quality = quality,
                    primaryIsScreenScraper = primaryIsScreenScraper,
                    boxArtFormat = boxArtFormat,
                )

        val secondary =
            if (shouldTrySecondary) {
                downloadFirstValidCandidate(distinctSecondary, sharedDownloadCache, sharedDownloadScope)
            } else {
                null
            }

        val winner = selectHigherResolutionCandidate(primary, secondary)
        if (winner != null) {
            val savedFile =
                saveImageWithQuality(
                    rawBytes = winner.bytes,
                    targetWebpFile = targetBase,
                    quality = quality,
                    type = type,
                    compressionPercent = compressionPercent,
                    downscaleByPercent = downscaleByPercent,
                )
            if (savedFile != null && savedFile.exists() && savedFile.length() > 0L) {
                if (overwrite) {
                    cleanUpSiblingExtensions(savedFile)
                }
                downloadedUrlMap[mediaCacheKey(type, winner.url)] = savedFile
                return@withContext toFileUri(savedFile)
            }
        }

        if (overwrite) {
            null
        } else {
            distinctPrimary.firstOrNull() ?: distinctSecondary.firstOrNull() ?: fallbackRemoteUrl
        }
    }

    suspend fun downloadScrapedMediaBundle(
        systemId: String,
        romBasename: String,
        downloadedUrlMap: MutableMap<String, File>,
        overwrite: Boolean,
        preferIgdb: Boolean,
        boxArtFormat: String,
        qualityConfig: MediaQualityConfig,
        mediaSources: Set<String>,
        screenScraperData: ScrapedGameData?,
        alphaLemuroidData: AlphaLemuroidMetadata?,
        screenshotUrls: List<String>,
        fallbackCoverUrl: String?,
        existingBanner: String?,
        existingLogo: String?,
        existingVideo: String?,
        maxConcurrentDownloads: Int = 5,
    ): ScrapedMediaBundle = coroutineScope {
        val shouldDownloadBanner = mediaSources.contains("banner")
        val shouldDownloadFanart = mediaSources.contains("fanart")
        val shouldDownloadVideo = mediaSources.contains("video")
        val mediaSemaphore = Semaphore(maxConcurrentDownloads)
        val sharedDownloadCache = ConcurrentHashMap<String, Deferred<ByteArray?>>()
        val rawLogoUrl =
            if (shouldDownloadBanner || shouldDownloadFanart) {
                screenScraperData?.logoUrl ?: alphaLemuroidData?.logoUrl
            } else {
                null
            }
        val rawVideoUrl = if (shouldDownloadVideo) screenScraperData?.videoUrl else null
        val downscaleByPercent = qualityConfig.advancedDownscaleResolution
        val isJavaGame = systemId == SystemID.J2ME.dbname

        val boxArtDeferred = async {
            mediaSemaphore.withPermit {
                resolveAndDownloadImage(
                    type = MediaType.BOXART,
                    igdbImageUrl = alphaLemuroidData?.coverUrl,
                    screenScraperImageUrl = screenScraperData?.boxArtFrontUrl,
                    fallbackRemoteUrl = fallbackCoverUrl,
                    preferIgdb = preferIgdb || isJavaGame,
                    quality = qualityConfig.downloadQualityFor(MediaQualityTarget.BOX_ART),
                    systemId = systemId,
                    romBasename = romBasename,
                    downloadedUrlMap = downloadedUrlMap,
                    overwrite = overwrite,
                    boxArtFormat = boxArtFormat,
                    compressionPercent = qualityConfig.compressionPercentFor(MediaQualityTarget.BOX_ART),
                    downscaleByPercent = downscaleByPercent,
                    sharedDownloadCache = sharedDownloadCache,
                    sharedDownloadScope = this@coroutineScope,
                    keepPreferredSource = isJavaGame,
                )
            }
        }

        val bannerDeferred = async {
            if (shouldDownloadBanner) {
                mediaSemaphore.withPermit {
                    resolveAndDownloadImage(
                        type = MediaType.BANNERS,
                        igdbImageUrl = alphaLemuroidData?.artworks?.firstOrNull(),
                        screenScraperImageUrl = screenScraperData?.bannerUrl,
                        fallbackRemoteUrl = existingBanner,
                        preferIgdb = preferIgdb,
                        quality = qualityConfig.downloadQualityFor(MediaQualityTarget.BANNER),
                        systemId = systemId,
                        romBasename = romBasename,
                        downloadedUrlMap = downloadedUrlMap,
                        overwrite = overwrite,
                        compressionPercent = qualityConfig.compressionPercentFor(MediaQualityTarget.BANNER),
                        downscaleByPercent = downscaleByPercent,
                        sharedDownloadCache = sharedDownloadCache,
                        sharedDownloadScope = this@coroutineScope,
                    )
                } ?: existingBanner
            } else {
                existingBanner
            }
        }

        val fanartDeferred = async {
            if (shouldDownloadFanart) {
                mediaSemaphore.withPermit {
                    resolveAndDownloadImage(
                        type = MediaType.FANART,
                        igdbImageUrl =
                            alphaLemuroidData?.artworks?.getOrNull(1)
                                ?: alphaLemuroidData?.artworks?.firstOrNull(),
                        screenScraperImageUrl = screenScraperData?.bannerUrl,
                        fallbackRemoteUrl = null,
                        preferIgdb = preferIgdb,
                        quality = qualityConfig.downloadQualityFor(MediaQualityTarget.FANART),
                        systemId = systemId,
                        romBasename = romBasename,
                        downloadedUrlMap = downloadedUrlMap,
                        overwrite = overwrite,
                        compressionPercent = qualityConfig.compressionPercentFor(MediaQualityTarget.FANART),
                        downscaleByPercent = downscaleByPercent,
                        sharedDownloadCache = sharedDownloadCache,
                        sharedDownloadScope = this@coroutineScope,
                    )
                }
            } else {
                null
            }
        }

        val logoDeferred = async {
            if (shouldDownloadBanner || shouldDownloadFanart) {
                val local = rawLogoUrl?.let {
                    mediaSemaphore.withPermit {
                        saveOrDownloadMedia(
                            url = it,
                            systemId = systemId,
                            type = MediaType.LOGOS,
                            romBasename = romBasename,
                            downloadedUrlMap = downloadedUrlMap,
                            overwrite = overwrite,
                            quality = qualityConfig.downloadQualityFor(MediaQualityTarget.LOGO),
                            compressionPercent = qualityConfig.compressionPercentFor(MediaQualityTarget.LOGO),
                            downscaleByPercent = downscaleByPercent,
                        )
                    }
                }
                toFileUri(local) ?: existingLogo ?: rawLogoUrl
            } else {
                existingLogo
            }
        }

        val screenshotsDeferred = async {
            downloadAndDeduplicateScreenshots(
                screenshotUrls = screenshotUrls,
                systemId = systemId,
                romBasename = romBasename,
                downloadedUrlMap = downloadedUrlMap,
                overwrite = overwrite,
                qualityConfig = qualityConfig,
                mediaSemaphore = mediaSemaphore,
                sharedDownloadCache = sharedDownloadCache,
                sharedDownloadScope = this@coroutineScope,
            )
        }

        val videoDeferred = async {
            if (shouldDownloadVideo) {
                val local = rawVideoUrl?.takeIf { it.isNotBlank() }?.let {
                    mediaSemaphore.withPermit {
                        saveOrDownloadMedia(
                            url = it,
                            systemId = systemId,
                            type = MediaType.VIDEOS,
                            romBasename = romBasename,
                            downloadedUrlMap = downloadedUrlMap,
                            overwrite = overwrite,
                            quality = qualityConfig.downloadQualityFor(MediaQualityTarget.VIDEO),
                        )
                    }
                }
                toFileUri(local) ?: existingVideo ?: rawVideoUrl
            } else {
                existingVideo
            }
        }

        fanartDeferred.await()
        ScrapedMediaBundle(
            boxArtUri = boxArtDeferred.await(),
            backBoxArtUri = null,
            bannerUri = bannerDeferred.await(),
            logoUri = logoDeferred.await(),
            screenshotUris = screenshotsDeferred.await(),
            videoUri = videoDeferred.await(),
        )
    }

    private suspend fun fetchCandidateBytes(
        url: String,
        sharedDownloadCache: ConcurrentHashMap<String, Deferred<ByteArray?>>?,
        sharedDownloadScope: CoroutineScope? = null,
    ): ByteArray? {
        if (sharedDownloadCache == null || sharedDownloadScope == null) {
            return downloadBytesWithRetry(url)
        }
        val deferred =
            sharedDownloadCache.computeIfAbsent(url) {
                sharedDownloadScope.async(Dispatchers.IO) {
                    downloadBytesWithRetry(url)
                }
            }
        return deferred.await()
    }

    private data class FetchedScreenshot(
        val type: MediaType,
        val candidates: List<String>,
        val matchedUrl: String?,
        val bytes: ByteArray?,
        val existingFile: File?,
        val dHash: Long?,
        val quality: MediaQuality,
        val compressionPercent: Int?,
    )

    private suspend fun downloadAndDeduplicateScreenshots(
        screenshotUrls: List<String>,
        systemId: String,
        romBasename: String,
        downloadedUrlMap: MutableMap<String, File>,
        overwrite: Boolean,
        qualityConfig: MediaQualityConfig,
        mediaSemaphore: Semaphore,
        sharedDownloadCache: ConcurrentHashMap<String, Deferred<ByteArray?>>,
        sharedDownloadScope: CoroutineScope,
    ): List<String> = coroutineScope {
        if (screenshotUrls.isEmpty()) return@coroutineScope emptyList()

        var nextSsSlot = 0
        var nextTitleSlot = 0
        val indexedInputs =
            screenshotUrls.map { shotUrl ->
                val isTitle =
                    shotUrl.contains("sstitle", ignoreCase = true) ||
                        shotUrl.contains("title", ignoreCase = true)
                val type = if (isTitle) MediaType.TITLES else MediaType.SCREENSHOTS
                val slot = if (isTitle) ++nextTitleSlot else ++nextSsSlot
                Triple(shotUrl, type, slot)
            }

        suspend fun fetchOne(
            shotUrl: String,
            type: MediaType,
            initialSlot: Int,
        ): FetchedScreenshot {
            val target = qualityTargetForType(type)
            val quality = qualityConfig.downloadQualityFor(target)
            val compressionPercent = qualityConfig.compressionPercentFor(target)
            val candidates = AlphaLemuroidClient.buildIgdbImageCandidates(shotUrl, quality, target)
            val validCandidates = candidates.filter { it.isNotBlank() }.distinct()

            if (!overwrite) {
                val cachedFile =
                    validCandidates.firstNotNullOfOrNull { candidateUrl ->
                        downloadedUrlMap[mediaCacheKey(type, candidateUrl)]?.takeIf {
                            it.exists() && it.length() > 0L
                        }
                    }
                if (cachedFile != null) {
                    val hash = runCatching { computeImageDHash(cachedFile.readBytes()) }.getOrNull()
                    return FetchedScreenshot(
                        type = type,
                        candidates = validCandidates,
                        matchedUrl = validCandidates.firstOrNull(),
                        bytes = null,
                        existingFile = cachedFile,
                        dHash = hash,
                        quality = quality,
                        compressionPercent = compressionPercent,
                    )
                }

                val existing = findExistingMediaFile(systemId, type, romBasename, initialSlot)
                if (existing != null) {
                    val hash = runCatching { computeImageDHash(existing.readBytes()) }.getOrNull()
                    return FetchedScreenshot(
                        type = type,
                        candidates = validCandidates,
                        matchedUrl = validCandidates.firstOrNull(),
                        bytes = null,
                        existingFile = existing,
                        dHash = hash,
                        quality = quality,
                        compressionPercent = compressionPercent,
                    )
                }
            }

            val downloaded =
                mediaSemaphore.withPermit {
                    downloadFirstValidCandidate(validCandidates, sharedDownloadCache, sharedDownloadScope)
                }
            val hash = downloaded?.bytes?.let { computeImageDHash(it) }
            return FetchedScreenshot(
                type = type,
                candidates = validCandidates,
                matchedUrl = downloaded?.url,
                bytes = downloaded?.bytes,
                existingFile = null,
                dHash = hash,
                quality = quality,
                compressionPercent = compressionPercent,
            )
        }

        val maxSavedScreenshots = 12
        val maxSavedTitles = 4
        val gameplayInputs = indexedInputs.filter { it.second == MediaType.SCREENSHOTS }
        val titleInputs = indexedInputs.filter { it.second == MediaType.TITLES }

        val wave1Titles = titleInputs.take(maxSavedTitles)
        val wave1GameplayCount = (maxSavedScreenshots - wave1Titles.size).coerceAtLeast(0)
        val wave1Gameplay = gameplayInputs.take(wave1GameplayCount)

        val fetchedWave1 =
            (wave1Gameplay + wave1Titles).map { (shotUrl, type, slot) ->
                async { fetchOne(shotUrl, type, slot) }
            }.awaitAll()

        val seenHashes = mutableListOf<Long>()
        val uniqueItems = mutableListOf<FetchedScreenshot>()

        fun acceptFetched(items: List<FetchedScreenshot>) {
            for (item in items) {
                val hash = item.dHash
                if (hash != null && seenHashes.any { hammingDistance(it, hash) <= DHASH_HAMMING_THRESHOLD }) {
                    continue
                }
                if (hash != null) {
                    seenHashes.add(hash)
                }
                uniqueItems.add(item)
            }
        }

        acceptFetched(fetchedWave1)

        val wave1ValidTitles = uniqueItems.count { it.type == MediaType.TITLES && (it.bytes != null || it.existingFile != null) }
        val wave1ValidGameplay = uniqueItems.count { it.type == MediaType.SCREENSHOTS && (it.bytes != null || it.existingFile != null) }
        val spareTitles = titleInputs.drop(wave1Titles.size)
        val spareGameplay = gameplayInputs.drop(wave1Gameplay.size)
        val neededTitles = (maxSavedTitles - wave1ValidTitles).coerceAtLeast(0)
        val projectedTitleCount = minOf(maxSavedTitles, wave1ValidTitles + spareTitles.take(neededTitles).size)
        val neededGameplay = ((maxSavedScreenshots - projectedTitleCount) - wave1ValidGameplay).coerceAtLeast(0)

        val wave2Gameplay = if (neededGameplay > 0) spareGameplay.take(neededGameplay + 2) else emptyList()
        val wave2Titles = if (neededTitles > 0) spareTitles.take(neededTitles + 1) else emptyList()
        val wave2Inputs = wave2Gameplay + wave2Titles
        if (wave2Inputs.isNotEmpty()) {
            val fetchedWave2 =
                wave2Inputs.map { (shotUrl, type, slot) ->
                    async { fetchOne(shotUrl, type, slot) }
                }.awaitAll()
            acceptFetched(fetchedWave2)
        }

        val resolvedUnique = uniqueItems.filter { it.bytes != null || it.existingFile != null }
        val cappedTitles = resolvedUnique.filter { it.type == MediaType.TITLES }.take(maxSavedTitles)
        val cappedGameplay = resolvedUnique.filter { it.type == MediaType.SCREENSHOTS }
            .take((maxSavedScreenshots - cappedTitles.size).coerceAtLeast(0))
        val finalItems = cappedGameplay + cappedTitles
        if (finalItems.isEmpty()) return@coroutineScope emptyList()

        if (overwrite) {
            val hasScreenshots = finalItems.any { it.type == MediaType.SCREENSHOTS && (it.bytes != null || it.existingFile != null) }
            val hasTitles = finalItems.any { it.type == MediaType.TITLES && (it.bytes != null || it.existingFile != null) }
            if (hasScreenshots) {
                clearRomMediaDir(systemId, MediaType.SCREENSHOTS, romBasename)
            }
            if (hasTitles) {
                clearRomMediaDir(systemId, MediaType.TITLES, romBasename)
            }
        }

        val usedSsSlots = mutableSetOf<Int>()
        val usedTitleSlots = mutableSetOf<Int>()
        if (!overwrite) {
            finalItems.forEach { item ->
                val existing = item.existingFile ?: return@forEach
                val prefix = if (item.type == MediaType.TITLES) "title_" else "ss_"
                val name = existing.nameWithoutExtension
                if (name.startsWith(prefix)) {
                    name.substring(prefix.length).toIntOrNull()?.let { slot ->
                        if (item.type == MediaType.TITLES) usedTitleSlots.add(slot) else usedSsSlots.add(slot)
                    }
                }
            }
        }

        var ssIndex = 0
        var titleIndex = 0
        val downscale = qualityConfig.advancedDownscaleResolution
        finalItems.mapNotNull { item ->
            val existing = item.existingFile
            if (existing != null && !overwrite) {
                item.matchedUrl?.let { downloadedUrlMap[mediaCacheKey(item.type, it)] = existing }
                return@mapNotNull toFileUri(existing)
            }
            val slotIndex =
                if (item.type == MediaType.TITLES) {
                    do {
                        ++titleIndex
                    } while (!usedTitleSlots.add(titleIndex))
                    titleIndex
                } else {
                    do {
                        ++ssIndex
                    } while (!usedSsSlots.add(ssIndex))
                    ssIndex
                }
            val bytes = item.bytes ?: existing?.takeIf { it.exists() }?.let { runCatching { it.readBytes() }.getOrNull() }
            if (bytes != null) {
                val targetFile =
                    getTargetFile(
                        systemId = systemId,
                        type = item.type,
                        romBasename = romBasename,
                        index = slotIndex,
                        extension = "webp",
                    )
                val saved =
                    saveImageWithQuality(
                        rawBytes = bytes,
                        targetWebpFile = targetFile,
                        quality = item.quality,
                        type = item.type,
                        compressionPercent = item.compressionPercent,
                        downscaleByPercent = downscale,
                    )
                if (saved != null && saved.exists() && saved.length() > 0L) {
                    if (overwrite) {
                        cleanUpSiblingExtensions(saved)
                    }
                    item.matchedUrl?.let { downloadedUrlMap[mediaCacheKey(item.type, it)] = saved }
                    return@mapNotNull toFileUri(saved)
                }
            }
            null
        }
    }

    private fun clearRomMediaDir(
        systemId: String,
        type: MediaType,
        romBasename: String,
    ) {
        val dir = File(getCategoryDir(systemId, type), sanitizeFilename(romBasename))
        if (dir.exists()) {
            dir.listFiles()?.forEach { file ->
                if (file.isFile && !NomediaManager.isNomediaFile(file)) {
                    file.delete()
                }
            }
        }
    }

    private data class DownloadedImageCandidate(
        val url: String,
        val bytes: ByteArray,
        val width: Int,
        val height: Int,
    ) {
        val pixelArea: Long
            get() = width.toLong() * height.toLong()
    }

    private suspend fun downloadFirstValidCandidate(
        candidates: List<String>,
        sharedDownloadCache: ConcurrentHashMap<String, Deferred<ByteArray?>>? = null,
        sharedDownloadScope: CoroutineScope? = null,
    ): DownloadedImageCandidate? {
        for (candidateUrl in candidates) {
            val bytes = fetchCandidateBytes(candidateUrl, sharedDownloadCache, sharedDownloadScope) ?: continue
            if (bytes.isEmpty()) continue
            val bounds = decodeImageBounds(bytes)
            if (bounds != null && bounds.first > 0 && bounds.second > 0) {
                return DownloadedImageCandidate(candidateUrl, bytes, bounds.first, bounds.second)
            }
        }
        return null
    }

    private fun selectHigherResolutionCandidate(
        primary: DownloadedImageCandidate?,
        secondary: DownloadedImageCandidate?,
    ): DownloadedImageCandidate? {
        if (primary == null) return secondary
        if (secondary == null) return primary
        return if (secondary.pixelArea > primary.pixelArea) secondary else primary
    }

    private fun cleanUpSiblingExtensions(savedFile: File) {
        val parent = savedFile.parentFile ?: return
        val baseName = savedFile.nameWithoutExtension
        listOf("webp", "png", "jpg").forEach { ext ->
            val candidate = File(parent, "$baseName.$ext")
            if (candidate != savedFile && candidate.exists()) {
                candidate.delete()
            }
        }
    }

    private fun decodeImageBounds(bytes: ByteArray): Pair<Int, Int>? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) }
        return if (opts.outWidth > 0 && opts.outHeight > 0) {
            opts.outWidth to opts.outHeight
        } else {
            null
        }
    }

    private fun computeInSampleSize(
        width: Int,
        height: Int,
        maxDimension: Int,
    ): Int {
        var inSampleSize = 1
        while (maxOf(width / (inSampleSize * 2), height / (inSampleSize * 2)) >= maxDimension) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun saveImageWithQuality(
        rawBytes: ByteArray,
        targetWebpFile: File,
        quality: MediaQuality,
        type: MediaType,
        compressionPercent: Int? = null,
        downscaleByPercent: Boolean = false,
    ): File? {
        val detectedExt = detectImageExtension(rawBytes)
        val bounds = decodeImageBounds(rawBytes)
        if (detectedExt == null && bounds == null) {
            return null
        }

        val keepNative =
            if (compressionPercent != null) {
                MediaQuality.clampPercent(compressionPercent) >= MediaQuality.MAX_ADVANCED_PERCENT
            } else {
                shouldKeepNativeBytes(type, quality)
            }
        if (keepNative && detectedExt != null) {
            val nativeFile = File(targetWebpFile.parentFile, "${targetWebpFile.nameWithoutExtension}.$detectedExt")
            return saveBytesAtomically(rawBytes, nativeFile)
        }

        val maxDim =
            if (compressionPercent != null && bounds != null) {
                advancedTargetDimensionPx(bounds.first, bounds.second, compressionPercent, downscaleByPercent)
            } else {
                maxSavedDimensionPx(type, quality)
            }
        val reencodeQ = compressionPercent?.let { MediaQuality.clampPercent(it) } ?: reencodeQualityFor(quality)
        if (compressionPercent == null &&
            detectedExt == "webp" &&
            bounds != null &&
            (maxDim == null || maxOf(bounds.first, bounds.second) <= maxDim)
        ) {
            return saveBytesAtomically(rawBytes, targetWebpFile)
        }

        val decodeOpts = BitmapFactory.Options()
        if (bounds != null && maxDim != null && maxOf(bounds.first, bounds.second) > maxDim * 2) {
            decodeOpts.inSampleSize = computeInSampleSize(bounds.first, bounds.second, maxDim)
        }
        val decoded =
            runCatching {
                BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            }.getOrNull() ?: return null

        val working =
            try {
                if (maxDim != null && maxOf(decoded.width, decoded.height) > maxDim) {
                    val scale = maxDim.toFloat() / maxOf(decoded.width, decoded.height).toFloat()
                    val scaledW = (decoded.width * scale).toInt().coerceAtLeast(1)
                    val scaledH = (decoded.height * scale).toInt().coerceAtLeast(1)
                    Bitmap.createScaledBitmap(decoded, scaledW, scaledH, true).also {
                        if (it != decoded) decoded.recycle()
                    }
                } else {
                    decoded
                }
            } catch (t: Throwable) {
                decoded.recycle()
                return null
            }

        val webpBytes =
            try {
                ByteArrayOutputStream().use { stream ->
                    val format =
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            Bitmap.CompressFormat.WEBP_LOSSY
                        } else {
                            @Suppress("DEPRECATION")
                            Bitmap.CompressFormat.WEBP
                        }
                    if (working.compress(format, reencodeQ, stream)) stream.toByteArray() else null
                }
            } finally {
                working.recycle()
            }

        return if (webpBytes != null && webpBytes.isNotEmpty()) {
            saveBytesAtomically(webpBytes, targetWebpFile)
        } else if (detectedExt != null) {
            val fallbackFile = File(targetWebpFile.parentFile, "${targetWebpFile.nameWithoutExtension}.$detectedExt")
            saveBytesAtomically(rawBytes, fallbackFile)
        } else {
            null
        }
    }

    private fun saveBytesAtomically(bytes: ByteArray, destination: File): File? {
        destination.parentFile?.mkdirs()
        val tempFile = File(destination.parentFile, "${destination.name}.${Thread.currentThread().id}.${System.nanoTime()}.tmp")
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
            Timber.e(e, "Failed saving media file %s", destination.name)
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
        // Ignore old Libretro thumbnail URLs so they get replaced cleanly instead of blocking ScreenScraper/IGDB.
        if (com.swordfish.lemuroid.lib.library.db.entity.Game.isLibretroThumbnailUrl(uriString)) {
            return false
        }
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
                } else if (child.isFile && !isTempMediaFile(child.name)) {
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
                            scanSystemDirSinglePass(systemDir) { coroutineContext.isActive }
                        }
                    }.awaitAll()
                }
            aggregateStats(rootFileStats.first, rootFileStats.second, systemResults)
        }

    private fun scanRootEntries(children: Array<out File>): Pair<Long, Int> {
        var rootBytes = 0L
        var rootCount = 0
        for (child in children) {
            if (!child.isDirectory && child.isFile && !NomediaManager.isNomediaFile(child) && !isTempMediaFile(child.name)) {
                rootBytes += child.length()
                rootCount++
            }
        }
        return rootBytes to rootCount
    }

    private fun scanSystemDirSinglePass(
        systemDir: File,
        isStillActive: () -> Boolean = { true },
    ): SystemScanResult {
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
                        override fun preVisitDirectory(
                            dir: Path,
                            attrs: BasicFileAttributes,
                        ): FileVisitResult =
                            if (isStillActive()) FileVisitResult.CONTINUE else FileVisitResult.TERMINATE

                        override fun visitFile(
                            file: Path,
                            attrs: BasicFileAttributes,
                        ): FileVisitResult {
                            if (!isStillActive()) return FileVisitResult.TERMINATE
                            if (attrs.isRegularFile &&
                                file.fileName?.toString() != NomediaManager.NOMEDIA_FILE_NAME &&
                                !isTempMediaFile(file.fileName?.toString())
                            ) {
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
                        ): FileVisitResult =
                            if (isStillActive()) FileVisitResult.CONTINUE else FileVisitResult.TERMINATE
                    },
                )
            }
        } else {
            val stack = ArrayDeque<Pair<File, MediaType?>>()
            systemDir.listFiles()?.forEach { child ->
                if (!isStillActive()) return@forEach
                if (child.isDirectory) {
                    stack.addLast(child to typeByFolderName[child.name])
                } else if (child.isFile && !NomediaManager.isNomediaFile(child) && !isTempMediaFile(child.name)) {
                    sysBytes += child.length()
                    sysFiles++
                }
            }
            while (stack.isNotEmpty() && isStillActive()) {
                val (dir, mediaType) = stack.removeLast()
                val entries = dir.listFiles() ?: continue
                for (entry in entries) {
                    if (!isStillActive()) break
                    if (entry.isDirectory) {
                        stack.addLast(entry to mediaType)
                    } else if (entry.isFile && !NomediaManager.isNomediaFile(entry) && !isTempMediaFile(entry.name)) {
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

    suspend fun clearMediaTypeAsync(
        systemId: String?,
        type: MediaType,
        onFilesDeleted: ((Int) -> Unit)? = null,
    ): Boolean =
        withContext(Dispatchers.IO) {
            val mediaRoot = rootMediaDir
            if (!mediaRoot.exists()) return@withContext true
            val systemDirs =
                if (systemId != null) {
                    listOf(File(mediaRoot, sanitizeFilename(systemId.lowercase())))
                } else {
                    mediaRoot.listFiles()?.filter { it.isDirectory }.orEmpty()
                }
            val typeDirs = systemDirs.map { File(it, type.folderName) }.filter { it.exists() }
            if (typeDirs.isEmpty()) return@withContext true
            deleteTreesParallelAsync(typeDirs, onFilesDeleted)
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

    suspend fun clearAllMediaAsync(
        onFilesDeleted: ((Int) -> Unit)? = null,
    ): Boolean =
        withContext(Dispatchers.IO) {
            val mediaRoot = rootMediaDir
            if (!mediaRoot.exists()) return@withContext true
            val targets = mediaRoot.listFiles()?.filter { !NomediaManager.isNomediaFile(it) }.orEmpty()
            val allDeleted = deleteTreesParallelAsync(targets, onFilesDeleted)
            NomediaManager.ensureNomediaInDirectory(mediaRoot)
            allDeleted
        }

    fun clearSystemMedia(systemId: String): Boolean {
        val cleanSystem = sanitizeFilename(systemId.lowercase())
        val systemDir = File(rootMediaDir, cleanSystem)
        return !systemDir.exists() || systemDir.deleteRecursively()
    }

    suspend fun clearSystemMediaAsync(
        systemId: String,
        onFilesDeleted: ((Int) -> Unit)? = null,
    ): Boolean =
        withContext(Dispatchers.IO) {
            val cleanSystem = sanitizeFilename(systemId.lowercase())
            val systemDir = File(rootMediaDir, cleanSystem)
            if (!systemDir.exists()) return@withContext true
            deleteTreesParallelAsync(listOf(systemDir), onFilesDeleted)
        }

    private suspend fun deleteTreesParallelAsync(
        targets: List<File>,
        onFilesDeleted: ((Int) -> Unit)?,
    ): Boolean {
        if (targets.isEmpty()) return true
        val deletedFiles = AtomicInteger(0)
        val lastReportedFiles = AtomicInteger(0)
        val lastReportTimeMs = AtomicLong(0L)
        val allDeleted = AtomicBoolean(true)

        fun markFileDeleted() {
            val count = deletedFiles.incrementAndGet()
            if (onFilesDeleted == null) return
            val prevCount = lastReportedFiles.get()
            val now = System.currentTimeMillis()
            val prevTime = lastReportTimeMs.get()
            if ((count - prevCount >= 32 || now - prevTime >= 100L) &&
                lastReportedFiles.compareAndSet(prevCount, count)
            ) {
                lastReportTimeMs.set(now)
                onFilesDeleted(count)
            }
        }

        val flatFiles = ArrayList<File>(256)
        val leafDirs = ArrayList<File>(256)
        val level1Dirs = ArrayList<File>(32)
        val level0Dirs = ArrayList<File>(16)

        for (target in targets) {
            if (!target.exists()) continue
            if (!target.isDirectory) {
                flatFiles.add(target)
                continue
            }
            level0Dirs.add(target)
            val depth1Children = target.listFiles() ?: continue
            for (child in depth1Children) {
                if (!child.isDirectory) {
                    flatFiles.add(child)
                } else {
                    level1Dirs.add(child)
                    val depth2Children = child.listFiles() ?: continue
                    for (grandchild in depth2Children) {
                        if (!grandchild.isDirectory) {
                            flatFiles.add(grandchild)
                        } else {
                            leafDirs.add(grandchild)
                        }
                    }
                }
            }
        }

        val queue = ConcurrentLinkedQueue<Pair<Boolean, List<File>>>()
        flatFiles.chunked(DELETE_FILE_BATCH_SIZE).forEach { queue.add(false to it) }
        leafDirs.chunked(DELETE_DIR_BATCH_SIZE).forEach { queue.add(true to it) }

        val workerCount = minOf(MAX_DELETE_WORKERS, queue.size.coerceAtLeast(1))
        coroutineScope {
            val jobs =
                List(workerCount) {
                    launch(Dispatchers.IO) {
                        while (isActive) {
                            val batch = queue.poll() ?: break
                            val (isDirBatch, entries) = batch
                            for (entry in entries) {
                                if (!isDirBatch) {
                                    if (!entry.delete() && entry.exists()) {
                                        allDeleted.set(false)
                                    } else if (!NomediaManager.isNomediaFile(entry)) {
                                        markFileDeleted()
                                    }
                                } else {
                                    if (!deleteSubtreeIteratively(entry, ::markFileDeleted)) {
                                        allDeleted.set(false)
                                    }
                                }
                            }
                        }
                    }
                }
            jobs.forEach { it.join() }

            // Delete emptied parent directories bottom-up (level 1, then level 0)
            if (level1Dirs.isNotEmpty()) {
                val parentQueue = ConcurrentLinkedQueue(level1Dirs)
                val parentWorkers = minOf(MAX_DELETE_WORKERS, level1Dirs.size)
                val parentJobs =
                    List(parentWorkers) {
                        launch(Dispatchers.IO) {
                            while (isActive) {
                                val dir = parentQueue.poll() ?: break
                                if (!dir.delete() && dir.exists() && !deleteSubtreeIteratively(dir, ::markFileDeleted)) {
                                    allDeleted.set(false)
                                }
                            }
                        }
                    }
                parentJobs.forEach { it.join() }
            }

            if (level0Dirs.isNotEmpty()) {
                val rootQueue = ConcurrentLinkedQueue(level0Dirs)
                val rootWorkers = minOf(MAX_DELETE_WORKERS, level0Dirs.size)
                val rootJobs =
                    List(rootWorkers) {
                        launch(Dispatchers.IO) {
                            while (isActive) {
                                val dir = rootQueue.poll() ?: break
                                if (!dir.delete() && dir.exists() && !deleteSubtreeIteratively(dir, ::markFileDeleted)) {
                                    allDeleted.set(false)
                                }
                            }
                        }
                    }
                rootJobs.forEach { it.join() }
            }
        }

        val finalCount = deletedFiles.get()
        if (onFilesDeleted != null && finalCount > lastReportedFiles.get()) {
            onFilesDeleted(finalCount)
        }
        return allDeleted.get()
    }

    private fun deleteSubtreeIteratively(
        rootDir: File,
        onFileDeleted: () -> Unit,
    ): Boolean {
        val stack = ArrayDeque<Pair<File, Boolean>>()
        stack.addLast(rootDir to false)
        var ok = true
        while (stack.isNotEmpty()) {
            val (current, childrenVisited) = stack.removeLast()
            if (childrenVisited) {
                if (!current.delete() && current.exists()) {
                    ok = false
                }
                continue
            }
            val children = current.listFiles()
            if (children == null || children.isEmpty()) {
                if (!current.delete() && current.exists()) {
                    ok = false
                }
                continue
            }
            stack.addLast(current to true)
            for (child in children) {
                if (child.isDirectory) {
                    stack.addLast(child to false)
                } else {
                    if (!child.delete() && child.exists()) {
                        ok = false
                    } else if (!NomediaManager.isNomediaFile(child)) {
                        onFileDeleted()
                    }
                }
            }
        }
        return ok
    }

    companion object {
        private const val MAX_DELETE_WORKERS = 12
        private const val DELETE_FILE_BATCH_SIZE = 32
        private const val DELETE_DIR_BATCH_SIZE = 16
        internal const val MAX_SAFE_DECODE_DIMENSION = 2560
        internal const val MIN_DOWNSCALED_DIMENSION = 96
        internal const val DHASH_HAMMING_THRESHOLD = 6

        internal fun advancedTargetDimensionPx(
            width: Int,
            height: Int,
            percent: Int,
            downscale: Boolean,
        ): Int? {
            val maxEdge = maxOf(width, height)
            if (maxEdge <= 0) return null
            val clampedPercent = MediaQuality.clampPercent(percent)
            if (clampedPercent >= MediaQuality.MAX_ADVANCED_PERCENT) {
                return null
            }
            if (downscale) {
                val scaled = ((maxEdge.toFloat() * clampedPercent) / 100f).roundToInt()
                return scaled.coerceIn(minOf(maxEdge, MIN_DOWNSCALED_DIMENSION), maxEdge)
            }
            return if (maxEdge > MAX_SAFE_DECODE_DIMENSION) MAX_SAFE_DECODE_DIMENSION else null
        }

        internal fun computeDHashFromLuma(luma9x8: IntArray): Long {
            if (luma9x8.size < 72) return 0L
            var hash = 0L
            var bit = 0
            for (y in 0 until 8) {
                val rowOffset = y * 9
                for (x in 0 until 8) {
                    if (luma9x8[rowOffset + x] > luma9x8[rowOffset + x + 1]) {
                        hash = hash or (1L shl bit)
                    }
                    bit++
                }
            }
            return hash
        }

        internal fun hammingDistance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

        internal fun computeImageDHash(bytes: ByteArray): Long? {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts) }
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null
            val decodeOpts = BitmapFactory.Options()
            val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
            if (maxDim > 128) {
                var sample = 1
                while ((maxDim / (sample * 2)) >= 64) {
                    sample *= 2
                }
                decodeOpts.inSampleSize = sample
            }
            val decoded =
                runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) }.getOrNull()
                    ?: return null
            val scaled =
                try {
                    Bitmap.createScaledBitmap(decoded, 9, 8, true)
                } catch (_: Throwable) {
                    decoded.recycle()
                    return null
                }
            if (scaled != decoded) {
                decoded.recycle()
            }
            return try {
                val pixels = IntArray(72)
                scaled.getPixels(pixels, 0, 9, 0, 0, 9, 8)
                val luma = IntArray(72)
                for (i in 0 until 72) {
                    val p = pixels[i]
                    val r = (p shr 16) and 0xFF
                    val g = (p shr 8) and 0xFF
                    val b = p and 0xFF
                    luma[i] = (r * 299 + g * 587 + b * 114) / 1000
                }
                computeDHashFromLuma(luma)
            } finally {
                scaled.recycle()
            }
        }

        internal fun detectImageExtension(bytes: ByteArray): String? {
            if (bytes.size >= 12 &&
                bytes[0] == 'R'.code.toByte() &&
                bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'F'.code.toByte() &&
                bytes[3] == 'F'.code.toByte() &&
                bytes[8] == 'W'.code.toByte() &&
                bytes[9] == 'E'.code.toByte() &&
                bytes[10] == 'B'.code.toByte() &&
                bytes[11] == 'P'.code.toByte()
            ) {
                return "webp"
            }
            if (bytes.size >= 8 &&
                bytes[0] == 0x89.toByte() &&
                bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() &&
                bytes[3] == 0x47.toByte() &&
                bytes[4] == 0x0D.toByte() &&
                bytes[5] == 0x0A.toByte() &&
                bytes[6] == 0x1A.toByte() &&
                bytes[7] == 0x0A.toByte()
            ) {
                return "png"
            }
            if (bytes.size >= 3 &&
                bytes[0] == 0xFF.toByte() &&
                bytes[1] == 0xD8.toByte() &&
                bytes[2] == 0xFF.toByte()
            ) {
                return "jpg"
            }
            return null
        }

        internal fun qualityTargetForType(type: MediaType): MediaQualityTarget {
            return when (type) {
                MediaType.BOXART, MediaType.BOXART_BACK -> MediaQualityTarget.BOX_ART
                MediaType.BANNERS -> MediaQualityTarget.BANNER
                MediaType.LOGOS -> MediaQualityTarget.LOGO
                MediaType.SCREENSHOTS -> MediaQualityTarget.SCREENSHOTS
                MediaType.TITLES -> MediaQualityTarget.TITLES
                MediaType.FANART -> MediaQualityTarget.FANART
                MediaType.VIDEOS, MediaType.MANUALS -> MediaQualityTarget.VIDEO
            }
        }

        internal fun maxSavedDimensionPx(
            type: MediaType,
            quality: MediaQuality,
        ): Int? {
            return when (qualityTargetForType(type)) {
                MediaQualityTarget.BOX_ART ->
                    when (quality) {
                        MediaQuality.LOW -> 400
                        MediaQuality.MEDIUM -> 720
                        MediaQuality.MAX -> null
                    }
                MediaQualityTarget.BANNER, MediaQualityTarget.FANART ->
                    when (quality) {
                        MediaQuality.LOW -> 720
                        MediaQuality.MEDIUM -> 1280
                        MediaQuality.MAX -> null
                    }
                MediaQualityTarget.LOGO ->
                    when (quality) {
                        MediaQuality.LOW -> 360
                        MediaQuality.MEDIUM -> 720
                        MediaQuality.MAX -> null
                    }
                MediaQualityTarget.SCREENSHOTS ->
                    when (quality) {
                        MediaQuality.LOW -> 640
                        MediaQuality.MEDIUM -> 1280
                        MediaQuality.MAX -> null
                    }
                MediaQualityTarget.TITLES ->
                    when (quality) {
                        MediaQuality.LOW -> 400
                        MediaQuality.MEDIUM -> 720
                        MediaQuality.MAX -> null
                    }
                MediaQualityTarget.VIDEO -> null
            }
        }

        internal fun reencodeQualityFor(quality: MediaQuality): Int {
            return when (quality) {
                MediaQuality.LOW -> 70
                MediaQuality.MEDIUM -> 85
                MediaQuality.MAX -> 95
            }
        }

        internal fun shouldKeepNativeBytes(
            type: MediaType,
            quality: MediaQuality,
        ): Boolean {
            return quality == MediaQuality.MAX &&
                type != MediaType.VIDEOS &&
                type != MediaType.MANUALS
        }

        internal fun shouldTrySecondaryImage(
            type: MediaType,
            primaryWidth: Int?,
            primaryHeight: Int?,
            hasSecondary: Boolean,
            quality: MediaQuality,
            primaryIsScreenScraper: Boolean = false,
            boxArtFormat: String = "2D",
        ): Boolean {
            if (!hasSecondary) return false
            if (primaryWidth == null || primaryHeight == null) return true
            val threshold =
                when (qualityTargetForType(type)) {
                    MediaQualityTarget.BOX_ART ->
                        when (quality) {
                            MediaQuality.LOW -> 0
                            MediaQuality.MEDIUM -> 200
                            MediaQuality.MAX ->
                                if (primaryIsScreenScraper && boxArtFormat.equals("3D", ignoreCase = true)) 400 else 1000
                        }
                    MediaQualityTarget.BANNER, MediaQualityTarget.FANART ->
                        when (quality) {
                            MediaQuality.LOW -> 0
                            MediaQuality.MEDIUM -> 320
                            MediaQuality.MAX -> 1440
                        }
                    else -> 0
                }
            if (threshold <= 0) return false
            return maxOf(primaryWidth, primaryHeight) < threshold
        }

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
