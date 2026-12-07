package com.swordfish.lemuroid.app.mobile.feature.gamedetails

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.ViewModel
import java.io.File
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import coil.imageLoader
import com.swordfish.lemuroid.app.mobile.feature.settings.SettingsManager
import com.swordfish.lemuroid.common.kotlin.calculateRomHashInfoForUri
import com.swordfish.lemuroid.lib.cheats.cht.ChtDiscoveryManager
import com.swordfish.lemuroid.lib.storage.local.ExternalStorageHelper
import com.swordfish.lemuroid.lib.storage.local.LibretroDroidSevenZipBackend
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.library.db.entity.GameDetails
import com.swordfish.lemuroid.lib.library.db.entity.GameWithDetails
import com.swordfish.lemuroid.lib.scraper.AlphaLemuroidClient
import com.swordfish.lemuroid.lib.scraper.MediaStorageManager
import com.swordfish.lemuroid.lib.scraper.ScreenScraperClient
import com.swordfish.lemuroid.lib.scraper.ScreenScraperManualEntry
import com.swordfish.lemuroid.lib.scraper.ScreenScraperSystemMapper
import com.swordfish.lemuroid.metadata.libretrodb.db.LibretroDBManager
import com.swordfish.lemuroid.app.shared.retroachievements.AchievementsUiState
import com.swordfish.lemuroid.app.shared.retroachievements.RetroAchievementsManager
import com.swordfish.lemuroid.app.shared.retroachievements.RetroAchievementsPreferences
import com.swordfish.lemuroid.app.shared.retroachievements.RetroAchievementsRepository
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

class GameDetailViewModel(
    val gameId: Int,
    private val retrogradeDb: RetrogradeDatabase,
    private val settingsManager: SettingsManager,
    private val appContext: Context,
    private val screenScraperClient: ScreenScraperClient = ScreenScraperClient(appContext),
    private val alphaLemuroidClient: AlphaLemuroidClient = AlphaLemuroidClient(),
    private val mediaStorageManager: MediaStorageManager = MediaStorageManager(appContext),
) : ViewModel() {

    data class FileMetadata(
        val actualFileName: String? = null,
        val fileSizeFormatted: String? = null,
        val fileSizeBytes: Long? = null,
        val crc32: String? = null,
        val romSizeBytes: Long? = null,
    )

    data class ManualUiState(
        val availableManuals: List<ScreenScraperManualEntry> = emptyList(),
        val isLoading: Boolean = false,
        val error: String? = null,
        val activeManual: Pair<File, ScreenScraperManualEntry>? = null,
        val manualsEnabled: Boolean = true,
        val preferredLanguage: String = "auto_en",
    )

    data class UiState(
        val gameWithDetails: GameWithDetails? = null,
        val cheatCount: Int = 0,
        val isScraping: Boolean = false,
        val screenshotUrls: List<String> = emptyList(),
        val crc32: String? = null,
        val actualFileName: String? = null,
        val fileSizeFormatted: String? = null,
        val manualState: ManualUiState = ManualUiState(),
        val scrapingEnabled: Boolean = true,
    )

    private val retroAchievementsRepository = RetroAchievementsRepository(appContext, retrogradeDb.dataFileDao())
    private val sharedPreferences = SharedPreferencesHelper.getSharedPreferences(appContext)
    private val _achievementsState = MutableStateFlow<AchievementsUiState>(AchievementsUiState.Disabled)
    val achievementsState: StateFlow<AchievementsUiState> = _achievementsState.asStateFlow()
    private var achievementsJob: Job? = null
    private val raPreferenceListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (
                key == RetroAchievementsPreferences.KEY_ENABLED ||
                key == RetroAchievementsPreferences.KEY_USERNAME ||
                key == RetroAchievementsPreferences.KEY_TOKEN ||
                key == RetroAchievementsPreferences.KEY_HARDCORE ||
                key == RetroAchievementsPreferences.KEY_LAST_UNLOCK_SYNC_MS
            ) {
                viewModelScope.launch { refreshAchievements() }
            }
        }

    private val libretroDbManager by lazy { LibretroDBManager(appContext) }
    private val isScrapingFlow = MutableStateFlow(false)
    private val fileMetadataFlow = MutableStateFlow(FileMetadata())
    private val manualLoadingFlow = MutableStateFlow(false)
    private val manualErrorFlow = MutableStateFlow<String?>(null)
    private val activeManualFlow = MutableStateFlow<Pair<File, ScreenScraperManualEntry>?>(null)
    private var hasAttemptedInitialScrape = false
    private val metadataJob: Job
    private var scrapeJob: Job? = null

    private val gameWithDetailsFlow = retrogradeDb.gameDetailsDao()
        .getGameWithDetails(gameId)

    private val cheatCountFlow = retrogradeDb.cheatDao()
        .getCheatsForGame(gameId)

    private val manualInternalFlow = combine(
        gameWithDetailsFlow,
        settingsManager.enableGameManualsFlow(),
        settingsManager.manualLanguageFlow(),
        manualLoadingFlow,
        manualErrorFlow,
    ) { gameWithDetails, enabled, prefLang, loading, error ->
        ManualPrefsSnapshot(gameWithDetails, enabled, prefLang, loading, error)
    }

    private data class ManualPrefsSnapshot(
        val gameWithDetails: GameWithDetails?,
        val enabled: Boolean,
        val prefLang: String,
        val loading: Boolean,
        val error: String?,
    )

    private val manualUiStateFlow = combine(
        manualInternalFlow,
        activeManualFlow,
    ) { snap, activeManual ->
        val manuals = snap.gameWithDetails?.details?.manualUrlsJson?.let {
            screenScraperClient.deserializeManuals(it)
        } ?: emptyList()
        ManualUiState(
            availableManuals = manuals,
            isLoading = snap.loading,
            error = snap.error,
            activeManual = activeManual,
            manualsEnabled = snap.enabled,
            preferredLanguage = snap.prefLang,
        )
    }

    private val detailInternalFlow = combine(
        gameWithDetailsFlow,
        cheatCountFlow,
        isScrapingFlow,
        fileMetadataFlow,
        manualUiStateFlow,
    ) { gameWithDetails, cheats, isScraping, fileMeta, manualState ->
        DetailSnapshot(gameWithDetails, cheats.size, isScraping, fileMeta, manualState)
    }

    private data class DetailSnapshot(
        val gameWithDetails: GameWithDetails?,
        val cheatCount: Int,
        val isScraping: Boolean,
        val fileMeta: FileMetadata,
        val manualState: ManualUiState,
    )

    val uiState: StateFlow<UiState> = combine(
        detailInternalFlow,
        settingsManager.scraperModeFlow(),
    ) { snap, scraperMode ->
        val screenshots = snap.gameWithDetails?.details?.screenshotUrlsJson?.let {
            screenScraperClient.deserializeScreenshots(it)
        } ?: emptyList()

        UiState(
            gameWithDetails = snap.gameWithDetails,
            cheatCount = snap.cheatCount,
            isScraping = snap.isScraping,
            screenshotUrls = screenshots,
            crc32 = snap.fileMeta.crc32 ?: snap.gameWithDetails?.details?.crc32?.takeIf { it.isNotBlank() && it != "0" },
            actualFileName = snap.fileMeta.actualFileName,
            fileSizeFormatted = snap.fileMeta.fileSizeFormatted,
            manualState = snap.manualState,
            scrapingEnabled = !scraperMode.equals(SettingsManager.SCRAPER_MODE_DISABLED, ignoreCase = true),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = UiState(isScraping = false),
    )

    init {
        metadataJob = viewModelScope.launch(Dispatchers.IO) {
            val game = gameWithDetailsFlow.first()?.game ?: return@launch
            runCatching {
                ChtDiscoveryManager.syncDiscoveredCheats(appContext, game, retrogradeDb.cheatDao())
            }.onFailure {
                timber.log.Timber.e(it, "Failed to auto-discover cheats in GameDetailViewModel for ${game.id}")
            }
            val uri = runCatching { Uri.parse(game.fileUri) }.getOrNull()
            if (uri != null) {
                val docFile = if (uri.scheme == "content") {
                    runCatching { DocumentFile.fromSingleUri(appContext, uri) }.getOrNull()
                } else null

                val diskName = when (uri.scheme) {
                    "content" -> docFile?.name
                    "file", null -> uri.path?.let { File(it).name }
                    else -> null
                }?.takeIf { it.isNotBlank() }

                val diskSizeBytes = when (uri.scheme) {
                    "content" -> {
                        val docLen = docFile?.length()?.takeIf { it > 0L }
                        docLen ?: runCatching {
                            appContext.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                                pfd.statSize.takeIf { it > 0L }
                            }
                        }.getOrNull()
                    }
                    "file", null -> uri.path?.let { File(it).length().takeIf { len -> len > 0L } }
                    else -> null
                }
                val formattedSize = diskSizeBytes?.let {
                    android.text.format.Formatter.formatShortFileSize(appContext, it)
                }

                fileMetadataFlow.value = fileMetadataFlow.value.copy(
                    actualFileName = diskName,
                    fileSizeFormatted = formattedSize,
                    fileSizeBytes = diskSizeBytes,
                )

                LibretroDroidSevenZipBackend.ensureRegistered()
                val isArcadeZip = game.systemId.equals("fbneo", ignoreCase = true) ||
                    game.systemId.equals("mame2003plus", ignoreCase = true)
                val isZip = ExternalStorageHelper.isZippedGameSource(appContext, uri, diskName ?: game.fileName)
                val hashInfo = runCatching {
                    appContext.calculateRomHashInfoForUri(
                        uri = uri,
                        fileName = diskName ?: game.fileName,
                        isArcadeZip = isArcadeZip,
                        isZipArchive = isZip,
                        targetEntryName = game.fileName,
                    )
                }.getOrNull()
                val computedCrc = hashInfo?.crc32?.uppercase()?.takeIf { it.isNotBlank() && it != "0" }
                val effectiveRomSize = hashInfo?.uncompressedBytes ?: diskSizeBytes
                if (computedCrc != null || effectiveRomSize != null) {
                    fileMetadataFlow.value = fileMetadataFlow.value.copy(
                        crc32 = computedCrc ?: fileMetadataFlow.value.crc32,
                        romSizeBytes = effectiveRomSize ?: fileMetadataFlow.value.romSizeBytes,
                    )
                    if (computedCrc != null) {
                        val existing = retrogradeDb.gameDetailsDao().getGameDetailsDirect(game.id)
                        if (existing != null && existing.crc32 != computedCrc) {
                            retrogradeDb.gameDetailsDao().updateCrc32(game.id, computedCrc)
                        }
                    }
                }
            }
        }

        scrapeJob = viewModelScope.launch {
            if (!settingsManager.scraperMode().equals(SettingsManager.SCRAPER_MODE_AUTOMATIC, ignoreCase = true)) {
                return@launch
            }
            val gameWithDetails = gameWithDetailsFlow.first()
            val details = gameWithDetails?.details
            val isNeverScraped = details == null || details.lastScrapedAt == null || details.lastScrapedAt == 0L
            if (gameWithDetails != null && isNeverScraped && !hasAttemptedInitialScrape) {
                hasAttemptedInitialScrape = true
                scrapeGame(gameWithDetails.game, force = false)
            }
        }
        sharedPreferences.registerOnSharedPreferenceChangeListener(raPreferenceListener)
        refreshAchievements()
        viewModelScope.launch {
            RetroAchievementsManager.unlockEvents.collect {
                refreshAchievements()
            }
        }
    }

    override fun onCleared() {
        sharedPreferences.unregisterOnSharedPreferenceChangeListener(raPreferenceListener)
        super.onCleared()
    }

    fun refreshAchievements() {
        achievementsJob?.cancel()
        achievementsJob = viewModelScope.launch(Dispatchers.IO) {
            val game = gameWithDetailsFlow.first()?.game ?: return@launch
            metadataJob.join()
            val crc = fileMetadataFlow.value.crc32
            retroAchievementsRepository.getAchievementsFlow(game, crc).collect { state ->
                if (state is AchievementsUiState.Loading && _achievementsState.value is AchievementsUiState.Success) {
                    return@collect
                }
                _achievementsState.value = state
            }
        }
    }

    fun rescrape() {
        val game = uiState.value.gameWithDetails?.game ?: return
        refreshAchievements()
        val previousJob = scrapeJob
        scrapeJob = viewModelScope.launch {
            if (settingsManager.scraperMode().equals(SettingsManager.SCRAPER_MODE_DISABLED, ignoreCase = true)) {
                return@launch
            }
            previousJob?.cancelAndJoin()
            scrapeGame(game, force = true)
        }
    }

    fun cancelScrape() {
        scrapeJob?.cancel()
        isScrapingFlow.value = false
    }

    fun toggleFavorite() {
        val game = uiState.value.gameWithDetails?.game ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val updated = game.copy(isFavorite = !game.isFavorite)
            retrogradeDb.gameDao().update(listOf(updated))
        }
    }

    fun cacheBackBoxArtIfNeeded() {
        val gwd = uiState.value.gameWithDetails ?: return
        val game = gwd.game
        val rawUrl = gwd.details?.boxArtBackUrl?.takeIf { it.isNotBlank() && !it.startsWith("file://") } ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val romBasename = game.fileName.substringBeforeLast('.')
            val quality = settingsManager.mediaQualityConfig().boxArt
            val downloaded = mediaStorageManager.saveOrDownloadMedia(
                url = rawUrl,
                systemId = game.systemId,
                type = MediaStorageManager.MediaType.BOXART_BACK,
                romBasename = romBasename,
                downloadedUrlMap = ConcurrentHashMap(),
                overwrite = true,
                quality = quality,
            )
            val localUri = mediaStorageManager.toFileUri(downloaded)
            if (!localUri.isNullOrBlank()) {
                retrogradeDb.gameDetailsDao().updateBoxArtBackUrl(game.id, localUri)
            }
        }
    }

    fun openManual(entry: ScreenScraperManualEntry) {
        val game = uiState.value.gameWithDetails?.game ?: return
        if (manualLoadingFlow.value) return
        manualErrorFlow.value = null
        manualLoadingFlow.value = true
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val romBasename = game.fileName.substringBeforeLast('.')
                val file = mediaStorageManager.saveOrDownloadManual(
                    url = entry.url,
                    systemId = game.systemId,
                    romBasename = romBasename,
                    region = entry.region,
                )
                if (file != null && file.exists() && file.length() > 0L) {
                    activeManualFlow.value = file to entry
                } else {
                    manualErrorFlow.value = "download_failed"
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                manualErrorFlow.value = "download_failed"
            } finally {
                manualLoadingFlow.value = false
            }
        }
    }

    fun closeManual() {
        activeManualFlow.value = null
    }

    fun clearManualError() {
        manualErrorFlow.value = null
    }

    private suspend fun scrapeGame(game: Game, force: Boolean) = withContext(Dispatchers.IO) {
        if (isScrapingFlow.value) return@withContext
        isScrapingFlow.value = true
        android.util.Log.i("GameDetailViewModel", "scrapeGame triggered for gameId=${game.id}, title=${game.title}, file=${game.fileName}")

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

            metadataJob.join()
            val meta = fileMetadataFlow.value
            val crc = meta.crc32
            val fileSize = meta.romSizeBytes ?: meta.fileSizeBytes

            val libretroRom = if (!crc.isNullOrBlank() && crc != "0") {
                runCatching {
                    libretroDbManager.dbInstance.gameDao().findByCRC(crc!!.uppercase())
                }.getOrNull()
            } else null

            val romBasename = game.fileName.substringBeforeLast('.')
            val systemId = game.systemId
            val downloadedUrlMap = ConcurrentHashMap<String, java.io.File>()

            val canonicalTitle = libretroRom?.name?.takeIf { it.isNotBlank() }
                ?: alphaLemuroidClient.cleanGameTitle(game.displayName())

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
                    } catch (_: Throwable) {
                        null
                    } ?: return@async null
                    try {
                        screenScraperClient.parseJeuJsonObject(
                            jeu = jeu,
                            systemEid = systemEid,
                            boxArtFormat = boxArtFormat,
                            mediaSources = mediaSources,
                            logoQuality = mediaQualityConfig.logo,
                            videoQuality = mediaQualityConfig.video,
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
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
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        null
                    }
                }
                ssDeferred.await() to igdbDeferred.await()
            }

            val rawAccurateTitle = if (preferIgdb) {
                alphaLemuroidData?.name?.takeIf { it.isNotBlank() }
                    ?: screenScraperData?.title?.takeIf { it.isNotBlank() }
            } else {
                screenScraperData?.title?.takeIf { it.isNotBlank() }
                    ?: alphaLemuroidData?.name?.takeIf { it.isNotBlank() }
            } ?: libretroRom?.name?.takeIf { it.isNotBlank() }
                ?: canonicalTitle

            val cleanTitle = rawAccurateTitle
                .replace(Regex("\\s*\\([^)]*\\)"), "")
                .replace(Regex("\\s*\\[[^]]*\\]"), "")
                .trim()
                .ifBlank { rawAccurateTitle }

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
                overwrite = force,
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
                maxConcurrentDownloads = 5,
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
                val effectiveGenres = if (preferIgdb) {
                    igdbGenres ?: ssGenres
                } else {
                    ssGenres ?: igdbGenres
                }

                val igdbSynopsis = alphaLemuroidData?.summary?.takeIf { it.isNotBlank() }
                    ?: alphaLemuroidData?.storyline?.takeIf { it.isNotBlank() }
                val ssSynopsis = screenScraperData?.synopsis?.takeIf { it.isNotBlank() }
                val effectiveSynopsis = if (preferIgdb) {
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

                val effectiveReleaseDate = if (preferIgdb) {
                    alphaLemuroidData?.releaseDate ?: screenScraperData?.releaseDate
                } else {
                    screenScraperData?.releaseDate ?: alphaLemuroidData?.releaseDate
                }

                val effectiveRating = if (preferIgdb) {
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
                    boxArtBackUrl = finalBackBoxArtUri ?: if (force) (screenScraperData?.boxArtBackUrl ?: existingBackBoxArt) else (existingBackBoxArt ?: screenScraperData?.boxArtBackUrl),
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

                val shouldUpdateTitle = cleanTitle.isNotBlank() && cleanTitle != game.title
                val resolvedExistingCover = game.resolvedCoverFrontUrl()
                val shouldUpdateCover =
                    (finalBoxArtUri != null && finalBoxArtUri != game.coverFrontUrl) ||
                        resolvedExistingCover != game.coverFrontUrl

                if (shouldUpdateTitle || shouldUpdateCover) {
                    val updatedGame = game.copy(
                        title = if (shouldUpdateTitle) cleanTitle else game.title,
                        coverFrontUrl = if (finalBoxArtUri != null) finalBoxArtUri else resolvedExistingCover,
                    )
                    retrogradeDb.gameDao().update(listOf(updatedGame))
                }
                if (force) {
                    appContext.imageLoader.memoryCache?.clear()
                }
            } else {
                
                val existing = retrogradeDb.gameDetailsDao().getGameDetailsDirect(game.id)
                val normalizedCrc = crc?.trim()?.uppercase()?.takeIf { it.isNotBlank() && it != "0" }
                    ?: existing?.crc32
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
                    lastScrapedAt = System.currentTimeMillis(),
                )
                retrogradeDb.gameDetailsDao().insertOrUpdate(fallback)
            }
        } catch (e: CancellationException) {
            android.util.Log.i("GameDetailViewModel", "scrapeGame cancelled for gameId=${game.id}")
            throw e
        } catch (e: Exception) {
            android.util.Log.e("GameDetailViewModel", "scrapeGame error: ${e.message}", e)
        } finally {
            isScrapingFlow.value = false
        }
    }

    class Factory(
        private val gameId: Int,
        private val retrogradeDb: RetrogradeDatabase,
        private val settingsManager: SettingsManager,
        private val appContext: Context,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return GameDetailViewModel(
                gameId = gameId,
                retrogradeDb = retrogradeDb,
                settingsManager = settingsManager,
                appContext = appContext,
            ) as T
        }
    }
}
