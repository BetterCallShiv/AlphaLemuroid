package com.swordfish.lemuroid.lib.scraper

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Locale
import kotlin.random.Random

data class CoordinatedScrapeResult(
    val screenScraperData: ScrapedGameData? = null,
    val alphaLemuroidData: AlphaLemuroidMetadata? = null,
)

class ScraperCoordinator(
    private val alphaLemuroidClient: AlphaLemuroidClient,
    private val screenScraperClient: ScreenScraperClient,
    private val hasheousClient: HasheousClient = HasheousClient(),
) {
    suspend fun scrape(
        systemId: String,
        fileName: String,
        canonicalTitle: String?,
        crc32: String?,
        fileSizeBytes: Long?,
        userId: String?,
        userPassword: String?,
        customDevId: String?,
        customDevPassword: String?,
        boxArtFormat: String,
        mediaSources: Set<String>,
        qualityConfig: MediaQualityConfig,
        scraperMode: String,
    ): CoordinatedScrapeResult {
        return withContext(Dispatchers.IO) {
            scrapeInternal(
                systemId = systemId,
                fileName = fileName,
                canonicalTitle = canonicalTitle,
                crc32 = crc32,
                fileSizeBytes = fileSizeBytes,
                userId = userId,
                userPassword = userPassword,
                customDevId = customDevId,
                customDevPassword = customDevPassword,
                boxArtFormat = boxArtFormat,
                mediaSources = mediaSources,
                qualityConfig = qualityConfig,
                scraperMode = scraperMode,
            )
        }
    }

    private suspend fun scrapeInternal(
        systemId: String,
        fileName: String,
        canonicalTitle: String?,
        crc32: String?,
        fileSizeBytes: Long?,
        userId: String?,
        userPassword: String?,
        customDevId: String?,
        customDevPassword: String?,
        boxArtFormat: String,
        mediaSources: Set<String>,
        qualityConfig: MediaQualityConfig,
        scraperMode: String,
    ): CoordinatedScrapeResult {
        val mode = scraperMode.uppercase(Locale.ROOT)
        val useScreenScraper = mode == "SCREENSCRAPER" || mode == "MIXED"
        val useIgdb = mode == "IGDB" || mode == "MIXED"
        val systemEid = ScreenScraperSystemMapper.getSystemEid(systemId)
        val wantSs = useScreenScraper && systemEid != null
        val hasCustomDevCreds = !customDevId.isNullOrBlank() && !customDevPassword.isNullOrBlank()

        val workerAvailable = alphaLemuroidClient.isWorkerAvailable()
        val ssViaWorkerBlocked =
            hasCustomDevCreds || alphaLemuroidClient.isScreenScraperWorkerCooldownActive()

        var workerResult: UnifiedScrapeResult? = null
        var directSsJeu: JSONObject? = null
        var hasheousFallback: HasheousFallbackResult? = null

        val cleanCrc = crc32?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.isNotBlank() && it != "0" }

        suspend fun runDirectSs(
            gameIdHint: String?,
            titleHint: String? = null,
        ): JSONObject? {
            if (!wantSs) return null
            return try {
                screenScraperClient.scrapeGame(
                    systemId = systemId,
                    fileName = fileName,
                    fallbackTitle = titleHint?.takeIf { it.isNotBlank() } ?: canonicalTitle,
                    crc32 = cleanCrc,
                    fileSizeBytes = fileSizeBytes,
                    userId = userId,
                    userPassword = userPassword,
                    customDevId = customDevId,
                    customDevPassword = customDevPassword,
                    gameIdHint = gameIdHint,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        }

        suspend fun rescueDirectSsWithHasheous(): JSONObject? {
            val hint = hasheousFallback ?: return null
            val hintId = hint.screenScraperGameId
            if (!hintId.isNullOrBlank()) {
                val byId =
                    runCatching {
                        screenScraperClient.scrapeGameById(
                            systemId = systemId,
                            gameId = hintId,
                            userId = userId,
                            userPassword = userPassword,
                            customDevId = customDevId,
                            customDevPassword = customDevPassword,
                        )
                    }.getOrNull()
                if (byId != null) return byId
            }
            val hintTitle = hint.metadata?.name?.takeIf { it.isNotBlank() }
            if (hintTitle != null && !hintTitle.equals(canonicalTitle, ignoreCase = true)) {
                return runDirectSs(gameIdHint = null, titleHint = hintTitle)
            }
            return null
        }

        if (workerAvailable && (useIgdb || (wantSs && !ssViaWorkerBlocked))) {
            val workerMode =
                if (wantSs && !ssViaWorkerBlocked) {
                    if (useIgdb) "MIXED" else "SCREENSCRAPER"
                } else {
                    "IGDB"
                }

            if (wantSs && ssViaWorkerBlocked) {
                coroutineScope {
                    val workerDeferred =
                        async {
                            alphaLemuroidClient.scrapeGameUnified(
                                systemId = systemId,
                                canonicalTitle = canonicalTitle,
                                fileName = fileName,
                                crc32 = cleanCrc,
                                fileSizeBytes = fileSizeBytes,
                                userId = userId,
                                userPassword = userPassword,
                                scraperMode = "IGDB",
                            )
                        }
                    val ssDeferred =
                        async { runDirectSs(gameIdHint = null) }
                    workerResult = workerDeferred.await()
                    directSsJeu = ssDeferred.await()
                }
            } else {
                workerResult =
                    alphaLemuroidClient.scrapeGameUnified(
                        systemId = systemId,
                        canonicalTitle = canonicalTitle,
                        fileName = fileName,
                        crc32 = cleanCrc,
                        fileSizeBytes = fileSizeBytes,
                        userId = userId,
                        userPassword = userPassword,
                        scraperMode = workerMode,
                    )
            }

            val initialWorkerResult = workerResult
            if (
                useIgdb &&
                initialWorkerResult != null &&
                initialWorkerResult.igdb == null &&
                initialWorkerResult.failureKind == WorkerFailureKind.IGDB_RATE_LIMIT &&
                alphaLemuroidClient.isWorkerAvailable()
            ) {
                for (retryAttempt in 0..1) {
                    delay(900L * (retryAttempt + 1) + Random.nextLong(100L, 350L))
                    if (!alphaLemuroidClient.isWorkerAvailable()) break
                    val igdbRetry =
                        alphaLemuroidClient.scrapeGameUnified(
                            systemId = systemId,
                            canonicalTitle = canonicalTitle,
                            fileName = fileName,
                            crc32 = cleanCrc,
                            fileSizeBytes = fileSizeBytes,
                            userId = userId,
                            userPassword = userPassword,
                            scraperMode = "IGDB",
                        )
                    if (igdbRetry.igdb != null) {
                        workerResult =
                            initialWorkerResult.copy(
                                igdb = igdbRetry.igdb,
                                failureKind = WorkerFailureKind.NONE,
                            )
                        break
                    }
                    workerResult =
                        initialWorkerResult.copy(
                            failureKind = igdbRetry.failureKind,
                            reachedWorker = initialWorkerResult.reachedWorker || igdbRetry.reachedWorker,
                        )
                    if (igdbRetry.failureKind != WorkerFailureKind.IGDB_RATE_LIMIT) break
                }
            }

            val currentWorkerResult = workerResult
            val workerFailedOrUnavailable =
                currentWorkerResult == null ||
                    !currentWorkerResult.reachedWorker ||
                    currentWorkerResult.failureKind != WorkerFailureKind.NONE

            val needIgdbFallback = useIgdb && currentWorkerResult?.igdb == null && workerFailedOrUnavailable
            val needSsFallback =
                wantSs &&
                    workerMode != "IGDB" &&
                    currentWorkerResult?.screenScraperJeuJson == null &&
                    (
                        currentWorkerResult == null ||
                            !currentWorkerResult.reachedWorker ||
                            currentWorkerResult.screenScraperStatus == ScreenScraperWorkerStatus.ERROR
                    )

            if ((needIgdbFallback || needSsFallback) && cleanCrc != null) {
                hasheousFallback = runCatching { hasheousClient.lookupByCrc32(cleanCrc) }.getOrNull()
            }
            if (needSsFallback) {
                directSsJeu =
                    runDirectSs(
                        gameIdHint = hasheousFallback?.screenScraperGameId,
                        titleHint = hasheousFallback?.metadata?.name,
                    )
            } else if (wantSs && directSsJeu == null && workerMode == "IGDB") {
                directSsJeu = rescueDirectSsWithHasheous()
            }
        } else {
            if (useIgdb) {
                if (cleanCrc != null) {
                    hasheousFallback = runCatching { hasheousClient.lookupByCrc32(cleanCrc) }.getOrNull()
                }
                if (wantSs) {
                    directSsJeu =
                        runDirectSs(
                            gameIdHint = hasheousFallback?.screenScraperGameId,
                            titleHint = hasheousFallback?.metadata?.name,
                        )
                }
            } else if (wantSs) {
                directSsJeu = runDirectSs(gameIdHint = null)
                if (directSsJeu == null && cleanCrc != null) {
                    hasheousFallback = runCatching { hasheousClient.lookupByCrc32(cleanCrc) }.getOrNull()
                    directSsJeu = rescueDirectSsWithHasheous()
                }
            }
        }

        val effectiveSsJeu = workerResult?.screenScraperJeuOrNull() ?: directSsJeu
        var parsedSs =
            if (wantSs && effectiveSsJeu != null) {
                try {
                    screenScraperClient.parseJeuJsonObject(
                        jeu = effectiveSsJeu,
                        systemEid = systemEid,
                        boxArtFormat = boxArtFormat,
                        mediaSources = mediaSources,
                        logoQuality = qualityConfig.downloadQualityFor(MediaQualityTarget.LOGO),
                        videoQuality = qualityConfig.downloadQualityFor(MediaQualityTarget.VIDEO),
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    null
                }
            } else {
                null
            }

        val effectiveIgdb =
            if (useIgdb) {
                workerResult?.igdb ?: hasheousFallback?.metadata
            } else {
                null
            }

        if (parsedSs != null && parsedSs.logoUrl.isNullOrBlank() && hasheousFallback?.logoFallbackUrl != null) {
            parsedSs = parsedSs.copy(logoUrl = hasheousFallback?.logoFallbackUrl)
        }

        return CoordinatedScrapeResult(
            screenScraperData = parsedSs,
            alphaLemuroidData = effectiveIgdb,
        )
    }
}
