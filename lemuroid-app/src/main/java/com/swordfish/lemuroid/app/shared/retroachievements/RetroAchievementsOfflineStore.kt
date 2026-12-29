package com.swordfish.lemuroid.app.shared.retroachievements

import android.content.Context
import android.content.SharedPreferences
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.util.Locale

enum class LocalUnlockState {
    WAITING,
    DEVICE_ONLY,
}

data class LocalUnlock(
    val achievementId: Int,
    val gameHash: String,
    val unlockedAt: Long,
)

class RetroAchievementsOfflineStore(context: Context) {
    private val prefs: SharedPreferences = SharedPreferencesHelper.getSharedPreferences(context)
    private val rootDirectory = File(context.filesDir, DIRECTORY)

    fun saveAchievementSets(
        username: String,
        gameHash: String,
        body: String,
    ) {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return
        val gameId = root.optInt("GameId", 0)
        if (!root.optBoolean("Success", false)) return
        if (gameId !in 1 until RetroAchievementsManager.UNSUPPORTED_GAME_ID_OFFSET) return
        write(username, "sets_$gameHash", body)
    }

    fun loadAchievementSets(
        username: String,
        gameHash: String,
    ): String? = read(username, "sets_$gameHash")

    fun saveSession(
        username: String,
        gameId: Int,
        body: String,
    ) {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return
        if (root.optBoolean("Success", false)) {
            write(username, "session_$gameId", body)
        }
    }

    fun loadSession(
        username: String,
        gameId: Int,
    ): String? = read(username, "session_$gameId")

    fun mergeUnlocks(
        username: String,
        session: String?,
        states: List<LocalUnlockState>,
        knownUnlocks: List<Int> = emptyList(),
    ): String {
        val root = session?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject()
        val unlocks = root.optJSONArray("Unlocks") ?: JSONArray()
        val presentIds = (readIds(unlocks) + readIds(root.optJSONArray("HardcoreUnlocks"))).toMutableSet()
        val localUnlocks = states.flatMap { getUnlocks(username, it) }.map { it.achievementId to it.unlockedAt }
        (localUnlocks + knownUnlocks.map { it to 1L }).forEach { (id, unlockedAt) ->
            if (presentIds.add(id)) {
                unlocks.put(JSONObject().put("ID", id).put("When", unlockedAt))
            }
        }
        return root.put("Success", true).put("Unlocks", unlocks).toString()
    }

    fun addUnlock(
        username: String,
        state: LocalUnlockState,
        unlock: LocalUnlock,
    ) {
        val key = unlockKey(username, state, unlock.achievementId)
        if (!prefs.contains(key)) {
            prefs.edit().putString(key, "${unlock.gameHash}|${unlock.unlockedAt}").commit()
        }
    }

    fun removeUnlock(
        username: String,
        state: LocalUnlockState,
        achievementId: Int,
    ) {
        val key = unlockKey(username, state, achievementId)
        if (prefs.contains(key)) {
            prefs.edit().remove(key).commit()
        }
    }

    fun getUnlocks(
        username: String,
        state: LocalUnlockState,
    ): List<LocalUnlock> {
        val prefix = unlockPrefix(username, state)
        return prefs.all.mapNotNull { (key, value) ->
            if (!key.startsWith(prefix)) return@mapNotNull null
            val achievementId = key.removePrefix(prefix).toIntOrNull() ?: return@mapNotNull null
            val parts = (value as? String)?.split("|") ?: return@mapNotNull null
            val unlockedAt = parts.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
            LocalUnlock(achievementId, parts[0], unlockedAt)
        }.sortedBy { it.unlockedAt }
    }

    fun clearSavedGames() {
        rootDirectory.deleteRecursively()
    }

    private fun readIds(unlocks: JSONArray?): List<Int> {
        if (unlocks == null) return emptyList()
        return (0 until unlocks.length()).map { index ->
            unlocks.optJSONObject(index)?.optInt("ID", 0) ?: unlocks.optInt(index, 0)
        }
    }

    private fun write(
        username: String,
        name: String,
        body: String,
    ) {
        runCatching {
            val directory = userDirectory(username).apply { mkdirs() }
            val temporaryFile = File.createTempFile(name, ".tmp", directory)
            temporaryFile.writeText(body)
            if (!temporaryFile.renameTo(File(directory, "$name.json"))) {
                temporaryFile.delete()
            }
        }.onFailure {
            Timber.w(it, "RetroAchievements: Failed to save $name for offline use")
        }
    }

    private fun read(
        username: String,
        name: String,
    ): String? =
        runCatching {
            File(userDirectory(username), "$name.json").takeIf { it.isFile }?.readText()
        }.getOrNull()

    private fun userDirectory(username: String): File =
        File(rootDirectory, username.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() || it == '_' }.ifEmpty { "_" })

    private fun unlockPrefix(
        username: String,
        state: LocalUnlockState,
    ): String {
        val prefix =
            when (state) {
                LocalUnlockState.WAITING -> KEY_WAITING_PREFIX
                LocalUnlockState.DEVICE_ONLY -> KEY_DEVICE_ONLY_PREFIX
            }
        return "$prefix${username.lowercase(Locale.ROOT)}|"
    }

    private fun unlockKey(
        username: String,
        state: LocalUnlockState,
        achievementId: Int,
    ): String = unlockPrefix(username, state) + achievementId

    companion object {
        private const val DIRECTORY = "retroachievements"
        private const val KEY_WAITING_PREFIX = "ra_waiting_unlock_"
        private const val KEY_DEVICE_ONLY_PREFIX = "ra_device_unlock_"
    }
}
