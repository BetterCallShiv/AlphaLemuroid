package com.swordfish.lemuroid.app.mobile.feature.gamedetails

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.ViewModel
import com.swordfish.lemuroid.lib.library.JavaGameTitles
import com.swordfish.lemuroid.lib.library.LibraryGameArchiveManager
import java.io.File
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import coil.imageLoader
import com.swordfish.lemuroid.app.mobile.feature.games.CoverAspectRatioCache
import com.swordfish.lemuroid.app.mobile.feature.settings.SettingsManager
import com.swordfish.lemuroid.app.shared.scraper.BatchScraperManager
import com.swordfish.lemuroid.app.shared.scraper.MixedMetadataPicker
import com.swordfish.lemuroid.common.kotlin.calculateRomHashInfoForUri
import com.swordfish.lemuroid.lib.cheats.cht.ChtDiscoveryManager
import com.swordfish.lemuroid.lib.library.covers.CustomCoverManager
import com.swordfish.lemuroid.lib.storage.local.DocumentFileParser
import com.swordfish.lemuroid.lib.storage.local.ExternalStorageHelper
import com.swordfish.lemuroid.lib.storage.local.LibretroDroidSevenZipBackend
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.library.db.entity.GameDetails
import com.swordfish.lemuroid.lib.library.db.entity.GameWithDetails
import com.swordfish.lemuroid.lib.library.db.entity.PlaySession
import com.swordfish.lemuroid.lib.scraper.AlphaLemuroidClient
import com.swordfish.lemuroid.lib.scraper.MediaQualityTarget
import com.swordfish.lemuroid.lib.scraper.MediaStorageManager
import com.swordfish.lemuroid.lib.scraper.ScreenScraperClient
import com.swordfish.lemuroid.lib.scraper.ScreenScraperManualEntry
import com.swordfish.lemuroid.lib.scraper.ScreenScraperSystemMapper
import com.swordfish.lemuroid.metadata.libretrodb.db.LibretroDBManager
import com.swordfish.lemuroid.app.shared.retroachievements.AchievementsUiState
import com.swordfish.lemuroid.app.shared.retroachievements.RetroAchievementsManager
import com.swordfish.lemuroid.app.shared.retroachievements.RetroAchievementsPreferences
import com.swordfish.lemuroid.app.shared.retroachievements.RetroAchievementsRepository
import com.swordfish.lemuroid.app.shared.playactivity.PlayActivityThumbnailManager
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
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
import timber.log.Timber

class GameDetailViewModel(
    val gameId: Int,
    private val retrogradeDb: RetrogradeDatabase,
    private val settingsManager: SettingsManager,
    private val appContext: Context,
    private val screenScraperClient: ScreenScraperClient = ScreenScraperClient(appContext),
    private val alphaLemuroidClient: AlphaLemuroidClient = AlphaLemuroidClient(),
    private val mediaStorageManager: MediaStorageManager = MediaStorageManager(appContext),
    private val customCoverManager: CustomCoverManager = CustomCoverManager(appContext),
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
    val playSessions: StateFlow<List<PlaySession>> =
        retrogradeDb.playSessionDao()
            .selectSessionsForGame(gameId)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList(),
            )

    fun deletePlaySession(sessionId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            retrogradeDb.playSessionDao().deleteById(sessionId)
            val activeKeys = retrogradeDb.playSessionDao().selectDistinctThumbnailKeys().toSet()
            PlayActivityThumbnailManager.pruneOrphaned(appContext, activeKeys)
        }
    }
    private var achievementsJob: Job? = null
    private val raPreferenceListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (
                key == RetroAchievementsPreferences.KEY_ENABLED ||
                key == RetroAchievementsPreferences.KEY_USERNAME ||
                key == RetroAchievementsPreferences.KEY_TOKEN ||
                key == RetroAchievementsPreferences.KEY_HARDCORE ||
                key == RetroAchievementsPreferences.KEY_SPECTATOR ||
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
    private val romHashJob: Job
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
        romHashJob = viewModelScope.launch(Dispatchers.IO, start = CoroutineStart.LAZY) { hashRom() }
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

                if (diskSizeBytes == null || diskSizeBytes <= MAX_HASH_ON_OPEN_BYTES) {
                    romHashJob.join()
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
            val hasBrokenTitle =
                details?.scraperSource != "Custom" &&
                    ScreenScraperClient.isBrokenNonGameTitle(gameWithDetails?.game?.title)
            if (gameWithDetails != null && (isNeverScraped || hasBrokenTitle) && !hasAttemptedInitialScrape) {
                hasAttemptedInitialScrape = true
                scrapeGame(gameWithDetails.game, force = false)
            }
        }
        sharedPreferences.registerOnSharedPreferenceChangeListener(raPreferenceListener)
        RetroAchievementsManager.sendWaitingUnlocks(appContext)
        refreshAchievements()
        viewModelScope.launch {
            RetroAchievementsManager.unlockEvents.collect {
                refreshAchievements(showProgress = false)
            }
        }
    }

    private suspend fun hashRom() {
        val game = gameWithDetailsFlow.first()?.game ?: return
        val uri = runCatching { Uri.parse(game.fileUri) }.getOrNull() ?: return
        val diskName = fileMetadataFlow.value.actualFileName
        val diskSizeBytes = fileMetadataFlow.value.fileSizeBytes
        LibretroDroidSevenZipBackend.ensureRegistered()
        val isArcadeZip = game.systemId.equals("fbneo", ignoreCase = true) ||
            game.systemId.equals("mame2003plus", ignoreCase = true)
        val isZip = ExternalStorageHelper.isZippedGameSource(appContext, uri, diskName ?: game.fileName)
        val hashInfo = runCatching {
            appContext.calculateRomHashInfoForUri(
                uri = uri,
                fileName = diskName ?: game.fileName,
                isArcadeZip = isArcadeZip || DocumentFileParser.isPlainJavaGame(appContext, uri, game.systemId),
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

    override fun onCleared() {
        sharedPreferences.unregisterOnSharedPreferenceChangeListener(raPreferenceListener)
        super.onCleared()
    }

    fun refreshAchievements(showProgress: Boolean = true) {
        achievementsJob?.cancel()
        achievementsJob = viewModelScope.launch(Dispatchers.IO) {
            val game = gameWithDetailsFlow.first()?.game ?: return@launch
            retroAchievementsRepository.getAchievementsFlow(game).collect { state ->
                val currentState = _achievementsState.value
                val keepsCurrentState =
                    currentState is AchievementsUiState.Success ||
                        (!showProgress && currentState !is AchievementsUiState.Disabled)
                if (state is AchievementsUiState.Loading && keepsCurrentState) {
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
            val romBasename = LibraryGameArchiveManager.identityBase(game)
            val qualityConfig = settingsManager.mediaQualityConfig()
            val target = com.swordfish.lemuroid.lib.scraper.MediaQualityTarget.BOX_ART
            val downloaded = mediaStorageManager.saveOrDownloadMedia(
                url = rawUrl,
                systemId = game.systemId,
                type = MediaStorageManager.MediaType.BOXART_BACK,
                romBasename = romBasename,
                downloadedUrlMap = ConcurrentHashMap(),
                overwrite = true,
                quality = qualityConfig.downloadQualityFor(target),
                compressionPercent = qualityConfig.compressionPercentFor(target),
                downscaleByPercent = qualityConfig.advancedDownscaleResolution,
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
                val romBasename = LibraryGameArchiveManager.identityBase(game)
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

    data class CustomMetadataEdit(
        val title: String,
        val developer: String,
        val releaseDate: String,
        val genres: String,
        val families: String,
        val ratingText: String,
        val preserveExistingRating: Boolean = false,
        val synopsis: String,
        val frontBoxArtUri: String?,
        val bannerUri: String?,
        val backBoxArtUri: String?,
        val logoUri: String?,
        val screenshotUris: List<String>,
    )

    suspend fun saveCustomMetadata(edit: CustomMetadataEdit): Boolean {
        scrapeJob?.cancelAndJoin()
        isScrapingFlow.value = false
        return withContext(Dispatchers.IO + NonCancellable) {
            val gwd = gameWithDetailsFlow.first() ?: return@withContext false
            val game = gwd.game
            val existing = gwd.details

            val isContentUri: (String?) -> Boolean = { uri ->
                uri != null && uri.startsWith("content:", ignoreCase = true)
            }

            val newCustomCoverUri: String?
            val newCoverFrontUrl: String?
            val newBoxArtFrontUrl: String?
            when {
                edit.frontBoxArtUri == null -> {
                    customCoverManager.deleteFrontCover(game.id)
                    newCustomCoverUri = null
                    newCoverFrontUrl = null
                    newBoxArtFrontUrl = null
                }
                isContentUri(edit.frontBoxArtUri) -> {
                    val imported = customCoverManager.importCover(game.id, Uri.parse(edit.frontBoxArtUri))
                    newCustomCoverUri = imported
                    newCoverFrontUrl = game.coverFrontUrl
                    newBoxArtFrontUrl = imported
                }
                else -> {
                    val existingCoverValid =
                        game.customCoverUri.takeIf { uri ->
                            !uri.isNullOrBlank() && customCoverManager.resolveOwnedCustomFile(uri) != null
                        }
                    newCustomCoverUri = existingCoverValid
                    newCoverFrontUrl = game.coverFrontUrl
                    newBoxArtFrontUrl =
                        if (edit.frontBoxArtUri == game.customCoverUri) {
                            existing?.boxArtFrontUrl
                        } else {
                            edit.frontBoxArtUri
                        }
                }
            }

            suspend fun resolveDetailSlot(
                pickedUri: String?,
                oldUri: String?,
                slot: String,
            ): String? {
                if (pickedUri.isNullOrBlank()) {
                    if (oldUri != null) {
                        customCoverManager.deleteOwnedCustomFile(oldUri)
                    }
                    return null
                }
                if (isContentUri(pickedUri)) {
                    return customCoverManager.importDetailMedia(game.id, slot, Uri.parse(pickedUri))
                }
                return pickedUri
            }

            val finalBannerUri = resolveDetailSlot(edit.bannerUri, existing?.bannerUrl, CustomCoverManager.SLOT_BANNER)
            val finalBackUri = resolveDetailSlot(edit.backBoxArtUri, existing?.boxArtBackUrl, CustomCoverManager.SLOT_BACK)
            val finalLogoUri = resolveDetailSlot(edit.logoUri, existing?.logoUrl, CustomCoverManager.SLOT_LOGO)

            val oldScreenshots =
                existing?.screenshotUrlsJson?.let { screenScraperClient.deserializeScreenshots(it) }.orEmpty()
            val finalScreenshots =
                edit.screenshotUris
                    .take(12)
                    .mapNotNull { uriStr ->
                        when {
                            uriStr.isBlank() -> null
                            isContentUri(uriStr) ->
                                customCoverManager.importDetailMedia(
                                    game.id,
                                    CustomCoverManager.SLOT_SCREENSHOT,
                                    Uri.parse(uriStr),
                                )
                            else -> uriStr
                        }
                    }
                    .distinct()

            val keptShotSet = finalScreenshots.toSet()
            oldScreenshots.filter { it !in keptShotSet }.forEach { removed ->
                customCoverManager.deleteOwnedCustomFile(removed)
            }

            val trimmedTitle = edit.title.trim()
            val newCustomName = trimmedTitle.takeIf { it.isNotBlank() && it != game.title }
            val trimmedDev = edit.developer.trim().takeIf { it.isNotBlank() }

            fun normalizeTags(raw: String): String? =
                raw.split(Regex("[,|/•]+"))
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinctBy { it.lowercase() }
                    .joinToString(", ")
                    .takeIf { it.isNotBlank() }

            val parsedRating: Float?
            val preservedRatingCount: Int?
            if (edit.preserveExistingRating && existing?.rating != null && existing.rating!! > 0f) {
                parsedRating = existing.rating
                preservedRatingCount = existing.ratingCount
            } else {
                parsedRating =
                    edit.ratingText.trim().replace(',', '.').toFloatOrNull()?.takeIf { !it.isNaN() }?.coerceIn(0f, 5f)
                preservedRatingCount =
                    if (parsedRating != null && parsedRating == existing?.rating) {
                        existing.ratingCount
                    } else {
                        null
                    }
            }
            val normalizedCrc =
                fileMetadataFlow.value.crc32?.trim()?.uppercase()?.takeIf { it.isNotBlank() && it != "0" }
                    ?: existing?.crc32

            val updatedGame =
                game.copy(
                    customName = newCustomName,
                    developer = trimmedDev,
                    customCoverUri = newCustomCoverUri,
                    coverFrontUrl = newCoverFrontUrl,
                )
            val updatedDetails =
                (existing ?: GameDetails(gameId = game.id)).copy(
                    synopsis = edit.synopsis.trim().takeIf { it.isNotBlank() },
                    publisher = trimmedDev,
                    releaseDate = edit.releaseDate.trim().takeIf { it.isNotBlank() },
                    genres = normalizeTags(edit.genres),
                    families = normalizeTags(edit.families),
                    rating = parsedRating,
                    ratingCount = preservedRatingCount,
                    bannerUrl = finalBannerUri,
                    logoUrl = finalLogoUri,
                    boxArtFrontUrl = newBoxArtFrontUrl,
                    boxArtBackUrl = finalBackUri,
                    screenshotUrlsJson = screenScraperClient.serializeScreenshots(finalScreenshots),
                    crc32 = normalizedCrc,
                    scraperSource = "Custom",
                    lastScrapedAt = System.currentTimeMillis(),
                )

            retrogradeDb.withTransaction {
                retrogradeDb.gameDao().update(listOf(updatedGame))
                retrogradeDb.gameDetailsDao().insertOrUpdate(updatedDetails)
            }
            CoverAspectRatioCache.invalidate(game.customCoverUri)
            CoverAspectRatioCache.invalidate(newCustomCoverUri)
            CoverAspectRatioCache.invalidate(game.coverFrontUrl)
            CoverAspectRatioCache.invalidate(newCoverFrontUrl)
            appContext.imageLoader.memoryCache?.clear()
            PlayActivityThumbnailManager.refreshForGameAsync(appContext, retrogradeDb, updatedGame)
            true
        }
    }

    suspend fun clearCustomMetadata(): Boolean {
        scrapeJob?.cancelAndJoin()
        isScrapingFlow.value = false
        return withContext(Dispatchers.IO + NonCancellable) {
            val gwd = gameWithDetailsFlow.first() ?: return@withContext false
            val game = gwd.game
            val existing = gwd.details

            customCoverManager.deleteCover(game.id)
            if (existing?.scraperSource == "Custom") {
                customCoverManager.deleteOwnedCustomFile(existing.bannerUrl)
                customCoverManager.deleteOwnedCustomFile(existing.logoUrl)
                customCoverManager.deleteOwnedCustomFile(existing.boxArtBackUrl)
                existing.screenshotUrlsJson?.let {
                    screenScraperClient.deserializeScreenshots(it).forEach { shot ->
                        customCoverManager.deleteOwnedCustomFile(shot)
                    }
                }
            }

            val clearedGame = game.copy(customName = null, customCoverUri = null)
            retrogradeDb.withTransaction {
                retrogradeDb.gameDao().update(
                    listOf(clearedGame),
                )
                if (existing?.scraperSource == "Custom") {
                    retrogradeDb.gameDetailsDao().deleteDetailsForGame(game.id)
                }
            }
            CoverAspectRatioCache.invalidate(game.customCoverUri)
            CoverAspectRatioCache.invalidate(game.coverFrontUrl)
            appContext.imageLoader.memoryCache?.clear()
            PlayActivityThumbnailManager.refreshForGameAsync(appContext, retrogradeDb, clearedGame)
            true
        }
    }

    private suspend fun scrapeGame(game: Game, force: Boolean) = withContext(Dispatchers.IO) {
        if (isScrapingFlow.value) return@withContext
        isScrapingFlow.value = true
        Timber.tag("GameDetailViewModel").i("scrapeGame triggered for gameId=${game.id}, title=${game.title}, file=${game.fileName}")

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
            romHashJob.join()
            val meta = fileMetadataFlow.value
            val crc = meta.crc32
            val fileSize = meta.romSizeBytes ?: meta.fileSizeBytes

            val libretroRom = BatchScraperManager.findLibretroRomByCrc(libretroDbManager, crc)
            val fileNameRom =
                if (libretroRom == null) BatchScraperManager.findLibretroRomByFileName(libretroDbManager, game) else null
            val dbFallbackRom = libretroRom ?: fileNameRom

            val romBasename = LibraryGameArchiveManager.identityBase(game)
            val systemId = game.systemId
            val downloadedUrlMap = ConcurrentHashMap<String, java.io.File>()

            val restoredTitle = BatchScraperManager.resolveRestoredTitle(appContext, game, dbFallbackRom)
            val canonicalTitle =
                BatchScraperManager.resolveCanonicalSearchTitle(appContext, game, libretroRom, fileNameRom)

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
                            logoQuality = mediaQualityConfig.downloadQualityFor(MediaQualityTarget.LOGO),
                            videoQuality = mediaQualityConfig.downloadQualityFor(MediaQualityTarget.VIDEO),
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
                    } catch (_: Throwable) {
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
                if (!force && latestDetails?.scraperSource == "Custom") {
                    return@withContext
                }
                val finalBack =
                    finalBackBoxArtUri ?: if (force) (screenScraperData?.boxArtBackUrl ?: existingBackBoxArt) else (existingBackBoxArt ?: screenScraperData?.boxArtBackUrl)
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
                    boxArtBackUrl = finalBack,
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

                if (force) {
                    if (existingDetails?.bannerUrl != null && existingDetails.bannerUrl != finalBannerUri) {
                        customCoverManager.deleteOwnedCustomFile(existingDetails.bannerUrl)
                    }
                    if (existingDetails?.logoUrl != null && existingDetails.logoUrl != finalLogoUri) {
                        customCoverManager.deleteOwnedCustomFile(existingDetails.logoUrl)
                    }
                    if (existingDetails?.boxArtBackUrl != null && existingDetails.boxArtBackUrl != finalBack) {
                        customCoverManager.deleteOwnedCustomFile(existingDetails.boxArtBackUrl)
                    }
                    val mergedShotSet = mergedScreenshotUris.toSet()
                    existingDetails?.screenshotUrlsJson?.let {
                        screenScraperClient.deserializeScreenshots(it)
                            .filter { shot -> shot !in mergedShotSet }
                            .forEach { removed -> customCoverManager.deleteOwnedCustomFile(removed) }
                    }
                }

                val latestGame = retrogradeDb.gameDao().selectById(game.id) ?: game
                val nextTitle =
                    BatchScraperManager.resolveFinalTitle(
                        latestGame.title,
                        onlineTitle,
                        libretroRom != null,
                        restoredTitle,
                        latestGame,
                    )
                val resolvedExistingCover = latestGame.resolvedCoverFrontUrl()
                val shouldUpdateCover =
                    (finalBoxArtUri != null && finalBoxArtUri != latestGame.coverFrontUrl) ||
                        resolvedExistingCover != latestGame.coverFrontUrl

                val updatedGameForThumb =
                    if (nextTitle != null || shouldUpdateCover) {
                        val updatedGame = latestGame.copy(
                            title = nextTitle ?: latestGame.title,
                            coverFrontUrl = if (finalBoxArtUri != null) finalBoxArtUri else resolvedExistingCover,
                        )
                        retrogradeDb.gameDao().update(listOf(updatedGame))
                        updatedGame
                    } else {
                        latestGame
                    }
                if (force) {
                    appContext.imageLoader.memoryCache?.clear()
                }
                if (shouldUpdateCover || force) {
                    PlayActivityThumbnailManager.refreshForGameAsync(appContext, retrogradeDb, updatedGameForThumb)
                }
            } else {
                val existing = retrogradeDb.gameDetailsDao().getGameDetailsDirect(game.id)
                if (!force && existing?.scraperSource == "Custom") {
                    return@withContext
                }
                val latestGame = retrogradeDb.gameDao().selectById(game.id) ?: game
                val wasBrokenTitle = ScreenScraperClient.isBrokenNonGameTitle(latestGame.title)
                val repairedTitle =
                    BatchScraperManager.resolveFinalTitle(latestGame.title, null, false, restoredTitle, latestGame)
                if (repairedTitle != null) {
                    retrogradeDb.gameDao().update(listOf(latestGame.copy(title = repairedTitle)))
                }
                val normalizedCrc = crc?.trim()?.uppercase()?.takeIf { it.isNotBlank() && it != "0" }
                    ?: existing?.crc32
                val fallbackSource =
                    if (wasBrokenTitle && existing?.scraperSource != "Custom") {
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
        } catch (e: CancellationException) {
            Timber.tag("GameDetailViewModel").i("scrapeGame cancelled for gameId=${game.id}")
            throw e
        } catch (e: Exception) {
            Timber.tag("GameDetailViewModel").e(e, "scrapeGame error for gameId=${game.id}")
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

    companion object {
        private const val MAX_HASH_ON_OPEN_BYTES = 64L * 1024 * 1024
    }
}
