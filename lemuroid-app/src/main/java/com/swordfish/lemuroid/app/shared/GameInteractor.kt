package com.swordfish.lemuroid.app.shared

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.games.CoverAspectRatioCache
import com.swordfish.lemuroid.app.mobile.feature.shortcuts.ShortcutsGenerator
import com.swordfish.lemuroid.app.shared.game.GameLaunchCoverSpec
import com.swordfish.lemuroid.app.shared.game.GameLauncher
import com.swordfish.lemuroid.app.shared.game.GameProcessLock
import com.swordfish.lemuroid.app.shared.main.BusyActivity
import com.swordfish.lemuroid.app.shared.settings.SettingsScope
import com.swordfish.lemuroid.common.displayToast
import com.swordfish.lemuroid.lib.core.CoreVariablesManager
import com.swordfish.lemuroid.lib.game.JavaGameChoice
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.LibraryGameArchiveManager
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.VitaInstallation
import com.swordfish.lemuroid.lib.library.covers.CustomCoverManager
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.library.db.entity.GameDetails
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.saves.StatesManager
import com.swordfish.lemuroid.lib.scraper.MediaStorageManager
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.storage.scanner.VitaScanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File

class GameInteractor(
    private val activity: BusyActivity,
    private val retrogradeDb: RetrogradeDatabase,
    private val useLeanback: Boolean,
    private val shortcutsGenerator: ShortcutsGenerator,
    private val gameLauncher: GameLauncher,
    private val customCoverManager: CustomCoverManager,
) {
    fun onGamePlay(
        game: Game,
        minTransitionBeatMs: Long = 0L,
        onLaunchRejected: (() -> Unit)? = null,
        showLaunchCover: Boolean = false,
        launchCoverAspectRatioProvider: () -> Float = { GameLaunchCoverSpec.DEFAULT_ASPECT_RATIO },
    ): Boolean {
        if (!ensureNotBusy()) {
            return false
        }
        if (!ensureNotificationsPermissionAvailable()) {
            return false
        }
        return gameLauncher.launchGameAsync(
            activity = activity.activity(),
            game = game,
            loadSave = true,
            leanback = useLeanback,
            onLaunchRejected = onLaunchRejected,
            minLaunchBeatMs = minTransitionBeatMs,
            showLaunchCover = showLaunchCover && !useLeanback,
            launchCoverAspectRatioProvider = launchCoverAspectRatioProvider,
        )
    }

    fun onGameRestart(
        game: Game,
        minTransitionBeatMs: Long = 0L,
        onLaunchRejected: (() -> Unit)? = null,
        showLaunchCover: Boolean = false,
        launchCoverAspectRatioProvider: () -> Float = { GameLaunchCoverSpec.DEFAULT_ASPECT_RATIO },
    ): Boolean {
        if (!ensureNotBusy()) {
            return false
        }
        if (!ensureNotificationsPermissionAvailable()) {
            return false
        }
        return gameLauncher.launchGameAsync(
            activity = activity.activity(),
            game = game,
            loadSave = false,
            leanback = useLeanback,
            onLaunchRejected = onLaunchRejected,
            minLaunchBeatMs = minTransitionBeatMs,
            showLaunchCover = showLaunchCover && !useLeanback,
            launchCoverAspectRatioProvider = launchCoverAspectRatioProvider,
        )
    }

    fun onGameInstallVita(
        game: Game,
        minTransitionBeatMs: Long = 0L,
        onLaunchRejected: (() -> Unit)? = null,
        showLaunchCover: Boolean = false,
        launchCoverAspectRatioProvider: () -> Float = { GameLaunchCoverSpec.DEFAULT_ASPECT_RATIO },
    ): Boolean {
        if (!VitaInstallation.isVita(game)) {
            return false
        }
        if (!ensureNotBusy()) {
            return false
        }
        if (!ensureNotificationsPermissionAvailable()) {
            return false
        }
        return gameLauncher.launchGameAsync(
            activity = activity.activity(),
            game = game,
            loadSave = true,
            leanback = useLeanback,
            onLaunchRejected = onLaunchRejected,
            minLaunchBeatMs = minTransitionBeatMs,
            forceVitaRunMode = VitaInstallation.RUN_MODE_INSTALL,
            showLaunchCover = showLaunchCover && !useLeanback,
            launchCoverAspectRatioProvider = launchCoverAspectRatioProvider,
        )
    }

    fun onChooseJavaGame(
        game: Game,
        minTransitionBeatMs: Long = 0L,
        onLaunchRejected: (() -> Unit)? = null,
        showLaunchCover: Boolean = false,
        launchCoverAspectRatioProvider: () -> Float = { GameLaunchCoverSpec.DEFAULT_ASPECT_RATIO },
    ): Boolean {
        if (!ensureNotBusy()) {
            return false
        }
        if (!ensureNotificationsPermissionAvailable()) {
            return false
        }
        return gameLauncher.launchGameAsync(
            activity = activity.activity(),
            game = game,
            loadSave = true,
            leanback = useLeanback,
            onLaunchRejected = onLaunchRejected,
            minLaunchBeatMs = minTransitionBeatMs,
            chooseJavaGame = true,
            showLaunchCover = showLaunchCover && !useLeanback,
            launchCoverAspectRatioProvider = launchCoverAspectRatioProvider,
        )
    }

    fun canChooseJavaGame(game: Game): Boolean =
        game.systemId == SystemID.J2ME.dbname &&
            JavaGameChoice(activity.activity().applicationContext, game).isRemembered

    fun onFavoriteToggle(
        game: Game,
        isFavorite: Boolean,
    ) {
        GlobalScope.launch {
            retrogradeDb.gameDao().update(game.copy(isFavorite = isFavorite))
        }
    }

    fun onRemoveFromRecents(game: Game) {
        GlobalScope.launch(Dispatchers.IO) {
            retrogradeDb.gameDao().update(game.copy(lastPlayedAt = null))
        }
    }

    fun onCreateShortcut(game: Game) {
        GlobalScope.launch {
            shortcutsGenerator.pinShortcutForGame(game)
        }
    }

    fun supportShortcuts(): Boolean {
        return shortcutsGenerator.supportShortcuts()
    }

    private suspend fun markGameCustomized(gameId: Int) {
        val existingDetails = retrogradeDb.gameDetailsDao().getGameDetailsDirect(gameId)
        val lastScraped = existingDetails?.lastScrapedAt
        if (existingDetails == null || lastScraped == null || lastScraped == 0L) {
            val now = System.currentTimeMillis()
            retrogradeDb.gameDetailsDao().insertOrUpdate(
                (
                    existingDetails ?: GameDetails(
                        gameId = gameId,
                        scraperSource = "Custom",
                        lastScrapedAt = now,
                    )
                ).copy(
                    scraperSource = existingDetails?.scraperSource?.takeIf { it.isNotBlank() } ?: "Custom",
                    lastScrapedAt = now,
                ),
            )
        }
    }

    fun onSetCustomName(game: Game, customName: String) {
        GlobalScope.launch(Dispatchers.IO) {
            retrogradeDb.gameDao().update(game.copy(customName = customName))
            markGameCustomized(game.id)
        }
    }

    fun onClearCustomName(game: Game) {
        GlobalScope.launch {
            retrogradeDb.gameDao().update(game.copy(customName = null))
        }
    }

    fun onSetCustomCoverUri(game: Game, sourceUri: String) {
        GlobalScope.launch(Dispatchers.IO) {
            val localUri = customCoverManager.importCover(game.id, Uri.parse(sourceUri))
            CoverAspectRatioCache.invalidate(game.customCoverUri)
            CoverAspectRatioCache.invalidate(localUri)
            retrogradeDb.gameDao().update(game.copy(customCoverUri = localUri))
            markGameCustomized(game.id)
        }
    }


    fun onClearCustomCoverUri(game: Game) {
        GlobalScope.launch(Dispatchers.IO) {
            CoverAspectRatioCache.invalidate(game.customCoverUri)
            customCoverManager.deleteFrontCover(game.id)
            retrogradeDb.gameDao().update(game.copy(customCoverUri = null))
        }
    }


    data class VitaInstallInfo(
        val titleId: String?,
        val installed: Boolean,
        val dataBytes: Long,
        val sharedWithOtherGame: Boolean,
    )

    suspend fun vitaInstallInfo(game: Game): VitaInstallInfo? =
        withContext(Dispatchers.IO) {
            if (!VitaInstallation.isVita(game)) return@withContext null
            runCatching {
                val appContext = activity.activity().applicationContext
                val titleId = VitaInstallation.readTitleId(appContext, game)
                val systemDir = DirectoriesManager(appContext).getSystemDirectory()
                val installed = VitaInstallation.isInstalled(systemDir, titleId)
                if (!installed) {
                    return@runCatching VitaInstallInfo(titleId, false, 0L, false)
                }
                val dataBytes = VitaInstallation.titleDataBytes(systemDir, titleId)
                val shared =
                    titleId != null &&
                        retrogradeDb.gameDao().selectAllGames()
                            .filter { it.id != game.id && VitaInstallation.isVita(it) }
                            .any { VitaInstallation.readTitleId(appContext, it) == titleId }
                VitaInstallInfo(titleId, true, dataBytes, shared)
            }.onFailure {
                Timber.w(it, "Failed reading Vita install state for game=%d", game.id)
            }.getOrNull()
        }

    fun onUninstallVitaData(game: Game) {
        val appContext = activity.activity().applicationContext
        GlobalScope.launch(Dispatchers.IO) {
            if (!VitaInstallation.isVita(game)) return@launch
            if (GameProcessLock.isHeldByAnotherProcess(appContext)) {
                Timber.w("Blocked uninstalling Vita data for game=%d while game process is active", game.id)
                withContext(Dispatchers.Main) {
                    Toast.makeText(appContext, R.string.vita_delete_while_running, Toast.LENGTH_SHORT).show()
                }
                return@launch
            }
            val titleId = VitaInstallation.readTitleId(appContext, game)
            if (titleId == null) {
                Timber.w("Could not resolve Vita titleId for uninstall game=%d", game.id)
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        appContext,
                        appContext.getString(R.string.toast_vita_uninstall_failed, game.displayName()),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                return@launch
            }
            val systemDir = DirectoriesManager(appContext).getSystemDirectory()
            if (!VitaInstallation.tryBeginDeletingTitleData(titleId)) {
                Timber.w("Blocked uninstalling Vita data for game=%d while deletion already in progress", game.id)
                withContext(Dispatchers.Main) {
                    Toast.makeText(appContext, R.string.game_interactory_busy, Toast.LENGTH_SHORT).show()
                }
                return@launch
            }
            val removed =
                try {
                    val didRemove =
                        runCatching { VitaInstallation.removeTitleData(systemDir, titleId) }
                            .onFailure { Timber.w(it, "Failed uninstalling Vita data for game=%d (titleId=%s)", game.id, titleId) }
                            .getOrDefault(false)
                    if (didRemove) {
                        val prefs = SharedPreferencesHelper.getSharedPreferences(appContext)
                        val matchingGames =
                            runCatching { retrogradeDb.gameDao().selectAllGames() }
                                .getOrDefault(listOf(game))
                                .filter {
                                    VitaInstallation.isVita(it) &&
                                        (it.id == game.id || VitaInstallation.readTitleId(appContext, it) == titleId)
                                }
                        matchingGames.forEach { entry ->
                            val prefKey =
                                CoreVariablesManager.computeSharedPreferenceKey(
                                    VitaInstallation.RUN_MODE_KEY,
                                    entry.systemId,
                                    entry.id,
                                    SettingsScope.GAME,
                                )
                            CoreVariablesManager.removeCustomCoreVariable(prefs, prefKey)
                        }
                    }
                    didRemove
                } finally {
                    VitaInstallation.endDeletingTitleData(titleId)
                }
            Timber.i("Uninstalled Vita data for game=%d (titleId=%s, removed=%s)", game.id, titleId, removed)
            withContext(Dispatchers.Main) {
                val messageRes =
                    if (removed) R.string.toast_vita_uninstall_success else R.string.toast_vita_uninstall_failed
                Toast.makeText(
                    appContext,
                    appContext.getString(messageRes, game.displayName()),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    suspend fun vitaFreedBytes(game: Game): Pair<Long, Boolean>? =
        withContext(Dispatchers.IO) {
            runCatching {
                vitaDeletion(activity.activity().applicationContext, game)
                    ?.let {
                        val includesData = it.removeData && it.dataBytes > 0L
                        (it.gameBytes + if (includesData) it.dataBytes else 0L) to includesData
                    }
            }.getOrNull()
        }

    private class VitaDeletion(
        val titleId: String?,
        val folder: File?,
        val gameBytes: Long,
        val dataBytes: Long,
        val removeData: Boolean,
    )

    private suspend fun vitaDeletion(
        appContext: Context,
        game: Game,
    ): VitaDeletion? {
        if (!VitaInstallation.isVita(game)) return null
        val content = VitaInstallation.readContent(appContext, game)
        val titleId = content?.titleId
        val realFile = VitaInstallation.realFile(game)
        val folder =
            if (content?.format == VitaInstallation.Format.FOLDER) {
                realFile?.parentFile?.takeIf { VitaScanner.findParamSfo(it) != null }
            } else {
                null
            }
        val gameBytes =
            when {
                folder != null -> folder.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                realFile != null -> realFile.length()
                else ->
                    runCatching {
                        appContext.contentResolver.openFileDescriptor(Uri.parse(game.fileUri), "r")?.use { it.statSize }
                    }.getOrNull()?.coerceAtLeast(0L) ?: 0L
            }
        val shared =
            titleId != null &&
                retrogradeDb.gameDao().selectAllGames()
                    .filter { it.id != game.id && VitaInstallation.isVita(it) }
                    .any { VitaInstallation.readTitleId(appContext, it) == titleId }
        val systemDir = DirectoriesManager(appContext).getSystemDirectory()
        val dataBytes = if (shared) 0L else VitaInstallation.titleDataBytes(systemDir, titleId)
        return VitaDeletion(titleId, folder, gameBytes, dataBytes, !shared)
    }

    fun onDeleteGame(game: Game) {
        val appContext = activity.activity().applicationContext
        GlobalScope.launch(Dispatchers.IO) {
            if (VitaInstallation.isVita(game) && GameProcessLock.isHeldByAnotherProcess(appContext)) {
                Timber.w("Blocked deleting Vita game=%d while game process is active", game.id)
                withContext(Dispatchers.Main) {
                    Toast.makeText(appContext, R.string.vita_delete_while_running, Toast.LENGTH_SHORT).show()
                }
                return@launch
            }
            Timber.i("Deleting game=%d (%s, file=%s)", game.id, game.systemId, game.fileName)
            val vitaDeletion =
                runCatching { vitaDeletion(appContext, game) }
                    .onFailure { Timber.w(it, "Failed computing Vita deletion plan for game=%d", game.id) }
                    .getOrNull()
            val lockedVitaTitleId =
                if (vitaDeletion != null && vitaDeletion.removeData) vitaDeletion.titleId else null
            if (lockedVitaTitleId != null && !VitaInstallation.tryBeginDeletingTitleData(lockedVitaTitleId)) {
                Timber.w("Blocked deleting Vita game=%d while deletion already in progress (titleId=%s)", game.id, lockedVitaTitleId)
                withContext(Dispatchers.Main) {
                    Toast.makeText(appContext, R.string.game_interactory_busy, Toast.LENGTH_SHORT).show()
                }
                return@launch
            }
            try {
            val romBasename = LibraryGameArchiveManager.identityBase(game)

            val dataFiles = runCatching {
                retrogradeDb.dataFileDao().selectDataFilesForGame(game.id)
            }.getOrDefault(emptyList())
            dataFiles.forEach { dataFile ->
                deleteUriFile(appContext, dataFile.fileUri)
            }
            if (dataFiles.isNotEmpty()) {
                runCatching { retrogradeDb.dataFileDao().delete(dataFiles) }
            }

            val vitaFolder = vitaDeletion?.folder
            val romDeleted =
                if (vitaFolder != null) {
                    vitaFolder.deleteRecursively()
                } else {
                    deleteUriFile(appContext, game.fileUri)
                }
            if (vitaDeletion != null && vitaDeletion.removeData) {
                runCatching {
                    VitaInstallation.removeTitleData(
                        DirectoriesManager(appContext).getSystemDirectory(),
                        vitaDeletion.titleId,
                    )
                }.onFailure {
                    Timber.w(it, "Failed removing Vita title data for game=%d (titleId=%s)", game.id, vitaDeletion.titleId)
                }
            }

            val remainingGames =
                runCatching {
                    retrogradeDb.gameDao().selectAllGames()
                }.getOrDefault(emptyList()).filter { it.id != game.id }

            val hasOtherGameWithSameBasename =
                remainingGames.any {
                    LibraryGameArchiveManager.identityBase(it) == romBasename
                }
            val hasOtherGameWithSameBasenameInSystem =
                remainingGames.any {
                    it.systemId == game.systemId &&
                        LibraryGameArchiveManager.identityBase(it) == romBasename
                }

            if (!hasOtherGameWithSameBasenameInSystem) {
                runCatching {
                    MediaStorageManager(appContext).deleteMediaForGame(game.systemId, romBasename)
                }
            }
            runCatching {
                customCoverManager.deleteCover(game.id)
            }

            val directoriesManager = DirectoriesManager(appContext)
            if (!hasOtherGameWithSameBasename && !VitaInstallation.isVita(game)) {
                val savesDir = directoriesManager.getSavesDirectory()
                runCatching {
                    File(savesDir, "$romBasename.srm").delete()
                }
                runCatching {
                    File(savesDir, "$romBasename.rtc").delete()
                }
            }

            val coreNames =
                runCatching {
                    GameSystem.findById(game.systemId).systemCoreConfigs.map { it.coreID.coreName }.toSet()
                }.getOrDefault(emptySet())
            val statesDir = directoriesManager.getStatesDirectory()

            @Suppress("DEPRECATION")
            val internalStatesDir = directoriesManager.getInternalStatesDirectory()
            val previewsDir = directoriesManager.getStatesPreviewDirectory()

            coreNames.forEach { coreName ->
                val otherUsesCoreAndFile =
                    remainingGames.any { other ->
                        other.fileName == game.fileName &&
                            runCatching {
                                GameSystem.findById(other.systemId).systemCoreConfigs.any {
                                    it.coreID.coreName == coreName
                                }
                            }.getOrDefault(false)
                    }
                if (!otherUsesCoreAndFile) {
                    runCatching {
                        deleteGameStateFiles(File(statesDir, coreName), game.fileName)
                    }
                    runCatching {
                        deleteGameStateFiles(File(internalStatesDir, coreName), game.fileName)
                    }
                    runCatching {
                        deleteGamePreviewFiles(File(previewsDir, coreName), game.fileName)
                    }
                }
            }

            if (remainingGames.none { it.fileName == game.fileName }) {
                runCatching {
                    deleteGameStateFiles(internalStatesDir, game.fileName)
                }
            }

            runCatching { retrogradeDb.gameDetailsDao().deleteDetailsForGame(game.id) }
            runCatching { retrogradeDb.cheatDao().deleteCheatsForGame(game.id) }
            runCatching { retrogradeDb.gameDao().delete(listOf(game)) }

            Timber.i(
                "Deleted game=%d (%s): romDeleted=%s vitaFolder=%s removeVitaData=%s",
                game.id,
                game.systemId,
                romDeleted,
                vitaFolder != null,
                vitaDeletion?.removeData == true,
            )
            withContext(Dispatchers.Main) {
                val message = if (romDeleted) {
                    appContext.getString(R.string.toast_delete_rom_success, game.displayName())
                } else {
                    appContext.getString(R.string.toast_delete_rom_partial, game.displayName())
                }
                Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
            }
            } finally {
                if (lockedVitaTitleId != null) {
                    VitaInstallation.endDeletingTitleData(lockedVitaTitleId)
                }
            }
        }
    }

    private fun deleteUriFile(context: Context, uriString: String): Boolean {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return false
        return when (uri.scheme) {
            "content" -> {
                val deletedByContract = runCatching {
                    DocumentsContract.deleteDocument(context.contentResolver, uri)
                }.onFailure {
                    Timber.w(it, "DocumentsContract.deleteDocument failed for scheme=content")
                }.getOrDefault(false)
                if (deletedByContract) {
                    true
                } else {
                    runCatching {
                        DocumentFile.fromSingleUri(context, uri)?.delete() == true
                    }.onFailure {
                        Timber.w(it, "DocumentFile.delete failed for scheme=content")
                    }.getOrDefault(false)
                }
            }
            "file", null -> {
                val path = uri.path ?: return false
                val file = File(path)
                !file.exists() || file.delete()
            }
            else -> false
        }
    }

    private fun deleteGameStateFiles(
        dir: File,
        fileName: String,
    ) {
        if (!dir.exists() || !dir.isDirectory) return
        val exactNames =
            buildSet {
                add("$fileName.state")
                add("$fileName.state.metadata")
                add("$fileName.quick")
                add("$fileName.quick.metadata")
                for (index in 1..StatesManager.MAX_STATES) {
                    add("$fileName.slot$index")
                    add("$fileName.slot$index.metadata")
                }
            }
        exactNames.forEach { name ->
            File(dir, name).takeIf { it.isFile }?.delete()
        }
        deleteNumberedGameFiles(dir, fileName)
    }

    private fun deleteGamePreviewFiles(
        dir: File,
        fileName: String,
    ) {
        if (!dir.exists() || !dir.isDirectory) return
        File(dir, "$fileName.quick.jpg").takeIf { it.isFile }?.delete()
        for (index in 1..StatesManager.MAX_STATES) {
            File(dir, "$fileName.slot$index.jpg").takeIf { it.isFile }?.delete()
        }
        deleteNumberedGameFiles(dir, fileName)
    }

    private fun deleteNumberedGameFiles(
        dir: File,
        fileName: String,
    ) {
        val stateFile = Regex("""${Regex.escape(fileName)}\.game\d+\.(?:state|quick|slot\d+)(?:\.metadata|\.jpg)?""")
        dir.listFiles()?.filter { it.isFile && stateFile.matches(it.name) }?.forEach { it.delete() }
    }

    private fun ensureNotificationsPermissionAvailable(): Boolean {
        if (useLeanback || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return true
        }

        val permissionResult =
            ContextCompat.checkSelfPermission(
                activity.activity(),
                Manifest.permission.POST_NOTIFICATIONS,
            )

        if (permissionResult == PackageManager.PERMISSION_GRANTED) {
            return true
        }

        activity.activity().displayToast(R.string.game_interactor_notification_permission_required)
        return false
    }

    private fun ensureNotBusy(): Boolean {
        if (activity.isBusy()) {
            activity.activity().displayToast(R.string.game_interactory_busy)
            return false
        }
        return true
    }
}
