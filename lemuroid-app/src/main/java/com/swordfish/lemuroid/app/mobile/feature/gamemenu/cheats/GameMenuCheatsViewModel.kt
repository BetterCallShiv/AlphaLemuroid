package com.swordfish.lemuroid.app.mobile.feature.gamemenu.cheats

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.GameMenuActivity
import com.swordfish.lemuroid.lib.cheats.CheatSupport
import com.swordfish.lemuroid.lib.cheats.CheatType
import com.swordfish.lemuroid.lib.cheats.CheatValidator
import com.swordfish.lemuroid.lib.cheats.GameIdentity
import com.swordfish.lemuroid.lib.cheats.GameIdentityResolver
import com.swordfish.lemuroid.lib.cheats.ValidationResult
import com.swordfish.lemuroid.lib.cheats.cht.CheatVersionMismatch
import com.swordfish.lemuroid.lib.cheats.cht.ChtDiscoveryManager
import com.swordfish.lemuroid.lib.cheats.cht.ChtExportManager
import com.swordfish.lemuroid.lib.cheats.cht.ChtImportManager
import com.swordfish.lemuroid.lib.cheats.cht.ImportMode
import com.swordfish.lemuroid.lib.cheats.cht.ImportPreview
import com.swordfish.lemuroid.lib.cheats.cht.ImportResult
import com.swordfish.lemuroid.lib.cheats.cht.OnlineCheatEntry
import com.swordfish.lemuroid.lib.cheats.cht.OnlineCheatRepository
import com.swordfish.lemuroid.lib.cheats.sync.NativeCheatSyncManager
import com.swordfish.lemuroid.lib.cheats.sync.ThreeDsCheatSync
import com.swordfish.lemuroid.lib.cheats.sync.ThreeDsModEntry
import com.swordfish.lemuroid.lib.cheats.sync.ThreeDsModManager
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.dao.CheatDao
import com.swordfish.lemuroid.lib.library.db.dao.DataFileDao
import com.swordfish.lemuroid.lib.library.db.entity.Cheat
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.scraper.ScreenScraperClient
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.InputStream
import java.io.OutputStream

data class OnlineCheatSearchState(
    val isVisible: Boolean = false,
    val query: String = "",
    val isLoadingIndex: Boolean = false,
    val isRefreshingOnline: Boolean = false,
    val isDownloading: Boolean = false,
    val results: List<OnlineCheatEntry> = emptyList(),
    val error: String? = null,
)

class GameMenuCheatsViewModel(
    private val context: Context,
    val game: Game,
    private val cheatDao: CheatDao,
    private val isInGameSession: Boolean = false,
    private val coreId: CoreID? = null,
    private val dataFileDao: DataFileDao? = null,
) : ViewModel() {
    val gameId: Int get() = game.id
    val systemId: String get() = game.systemId
    val isThreeDsSystem: Boolean = game.systemId.equals(SystemID.NINTENDO_3DS.dbname, ignoreCase = true)

    private val _resolvedIdentity = MutableStateFlow<GameIdentity?>(GameIdentityResolver.getCached(context, game))
    val resolvedIdentity: StateFlow<GameIdentity?> = _resolvedIdentity.asStateFlow()

    private val _threeDsMods = MutableStateFlow<List<ThreeDsModEntry>>(emptyList())
    val threeDsMods: StateFlow<List<ThreeDsModEntry>> = _threeDsMods.asStateFlow()

    private val _threeDsMissingTitleId = MutableStateFlow(false)
    val threeDsMissingTitleId: StateFlow<Boolean> = _threeDsMissingTitleId.asStateFlow()

    private val _modSuccessMessage = MutableStateFlow<String?>(null)
    val modSuccessMessage: StateFlow<String?> = _modSuccessMessage.asStateFlow()

    private val _restartRequiredForCheats = MutableStateFlow(false)
    val restartRequiredForCheats: StateFlow<Boolean> = _restartRequiredForCheats.asStateFlow()

    @Volatile
    private var initialActiveCheats: List<String>? = null

    @Volatile
    private var initialThreeDsModsSignature: String? = null

    private val directoriesManager = DirectoriesManager(context.applicationContext)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            if (isInGameSession) {
                initialActiveCheats =
                    runCatching {
                        listActiveCheats(cheatDao.getCheatsForGameSync(game.id))
                    }.getOrNull()
            }
            runCatching {
                val dataFiles = dataFileDao?.selectDataFilesForGame(game.id).orEmpty()
                val resolved = GameIdentityResolver.resolve(context, game, dataFiles)
                _resolvedIdentity.value = resolved
                if (isThreeDsSystem) {
                    refreshThreeDsModsState(resolved.threeDsTitleId, captureInitialBaseline = isInGameSession)
                }
            }.onFailure {
                Timber.w(it, "Failed to resolve GameIdentity for game %d", game.id)
                if (isThreeDsSystem) {
                    _threeDsMissingTitleId.value = _resolvedIdentity.value?.threeDsTitleId.isNullOrBlank()
                }
            }
            runCatching {
                val discovered = ChtDiscoveryManager.syncDiscoveredCheats(context, game, cheatDao)
                if (discovered > 0) {
                    syncNativeCheatsIfNeeded(markRestart = false)
                }
            }.onFailure {
                Timber.e(it, "Failed to auto-discover cheats in GameMenuCheatsViewModel for ${game.id}")
            }
        }
    }

    val cheats: StateFlow<List<Cheat>> =
        cheatDao.getCheatsForGame(game.id)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val masterCodes: StateFlow<List<Cheat>> =
        cheatDao.getMasterCodesForGame(game.id)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _editingCheat = MutableStateFlow<Cheat?>(null)
    val editingCheat: StateFlow<Cheat?> = _editingCheat.asStateFlow()

    private val _importPreview = MutableStateFlow<ImportPreview?>(null)
    val importPreview: StateFlow<ImportPreview?> = _importPreview.asStateFlow()

    private val _onlineSearchState = MutableStateFlow(OnlineCheatSearchState())
    val onlineSearchState: StateFlow<OnlineCheatSearchState> = _onlineSearchState.asStateFlow()

    private val _importResult = MutableStateFlow<ImportResult?>(null)
    val importResult: StateFlow<ImportResult?> = _importResult.asStateFlow()

    private val _exportSuccess = MutableStateFlow<Int?>(null)
    val exportSuccess: StateFlow<Int?> = _exportSuccess.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _importTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val importTrigger: SharedFlow<Unit> = _importTrigger.asSharedFlow()

    private val _exportTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val exportTrigger: SharedFlow<Unit> = _exportTrigger.asSharedFlow()

    private val _clearAllTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val clearAllTrigger: SharedFlow<Unit> = _clearAllTrigger.asSharedFlow()

    private val _importModTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val importModTrigger: SharedFlow<Unit> = _importModTrigger.asSharedFlow()

    fun triggerImport() {
        _importTrigger.tryEmit(Unit)
    }

    fun triggerImportThreeDsMod() {
        val titleId = _resolvedIdentity.value?.threeDsTitleId
        if (!ThreeDsModManager.isValidTitleId(titleId)) {
            _errorMessage.value = context.getString(R.string.cheat_3ds_mods_need_title_id)
            return
        }
        _importModTrigger.tryEmit(Unit)
    }

    fun importThreeDsMod(
        uri: Uri,
        fileName: String,
        contentResolver: ContentResolver,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val titleId = ensureIdentityResolved().threeDsTitleId
                if (!ThreeDsModManager.isValidTitleId(titleId)) {
                    _errorMessage.value = context.getString(R.string.cheat_3ds_mods_need_title_id)
                    return@launch
                }
                val hardcoreActive = NativeCheatSyncManager.isRetroAchievementsHardcoreActive(context)
                val imported =
                    contentResolver.openInputStream(uri)?.use { stream ->
                        ThreeDsModManager.importMod(
                            savesDir = directoriesManager.getSavesDirectory(),
                            titleId = titleId!!,
                            fileName = fileName,
                            inputStream = stream,
                            coreId = coreId ?: CoreID.AZAHAR,
                            hardcoreActive = hardcoreActive,
                        )
                    } ?: throw java.io.IOException("Could not read selected mod file")
                refreshThreeDsModsState(titleId, captureInitialBaseline = false)
                updateRestartRequiredFlag(hardcoreActive)
                _modSuccessMessage.value = context.getString(R.string.cheat_3ds_mods_import_success, imported.displayName)
            } catch (e: Exception) {
                _errorMessage.value = e.message ?: context.getString(R.string.cheat_3ds_mods_import_failed)
            }
        }
    }

    fun toggleThreeDsMod(mod: ThreeDsModEntry) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val titleId = ensureIdentityResolved().threeDsTitleId ?: return@launch
                val hardcoreActive = NativeCheatSyncManager.isRetroAchievementsHardcoreActive(context)
                ThreeDsModManager.setModEnabled(
                    savesDir = directoriesManager.getSavesDirectory(),
                    titleId = titleId,
                    modId = mod.id,
                    enabled = !mod.enabled,
                    coreId = coreId ?: CoreID.AZAHAR,
                    hardcoreActive = hardcoreActive,
                )
                refreshThreeDsModsState(titleId, captureInitialBaseline = false)
                updateRestartRequiredFlag(hardcoreActive)
            } catch (e: Exception) {
                _errorMessage.value = context.getString(R.string.cheat_3ds_mods_toggle_failed, e.message)
            }
        }
    }

    fun deleteThreeDsMod(mod: ThreeDsModEntry) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val titleId = ensureIdentityResolved().threeDsTitleId ?: return@launch
                val hardcoreActive = NativeCheatSyncManager.isRetroAchievementsHardcoreActive(context)
                ThreeDsModManager.deleteMod(
                    savesDir = directoriesManager.getSavesDirectory(),
                    titleId = titleId,
                    modId = mod.id,
                    coreId = coreId ?: CoreID.AZAHAR,
                    hardcoreActive = hardcoreActive,
                )
                refreshThreeDsModsState(titleId, captureInitialBaseline = false)
                updateRestartRequiredFlag(hardcoreActive)
            } catch (e: Exception) {
                _errorMessage.value = context.getString(R.string.cheat_3ds_mods_delete_failed, e.message)
            }
        }
    }

    fun dismissModSuccessMessage() {
        _modSuccessMessage.value = null
    }

    fun triggerExport() {
        _exportTrigger.tryEmit(Unit)
    }

    fun triggerClearAll() {
        _clearAllTrigger.tryEmit(Unit)
    }

    fun clearAllCheats() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                cheatDao.deleteCheatsForGame(game.id)
                syncNativeCheatsIfNeeded()
            } catch (e: Exception) {
                _errorMessage.value = context.getString(R.string.cheat_clear_all_failed, e.message)
            }
        }
    }

    private val importManager = ChtImportManager(cheatDao)
    private val exportManager = ChtExportManager()
    private val onlineCheatRepository = OnlineCheatRepository(context.applicationContext)
    private var onlineIndexLoaded: Boolean = false
    private var onlineSearchJob: Job? = null
    private var onlineFilterJob: Job? = null

    fun openOnlineSearch() {
        val initialQuery =
            ScreenScraperClient.cleanSearchTitle(game.customName ?: game.title)
                .ifBlank { game.fileName.substringBeforeLast('.') }
        _onlineSearchState.value =
            OnlineCheatSearchState(
                isVisible = true,
                query = initialQuery,
                isLoadingIndex = true,
            )
        if (onlineIndexLoaded) {
            filterOnlineResults(delayMs = 0L)
        } else {
            loadOnlineIndex(forceRefresh = false)
        }
    }

    fun refreshOnlineSearch() {
        loadOnlineIndex(forceRefresh = true)
    }

    private fun loadOnlineIndex(forceRefresh: Boolean) {
        cancelOnlineJobs()
        onlineSearchJob =
            viewModelScope.launch(Dispatchers.IO) {
                if (!onlineCheatRepository.hasSourcesForSystem(game.systemId)) {
                    _onlineSearchState.value =
                        _onlineSearchState.value.copy(
                            isLoadingIndex = false,
                            isRefreshingOnline = false,
                            error = context.getString(R.string.cheat_search_online_no_database, game.systemId.uppercase()),
                        )
                    return@launch
                }

                val currentResults = _onlineSearchState.value.results
                _onlineSearchState.value =
                    _onlineSearchState.value.copy(
                        isLoadingIndex = currentResults.isEmpty(),
                        isRefreshingOnline = currentResults.isNotEmpty(),
                        error = null,
                    )

                val identity = ensureIdentityResolved()

                var hasOfflineResults = false
                if (onlineCheatRepository.hasOfflineSourcesForSystem(game.systemId)) {
                    val offlineReady =
                        onlineCheatRepository.prepareOfflineSources(
                            systemId = game.systemId,
                            game = game,
                            identity = identity,
                            forceRefresh = forceRefresh,
                        )
                    if (offlineReady) {
                        val offlineResults = searchCurrentQuery(identity)
                        hasOfflineResults = offlineResults.isNotEmpty()
                        if (hasOfflineResults) {
                            _onlineSearchState.value =
                                _onlineSearchState.value.copy(
                                    isLoadingIndex = false,
                                    isRefreshingOnline = true,
                                    results = offlineResults,
                                    error = null,
                                )
                        }
                    }
                }

                try {
                    val onlineReady =
                        onlineCheatRepository.prepareOnlineSources(
                            systemId = game.systemId,
                            game = game,
                            identity = identity,
                            forceRefresh = forceRefresh,
                        )
                    onlineIndexLoaded = onlineReady || hasOfflineResults
                    val combinedResults = searchCurrentQuery(identity)
                    _onlineSearchState.value =
                        _onlineSearchState.value.copy(
                            isLoadingIndex = false,
                            isRefreshingOnline = false,
                            results = combinedResults,
                            error =
                                if (!onlineReady && !hasOfflineResults && combinedResults.isEmpty()) {
                                    context.getString(R.string.cheat_search_online_no_database, game.systemId.uppercase())
                                } else {
                                    null
                                },
                        )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val existing = _onlineSearchState.value.results
                    if (existing.isNotEmpty()) {
                        onlineIndexLoaded = true
                        _onlineSearchState.value =
                            _onlineSearchState.value.copy(
                                isLoadingIndex = false,
                                isRefreshingOnline = false,
                                error = null,
                            )
                    } else {
                        _onlineSearchState.value =
                            _onlineSearchState.value.copy(
                                isLoadingIndex = false,
                                isRefreshingOnline = false,
                                error = e.message ?: context.getString(R.string.cheat_search_online_error_load),
                            )
                    }
                }
            }
    }

    private suspend fun ensureIdentityResolved(): GameIdentity {
        val current = _resolvedIdentity.value
        if (current != null && current.hasAnyId()) return current
        val dataFiles = runCatching { dataFileDao?.selectDataFilesForGame(game.id).orEmpty() }.getOrDefault(emptyList())
        val resolved =
            runCatching { GameIdentityResolver.resolve(context, game, dataFiles) }
                .getOrDefault(GameIdentity())
        _resolvedIdentity.value = resolved
        return resolved
    }

    fun updateOnlineSearchQuery(query: String) {
        _onlineSearchState.update { it.copy(query = query) }
        if (!_onlineSearchState.value.isLoadingIndex) filterOnlineResults(delayMs = ONLINE_FILTER_DELAY_MS)
    }

    private fun filterOnlineResults(delayMs: Long) {
        onlineFilterJob?.cancel()
        onlineFilterJob =
            viewModelScope.launch(Dispatchers.Default) {
                delay(delayMs)
                val results = searchCurrentQuery(_resolvedIdentity.value)
                _onlineSearchState.update { it.copy(isLoadingIndex = false, results = results) }
            }
    }

    private suspend fun searchCurrentQuery(identity: GameIdentity?): List<OnlineCheatEntry> {
        while (true) {
            val query = _onlineSearchState.value.query
            val results =
                onlineCheatRepository.search(
                    systemId = game.systemId,
                    query = query,
                    game = game,
                    identity = identity,
                )
            currentCoroutineContext().ensureActive()
            if (query == _onlineSearchState.value.query) return results
        }
    }

    private fun cancelOnlineJobs() {
        onlineSearchJob?.cancel()
        onlineSearchJob = null
        onlineFilterJob?.cancel()
        onlineFilterJob = null
    }

    fun selectOnlineCheat(entry: OnlineCheatEntry) {
        if (_onlineSearchState.value.isDownloading) return
        cancelOnlineJobs()
        onlineSearchJob =
            viewModelScope.launch(Dispatchers.IO) {
                _onlineSearchState.value =
                    _onlineSearchState.value.copy(
                        isDownloading = true,
                        error = null,
                    )
                try {
                    val content = onlineCheatRepository.downloadChtContent(entry)
                    val identity =
                        if (isThreeDsSystem) {
                            GameIdentity(threeDsTitleId = GameIdentityResolver.readThreeDsTitleId(context, game))
                        } else {
                            ensureIdentityResolved()
                        }
                    val existing = cheatDao.getCheatsForGameSync(game.id)
                    val preview =
                        importManager.generatePreview(
                            content = content,
                            fileName = entry.fileName,
                            game = game,
                            existingCheats = existing,
                            preferredFormat = entry.format,
                        ).copy(
                            gameCode = entry.resolvedGameCode,
                            versionMismatch = CheatVersionMismatch.find(game.systemId, entry, identity),
                        )
                    if (preview.candidates.isEmpty()) {
                        _onlineSearchState.value =
                            _onlineSearchState.value.copy(
                                isDownloading = false,
                                error = context.getString(R.string.cheat_search_online_no_entries, entry.displayTitle),
                            )
                    } else {
                        _onlineSearchState.value = OnlineCheatSearchState()
                        _importPreview.value = preview
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _onlineSearchState.value =
                        _onlineSearchState.value.copy(
                            isDownloading = false,
                            error = e.message ?: context.getString(R.string.cheat_search_online_error_download),
                        )
                }
            }
    }

    fun closeOnlineSearch() {
        cancelOnlineJobs()
        _onlineSearchState.value = OnlineCheatSearchState()
    }

    fun loadChtContentForImport(
        content: String,
        fileName: String,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val existing = cheatDao.getCheatsForGameSync(game.id)
                val preview = importManager.generatePreview(content, fileName, game, existing)
                if (preview.candidates.isEmpty()) {
                    _errorMessage.value = context.getString(R.string.cheat_import_error_empty)
                } else {
                    _importPreview.value = preview
                }
            } catch (e: Exception) {
                _errorMessage.value = context.getString(R.string.cheat_import_error_failed, e.message)
            }
        }
    }

    fun loadChtForImport(
        inputStream: InputStream,
        fileName: String,
    ) {
        try {
            val content = inputStream.bufferedReader(Charsets.UTF_8).readText()
            loadChtContentForImport(content, fileName)
        } catch (e: Exception) {
            _errorMessage.value = context.getString(R.string.cheat_import_error_failed, e.message)
        }
    }

    fun confirmImport(
        mode: ImportMode,
        selectedCandidateIndices: Set<Int>? = null,
    ) {
        val preview = _importPreview.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val result = importManager.executeImport(game, preview, mode, selectedCandidateIndices)
                linkThreeDsTitleId(preview.gameCode)
                syncNativeCheatsIfNeeded()
                _importResult.value = result
                _importPreview.value = null
            } catch (e: Exception) {
                _errorMessage.value = context.getString(R.string.settings_gpu_driver_import_error, e.message)
            }
        }
    }

    private fun linkThreeDsTitleId(cheatTitleId: String?) {
        if (!isThreeDsSystem || cheatTitleId == null || !ThreeDsModManager.isValidTitleId(cheatTitleId)) return
        val previousTitleId = _resolvedIdentity.value?.threeDsTitleId
        val titleId = GameIdentityResolver.readThreeDsTitleId(context, game) ?: cheatTitleId.trim().uppercase()
        if (titleId == previousTitleId) return
        ThreeDsCheatSync.removeAppCheats(
            savesDir = directoriesManager.getSavesDirectory(),
            coreId = coreId ?: CoreID.AZAHAR,
            titleId = previousTitleId,
        )
        GameIdentityResolver.rememberThreeDsTitleId(context, game, titleId)
        _resolvedIdentity.value = (_resolvedIdentity.value ?: GameIdentity()).copy(threeDsTitleId = titleId)
        refreshThreeDsModsState(titleId, captureInitialBaseline = false)
    }

    fun dismissImportPreview() {
        _importPreview.value = null
    }

    fun dismissImportResult() {
        _importResult.value = null
    }

    fun dismissExportSuccess() {
        _exportSuccess.value = null
    }

    fun dismissErrorMessage() {
        _errorMessage.value = null
    }

    fun exportToUri(
        uri: Uri,
        contentResolver: ContentResolver,
        cheatsToExport: List<Cheat>? = null,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val list = cheatsToExport ?: cheatDao.getCheatsForGameSync(game.id)
                contentResolver.openOutputStream(uri)?.use { stream ->
                    exportManager.export(stream, list, game.systemId)
                } ?: throw java.io.IOException("Could not open destination file")
                _exportSuccess.value = list.size
            } catch (e: Exception) {
                _errorMessage.value = context.getString(R.string.core_settings_export_failed, e.message)
            }
        }
    }

    fun exportCheats(
        outputStream: OutputStream,
        cheatsToExport: List<Cheat>? = null,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val list = cheatsToExport ?: cheatDao.getCheatsForGameSync(game.id)
                exportManager.export(outputStream, list, game.systemId)
                _exportSuccess.value = list.size
            } catch (e: Exception) {
                _errorMessage.value = context.getString(R.string.core_settings_export_failed, e.message)
            }
        }
    }

    fun prepareAddCheat() {
        _editingCheat.value = null
    }

    fun prepareEditCheat(cheat: Cheat) {
        _editingCheat.value = cheat
    }

    fun toggleCheat(cheat: Cheat) {
        viewModelScope.launch(Dispatchers.IO) {
            val newEnabled = !cheat.enabled
            cheatDao.setCheatEnabled(cheat.id, newEnabled)
            if (cheat.isMasterCode && !newEnabled) {
                cheatDao.setDependentCheatsEnabled(cheat.id, false)
            }
            syncNativeCheatsIfNeeded()
        }
    }

    fun deleteCheat(cheat: Cheat) {
        viewModelScope.launch(Dispatchers.IO) {
            if (cheat.isMasterCode) {
                cheatDao.clearMasterCodeReferences(cheat.id)
            }
            cheatDao.deleteCheat(cheat)
            syncNativeCheatsIfNeeded()
        }
    }

    fun saveCheat(
        title: String,
        description: String?,
        cheatType: CheatType,
        code: String,
        isMasterCode: Boolean,
        masterCodeId: Long?,
        enabled: Boolean,
    ): ValidationResult {
        val trimmedTitle = title.trim()
        if (trimmedTitle.isEmpty()) {
            return ValidationResult.Invalid("Cheat name cannot be empty")
        }

        val validation = CheatValidator.validate(cheatType, code, game.systemId)
        if (validation is ValidationResult.Invalid) {
            return validation
        }

        viewModelScope.launch(Dispatchers.IO) {
            val currentEditing = _editingCheat.value
            val cheatToSave =
                if (currentEditing != null) {
                    currentEditing.copy(
                        title = trimmedTitle,
                        description = description?.trim()?.ifEmpty { null },
                        cheatType = cheatType.id,
                        code = code.trim(),
                        isMasterCode = isMasterCode,
                        masterCodeId = if (isMasterCode) null else masterCodeId,
                        enabled = enabled,
                    )
                } else {
                    Cheat(
                        gameId = game.id,
                        title = trimmedTitle,
                        description = description?.trim()?.ifEmpty { null },
                        systemId = game.systemId,
                        cheatType = cheatType.id,
                        code = code.trim(),
                        isMasterCode = isMasterCode,
                        masterCodeId = if (isMasterCode) null else masterCodeId,
                        enabled = enabled,
                    )
                }

            if (currentEditing != null) {
                cheatDao.updateCheat(cheatToSave)
            } else {
                cheatDao.insertCheat(cheatToSave)
            }
            _editingCheat.value = null
            syncNativeCheatsIfNeeded()
        }

        return ValidationResult.Valid
    }

    private fun listActiveCheats(cheats: List<Cheat>): List<String> =
        CheatSupport.filterApplicableCheats(cheats)
            .filter { CheatSupport.canStayInMemory(it) }
            .map { "${it.cheatType}:${it.code.trim()}" }

    private fun computeThreeDsModsSignature(mods: List<ThreeDsModEntry>): String =
        mods
            .filter { it.enabled }
            .sortedBy { it.id }
            .joinToString("|") { "${it.id}:${it.totalBytes}:${it.relativePaths.joinToString(",")}" }

    private fun refreshThreeDsModsState(
        titleId: String?,
        captureInitialBaseline: Boolean,
    ) {
        val validTitleId = titleId?.takeIf { ThreeDsModManager.isValidTitleId(it) }
        _threeDsMissingTitleId.value = isThreeDsSystem && validTitleId == null
        val mods =
            if (validTitleId != null) {
                ThreeDsModManager.listMods(
                    savesDir = directoriesManager.getSavesDirectory(),
                    titleId = validTitleId,
                    coreId = coreId ?: CoreID.AZAHAR,
                )
            } else {
                emptyList()
            }
        _threeDsMods.value = mods
        if (captureInitialBaseline) {
            initialThreeDsModsSignature = computeThreeDsModsSignature(mods)
        }
    }

    private suspend fun updateRestartRequiredFlag(hardcoreActive: Boolean) {
        if (!isInGameSession) return
        val activeCheats = listActiveCheats(cheatDao.getCheatsForGameSync(game.id))
        val cheatBaseline = initialActiveCheats
        val cheatsChanged =
            if (CheatSupport.requiresRestartToApply(game.systemId)) {
                activeCheats != cheatBaseline
            } else {
                !activeCheats.containsAll(cheatBaseline.orEmpty())
            }
        val modsChanged =
            isThreeDsSystem &&
                initialThreeDsModsSignature != null &&
                computeThreeDsModsSignature(_threeDsMods.value) != initialThreeDsModsSignature
        _restartRequiredForCheats.value = !hardcoreActive && (cheatsChanged || modsChanged)
    }

    private suspend fun syncNativeCheatsIfNeeded(markRestart: Boolean = true) {
        if (!CheatSupport.isFileBackedSystem(game.systemId)) {
            if (markRestart) {
                updateRestartRequiredFlag(NativeCheatSyncManager.isRetroAchievementsHardcoreActive(context))
            }
            return
        }
        runCatching {
            val allCheats = cheatDao.getCheatsForGameSync(game.id)
            val dataFiles = dataFileDao?.selectDataFilesForGame(game.id).orEmpty()
            val hardcoreActive = NativeCheatSyncManager.isRetroAchievementsHardcoreActive(context)
            NativeCheatSyncManager.syncForGame(
                context = context,
                game = game,
                coreId = coreId,
                systemDir = directoriesManager.getSystemDirectory(),
                savesDir = directoriesManager.getSavesDirectory(),
                cheats = allCheats,
                hardcoreActive = hardcoreActive,
                dataFiles = dataFiles,
            )
            if (markRestart) {
                updateRestartRequiredFlag(hardcoreActive)
            }
        }.onFailure {
            Timber.e(it, "Failed to sync native cheat file for game %d", game.id)
        }
    }

    private companion object {
        const val ONLINE_FILTER_DELAY_MS = 200L
    }

    class Factory(
        private val context: Context,
        private val game: Game,
        private val cheatDao: CheatDao,
        private val isInGameSession: Boolean = false,
        private val coreId: CoreID? = null,
        private val dataFileDao: DataFileDao? = null,
    ) : ViewModelProvider.Factory {
        constructor(
            context: Context,
            gameMenuRequest: GameMenuActivity.GameMenuRequest,
            cheatDao: CheatDao,
            dataFileDao: DataFileDao? = null,
        ) : this(
            context = context,
            game = gameMenuRequest.game,
            cheatDao = cheatDao,
            isInGameSession = true,
            coreId = gameMenuRequest.coreConfig.coreID,
            dataFileDao = dataFileDao,
        )

        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return GameMenuCheatsViewModel(
                context = context,
                game = game,
                cheatDao = cheatDao,
                isInGameSession = isInGameSession,
                coreId = coreId,
                dataFileDao = dataFileDao,
            ) as T
        }
    }
}
