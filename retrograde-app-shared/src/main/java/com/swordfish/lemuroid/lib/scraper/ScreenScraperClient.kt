package com.swordfish.lemuroid.lib.scraper

import android.content.Context
import com.swordfish.lemuroid.common.kotlin.cleanDescriptionText
import com.swordfish.lemuroid.common.kotlin.decodeHtmlEntities
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Dispatcher
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.random.Random

class ScreenScraperClient(
    private val context: Context? = null,
    private val okHttpClient: OkHttpClient = defaultOkHttpClient(),
) {
    data class DevCredentials(
        val devId: String,
        val devPassword: String,
        val softName: String = DEFAULT_SOFTNAME,
    )

    companion object {
        private const val SS_INFO_URL = "https://neoclone.screenscraper.fr/api2/jeuInfos.php"
        private const val SS_SEARCH_URL = "https://neoclone.screenscraper.fr/api2/jeuRecherche.php"
        private const val SS_USER_INFO_URL = "https://neoclone.screenscraper.fr/api2/ssuserInfos.php"
        private const val DEFAULT_SOFTNAME = "AlphaLemuroid"
        private const val CONFIG_PREFS_NAME = "screenscraper_config_cache"
        private const val KEY_DEV_ID = "ss_cfg_devid"
        private const val KEY_DEV_PASS = "ss_cfg_devpassword"
        private const val KEY_SOFT_NAME = "ss_cfg_softname"
        private const val KEY_FETCHED_AT = "ss_cfg_stamp"
        private const val KEY_CACHE_TTL_MS = 30L * 24L * 60L * 60L * 1000L
        private const val MAX_RETRY_ATTEMPTS = 2
        const val MIN_USER_API_THREADS = 1
        const val MAX_USER_API_THREADS = 3
        const val DEFAULT_API_THREADS = 3
        private const val RECOVERY_SUCCESS_STREAK = 6
        private const val PREF_KEY_SCREENSCRAPER_THREADS = "screenscraper_threads"
        private val RETRYABLE_HTTP_CODES = setOf(429, 503)
        private val QUOTA_STOP_HTTP_CODES = setOf(401, 430, 431)
        private val ISO_ROM_EXTENSIONS = setOf(
            "iso", "chd", "bin", "cue", "pbp", "cso", "zso", "ccd", "mdf", "img", "nrg", "gdi", "cdi",
            "gcm", "tgc", "wbfs", "rvz", "wia", "ciso", "gcz",
        )
        val CONFIG_URLS = listOf(
            "https://api.alphalemuroid.workers.dev/ss/config",
            "https://api.alphalemuroid.indevs.in/ss/config",
        )
        private val CREDENTIAL_QUERY_KEYS = setOf("devid", "devpassword", "ssid", "sspassword", "softname")

        private val ROM_EXT_REGEX = Regex(
            "\\.(zip|7z|rar|nes|fds|sfc|smc|fig|swc|gb|gbc|gba|md|smd|gen|bin|cue|iso|chd|pbp|cso|zso|mdf|img|elf|n64|z64|v64|nds|3ds|cia|sms|gg|pce|ccd|ngp|ngc|ws|wsc|a26|a52|a78|lnx|dos|dosz|j64|jag|abs|cof|prg|cdi|rom|m3u|gcm|tgc|wbfs|rvz|wia|ciso|gcz|wad|vpk|pkg)$",
            RegexOption.IGNORE_CASE,
        )
        private val CATALOG_PREFIX_REGEX = Regex("^\\d{3,5}\\s*[-._]\\s*")
        private val PAREN_TAG_REGEX = Regex("\\s*\\([^)]*\\)")
        private val BRACKET_TAG_REGEX = Regex("\\s*\\[[^]]*]")
        private val SEPARATOR_REGEX = Regex("[_\\-]+")
        private val MULTI_SPACE_REGEX = Regex("\\s+")
        private val DIACRITIC_REGEX = Regex("[\\u0300-\\u036f]")
        private val PUNCTUATION_STRIP_REGEX = Regex("['’:.!,&]")
        private val WORD_THE_REGEX = Regex("\\bthe\\b")
        private val NON_ALNUM_REGEX = Regex("[^a-z0-9]+")
        private val DIGITS_ONLY_REGEX = Regex("^\\d+$")
        private val ROMAN_MAP = mapOf(
            "ii" to "2",
            "iii" to "3",
            "iv" to "4",
            "v" to "5",
            "vi" to "6",
            "vii" to "7",
            "viii" to "8",
            "ix" to "9",
            "x" to "10",
        )

        private class DynamicThreadGate(initialLimit: Int = DEFAULT_API_THREADS) {
            private val lock = Any()
            private var maxConfiguredLimit = initialLimit.coerceIn(MIN_USER_API_THREADS, MAX_USER_API_THREADS)
            private var limit = maxConfiguredLimit
            private var inUse = 0
            private var consecutiveSuccesses = 0
            private val waiters = ArrayDeque<CompletableDeferred<Unit>>()

            suspend fun <T> withPermit(block: suspend () -> T): T {
                acquire()
                return try {
                    block()
                } finally {
                    release()
                }
            }

            private suspend fun acquire() {
                val waiter = synchronized(lock) {
                    if (inUse < limit && waiters.isEmpty()) {
                        inUse++
                        null
                    } else {
                        CompletableDeferred<Unit>().also { waiters.addLast(it) }
                    }
                } ?: return

                try {
                    waiter.await()
                } catch (e: CancellationException) {
                    synchronized(lock) {
                        val stillQueued = waiters.remove(waiter)
                        if (!stillQueued && waiter.isCompleted && !waiter.isCancelled) {
                            if (inUse > 0) inUse--
                            drainWaitersLocked()
                        }
                    }
                    throw e
                }
            }

            private fun release() {
                synchronized(lock) {
                    if (inUse > 0) inUse--
                    drainWaitersLocked()
                }
            }

            fun updateLimit(newLimit: Int) {
                val clamped = newLimit.coerceIn(MIN_USER_API_THREADS, MAX_USER_API_THREADS)
                synchronized(lock) {
                    maxConfiguredLimit = clamped
                    consecutiveSuccesses = 0
                    if (clamped != limit) {
                        limit = clamped
                        drainWaitersLocked()
                    }
                }
            }

            fun stepDownOnRateLimit() {
                synchronized(lock) {
                    consecutiveSuccesses = 0
                    if (limit > 1) {
                        limit--
                    }
                }
            }

            fun recordSuccess() {
                synchronized(lock) {
                    if (limit < maxConfiguredLimit) {
                        consecutiveSuccesses++
                        if (consecutiveSuccesses >= RECOVERY_SUCCESS_STREAK) {
                            consecutiveSuccesses = 0
                            limit++
                            drainWaitersLocked()
                        }
                    } else {
                        consecutiveSuccesses = 0
                    }
                }
            }

            private fun drainWaitersLocked() {
                while (inUse < limit && waiters.isNotEmpty()) {
                    val next = waiters.removeFirst()
                    if (next.complete(Unit)) {
                        inUse++
                    }
                }
            }
        }

        private val apiThreadGate = DynamicThreadGate(DEFAULT_API_THREADS)
        private val threadGateKeyLock = Any()

        @Volatile
        private var lastThreadGateKey: String? = null

        private val credsMutex = Mutex()
        private val blockingCredsLock = Any()

        @Volatile
        private var cachedDevCreds: DevCredentials? = null

        @Volatile
        private var cachedDevCredsStamp: Long = 0L

        private val sharedHttpClient: OkHttpClient by lazy { defaultOkHttpClient() }

        private fun defaultOkHttpClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val request = chain.request().newBuilder()
                        .header("User-Agent", DEFAULT_SOFTNAME)
                        .build()
                    chain.proceed(request)
                }
                .dispatcher(
                    Dispatcher().apply {
                        maxRequests = 32
                        maxRequestsPerHost = 12
                    },
                )
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(45, TimeUnit.SECONDS)
                .build()
        }

        fun cleanSearchTitle(raw: String?): String {
            if (raw.isNullOrBlank()) return ""
            return raw
                .trim()
                .replace(ROM_EXT_REGEX, "")
                .replace(CATALOG_PREFIX_REGEX, "")
                .replace(PAREN_TAG_REGEX, "")
                .replace(BRACKET_TAG_REGEX, "")
                .replace(SEPARATOR_REGEX, " ")
                .replace(MULTI_SPACE_REGEX, " ")
                .trim()
        }

        internal fun normalizeComparable(raw: String?): String {
            val cleaned = cleanSearchTitle(raw)
            if (cleaned.isEmpty()) return ""
            val decomposed = Normalizer.normalize(cleaned, Normalizer.Form.NFD)
            return DIACRITIC_REGEX.replace(decomposed, "")
                .lowercase(Locale.ROOT)
                .replace(PUNCTUATION_STRIP_REGEX, "")
                .replace(WORD_THE_REGEX, " ")
                .replace(NON_ALNUM_REGEX, " ")
                .replace(MULTI_SPACE_REGEX, " ")
                .trim()
        }

        internal fun extractNumberTokens(normalizedTitle: String): String {
            return normalizedTitle
                .split(' ')
                .filter { it.isNotEmpty() }
                .map { ROMAN_MAP[it] ?: it }
                .filter { DIGITS_ONLY_REGEX.matches(it) }
                .joinToString(",")
        }

        internal fun scoreTitleMatch(queryTitle: String, candidateTitle: String): Int {
            val target = normalizeComparable(queryTitle)
            val cand = normalizeComparable(candidateTitle)
            if (target.isEmpty() || cand.isEmpty() || target.length < 2) return 0

            if (target == cand) return 100

            if (extractNumberTokens(target) != extractNumberTokens(cand)) {
                return 0
            }

            val targetSet = target.split(' ').filter { it.isNotEmpty() }.toSet()
            val candSet = cand.split(' ').filter { it.isNotEmpty() }.toSet()
            if (targetSet.isEmpty() || candSet.isEmpty()) return 0

            val common = targetSet.count { it in candSet }
            val targetCoverage = common.toDouble() / targetSet.size.toDouble()
            val candCoverage = common.toDouble() / candSet.size.toDouble()

            return if (targetCoverage == 1.0 && candCoverage >= 0.75) 85 else 0
        }

        fun isBrokenNonGameTitle(title: String?): Boolean {
            val trimmed = title?.decodeHtmlEntities()?.trim().orEmpty()
            if (trimmed.isEmpty()) return false
            return trimmed.equals("ZZZ", ignoreCase = true) ||
                trimmed.startsWith("ZZZ:", ignoreCase = true) ||
                trimmed.startsWith("ZZZ ", ignoreCase = true) ||
                trimmed.startsWith("ZZZ(notgame)", ignoreCase = true)
        }

        private fun isNonGameEntry(jeu: JSONObject): Boolean {
            val rawNotGame =
                when (val value = jeu.opt("notgame")) {
                    is JSONObject -> value.opt("text")
                    else -> value
                }
            val flaggedNotGame =
                when (rawNotGame) {
                    is Boolean -> rawNotGame
                    is Number -> rawNotGame.toInt() == 1
                    is String -> rawNotGame.trim().let { it.equals("true", ignoreCase = true) || it == "1" }
                    else -> false
                }
            if (flaggedNotGame) return true
            return titlesOf(jeu).any {
                it.decodeHtmlEntities().trim().startsWith("ZZZ(notgame)", ignoreCase = true)
            }
        }

        internal fun pickBestScreenScraperMatch(jeuxRaw: Any?, searchTitle: String): JSONObject? {
            val list: List<JSONObject> = when (jeuxRaw) {
                is JSONArray -> (0 until jeuxRaw.length()).mapNotNull { jeuxRaw.optJSONObject(it) }
                is JSONObject -> listOf(jeuxRaw)
                else -> return null
            }
            if (list.isEmpty()) return null

            var best: JSONObject? = null
            var bestScore = 0

            for (jeu in list) {
                if (isNonGameEntry(jeu)) continue
                var jeuScore = 0
                for (cand in titlesOf(jeu)) {
                    jeuScore = maxOf(jeuScore, scoreTitleMatch(searchTitle, cand))
                }

                if (jeuScore > bestScore) {
                    bestScore = jeuScore
                    best = jeu
                }
            }

            return if (bestScore >= 85) best else null
        }

        private fun titlesOf(jeu: JSONObject): List<String> {
            val titles = mutableListOf<String>()
            val noms = jeu.optJSONArray("noms")
            if (noms != null) {
                for (i in 0 until noms.length()) {
                    val text = noms.optJSONObject(i)?.optString("text")?.takeIf { it.isNotBlank() }
                    if (text != null) titles.add(text)
                }
            }
            jeu.optString("nom").takeIf { it.isNotBlank() }?.let { titles.add(it) }
            return titles
        }

        private fun isWrongJavaGame(
            jeu: JSONObject,
            ownTitles: List<String>,
            cleanCrc: String?,
        ): Boolean {
            val rom = jeu.optJSONObject("rom")
            val knownFileName =
                rom?.optString("romfilename")
                    ?.takeIf { cleanCrc != null && rom.optString("romcrc").equals(cleanCrc, ignoreCase = true) }
                    ?.let { JavaGameMatcher.titleFromFileName(it) }
            return !JavaGameMatcher.isSameGame(ownTitles + listOfNotNull(knownFileName), titlesOf(jeu))
        }

        private fun rewriteLegacyProxyMedia(url: HttpUrl): HttpUrl? {
            val isLegacyProxyMedia = url.host.contains("alphalemuroid.", ignoreCase = true) &&
                url.encodedPath.startsWith("/screenscraper/media", ignoreCase = true)
            if (!isLegacyProxyMedia) return null
            val systemEid = url.queryParameter("systemeid")
            val jeuId = url.queryParameter("jeuid")
            val media = url.queryParameter("media")
            if (systemEid.isNullOrBlank() || jeuId.isNullOrBlank() || media.isNullOrBlank()) return null
            val endpoint = resolveDirectMediaEndpoint(media)
            return "https://neoclone.screenscraper.fr/api2/$endpoint".toHttpUrlOrNull()!!
                .newBuilder()
                .addQueryParameter("systemeid", systemEid)
                .addQueryParameter("jeuid", jeuId)
                .addQueryParameter("media", media)
                .build()
        }

        fun sanitizeMediaUrl(rawUrl: String): String {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty() || trimmed.equals("null", ignoreCase = true)) return ""
            val parsed = trimmed.toHttpUrlOrNull() ?: return trimmed
            val targetUrl = rewriteLegacyProxyMedia(parsed) ?: parsed
            if (!targetUrl.host.contains("screenscraper.fr", ignoreCase = true)) {
                return trimmed
            }
            val builder = targetUrl.newBuilder()
            CREDENTIAL_QUERY_KEYS.forEach { builder.removeAllQueryParameters(it) }
            return builder.build().toString()
        }

        fun invalidateCachedDevCreds(context: Context? = null) {
            synchronized(blockingCredsLock) {
                cachedDevCreds = null
                cachedDevCredsStamp = 0L
                context?.getSharedPreferences(CONFIG_PREFS_NAME, Context.MODE_PRIVATE)
                    ?.edit()
                    ?.clear()
                    ?.apply()
            }
        }

        fun getUserCredentials(context: Context?): Pair<String, String>? {
            val ctx = context ?: return null
            val appPrefs = runCatching { SharedPreferencesHelper.getSharedPreferences(ctx) }.getOrNull() ?: return null
            val user = appPrefs.getString("screenscraper_user", "").orEmpty().trim()
            val pass = appPrefs.getString("screenscraper_password", "").orEmpty().trim()
            return if (user.isNotEmpty() && pass.isNotEmpty()) user to pass else null
        }

        fun getConfiguredApiThreads(context: Context?): Int {
            val ctx = context ?: return DEFAULT_API_THREADS
            val appPrefs = runCatching { SharedPreferencesHelper.getSharedPreferences(ctx) }.getOrNull()
                ?: return DEFAULT_API_THREADS
            val raw = appPrefs.getString(PREF_KEY_SCREENSCRAPER_THREADS, "")?.trim().orEmpty()
            val parsed = raw.toIntOrNull() ?: return DEFAULT_API_THREADS
            return parsed.coerceIn(MIN_USER_API_THREADS, MAX_USER_API_THREADS)
        }

        fun refreshThreadLimit(context: Context?) {
            val configured = getConfiguredApiThreads(context)
            synchronized(threadGateKeyLock) {
                lastThreadGateKey = null
            }
            apiThreadGate.updateLimit(configured)
        }

        private fun readCustomDevCredsFromPrefs(context: Context): DevCredentials? {
            val appPrefs = runCatching { SharedPreferencesHelper.getSharedPreferences(context) }.getOrNull()
            val customId = appPrefs?.getString("screenscraper_devid", "").orEmpty().trim()
            val customPass = appPrefs?.getString("screenscraper_devpassword", "").orEmpty().trim()
            return if (customId.isNotEmpty() && customPass.isNotEmpty()) {
                DevCredentials(customId, customPass, DEFAULT_SOFTNAME)
            } else null
        }

        private fun readDevCredsFromPrefs(context: Context): DevCredentials? {
            readCustomDevCredsFromPrefs(context)?.let { return it }

            val prefs = context.getSharedPreferences(CONFIG_PREFS_NAME, Context.MODE_PRIVATE)
            val stamp = prefs.getLong(KEY_FETCHED_AT, 0L)
            val now = System.currentTimeMillis()
            if (now - stamp >= KEY_CACHE_TTL_MS) return null
            val devId = prefs.getString(KEY_DEV_ID, "").orEmpty().trim()
            val devPass = prefs.getString(KEY_DEV_PASS, "").orEmpty().trim()
            val softName = prefs.getString(KEY_SOFT_NAME, DEFAULT_SOFTNAME).orEmpty().trim().ifBlank { DEFAULT_SOFTNAME }
            return if (devId.isNotEmpty() && devPass.isNotEmpty()) {
                DevCredentials(devId, devPass, softName)
            } else null
        }

        private fun persistDevCreds(context: Context?, creds: DevCredentials) {
            val now = System.currentTimeMillis()
            cachedDevCreds = creds
            cachedDevCredsStamp = now
            context?.getSharedPreferences(CONFIG_PREFS_NAME, Context.MODE_PRIVATE)
                ?.edit()
                ?.putString(KEY_DEV_ID, creds.devId)
                ?.putString(KEY_DEV_PASS, creds.devPassword)
                ?.putString(KEY_SOFT_NAME, creds.softName)
                ?.putLong(KEY_FETCHED_AT, now)
                ?.apply()
        }

        private fun fetchDevCredsBlockingFromNetwork(client: OkHttpClient, context: Context?): DevCredentials? {
            for (configUrl in CONFIG_URLS) {
                val parsed = runCatching {
                    val req = Request.Builder()
                        .url(configUrl)
                        .header("User-Agent", DEFAULT_SOFTNAME)
                        .get()
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            Timber.tag("ScreenScraperClient").w("Dev creds fetch failed: HTTP %d from %s", resp.code, req.url.host)
                            return@use null
                        }
                        val body = resp.body?.string() ?: return@use null
                        val obj = JSONObject(body)
                        val devId = obj.optString("devid").trim()
                        val devPass = obj.optString("devpassword").trim()
                        val softName = obj.optString("softname").trim().ifBlank { DEFAULT_SOFTNAME }
                        if (devId.isNotEmpty() && devPass.isNotEmpty()) {
                            DevCredentials(devId, devPass, softName)
                        } else null
                    }
                }.onFailure {
                    if (it is CancellationException) throw it
                    Timber.tag("ScreenScraperClient").w("Dev creds fetch error: %s", it.javaClass.simpleName)
                }.getOrNull()
                if (parsed != null) {
                    persistDevCreds(context, parsed)
                    return parsed
                }
            }
            return null
        }

        fun getDevCredsBlocking(
            context: Context? = null,
            forceRefresh: Boolean = false,
            client: OkHttpClient = sharedHttpClient,
        ): DevCredentials? {
            if (context != null) {
                readCustomDevCredsFromPrefs(context)?.let { return it }
            }
            val now = System.currentTimeMillis()
            if (!forceRefresh) {
                val mem = cachedDevCreds
                if (mem != null && now - cachedDevCredsStamp < KEY_CACHE_TTL_MS) {
                    return mem
                }
                if (context != null) {
                    readDevCredsFromPrefs(context)?.let {
                        cachedDevCreds = it
                        cachedDevCredsStamp = now
                        return it
                    }
                }
            }
            synchronized(blockingCredsLock) {
                if (!forceRefresh) {
                    val mem = cachedDevCreds
                    if (mem != null && System.currentTimeMillis() - cachedDevCredsStamp < KEY_CACHE_TTL_MS) {
                        return mem
                    }
                }
                return fetchDevCredsBlockingFromNetwork(client, context)
            }
        }

        private fun resolveDirectMediaEndpoint(mediaParam: String?): String {
            val lower = mediaParam.orEmpty().lowercase(Locale.ROOT)
            return when {
                lower.startsWith("manuel") -> "mediaManuelJeu.php"
                lower.startsWith("video") -> "mediaVideoJeu.php"
                else -> "mediaJeu.php"
            }
        }

        fun resolvePlayableVideoUrl(rawUrl: String, context: Context? = null): String {
            val parsed = rawUrl.trim().toHttpUrlOrNull() ?: return rawUrl
            return attachCredentialsIfNeeded(parsed, context).toString()
        }

        fun attachCredentialsIfNeeded(
            url: HttpUrl,
            context: Context? = null,
            userId: String? = null,
            userPass: String? = null,
        ): HttpUrl {
            val isLegacyProxyMedia = url.host.contains("alphalemuroid.", ignoreCase = true) &&
                url.encodedPath.startsWith("/screenscraper/media", ignoreCase = true)

            val targetUrl = if (isLegacyProxyMedia) {
                rewriteLegacyProxyMedia(url) ?: return url
            } else {
                url
            }

            if (!targetUrl.host.contains("screenscraper.fr", ignoreCase = true) ||
                !targetUrl.encodedPath.contains("/api2/", ignoreCase = true) ||
                !targetUrl.encodedPath.endsWith(".php", ignoreCase = true)
            ) {
                return targetUrl
            }

            val hasDevId = !targetUrl.queryParameter("devid").isNullOrBlank() &&
                !targetUrl.queryParameter("devpassword").isNullOrBlank()
            val creds = if (hasDevId) null else getDevCredsBlocking(context)
            val storedUserCreds = getUserCredentials(context)
            val effectiveUser = userId?.trim()?.takeIf { it.isNotEmpty() } ?: storedUserCreds?.first
            val effectivePass = userPass?.trim()?.takeIf { it.isNotEmpty() } ?: storedUserCreds?.second

            val builder = targetUrl.newBuilder()
            if (creds != null) {
                builder.setQueryParameter("devid", creds.devId)
                builder.setQueryParameter("devpassword", creds.devPassword)
                if (targetUrl.queryParameter("softname").isNullOrBlank()) {
                    builder.setQueryParameter("softname", creds.softName)
                }
            }
            if (!effectiveUser.isNullOrBlank() && !effectivePass.isNullOrBlank()) {
                builder.setQueryParameter("ssid", effectiveUser)
                builder.setQueryParameter("sspassword", effectivePass)
            }
            return builder.build()
        }
    }

    suspend fun resolveDevCreds(
        forceRefresh: Boolean = false,
        customDevId: String? = null,
        customDevPassword: String? = null,
    ): DevCredentials? = withContext(Dispatchers.IO) {
        val customId = customDevId?.trim().orEmpty()
        val customPass = customDevPassword?.trim().orEmpty()
        if (customId.isNotEmpty() && customPass.isNotEmpty()) {
            return@withContext DevCredentials(customId, customPass, DEFAULT_SOFTNAME)
        }
        credsMutex.withLock {
            getDevCredsBlocking(context, forceRefresh = forceRefresh, client = okHttpClient)
        }
    }

    suspend fun ensureDevCredsLoaded(): Boolean {
        return resolveDevCreds(forceRefresh = false) != null
    }

    private fun buildBaseUrlBuilder(
        baseUrl: String,
        creds: DevCredentials,
        systemEid: Int,
        userId: String?,
        userPass: String?,
    ): HttpUrl.Builder {
        val builder = baseUrl.toHttpUrlOrNull()!!.newBuilder()
            .addQueryParameter("devid", creds.devId)
            .addQueryParameter("devpassword", creds.devPassword)
            .addQueryParameter("softname", creds.softName)
            .addQueryParameter("output", "json")
            .addQueryParameter("systemeid", systemEid.toString())
        if (!userId.isNullOrBlank() && !userPass.isNullOrBlank()) {
            builder.addQueryParameter("ssid", userId.trim())
            builder.addQueryParameter("sspassword", userPass.trim())
        }
        return builder
    }

    private fun parseJsonObjectSafe(rawBody: String?): JSONObject? {
        if (rawBody.isNullOrBlank()) return null
        val start = rawBody.indexOf('{')
        if (start < 0) return null
        val trimmed = if (start > 0) rawBody.substring(start) else rawBody
        return runCatching { JSONObject(trimmed) }.getOrNull()
    }

    private suspend fun executeSsGet(url: HttpUrl): Pair<Int, String?> {
        for (attempt in 0..MAX_RETRY_ATTEMPTS) {
            var retryDelayMs: Long? = null
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", DEFAULT_SOFTNAME)
                    .get()
                    .build()
                okHttpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        apiThreadGate.recordSuccess()
                        return resp.code to resp.body?.string()
                    }
                    if (resp.code !in RETRYABLE_HTTP_CODES || attempt == MAX_RETRY_ATTEMPTS) {
                        if (resp.code == 429) {
                            apiThreadGate.stepDownOnRateLimit()
                        }
                        Timber.tag("ScreenScraperClient").w(
                            "ScreenScraper HTTP %d on %s (attempt=%d)",
                            resp.code,
                            url.encodedPath,
                            attempt + 1,
                        )
                        return resp.code to null
                    }
                    val retryAfterSec = resp.header("Retry-After")?.toLongOrNull()
                    retryDelayMs = if (resp.code == 429) {
                        apiThreadGate.stepDownOnRateLimit()
                        retryAfterSec?.times(1000L)?.coerceIn(1000L, 10000L)
                            ?: (1500L * (attempt + 1) + Random.nextLong(250L, 650L))
                    } else {
                        retryAfterSec?.times(1000L)?.coerceIn(600L, 8000L)
                            ?: (1000L * (attempt + 1) + Random.nextLong(150L, 450L))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (attempt == MAX_RETRY_ATTEMPTS) {
                    Timber.tag("ScreenScraperClient").w("Request failed on %s: %s", url.encodedPath, t.javaClass.simpleName)
                    return 0 to null
                }
                retryDelayMs = 450L * (attempt + 1)
            }
            if (retryDelayMs != null) {
                delay(retryDelayMs)
            }
        }
        return 0 to null
    }

    private fun syncThreadGateIdentity(creds: DevCredentials, cleanUser: String?) {
        val configuredThreads = getConfiguredApiThreads(context)
        val gateKey = "${creds.devId}:${cleanUser.orEmpty()}:$configuredThreads"
        synchronized(threadGateKeyLock) {
            if (lastThreadGateKey != gateKey) {
                lastThreadGateKey = gateKey
                apiThreadGate.updateLimit(configuredThreads)
            }
        }
    }

    private suspend fun executeWithCredsRefresh(
        cleanUser: String?,
        customDevId: String?,
        customDevPassword: String?,
        buildUrl: (DevCredentials) -> HttpUrl,
    ): Pair<Int, String?> {
        val initialCreds = resolveDevCreds(
            forceRefresh = false,
            customDevId = customDevId,
            customDevPassword = customDevPassword,
        ) ?: return 0 to null

        syncThreadGateIdentity(initialCreds, cleanUser)

        return apiThreadGate.withPermit {
            val result = executeSsGet(buildUrl(initialCreds))
            if (result.first == 403 && customDevId.isNullOrBlank() && customDevPassword.isNullOrBlank()) {
                val refreshedCreds = resolveDevCreds(forceRefresh = true) ?: return@withPermit result
                if (refreshedCreds != initialCreds) {
                    return@withPermit executeSsGet(buildUrl(refreshedCreds))
                }
            }
            result
        }
    }

    private suspend fun fetchGameByIdInternal(
        systemEid: Int,
        gameId: String,
        cleanUser: String?,
        cleanPass: String?,
        effectiveGateUser: String?,
        customDevId: String?,
        customDevPassword: String?,
    ): Pair<Int, JSONObject?> {
        val cleanId = gameId.trim().takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
            ?: return 0 to null
        val (code, body) = executeWithCredsRefresh(effectiveGateUser, customDevId, customDevPassword) { creds ->
            buildBaseUrlBuilder(SS_INFO_URL, creds, systemEid, cleanUser, cleanPass)
                .addQueryParameter("gameid", cleanId)
                .build()
        }
        if (code in QUOTA_STOP_HTTP_CODES) return code to null
        val json = parseJsonObjectSafe(body)
        return code to json?.optJSONObject("response")?.optJSONObject("jeu")
    }

    suspend fun scrapeGame(
        systemId: String,
        fileName: String,
        fallbackTitle: String? = null,
        crc32: String? = null,
        fileSizeBytes: Long? = null,
        userId: String? = null,
        userPassword: String? = null,
        customDevId: String? = null,
        customDevPassword: String? = null,
    ): JSONObject? = withContext(Dispatchers.IO) {
        val systemEid = ScreenScraperSystemMapper.getSystemEid(systemId) ?: return@withContext null
        val storedCreds = getUserCredentials(context)
        val cleanUser = userId?.trim()?.takeIf { it.isNotEmpty() } ?: storedCreds?.first
        val cleanPass = userPassword?.trim()?.takeIf { it.isNotEmpty() } ?: storedCreds?.second
        val effectiveGateUser = if (cleanUser != null && cleanPass != null) cleanUser else null
        val cleanCrc = crc32?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.isNotEmpty() && it != "0" }
        val cleanRomName = fileName
            .trim()
            .substringAfterLast('/')
            .substringAfterLast('\\')
        val romExt = cleanRomName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val romType = if (romExt in ISO_ROM_EXTENSIONS) "iso" else "rom"
        val isJavaGame = systemId.equals(SystemID.J2ME.dbname, ignoreCase = true)
        val cleanRomTitle =
            if (isJavaGame) JavaGameMatcher.titleFromFileName(cleanRomName) else cleanSearchTitle(cleanRomName)
        val cleanFallback =
            fallbackTitle
                ?.takeUnless(::isBrokenNonGameTitle)
                ?.let(::cleanSearchTitle)
                ?.takeUnless(::isBrokenNonGameTitle)
                ?.takeIf { it.isNotBlank() }
                ?: cleanRomTitle

        if (cleanRomName.isNotEmpty()) {
            val (infoCode, infoBody) = executeWithCredsRefresh(effectiveGateUser, customDevId, customDevPassword) { creds ->
                buildBaseUrlBuilder(SS_INFO_URL, creds, systemEid, cleanUser, cleanPass).apply {
                    addQueryParameter("romnom", cleanRomName)
                    addQueryParameter("romtype", romType)
                    if (cleanCrc != null) addQueryParameter("crc", cleanCrc)
                    if (fileSizeBytes != null && fileSizeBytes > 0L) {
                        addQueryParameter("romtaille", fileSizeBytes.toString())
                    }
                }.build()
            }
            if (infoCode in QUOTA_STOP_HTTP_CODES) return@withContext null
            val infoJson = parseJsonObjectSafe(infoBody)
            val hashJeu = infoJson?.optJSONObject("response")?.optJSONObject("jeu")
            if (hashJeu != null) {
                if (isNonGameEntry(hashJeu)) {
                    Timber.tag("ScreenScraperClient").i(
                        "Ignoring non-game match %s for %s",
                        titlesOf(hashJeu).firstOrNull(),
                        cleanRomName,
                    )
                } else if (!isJavaGame || !isWrongJavaGame(hashJeu, listOf(cleanFallback, cleanRomTitle), cleanCrc)) {
                    return@withContext hashJeu
                } else {
                    Timber.tag("ScreenScraperClient").i(
                        "Ignoring match %s for %s",
                        titlesOf(hashJeu).firstOrNull(),
                        cleanRomName,
                    )
                }
            }
        }

        val alternativeTitle =
            if (isJavaGame) JavaGameMatcher.alternativeTitle(cleanFallback, cleanRomName) else cleanRomTitle
        val searchCandidates = listOf(cleanFallback, cleanRomTitle, alternativeTitle)
            .map { it.trim() }
            .filter { it.length >= 2 && !isBrokenNonGameTitle(it) }
            .distinctBy { it.lowercase(Locale.ROOT) }

        var bestMatch: JSONObject? = null
        for (queryTitle in searchCandidates) {
            val (searchCode, searchBody) = executeWithCredsRefresh(effectiveGateUser, customDevId, customDevPassword) { creds ->
                buildBaseUrlBuilder(SS_SEARCH_URL, creds, systemEid, cleanUser, cleanPass)
                    .addQueryParameter("recherche", queryTitle)
                    .build()
            }
            if (searchCode in QUOTA_STOP_HTTP_CODES) return@withContext null
            val searchJson = parseJsonObjectSafe(searchBody)
            val jeuxRaw = searchJson?.optJSONObject("response")?.opt("jeux")
            bestMatch = pickBestScreenScraperMatch(jeuxRaw, queryTitle)
            if (bestMatch != null) break
        }
        if (bestMatch == null) return@withContext null

        val gameId = bestMatch.optString("id").trim()
        if (gameId.isEmpty()) return@withContext null

        val (_, enrichedJeu) = fetchGameByIdInternal(
            systemEid = systemEid,
            gameId = gameId,
            cleanUser = cleanUser,
            cleanPass = cleanPass,
            effectiveGateUser = effectiveGateUser,
            customDevId = customDevId,
            customDevPassword = customDevPassword,
        )
        val resolvedJeu = enrichedJeu ?: bestMatch
        if (isNonGameEntry(resolvedJeu)) {
            Timber.tag("ScreenScraperClient").i(
                "Ignoring non-game enriched match %s for %s",
                titlesOf(resolvedJeu).firstOrNull(),
                cleanRomName,
            )
            return@withContext null
        }
        resolvedJeu
    }

    sealed interface AccountVerifyResult {
        data class Success(val username: String, val maxThreads: Int) : AccountVerifyResult
        data class InvalidCredentials(val message: String? = null) : AccountVerifyResult
        data class ServerBusy(val httpCode: Int) : AccountVerifyResult
        data class NetworkError(val message: String? = null) : AccountVerifyResult
    }

    suspend fun verifyUserCredentials(
        userId: String,
        userPassword: String,
        customDevId: String? = null,
        customDevPassword: String? = null,
    ): AccountVerifyResult = withContext(Dispatchers.IO) {
        val cleanUser = userId.trim()
        val cleanPass = userPassword.trim()
        if (cleanUser.isEmpty() || cleanPass.isEmpty()) {
            return@withContext AccountVerifyResult.InvalidCredentials("Username and password required")
        }

        val initialCreds = resolveDevCreds(
            forceRefresh = false,
            customDevId = customDevId,
            customDevPassword = customDevPassword,
        ) ?: return@withContext AccountVerifyResult.NetworkError("Failed to load developer credentials")

        fun executeCheck(creds: DevCredentials): Triple<Int, String?, Throwable?> {
            val url = SS_USER_INFO_URL.toHttpUrlOrNull()!!.newBuilder()
                .addQueryParameter("devid", creds.devId)
                .addQueryParameter("devpassword", creds.devPassword)
                .addQueryParameter("softname", creds.softName)
                .addQueryParameter("output", "json")
                .addQueryParameter("ssid", cleanUser)
                .addQueryParameter("sspassword", cleanPass)
                .build()
            return try {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", DEFAULT_SOFTNAME)
                    .get()
                    .build()
                okHttpClient.newCall(req).execute().use { resp ->
                    Triple(resp.code, resp.body?.string(), null)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Triple(0, null, t)
            }
        }

        var (code, body, err) = executeCheck(initialCreds)
        val isDevError = code == 403 && body?.contains("devid", ignoreCase = true) == true
        if (isDevError && customDevId.isNullOrBlank() && customDevPassword.isNullOrBlank()) {
            val refreshed = resolveDevCreds(forceRefresh = true)
            if (refreshed != null && refreshed != initialCreds) {
                val retried = executeCheck(refreshed)
                code = retried.first
                body = retried.second
                err = retried.third
            }
        }

        if (code in 200..299) {
            val json = parseJsonObjectSafe(body)
            val ssuser = json?.optJSONObject("response")?.optJSONObject("ssuser")
            if (ssuser != null) {
                val resolvedName = ssuser.optString("id").trim().ifBlank { cleanUser }
                val threads = ssuser.optString("maxthreads").trim().toIntOrNull()?.coerceAtLeast(1) ?: 1
                syncThreadGateIdentity(initialCreds, cleanUser)
                return@withContext AccountVerifyResult.Success(resolvedName, threads)
            }
            return@withContext AccountVerifyResult.InvalidCredentials()
        }

        return@withContext when (code) {
            400, 403 -> AccountVerifyResult.InvalidCredentials()
            401, 429, 430, 431, 503 -> AccountVerifyResult.ServerBusy(code)
            else -> AccountVerifyResult.NetworkError(err?.message ?: if (code > 0) "HTTP $code" else null)
        }
    }

    @Suppress("UNUSED_PARAMETER")
    fun parseJeuJsonObject(
        jeu: JSONObject,
        systemEid: Int,
        boxArtFormat: String = "2D",
        mediaSources: Set<String> = emptySet(),
        logoQuality: MediaQuality = MediaQuality.DEFAULT,
        videoQuality: MediaQuality = MediaQuality.DEFAULT,
    ): ScrapedGameData {
        val preferredRegions = listOf("us", "wor", "ss", "eu", "jp")

    
        val nomsArray = jeu.optJSONArray("noms")
        var title: String? = null
        if (nomsArray != null) {
            for (region in preferredRegions) {
                for (i in 0 until nomsArray.length()) {
                    val obj = nomsArray.optJSONObject(i) ?: continue
                    val r = obj.optString("region").lowercase(Locale.ROOT)
                    val t = obj.optString("text")
                    if (r == region && t.isNotBlank()) {
                        title = t
                        break
                    }
                }
                if (title != null) break
            }
            if (title == null && nomsArray.length() > 0) {
                title = nomsArray.optJSONObject(0)?.optString("text")?.takeIf { it.isNotBlank() }
            }
        }
        if (title.isNullOrBlank()) {
            title = jeu.optScalarText("nom")
        }
        title = title?.decodeHtmlEntities()?.takeUnless(::isBrokenNonGameTitle)

  
        val synArray = jeu.optJSONArray("synopsis")
        var synopsis: String? = null
        if (synArray != null) {
            for (i in 0 until synArray.length()) {
                val obj = synArray.optJSONObject(i) ?: continue
                val l = obj.optString("langue").lowercase(Locale.ROOT)
                val t = obj.optScalarText("text")
                if (l == "en" && t != null) {
                    synopsis = t
                    break
                }
            }
            if (synopsis == null && synArray.length() > 0) {
                synopsis = synArray.optJSONObject(0)?.optScalarText("text")
            }
        }
        if (synopsis.isNullOrBlank()) {
            synopsis = jeu.optScalarText("synopsis")
        }
        synopsis = synopsis?.cleanDescriptionText()

        val developer = (jeu.optJSONObject("developpeur")?.optScalarText("text")
            ?: jeu.optScalarText("developpeur"))?.decodeHtmlEntities()
        val publisher = (jeu.optJSONObject("editeur")?.optScalarText("text")
            ?: jeu.optScalarText("editeur"))?.decodeHtmlEntities()

        val datesArray = jeu.optJSONArray("dates")
        var releaseDate: String? = null
        if (datesArray != null) {
            for (region in preferredRegions) {
                for (i in 0 until datesArray.length()) {
                    val obj = datesArray.optJSONObject(i) ?: continue
                    val r = obj.optString("region").lowercase(Locale.ROOT)
                    val t = obj.optScalarText("text")
                    if (r == region && t != null) {
                        releaseDate = t
                        break
                    }
                }
                if (releaseDate != null) break
            }
            if (releaseDate == null && datesArray.length() > 0) {
                releaseDate = datesArray.optJSONObject(0)?.optScalarText("text")
            }
        }
        if (releaseDate.isNullOrBlank()) {
            releaseDate = jeu.optScalarText("date")
        }

        val players = jeu.optJSONObject("joueurs")?.optScalarText("text")
            ?: jeu.optScalarText("joueurs")

        val noteObj = jeu.optJSONObject("note")
        val noteStr = noteObj?.optString("text")?.takeIf { it.isNotBlank() }
            ?: noteObj?.optString("id")?.takeIf { it.isNotBlank() }
            ?: jeu.optString("note").takeIf { it.isNotBlank() && it != "null" }
            ?: jeu.optString("notefouineur").takeIf { it.isNotBlank() && it != "null" }
        val rawNote = noteStr?.toFloatOrNull() ?: if (jeu.has("note")) {
            jeu.optDouble("note", -1.0).takeIf { it >= 0 }?.toFloat()
        } else null
        val rating = rawNote?.let {
            if (it > 5.0f) it / 4.0f else it
        } ?: -1.0f

        val topStaffRaw = jeu.optJSONObject("topstaff")?.optString("text")?.trim()
            ?: jeu.optString("topstaff").trim()
        val isTopStaff = topStaffRaw == "1" || topStaffRaw.equals("true", ignoreCase = true)

        val genres = extractLocalizedNames(jeu.optJSONArray("genres"), listOf("en"))
        val families = extractLocalizedNames(jeu.optJSONArray("familles"), listOf("en", "fr"))

        val mediasArray = jeu.optJSONArray("medias")
        val medias = mutableListOf<ScreenScraperMedia>()
        if (mediasArray != null) {
            for (i in 0 until mediasArray.length()) {
                val m = mediasArray.optJSONObject(i) ?: continue
                val url = sanitizeMediaUrl(m.optScalarText("url").orEmpty())
                if (url.isNotBlank()) {
                    medias.add(
                        ScreenScraperMedia(
                            type = m.optScalarText("type"),
                            parent = m.optScalarText("parent"),
                            url = url,
                            region = m.optScalarText("region"),
                            format = m.optScalarText("format"),
                        )
                    )
                }
            }
        }

        val bannerUrl = if (mediaSources.contains("banner") || mediaSources.contains("fanart")) {
            medias.firstOrNull { it.type.equals("fanart", ignoreCase = true) }?.url
                ?: medias.firstOrNull { it.type.equals("steamgrid", ignoreCase = true) }?.url
                ?: medias.firstOrNull { it.type.equals("background", ignoreCase = true) }?.url
        } else null

        val logoTypes =
            if (logoQuality == MediaQuality.LOW) {
                listOf("wheel", "wheel-hd")
            } else {
                listOf("wheel-hd", "wheel")
            }
        val logoUrl =
            logoTypes.firstNotNullOfOrNull { type ->
                preferredRegions.firstNotNullOfOrNull { region ->
                    medias.firstOrNull {
                        it.type.equals(type, ignoreCase = true) &&
                            it.region.equals(region, ignoreCase = true)
                    }?.url
                }
            } ?: logoTypes.firstNotNullOfOrNull { type ->
                medias.firstOrNull { it.type.equals(type, ignoreCase = true) }?.url
            } ?: medias.firstOrNull { it.type?.contains("wheel", ignoreCase = true) == true }?.url

        val primaryBoxType = if (boxArtFormat.equals("3D", ignoreCase = true)) "box-3D" else "box-2D"
        val secondaryBoxType = if (primaryBoxType == "box-3D") "box-2D" else "box-3D"

        val boxArtFrontUrl = preferredRegions.firstNotNullOfOrNull { region ->
            medias.firstOrNull {
                it.type.equals(primaryBoxType, ignoreCase = true) &&
                    it.region.equals(region, ignoreCase = true)
            }?.url
        } ?: medias.firstOrNull { it.type.equals(primaryBoxType, ignoreCase = true) }?.url
            ?: preferredRegions.firstNotNullOfOrNull { region ->
                medias.firstOrNull {
                    it.type.equals(secondaryBoxType, ignoreCase = true) &&
                        it.region.equals(region, ignoreCase = true)
                }?.url
            } ?: medias.firstOrNull { it.type.equals(secondaryBoxType, ignoreCase = true) }?.url
            ?: medias.firstOrNull { it.type?.contains("box", ignoreCase = true) == true }?.url

        val boxArtBackUrl = preferredRegions.firstNotNullOfOrNull { region ->
            medias.firstOrNull {
                it.type?.contains("back", ignoreCase = true) == true &&
                    it.region.equals(region, ignoreCase = true)
            }?.url
        } ?: medias.firstOrNull { it.type?.contains("back", ignoreCase = true) == true }?.url

        val videoTypes =
            if (videoQuality == MediaQuality.MAX) {
                listOf("video", "video-normalized")
            } else {
                listOf("video-normalized", "video")
            }
        val videoUrl = if (mediaSources.contains("video")) {
            videoTypes.firstNotNullOfOrNull { type ->
                medias.firstOrNull { it.type.equals(type, ignoreCase = true) }?.url
            }
        } else null

        val fromMedias = medias
            .filter {
                val t = it.type?.lowercase(Locale.ROOT) ?: return@filter false
                mediaSources.any { source ->
                    when (source) {
                        "ss" -> t == "ss" || t.startsWith("ss(")
                        "sstitle" -> t == "sstitle" || t.startsWith("sstitle(")
                        "fanart" -> t == "fanart" || t.startsWith("fanart(")
                        else -> false
                    }
                }
            }
            .mapNotNull { it.url }

        val screenshotUrls = fromMedias.distinct().take(25)

        val manualEntries = extractManualEntries(medias)

        return ScrapedGameData(
            title = title,
            synopsis = synopsis,
            genres = genres,
            families = families,
            publisher = publisher,
            developer = developer,
            releaseDate = releaseDate,
            players = players,
            rating = rating,
            isTopStaff = isTopStaff,
            bannerUrl = bannerUrl,
            logoUrl = logoUrl,
            boxArtFrontUrl = boxArtFrontUrl,
            boxArtBackUrl = boxArtBackUrl,
            screenshotUrls = screenshotUrls,
            videoUrl = videoUrl,
            manualEntries = manualEntries,
            scraperSource = "ScreenScraper",
        )
    }

    private fun extractLocalizedNames(
        array: JSONArray?,
        preferredLangs: List<String>,
    ): String? {
        if (array == null || array.length() == 0) return null
        val results = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val noms = obj.optJSONArray("noms")
            var resolved: String? = null
            if (noms != null) {
                for (lang in preferredLangs) {
                    for (j in 0 until noms.length()) {
                        val nObj = noms.optJSONObject(j) ?: continue
                        if (nObj.optString("langue").equals(lang, ignoreCase = true)) {
                            resolved = nObj.optString("text").takeIf { it.isNotBlank() }
                            if (resolved != null) break
                        }
                    }
                    if (resolved != null) break
                }
                if (resolved == null) {
                    for (j in 0 until noms.length()) {
                        resolved = noms.optJSONObject(j)?.optString("text")?.takeIf { it.isNotBlank() }
                        if (resolved != null) break
                    }
                }
            }
            if (resolved == null) {
                resolved = obj.optString("nom").takeIf { it.isNotBlank() }
                    ?: obj.optString("nomcourt").takeIf { it.isNotBlank() }
            }
            val cleaned = resolved?.decodeHtmlEntities()?.trim()?.takeIf { it.isNotBlank() } ?: continue
            if (seen.add(cleaned.lowercase(Locale.ROOT))) {
                results.add(cleaned)
            }
        }
        return results.joinToString(", ").takeIf { it.isNotBlank() }
    }

    private fun extractManualEntries(medias: List<ScreenScraperMedia>): List<ScreenScraperManualEntry> {
        val groupedByUrl = linkedMapOf<String, MutableList<ScreenScraperMedia>>()
        medias.filter { it.type.equals("manuel", ignoreCase = true) && !it.url.isNullOrBlank() }
            .forEach { media ->
                val url = media.url!!.trim()
                groupedByUrl.getOrPut(url) { mutableListOf() }.add(media)
            }

        val regionOrder = listOf("us", "eu", "uk", "gb", "wor", "au", "jp", "fr", "de", "sp", "es", "it", "pt", "br", "nl")
        val seenRegions = mutableSetOf<String>()
        val deduped = mutableListOf<ScreenScraperManualEntry>()

        for ((url, group) in groupedByUrl) {
            val matchingUrlRegion = group.firstOrNull { media ->
                val r = media.region?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
                r != null && url.contains("($r)", ignoreCase = true)
            }
            val chosen = matchingUrlRegion ?: group.first()
            val region = chosen.region?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() } ?: "wor"
            if (seenRegions.add(region)) {
                deduped.add(ScreenScraperManualEntry(region = region, url = url))
            }
        }

        return deduped.sortedWith(
            compareBy(
                { entry -> regionOrder.indexOf(entry.region).let { if (it >= 0) it else regionOrder.size } },
                { entry -> entry.region },
            ),
        )
    }

    fun serializeManuals(manuals: List<ScreenScraperManualEntry>): String {
        val array = JSONArray()
        manuals.forEach { entry ->
            array.put(
                JSONObject().apply {
                    put("region", entry.region)
                    put("url", entry.url)
                },
            )
        }
        return array.toString()
    }

    fun deserializeManuals(jsonString: String?): List<ScreenScraperManualEntry> {
        if (jsonString.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(jsonString)
            val list = mutableListOf<ScreenScraperManualEntry>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val url = obj.optString("url").trim()
                val region = obj.optString("region").trim().lowercase(Locale.ROOT).ifBlank { "wor" }
                if (url.isNotBlank()) {
                    list.add(ScreenScraperManualEntry(region = region, url = url))
                }
            }
            list
        }.getOrDefault(emptyList())
    }

    fun selectScreenshotUrls(
        igdbScreenshots: List<String>?,
        screenScraperScreenshots: List<String>?,
        includeGameplay: Boolean,
        includeTitles: Boolean,
        maxCount: Int = 16,
    ): List<String> {
        if (!includeGameplay && !includeTitles) return emptyList()
        val titles = if (includeTitles) {
            screenScraperScreenshots.orEmpty()
                .filter { it.isNotBlank() && it.contains("title", ignoreCase = true) }
                .distinct()
        } else {
            emptyList()
        }
        val gameplay = if (includeGameplay) {
            val igdbShots = igdbScreenshots.orEmpty().filter { it.isNotBlank() }
            val ssShots = screenScraperScreenshots.orEmpty().filter {
                it.isNotBlank() && !it.contains("title", ignoreCase = true)
            }
            (igdbShots + ssShots).distinct()
        } else {
            emptyList()
        }
        val titleQuota = titles.take(4)
        val gameplayBudget = (maxCount - titleQuota.size).coerceAtLeast(0)
        return (gameplay.take(gameplayBudget) + titleQuota).distinct()
    }

    fun serializeScreenshots(screenshotUrls: List<String>): String {
        val array = JSONArray()
        screenshotUrls.forEach { array.put(it) }
        return array.toString()
    }

    fun deserializeScreenshots(jsonString: String?): List<String> {
        if (jsonString.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(jsonString)
            val list = mutableListOf<String>()
            for (i in 0 until array.length()) {
                val str = array.optString(i)
                if (str.isNotBlank() && !str.equals("null", ignoreCase = true)) {
                    list.add(str)
                }
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun JSONObject.optScalarText(key: String): String? {
        val raw = opt(key)
        if (raw == null || raw === JSONObject.NULL || raw is JSONArray || raw is JSONObject) {
            return null
        }
        return raw.toString().takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
    }
}
