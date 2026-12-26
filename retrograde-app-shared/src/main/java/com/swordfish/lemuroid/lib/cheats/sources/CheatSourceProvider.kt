package com.swordfish.lemuroid.lib.cheats.sources

import com.swordfish.lemuroid.lib.cheats.GameIdentity
import com.swordfish.lemuroid.lib.cheats.cht.OnlineCheatEntry
import com.swordfish.lemuroid.lib.library.db.entity.Game

interface CheatSourceProvider {
    val sourceLabel: String

    val isOfflineOnly: Boolean
        get() = false

    fun supportsSystem(systemId: String): Boolean

    fun ownsEntry(entry: OnlineCheatEntry): Boolean = entry.sourceLabel == sourceLabel

    suspend fun prepareIndex(
        systemId: String,
        game: Game?,
        identity: GameIdentity?,
        forceRefresh: Boolean,
    ): Boolean

    fun search(
        systemId: String,
        query: String,
        game: Game?,
        identity: GameIdentity?,
    ): List<OnlineCheatEntry>

    suspend fun loadContent(entry: OnlineCheatEntry): String
}
