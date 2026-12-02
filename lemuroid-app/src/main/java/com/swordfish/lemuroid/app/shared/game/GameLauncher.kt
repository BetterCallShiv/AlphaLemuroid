package com.swordfish.lemuroid.app.shared.game

import android.app.Activity
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.main.GameLaunchTaskHandler
import com.swordfish.lemuroid.common.displayToast
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.db.entity.Game
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

class GameLauncher(
    private val coresSelection: CoresSelection,
    private val gameLaunchTaskHandler: GameLaunchTaskHandler,
) {
    private val launchInProgress = AtomicBoolean(false)

    @OptIn(DelicateCoroutinesApi::class)
    fun launchGameAsync(
        activity: Activity,
        game: Game,
        loadSave: Boolean,
        leanback: Boolean,
        onLaunchRejected: (() -> Unit)? = null,
    ): Boolean {
        if (!launchInProgress.compareAndSet(false, true)) {
            return false
        }

        val appContext = activity.applicationContext
        GlobalScope.launch(Dispatchers.IO) {
            try {
                // Allow a recently closed :game process a brief window to finish flushing and exit
                // instead of rejecting rapid exits/relaunches immediately.
                if (!GameProcessLock.waitForProcessExit(appContext)) {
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
                    if (!activity.isFinishing && !activity.isDestroyed) {
                        BaseGameActivity.launchGame(activity, coreConfig, game, loadSave, leanback)
                    }
                }
            } finally {
                launchInProgress.set(false)
            }
        }

        return true
    }
}
