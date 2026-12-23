package com.swordfish.lemuroid.lib.scraper

import com.swordfish.lemuroid.common.kotlin.cleanDescriptionText
import com.swordfish.lemuroid.common.kotlin.decodeHtmlEntities
import com.swordfish.lemuroid.lib.library.SystemID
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
import timber.log.Timber
import java.util.concurrent.TimeUnit
import kotlin.random.Random

class AlphaLemuroidClient(
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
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
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build(),
) {
    companion object {
        private val API_URLS = listOf(
            "https://api.alphalemuroid.workers.dev/scrape",
            "https://api.alphalemuroid.indevs.in/scrape",
        )
        private const val MAX_RETRY_ATTEMPTS = 2
        private val RETRYABLE_HTTP_CODES = setOf(429, 503)
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val IGDB_TRANSFORM_REGEX = Regex("/t_[^/]+/")
        private val IMAGE_EXT_REGEX = Regex("\\.(jpe?g|webp)(?=(\\?|$))", RegexOption.IGNORE_CASE)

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

    private suspend fun executePostWithRetry(requestBody: RequestBody): String? {
        for (url in API_URLS) {
            val request = Request.Builder()
                .url(url)
                .header("Content-Type", "application/json")
                .header("User-Agent", "AlphaLemuroid")
                .post(requestBody)
                .build()

            for (attempt in 0..MAX_RETRY_ATTEMPTS) {
                var retryDelayMs: Long? = null
                var moveToNextHost = false
                try {
                    okHttpClient.newCall(request).execute().use { response ->
                        if (response.isSuccessful) {
                            val bodyText = response.body?.string()
                            if (!bodyText.isNullOrBlank() && !bodyText.trimStart().startsWith("<")) {
                                return bodyText
                            }
                            Timber.w("AlphaLemuroid returned empty or HTML body from %s", request.url.host)
                            moveToNextHost = true
                            return@use
                        }
                        if (response.code !in RETRYABLE_HTTP_CODES || attempt == MAX_RETRY_ATTEMPTS) {
                            Timber.w("AlphaLemuroid HTTP %d from %s (attempt=%d)", response.code, request.url.host, attempt + 1)
                            if (response.code in 400..499 && response.code !in setOf(403, 404, 429)) {
                                return null
                            }
                            moveToNextHost = true
                            return@use
                        }
                        val retryAfterSec = response.header("Retry-After")?.toLongOrNull()
                        retryDelayMs = retryAfterSec?.times(1000L)?.coerceIn(300L, 5000L)
                            ?: (500L * (attempt + 1) + Random.nextLong(50L, 250L))
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    if (attempt == MAX_RETRY_ATTEMPTS) {
                        Timber.w(t, "AlphaLemuroid request failed on %s after %d attempts", request.url.host, attempt + 1)
                        moveToNextHost = true
                    } else {
                        retryDelayMs = 400L * (attempt + 1)
                    }
                }
                if (moveToNextHost) break
                if (retryDelayMs != null) {
                    delay(retryDelayMs)
                }
            }
        }
        return null
    }

    suspend fun scrapeIgdb(
        systemId: String,
        canonicalTitle: String?,
        fileName: String,
        crc32: String?,
    ): AlphaLemuroidMetadata? = withContext(Dispatchers.IO) {
        val cleanCrc = crc32?.trim()?.uppercase()?.takeIf { it.isNotBlank() && it != "0" }
        val cleanTitle = cleanGameTitle(canonicalTitle)
        val fallbackTitle =
            if (systemId.equals(SystemID.J2ME.dbname, ignoreCase = true)) {
                JavaGameMatcher.alternativeTitle(cleanTitle, fileName)
            } else {
                cleanGameTitle(fileName)
            }
        val cleanFallback = fallbackTitle.ifBlank { cleanTitle }
        val platformId = IgdbPlatformMapper.getPlatformId(systemId)

        if (cleanCrc == null && cleanTitle.isBlank() && cleanFallback.isBlank()) {
            return@withContext null
        }

        val jsonBody = JSONObject().apply {
            put("source", "igdb")
            if (!cleanCrc.isNullOrBlank()) {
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
        }

        val jsonString = executePostWithRetry(jsonBody.toString().toRequestBody(JSON_MEDIA_TYPE))
            ?: return@withContext null

        parseResponse(jsonString).also {
            if (it == null) Timber.i("AlphaLemuroid has no IGDB data for %s", cleanTitle.ifBlank { cleanFallback })
        }
    }

    suspend fun scrapeMetadata(
        crc32: String? = null,
        title: String? = null,
        platformId: Int? = null,
    ): AlphaLemuroidMetadata? = withContext(Dispatchers.IO) {
        val cleanCrc = crc32?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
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

        val jsonString = executePostWithRetry(jsonBody.toString().toRequestBody(JSON_MEDIA_TYPE))
            ?: return@withContext null

        parseResponse(jsonString)
    }

    private fun parseResponse(jsonString: String): AlphaLemuroidMetadata? {
        return runCatching {
            val root = JSONObject(jsonString)
            if (!root.isNull("error")) {
                Timber.w("AlphaLemuroid API error response: %s", root.optString("error"))
                return null
            }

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

            val igdbId = root.optLong("id", -1L).takeIf { it > 0 }
            val upgradedCover = upgradeIgdbImageUrl(coverUrl, preferWebp = true)
            val hasUsefulData =
                igdbId != null ||
                    name != null ||
                    summary != null ||
                    storyline != null ||
                    upgradedCover != null ||
                    screenshots.isNotEmpty() ||
                    artworks.isNotEmpty() ||
                    genres.isNotEmpty() ||
                    themes.isNotEmpty() ||
                    gameModes.isNotEmpty() ||
                    developers.isNotEmpty() ||
                    publishers.isNotEmpty() ||
                    releaseYear != null ||
                    rating != null ||
                    videoYoutubeUrls.isNotEmpty()
            if (!hasUsefulData) return null

            AlphaLemuroidMetadata(
                id = igdbId,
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
                coverUrl = upgradedCover,
                screenshots = screenshots,
                artworks = artworks,
                videoYoutubeUrls = videoYoutubeUrls,
            )
        }.onFailure {
            Timber.e(it, "Failed parsing AlphaLemuroid response")
        }.getOrNull()
    }

    private fun parseStringList(obj: JSONObject, key: String): List<String> {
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
