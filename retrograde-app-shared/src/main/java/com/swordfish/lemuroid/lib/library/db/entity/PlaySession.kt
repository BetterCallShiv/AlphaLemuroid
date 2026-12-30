package com.swordfish.lemuroid.lib.library.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "play_sessions",
    foreignKeys = [
        ForeignKey(
            entity = Game::class,
            parentColumns = ["id"],
            childColumns = ["gameId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index("gameId"),
        Index("endedAt"),
    ],
)
data class PlaySession(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val gameId: Int?,
    val gameTitle: String,
    val systemId: String,
    val startedAt: Long,
    val endedAt: Long,
    val durationMs: Long,
    val thumbnailKey: String? = null,
)
