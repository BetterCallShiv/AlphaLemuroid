package com.swordfish.lemuroid.app.mobile.feature.playactivity

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.swordfish.lemuroid.app.shared.playactivity.PlayActivityThumbnailManager
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.dao.PlaySessionWithGame
import com.swordfish.lemuroid.lib.library.db.entity.Game
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap

enum class PlayActivityTimeRange {
    TODAY,
    SEVEN_DAYS,
    MONTH,
    YEAR,
    ALL_TIME,
    ;

    fun cutoffEpochMs(referenceTimeMs: Long): Long {
        if (this == ALL_TIME) return 0L
        val cal =
            Calendar.getInstance().apply {
                timeInMillis = referenceTimeMs
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
        when (this) {
            TODAY -> Unit
            SEVEN_DAYS -> cal.add(Calendar.DAY_OF_YEAR, -6)
            MONTH -> cal.set(Calendar.DAY_OF_MONTH, 1)
            YEAR -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.set(Calendar.MONTH, Calendar.JANUARY)
            }
            ALL_TIME -> return 0L
        }
        return cal.timeInMillis
    }
}

enum class PlayActivitySortOrder {
    NEWEST,
    OLDEST,
    LONGEST,
    SHORTEST,
}

data class PlayActivityEntry(
    val id: Long,
    val game: Game?,
    val displayTitle: String,
    val systemId: String,
    val startedAt: Long = 0L,
    val endedAt: Long,
    val durationMs: Long,
    val thumbnailKey: String? = null,
)

data class GroupedPlayActivity(
    val key: String,
    val game: Game?,
    val displayTitle: String,
    val systemId: String,
    val sessionCount: Int,
    val totalDurationMs: Long,
    val latestEndedAt: Long,
    val sessionIds: List<Long>,
    val thumbnailKey: String? = null,
)

fun PlaySessionWithGame.toPlayActivityEntry(): PlayActivityEntry =
    PlayActivityEntry(
        id = session.id,
        game = game,
        displayTitle = game?.displayName() ?: session.gameTitle,
        systemId = session.systemId,
        startedAt = session.startedAt,
        endedAt = session.endedAt,
        durationMs = session.durationMs,
        thumbnailKey = session.thumbnailKey,
    )

class PlayActivityViewModel(
    appContext: Context,
    private val retrogradeDb: RetrogradeDatabase,
) : ViewModel() {
    companion object {
        private const val DELETE_CHUNK_SIZE = 500
    }

    class Factory(
        private val appContext: Context,
        private val retrogradeDb: RetrogradeDatabase,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PlayActivityViewModel(appContext, retrogradeDb) as T
        }
    }

    data class UIState(
        val isLoading: Boolean = true,
        val sessions: List<PlayActivityEntry> = emptyList(),
        val referenceTimeMs: Long = System.currentTimeMillis(),
    )

    private val applicationContext = appContext.applicationContext
    private val referenceTimeState = MutableStateFlow(System.currentTimeMillis())
    private val uiState = MutableStateFlow(UIState())
    private val refreshedGameSignatures = ConcurrentHashMap<Int, String>()

    val state: StateFlow<UIState> = uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val sessionsFlow: Flow<List<PlayActivityEntry>> =
                retrogradeDb.playSessionDao().selectAllSessions()
                    .map { rows -> rows.map { it.toPlayActivityEntry() } }
            combine(sessionsFlow, referenceTimeState) { sessions, referenceTimeMs ->
                UIState(
                    isLoading = false,
                    sessions = sessions,
                    referenceTimeMs = referenceTimeMs,
                )
            }
                .flowOn(Dispatchers.IO)
                .collect { snapshot ->
                    uiState.value = snapshot
                    backfillMissingThumbnails(snapshot.sessions)
                }
        }
    }

    fun refreshReferenceTime() {
        referenceTimeState.value = System.currentTimeMillis()
        backfillMissingThumbnails(uiState.value.sessions)
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            retrogradeDb.playSessionDao().deleteById(sessionId)
            pruneOrphanedThumbnails()
        }
    }

    fun deleteSessions(sessionIds: List<Long>) {
        if (sessionIds.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            sessionIds.chunked(DELETE_CHUNK_SIZE).forEach { chunk ->
                retrogradeDb.playSessionDao().deleteByIds(chunk)
            }
            pruneOrphanedThumbnails()
        }
    }

    fun deleteAllSessions() {
        viewModelScope.launch(Dispatchers.IO) {
            retrogradeDb.playSessionDao().deleteAll()
            PlayActivityThumbnailManager.pruneOrphaned(applicationContext, emptySet())
        }
    }

    private suspend fun pruneOrphanedThumbnails() {
        val activeKeys = retrogradeDb.playSessionDao().selectDistinctThumbnailKeys().toSet()
        PlayActivityThumbnailManager.pruneOrphaned(applicationContext, activeKeys)
    }

    private fun backfillMissingThumbnails(sessions: List<PlayActivityEntry>) {
        if (sessions.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val entriesByGame = LinkedHashMap<Int, PlayActivityEntry>()
            for (entry in sessions) {
                val game = entry.game ?: continue
                val existing = entriesByGame[game.id]
                if (existing == null || (existing.thumbnailKey != null && entry.thumbnailKey == null)) {
                    entriesByGame[game.id] = entry
                }
            }
            val candidates = mutableListOf<Game>()
            for (entry in entriesByGame.values) {
                val game = entry.game ?: continue
                if (!PlayActivityThumbnailManager.needsRefresh(applicationContext, game, entry.thumbnailKey)) {
                    continue
                }
                val signature = PlayActivityThumbnailManager.artworkSignature(applicationContext, game)
                if (refreshedGameSignatures.put(game.id, signature) == signature) {
                    continue
                }
                candidates.add(game)
            }
            candidates.forEach { game ->
                when (val result = PlayActivityThumbnailManager.ensureThumbnail(applicationContext, game)) {
                    is PlayActivityThumbnailManager.ThumbnailResult.Ready ->
                        retrogradeDb.playSessionDao().updateThumbnailKeyForGame(game.id, result.key)
                    PlayActivityThumbnailManager.ThumbnailResult.NoArtwork ->
                        retrogradeDb.playSessionDao().clearThumbnailKeyForGame(game.id)
                    PlayActivityThumbnailManager.ThumbnailResult.Failed ->
                        refreshedGameSignatures.remove(game.id)
                }
            }
        }
    }
}
