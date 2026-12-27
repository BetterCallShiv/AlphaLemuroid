package com.swordfish.lemuroid.app.shared.game

import android.app.Activity
import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.os.SystemClock
import android.provider.DocumentsContract
import android.system.Os
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.showMaterialDialog
import com.swordfish.lemuroid.app.shared.core.CoreDownloadMessages
import com.swordfish.lemuroid.app.shared.library.LibraryIndexScheduler
import com.swordfish.lemuroid.app.shared.main.GameLaunchTaskHandler
import com.swordfish.lemuroid.app.shared.settings.SettingsScope
import com.swordfish.lemuroid.app.tv.shared.TVDialogHelper
import com.swordfish.lemuroid.app.tv.shared.TVHelper
import com.swordfish.lemuroid.common.displayToast
import com.swordfish.lemuroid.lib.bios.VitaFirmware
import com.swordfish.lemuroid.lib.core.CoreDownloadError
import com.swordfish.lemuroid.lib.core.CoreUpdateStorage
import com.swordfish.lemuroid.lib.core.CoreUpdater
import com.swordfish.lemuroid.lib.core.CoreVariablesManager
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.game.JavaGameChoice
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.VitaInstallation
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.storage.local.DocumentFileParser
import com.swordfish.lemuroid.lib.storage.local.ExternalStorageHelper
import com.swordfish.lemuroid.lib.storage.local.GameCacheUtils
import com.swordfish.lemuroid.lib.storage.local.StorageAccessFrameworkProvider
import com.swordfish.lemuroid.lib.storage.scanner.JavaScanner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

class GameLauncher(
    private val coresSelection: CoresSelection,
    private val gameLaunchTaskHandler: GameLaunchTaskHandler,
    private val directoriesManager: DirectoriesManager,
    private val coreUpdater: CoreUpdater,
) {
    private val launchInProgress = AtomicBoolean(false)

    @OptIn(DelicateCoroutinesApi::class)
    fun launchGameAsync(
        activity: Activity,
        game: Game,
        loadSave: Boolean,
        leanback: Boolean,
        onLaunchRejected: (() -> Unit)? = null,
        minLaunchBeatMs: Long = 0L,
        forceVitaRunMode: String? = null,
        chooseJavaGame: Boolean = false,
        showLaunchCover: Boolean = false,
        launchCoverAspectRatioProvider: () -> Float = { GameLaunchCoverSpec.DEFAULT_ASPECT_RATIO },
    ): Boolean {
        if (!launchInProgress.compareAndSet(false, true)) {
            return false
        }

        val appContext = activity.applicationContext
        val startUptimeMs = SystemClock.uptimeMillis()
        GlobalScope.launch(Dispatchers.IO) {
            var launched = false
            var rejectedInvoked = false
            try {
                val dataRootStatus = directoriesManager.getCustomDataRootStatus()
                if (dataRootStatus != DirectoriesManager.DataRootStatus.DEFAULT &&
                    dataRootStatus != DirectoriesManager.DataRootStatus.CUSTOM_ACCESSIBLE
                ) {
                    val configuredPath = directoriesManager.getConfiguredCustomDataFolderPath().orEmpty()
                    Timber.w("Game launch blocked: data root status=%s path=%s", dataRootStatus, configuredPath)
                    rejectedInvoked = true
                    withContext(Dispatchers.Main) {
                        if (!activity.isFinishing && !activity.isDestroyed) {
                            showDataFolderErrorDialog(
                                activity = activity,
                                status = dataRootStatus,
                                configuredPath = configuredPath,
                                useTvDialog = leanback || TVHelper.isTV(appContext),
                            )
                        }
                        onLaunchRejected?.invoke()
                    }
                    return@launch
                }

                // Allow a recently closed :game process a brief window to finish flushing and exit
                // instead of rejecting rapid exits/relaunches immediately.
                val exitWaitMs = if (closesSlowly(game)) CORE_CLOSE_EXIT_WAIT_MS else DEFAULT_EXIT_WAIT_MS
                if (!GameProcessLock.waitForProcessExit(appContext, exitWaitMs)) {
                    Timber.w("Game launch blocked: previous :game process still active")
                    rejectedInvoked = true
                    withContext(Dispatchers.Main) {
                        if (!activity.isFinishing && !activity.isDestroyed) {
                            activity.displayToast(R.string.game_process_another_game_running)
                        }
                        onLaunchRejected?.invoke()
                    }
                    return@launch
                }

                val system = GameSystem.findById(game.systemId)
                val coreConfig = coresSelection.getCoreConfigForSystem(system)
                val useTvDialog = leanback || TVHelper.isTV(appContext)
                val shouldCheckMissingCore = CoresSelection.isCoreConfigSupportedOnDevice(coreConfig)
                if (shouldCheckMissingCore && !ensureCoreInstalled(activity, coreConfig, useTvDialog)) {
                    rejectedInvoked = true
                    withContext(Dispatchers.Main) {
                        onLaunchRejected?.invoke()
                    }
                    return@launch
                }
                val launchedGame =
                    if (VitaInstallation.isVita(game)) {
                        prepareVitaLaunch(activity, game, coreConfig, forceVitaRunMode)
                    } else if (system.id == SystemID.J2ME) {
                        prepareJavaLaunch(activity, game, chooseJavaGame)
                    } else {
                        game
                    }
                if (launchedGame == null) {
                    rejectedInvoked = true
                    withContext(Dispatchers.Main) {
                        onLaunchRejected?.invoke()
                    }
                    return@launch
                }
                gameLaunchTaskHandler.handleGameStart(appContext, launchedGame)
                withContext(Dispatchers.Main) {
                    val remainingBeatMs = minLaunchBeatMs - (SystemClock.uptimeMillis() - startUptimeMs)
                    if (remainingBeatMs > 0L) {
                        delay(remainingBeatMs)
                    }
                    if (!activity.isFinishing && !activity.isDestroyed) {
                        Timber.i(
                            "Launching gameId=%d (%s) system=%s core=%s loadSave=%b",
                            game.id,
                            game.fileName,
                            system.id.dbname,
                            coreConfig.coreID.coreName,
                            loadSave,
                        )
                        launched = true
                        BaseGameActivity.launchGame(
                            activity = activity,
                            systemCoreConfig = coreConfig,
                            game = launchedGame,
                            loadSave = loadSave,
                            useLeanback = leanback,
                            showLaunchCover = showLaunchCover && !leanback,
                            launchCoverAspectRatio = launchCoverAspectRatioProvider(),
                        )
                    } else {
                        rejectedInvoked = true
                        onLaunchRejected?.invoke()
                    }
                }
            } finally {
                launchInProgress.set(false)
                if (!launched && !rejectedInvoked) {
                    GlobalScope.launch(Dispatchers.Main) {
                        onLaunchRejected?.invoke()
                    }
                }
            }
        }

        return true
    }

    private suspend fun ensureCoreInstalled(
        activity: Activity,
        coreConfig: SystemCoreConfig,
        useTvDialog: Boolean,
    ): Boolean {
        val appContext = activity.applicationContext
        val coreID = coreConfig.coreID
        if (CoreUpdater.findBundledLibrary(appContext, coreID) != null ||
            CoreUpdater.findDownloadedLibrary(directoriesManager, coreID) != null
        ) {
            return true
        }

        val cachedManifest = CoreUpdateStorage.loadCachedManifest(appContext, directoriesManager)?.first
        val abi = CoreUpdater.resolveProcessAbi()
        val sizeBytes = cachedManifest?.cores?.get(coreID.coreName)?.abis?.get(abi)?.downloadSize ?: 0L
        val confirmed = askDownloadCore(activity, coreID.coreDisplayName, sizeBytes, useTvDialog)
        if (!confirmed) return false

        while (true) {
            val outcome = downloadCoreWithProgressDialog(activity, coreConfig, useTvDialog)
            if (outcome == null) {
                return false
            }
            if (outcome.isSuccess) {
                return CoreUpdater.findBundledLibrary(appContext, coreID) != null ||
                    CoreUpdater.findDownloadedLibrary(directoriesManager, coreID) != null
            }
            val error = outcome.exceptionOrNull()?.let { CoreDownloadMessages.errorFromThrowable(it) }
                ?: CoreDownloadError.SERVER
            val retry = askRetryCoreDownload(activity, coreID.coreDisplayName, error, useTvDialog)
            if (!retry) return false
        }
    }

    private suspend fun askDownloadCore(
        activity: Activity,
        coreName: String,
        sizeBytes: Long,
        useTvDialog: Boolean,
    ): Boolean =
        showLaunchDialog(activity) { resume ->
            val message =
                if (sizeBytes > 0L) {
                    activity.getString(
                        R.string.core_download_prompt_message_size,
                        coreName,
                        Formatter.formatShortFileSize(activity, sizeBytes),
                    )
                } else {
                    activity.getString(R.string.core_download_prompt_message, coreName)
                }

            if (useTvDialog) {
                val dialog =
                    TVDialogHelper.showConfirmDialog(
                        activity = activity,
                        title = activity.getString(R.string.core_download_prompt_title, coreName),
                        message = message,
                        positiveLabel = activity.getString(R.string.missing_cores_dialog_action_download),
                        negativeLabel = activity.getString(R.string.cancel),
                        defaultFocusPositive = true,
                        onConfirm = { resume(true) },
                        onCancel = { resume(false) },
                    )
                if (dialog == null) {
                    resume(false)
                }
                return@showLaunchDialog
            }

            var accepted = false
            activity.showMaterialDialog(
                onDismiss = { resume(accepted) },
                title = { Text(text = stringResource(R.string.core_download_prompt_title, coreName)) },
                text = {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                dismissButton = { dismiss ->
                    TextButton(onClick = dismiss) {
                        Text(text = stringResource(R.string.cancel))
                    }
                },
                confirmButton = { dismiss ->
                    val downloadFocus = remember { FocusRequester() }
                    LaunchedEffect(Unit) { runCatching { downloadFocus.requestFocus() } }
                    Button(
                        modifier = Modifier.focusRequester(downloadFocus),
                        onClick = {
                            accepted = true
                            dismiss()
                        },
                    ) {
                        Text(text = stringResource(R.string.missing_cores_dialog_action_download))
                    }
                },
            )
        } ?: false

    private suspend fun downloadCoreWithProgressDialog(
        activity: Activity,
        coreConfig: SystemCoreConfig,
        useTvDialog: Boolean,
    ): Result<Unit>? {
        val appContext = activity.applicationContext
        val coreID = coreConfig.coreID
        val percentState = MutableStateFlow(-1)
        var cancelledByUser = false
        var downloadFinished = false
        var dismissedBeforeStart = false
        var downloadJob: Job? = null
        var tvHandle: TVDialogHelper.ProgressDialogHandle? = null

        val dialog: android.app.Dialog =
            withContext(Dispatchers.Main) {
                if (activity.isFinishing || activity.isDestroyed) {
                    return@withContext null
                }
                launchDialogOpenState.value = true
                if (useTvDialog) {
                    val handle =
                        TVDialogHelper.showProgressDialog(
                            activity = activity,
                            title = activity.getString(R.string.core_download_progress_title, coreID.coreDisplayName),
                            initialMessage = coreID.coreDisplayName,
                            cancelLabel = activity.getString(R.string.cancel),
                            cancelable = false,
                            dismissOnCancelClick = true,
                            onCancelRequested = {
                                if (!downloadFinished) {
                                    cancelledByUser = true
                                    if (downloadJob != null) {
                                        downloadJob?.cancel()
                                    } else {
                                        dismissedBeforeStart = true
                                    }
                                }
                            },
                        ) ?: return@withContext null
                    tvHandle = handle
                    handle.dialog
                } else {
                    activity.showMaterialDialog(
                        cancelable = false,
                        onDismiss = {
                            if (!downloadFinished) {
                                cancelledByUser = true
                                if (downloadJob != null) {
                                    downloadJob?.cancel()
                                } else {
                                    dismissedBeforeStart = true
                                }
                            }
                        },
                        title = { Text(text = stringResource(R.string.core_download_progress_title, coreID.coreDisplayName)) },
                        text = {
                            val percent by percentState.collectAsState()
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (percent in 0..100) {
                                    LinearProgressIndicator(
                                        progress = { percent / 100f },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    Text(
                                        text = stringResource(R.string.core_download_progress_percent, percent),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                            }
                        },
                        dismissButton = { dismiss ->
                            val cancelFocus = remember { FocusRequester() }
                            LaunchedEffect(Unit) { runCatching { cancelFocus.requestFocus() } }
                            TextButton(
                                modifier = Modifier.focusRequester(cancelFocus),
                                onClick = {
                                    cancelledByUser = true
                                    downloadJob?.cancel()
                                    dismiss()
                                },
                            ) {
                                Text(text = stringResource(R.string.cancel))
                            }
                        },
                    )
                }
            } ?: return null

        return try {
            if (dismissedBeforeStart || cancelledByUser) {
                return null
            }
            var downloadFailure: Throwable? = null
            coroutineScope {
                val job =
                    launch(Dispatchers.IO) {
                        try {
                            val result =
                                coreUpdater.downloadCores(appContext, listOf(coreID)) { download ->
                                    percentState.value = download.percent
                                    tvHandle?.let { handle ->
                                        activity.runOnUiThread {
                                            if (!activity.isFinishing && !activity.isDestroyed && handle.dialog.isShowing) {
                                                val p = download.percent
                                                if (p in 0..100) {
                                                    handle.updateProgress(
                                                        indeterminate = false,
                                                        progress = p,
                                                        max = 100,
                                                        detail = activity.getString(R.string.core_download_progress_percent, p),
                                                    )
                                                } else {
                                                    handle.updateProgress(indeterminate = true, detail = null)
                                                }
                                            }
                                        }
                                    }
                                }
                            val failure = result.failures.firstOrNull()
                            if (failure != null) {
                                downloadFailure =
                                    com.swordfish.lemuroid.lib.core.CoreDownloadException(
                                        failure.error,
                                        failure.message,
                                    )
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Throwable) {
                            downloadFailure = e
                        }
                    }
                downloadJob = job
                if (dismissedBeforeStart || cancelledByUser) {
                    job.cancel()
                }
                job.join()
                downloadFinished = true
                when {
                    cancelledByUser || job.isCancelled -> null
                    downloadFailure != null -> Result.failure(downloadFailure!!)
                    else -> Result.success(Unit)
                }
            }
        } catch (e: CancellationException) {
            null
        } finally {
            downloadFinished = true
            withContext(Dispatchers.Main) {
                launchDialogOpenState.value = false
                if (!activity.isFinishing && !activity.isDestroyed && dialog.isShowing) {
                    dialog.dismiss()
                }
            }
        }
    }

    private suspend fun askRetryCoreDownload(
        activity: Activity,
        coreName: String,
        error: CoreDownloadError,
        useTvDialog: Boolean,
    ): Boolean =
        showLaunchDialog(activity) { resume ->
            val message = "$coreName\n${CoreDownloadMessages.messageForError(activity, error)}"
            if (useTvDialog) {
                val dialog =
                    TVDialogHelper.showConfirmDialog(
                        activity = activity,
                        title = activity.getString(R.string.core_download_failed_title),
                        message = message,
                        positiveLabel = activity.getString(R.string.retry),
                        negativeLabel = activity.getString(R.string.cancel),
                        defaultFocusPositive = true,
                        onConfirm = { resume(true) },
                        onCancel = { resume(false) },
                    )
                if (dialog == null) {
                    resume(false)
                }
                return@showLaunchDialog
            }

            var retry = false
            activity.showMaterialDialog(
                onDismiss = { resume(retry) },
                title = { Text(text = stringResource(R.string.core_download_failed_title)) },
                text = {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                dismissButton = { dismiss ->
                    TextButton(onClick = dismiss) {
                        Text(text = stringResource(R.string.cancel))
                    }
                },
                confirmButton = { dismiss ->
                    val retryFocus = remember { FocusRequester() }
                    LaunchedEffect(Unit) { runCatching { retryFocus.requestFocus() } }
                    Button(
                        modifier = Modifier.focusRequester(retryFocus),
                        onClick = {
                            retry = true
                            dismiss()
                        },
                    ) {
                        Text(text = stringResource(R.string.retry))
                    }
                },
            )
        } ?: false

    private fun closesSlowly(game: Game): Boolean =
        VitaInstallation.isVita(game) || game.systemId == SystemID.PS2.dbname

    private suspend fun prepareJavaLaunch(
        activity: Activity,
        game: Game,
        chooseGame: Boolean,
    ): Game? {
        if (game.javaGameNumber > 0) return game
        val appContext = activity.applicationContext
        val games = DocumentFileParser.readJavaMidlets(appContext, Uri.parse(game.fileUri), game.fileName)
        if (games.size < 2) return game

        val choice = JavaGameChoice(appContext, game)
        val lastNumber = choice.lastNumber
        val isRemembered = choice.isRemembered && games.any { it.number == lastNumber }
        val number =
            if (isRemembered && !chooseGame) {
                lastNumber
            } else {
                val (answer, remember) = askJavaGame(activity, games, lastNumber, isRemembered) ?: return null
                choice.store(answer, remember)
                answer
            }
        Timber.i("Starting game %d of %d in %s (remembered=%b)", number, games.size, game.fileName, choice.isRemembered)
        return game.copy().also { it.javaGameNumber = number }
    }

    private suspend fun askJavaGame(
        activity: Activity,
        games: List<JavaScanner.Midlet>,
        lastNumber: Int,
        isRemembered: Boolean,
    ): Pair<Int, Boolean>? =
        showLaunchDialog(activity) { resume ->
            var answer: Pair<Int, Boolean>? = null
            var rememberChoice by mutableStateOf(isRemembered)
            var dismissDialog = {}
            val dialog =
                activity.showMaterialDialog(
                    onDismiss = { resume(answer) },
                    title = { Text(text = stringResource(R.string.java_choose_game_title)) },
                    text = {
                        JavaGameList(
                            games = games,
                            lastNumber = lastNumber,
                            rememberChoice = rememberChoice,
                            onRememberChoiceChange = { rememberChoice = it },
                            onGameClick = { number ->
                                answer = number to rememberChoice
                                dismissDialog()
                            },
                        )
                    },
                    dismissButton = { dismiss ->
                        TextButton(onClick = dismiss) {
                            Text(text = stringResource(R.string.cancel))
                        }
                    },
                )
            dismissDialog = { dialog.dismiss() }
        }

    private suspend fun prepareVitaLaunch(
        activity: Activity,
        libraryGame: Game,
        coreConfig: SystemCoreConfig,
        forceVitaRunMode: String? = null,
    ): Game? {
        val appContext = activity.applicationContext
        val game = grantedFileGame(appContext, libraryGame) ?: libraryGame
        val systemDir = directoriesManager.getSystemDirectory()
        if (!CoresSelection.isCoreConfigSupportedOnDevice(coreConfig) ||
            VitaFirmware.ALL.any { !VitaFirmware.isAvailable(systemDir, it) }
        ) {
            return game
        }
        val content = VitaInstallation.readContent(appContext, game)
        if (VitaInstallation.isDeletingTitleData(content?.titleId)) {
            Timber.w("Blocked launching Vita game=%d while title data is being deleted (titleId=%s)", game.id, content?.titleId)
            withContext(Dispatchers.Main) {
                if (!activity.isFinishing && !activity.isDestroyed) {
                    activity.displayToast(R.string.game_interactory_busy)
                }
            }
            return null
        }
        val cachedCopy =
            GameCacheUtils.getCacheFileForGame(StorageAccessFrameworkProvider.SAF_CACHE_SUBFOLDER, appContext, game)
        var pendingCopyBytes = 0L
        if (VitaInstallation.realFile(game) == null) {
            if (!Uri.parse(game.fileUri).scheme.equals(ContentResolver.SCHEME_CONTENT, ignoreCase = true)) {
                return game
            }
            if (!cachedCopy.isFile) {
                if (!askVitaCopy(activity, game)) {
                    return null
                }
                if (isSameVolume(activity.cacheDir, systemDir)) {
                    pendingCopyBytes = safCopyBytes(activity, game) ?: 0L
                }
            }
        }

        val prefs = SharedPreferencesHelper.getSharedPreferences(appContext)
        val systemId = game.systemId
        if (forceVitaRunMode != null) {
            if (forceVitaRunMode == VitaInstallation.RUN_MODE_INSTALL) {
                val required = content?.let { VitaInstallation.requiredInstallBytes(systemDir, it) }
                val available = VitaInstallation.availableBytes(systemDir)?.let { (it - pendingCopyBytes).coerceAtLeast(0L) }
                if (required != null && available != null && required > available) {
                    withContext(Dispatchers.Main) {
                        if (!activity.isFinishing && !activity.isDestroyed) {
                            android.widget.Toast.makeText(
                                activity,
                                activity.getString(
                                    R.string.vita_run_mode_no_space,
                                    Formatter.formatShortFileSize(activity, required),
                                    Formatter.formatShortFileSize(activity, available),
                                ),
                                android.widget.Toast.LENGTH_LONG,
                            ).show()
                        }
                    }
                    return null
                }
            }
            CoreVariablesManager.putTypedCoreVariables(
                prefs,
                systemId,
                game.id,
                SettingsScope.GAME,
                mapOf(VitaInstallation.RUN_MODE_KEY to forceVitaRunMode),
            )
            return game
        }
        val gameKey =
            CoreVariablesManager.computeSharedPreferenceKey(
                VitaInstallation.RUN_MODE_KEY,
                systemId,
                game.id,
                SettingsScope.GAME,
            )
        if (prefs.contains(gameKey)) {
            return game
        }

        val answer =
            if (VitaInstallation.isInstalled(systemDir, content?.titleId)) {
                VitaInstallation.RUN_MODE_INSTALL
            } else {
                val preselected =
                    CoreVariablesManager.getCustomCoreVariablesSync(prefs, systemId)[VitaInstallation.RUN_MODE_KEY]
                        ?: coreConfig.defaultSettings.firstOrNull { it.key == VitaInstallation.RUN_MODE_KEY }?.value
                        ?: VitaInstallation.RUN_MODE_RUN
                askVitaRunMode(activity, game, content, systemDir, preselected, pendingCopyBytes) ?: return null
            }
        CoreVariablesManager.putTypedCoreVariables(
            prefs,
            systemId,
            game.id,
            SettingsScope.GAME,
            mapOf(VitaInstallation.RUN_MODE_KEY to answer),
        )
        return game
    }

    private fun grantedFileGame(
        context: Context,
        game: Game,
    ): Game? {
        val uri = Uri.parse(game.fileUri)
        if (!uri.scheme.equals(ContentResolver.SCHEME_CONTENT, ignoreCase = true) ||
            !ExternalStorageHelper.hasAllFilesAccess(context)
        ) {
            return null
        }
        if (ExternalStorageHelper.consumePermissionTransitionRequiringRescan(context)) {
            LibraryIndexScheduler.scheduleLibrarySync(context)
        }
        val documentId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() ?: return null
        val file =
            ExternalStorageHelper.resolveTreeUriRawDirectory(
                context,
                DocumentsContract.buildTreeDocumentUri(uri.authority, documentId).toString(),
            )?.takeIf { it.isFile } ?: return null
        return game.copy(fileUri = Uri.fromFile(file).toString())
    }

    private suspend fun askVitaRunMode(
        activity: Activity,
        game: Game,
        content: VitaInstallation.Content?,
        systemDir: File,
        preselected: String,
        pendingCopyBytes: Long,
    ): String? {
        val required = content?.let { VitaInstallation.requiredInstallBytes(systemDir, it) }
        val available = VitaInstallation.availableBytes(systemDir)?.let { (it - pendingCopyBytes).coerceAtLeast(0L) }
        val canInstall = required == null || available == null || required <= available
        val spaceLine =
            when {
                required == null || available == null -> null
                canInstall ->
                    activity.getString(
                        R.string.vita_run_mode_space,
                        Formatter.formatShortFileSize(activity, required),
                        Formatter.formatShortFileSize(activity, available),
                    )
                else ->
                    activity.getString(
                        R.string.vita_run_mode_no_space,
                        Formatter.formatShortFileSize(activity, required),
                        Formatter.formatShortFileSize(activity, available),
                    )
            }
        val preferInstall = canInstall && preselected == VitaInstallation.RUN_MODE_INSTALL

        return showLaunchDialog(activity) { resume ->
            var answer: String? = null
            activity.showMaterialDialog(
                onDismiss = { resume(answer) },
                title = { Text(text = game.displayName()) },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.vita_run_mode_question),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.vita_run_mode_install_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (spaceLine != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color =
                                    if (canInstall) {
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    } else {
                                        MaterialTheme.colorScheme.errorContainer
                                    },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = spaceLine,
                                    style = MaterialTheme.typography.labelMedium,
                                    color =
                                        if (canInstall) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        },
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                },
                dismissButton = { dismiss ->
                    val runFocus = remember { FocusRequester() }
                    LaunchedEffect(Unit) {
                        if (!preferInstall) runCatching { runFocus.requestFocus() }
                    }
                    if (!preferInstall) {
                        Button(
                            modifier = Modifier.focusRequester(runFocus),
                            onClick = {
                                answer = VitaInstallation.RUN_MODE_RUN
                                dismiss()
                            },
                        ) {
                            Text(text = stringResource(com.swordfish.lemuroid.lib.R.string.value_vita3k_pkg_mode_run))
                        }
                    } else {
                        TextButton(
                            onClick = {
                                answer = VitaInstallation.RUN_MODE_RUN
                                dismiss()
                            },
                        ) {
                            Text(text = stringResource(com.swordfish.lemuroid.lib.R.string.value_vita3k_pkg_mode_run))
                        }
                    }
                },
                confirmButton = { dismiss ->
                    val installFocus = remember { FocusRequester() }
                    LaunchedEffect(Unit) {
                        if (preferInstall) runCatching { installFocus.requestFocus() }
                    }
                    if (preferInstall) {
                        Button(
                            enabled = canInstall,
                            modifier = Modifier.focusRequester(installFocus),
                            onClick = {
                                answer = VitaInstallation.RUN_MODE_INSTALL
                                dismiss()
                            },
                        ) {
                            Text(text = stringResource(com.swordfish.lemuroid.lib.R.string.value_vita3k_pkg_mode_install))
                        }
                    } else {
                        FilledTonalButton(
                            enabled = canInstall,
                            onClick = {
                                answer = VitaInstallation.RUN_MODE_INSTALL
                                dismiss()
                            },
                        ) {
                            Text(text = stringResource(com.swordfish.lemuroid.lib.R.string.value_vita3k_pkg_mode_install))
                        }
                    }
                },
            )
        }
    }

    private suspend fun askVitaCopy(
        activity: Activity,
        game: Game,
    ): Boolean {
        val canCopy = VitaInstallation.formatOf(game.fileName) == VitaInstallation.Format.ARCHIVE
        val copyBytes = if (canCopy) safCopyBytes(activity, game) else null
        val available = runCatching { StatFs(activity.cacheDir.path).availableBytes }.getOrNull()
        val hasSpace = copyBytes == null || available == null || copyBytes <= available
        val copySpaceLine =
            if (canCopy && copyBytes != null && available != null) {
                activity.getString(
                    R.string.vita_access_copy,
                    Formatter.formatShortFileSize(activity, copyBytes),
                    Formatter.formatShortFileSize(activity, available),
                )
            } else {
                null
            }

        return showLaunchDialog(activity) { resume ->
            var copy = false
            activity.showMaterialDialog(
                onDismiss = { resume(copy) },
                title = { Text(text = game.displayName()) },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.vita_access_message),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (copySpaceLine != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color =
                                    if (hasSpace) {
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    } else {
                                        MaterialTheme.colorScheme.errorContainer
                                    },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = copySpaceLine,
                                    style = MaterialTheme.typography.labelMedium,
                                    color =
                                        if (hasSpace) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        },
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                },
                dismissButton = { dismiss ->
                    TextButton(onClick = dismiss) {
                        Text(text = stringResource(R.string.cancel))
                    }
                    if (canCopy) {
                        FilledTonalButton(
                            enabled = hasSpace,
                            onClick = {
                                copy = true
                                dismiss()
                            },
                        ) {
                            Text(text = stringResource(R.string.vita_access_copy_anyway))
                        }
                    }
                },
                confirmButton = { dismiss ->
                    val grantFocus = remember { FocusRequester() }
                    LaunchedEffect(Unit) { runCatching { grantFocus.requestFocus() } }
                    Button(
                        modifier = Modifier.focusRequester(grantFocus),
                        onClick = {
                            runCatching {
                                activity.startActivity(ExternalStorageHelper.createManageAllFilesIntent(activity))
                            }.onFailure {
                                runCatching {
                                    activity.startActivity(ExternalStorageHelper.createManageAllFilesFallbackIntent(activity))
                                }
                            }
                            dismiss()
                        },
                    ) {
                        Text(text = stringResource(R.string.data_folder_grant_permission))
                    }
                },
            )
        } ?: false
    }

    private fun safCopyBytes(
        activity: Activity,
        game: Game,
    ): Long? =
        runCatching {
            activity.contentResolver.openFileDescriptor(Uri.parse(game.fileUri), "r")
                ?.use { it.statSize }
        }.getOrNull()?.takeIf { it >= 0L }

    private fun isSameVolume(
        first: File,
        second: File,
    ): Boolean =
        runCatching {
            val existing = generateSequence(second) { it.parentFile }.first { it.exists() }
            Os.stat(first.path).st_dev == Os.stat(existing.path).st_dev
        }.getOrDefault(false)

    private suspend fun <T> showLaunchDialog(
        activity: Activity,
        show: (resume: (T) -> Unit) -> Unit,
    ): T? =
        withContext(Dispatchers.Main) {
            if (activity.isFinishing || activity.isDestroyed) {
                return@withContext null
            }
            launchDialogOpenState.value = true
            try {
                suspendCancellableCoroutine { continuation ->
                    show { value ->
                        launchDialogOpenState.value = false
                        if (continuation.isActive) {
                            continuation.resume(value)
                        }
                    }
                }
            } finally {
                launchDialogOpenState.value = false
            }
        }

    private fun showDataFolderErrorDialog(
        activity: Activity,
        status: DirectoriesManager.DataRootStatus,
        configuredPath: String,
        useTvDialog: Boolean,
    ) {
        val message =
            if (status == DirectoriesManager.DataRootStatus.CUSTOM_MISSING_ALL_FILES_ACCESS) {
                activity.getString(R.string.game_data_folder_missing_permission, configuredPath)
            } else {
                activity.getString(R.string.game_data_folder_unavailable, configuredPath)
            }
        val missingPermission = status == DirectoriesManager.DataRootStatus.CUSTOM_MISSING_ALL_FILES_ACCESS

        if (useTvDialog) {
            if (missingPermission) {
                if (TVHelper.hasManageAllFilesAccessScreen(activity)) {
                    TVDialogHelper.showConfirmDialog(
                        activity = activity,
                        title = activity.getString(R.string.settings_title_data_folder),
                        message = message,
                        positiveLabel = activity.getString(R.string.data_folder_grant_permission),
                        negativeLabel = activity.getString(R.string.cancel),
                        defaultFocusPositive = true,
                        onConfirm = {
                            if (!TVDialogHelper.openAllFilesAccessSettings(activity)) {
                                TVDialogHelper.showAllFilesAccessUnavailableDialog(
                                    activity = activity,
                                    internalRomsPath = directoriesManager.getInternalRomsDirectory().absolutePath,
                                )
                            }
                        },
                    )
                } else {
                    TVDialogHelper.showAllFilesAccessUnavailableDialog(
                        activity = activity,
                        internalRomsPath = directoriesManager.getInternalRomsDirectory().absolutePath,
                    )
                }
            } else {
                TVDialogHelper.showMessageDialog(
                    activity = activity,
                    title = activity.getString(R.string.settings_title_data_folder),
                    message = message,
                )
            }
            return
        }

        activity.showMaterialDialog(
            title = { Text(text = stringResource(R.string.settings_title_data_folder)) },
            text = {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            dismissButton =
                if (missingPermission) {
                    { dismiss ->
                        TextButton(onClick = dismiss) {
                            Text(text = stringResource(R.string.cancel))
                        }
                    }
                } else {
                    null
                },
            confirmButton = { dismiss ->
                Button(
                    onClick = {
                        if (missingPermission) {
                            runCatching {
                                activity.startActivity(ExternalStorageHelper.createManageAllFilesIntent(activity))
                            }.onFailure {
                                runCatching {
                                    activity.startActivity(ExternalStorageHelper.createManageAllFilesFallbackIntent(activity))
                                }
                            }
                        }
                        dismiss()
                    },
                ) {
                    Text(
                        text =
                            stringResource(
                                if (missingPermission) R.string.data_folder_grant_permission else R.string.ok,
                            ),
                    )
                }
            },
        )
    }

    companion object {
        private val launchDialogOpenState = MutableStateFlow(false)
        val launchDialogOpen: StateFlow<Boolean> = launchDialogOpenState

        private const val DEFAULT_EXIT_WAIT_MS = 2500L
        private const val CORE_CLOSE_EXIT_WAIT_MS = BaseGameActivity.CORE_CLOSE_TIMEOUT_MS + DEFAULT_EXIT_WAIT_MS
    }
}
