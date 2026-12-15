package com.swordfish.lemuroid.lib.scraper

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class WorkerHealthTracker(
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    companion object {
        const val SHARED_ACCOUNT_QUOTA_COOLDOWN_MS = 15L * 60L * 1000L
        const val HOST_OUTAGE_COOLDOWN_MS = 60L * 1000L
        const val SS_WORKER_COOLDOWN_MS = 3L * 60L * 1000L
        private const val HOST_OUTAGE_FAILURE_THRESHOLD = 3

        private val SS_COOLDOWN_ERROR_CODES = setOf(0, 401, 403, 429, 430, 431, 502, 503, 504)
        private val HOST_OUTAGE_CODES = 500..599
        private val PROXY_MISROUTE_CODES = setOf(402, 403, 404, 408, 410, 421, 451)

        val shared = WorkerHealthTracker()

        fun classifyHttpFailure(
            statusCode: Int,
            contentType: String?,
            body: String?,
        ): WorkerFailureKind {
            val lowerBody = body.orEmpty().lowercase(Locale.ROOT)
            val trimmedBody = lowerBody.trimStart()
            val isHtml =
                contentType?.contains("text/html", ignoreCase = true) == true ||
                    trimmedBody.startsWith("<")
            val isJson =
                contentType?.contains("application/json", ignoreCase = true) == true ||
                    trimmedBody.startsWith("{") ||
                    trimmedBody.startsWith("[")
            val hasCloudflareQuotaMarker =
                lowerBody.contains("1027") ||
                    lowerBody.contains("1015") ||
                    lowerBody.contains("daily request limit") ||
                    lowerBody.contains("worker quota") ||
                    (!isJson && (lowerBody.contains("exceeded") || lowerBody.contains("too many requests")))

            if (statusCode == 429) {
                if (lowerBody.contains("igdb rate limited") || (isJson && !hasCloudflareQuotaMarker)) {
                    return WorkerFailureKind.IGDB_RATE_LIMIT
                }
                return WorkerFailureKind.SHARED_QUOTA_EXCEEDED
            }

            if (hasCloudflareQuotaMarker) {
                return WorkerFailureKind.SHARED_QUOTA_EXCEEDED
            }

            if (statusCode in HOST_OUTAGE_CODES || isHtml || (!isJson && statusCode in PROXY_MISROUTE_CODES)) {
                return WorkerFailureKind.HOST_UNREACHABLE
            }

            return WorkerFailureKind.NONE
        }
    }

    private val hostCooldownUntilMs = ConcurrentHashMap<String, Long>()
    private val hostFailureCounts = ConcurrentHashMap<String, Int>()

    @Volatile
    private var accountQuotaCooldownUntilMs: Long = 0L

    @Volatile
    private var ssWorkerCooldownUntilMs: Long = 0L

    fun isAccountQuotaCooldownActive(): Boolean = clock() < accountQuotaCooldownUntilMs

    fun isHostInCooldown(urlOrHost: String): Boolean {
        val host = extractHost(urlOrHost) ?: return false
        return clock() < (hostCooldownUntilMs[host] ?: 0L)
    }

    fun isScreenScraperWorkerCooldownActive(): Boolean = clock() < ssWorkerCooldownUntilMs

    fun activeUrls(urls: List<String>): List<String> {
        if (isAccountQuotaCooldownActive()) return emptyList()
        return urls.filter { !isHostInCooldown(it) }
    }

    fun isWorkerAvailable(urls: List<String>): Boolean = activeUrls(urls).isNotEmpty()

    fun recordHostOutage(urlOrHost: String) {
        val host = extractHost(urlOrHost) ?: return
        val failures = (hostFailureCounts[host] ?: 0) + 1
        hostFailureCounts[host] = failures
        if (failures >= HOST_OUTAGE_FAILURE_THRESHOLD) {
            hostCooldownUntilMs[host] = clock() + HOST_OUTAGE_COOLDOWN_MS
        }
    }

    fun recordHostSuccess(urlOrHost: String) {
        val host = extractHost(urlOrHost) ?: return
        hostFailureCounts.remove(host)
        hostCooldownUntilMs.remove(host)
    }

    fun recordAccountQuotaExceeded() {
        accountQuotaCooldownUntilMs = clock() + SHARED_ACCOUNT_QUOTA_COOLDOWN_MS
    }

    fun recordScreenScraperWorkerError(errorCode: Int?) {
        if (errorCode == null || errorCode in SS_COOLDOWN_ERROR_CODES) {
            ssWorkerCooldownUntilMs = clock() + SS_WORKER_COOLDOWN_MS
        }
    }

    fun clearScreenScraperWorkerCooldown() {
        ssWorkerCooldownUntilMs = 0L
    }

    fun resetForTest() {
        hostCooldownUntilMs.clear()
        hostFailureCounts.clear()
        accountQuotaCooldownUntilMs = 0L
        ssWorkerCooldownUntilMs = 0L
    }

    private fun extractHost(urlOrHost: String): String? {
        val trimmed = urlOrHost.trim()
        if (trimmed.isEmpty()) return null
        val parsed = trimmed.toHttpUrlOrNull()?.host ?: trimmed.substringBefore('/').substringBefore(':')
        return parsed.lowercase(Locale.ROOT).takeIf { it.isNotBlank() }
    }
}
