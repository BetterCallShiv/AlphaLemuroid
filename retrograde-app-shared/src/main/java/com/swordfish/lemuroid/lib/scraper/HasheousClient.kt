package com.swordfish.lemuroid.lib.scraper

import com.swordfish.lemuroid.common.kotlin.cleanDescriptionText
import com.swordfish.lemuroid.common.kotlin.decodeHtmlEntities
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

data class HasheousFallbackResult(
    val metadata: AlphaLemuroidMetadata? = null,
    val screenScraperGameId: String? = null,
    val logoFallbackUrl: String? = null,
)

class HasheousClient(
    private val okHttpClient: OkHttpClient = defaultOkHttpClient(),
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    companion object {
        const val DEFAULT_BASE_URL = "https://hasheous.org"
        private const val LOOKUP_PATH =
            "/api/v1/Lookup/ByHash?returnAllSources=true&returnFields=Metadata,Attributes,Signatures"
        private const val COOLDOWN_MS = 3L * 60L * 1000L
        private const val CACHE_MAX_ENTRIES = 96
        private const val CACHE_TTL_MS = 5L * 60L * 1000L
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val SCREENSHOT_ATTR_NAMES = setOf("Screenshot1", "Screenshot2", "Screenshot3", "Screenshot4")

        fun defaultOkHttpClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val request =
                        chain.request().newBuilder()
                            .header("User-Agent", "AlphaLemuroid")
                            .build()
                    chain.proceed(request)
                }
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(6, TimeUnit.SECONDS)
                .build()
        }
    }

    private data class CachedEntry(
        val result: HasheousFallbackResult?,
        val expiresAtMs: Long,
    )

    @Volatile
    private var cooldownUntilMs: Long = 0L

    private val cacheLock = Any()
    private val cache =
        object : LinkedHashMap<String, CachedEntry>(CACHE_MAX_ENTRIES + 1, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedEntry>?): Boolean {
                return size > CACHE_MAX_ENTRIES
            }
        }

    fun isAvailable(): Boolean = clock() >= cooldownUntilMs

    suspend fun lookupByCrc32(crc32: String?): HasheousFallbackResult? =
        withContext(Dispatchers.IO) {
            val cleanCrc =
                crc32?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.isNotBlank() && it != "0" }
                    ?: return@withContext null

            readCache(cleanCrc)?.let { return@withContext it.result }

            if (!isAvailable()) {
                return@withContext null
            }

            val url = "${baseUrl.trimEnd('/')}$LOOKUP_PATH"
            val body = JSONObject().put("crc", cleanCrc).toString().toRequestBody(JSON_MEDIA_TYPE)
            val request =
                Request.Builder()
                    .url(url)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .header("User-Agent", "AlphaLemuroid")
                    .post(body)
                    .build()

            val responseJson =
                try {
                    okHttpClient.newCall(request).execute().use { resp ->
                        when {
                            resp.isSuccessful -> resp.body?.string()
                            resp.code == 404 -> {
                                writeCache(cleanCrc, null)
                                return@withContext null
                            }
                            resp.code == 429 || resp.code in 500..599 -> {
                                cooldownUntilMs = clock() + COOLDOWN_MS
                                return@withContext null
                            }
                            else -> return@withContext null
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    cooldownUntilMs = clock() + COOLDOWN_MS
                    return@withContext null
                } ?: return@withContext null

            val parsed = parseByHashResponse(responseJson)
            writeCache(cleanCrc, parsed)
            parsed
        }

    internal fun parseByHashResponse(jsonString: String): HasheousFallbackResult? {
        return runCatching {
            val root = JSONObject(jsonString)
            val attrs = root.optJSONArray("attributes")

            val attrMap = LinkedHashMap<String, JSONObject>()
            val screenshots = mutableListOf<String>()
            if (attrs != null) {
                for (i in 0 until attrs.length()) {
                    val item = attrs.optJSONObject(i) ?: continue
                    val attrName = item.optNonBlank("attributeName") ?: continue
                    if (attrName in SCREENSHOT_ATTR_NAMES) {
                        resolveImageUrl(item)?.let { screenshots.add(it) }
                    } else if (!attrMap.containsKey(attrName)) {
                        attrMap[attrName] = item
                    }
                }
            }

            val name =
                (attrMap["EnglishName"]?.optNonBlank("value") ?: root.optNonBlank("name"))
                    ?.decodeHtmlEntities()
            val description =
                (attrMap["Description"]?.optNonBlank("value") ?: attrMap["AIDescription"]?.optNonBlank("value"))
                    ?.cleanDescriptionText()
            val publisher =
                (
                    root.optJSONObject("publisher")?.optNonBlank("name")
                        ?: attrMap["Publisher"]?.optNonBlank("value")
                )?.decodeHtmlEntities()
            val developer = attrMap["Manufacturer"]?.optNonBlank("value")?.decodeHtmlEntities()
            val year =
                attrMap["Year"]?.optNonBlank("value")
                    ?: extractYearFromSignatures(root.optJSONObject("signatures"))
            val genres =
                attrMap["Tags"]?.optNonBlank("value")
                    ?.split(',', ';')
                    ?.map { it.trim().decodeHtmlEntities() }
                    ?.filter { it.isNotBlank() }
                    ?.distinct()
                    .orEmpty()
            val logoUrl = attrMap["Logo"]?.let { resolveImageUrl(it) }

            var igdbId: Long? = null
            var screenScraperGameId: String? = null
            val metadataArr = root.optJSONArray("metadata")
            if (metadataArr != null) {
                for (i in 0 until metadataArr.length()) {
                    val m = metadataArr.optJSONObject(i) ?: continue
                    val status = m.optNonBlank("status")
                    if (!status.equals("Mapped", ignoreCase = true)) continue
                    val source = m.optNonBlank("source") ?: continue
                    val extId = m.optNonBlank("immutableId") ?: m.optNonBlank("id") ?: continue
                    if (source.equals("IGDB", ignoreCase = true) && igdbId == null) {
                        igdbId = extId.toLongOrNull()
                    } else if (source.equals("ScreenScraper", ignoreCase = true) && screenScraperGameId == null) {
                        screenScraperGameId = extId
                    }
                }
            }

            val metadata =
                if (
                    name != null ||
                    description != null ||
                    screenshots.isNotEmpty() ||
                    publisher != null ||
                    developer != null ||
                    year != null ||
                    genres.isNotEmpty()
                ) {
                    AlphaLemuroidMetadata(
                        id = igdbId,
                        name = name,
                        summary = description,
                        releaseDate = year,
                        genres = genres,
                        developers = listOfNotNull(developer),
                        publishers = listOfNotNull(publisher),
                        screenshots = screenshots.distinct(),
                        logoUrl = logoUrl,
                    )
                } else {
                    null
                }

            if (metadata == null && screenScraperGameId == null && logoUrl == null) {
                null
            } else {
                HasheousFallbackResult(
                    metadata = metadata,
                    screenScraperGameId = screenScraperGameId,
                    logoFallbackUrl = logoUrl,
                )
            }
        }.getOrNull()
    }

    private fun resolveImageUrl(attr: JSONObject): String? {
        val cleanBase = baseUrl.trimEnd('/')
        val link = attr.optNonBlank("link")
        if (link != null) {
            if (link.startsWith("http://", ignoreCase = true) || link.startsWith("https://", ignoreCase = true)) {
                return link
            }
            if (link.startsWith("/")) {
                return "$cleanBase$link"
            }
        }
        val value = attr.optNonBlank("value") ?: return null
        val attrType = attr.optNonBlank("attributeType")
        return if (attrType.equals("ImageId", ignoreCase = true)) {
            "$cleanBase/api/v1/images/$value"
        } else {
            null
        }
    }

    private fun extractYearFromSignatures(signatures: JSONObject?): String? {
        if (signatures == null) return null
        val preferredSources = listOf("NoIntros", "libretro", "Redump", "FBNeo", "MAMEArcade", "ScreenScraper")
        for (sourceKey in preferredSources) {
            val arr = signatures.optJSONArray(sourceKey) ?: continue
            extractYearFromArray(arr)?.let { return it }
        }
        val keys = signatures.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val arr = signatures.optJSONArray(key) ?: continue
            extractYearFromArray(arr)?.let { return it }
        }
        return null
    }

    private fun extractYearFromArray(arr: JSONArray): String? {
        for (i in 0 until arr.length()) {
            val year =
                arr.optJSONObject(i)
                    ?.optJSONObject("game")
                    ?.optNonBlank("year")
                    ?.takeIf { it.length >= 4 }
            if (year != null) return year
        }
        return null
    }

    private fun JSONObject.optNonBlank(key: String): String? =
        optString(key).takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }

    private fun readCache(key: String): CachedEntry? {
        val now = clock()
        return synchronized(cacheLock) {
            val entry = cache[key] ?: return@synchronized null
            if (now >= entry.expiresAtMs) {
                cache.remove(key)
                null
            } else {
                entry
            }
        }
    }

    private fun writeCache(
        key: String,
        result: HasheousFallbackResult?,
    ) {
        synchronized(cacheLock) {
            cache[key] = CachedEntry(result, clock() + CACHE_TTL_MS)
        }
    }
}
