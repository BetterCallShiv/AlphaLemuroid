package com.swordfish.lemuroid.app.shared.scraper

import android.Manifest
import android.app.Notification
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import coil.imageLoader
import com.swordfish.lemuroid.app.mobile.feature.settings.SettingsManager
import com.swordfish.lemuroid.app.mobile.shared.NotificationsManager
import com.swordfish.lemuroid.common.kotlin.calculateRomHashInfoForUri
import com.swordfish.lemuroid.lib.library.JavaGameTitles
import com.swordfish.lemuroid.lib.library.LibraryGameArchiveManager
import com.swordfish.lemuroid.lib.library.MetaSystemID
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.library.db.entity.GameDetails
import com.swordfish.lemuroid.lib.scraper.AlphaLemuroidClient
import com.swordfish.lemuroid.lib.scraper.MediaQualityTarget
import com.swordfish.lemuroid.lib.scraper.MediaStorageManager
import com.swordfish.lemuroid.lib.scraper.ScreenScraperClient
import com.swordfish.lemuroid.lib.scraper.ScreenScraperSystemMapper
import com.swordfish.lemuroid.lib.storage.local.DocumentFileParser
import com.swordfish.lemuroid.lib.storage.local.ExternalStorageHelper
import com.swordfish.lemuroid.lib.storage.local.LibretroDroidSevenZipBackend
import com.swordfish.lemuroid.metadata.libretrodb.db.LibretroDBManager
import com.swordfish.lemuroid.metadata.libretrodb.db.entity.LibretroRom
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import timber.log.Timber

data class BatchScrapeProgress(
    val inProgress: Boolean = false,
    val current: Int = 0,
    val total: Int = 0,
    val currentGameTitle: String = "",
    val metaSystemName: String = "",
)

private enum class ScrapeOutcome {
    BOTH,
    SCREENSCRAPER_ONLY,
    IGDB_ONLY,
    LIBRETRO_ONLY,
    FAILED,
}

private class OutcomeCounters {
    private val both = AtomicInteger(0)
    private val screenScraperOnly = AtomicInteger(0)
    private val igdbOnly = AtomicInteger(0)
    private val libretroOnly = AtomicInteger(0)
    private val failed = AtomicInteger(0)

    fun record(outcome: ScrapeOutcome): Boolean {
        when (outcome) {
            ScrapeOutcome.BOTH -> both.incrementAndGet()
            ScrapeOutcome.SCREENSCRAPER_ONLY -> screenScraperOnly.incrementAndGet()
            ScrapeOutcome.IGDB_ONLY -> igdbOnly.incrementAndGet()
            ScrapeOutcome.LIBRETRO_ONLY -> libretroOnly.incrementAndGet()
            ScrapeOutcome.FAILED -> {
                failed.incrementAndGet()
                return false
            }
        }
        return true
    }

    fun toSummary() = NotificationsManager.ScrapeCompleteSummary(
        bothCount = both.get(),
        screenScraperOnlyCount = screenScraperOnly.get(),
        igdbOnlyCount = igdbOnly.get(),
        libretroOnlyCount = libretroOnly.get(),
        failedCount = failed.get(),
    )
}

class BatchScraperManager(
    private val appContext: Context,
    private val retrogradeDb: RetrogradeDatabase,
    private val settingsManager: SettingsManager,
) {
    private val screenScraperClient = ScreenScraperClient(appContext)
    private val alphaLemuroidClient = AlphaLemuroidClient()
    private val mediaStorageManager = MediaStorageManager(appContext)
    private val libretroDbManager by lazy { LibretroDBManager(appContext) }
    private val notificationsManager = NotificationsManager(appContext)
    private val notificationManagerCompat = NotificationManagerCompat.from(appContext)

    private val _scrapeProgress = MutableStateFlow(BatchScrapeProgress())
    val scrapeProgress = _scrapeProgress.asStateFlow()

    private var currentJob: Job? = null

    fun cancel() {
        currentJob?.cancel()
        currentJob = null
        _scrapeProgress.value = BatchScrapeProgress(inProgress = false)
        dismissNotification()
    }

    private fun computeTiming(startElapsedMs: Long, completed: Int, total: Int): Pair<Long, Long?> {
        val elapsedMs = (SystemClock.elapsedRealtime() - startElapsedMs).coerceAtLeast(0L)
        val remaining = (total - completed).coerceAtLeast(0)
        val etaMs = if (completed > 0 && remaining > 0) {
            ((elapsedMs.toDouble() / completed.toDouble()) * remaining.toDouble()).toLong()
        } else {
            null
        }
        return elapsedMs to etaMs
    }

    private fun postNotification(
        notification: Notification,
        notificationId: Int = NotificationsManager.SCRAPER_NOTIFICATION_ID,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ActivityCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        runCatching {
            notificationManagerCompat.notify(notificationId, notification)
        }
    }

    private fun dismissNotification() {
        runCatching {
            notificationManagerCompat.cancel(NotificationsManager.SCRAPER_NOTIFICATION_ID)
        }
    }

    suspend fun scrapePlatform(
        metaSystemID: MetaSystemID,
        overwrite: Boolean = false,
    ): Int = withContext(Dispatchers.IO) {
        if (settingsManager.scraperMode().equals(SettingsManager.SCRAPER_MODE_DISABLED, ignoreCase = true)) {
            return@withContext 0
        }
        if (_scrapeProgress.value.inProgress) return@withContext 0

        currentJob = coroutineContext[Job]
        activeInstance = this@BatchScraperManager
        val systemTitle = appContext.getString(metaSystemID.titleResId)
        try {
            val systemDbNames = metaSystemID.systemIDs.map { it.dbname }
            val allGames = retrogradeDb.gameDao().selectAllBySystems(systemDbNames)
            val mediaSources = settingsManager.screenScraperMediaSources()
            val gamesToScrape = if (overwrite) {
                allGames.filter { game ->
                    val details = retrogradeDb.gameDetailsDao().getGameDetailsDirect(game.id)
                    !hasManualDetailsEdits(details)
                }
            } else {
                allGames.filter { game ->
                    val details = retrogradeDb.gameDetailsDao().getGameDetailsDirect(game.id)
                    needsScrapeForEnabledMedia(game, details, mediaSources)
                }
            }

            if (gamesToScrape.isEmpty()) {
                if (allGames.isNotEmpty()) {
                    postNotification(
                        notification = notificationsManager.scrapingCompleteNotification(
                            platformName = systemTitle,
                            scrapedCount = allGames.size,
                            totalCount = allGames.size,
                            alreadyUpToDate = true,
                        ),
                        notificationId = NotificationsManager.SCRAPER_COMPLETE_NOTIFICATION_ID,
                    )
                }
                return@withContext 0
            }

            _scrapeProgress.value = BatchScrapeProgress(
                inProgress = true,
                current = 0,
                total = gamesToScrape.size,
                metaSystemName = systemTitle,
            )

            val processedCount = AtomicInteger(0)
            val scrapedCount = AtomicInteger(0)
            val outcomes = OutcomeCounters()
            val gameSemaphore = Semaphore(MAX_CONCURRENT_GAMES)
            val scrapeStartTimeMs = SystemClock.elapsedRealtime()

            coroutineScope {
                gamesToScrape.map { game ->
                    async {
                        gameSemaphore.withPermit {
                            ensureActive()
                            val gameTitle = game.displayName()
                            _scrapeProgress.update { progress ->
                                progress.copy(
                                    current = processedCount.get(),
                                    currentGameTitle = gameTitle,
                                )
                            }

                            val success = outcomes.record(scrapeSingleGameOutcome(game, overwrite = overwrite))
                            val done = processedCount.incrementAndGet()
                            val scraped = if (success) scrapedCount.incrementAndGet() else scrapedCount.get()

                            ensureActive()
                            _scrapeProgress.update { progress ->
                                progress.copy(
                                    current = done,
                                    currentGameTitle = gameTitle,
                                )
                            }
                            val (elapsedMs, etaMs) = computeTiming(scrapeStartTimeMs, done, gamesToScrape.size)
                            postNotification(
                                notificationsManager.scrapingProgressNotification(
                                    platformName = systemTitle,
                                    processed = done,
                                    scraped = scraped,
                                    total = gamesToScrape.size,
                                    currentGameTitle = gameTitle,
                                    elapsedMs = elapsedMs,
                                    etaMs = etaMs,
                                ),
                            )
                        }
                    }
                }.awaitAll()
            }

            val finalScrapedCount = scrapedCount.get()
            val summary = outcomes.toSummary()
            Timber.tag("BatchScraperManager").i(
                "scrapePlatform complete (%s): scraped=%d/%d both=%d ss=%d igdb=%d libretro=%d failed=%d",
                systemTitle,
                finalScrapedCount,
                gamesToScrape.size,
                summary.bothCount,
                summary.screenScraperOnlyCount,
                summary.igdbOnlyCount,
                summary.libretroOnlyCount,
                summary.failedCount,
            )
            postNotification(
                notification = notificationsManager.scrapingCompleteNotification(
                    platformName = systemTitle,
                    scrapedCount = finalScrapedCount,
                    totalCount = gamesToScrape.size,
                    summary = summary,
                ),
                notificationId = NotificationsManager.SCRAPER_COMPLETE_NOTIFICATION_ID,
            )
            finalScrapedCount
        } catch (e: CancellationException) {
            Timber.tag("BatchScraperManager").i("scrapePlatform cancelled")
            dismissNotification()
            throw e
        } finally {
            _scrapeProgress.value = BatchScrapeProgress(inProgress = false)
            currentJob = null
            if (activeInstance === this@BatchScraperManager) {
                activeInstance = null
            }
        }
    }

    suspend fun scrapeAllPlatforms(
        overwrite: Boolean = false,
    ): Int = withContext(Dispatchers.IO) {
        if (settingsManager.scraperMode().equals(SettingsManager.SCRAPER_MODE_DISABLED, ignoreCase = true)) {
            return@withContext 0
        }
        if (_scrapeProgress.value.inProgress) return@withContext 0

        currentJob = coroutineContext[Job]
        activeInstance = this@BatchScraperManager
        try {
            val mediaSources = settingsManager.screenScraperMediaSources()
            val allPlatforms = MetaSystemID.values()
            val platformsToScrape = mutableListOf<Pair<MetaSystemID, List<Game>>>()
            var totalLibraryGames = 0

            for (meta in allPlatforms) {
                val systemDbNames = meta.systemIDs.map { it.dbname }
                val games = retrogradeDb.gameDao().selectAllBySystems(systemDbNames)
                totalLibraryGames += games.size
                val gamesToScrape = if (overwrite) {
                    games.filter { game ->
                        val details = retrogradeDb.gameDetailsDao().getGameDetailsDirect(game.id)
                        !hasManualDetailsEdits(details)
                    }
                } else {
                    games.filter { game ->
                        val details = retrogradeDb.gameDetailsDao().getGameDetailsDirect(game.id)
                        needsScrapeForEnabledMedia(game, details, mediaSources)
                    }
                }
                if (gamesToScrape.isNotEmpty()) {
                    platformsToScrape.add(meta to gamesToScrape)
                }
            }

            val overallTotal = platformsToScrape.sumOf { it.second.size }
            val allPlatformsTitle = appContext.getString(com.swordfish.lemuroid.R.string.scraper_notification_all_platforms)
            if (overallTotal == 0) {
                if (totalLibraryGames > 0) {
                    postNotification(
                        notification = notificationsManager.scrapingCompleteNotification(
                            platformName = allPlatformsTitle,
                            scrapedCount = totalLibraryGames,
                            totalCount = totalLibraryGames,
                            isAllPlatforms = true,
                            alreadyUpToDate = true,
                        ),
                        notificationId = NotificationsManager.SCRAPER_COMPLETE_NOTIFICATION_ID,
                    )
                }
                return@withContext 0
            }
            _scrapeProgress.value = BatchScrapeProgress(
                inProgress = true,
                current = 0,
                total = overallTotal,
                metaSystemName = allPlatformsTitle,
            )

            val overallProcessedCount = AtomicInteger(0)
            val overallScrapedCount = AtomicInteger(0)
            val outcomes = OutcomeCounters()
            val gameSemaphore = Semaphore(MAX_CONCURRENT_GAMES)
            val scrapeStartTimeMs = SystemClock.elapsedRealtime()

            for ((meta, systemGames) in platformsToScrape) {
                ensureActive()
                val systemTitle = appContext.getString(meta.titleResId)
                val consoleTag = when (meta) {
                    MetaSystemID.GENESIS -> "[MD]"
                    MetaSystemID.ATARI2600 -> "[A2600]"
                    MetaSystemID.ATARI7800 -> "[A7800]"
                    MetaSystemID.PC_ENGINE -> "[PCE]"
                    MetaSystemID.PC_ENGINE_CD -> "[PCE-CD]"
                    MetaSystemID.SEGA32X -> "[32X]"
                    MetaSystemID.SG1000 -> "[SG-1000]"
                    MetaSystemID.SUPERGRAFX -> "[SGX]"
                    MetaSystemID.VB -> "[VB]"
                    MetaSystemID.POKEMINI -> "[PM]"
                    MetaSystemID.VECTREX -> "[VECTREX]"
                    MetaSystemID.DREAMCAST -> "[DC]"
                    MetaSystemID.SATURN -> "[SATURN]"
                    MetaSystemID.COLECOVISION -> "[COLECO]"
                    MetaSystemID.ATARI5200 -> "[A5200]"
                    MetaSystemID.THREE_DO -> "[3DO]"
                    MetaSystemID.ATARI_JAGUAR -> "[JAG]"
                    MetaSystemID.ATARI800 -> "[A800]"
                    MetaSystemID.MSX -> "[MSX]"
                    MetaSystemID.GAMECUBE -> "[GC]"
                    MetaSystemID.PSVITA -> "[VITA]"
                    else -> "[${meta.name}]"
                }

                val systemProcessed = AtomicInteger(0)
                val systemScraped = AtomicInteger(0)
                val systemTotal = systemGames.size

                coroutineScope {
                    systemGames.map { game ->
                        async {
                            gameSemaphore.withPermit {
                                ensureActive()
                                val gameTitle = "$consoleTag ${game.displayName()}"
                                _scrapeProgress.update { progress ->
                                    progress.copy(
                                        current = overallProcessedCount.get(),
                                        currentGameTitle = gameTitle,
                                        metaSystemName = allPlatformsTitle,
                                    )
                                }

                                val success = outcomes.record(scrapeSingleGameOutcome(game, overwrite = overwrite))
                                val sDone = systemProcessed.incrementAndGet()
                                val sScraped = if (success) systemScraped.incrementAndGet() else systemScraped.get()
                                val oDone = overallProcessedCount.incrementAndGet()
                                val oScraped = if (success) overallScrapedCount.incrementAndGet() else overallScrapedCount.get()

                                ensureActive()
                                _scrapeProgress.update { progress ->
                                    progress.copy(
                                        current = oDone,
                                        currentGameTitle = gameTitle,
                                        metaSystemName = allPlatformsTitle,
                                    )
                                }
                                val (elapsedMs, etaMs) = computeTiming(scrapeStartTimeMs, oDone, overallTotal)
                                postNotification(
                                    notificationsManager.scrapingProgressNotification(
                                        platformName = systemTitle,
                                        processed = sDone,
                                        scraped = sScraped,
                                        total = systemTotal,
                                        currentGameTitle = gameTitle,
                                        overallProcessed = oDone,
                                        overallTotal = overallTotal,
                                        elapsedMs = elapsedMs,
                                        etaMs = etaMs,
                                    ),
                                )
                            }
                        }
                    }.awaitAll()
                }
            }

            val finalScrapedCount = overallScrapedCount.get()
            val summary = outcomes.toSummary()
            Timber.tag("BatchScraperManager").i(
                "scrapeAllPlatforms complete: scraped=%d/%d both=%d ss=%d igdb=%d libretro=%d failed=%d",
                finalScrapedCount,
                overallTotal,
                summary.bothCount,
                summary.screenScraperOnlyCount,
                summary.igdbOnlyCount,
                summary.libretroOnlyCount,
                summary.failedCount,
            )
            postNotification(
                notification = notificationsManager.scrapingCompleteNotification(
                    platformName = allPlatformsTitle,
                    scrapedCount = finalScrapedCount,
                    totalCount = overallTotal,
                    isAllPlatforms = true,
                    summary = summary,
                ),
                notificationId = NotificationsManager.SCRAPER_COMPLETE_NOTIFICATION_ID,
            )
            finalScrapedCount
        } catch (e: CancellationException) {
            Timber.tag("BatchScraperManager").i("scrapeAllPlatforms cancelled")
            dismissNotification()
            throw e
        } finally {
            _scrapeProgress.value = BatchScrapeProgress(inProgress = false)
            currentJob = null
            if (activeInstance === this@BatchScraperManager) {
                activeInstance = null
            }
        }
    }

    companion object {
        private const val MAX_CONCURRENT_GAMES = 5
        private const val MAX_CONCURRENT_DOWNLOADS = 5

        @Volatile
        private var activeInstance: BatchScraperManager? = null

        fun cancelActive() {
            activeInstance?.cancel()
        }

        internal suspend fun findLibretroRomByCrc(
            libretroDbManager: LibretroDBManager,
            crc: String?,
        ): LibretroRom? {
            if (crc.isNullOrBlank() || crc == "0") return null
            return runCatching {
                libretroDbManager.dbInstance.gameDao().findByCRC(crc.uppercase())
            }.getOrNull()
        }

        internal suspend fun findLibretroRomByFileName(
            libretroDbManager: LibretroDBManager,
            game: Game,
        ): LibretroRom? {
            val bareName = game.fileName.substringAfterLast('/').substringAfterLast('\\')
            val candidates =
                runCatching {
                    val dao = libretroDbManager.dbInstance.gameDao()
                    val exact = dao.findAllByFileName(game.fileName)
                    if (exact.isNotEmpty() || bareName == game.fileName) {
                        exact
                    } else {
                        dao.findAllByFileName(bareName)
                    }
                }.getOrDefault(emptyList())
            return candidates.firstOrNull { it.system == game.systemId }
        }

        internal fun hasManualDetailsEdits(details: GameDetails?): Boolean {
            if (details?.scraperSource != "Custom") return false
            val screenshotsJson = details.screenshotUrlsJson?.trim()
            val hasScreenshots = !screenshotsJson.isNullOrEmpty() && screenshotsJson != "[]"
            val rating = details.rating
            return !details.synopsis.isNullOrBlank() ||
                !details.genres.isNullOrBlank() ||
                !details.publisher.isNullOrBlank() ||
                !details.releaseDate.isNullOrBlank() ||
                !details.players.isNullOrBlank() ||
                (rating != null && rating > 0f) ||
                !details.bannerUrl.isNullOrBlank() ||
                !details.logoUrl.isNullOrBlank() ||
                !details.boxArtBackUrl.isNullOrBlank() ||
                hasScreenshots ||
                !details.videoUrl.isNullOrBlank() ||
                !details.families.isNullOrBlank() ||
                !details.manualUrlsJson.isNullOrBlank()
        }

        internal fun cleanDisplayTitle(
            game: Game,
            rawTitle: String,
        ): String {
            val cleaned =
                rawTitle
                    .replace(Regex("\\s*\\([^)]*\\)"), "")
                    .replace(Regex("\\s*\\[[^]]*\\]"), "")
                    .trim()
                    .ifBlank { rawTitle.trim() }
            return JavaGameTitles.keepSize(game, cleaned)
        }

        internal fun resolveRestoredTitle(
            appContext: Context,
            game: Game,
            dbRom: LibretroRom?,
        ): String {
            val dbName = dbRom?.name?.trim()?.takeIf { it.isNotBlank() && !ScreenScraperClient.isBrokenNonGameTitle(it) }
            if (dbName != null) {
                return cleanDisplayTitle(game, dbName)
            }
            if (game.systemId == SystemID.J2ME.dbname) {
                val javaTitle =
                    JavaGameTitles.scraperTitle(appContext, game.copy(customName = null))
                        .trim()
                        .takeIf { it.isNotBlank() && !ScreenScraperClient.isBrokenNonGameTitle(it) }
                if (javaTitle != null) {
                    return JavaGameTitles.keepSize(game, javaTitle)
                }
            }
            val cleanedFileName =
                ScreenScraperClient.cleanSearchTitle(game.fileName)
                    .takeIf { it.isNotBlank() && !ScreenScraperClient.isBrokenNonGameTitle(it) }
            if (cleanedFileName != null) {
                return JavaGameTitles.keepSize(game, cleanedFileName)
            }
            val bareFileName =
                game.fileName
                    .substringAfterLast('/')
                    .substringAfterLast('\\')
                    .substringBeforeLast('.')
                    .trim()
                    .ifBlank { game.fileName }
            return JavaGameTitles.keepSize(game, bareFileName)
        }

        internal fun resolveCanonicalSearchTitle(
            appContext: Context,
            game: Game,
            crcRom: LibretroRom?,
            fileNameRom: LibretroRom?,
        ): String {
            val crcName = crcRom?.name?.trim()?.takeIf { it.isNotBlank() && !ScreenScraperClient.isBrokenNonGameTitle(it) }
            if (crcName != null) return crcName
            val customName = game.customName?.trim()?.takeIf { it.isNotBlank() && !ScreenScraperClient.isBrokenNonGameTitle(it) }
            if (customName != null) {
                val cleanedCustom = ScreenScraperClient.cleanSearchTitle(customName)
                return if (cleanedCustom.isNotBlank() && !ScreenScraperClient.isBrokenNonGameTitle(cleanedCustom)) {
                    cleanedCustom
                } else {
                    customName
                }
            }
            val fileNameDbName =
                fileNameRom?.name?.trim()?.takeIf { it.isNotBlank() && !ScreenScraperClient.isBrokenNonGameTitle(it) }
            if (fileNameDbName != null) return fileNameDbName
            val rawCandidate =
                when {
                    game.systemId == SystemID.J2ME.dbname ->
                        JavaGameTitles.scraperTitle(appContext, game)
                            .takeUnless(ScreenScraperClient::isBrokenNonGameTitle)
                            ?: game.fileName
                    ScreenScraperClient.isBrokenNonGameTitle(game.title) ->
                        game.fileName
                    else ->
                        game.title
                }
            val cleaned = ScreenScraperClient.cleanSearchTitle(rawCandidate)
            if (cleaned.isNotBlank() && !ScreenScraperClient.isBrokenNonGameTitle(cleaned)) {
                return cleaned
            }
            return ScreenScraperClient.cleanSearchTitle(game.fileName)
                .takeIf { it.isNotBlank() && !ScreenScraperClient.isBrokenNonGameTitle(it) }
                ?: rawCandidate
        }

        internal fun resolveFinalTitle(
            currentTitle: String,
            onlineTitle: String?,
            hasLibretroMatch: Boolean,
            restoredTitle: String,
            game: Game,
        ): String? {
            val validOnlineTitle =
                onlineTitle
                    ?.takeIf { it.isNotBlank() && !ScreenScraperClient.isBrokenNonGameTitle(it) }
                    ?.let { cleanDisplayTitle(game, it) }
                    ?.takeIf { it.isNotBlank() && !ScreenScraperClient.isBrokenNonGameTitle(it) }
            if (validOnlineTitle != null) {
                return validOnlineTitle.takeIf { it != currentTitle }
            }
            if (ScreenScraperClient.isBrokenNonGameTitle(currentTitle)) {
                return restoredTitle.takeIf {
                    it.isNotBlank() && !ScreenScraperClient.isBrokenNonGameTitle(it) && it != currentTitle
                }
            }
            if (hasLibretroMatch) {
                val cleanedCurrent = cleanDisplayTitle(game, currentTitle)
                if (cleanedCurrent.isNotBlank() && !ScreenScraperClient.isBrokenNonGameTitle(cleanedCurrent)) {
                    return cleanedCurrent.takeIf { it != currentTitle }
                }
            }
            return null
        }
    }

    private fun isBrokenLocalFile(uri: String?): Boolean =
        !uri.isNullOrBlank() &&
            uri.startsWith("file://") &&
            !mediaStorageManager.isMediaUriValid(uri)

    private fun isTitleScreenshotUrl(uri: String): Boolean =
        uri.contains("/titles/", ignoreCase = true) ||
            uri.contains("title_", ignoreCase = true) ||
            uri.contains("sstitle", ignoreCase = true)

    private fun needsScrapeForEnabledMedia(
        game: Game,
        details: GameDetails?,
        mediaSources: Set<String>,
    ): Boolean {
        if (details?.scraperSource == "Custom") return false
        if (ScreenScraperClient.isBrokenNonGameTitle(game.title)) return true
        if (details == null || details.lastScrapedAt == null || details.lastScrapedAt == 0L) return true
        if (details.scraperSource == "None" || details.scraperSource == "Libretro DB") return true

        // Already scraped games should not endlessly re-scrape just because optional upstream media
        // (video, banner, fanart, screenshots, etc.) was unavailable; only re-scrape if local files broke.
        if (isBrokenLocalFile(details.boxArtFrontUrl) || isBrokenLocalFile(details.boxArtBackUrl)) return true
        val wantsBannerOrFanart = mediaSources.contains("banner") || mediaSources.contains("fanart")
        if (mediaSources.contains("banner") && isBrokenLocalFile(details.bannerUrl)) return true
        if (wantsBannerOrFanart && isBrokenLocalFile(details.logoUrl)) return true
        if (mediaSources.contains("video") && isBrokenLocalFile(details.videoUrl)) return true
        val wantsSs = mediaSources.contains("ss")
        val wantsSsTitle = mediaSources.contains("sstitle")
        if (wantsSs || wantsSsTitle) {
            val screenshots = details.screenshotUrlsJson
                ?.let { screenScraperClient.deserializeScreenshots(it) }
                .orEmpty()
            val hasBrokenEnabledShot = screenshots.any { shot ->
                val isTitle = isTitleScreenshotUrl(shot)
                val enabled = if (isTitle) wantsSsTitle else wantsSs
                enabled && isBrokenLocalFile(shot)
            }
            if (hasBrokenEnabledShot) return true
        }

        return false
    }

    suspend fun scrapeSingleGame(
        game: Game,
        overwrite: Boolean = false,
    ): Boolean = scrapeSingleGameOutcome(game, overwrite) != ScrapeOutcome.FAILED

    private suspend fun scrapeSingleGameOutcome(
        game: Game,
        overwrite: Boolean = false,
    ): ScrapeOutcome = withContext(Dispatchers.IO) {
        try {
            val existingDetails = retrogradeDb.gameDetailsDao().getGameDetailsDirect(game.id)
            val existingBanner = existingDetails?.bannerUrl?.takeIf { mediaStorageManager.isMediaUriValid(it) }
            val existingLogo = existingDetails?.logoUrl?.takeIf { mediaStorageManager.isMediaUriValid(it) }
            val existingBoxArt = existingDetails?.boxArtFrontUrl?.takeIf { mediaStorageManager.isMediaUriValid(it) }
            val existingBackBoxArt = existingDetails?.boxArtBackUrl?.takeIf { mediaStorageManager.isMediaUriValid(it) }
            val existingVideo = existingDetails?.videoUrl?.takeIf { mediaStorageManager.isMediaUriValid(it) }
            val existingScreenshots = existingDetails?.screenshotUrlsJson
                ?.let { screenScraperClient.deserializeScreenshots(it) }
                ?.filter { mediaStorageManager.isMediaUriValid(it) }
                ?: emptyList()
          
            val uri = runCatching { Uri.parse(game.fileUri) }.getOrNull()
            var crc: String? = null
            var fileSize: Long? = null

            val isArcadeZip = game.systemId.equals("fbneo", ignoreCase = true) ||
                game.systemId.equals("mame2003plus", ignoreCase = true)

            if (uri != null) {
                LibretroDroidSevenZipBackend.ensureRegistered()
                val isZip = ExternalStorageHelper.isZippedGameSource(appContext, uri, game.fileName)
                runCatching {
                    appContext.calculateRomHashInfoForUri(
                        uri = uri,
                        fileName = game.fileName,
                        isArcadeZip =
                            isArcadeZip || DocumentFileParser.isPlainJavaGame(appContext, uri, game.systemId),
                        isZipArchive = isZip,
                        targetEntryName = game.fileName,
                    )?.let { hashInfo ->
                        crc = hashInfo.crc32
                        fileSize = hashInfo.uncompressedBytes
                    }
                }.onFailure {
                    Timber.tag("BatchScraperManager").w(it, "Failed hashing ROM for game=%d (%s)", game.id, game.systemId)
                }
                if (fileSize == null) {
                    runCatching {
                        val localFile = ExternalStorageHelper.resolveUriToFile(uri)
                        if (localFile != null && localFile.isFile) {
                            fileSize = localFile.length().takeIf { len -> len > 0L }
                        }
                        if (fileSize == null) {
                            appContext.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                                fileSize = pfd.statSize.takeIf { it > 0 }
                            }
                        }
                    }
                }
            }

            val libretroRom = findLibretroRomByCrc(libretroDbManager, crc)
            val fileNameRom = if (libretroRom == null) findLibretroRomByFileName(libretroDbManager, game) else null
            val dbFallbackRom = libretroRom ?: fileNameRom

            val romBasename = LibraryGameArchiveManager.identityBase(game)
            val systemId = game.systemId
            val downloadedUrlMap = ConcurrentHashMap<String, java.io.File>()

            val restoredTitle = resolveRestoredTitle(appContext, game, dbFallbackRom)
            val canonicalTitle = resolveCanonicalSearchTitle(appContext, game, libretroRom, fileNameRom)

            val systemEid = ScreenScraperSystemMapper.getSystemEid(game.systemId)
            val storedCreds = ScreenScraperClient.getUserCredentials(appContext)
            val user = settingsManager.screenScraperUser().takeIf { it.isNotBlank() } ?: storedCreds?.first
            val pass = settingsManager.screenScraperPassword().takeIf { it.isNotBlank() } ?: storedCreds?.second
            val customDevId = settingsManager.screenScraperDevId().takeIf { it.isNotBlank() }
            val customDevPassword = settingsManager.screenScraperDevPassword().takeIf { it.isNotBlank() }
            val boxArtFormat = settingsManager.screenScraperBoxArtFormat()
            val mediaQualityConfig = settingsManager.mediaQualityConfig()
            val scraperMode = settingsManager.scraperPriority().uppercase()
            val useScreenScraper = scraperMode == "SCREENSCRAPER" || scraperMode == "MIXED"
            val useIgdb = scraperMode == "IGDB" || scraperMode == "MIXED"
            val preferIgdb = scraperMode == "IGDB"
            val mediaSources = settingsManager.screenScraperMediaSources()
            val shouldDownloadScreenshots = mediaSources.contains("ss")
            val shouldDownloadTitles = mediaSources.contains("sstitle")

            val (screenScraperData, alphaLemuroidData) = coroutineScope {
                val ssDeferred = async {
                    if (!useScreenScraper || systemEid == null) return@async null
                    val jeu = try {
                        screenScraperClient.scrapeGame(
                            systemId = game.systemId,
                            fileName = game.fileName,
                            fallbackTitle = canonicalTitle,
                            crc32 = crc,
                            fileSizeBytes = fileSize,
                            userId = user,
                            userPassword = pass,
                            customDevId = customDevId,
                            customDevPassword = customDevPassword,
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        Timber.tag("BatchScraperManager").w(e, "ScreenScraper lookup failed for game=%d (%s)", game.id, game.systemId)
                        null
                    } ?: return@async null
                    try {
                        screenScraperClient.parseJeuJsonObject(
                            jeu = jeu,
                            systemEid = systemEid,
                            boxArtFormat = boxArtFormat,
                            mediaSources = mediaSources,
                            logoQuality = mediaQualityConfig.downloadQualityFor(MediaQualityTarget.LOGO),
                            videoQuality = mediaQualityConfig.downloadQualityFor(MediaQualityTarget.VIDEO),
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        Timber.tag("BatchScraperManager").w(e, "ScreenScraper JSON parse failed for game=%d (%s)", game.id, game.systemId)
                        null
                    }
                }
                val igdbDeferred = async {
                    if (!useIgdb) return@async null
                    try {
                        alphaLemuroidClient.scrapeIgdb(
                            systemId = game.systemId,
                            canonicalTitle = canonicalTitle,
                            fileName = game.fileName,
                            crc32 = crc,
                        ) ?: JavaGameTitles.secondScraperTitle(game, canonicalTitle, ssDeferred.await()?.title)?.let {
                            alphaLemuroidClient.scrapeIgdb(
                                systemId = game.systemId,
                                canonicalTitle = it,
                                fileName = game.fileName,
                                crc32 = null,
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        Timber.tag("BatchScraperManager").w(e, "IGDB lookup failed for game=%d (%s)", game.id, game.systemId)
                        null
                    }
                }
                ssDeferred.await() to igdbDeferred.await()
            }

            val onlineTitle = if (preferIgdb) {
                alphaLemuroidData?.name?.takeIf { it.isNotBlank() && !ScreenScraperClient.isBrokenNonGameTitle(it) }
                    ?: screenScraperData?.title?.takeIf { it.isNotBlank() && !ScreenScraperClient.isBrokenNonGameTitle(it) }
            } else {
                screenScraperData?.title?.takeIf { it.isNotBlank() && !ScreenScraperClient.isBrokenNonGameTitle(it) }
                    ?: alphaLemuroidData?.name?.takeIf { it.isNotBlank() && !ScreenScraperClient.isBrokenNonGameTitle(it) }
            }

            val distinctScreenshots = screenScraperClient.selectScreenshotUrls(
                igdbScreenshots = alphaLemuroidData?.screenshots,
                screenScraperScreenshots = screenScraperData?.screenshotUrls,
                includeGameplay = shouldDownloadScreenshots,
                includeTitles = shouldDownloadTitles,
            )

            val mediaBundle = mediaStorageManager.downloadScrapedMediaBundle(
                systemId = systemId,
                romBasename = romBasename,
                downloadedUrlMap = downloadedUrlMap,
                overwrite = overwrite,
                preferIgdb = preferIgdb,
                boxArtFormat = boxArtFormat,
                qualityConfig = mediaQualityConfig,
                mediaSources = mediaSources,
                screenScraperData = screenScraperData,
                alphaLemuroidData = alphaLemuroidData,
                screenshotUrls = distinctScreenshots,
                fallbackCoverUrl = game.resolvedCoverFrontUrl(),
                existingBanner = existingBanner,
                existingLogo = existingLogo,
                existingVideo = existingVideo,
                maxConcurrentDownloads = MAX_CONCURRENT_DOWNLOADS,
            )
            val finalBoxArtUri = mediaBundle.boxArtUri
            val finalBackBoxArtUri = mediaBundle.backBoxArtUri
            val finalBannerUri = mediaBundle.bannerUri
            val finalLogoUri = mediaBundle.logoUri
            val validExistingScreenshots = existingScreenshots.filter { mediaStorageManager.isMediaUriValid(it) }
            val mergedScreenshotUris = (mediaBundle.screenshotUris + validExistingScreenshots).distinct().take(12)
            val finalVideoUri = mediaBundle.videoUri

            ensureActive()
            val hasAnyData = screenScraperData != null || alphaLemuroidData != null || libretroRom != null

            if (hasAnyData) {
                val igdbGenres = listOfNotNull(
                    alphaLemuroidData?.genres?.takeIf { it.isNotEmpty() }?.joinToString(", "),
                    alphaLemuroidData?.themes?.takeIf { it.isNotEmpty() }?.joinToString(", "),
                ).joinToString(", ").takeIf { it.isNotBlank() }
                val ssGenres = screenScraperData?.genres?.takeIf { it.isNotBlank() }
                val effectiveGenres = if (scraperMode == "MIXED") {
                    MixedMetadataPicker.genres(ssGenres, igdbGenres)
                } else if (preferIgdb) {
                    igdbGenres ?: ssGenres
                } else {
                    ssGenres ?: igdbGenres
                }

                val igdbSynopsis = alphaLemuroidData?.summary?.takeIf { it.isNotBlank() }
                    ?: alphaLemuroidData?.storyline?.takeIf { it.isNotBlank() }
                val ssSynopsis = screenScraperData?.synopsis?.takeIf { it.isNotBlank() }
                val effectiveSynopsis = if (scraperMode == "MIXED") {
                    MixedMetadataPicker.synopsis(ssSynopsis, igdbSynopsis)
                } else if (preferIgdb) {
                    igdbSynopsis ?: ssSynopsis
                } else {
                    ssSynopsis ?: igdbSynopsis
                }

                val igdbPublisher = alphaLemuroidData?.publishers?.firstOrNull()
                    ?: alphaLemuroidData?.developers?.firstOrNull()
                val ssPublisher = screenScraperData?.publisher ?: screenScraperData?.developer
                val effectivePublisher = if (preferIgdb) {
                    igdbPublisher ?: ssPublisher ?: libretroRom?.developer ?: game.developer
                } else {
                    ssPublisher ?: igdbPublisher ?: libretroRom?.developer ?: game.developer
                }

                val effectiveReleaseDate = if (scraperMode == "MIXED") {
                    MixedMetadataPicker.releaseDate(screenScraperData?.releaseDate, alphaLemuroidData?.releaseDate)
                } else if (preferIgdb) {
                    alphaLemuroidData?.releaseDate ?: screenScraperData?.releaseDate
                } else {
                    screenScraperData?.releaseDate ?: alphaLemuroidData?.releaseDate
                }

                val effectiveRating = if (scraperMode == "MIXED") {
                    MixedMetadataPicker.rating(screenScraperData?.rating, alphaLemuroidData?.rating, alphaLemuroidData?.ratingCount)
                } else if (preferIgdb) {
                    alphaLemuroidData?.rating?.takeIf { it > 0 } ?: screenScraperData?.rating?.takeIf { it > 0 }
                } else {
                    screenScraperData?.rating?.takeIf { it > 0 } ?: alphaLemuroidData?.rating?.takeIf { it > 0 }
                }

                val effectiveSource = when {
                    screenScraperData != null && alphaLemuroidData != null ->
                        if (preferIgdb) "IGDB + ScreenScraper" else "ScreenScraper + IGDB"
                    alphaLemuroidData != null -> "IGDB"
                    screenScraperData != null -> "ScreenScraper"
                    else -> "Libretro DB"
                }

                val normalizedCrc = crc?.trim()?.uppercase()?.takeIf { it.isNotBlank() && it != "0" }
                    ?: existingDetails?.crc32

                val latestDetails = retrogradeDb.gameDetailsDao().getGameDetailsDirect(game.id)
                if (!hasManualDetailsEdits(latestDetails)) {
                    val details = GameDetails(
                        gameId = game.id,
                        synopsis = effectiveSynopsis ?: existingDetails?.synopsis,
                        publisher = effectivePublisher ?: existingDetails?.publisher,
                        releaseDate = effectiveReleaseDate ?: existingDetails?.releaseDate,
                        genres = effectiveGenres ?: existingDetails?.genres,
                        players = screenScraperData?.players ?: existingDetails?.players,
                        rating = effectiveRating ?: existingDetails?.rating,
                        ratingCount = alphaLemuroidData?.ratingCount ?: existingDetails?.ratingCount,
                        isTopStaff = screenScraperData?.isTopStaff ?: (existingDetails?.isTopStaff == true),
                        bannerUrl = finalBannerUri,
                        logoUrl = finalLogoUri,
                        boxArtFrontUrl = finalBoxArtUri ?: existingBoxArt ?: game.resolvedCoverFrontUrl(),
                        boxArtBackUrl = finalBackBoxArtUri ?: if (overwrite) (screenScraperData?.boxArtBackUrl ?: existingBackBoxArt) else (existingBackBoxArt ?: screenScraperData?.boxArtBackUrl),
                        screenshotUrlsJson = screenScraperClient.serializeScreenshots(mergedScreenshotUris),
                        videoUrl = finalVideoUri,
                        families = screenScraperData?.families ?: existingDetails?.families,
                        manualUrlsJson = screenScraperData?.manualEntries
                            ?.takeIf { it.isNotEmpty() }
                            ?.let { screenScraperClient.serializeManuals(it) }
                            ?: existingDetails?.manualUrlsJson,
                        crc32 = normalizedCrc,
                        scraperSource = effectiveSource,
                        lastScrapedAt = System.currentTimeMillis(),
                    )
                    retrogradeDb.gameDetailsDao().insertOrUpdate(details)

                    val latestGame = retrogradeDb.gameDao().selectById(game.id) ?: game
                    val nextTitle =
                        resolveFinalTitle(latestGame.title, onlineTitle, libretroRom != null, restoredTitle, latestGame)
                    val resolvedExistingCover = latestGame.resolvedCoverFrontUrl()
                    val shouldUpdateCover =
                        (finalBoxArtUri != null && finalBoxArtUri != latestGame.coverFrontUrl) ||
                            resolvedExistingCover != latestGame.coverFrontUrl

                    if (nextTitle != null || shouldUpdateCover) {
                        val updatedGame = latestGame.copy(
                            title = nextTitle ?: latestGame.title,
                            coverFrontUrl = if (finalBoxArtUri != null) finalBoxArtUri else resolvedExistingCover,
                        )
                        retrogradeDb.gameDao().update(listOf(updatedGame))
                    }
                    if (overwrite) {
                        appContext.imageLoader.memoryCache?.clear()
                    }
                }
                when {
                    screenScraperData != null && alphaLemuroidData != null -> ScrapeOutcome.BOTH
                    screenScraperData != null -> ScrapeOutcome.SCREENSCRAPER_ONLY
                    alphaLemuroidData != null -> ScrapeOutcome.IGDB_ONLY
                    else -> ScrapeOutcome.LIBRETRO_ONLY
                }
            } else {
                val existing = retrogradeDb.gameDetailsDao().getGameDetailsDirect(game.id)
                if (!hasManualDetailsEdits(existing)) {
                    val latestGame = retrogradeDb.gameDao().selectById(game.id) ?: game
                    val wasBrokenTitle = ScreenScraperClient.isBrokenNonGameTitle(latestGame.title)
                    val repairedTitle = resolveFinalTitle(latestGame.title, null, false, restoredTitle, latestGame)
                    if (repairedTitle != null) {
                        retrogradeDb.gameDao().update(listOf(latestGame.copy(title = repairedTitle)))
                    }
                    val normalizedCrc = crc?.trim()?.uppercase()?.takeIf { it.isNotBlank() && it != "0" }
                        ?: existing?.crc32
                    val fallbackSource =
                        if (wasBrokenTitle) {
                            "None"
                        } else {
                            existing?.scraperSource ?: "None"
                        }
                    val fallback = (existing ?: GameDetails(
                        gameId = game.id,
                        synopsis = null,
                        genres = null,
                        publisher = game.developer,
                        releaseDate = null,
                        players = null,
                        rating = null,
                        bannerUrl = null,
                        logoUrl = null,
                        boxArtFrontUrl = game.resolvedCoverFrontUrl(),
                        boxArtBackUrl = null,
                        screenshotUrlsJson = "[]",
                        crc32 = normalizedCrc,
                        scraperSource = "None",
                        lastScrapedAt = System.currentTimeMillis(),
                    )).copy(
                        crc32 = normalizedCrc,
                        scraperSource = fallbackSource,
                        lastScrapedAt = System.currentTimeMillis(),
                    )
                    retrogradeDb.gameDetailsDao().insertOrUpdate(fallback)
                }
                ScrapeOutcome.FAILED
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Timber.tag("BatchScraperManager").e(e, "Error scraping game ${game.id}")
            ScrapeOutcome.FAILED
        }
    }
}
