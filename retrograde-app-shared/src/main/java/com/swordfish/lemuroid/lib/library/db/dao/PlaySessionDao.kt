package com.swordfish.lemuroid.lib.library.db.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.library.db.entity.PlaySession
import kotlinx.coroutines.flow.Flow

data class PlaySessionWithGame(
    @Embedded val session: PlaySession,
    @Relation(
        parentColumn = "gameId",
        entityColumn = "id",
    )
    val game: Game?,
)

data class PlaySessionSummaryRaw(
    val totalSessions: Int = 0,
    val totalDurationMs: Long = 0L,
    val rangeSessions: Int = 0,
    val rangeDurationMs: Long = 0L,
    val rangeAverageDurationMs: Long = 0L,
)

@Dao
interface PlaySessionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: PlaySession): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(sessions: List<PlaySession>)

    @Transaction
    @Query(
        """
        SELECT * FROM play_sessions
        WHERE endedAt >= :sinceEpochMs
        ORDER BY endedAt DESC, id DESC
        LIMIT :limit
        """,
    )
    fun selectRecentSessionsSince(
        sinceEpochMs: Long,
        limit: Int,
    ): Flow<List<PlaySessionWithGame>>

    @Transaction
    @Query("SELECT * FROM play_sessions ORDER BY endedAt DESC, id DESC")
    fun selectAllSessions(): Flow<List<PlaySessionWithGame>>

    @Query("SELECT * FROM play_sessions WHERE gameId = :gameId ORDER BY endedAt DESC, id DESC")
    fun selectSessionsForGame(gameId: Int): Flow<List<PlaySession>>

    @Query(
        """
        SELECT
            COUNT(*) AS totalSessions,
            COALESCE(SUM(durationMs), 0) AS totalDurationMs,
            COUNT(CASE WHEN endedAt >= :sinceEpochMs THEN 1 END) AS rangeSessions,
            COALESCE(SUM(CASE WHEN endedAt >= :sinceEpochMs THEN durationMs ELSE 0 END), 0) AS rangeDurationMs,
            CAST(COALESCE(AVG(CASE WHEN endedAt >= :sinceEpochMs THEN durationMs END), 0) AS INTEGER) AS rangeAverageDurationMs
        FROM play_sessions
        """,
    )
    fun selectSummary(sinceEpochMs: Long): Flow<PlaySessionSummaryRaw>

    @Query("SELECT * FROM play_sessions ORDER BY endedAt DESC, id DESC")
    suspend fun selectAllSync(): List<PlaySession>

    @Query("SELECT * FROM play_sessions ORDER BY endedAt DESC, id DESC LIMIT 1")
    suspend fun selectLatestSync(): PlaySession?

    @Query(
        """
        UPDATE play_sessions
        SET endedAt = :endedAt,
            durationMs = durationMs + :addedDurationMs,
            gameTitle = :gameTitle,
            thumbnailKey = COALESCE(:thumbnailKey, thumbnailKey)
        WHERE id = :sessionId
        """,
    )
    suspend fun extendSession(
        sessionId: Long,
        endedAt: Long,
        addedDurationMs: Long,
        gameTitle: String,
        thumbnailKey: String?,
    )

    @Query("SELECT id FROM play_sessions WHERE gameId = :gameId")
    suspend fun selectIdsForGameSync(gameId: Int): List<Long>

    @Query("SELECT DISTINCT thumbnailKey FROM play_sessions WHERE thumbnailKey IS NOT NULL")
    suspend fun selectDistinctThumbnailKeys(): List<String>

    @Query("UPDATE play_sessions SET gameId = :newGameId, gameTitle = :newGameTitle WHERE gameId = :oldGameId")
    suspend fun reassignGameId(
        oldGameId: Int,
        newGameId: Int,
        newGameTitle: String,
    )

    @Query(
        """
        UPDATE play_sessions
        SET gameId = :newGameId, gameTitle = :newGameTitle
        WHERE id IN (:sessionIds) AND gameId IS NULL
        """,
    )
    suspend fun relinkOrphanedSessions(
        sessionIds: List<Long>,
        newGameId: Int,
        newGameTitle: String,
    )

    @Query(
        """
        UPDATE play_sessions
        SET thumbnailKey = :thumbnailKey
        WHERE gameId = :gameId AND (thumbnailKey IS NULL OR thumbnailKey != :thumbnailKey)
        """,
    )
    suspend fun updateThumbnailKeyForGame(
        gameId: Int,
        thumbnailKey: String,
    )

    @Query("UPDATE play_sessions SET thumbnailKey = NULL WHERE gameId = :gameId AND thumbnailKey IS NOT NULL")
    suspend fun clearThumbnailKeyForGame(gameId: Int)

    @Query("DELETE FROM play_sessions WHERE id = :sessionId")
    suspend fun deleteById(sessionId: Long)

    @Query("DELETE FROM play_sessions WHERE id IN (:sessionIds)")
    suspend fun deleteByIds(sessionIds: List<Long>)

    @Query("DELETE FROM play_sessions")
    suspend fun deleteAll()
}
