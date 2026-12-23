package com.swordfish.lemuroid.lib.saves

import android.content.SharedPreferences
import com.swordfish.lemuroid.lib.library.db.entity.Game
import timber.log.Timber
import java.io.File

object JavaGameSaveOwners {
    const val PREF_KEY_PREFIX = "java_game_saves_game_"
    private const val SESSION_PREFIX = "session:"
    private const val FILE_TIME_TOLERANCE_MS = 2_000L

    fun startSession(
        preferences: SharedPreferences,
        savesDirectory: File,
        game: Game,
    ): Long? {
        if (game.javaGameNumber <= 0) return null
        val key = "$PREF_KEY_PREFIX${game.id}"
        val folder = JavaGameSaves.folderOf(savesDirectory, game.fileName)
        val changeTimes =
            JavaGameSaves.filesOf(folder)
                .associate { it.relativeTo(folder).invariantSeparatorsPath to it.lastModified() }
        val stored = preferences.getStringSet(key, null).orEmpty()
        val owners = updatedOwners(stored, changeTimes)
        val session = "$SESSION_PREFIX${game.javaGameNumber}:${System.currentTimeMillis()}"
        preferences.edit().putStringSet(key, owners + session).commit()
        val newestChange = newestChange(owners, changeTimes, game.javaGameNumber)
        Timber.i(
            "Java saves of %s, game %d: %d files, newest own change at %d",
            game.fileName,
            game.javaGameNumber,
            changeTimes.size,
            newestChange,
        )
        return newestChange
    }

    private fun updatedOwners(
        stored: Set<String>,
        changeTimes: Map<String, Long>,
    ): Set<String> {
        val (sessions, owners) = stored.partition { it.startsWith(SESSION_PREFIX) }
        val session = sessions.firstOrNull()?.removePrefix(SESSION_PREFIX)
        val startedAt = session?.substringAfter(':')?.toLongOrNull()
        val changedInSession =
            if (startedAt == null) {
                emptyList()
            } else {
                changeTimes.filterValues { it >= startedAt - FILE_TIME_TOLERANCE_MS }
                    .map { "${session.substringBefore(':')}:${it.key}" }
            }
        return owners.filter { it.substringAfter(':') in changeTimes }.toSet() + changedInSession
    }

    private fun newestChange(
        owners: Set<String>,
        changeTimes: Map<String, Long>,
        gameNumber: Int,
    ): Long {
        val numbersByFile = owners.groupBy({ it.substringAfter(':') }, { it.substringBefore(':') })
        return changeTimes
            .filterKeys { file -> numbersByFile[file]?.contains(gameNumber.toString()) != false }
            .values
            .maxOrNull() ?: 0L
    }
}
