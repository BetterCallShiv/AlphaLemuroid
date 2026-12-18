package com.swordfish.lemuroid.app.shared.game

import android.app.Activity
import android.os.SystemClock
import androidx.appcompat.app.AlertDialog
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.showImmersiveIfNeeded
import com.swordfish.lemuroid.app.shared.main.GameLaunchTaskHandler
import com.swordfish.lemuroid.common.displayToast
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.storage.local.ExternalStorageHelper
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.concurrent.atomic.AtomicBoolean

class GameLauncher(
    private val coresSelection: CoresSelection,
    private val gameLaunchTaskHandler: GameLaunchTaskHandler,
    private val directoriesManager: DirectoriesManager,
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
                            showDataFolderErrorDialog(activity, dataRootStatus, configuredPath)
                        }
                        onLaunchRejected?.invoke()
                    }
                    return@launch
                }

                // Allow a recently closed :game process a brief window to finish flushing and exit
                // instead of rejecting rapid exits/relaunches immediately.
                if (!GameProcessLock.waitForProcessExit(appContext)) {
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
                gameLaunchTaskHandler.handleGameStart(appContext, game)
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
                        BaseGameActivity.launchGame(activity, coreConfig, game, loadSave, leanback)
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

    private fun showDataFolderErrorDialog(
        activity: Activity,
        status: DirectoriesManager.DataRootStatus,
        configuredPath: String,
    ) {
        val message =
            if (status == DirectoriesManager.DataRootStatus.CUSTOM_MISSING_ALL_FILES_ACCESS) {
                activity.getString(R.string.game_data_folder_missing_permission, configuredPath)
            } else {
                activity.getString(R.string.game_data_folder_unavailable, configuredPath)
            }

        val builder =
            AlertDialog.Builder(activity)
                .setTitle(R.string.settings_title_data_folder)
                .setMessage(message)

        if (status == DirectoriesManager.DataRootStatus.CUSTOM_MISSING_ALL_FILES_ACCESS) {
            builder.setPositiveButton(R.string.data_folder_grant_permission) { _, _ ->
                runCatching {
                    activity.startActivity(ExternalStorageHelper.createManageAllFilesIntent(activity))
                }.onFailure {
                    runCatching {
                        activity.startActivity(ExternalStorageHelper.createManageAllFilesFallbackIntent(activity))
                    }
                }
            }
            builder.setNegativeButton(R.string.cancel, null)
        } else {
            builder.setPositiveButton(R.string.ok, null)
        }

        builder.create().showImmersiveIfNeeded(activity)
    }
}
