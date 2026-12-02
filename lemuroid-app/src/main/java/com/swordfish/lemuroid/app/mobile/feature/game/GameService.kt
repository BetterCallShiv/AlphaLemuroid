package com.swordfish.lemuroid.app.mobile.feature.game

import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.swordfish.lemuroid.app.mobile.shared.NotificationsManager
import com.swordfish.lemuroid.app.shared.game.GameProcessLock
import dagger.android.DaggerService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.util.Collections
import java.util.concurrent.atomic.AtomicLong
import kotlin.system.exitProcess

class GameService : DaggerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        serviceScope.launch {
            awaitTermination()
            isRunning = false
            withContext(Dispatchers.Main) {
                ServiceCompat.stopForeground(this@GameService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
                GameProcessLock.release()
                exitProcess(0)
            }
        }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (intent != null) {
            displayNotification(intent)
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        flushBeforeTaskRemoval()
        super.onTaskRemoved(rootIntent)
    }

    private fun displayNotification(intent: Intent) {
        val gameIntent =
            intent.getParcelableExtra<Intent>(EXTRA_GAME_ACTIVITY_INTENT)
                ?: return
        val notification = NotificationsManager(applicationContext).gameRunningNotification(gameIntent)
        ServiceCompat.startForeground(
            this,
            NotificationsManager.GAME_RUNNING_NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
    }

    private fun hideNotification() {
        NotificationManagerCompat.from(this).cancel(NotificationsManager.GAME_RUNNING_NOTIFICATION_ID)
    }

    override fun onDestroy() {
        isRunning = false
        serviceScope.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        hideNotification()
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_GAME_ACTIVITY_INTENT = "EXTRA_GAME_ACTIVITY_INTENT"
        private const val TASK_REMOVAL_FLUSH_TIMEOUT_MS = 2500L

        private data class GameProcessTask(
            val task: suspend () -> Unit = {},
            val barrier: CompletableDeferred<Unit>? = null,
            val terminate: Boolean = false,
        )

        private val sessionCounter = AtomicLong(0L)
        private val activeSessions = Collections.synchronizedSet(mutableSetOf<Long>())

        private val tasks = Channel<GameProcessTask>(capacity = Channel.BUFFERED)

        @Volatile
        private var isRunning = false

        @Volatile
        private var onTaskRemovedFlush: (suspend () -> Unit)? = null

        fun registerSession(): Long {
            return sessionCounter.incrementAndGet().also { id ->
                activeSessions.add(id)
                Timber.i("GameService.registerSession id=%d active=%d", id, activeSessions.size)
            }
        }

        fun unregisterSession(sessionId: Long) {
            activeSessions.remove(sessionId)
            Timber.i("GameService.unregisterSession id=%d active=%d", sessionId, activeSessions.size)
        }

        fun startService(
            context: Context,
            gameActivityIntent: Intent,
        ) {
            context.startService(
                Intent(context, GameService::class.java).apply {
                    putExtra(EXTRA_GAME_ACTIVITY_INTENT, gameActivityIntent)
                },
            )
        }

        fun setOnTaskRemovedFlush(handler: (suspend () -> Unit)?) {
            onTaskRemovedFlush = handler
        }

        fun schedule(task: suspend () -> Unit) {
            val result = tasks.trySend(GameProcessTask(task = task))
            Timber.i("GameService.schedule sent=%s", result.isSuccess)
        }

        fun requestTermination(sessionId: Long? = null) {
            if (sessionId != null) {
                activeSessions.remove(sessionId)
            }
            if (activeSessions.isNotEmpty()) {
                Timber.i(
                    "GameService.requestTermination skipped for session=%s active=%d",
                    sessionId,
                    activeSessions.size,
                )
                return
            }
            val result = tasks.trySend(GameProcessTask(terminate = true))
            Timber.i("GameService.requestTermination sent=%s", result.isSuccess)
        }

        private fun flushBeforeTaskRemoval() {
            val handler = onTaskRemovedFlush
            if (isRunning) {
                if (handler != null) {
                    schedule(handler)
                }
                val barrier = CompletableDeferred<Unit>()
                if (tasks.trySend(GameProcessTask(barrier = barrier)).isSuccess) {
                    runBlocking {
                        withTimeoutOrNull(TASK_REMOVAL_FLUSH_TIMEOUT_MS) {
                            barrier.await()
                        }
                    }
                    return
                }
            }

            if (handler != null) {
                runBlocking(Dispatchers.IO) {
                    withTimeoutOrNull(TASK_REMOVAL_FLUSH_TIMEOUT_MS) {
                        runCatching { handler() }
                            .onFailure { Timber.e(it, "Fallback task removal flush failed") }
                    }
                }
            }
        }

        private suspend fun awaitTermination() {
            try {
                for (task in tasks) {
                    runCatching { task.task() }
                        .onFailure { Timber.e(it, "GameService task failed") }
                    task.barrier?.complete(Unit)

                    if (task.terminate && activeSessions.isEmpty()) {
                        return
                    }
                }
            } finally {
                isRunning = false
                while (true) {
                    val remaining = tasks.tryReceive().getOrNull() ?: break
                    remaining.barrier?.complete(Unit)
                }
            }
        }
    }
}
