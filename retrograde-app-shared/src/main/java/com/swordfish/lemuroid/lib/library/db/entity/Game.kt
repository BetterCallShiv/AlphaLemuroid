/*
 * Game.kt
 *
 * Copyright (C) 2017 Retrograde Project
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.swordfish.lemuroid.lib.library.db.entity

import androidx.recyclerview.widget.DiffUtil
import androidx.room.Entity
import androidx.room.Ignore
import androidx.room.Index
import androidx.room.PrimaryKey
import java.io.Serializable

@Entity(
    tableName = "games",
    indices = [
        Index("id", unique = true),
        Index("fileUri", unique = true),
        Index("title"),
        Index("systemId"),
        Index("lastIndexedAt"),
        Index("lastPlayedAt"),
        Index("isFavorite"),
    ],
)
data class Game(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val fileName: String,
    val fileUri: String,
    val title: String,
    val systemId: String,
    val developer: String?,
    val coverFrontUrl: String?,
    val lastIndexedAt: Long,
    val lastPlayedAt: Long? = null,
    val totalPlayTimeMs: Long = 0L,
    val isFavorite: Boolean = false,
    val customName: String? = null,
    val customCoverUri: String? = null,
) : Serializable {

    @Ignore
    var javaGameNumber: Int = 0

    fun displayName(): String = customName ?: title

    fun stateFileName(): String = if (javaGameNumber > 1) "$fileName.game$javaGameNumber" else fileName

    // Ignore old Libretro thumbnail URLs still sitting in existing DBs so ScreenScraper/IGDB or custom art is used instead.
    fun resolvedCoverFrontUrl(): String? = coverFrontUrl?.takeUnless { isLibretroThumbnailUrl(it) }

    fun displayCoverUrl(): String? = customCoverUri ?: resolvedCoverFrontUrl()

    companion object {
        const val LIBRETRO_THUMBNAILS_URL_PREFIX =
            "https://raw.githubusercontent.com/libretro/libretro-thumbnails/"

        fun isLibretroThumbnailUrl(url: String?): Boolean =
            url?.startsWith(LIBRETRO_THUMBNAILS_URL_PREFIX, ignoreCase = true) == true

        val DIFF_CALLBACK =
            object : DiffUtil.ItemCallback<Game>() {
                override fun areItemsTheSame(
                    oldItem: Game,
                    newItem: Game,
                ): Boolean {
                    return oldItem.id == newItem.id
                }

                override fun areContentsTheSame(
                    oldItem: Game,
                    newItem: Game,
                ): Boolean {
                    return oldItem == newItem
                }
            }
    }
}
