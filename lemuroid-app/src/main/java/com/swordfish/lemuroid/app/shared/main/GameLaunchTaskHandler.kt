package com.swordfish.lemuroid.app.shared.main

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.covers.GameIcons
import com.swordfish.lemuroid.app.shared.game.BaseGameActivity
import com.swordfish.lemuroid.app.shared.gamecrash.GameCrashActivity
import com.swordfish.lemuroid.app.shared.savesync.SaveSyncWork
import com.swordfish.lemuroid.app.shared.playactivity.PlayActivityThumbnailManager
import com.swordfish.lemuroid.app.shared.storage.cache.CacheCleanerWork
import com.swordfish.lemuroid.ext.feature.review.ReviewManager
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.library.db.entity.PlaySession
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import kotlinx.coroutines.delay
import timber.log.Timber
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap

class GameLaunchTaskHandler(
    private val reviewManager: ReviewManager,
    private val retrogradeDb: RetrogradeDatabase,
) {
    // Wrapper avoids ConcurrentHashMap throwing NullPointerException for unplayed games (lastPlayedAt == null).
    private data class PreviousLastPlayed(val value: Long?)

    private val pendingPreviousLastPlayedAt = ConcurrentHashMap<Int, PreviousLastPlayed>()
    private val pendingSessionStartWallMs = ConcurrentHashMap<Int, Long>()

    suspend fun handleGameStart(
        context: Context,
        game: Game? = null,
    ) {
        cancelBackgroundWork(context)
        if (game != null) {
            val now = System.currentTimeMillis()
            pendingPreviousLastPlayedAt[game.id] = PreviousLastPlayed(game.lastPlayedAt)
            pendingSessionStartWallMs[game.id] = now
            runCatching {
                retrogradeDb.gameDao().updateLastPlayedAt(game.id, now)
            }
        }
    }

    suspend fun handleGameFinish(
        enableRatingFlow: Boolean,
        activity: Activity,
        resultCode: Int,
        data: Intent?,
    ) {
        GameIcons.refreshDynamicIcons()
        rescheduleBackgroundWork(activity.applicationContext)
        when (resultCode) {
            Activity.RESULT_OK -> handleSuccessfulGameFinish(activity, enableRatingFlow, data)
            BaseGameActivity.RESULT_ERROR -> {
                handleErrorSessionStats(activity.applicationContext, data)
                val errorMsg =
                    data?.getStringExtra(BaseGameActivity.PLAY_GAME_RESULT_ERROR)
                        ?: activity.getString(R.string.game_loader_error_generic)
                val missingBios = data?.getBooleanExtra(BaseGameActivity.PLAY_GAME_RESULT_MISSING_BIOS, false) == true
                val vulkanBlockedCore = data?.getStringExtra(BaseGameActivity.PLAY_GAME_RESULT_VULKAN_BLOCKED_CORE)
                val customGpuDriverId = data?.getStringExtra(BaseGameActivity.PLAY_GAME_RESULT_CUSTOM_GPU_DRIVER_ID)
                val customGpuDriverName = data?.getStringExtra(BaseGameActivity.PLAY_GAME_RESULT_CUSTOM_GPU_DRIVER_NAME)
                val systemId = data?.getStringExtra(BaseGameActivity.PLAY_GAME_RESULT_SYSTEM_ID)
                val gameId =
                    data?.let { intentData ->
                        if (intentData.hasExtra(BaseGameActivity.PLAY_GAME_RESULT_GAME_ID)) {
                            intentData.getIntExtra(BaseGameActivity.PLAY_GAME_RESULT_GAME_ID, -1).takeIf { it >= 0 }
                        } else {
                            null
                        }
                    }
                Timber.e("Game session ended with error (missingBios=%b): %s", missingBios, errorMsg)
                handleUnsuccessfulGameFinish(
                    activity,
                    errorMsg,
                    null,
                    missingBios,
                    vulkanBlockedCore,
                    customGpuDriverId,
                    customGpuDriverName,
                    systemId,
                    gameId,
                )
            }
            BaseGameActivity.RESULT_UNEXPECTED_ERROR -> {
                val errorDetail = data?.getStringExtra(BaseGameActivity.PLAY_GAME_RESULT_ERROR)
                Timber.e("Game session ended with unexpected error: %s", errorDetail)
                handleErrorSessionStats(activity.applicationContext, data)
                handleUnsuccessfulGameFinish(
                    activity,
                    activity.getString(R.string.lemuroid_crash_disclamer),
                    errorDetail,
                )
            }
        }
    }

    private fun cancelBackgroundWork(context: Context) {
        SaveSyncWork.cancelAutoWork(context)
        SaveSyncWork.cancelManualWork(context)
        CacheCleanerWork.cancelCleanCacheLRU(context)
    }

    private fun rescheduleBackgroundWork(context: Context) {
        // Let's slightly delay the sync. Maybe the user wants to play another game.
        SaveSyncWork.enqueueAutoWork(context, 5)
        CacheCleanerWork.enqueueCleanCacheLRU(context)
    }

    private fun handleUnsuccessfulGameFinish(
        activity: Activity,
        message: String,
        messageDetail: String?,
        isMissingBios: Boolean = false,
        vulkanBlockedCore: String? = null,
        customGpuDriverId: String? = null,
        customGpuDriverName: String? = null,
        systemId: String? = null,
        gameId: Int? = null,
    ) {
        GameCrashActivity.launch(
            activity = activity,
            message = message,
            messageDetail = messageDetail,
            isMissingBios = isMissingBios,
            vulkanBlockedCore = vulkanBlockedCore,
            customGpuDriverId = customGpuDriverId,
            customGpuDriverName = customGpuDriverName,
            systemId = systemId,
            gameId = gameId,
        )
    }

    private suspend fun handleSuccessfulGameFinish(
        activity: Activity,
        enableRatingFlow: Boolean,
        data: Intent?,
    ) {
        val duration =
            data?.extras?.getLong(BaseGameActivity.PLAY_GAME_RESULT_SESSION_DURATION)
                ?: 0L
        val game = data?.extras?.getSerializable(BaseGameActivity.PLAY_GAME_RESULT_GAME) as Game

        updateGamePlayedStats(activity.applicationContext, game, duration)
        if (enableRatingFlow) {
            displayReviewRequest(activity, duration)
        }
    }

    private suspend fun displayReviewRequest(
        activity: Activity,
        durationMillis: Long,
    ) {
        delay(500)
        reviewManager.launchReviewFlow(activity, durationMillis)
    }

    private suspend fun handleErrorSessionStats(
        appContext: Context,
        data: Intent?,
    ) {
        val game = data?.extras?.getSerializable(BaseGameActivity.PLAY_GAME_RESULT_GAME) as? Game ?: return
        val sessionStarted = data.extras?.getBoolean(BaseGameActivity.PLAY_GAME_RESULT_SESSION_STARTED) == true
        val previousEntry = pendingPreviousLastPlayedAt.remove(game.id)
        val previousLastPlayedAt = if (previousEntry != null) previousEntry.value else game.lastPlayedAt
        if (sessionStarted) {
            val duration = data.extras?.getLong(BaseGameActivity.PLAY_GAME_RESULT_SESSION_DURATION) ?: 0L
            runCatching {
                updateGamePlayedStats(appContext, game, duration)
            }
        } else {
            pendingSessionStartWallMs.remove(game.id)
            runCatching {
                retrogradeDb.gameDao().updateLastPlayedAt(game.id, previousLastPlayedAt)
            }
        }
    }

    private suspend fun updateGamePlayedStats(
        appContext: Context,
        game: Game,
        durationMillis: Long,
    ) {
        pendingPreviousLastPlayedAt.remove(game.id)
        val pendingStartWallMs = pendingSessionStartWallMs.remove(game.id)
        val safeDuration = durationMillis.coerceAtLeast(0L)
        val now = System.currentTimeMillis()
        retrogradeDb.gameDao().recordPlaySession(
            gameId = game.id,
            lastPlayedAt = now,
            addedPlayTimeMs = safeDuration,
        )
        val recordSessions =
            SharedPreferencesHelper.getSharedPreferences(appContext)
                .getBoolean(appContext.getString(R.string.pref_key_record_play_activity), true)
        if (recordSessions && safeDuration >= MIN_SESSION_DURATION_MS) {
            runCatching {
                val expectedKey = PlayActivityThumbnailManager.keyForGame(game)
                val existingKey =
                    if (PlayActivityThumbnailManager.existingFileForKey(appContext, expectedKey) != null) {
                        expectedKey
                    } else {
                        null
                    }
                val sessionStartedAt =
                    pendingStartWallMs?.coerceAtMost(now) ?: (now - safeDuration).coerceAtLeast(0L)
                val playSessionDao = retrogradeDb.playSessionDao()
                val latest = playSessionDao.selectLatestSync()
                val gapMs = if (latest != null) sessionStartedAt - latest.endedAt else Long.MAX_VALUE
                if (
                    latest != null &&
                    latest.gameId == game.id &&
                    latest.endedAt <= now &&
                    gapMs in 0L..SESSION_MERGE_WINDOW_MS &&
                    isSameLocalDay(latest.endedAt, sessionStartedAt) &&
                    isSameLocalDay(latest.endedAt, now)
                ) {
                    playSessionDao.extendSession(
                        sessionId = latest.id,
                        endedAt = now,
                        addedDurationMs = safeDuration,
                        gameTitle = game.displayName(),
                        thumbnailKey = existingKey,
                    )
                } else {
                    playSessionDao.insert(
                        PlaySession(
                            gameId = game.id,
                            gameTitle = game.displayName(),
                            systemId = game.systemId,
                            startedAt = sessionStartedAt,
                            endedAt = now,
                            durationMs = safeDuration,
                            thumbnailKey = existingKey,
                        ),
                    )
                }
            }
            PlayActivityThumbnailManager.refreshForGameAsync(
                context = appContext,
                retrogradeDb = retrogradeDb,
                game = game,
                onlyIfTracked = false,
            )
        }
    }

    private fun isSameLocalDay(
        firstMs: Long,
        secondMs: Long,
    ): Boolean {
        val first = Calendar.getInstance().apply { timeInMillis = firstMs }
        val second = Calendar.getInstance().apply { timeInMillis = secondMs }
        return first.get(Calendar.YEAR) == second.get(Calendar.YEAR) &&
            first.get(Calendar.DAY_OF_YEAR) == second.get(Calendar.DAY_OF_YEAR)
    }

    companion object {
        private const val MIN_SESSION_DURATION_MS = 60_000L
        private const val SESSION_MERGE_WINDOW_MS = 5L * 60L * 1000L
    }
}
