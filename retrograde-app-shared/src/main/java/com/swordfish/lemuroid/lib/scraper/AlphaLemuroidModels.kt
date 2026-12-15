package com.swordfish.lemuroid.lib.scraper

data class AlphaLemuroidMetadata(
    val id: Long? = null,
    val name: String? = null,
    val summary: String? = null,
    val storyline: String? = null,
    val releaseDate: String? = null,
    val rating: Float? = null,
    val ratingCount: Int? = null,
    val genres: List<String> = emptyList(),
    val themes: List<String> = emptyList(),
    val gameModes: List<String> = emptyList(),
    val developers: List<String> = emptyList(),
    val publishers: List<String> = emptyList(),
    val coverUrl: String? = null,
    val screenshots: List<String> = emptyList(),
    val artworks: List<String> = emptyList(),
    val videoYoutubeUrls: List<String> = emptyList(),
    val logoUrl: String? = null,
)

fun UnifiedScrapeResult.screenScraperJeuOrNull(): org.json.JSONObject? =
    screenScraperJeuJson?.let { runCatching { org.json.JSONObject(it) }.getOrNull() }

enum class ScreenScraperWorkerStatus {
    OK,
    NOT_FOUND,
    ERROR,
}

enum class WorkerFailureKind {
    NONE,
    HOST_UNREACHABLE,
    SHARED_QUOTA_EXCEEDED,
    IGDB_RATE_LIMIT,
}

data class UnifiedScrapeResult(
    val igdb: AlphaLemuroidMetadata? = null,
    val screenScraperJeuJson: String? = null,
    val screenScraperStatus: ScreenScraperWorkerStatus = ScreenScraperWorkerStatus.ERROR,
    val screenScraperErrorCode: Int? = null,
    val failureKind: WorkerFailureKind = WorkerFailureKind.NONE,
    val reachedWorker: Boolean = false,
    val hasExplicitScreenScraperStatus: Boolean = false,
)
