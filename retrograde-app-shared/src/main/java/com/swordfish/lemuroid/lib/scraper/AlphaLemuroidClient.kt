package com.swordfish.lemuroid.lib.scraper

import com.swordfish.lemuroid.common.kotlin.cleanDescriptionText
import com.swordfish.lemuroid.common.kotlin.decodeHtmlEntities
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.Dispatcher
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.random.Random

class AlphaLemuroidClient(
    private val okHttpClient: OkHttpClient = defaultOkHttpClient(),
    private val healthTracker: WorkerHealthTracker = WorkerHealthTracker.shared,
    private val apiUrls: List<String> = API_URLS,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    companion object {
        val API_URLS = listOf(
            "https://api.alphalemuroid.indevs.in/scrape",
            "https://api.alphalemuroid.workers.dev/scrape",
        )
        private const val SESSION_CACHE_MAX_ENTRIES = 96
        private const val SESSION_CACHE_TTL_MS = 5L * 60L * 1000L
        private const val MAX_RETRY_ATTEMPTS = 3
        private const val HOST_RETRY_ATTEMPTS = 2
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val IGDB_TRANSFORM_REGEX = Regex("/t_[^/]+/")
        private val IMAGE_EXT_REGEX = Regex("\\.(jpe?g|webp)(?=(\\?|$))", RegexOption.IGNORE_CASE)

        fun defaultOkHttpClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val request = chain.request().newBuilder()
                        .header("User-Agent", "AlphaLemuroid")
                        .build()
                    chain.proceed(request)
                }
                .dispatcher(
                    Dispatcher().apply {
                        maxRequests = 32
                        maxRequestsPerHost = 15
                    },
                )
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .build()
        }

        fun upgradeIgdbImageUrl(
            url: String?,
            preferWebp: Boolean = true,
        ): String? {
            val clean = url?.trim()?.takeIf { it.isNotBlank() } ?: return null
            val upgraded =
                if (clean.contains("images.igdb.com", ignoreCase = true) && IGDB_TRANSFORM_REGEX.containsMatchIn(clean)) {
                    clean.replace(IGDB_TRANSFORM_REGEX, "/t_original/")
                } else {
                    clean
                }
            return if (preferWebp && upgraded.contains("images.igdb.com", ignoreCase = true)) {
                upgraded.replace(IMAGE_EXT_REGEX, ".webp")
            } else {
                upgraded
            }
        }

        fun buildIgdbImageCandidates(
            url: String?,
            quality: MediaQuality,
            target: MediaQualityTarget,
        ): List<String> {
            val clean = url?.trim()?.takeIf { it.isNotBlank() } ?: return emptyList()
            if (!clean.contains("images.igdb.com", ignoreCase = true)) {
                return listOf(clean)
            }
            val transforms =
                when (target) {
                    MediaQualityTarget.BOX_ART ->
                        when (quality) {
                            MediaQuality.LOW -> listOf("t_cover_big")
                            MediaQuality.MEDIUM -> listOf("t_cover_big_2x", "t_cover_big")
                            MediaQuality.MAX -> listOf("t_original", "t_1080p", "t_cover_big_2x")
                        }
                    MediaQualityTarget.SCREENSHOTS ->
                        when (quality) {
                            MediaQuality.LOW -> listOf("t_screenshot_med")
                            MediaQuality.MEDIUM -> listOf("t_720p", "t_screenshot_med")
                            MediaQuality.MAX -> listOf("t_original", "t_1080p", "t_720p")
                        }
                    MediaQualityTarget.BANNER, MediaQualityTarget.FANART ->
                        when (quality) {
                            MediaQuality.LOW -> listOf("t_720p")
                            MediaQuality.MEDIUM -> listOf("t_1080p", "t_720p")
                            MediaQuality.MAX -> listOf("t_original", "t_1080p")
                        }
                    MediaQualityTarget.LOGO, MediaQualityTarget.TITLES, MediaQualityTarget.VIDEO ->
                        when (quality) {
                            MediaQuality.LOW -> listOf("t_720p")
                            MediaQuality.MEDIUM -> listOf("t_1080p", "t_720p")
                            MediaQuality.MAX -> listOf("t_original", "t_1080p")
                        }
                }
            val webpBase = clean.replace(IMAGE_EXT_REGEX, ".webp")
            val jpgBase = clean.replace(IMAGE_EXT_REGEX, ".jpg")
            val hasTransform = IGDB_TRANSFORM_REGEX.containsMatchIn(clean)
            val candidates = ArrayList<String>(transforms.size * 2)
            for (transform in transforms) {
                if (hasTransform) {
                    candidates.add(webpBase.replace(IGDB_TRANSFORM_REGEX, "/$transform/"))
                    candidates.add(jpgBase.replace(IGDB_TRANSFORM_REGEX, "/$transform/"))
                } else {
                    candidates.add(webpBase)
                    candidates.add(jpgBase)
                }
            }
            return candidates.distinct()
        }

        private fun extractIgdbImageUrls(
            mediaObj: JSONObject?,
            fieldName: String,
        ): List<String> {
            val result = mutableListOf<String>()
            val array = mediaObj?.optJSONArray(fieldName) ?: return result
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val rawUrl =
                    item.optNonBlankString("original")
                        ?: item.optNonBlankString("full_hd")
                        ?: item.optNonBlankString("hd")
                val upgraded = upgradeIgdbImageUrl(rawUrl, preferWebp = true)
                if (upgraded != null) {
                    result.add(upgraded)
                }
            }
            return result
        }

        private fun JSONObject?.optNonBlankString(key: String): String? =
            this?.optString(key)?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
    }

    private data class CachedEntry(
        val result: UnifiedScrapeResult,
        val expiresAtMs: Long,
    )

    private data class PostAttemptResult(
        val body: String?,
        val failureKind: WorkerFailureKind,
        val reachedWorker: Boolean,
    )

    private val sessionCacheLock = Any()
    private val sessionCache =
        object : LinkedHashMap<String, CachedEntry>(SESSION_CACHE_MAX_ENTRIES + 1, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedEntry>?): Boolean {
                return size > SESSION_CACHE_MAX_ENTRIES
            }
        }

    fun isWorkerAvailable(): Boolean = healthTracker.isWorkerAvailable(apiUrls)

    fun isScreenScraperWorkerCooldownActive(): Boolean = healthTracker.isScreenScraperWorkerCooldownActive()

    fun clearSessionCache() {
        synchronized(sessionCacheLock) {
            sessionCache.clear()
        }
    }

    private fun readSessionCache(cacheKey: String): UnifiedScrapeResult? {
        val now = clock()
        return synchronized(sessionCacheLock) {
            val entry = sessionCache[cacheKey] ?: return@synchronized null
            if (now >= entry.expiresAtMs) {
                sessionCache.remove(cacheKey)
                null
            } else {
                entry.result
            }
        }
    }

    private fun writeSessionCache(
        cacheKey: String,
        result: UnifiedScrapeResult,
    ) {
        synchronized(sessionCacheLock) {
            sessionCache[cacheKey] = CachedEntry(result, clock() + SESSION_CACHE_TTL_MS)
        }
    }

    private suspend fun executePostWithStatus(
        requestBody: RequestBody,
        userId: String? = null,
        userPassword: String? = null,
    ): PostAttemptResult {
        val candidates = healthTracker.activeUrls(apiUrls)
        if (candidates.isEmpty()) {
            val kind =
                if (healthTracker.isAccountQuotaCooldownActive()) {
                    WorkerFailureKind.SHARED_QUOTA_EXCEEDED
                } else {
                    WorkerFailureKind.HOST_UNREACHABLE
                }
            return PostAttemptResult(body = null, failureKind = kind, reachedWorker = false)
        }

        var lastFailure = WorkerFailureKind.HOST_UNREACHABLE
        for (url in candidates) {
            val requestBuilder = Request.Builder()
                .url(url)
                .header("Content-Type", "application/json")
                .header("User-Agent", "AlphaLemuroid")
                .post(requestBody)
            if (!userId.isNullOrBlank() && !userPassword.isNullOrBlank()) {
                requestBuilder.header("X-SS-User", userId.trim())
                requestBuilder.header("X-SS-Password", userPassword.trim())
            }
            val request = requestBuilder.build()

            for (attempt in 0..MAX_RETRY_ATTEMPTS) {
                var retryDelayMs: Long? = null
                var moveToNextHost = false
                try {
                    okHttpClient.newCall(request).execute().use { response ->
                        val responseBody = response.body?.string()
                        if (response.isSuccessful) {
                            val trimmed = responseBody.orEmpty().trimStart()
                            if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
                                healthTracker.recordHostSuccess(url)
                                return PostAttemptResult(
                                    body = responseBody,
                                    failureKind = WorkerFailureKind.NONE,
                                    reachedWorker = true,
                                )
                            }
                            lastFailure = WorkerFailureKind.HOST_UNREACHABLE
                            if (attempt < HOST_RETRY_ATTEMPTS) {
                                retryDelayMs = 450L * (attempt + 1) + Random.nextLong(50L, 200L)
                            } else {
                                healthTracker.recordHostOutage(url)
                                moveToNextHost = true
                            }
                        } else {
                            val contentType = response.header("Content-Type")
                            val failureKind =
                                WorkerHealthTracker.classifyHttpFailure(
                                    statusCode = response.code,
                                    contentType = contentType,
                                    body = responseBody,
                                )
                            when (failureKind) {
                                WorkerFailureKind.SHARED_QUOTA_EXCEEDED -> {
                                    healthTracker.recordAccountQuotaExceeded()
                                    return PostAttemptResult(
                                        body = null,
                                        failureKind = WorkerFailureKind.SHARED_QUOTA_EXCEEDED,
                                        reachedWorker = false,
                                    )
                                }
                                WorkerFailureKind.IGDB_RATE_LIMIT -> {
                                    healthTracker.recordHostSuccess(url)
                                    lastFailure = WorkerFailureKind.IGDB_RATE_LIMIT
                                    if (attempt < MAX_RETRY_ATTEMPTS) {
                                        val retryAfterSec = response.header("Retry-After")?.toLongOrNull()
                                        retryDelayMs =
                                            retryAfterSec?.times(1000L)?.coerceIn(400L, 4000L)
                                                ?: (700L * (attempt + 1) + Random.nextLong(100L, 300L))
                                    } else {
                                        return PostAttemptResult(
                                            body = null,
                                            failureKind = WorkerFailureKind.IGDB_RATE_LIMIT,
                                            reachedWorker = true,
                                        )
                                    }
                                }
                                WorkerFailureKind.HOST_UNREACHABLE -> {
                                    lastFailure = WorkerFailureKind.HOST_UNREACHABLE
                                    if (attempt < HOST_RETRY_ATTEMPTS) {
                                        retryDelayMs = 450L * (attempt + 1) + Random.nextLong(50L, 200L)
                                    } else {
                                        healthTracker.recordHostOutage(url)
                                        moveToNextHost = true
                                    }
                                }
                                WorkerFailureKind.NONE -> {
                                    healthTracker.recordHostSuccess(url)
                                    return PostAttemptResult(
                                        body = null,
                                        failureKind = WorkerFailureKind.NONE,
                                        reachedWorker = true,
                                    )
                                }
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    lastFailure = WorkerFailureKind.HOST_UNREACHABLE
                    if (attempt < HOST_RETRY_ATTEMPTS) {
                        retryDelayMs = 450L * (attempt + 1) + Random.nextLong(50L, 200L)
                    } else {
                        healthTracker.recordHostOutage(url)
                        moveToNextHost = true
                    }
                }
                if (moveToNextHost) break
                if (retryDelayMs != null) {
                    delay(retryDelayMs)
                }
            }
        }
        return PostAttemptResult(body = null, failureKind = lastFailure, reachedWorker = false)
    }

    suspend fun scrapeGameUnified(
        systemId: String,
        canonicalTitle: String?,
        fileName: String,
        crc32: String?,
        fileSizeBytes: Long? = null,
        userId: String? = null,
        userPassword: String? = null,
        scraperMode: String = "MIXED",
    ): UnifiedScrapeResult = withContext(Dispatchers.IO) {
        val mode = scraperMode.uppercase(Locale.ROOT)
        val useScreenScraper = mode == "SCREENSCRAPER" || mode == "MIXED"
        val useIgdb = mode == "IGDB" || mode == "MIXED"
        val source =
            when {
                useScreenScraper && useIgdb -> "mixed"
                useScreenScraper -> "screenscraper"
                else -> "igdb"
            }

        val cleanCrc = crc32?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.isNotBlank() && it != "0" }
        val cleanTitle = cleanGameTitle(canonicalTitle)
        val cleanFallback = cleanGameTitle(fileName).ifBlank { cleanTitle }
        val platformId = if (useIgdb) IgdbPlatformMapper.getPlatformId(systemId) else null
        val systemEid = if (useScreenScraper) ScreenScraperSystemMapper.getSystemEid(systemId) else null
        val cleanRomName = fileName.trim().substringAfterLast('/').substringAfterLast('\\')

        val hasValidSs = useScreenScraper && systemEid != null && (cleanRomName.isNotBlank() || cleanFallback.isNotBlank())
        val hasValidIgdb = useIgdb && (cleanCrc != null || cleanTitle.isNotBlank() || cleanFallback.isNotBlank())
        if (!hasValidSs && !hasValidIgdb) {
            return@withContext UnifiedScrapeResult(reachedWorker = true)
        }

        val romCachePart =
            if (cleanCrc != null) {
                cleanRomName.lowercase(Locale.ROOT)
            } else {
                cleanGameTitle(cleanRomName).lowercase(Locale.ROOT)
            }
        val cleanUser = userId?.trim()?.takeIf { it.isNotEmpty() }
        val cleanPass = userPassword?.trim()?.takeIf { it.isNotEmpty() }
        val userPart = if (cleanUser != null && cleanPass != null) cleanUser else ""
        val cacheKey =
            listOf(
                source,
                platformId?.toString().orEmpty(),
                systemEid?.toString().orEmpty(),
                cleanCrc.orEmpty(),
                cleanTitle.lowercase(Locale.ROOT),
                cleanFallback.lowercase(Locale.ROOT),
                romCachePart,
                userPart,
            ).joinToString("|")

        readSessionCache(cacheKey)?.let { return@withContext it }

        val jsonBody = JSONObject().apply {
            put("source", source)
            put("mediaMode", "direct")
            if (cleanCrc != null) {
                put("crc32", cleanCrc)
            }
            if (cleanTitle.isNotBlank()) {
                put("title", cleanTitle)
            }
            if (cleanFallback.isNotBlank()) {
                put("fallbackTitle", cleanFallback)
            }
            if (platformId != null && platformId > 0) {
                put("platformId", platformId)
            }
            if (useScreenScraper && systemEid != null) {
                put("systemEid", systemEid)
                if (cleanRomName.isNotBlank()) {
                    put("romName", cleanRomName)
                }
                if (fileSizeBytes != null && fileSizeBytes > 0L) {
                    put("romSize", fileSizeBytes)
                }
            }
        }

        val postResult =
            executePostWithStatus(
                requestBody = jsonBody.toString().toRequestBody(JSON_MEDIA_TYPE),
                userId = cleanUser,
                userPassword = cleanPass,
            )

        val body = postResult.body
        if (body.isNullOrBlank()) {
            return@withContext UnifiedScrapeResult(
                screenScraperStatus = ScreenScraperWorkerStatus.ERROR,
                failureKind = postResult.failureKind,
                reachedWorker = postResult.reachedWorker,
            )
        }

        val parsed = parseUnifiedResponse(body, requestedScreenScraper = useScreenScraper)
        if (parsed.reachedWorker &&
            parsed.failureKind == WorkerFailureKind.NONE &&
            (!useScreenScraper || parsed.screenScraperStatus != ScreenScraperWorkerStatus.ERROR)
        ) {
            writeSessionCache(cacheKey, parsed)
        }
        parsed
    }

    suspend fun scrapeIgdb(
        systemId: String,
        canonicalTitle: String?,
        fileName: String,
        crc32: String?,
    ): AlphaLemuroidMetadata? {
        return scrapeGameUnified(
            systemId = systemId,
            canonicalTitle = canonicalTitle,
            fileName = fileName,
            crc32 = crc32,
            scraperMode = "IGDB",
        ).igdb
    }

    suspend fun scrapeMetadata(
        crc32: String? = null,
        title: String? = null,
        platformId: Int? = null,
    ): AlphaLemuroidMetadata? = withContext(Dispatchers.IO) {
        val cleanCrc = crc32?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
        val cleanTitle = cleanGameTitle(title)

        if (cleanCrc == null && cleanTitle.isBlank()) return@withContext null

        val jsonBody = JSONObject().apply {
            put("source", "igdb")
            if (!cleanCrc.isNullOrBlank()) {
                put("crc32", cleanCrc)
            }
            if (cleanTitle.isNotBlank()) {
                put("title", cleanTitle)
            }
            if (platformId != null && platformId > 0) {
                put("platformId", platformId)
            }
        }

        val postResult = executePostWithStatus(jsonBody.toString().toRequestBody(JSON_MEDIA_TYPE))
        val jsonString = postResult.body ?: return@withContext null
        parseResponse(jsonString)
    }

    internal fun parseUnifiedResponse(
        jsonString: String,
        requestedScreenScraper: Boolean,
    ): UnifiedScrapeResult {
        val root = runCatching { JSONObject(jsonString) }.getOrNull()
            ?: return UnifiedScrapeResult(
                screenScraperStatus = ScreenScraperWorkerStatus.ERROR,
                failureKind = WorkerFailureKind.HOST_UNREACHABLE,
                reachedWorker = false,
            )

        val igdb =
            if (!root.has("error") && (root.has("name") || root.has("id"))) {
                parseResponseObject(root)
            } else {
                null
            }

        val ssObj = root.optJSONObject("screenscraper")
        val ssJeuObj = ssObj?.optJSONObject("response")?.optJSONObject("jeu")
        val rawIgdbStatus = root.optNonBlankString("igdb_status")?.lowercase(Locale.ROOT)
        val rawStatus = root.optNonBlankString("screenscraper_status")?.lowercase(Locale.ROOT)
        val ssErrorCode = root.optInt("screenscraper_error_code", -1).takeIf { it > 0 }
        val hasExplicitStatus = rawStatus != null
        val ssStatus =
            when (rawStatus) {
                "ok" -> if (ssJeuObj != null) ScreenScraperWorkerStatus.OK else ScreenScraperWorkerStatus.NOT_FOUND
                "not_found" -> ScreenScraperWorkerStatus.NOT_FOUND
                "error" -> ScreenScraperWorkerStatus.ERROR
                else -> if (ssJeuObj != null) ScreenScraperWorkerStatus.OK else ScreenScraperWorkerStatus.ERROR
            }

        if (requestedScreenScraper) {
            if (ssStatus == ScreenScraperWorkerStatus.OK) {
                healthTracker.clearScreenScraperWorkerCooldown()
            } else if (hasExplicitStatus && ssStatus == ScreenScraperWorkerStatus.ERROR) {
                healthTracker.recordScreenScraperWorkerError(ssErrorCode)
            }
        }

        val effectiveFailureKind =
            if (igdb == null && rawIgdbStatus == "rate_limited") {
                WorkerFailureKind.IGDB_RATE_LIMIT
            } else {
                WorkerFailureKind.NONE
            }

        return UnifiedScrapeResult(
            igdb = igdb,
            screenScraperJeuJson = ssJeuObj?.toString(),
            screenScraperStatus = ssStatus,
            screenScraperErrorCode = ssErrorCode,
            failureKind = effectiveFailureKind,
            reachedWorker = true,
            hasExplicitScreenScraperStatus = hasExplicitStatus,
        )
    }

    private fun parseResponse(jsonString: String): AlphaLemuroidMetadata? {
        return runCatching {
            val root = JSONObject(jsonString)
            if (root.has("error")) return null
            parseResponseObject(root)
        }.getOrNull()
    }

    private fun parseResponseObject(root: JSONObject): AlphaLemuroidMetadata? {
        return runCatching {
            val name = root.optNonBlankString("name")?.decodeHtmlEntities()
            val summary = root.optNonBlankString("summary")?.cleanDescriptionText()
            val storyline = root.optNonBlankString("storyline")?.cleanDescriptionText()
            val rawRating = root.optDouble("rating", -1.0).takeIf { it >= 0 }
            val rating = rawRating?.let { (it / 20.0).toFloat() }
            val ratingCount = root.optInt("total_rating_count", -1).takeIf { it > 0 }
                ?: root.optInt("rating_count", -1).takeIf { it > 0 }

            val genres = parseStringList(root, "genres")
            val themes = parseStringList(root, "themes")
            val gameModes = parseStringList(root, "game_modes")
            val developers = parseStringList(root, "developers")
            val publishers = parseStringList(root, "publishers")

            val mediaObj = root.optJSONObject("media")
            val coverObj = mediaObj?.optJSONObject("cover")
            val coverUrl = coverObj.optNonBlankString("original")
                ?: coverObj.optNonBlankString("hd")

            val screenshots = extractIgdbImageUrls(mediaObj, "screenshots")
            val artworks = extractIgdbImageUrls(mediaObj, "artworks")

            val videoYoutubeUrls = mutableListOf<String>()
            val vidArray = mediaObj?.optJSONArray("videos")
            if (vidArray != null) {
                for (i in 0 until vidArray.length()) {
                    val vObj = vidArray.optJSONObject(i) ?: continue
                    val u = vObj.optNonBlankString("youtube_url")
                    if (u != null) {
                        videoYoutubeUrls.add(u)
                    }
                }
            }

            val releaseYear = root.optLong("first_release_date", -1L).takeIf { it > 0 }?.let { epochSec ->
                val calendar = java.util.Calendar.getInstance()
                calendar.timeInMillis = epochSec * 1000L
                calendar.get(java.util.Calendar.YEAR).toString()
            }

            AlphaLemuroidMetadata(
                id = root.optLong("id", -1L).takeIf { it > 0 },
                name = name,
                summary = summary,
                storyline = storyline,
                releaseDate = releaseYear,
                rating = rating,
                ratingCount = ratingCount,
                genres = genres,
                themes = themes,
                gameModes = gameModes,
                developers = developers,
                publishers = publishers,
                coverUrl = upgradeIgdbImageUrl(coverUrl, preferWebp = true),
                screenshots = screenshots,
                artworks = artworks,
                videoYoutubeUrls = videoYoutubeUrls,
            )
        }.getOrNull()
    }

    private fun parseStringList(
        obj: JSONObject,
        key: String,
    ): List<String> {
        val array = obj.optJSONArray(key) ?: return emptyList()
        val list = mutableListOf<String>()
        for (i in 0 until array.length()) {
            val item = array.optString(i)
                .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                ?.decodeHtmlEntities()
            if (item != null) {
                list.add(item)
            }
        }
        return list.distinct()
    }

    fun cleanGameTitle(rawTitle: String?): String = ScreenScraperClient.cleanSearchTitle(rawTitle)
}
