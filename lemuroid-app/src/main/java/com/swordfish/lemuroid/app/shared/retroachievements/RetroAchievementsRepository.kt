package com.swordfish.lemuroid.app.shared.retroachievements

import android.content.Context
import com.swordfish.lemuroid.common.kotlin.ArchiveDirectoryEntry
import com.swordfish.lemuroid.common.kotlin.ArchiveFormat
import com.swordfish.lemuroid.common.kotlin.extractEntryForUri
import com.swordfish.lemuroid.common.kotlin.hasSevenZipMagicHeader
import com.swordfish.lemuroid.common.kotlin.listEntriesForUri
import com.swordfish.lemuroid.common.kotlin.matchesEntryName
import com.swordfish.lemuroid.common.kotlin.openUriInputStream
import com.swordfish.lemuroid.common.kotlin.toBufferedZipInputStream
import com.swordfish.lemuroid.common.kotlin.writeToFile
import com.swordfish.lemuroid.lib.library.db.dao.DataFileDao
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.logging.AppLoggingManager
import com.swordfish.libretrodroid.DetachedVirtualFile
import com.swordfish.libretrodroid.LibretroDroid
import com.swordfish.lemuroid.lib.storage.local.ExternalStorageHelper
import com.swordfish.lemuroid.lib.storage.local.GameCacheUtils
import com.swordfish.lemuroid.lib.storage.local.LibretroDroidSevenZipBackend
import com.swordfish.lemuroid.lib.storage.local.LocalStorageProvider
import com.swordfish.lemuroid.lib.storage.local.StorageAccessFrameworkProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.PushbackInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

data class AchievementDetail(
    val id: Int,
    val title: String,
    val description: String,
    val points: Int,
    val badgeUrl: String,
    val isUnlocked: Boolean,
    val unlockDate: String? = null,
    val isHardcore: Boolean = false,
    val type: String? = null,
    val author: String? = null,
    val rarity: Double? = null,
    val rarityHardcore: Double? = null,
    val displayOrder: Int = 0,
    val numAwarded: Int? = null,
    val numAwardedHardcore: Int? = null,
    val numPlayers: Int? = null,
    val localState: LocalUnlockState? = null,
)

private data class AchievementStatsSnapshot(
    val numPlayers: Int,
    val fetchedAt: Long,
    val items: Map<Int, Pair<Int, Int>>,
)

data class GameAchievementsData(
    val gameId: Int,
    val title: String,
    val unlockedCount: Int,
    val totalCount: Int,
    val unlockedPoints: Int,
    val totalPoints: Int,
    val badgeIconUrl: String,
    val achievements: List<AchievementDetail>,
) {
    val completionPercentage: Float
        get() = if (totalCount > 0) (unlockedCount.toFloat() / totalCount.toFloat()) * 100f else 0f
}

sealed interface AchievementsUiState {
    object Disabled : AchievementsUiState
    object Loading : AchievementsUiState
    object SystemNotSupported : AchievementsUiState
    object UnknownGame : AchievementsUiState
    object LoginRejected : AchievementsUiState
    data class FileNotCheckable(val unsupportedExtension: String?) : AchievementsUiState
    data class NoAchievements(
        val gameId: Int,
        val gameTitle: String,
    ) : AchievementsUiState
    data class UnsupportedVersion(
        val gameId: Int?,
        val gameTitle: String,
        val reason: UnsupportedVersionReason,
    ) : AchievementsUiState
    data class ServerNotice(
        val gameId: Int?,
        val title: String?,
        val message: String,
    ) : AchievementsUiState
    data class Success(val data: GameAchievementsData) : AchievementsUiState
    data class Error(val isOffline: Boolean) : AchievementsUiState
}

enum class UnsupportedVersionReason {
    INCOMPATIBLE,
    UNTESTED,
    PATCH_REQUIRED,
}

private sealed interface HashResolutionOutcome {
    data class Supported(
        val data: GameAchievementsData,
        val rawPatchBody: String,
        val unlockedMap: Map<Int, Long>,
        val hardcoreSet: Set<Int>,
        val needsStatsRefresh: Boolean,
    ) : HashResolutionOutcome
    data class NotSupported(val state: AchievementsUiState) : HashResolutionOutcome
}

class RetroAchievementsRepository(
    private val context: Context,
    private val dataFileDao: DataFileDao? = null,
) {

    companion object {
        private const val MAX_BUFFER_HASH_BYTES = 16L * 1024L * 1024L
        private val STATS_CONFIG_URLS =
            listOf(
                "https://api.alphalemuroid.workers.dev/ra/config",
                "https://api.alphalemuroid.indevs.in/ra/config",
            )
        private const val KEY_CACHE_TTL_MS = 7L * 24 * 60 * 60 * 1000
        private const val STATS_CACHE_TTL_MS = 24L * 60 * 60 * 1000
        private const val UNSUPPORTED_GAME_ID_STEP = 100_000_000
        private val ZIP_ROM_EXTENSIONS =
            setOf(
                "nes", "sfc", "smc", "gb", "gbc", "gba", "md", "smd",
                "gen", "bin", "pce", "sgx", "ngp", "ngc", "ws", "wsc",
                "z64", "n64", "nds", "3ds", "cci", "cxi", "3dsx", "app", "elf", "axf", "32x", "sg", "vb", "vboy", "min", "vec",
                "j64", "jag", "abs", "cof", "prg", "rom",
                "mx1", "mx2", "ri", "dsk", "cas",
                "iso", "chd", "cdi",
            )
        private val DOLPHIN_ROM_EXTENSIONS = setOf("gcm", "ciso", "gcz", "rvz", "wbfs", "wad")
        private val DOLPHIN_CONSOLE_IDS =
            setOf(RetroAchievementsManager.GAMECUBE_CONSOLE_ID, RetroAchievementsManager.WII_CONSOLE_ID)

        private fun archiveRomExtensions(consoleId: Int): Set<String> =
            if (consoleId in DOLPHIN_CONSOLE_IDS) ZIP_ROM_EXTENSIONS + DOLPHIN_ROM_EXTENSIONS else ZIP_ROM_EXTENSIONS
    }

    private val prefs = RetroAchievementsPreferences(context)
    private val offlineStore = RetroAchievementsOfflineStore(context)
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", RetroAchievementsManager.USER_AGENT)
                .build()
            chain.proceed(request)
        }
        .build()

    private val statsClient by lazy {
        client.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    fun getAchievementsFlow(game: Game): Flow<AchievementsUiState> = flow {
        if (!prefs.enabled) {
            emit(AchievementsUiState.Disabled)
            return@flow
        }

        val username = prefs.username
        val token = prefs.token
        val hasCredentials = username.isNotBlank() && token.isNotBlank()

        if (!hasCredentials) {
            Timber.w("RetroAchievements: User is not logged in")
            emit(AchievementsUiState.Disabled)
            return@flow
        }

        if (!RetroAchievementsManager.isSystemSupported(game.systemId)) {
            emit(AchievementsUiState.SystemNotSupported)
            return@flow
        }

        if (RetroAchievementsManager.getConsoleId(game.systemId, game.fileName) <= 0) {
            emit(AchievementsUiState.FileNotCheckable(game.fileName.substringAfterLast('.').lowercase()))
            return@flow
        }

        emit(AchievementsUiState.Loading)

        val fileStamp = RetroAchievementsManager.getFileStamp(context, game.fileUri)
        val scopedHashKey = "${game.systemId}|${game.fileUri}"
        val cachedHash = prefs.getCachedGameHash(scopedHashKey, fileStamp)
            ?: prefs.getCachedGameHash(game.fileUri, fileStamp)
        val rawCachedGameId = prefs.getCachedGameId(cachedHash.orEmpty())
        val gameId = rawCachedGameId?.takeIf { it in 1 until RetroAchievementsManager.UNSUPPORTED_GAME_ID_OFFSET }

        if (gameId != null) {
            val cachedData = loadFromDiskCache(gameId)
            if (cachedData != null && cachedData.totalCount > 0) {
                emit(AchievementsUiState.Success(cachedData))
            }
        }

        var cachedHashState: AchievementsUiState? = null
        if (!cachedHash.isNullOrEmpty()) {
            when (val outcome = tryResolveAchievementsWithHash(cachedHash, game, fileStamp, username, token)) {
                is HashResolutionOutcome.Supported -> {
                    emitSupportedWithDeferredStats(outcome)
                    return@flow
                }
                is HashResolutionOutcome.NotSupported -> cachedHashState = outcome.state
            }
        }

        val fileStates = mutableListOf<AchievementsUiState>()
        var candidateHashes = listOfNotNull(cachedHash)
        if (cachedHashState !is AchievementsUiState.Error && cachedHashState !is AchievementsUiState.LoginRejected) {
            val uri = android.net.Uri.parse(game.fileUri)
            val distinctHashes = computeRomMd5Hashes(game, uri).distinct()
            candidateHashes = (candidateHashes + distinctHashes).distinct()
            Timber.d("RetroAchievements: Candidate hashes for '${game.title}': $distinctHashes")

            for (hash in distinctHashes) {
                val knownState = cachedHashState?.takeIf { hash == cachedHash }
                if (knownState != null) {
                    fileStates.add(knownState)
                    continue
                }
                when (val outcome = tryResolveAchievementsWithHash(hash, game, fileStamp, username, token)) {
                    is HashResolutionOutcome.Supported -> {
                        emitSupportedWithDeferredStats(outcome)
                        return@flow
                    }
                    is HashResolutionOutcome.NotSupported -> fileStates.add(outcome.state)
                }
            }
        }

        val fileState =
            fileStates.minByOrNull { statePriority(it) }
                ?: cachedHashState
                ?: AchievementsUiState.FileNotCheckable(null)
        val isUnidentified =
            fileState is AchievementsUiState.UnknownGame || fileState is AchievementsUiState.FileNotCheckable
        val state =
            if (isUnidentified && !RetroAchievementsManager.hasAchievementSets(game.systemId)) {
                AchievementsUiState.SystemNotSupported
            } else {
                fileState
            }
        Timber.w("RetroAchievements: No achievements resolved for ${game.title}: $state")
        val fallback =
            if (state is AchievementsUiState.Error) {
                gameId?.let { loadFromDiskCache(it) }
                    ?: candidateHashes.firstNotNullOfOrNull { loadFromOfflineStore(username, it) }
            } else {
                null
            }
        if (fallback != null && fallback.totalCount > 0) {
            emit(AchievementsUiState.Success(fallback))
        } else {
            emit(state)
        }
    }.map { state ->
        if (state is AchievementsUiState.Success) AchievementsUiState.Success(withLocalUnlocks(state.data)) else state
    }.flowOn(Dispatchers.IO)

    private fun withLocalUnlocks(data: GameAchievementsData): GameAchievementsData {
        val username = prefs.username
        val localUnlocks = mutableMapOf<Int, Pair<LocalUnlockState, Long>>()
        if (prefs.spectator) {
            offlineStore.getUnlocks(username, LocalUnlockState.DEVICE_ONLY).forEach {
                localUnlocks[it.achievementId] = LocalUnlockState.DEVICE_ONLY to it.unlockedAt
            }
        }
        offlineStore.getUnlocks(username, LocalUnlockState.WAITING).forEach {
            localUnlocks[it.achievementId] = LocalUnlockState.WAITING to it.unlockedAt
        }
        if (localUnlocks.isEmpty()) return data
        val achievements =
            data.achievements.map { achievement ->
                val (state, unlockedAt) = localUnlocks[achievement.id] ?: return@map achievement
                if (achievement.isUnlocked) {
                    achievement
                } else {
                    achievement.copy(isUnlocked = true, unlockDate = formatUnlockDate(unlockedAt), localState = state)
                }
            }.sortedByDescending { it.isUnlocked }
        return data.copy(
            unlockedCount = achievements.count { it.isUnlocked },
            unlockedPoints = achievements.filter { it.isUnlocked }.sumOf { it.points },
            achievements = achievements,
        )
    }

    private fun loadFromOfflineStore(
        username: String,
        gameHash: String,
    ): GameAchievementsData? {
        val sets = offlineStore.loadAchievementSets(username, gameHash) ?: return null
        val gameId = runCatching { JSONObject(sets).optInt("GameId", 0) }.getOrDefault(0)
        val unlockedMap = mutableMapOf<Int, Long>()
        val hardcoreSet = mutableSetOf<Int>()
        offlineStore.loadSession(username, gameId)?.let { session ->
            runCatching { readUnlocks(JSONObject(session), unlockedMap, hardcoreSet) }
        }
        return parseAchievementsJson(gameId, sets, unlockedMap, hardcoreSet)
    }

    private suspend fun FlowCollector<AchievementsUiState>.emitSupportedWithDeferredStats(
        outcome: HashResolutionOutcome.Supported,
    ) {
        emit(AchievementsUiState.Success(outcome.data))
        if (!outcome.needsStatsRefresh) {
            return
        }
        val freshStats = fetchGameStats(outcome.data.gameId) ?: return
        val updated =
            parseAchievementsJson(
                outcome.data.gameId,
                outcome.rawPatchBody,
                outcome.unlockedMap,
                outcome.hardcoreSet,
                freshStats,
            )
        if (updated != null && updated.totalCount > 0) {
            saveToDiskCache(
                outcome.data.gameId,
                outcome.rawPatchBody,
                outcome.unlockedMap,
                outcome.hardcoreSet,
                freshStats,
            )
            emit(AchievementsUiState.Success(updated))
        }
    }

    private fun tryResolveAchievementsWithHash(
        hash: String,
        game: Game,
        fileStamp: String?,
        username: String,
        token: String,
    ): HashResolutionOutcome {
        try {
            val form = FormBody.Builder()
                .add("r", "achievementsets")
                .add("m", hash)
                .add("v", "2")
                .add("u", username)
                .add("t", token)
                .build()

            val req = Request.Builder()
                .url("https://retroachievements.org/dorequest.php")
                .post(form)
                .build()

            val body = client.newCall(req).execute().use { resp -> resp.body?.string() }
            val root = JSONObject(body.orEmpty())
            if (!root.optBoolean("Success", false)) {
                return HashResolutionOutcome.NotSupported(buildRejectedState(root))
            }

            val resolvedId = root.optInt(
                "GameId",
                root.optInt("GameID", root.optJSONObject("Game")?.optInt("ID", 0) ?: 0),
            )
            if (resolvedId <= 0) {
                return HashResolutionOutcome.NotSupported(AchievementsUiState.Error(isOffline = false))
            }

            val rawTitle = extractGameTitle(root, resolvedId)
            val isUnsupportedId = resolvedId >= RetroAchievementsManager.UNSUPPORTED_GAME_ID_OFFSET
            val isUnsupportedTitle = rawTitle.startsWith("Unsupported Game Version", ignoreCase = true)
            if (isUnsupportedId || isUnsupportedTitle) {
                return HashResolutionOutcome.NotSupported(buildUnsupportedState(resolvedId, rawTitle, game.title))
            }

            Timber.i("RetroAchievements: Resolved game ID $resolvedId using achievementsets and hash $hash")
            offlineStore.saveAchievementSets(username, hash, body.orEmpty())
            val unlockedMap = mutableMapOf<Int, Long>()
            val hardcoreSet = mutableSetOf<Int>()
            fetchUserUnlocks(resolvedId, username, token, unlockedMap, hardcoreSet)

            val cachedStats = readCachedStatsFromDisk(resolvedId)
            val now = System.currentTimeMillis()
            val statsFresh = cachedStats != null && (now - cachedStats.fetchedAt) < STATS_CACHE_TTL_MS

            val parsed = parseAchievementsJson(resolvedId, body.orEmpty(), unlockedMap, hardcoreSet, cachedStats)
            if (parsed != null && parsed.totalCount > 0) {
                prefs.setCachedGameId(listOf(hash), resolvedId)
                prefs.setCachedGameHash("${game.systemId}|${game.fileUri}", hash, fileStamp)
                prefs.setCachedGameHash(game.fileUri, hash, fileStamp)
                saveToDiskCache(resolvedId, body.orEmpty(), unlockedMap, hardcoreSet, cachedStats)
                return HashResolutionOutcome.Supported(
                    data = parsed,
                    rawPatchBody = body.orEmpty(),
                    unlockedMap = unlockedMap,
                    hardcoreSet = hardcoreSet,
                    needsStatsRefresh = !statsFresh,
                )
            }

            return HashResolutionOutcome.NotSupported(buildEmptySetState(resolvedId, rawTitle, root))
        } catch (e: IOException) {
            Timber.w(e, "RetroAchievements: achievementsets request failed for hash $hash")
            return HashResolutionOutcome.NotSupported(AchievementsUiState.Error(isOffline = true))
        } catch (e: Exception) {
            Timber.w(e, "RetroAchievements: unexpected achievementsets answer for hash $hash")
            return HashResolutionOutcome.NotSupported(AchievementsUiState.Error(isOffline = false))
        }
    }

    private fun statePriority(state: AchievementsUiState): Int = when (state) {
        is AchievementsUiState.UnsupportedVersion -> 0
        is AchievementsUiState.ServerNotice -> 1
        is AchievementsUiState.NoAchievements -> 2
        is AchievementsUiState.LoginRejected -> 3
        is AchievementsUiState.Error -> 4
        else -> 5
    }

    private fun buildRejectedState(root: JSONObject): AchievementsUiState {
        val message = root.optString("Error").trim()
        return when (root.optString("Code")) {
            "not_found" -> AchievementsUiState.UnknownGame
            "invalid_credentials", "expired_token" -> AchievementsUiState.LoginRejected
            "access_denied", "unsupported_client" ->
                if (message.isNotEmpty()) {
                    AchievementsUiState.ServerNotice(gameId = null, title = null, message = message)
                } else {
                    AchievementsUiState.Error(isOffline = false)
                }
            else -> AchievementsUiState.Error(isOffline = false)
        }
    }

    private fun buildEmptySetState(
        gameId: Int,
        gameTitle: String,
        root: JSONObject,
    ): AchievementsUiState {
        val warning = findWarningAchievement(root)
        return when {
            warning != null ->
                AchievementsUiState.ServerNotice(
                    gameId = gameId,
                    title = warning.optString("Title").takeIf { it.isNotBlank() },
                    message = warning.optString("Description"),
                )
            root.optJSONArray("Sets") == null || collectRawAchievementItems(root).any { isOfficialAchievement(it) } ->
                AchievementsUiState.Error(isOffline = false)
            else -> AchievementsUiState.NoAchievements(gameId = gameId, gameTitle = gameTitle)
        }
    }

    private fun extractGameTitle(root: JSONObject, gameId: Int): String {
        val patchData = root.optJSONObject("PatchData") ?: root
        val gameObj = root.optJSONObject("Game")
        return gameObj?.optString("Title")?.takeIf { it.isNotBlank() }
            ?: patchData.optString("Title").takeIf { it.isNotBlank() }
            ?: root.optString("Title").takeIf { it.isNotBlank() }
            ?: "Game #$gameId"
    }

    private fun collectRawAchievementItems(root: JSONObject): List<JSONObject> {
        val patchData = root.optJSONObject("PatchData") ?: root
        val items = mutableListOf<JSONObject>()
        val setsArr = root.optJSONArray("AchievementSets")
            ?: root.optJSONArray("Sets")
            ?: patchData.optJSONArray("AchievementSets")
            ?: patchData.optJSONArray("Sets")

        if (setsArr != null && setsArr.length() > 0) {
            val allSets = (0 until setsArr.length()).mapNotNull { setsArr.optJSONObject(it) }
            val coreSets = allSets.filter {
                it.optString("Type").equals("core", ignoreCase = true) ||
                    it.optString("type").equals("core", ignoreCase = true)
            }
            collectSetItems(coreSets, items)
            if (items.none { isOfficialAchievement(it) || isWarningAchievement(it) }) {
                items.clear()
                collectSetItems(allSets, items)
            }
        }

        if (items.isEmpty()) {
            val achievementsObj = patchData.optJSONObject("Achievements") ?: root.optJSONObject("Achievements")
            val achievementsArr = patchData.optJSONArray("Achievements") ?: root.optJSONArray("Achievements")
            extractAchievementItemsFromContainer(achievementsObj, achievementsArr, items)
        }
        return items
    }

    private fun collectSetItems(
        sets: List<JSONObject>,
        out: MutableList<JSONObject>,
    ) {
        for (setObj in sets) {
            extractAchievementItemsFromContainer(setObj.optJSONObject("Achievements"), setObj.optJSONArray("Achievements"), out)
        }
    }

    private fun extractAchievementItemsFromContainer(
        obj: JSONObject?,
        arr: JSONArray?,
        out: MutableList<JSONObject>,
    ) {
        if (obj != null) {
            val keys = obj.keys()
            while (keys.hasNext()) {
                obj.optJSONObject(keys.next())?.let { out.add(it) }
            }
        } else if (arr != null) {
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { out.add(it) }
            }
        }
    }

    private fun achievementId(item: JSONObject): Int =
        item.optInt("ID", item.optInt("Id", item.optString("ID", "0").toIntOrNull() ?: 0))

    private fun isWarningAchievement(item: JSONObject): Boolean =
        achievementId(item) >= RetroAchievementsManager.WARNING_ACHIEVEMENT_ID

    private fun isOfficialAchievement(item: JSONObject): Boolean {
        val flags = item.optInt("Flags", 3)
        return (flags == 3 || flags == 0) && achievementId(item) > 0 && !isWarningAchievement(item)
    }

    private fun findWarningAchievement(root: JSONObject): JSONObject? =
        collectRawAchievementItems(root).firstOrNull { isWarningAchievement(it) }

    private fun buildUnsupportedState(
        resolvedId: Int,
        rawTitle: String,
        fallbackGameTitle: String,
    ): AchievementsUiState.UnsupportedVersion {
        val canonicalId = (resolvedId % UNSUPPORTED_GAME_ID_STEP).takeIf { it > 0 }
        val reason =
            when ((resolvedId - RetroAchievementsManager.UNSUPPORTED_GAME_ID_OFFSET) / UNSUPPORTED_GAME_ID_STEP) {
                1 -> UnsupportedVersionReason.UNTESTED
                2 -> UnsupportedVersionReason.PATCH_REQUIRED
                else -> UnsupportedVersionReason.INCOMPATIBLE
            }
        val cleanTitle = rawTitle
            .replace(Regex("^Unsupported Game Version\\s*", RegexOption.IGNORE_CASE), "")
            .trim()
            .removeSurrounding("(", ")")
            .ifBlank { fallbackGameTitle }
        Timber.i("RetroAchievements: Unsupported ROM version for '$cleanTitle' (canonicalGameId=$canonicalId, rawId=$resolvedId)")
        return AchievementsUiState.UnsupportedVersion(
            gameId = canonicalId,
            gameTitle = cleanTitle,
            reason = reason,
        )
    }

    private fun fetchUserUnlocks(
        gameId: Int,
        username: String,
        token: String,
        unlockedMap: MutableMap<Int, Long>,
        hardcoreSet: MutableSet<Int>,
    ) {
        if (prefs.spectator) {
            fetchUnlocksWithoutSession(gameId, username, token, unlockedMap, hardcoreSet)
            return
        }
        try {
            val sessionForm = FormBody.Builder()
                .add("r", "startsession")
                .add("g", gameId.toString())
                .add("u", username)
                .add("t", token)
                .build()

            val sessionRequest = Request.Builder()
                .url("https://retroachievements.org/dorequest.php")
                .post(sessionForm)
                .build()

            client.newCall(sessionRequest).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string() ?: "{}"
                    offlineStore.saveSession(username, gameId, body)
                    readUnlocks(JSONObject(body), unlockedMap, hardcoreSet)
                }
            }
        } catch (e: Exception) {
            Timber.w(e, "RetroAchievements: Could not fetch user unlocks for game $gameId")
        }
    }

    private fun fetchUnlocksWithoutSession(
        gameId: Int,
        username: String,
        token: String,
        unlockedMap: MutableMap<Int, Long>,
        hardcoreSet: MutableSet<Int>,
    ) {
        runCatching {
            getCacheFile(gameId).takeIf { it.isFile }?.let {
                readCachedUnlocks(JSONObject(it.readText()), unlockedMap, hardcoreSet)
            }
            offlineStore.loadSession(username, gameId)?.let { readUnlocks(JSONObject(it), unlockedMap, hardcoreSet) }
        }
        for ((hardcoreFlag, unlocksKey) in listOf("0" to "Unlocks", "1" to "HardcoreUnlocks")) {
            try {
                val form = FormBody.Builder()
                    .add("r", "unlocks")
                    .add("g", gameId.toString())
                    .add("u", username)
                    .add("t", token)
                    .add("h", hardcoreFlag)
                    .build()
                val request = Request.Builder()
                    .url("https://retroachievements.org/dorequest.php")
                    .post(form)
                    .build()
                val body = client.newCall(request).execute().use { if (it.isSuccessful) it.body?.string() else null } ?: continue
                val unlocks = JSONObject(body).optJSONArray("UserUnlocks") ?: continue
                readUnlocks(JSONObject().put(unlocksKey, unlocks), unlockedMap, hardcoreSet)
            } catch (e: Exception) {
                Timber.w(e, "RetroAchievements: Could not read the unlocks of game $gameId")
            }
        }
    }

    private fun readCachedUnlocks(
        root: JSONObject,
        unlockedMap: MutableMap<Int, Long>,
        hardcoreSet: MutableSet<Int>,
    ) {
        val unlocksObj = root.optJSONObject("unlocks")
        unlocksObj?.keys()?.forEach { k ->
            k.toIntOrNull()?.let { id -> unlockedMap[id] = unlocksObj.getLong(k) }
        }
        val hardcoreArr = root.optJSONArray("hardcore")
        if (hardcoreArr != null) {
            for (i in 0 until hardcoreArr.length()) {
                hardcoreSet.add(hardcoreArr.getInt(i))
            }
        }
    }

    private fun readUnlocks(
        unlockJson: JSONObject,
        unlockedMap: MutableMap<Int, Long>,
        hardcoreSet: MutableSet<Int>,
    ) {
        val unlockArrays = listOf(
            (unlockJson.optJSONArray("Unlocks") ?: unlockJson.optJSONArray("UserUnlocks")) to false,
            unlockJson.optJSONArray("HardcoreUnlocks") to true,
        )
        for ((arr, isHardcoreArray) in unlockArrays) {
            if (arr == null) continue
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i)
                val id = item?.optInt("ID", 0) ?: arr.optInt(i, 0)
                if (id <= 0) continue
                val whenTs = item?.optLong("When", 0L) ?: 0L
                if (id !in unlockedMap || whenTs > 0L) {
                    unlockedMap[id] = whenTs
                }
                if (isHardcoreArray) {
                    hardcoreSet.add(id)
                }
            }
        }
    }

    private fun parseAchievementsJson(
        gameId: Int,
        jsonString: String,
        unlockedMap: Map<Int, Long> = emptyMap(),
        hardcoreSet: Set<Int> = emptySet(),
        statsSnapshot: AchievementStatsSnapshot? = null,
    ): GameAchievementsData? {
        return try {
            val root = JSONObject(jsonString)
            val patchData = root.optJSONObject("PatchData") ?: root
            val gameObj = root.optJSONObject("Game")
            val title = extractGameTitle(root, gameId)
            val iconPath = gameObj?.optString("ImageIcon")?.takeIf { it.isNotBlank() }
                ?: patchData.optString("ImageIcon", root.optString("ImageIcon", ""))
            val badgeIconUrl = if (iconPath.startsWith("http")) {
                iconPath
            } else if (iconPath.isNotBlank()) {
                "https://media.retroachievements.org$iconPath"
            } else {
                ""
            }

            val achievementsList = collectRawAchievementItems(root).mapNotNull { item ->
                parseAchievementItem(item, unlockedMap, hardcoreSet, statsSnapshot)
            }

            if (achievementsList.isEmpty()) {
                return null
            }
            val sorted = achievementsList
                .distinctBy { it.id }
                .mapIndexed { index, achievement -> achievement.copy(displayOrder = index) }
                .sortedByDescending { it.isUnlocked }

            val unlockedCount = sorted.count { it.isUnlocked }
            val unlockedPoints = sorted.filter { it.isUnlocked }.sumOf { it.points }
            val totalPoints = sorted.sumOf { it.points }

            GameAchievementsData(
                gameId = gameId,
                title = title,
                unlockedCount = unlockedCount,
                totalCount = sorted.size,
                unlockedPoints = unlockedPoints,
                totalPoints = totalPoints,
                badgeIconUrl = badgeIconUrl,
                achievements = sorted,
            )
        } catch (e: Exception) {
            Timber.e(e, "RetroAchievements: JSON parsing error")
            null
        }
    }

    private fun formatUnlockDate(unlockedAt: Long): String? =
        try {
            SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(unlockedAt * 1000L))
        } catch (e: Exception) {
            null
        }

    private fun parseAchievementItem(
        item: JSONObject,
        unlockedMap: Map<Int, Long>,
        hardcoreSet: Set<Int>,
        statsSnapshot: AchievementStatsSnapshot? = null,
    ): AchievementDetail? {
        val flags = item.optInt("Flags", 3)
        if (flags != 3 && flags != 0) {
            return null
        }

        val id = item.optInt("ID", item.optInt("Id", item.optString("ID", "0").toIntOrNull() ?: 0))
        if (id == 0 || id >= RetroAchievementsManager.WARNING_ACHIEVEMENT_ID) return null
        val title = item.optString("Title", "Achievement #$id")
        val desc = item.optString("Description", "")
        val points = item.optInt("Points", item.optString("Points", "0").toIntOrNull() ?: 0)
        val badgeName = item.optString("BadgeName", item.optString("Badge", ""))
        val badgeUrl = if (badgeName.isNotBlank()) {
            if (badgeName.startsWith("http")) badgeName else "https://media.retroachievements.org/Badge/$badgeName.png"
        } else {
            ""
        }

        val unlockTimestamp = unlockedMap[id] ?: run {
            val dateEarned = item.optLong("DateEarned", 0L)
            if (dateEarned > 0) dateEarned else null
        }
        val isHardcore = hardcoreSet.contains(id) || item.optInt("HardcoreAchieved", 0) == 1
        val isUnlocked = isHardcore || unlockTimestamp != null || item.optInt("Achieved", 0) == 1
        val formattedDate = unlockTimestamp?.takeIf { it > 0 }?.let { formatUnlockDate(it) }

        val type = item.optString("Type", "").takeIf { it.isNotBlank() && it != "null" }
        val author = item.optString("Author", "").takeIf { it.isNotBlank() && it != "null" }
        val statsPair = statsSnapshot?.items?.get(id)
        val totalPlayers = statsSnapshot?.numPlayers?.takeIf { it > 0 }
        val numAwarded = statsPair?.first
        val numAwardedHardcore = statsPair?.second
        val rawRarity = if (item.has("Rarity") && !item.isNull("Rarity")) {
            item.optDouble("Rarity").takeIf { !it.isNaN() }
        } else null
        val rawRarityHardcore = if (item.has("RarityHardcore") && !item.isNull("RarityHardcore")) {
            item.optDouble("RarityHardcore").takeIf { !it.isNaN() }
        } else null
        val rarity = rawRarity ?: if (numAwarded != null && totalPlayers != null) {
            (numAwarded.toDouble() * 100.0) / totalPlayers.toDouble()
        } else null
        val rarityHardcore = rawRarityHardcore ?: if (numAwardedHardcore != null && totalPlayers != null) {
            (numAwardedHardcore.toDouble() * 100.0) / totalPlayers.toDouble()
        } else null

        return AchievementDetail(
            id = id,
            title = title,
            description = desc,
            points = points,
            badgeUrl = badgeUrl,
            isUnlocked = isUnlocked,
            unlockDate = formattedDate,
            isHardcore = isHardcore,
            type = type,
            author = author,
            rarity = rarity,
            rarityHardcore = rarityHardcore,
            numAwarded = numAwarded,
            numAwardedHardcore = numAwardedHardcore,
            numPlayers = totalPlayers,
        )
    }

    private fun computeRomMd5Hashes(game: Game, uri: android.net.Uri): List<String> {
        val consoleId = RetroAchievementsManager.getConsoleId(game.systemId, game.fileName)
        if (consoleId <= 0) return emptyList()
        AppLoggingManager.ensureNativeLoggingConfigured(context)

        val isArcade = game.systemId.equals("fbneo", ignoreCase = true) ||
            game.systemId.equals("mame2003plus", ignoreCase = true) ||
            game.systemId.equals("arcade", ignoreCase = true)

        val possibleCacheFolders =
            listOf(
                StorageAccessFrameworkProvider.SAF_CACHE_SUBFOLDER,
                LocalStorageProvider.LOCAL_STORAGE_CACHE_SUBFOLDER,
            )
        for (folder in possibleCacheFolders) {
            val cachedFile = GameCacheUtils.findCachedGameFile(folder, context, game)
            if (cachedFile != null &&
                (isArcade || (!cachedFile.name.endsWith(".zip", ignoreCase = true) && !cachedFile.name.endsWith(".7z", ignoreCase = true)))
            ) {
                try {
                    val hash = com.swordfish.libretrodroid.LibretroDroid.generateRetroAchievementsHash(
                        consoleId,
                        cachedFile.absolutePath,
                        null
                    )
                    if (!hash.isNullOrEmpty()) {
                        Timber.d("RetroAchievements: Native hash generated from cached file: $hash for console $consoleId")
                        return listOf(hash)
                    }
                } catch (t: Throwable) {
                    Timber.w(t, "RetroAchievements: Failed to hash cached file")
                }
            }
        }

        val directPath = if (uri.scheme == "file") uri.path ?: "" else if (uri.toString().startsWith("/")) uri.toString() else ""
        if (directPath.isNotEmpty() && File(directPath).exists() &&
            (isArcade || (!directPath.endsWith(".zip", ignoreCase = true) && !directPath.endsWith(".7z", ignoreCase = true)))
        ) {
            try {
                val hash = com.swordfish.libretrodroid.LibretroDroid.generateRetroAchievementsHash(
                    consoleId,
                    directPath,
                    null
                )
                if (!hash.isNullOrEmpty()) {
                    Timber.d("RetroAchievements: Native hash generated from direct file: $hash for console $consoleId")
                    return listOf(hash)
                }
            } catch (t: Throwable) {
                Timber.w(t, "RetroAchievements: Failed to hash direct file")
            }
        }

        LibretroDroidSevenZipBackend.ensureRegistered()
        val archiveFormat = ExternalStorageHelper.getArchiveFormat(context, uri, game.fileName)
        val isSevenZipFile = archiveFormat == ArchiveFormat.SEVEN_ZIP || context.hasSevenZipMagicHeader(uri)

        if (!isArcade) {
            val isZipFile =
                !isSevenZipFile && (
                    game.fileUri.endsWith(".zip", ignoreCase = true) ||
                        game.fileName.endsWith(".zip", ignoreCase = true) ||
                        RetroAchievementsManager.hasZipMagicHeader(context, uri)
                )
            val isZippedDisc = isZipFile && GameCacheUtils.isDiscDescriptorFile(game.fileName)
            val dao = dataFileDao
            if (!isZipFile && !isSevenZipFile && GameCacheUtils.isDiscDescriptorFile(game.fileName) && dao != null) {
                val dataFiles = runCatching { dao.selectDataFilesForGame(game.id) }.getOrDefault(emptyList())
                if (dataFiles.isNotEmpty()) {
                    val vfsHash = generateHashFromDiscWithDataFiles(consoleId, uri, game.fileName, dataFiles)
                    if (!vfsHash.isNullOrEmpty()) {
                        Timber.d("RetroAchievements: Native VFS hash generated for multi-file disc: $vfsHash")
                        return listOf(vfsHash)
                    }
                }
            }
            if ((!isZipFile && !isSevenZipFile) || isZippedDisc) {
                val (fdOpened, fdHash) =
                    RetroAchievementsManager.generateHashFromUriWithStatus(
                        context = context,
                        consoleId = consoleId,
                        uri = uri,
                        fileName = game.fileName,
                    )
                if (!fdHash.isNullOrEmpty()) {
                    Timber.d("RetroAchievements: Native hash generated via FD: $fdHash for console $consoleId")
                    return listOf(fdHash)
                }
                if (fdOpened && !isZippedDisc) {
                    return emptyList()
                }
            }
        }

        val localZipFile = ExternalStorageHelper.resolveUriToFile(uri)?.takeIf { it.isFile }
        val result = mutableListOf<String>()
        try {
            if (!isArcade && isSevenZipFile) {
                if (GameCacheUtils.isDiscDescriptorFile(game.fileName)) {
                    val cacheFolder =
                        if (uri.scheme.equals("file", ignoreCase = true)) {
                            LocalStorageProvider.LOCAL_STORAGE_CACHE_SUBFOLDER
                        } else {
                            StorageAccessFrameworkProvider.SAF_CACHE_SUBFOLDER
                        }
                    val discFile =
                        GameCacheUtils.getOrExtractArchivedGameFiles(
                            folderName = cacheFolder,
                            context = context,
                            game = game,
                            archiveFormat = ArchiveFormat.SEVEN_ZIP,
                            archiveSourceFile = localZipFile,
                            archiveUri = uri,
                        )
                    if (discFile.exists() && discFile.length() > 0) {
                        hashTempRomFile(consoleId, discFile, result)
                    }
                    return result.distinct()
                }
                if (hashSingleRomFromSevenZip(uri, game, consoleId, result)) {
                    return result.distinct()
                }
                return result.distinct()
            }
            if (!isArcade && localZipFile != null &&
                GameCacheUtils.isDiscDescriptorFile(game.fileName) &&
                localZipFile.name.endsWith(".zip", ignoreCase = true)
            ) {
                val discFile =
                    GameCacheUtils.getOrExtractZippedGameFiles(
                        LocalStorageProvider.LOCAL_STORAGE_CACHE_SUBFOLDER,
                        context,
                        game,
                        zipSourceFile = localZipFile,
                    ) {
                        localZipFile.inputStream().toBufferedZipInputStream()
                    }
                if (discFile.exists() && discFile.length() > 0) {
                    hashTempRomFile(consoleId, discFile, result)
                }
                if (result.isNotEmpty()) return result
            }

            if (!isArcade && localZipFile != null && localZipFile.name.endsWith(".zip", ignoreCase = true)) {
                val hashedFromZipFile =
                    hashSingleRomFromLocalZip(localZipFile, game, consoleId, result)
                if (hashedFromZipFile) return result
            }

            context.openUriInputStream(uri)?.use { rawStream ->
                val pushback = PushbackInputStream(rawStream, 4)
                val header = ByteArray(4)
                val headerLen = pushback.read(header)
                if (headerLen > 0) {
                    pushback.unread(header, 0, headerLen)
                }
                val hasZipMagic = RetroAchievementsManager.isZipMagicBytes(header, headerLen)

                val isZip = hasZipMagic ||
                    game.fileUri.endsWith(".zip", ignoreCase = true) ||
                    game.fileName.endsWith(".zip", ignoreCase = true)

                if (isArcade) {
                    val baseZipName = if (game.fileName.endsWith(".zip", ignoreCase = true)) {
                        game.fileName
                    } else {
                        "${game.fileName}.zip"
                    }
                    val tempDir = File(context.cacheDir, "ra_arcade_${System.nanoTime()}").apply { mkdirs() }
                    val tempArcadeFile = File(tempDir, File(baseZipName).name)
                    try {
                        FileOutputStream(tempArcadeFile).buffered().use { out ->
                            pushback.copyTo(out)
                        }
                        if (tempArcadeFile.length() > 0) {
                            val fileHash = com.swordfish.libretrodroid.LibretroDroid.generateRetroAchievementsHash(
                                consoleId,
                                tempArcadeFile.absolutePath,
                                null
                            )
                            if (!fileHash.isNullOrEmpty()) {
                                Timber.d("RetroAchievements: Native hash generated for arcade zip: $fileHash for console $consoleId")
                                result.add(fileHash)
                            }
                        }
                    } catch (t: Throwable) {
                        Timber.w(t, "RetroAchievements: Failed to hash arcade zip")
                    } finally {
                        runCatching { tempDir.deleteRecursively() }
                    }
                } else if (isZip && GameCacheUtils.isDiscDescriptorFile(game.fileName)) {
                    val isLocal = ExternalStorageHelper.resolveUriToFile(uri) != null
                    val cacheFolder =
                        if (isLocal) {
                            LocalStorageProvider.LOCAL_STORAGE_CACHE_SUBFOLDER
                        } else {
                            StorageAccessFrameworkProvider.SAF_CACHE_SUBFOLDER
                        }
                    val discFile =
                        GameCacheUtils.getOrExtractZippedGameFiles(
                            cacheFolder,
                            context,
                            game,
                            zipSourceFile = localZipFile,
                        ) {
                            pushback.toBufferedZipInputStream()
                        }
                    if (discFile.exists() && discFile.length() > 0) {
                        hashTempRomFile(consoleId, discFile, result)
                    }
                } else if (isZip) {
                    var exactTempFile: File? = null
                    var fallbackTempFile: File? = null
                    try {
                        val romExtensions = archiveRomExtensions(consoleId)
                        ZipInputStream(pushback).use { zip ->
                            var entry = zip.nextEntry
                            while (entry != null) {
                                val entryName = entry.name
                                val isMacOsMeta = entry.isDirectory ||
                                    entryName.startsWith("__MACOSX/", ignoreCase = true) ||
                                    entryName.contains("/__MACOSX/", ignoreCase = true) ||
                                    entryName.substringAfterLast('/').startsWith("._")
                                if (!isMacOsMeta) {
                                    val isExactMatch = entryName.equals(game.fileName, ignoreCase = true) ||
                                        entryName.substringAfterLast('/').equals(game.fileName, ignoreCase = true)
                                    val ext = entryName.substringAfterLast('.', "").lowercase()
                                    val suffix = if (ext.isNotEmpty()) ".$ext" else ".${game.systemId}"

                                    if (isExactMatch) {
                                        val tmp = File.createTempFile("ra_rom_", suffix, context.cacheDir)
                                        FileOutputStream(tmp).buffered().use { out -> zip.copyTo(out) }
                                        exactTempFile = tmp
                                        fallbackTempFile?.delete()
                                        fallbackTempFile = null
                                        break
                                    } else if (fallbackTempFile == null && ext in romExtensions) {
                                        val tmp = File.createTempFile("ra_rom_", suffix, context.cacheDir)
                                        FileOutputStream(tmp).buffered().use { out -> zip.copyTo(out) }
                                        fallbackTempFile = tmp
                                    }
                                }
                                entry = zip.nextEntry
                            }
                        }

                        val targetFile = exactTempFile ?: fallbackTempFile
                        if (targetFile != null && targetFile.length() > 0) {
                            hashTempRomFile(consoleId, targetFile, result)
                        }
                    } finally {
                        runCatching { exactTempFile?.delete() }
                        runCatching { fallbackTempFile?.delete() }
                    }
                } else {
                    val extension = if (game.fileName.contains('.')) {
                        "." + game.fileName.substringAfterLast('.')
                    } else {
                        ".${game.systemId}"
                    }
                    val tempRomFile = File.createTempFile("ra_rom_", extension, context.cacheDir)
                    try {
                        FileOutputStream(tempRomFile).buffered().use { out ->
                            pushback.copyTo(out)
                        }
                        if (tempRomFile.length() > 0) {
                            hashTempRomFile(consoleId, tempRomFile, result)
                        }
                    } finally {
                        runCatching { tempRomFile.delete() }
                    }
                }
            }
        } catch (t: Throwable) {
            Timber.w(t, "RetroAchievements: Failed to read ROM stream for hashing")
        }

        return result.distinct()
    }

    private fun generateHashFromDiscWithDataFiles(
        consoleId: Int,
        primaryUri: android.net.Uri,
        primaryFileName: String,
        dataFiles: List<com.swordfish.lemuroid.lib.library.db.entity.DataFile>,
    ): String? {
        val openedDescriptors = mutableListOf<Pair<String, android.os.ParcelFileDescriptor>>()
        return try {
            val primaryPfd = context.contentResolver.openFileDescriptor(primaryUri, "r") ?: return null
            openedDescriptors.add("${StorageAccessFrameworkProvider.VIRTUAL_FILE_PATH}/$primaryFileName" to primaryPfd)

            for (dataFile in dataFiles) {
                val companionUri = android.net.Uri.parse(dataFile.fileUri)
                val companionPfd = context.contentResolver.openFileDescriptor(companionUri, "r") ?: continue
                openedDescriptors.add("${StorageAccessFrameworkProvider.VIRTUAL_FILE_PATH}/${dataFile.fileName}" to companionPfd)
            }

            val detached =
                openedDescriptors.map { (path, pfd) ->
                    DetachedVirtualFile(path, pfd.detachFd())
                }
            openedDescriptors.clear()

            LibretroDroid.generateRetroAchievementsHashFromVirtualFiles(consoleId, detached)
                ?.takeIf { it.isNotEmpty() }
        } catch (t: Throwable) {
            Timber.w(t, "RetroAchievements: Failed to hash multi-file SAF disc: $primaryFileName")
            null
        } finally {
            openedDescriptors.forEach { (_, pfd) -> runCatching { pfd.close() } }
        }
    }

    private fun hashSingleRomFromSevenZip(
        archiveUri: android.net.Uri,
        game: Game,
        consoleId: Int,
        result: MutableList<String>,
    ): Boolean {
        val romExtensions =
            archiveRomExtensions(consoleId) + setOf("cso", "pbp")
        var tempFile: File? = null
        return runCatching {
            val entries = LibretroDroidSevenZipBackend.listEntriesForUri(context, archiveUri).orEmpty()
            var selectedEntry: ArchiveDirectoryEntry? = null
            for (entry in entries) {
                val entryName = entry.name
                val isMacOsMeta =
                    entry.isDirectory ||
                        entryName.startsWith("__MACOSX/", ignoreCase = true) ||
                        entryName.contains("/__MACOSX/", ignoreCase = true) ||
                        entryName.substringAfterLast('/').startsWith("._")
                if (isMacOsMeta) continue

                if (entry.matchesEntryName(game.fileName)) {
                    selectedEntry = entry
                    break
                }
                val ext = entryName.substringAfterLast('.', "").lowercase()
                if (ext in romExtensions && (selectedEntry == null || entry.size > selectedEntry.size)) {
                    selectedEntry = entry
                }
            }

            val target = selectedEntry ?: return@runCatching false
            val ext = target.name.substringAfterLast('.', "").lowercase()
            val isLargeOrDiscEntry =
                target.matchesEntryName(game.fileName) &&
                    (target.size >= 32L * 1024L * 1024L || ext in setOf("chd", "cdi", "iso", "cso", "pbp"))
            if (isLargeOrDiscEntry) {
                val localFile = ExternalStorageHelper.resolveUriToFile(archiveUri)?.takeIf { it.isFile }
                val cacheFolder =
                    if (archiveUri.scheme.equals("file", ignoreCase = true)) {
                        LocalStorageProvider.LOCAL_STORAGE_CACHE_SUBFOLDER
                    } else {
                        StorageAccessFrameworkProvider.SAF_CACHE_SUBFOLDER
                    }
                val cachedTarget =
                    GameCacheUtils.getOrExtractArchivedGameFiles(
                        folderName = cacheFolder,
                        context = context,
                        game = game,
                        archiveFormat = ArchiveFormat.SEVEN_ZIP,
                        archiveSourceFile = localFile,
                        archiveUri = archiveUri,
                    )
                if (cachedTarget.exists() && cachedTarget.length() > 0L) {
                    hashTempRomFile(consoleId, cachedTarget, result)
                }
                return@runCatching result.isNotEmpty()
            }

            val suffix = if (ext.isNotEmpty()) ".$ext" else ".${game.systemId}"
            tempFile = File.createTempFile("ra_rom_", suffix, context.cacheDir)
            val extracted =
                LibretroDroidSevenZipBackend.extractEntryForUri(
                    context = context,
                    uri = archiveUri,
                    entryName = target.name,
                    destFile = tempFile!!,
                )
            if (extracted && tempFile!!.exists() && tempFile!!.length() > 0L) {
                hashTempRomFile(consoleId, tempFile!!, result)
            }
            result.isNotEmpty()
        }.also {
            runCatching { tempFile?.delete() }
        }.getOrDefault(false)
    }

    private fun hashSingleRomFromLocalZip(
        localZipFile: File,
        game: Game,
        consoleId: Int,
        result: MutableList<String>,
    ): Boolean {
        val romExtensions = archiveRomExtensions(consoleId)
        var tempFile: File? = null
        return runCatching {
            ZipFile(localZipFile).use { zip ->
                var selectedEntry: java.util.zip.ZipEntry? = null
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    val entryName = entry.name
                    val isMacOsMeta =
                        entry.isDirectory ||
                            entryName.startsWith("__MACOSX/", ignoreCase = true) ||
                            entryName.contains("/__MACOSX/", ignoreCase = true) ||
                            entryName.substringAfterLast('/').startsWith("._")
                    if (isMacOsMeta) continue

                    val isExactMatch =
                        entryName.equals(game.fileName, ignoreCase = true) ||
                            entryName.substringAfterLast('/').equals(game.fileName, ignoreCase = true)
                    if (isExactMatch) {
                        selectedEntry = entry
                        break
                    }

                    val ext = entryName.substringAfterLast('.', "").lowercase()
                    if (selectedEntry == null && ext in romExtensions) {
                        selectedEntry = entry
                    }
                }

                val target = selectedEntry ?: return@use false
                val ext = target.name.substringAfterLast('.', "").lowercase()
                val suffix = if (ext.isNotEmpty()) ".$ext" else ".${game.systemId}"
                tempFile = File.createTempFile("ra_rom_", suffix, context.cacheDir)
                zip.getInputStream(target).writeToFile(tempFile!!)
                if (tempFile!!.length() > 0) {
                    hashTempRomFile(consoleId, tempFile!!, result)
                }
                result.isNotEmpty()
            }
        }.also {
            runCatching { tempFile?.delete() }
        }.getOrDefault(false)
    }

    private fun hashTempRomFile(
        consoleId: Int,
        tempRomFile: File,
        result: MutableList<String>,
    ) {
        try {
            val fileHash = com.swordfish.libretrodroid.LibretroDroid.generateRetroAchievementsHash(
                consoleId,
                tempRomFile.absolutePath,
                null
            )
            if (!fileHash.isNullOrEmpty()) {
                Timber.d("RetroAchievements: Native hash generated via temp file: $fileHash for console $consoleId")
                result.add(fileHash)
                return
            }
        } catch (t: Throwable) {
            Timber.w(t, "RetroAchievements: Failed to hash via temp file")
        }

        if (tempRomFile.length() <= MAX_BUFFER_HASH_BYTES) {
            try {
                val romBytes = tempRomFile.readBytes()
                val bufferHash = com.swordfish.libretrodroid.LibretroDroid.generateRetroAchievementsHash(
                    consoleId,
                    "",
                    romBytes
                )
                if (!bufferHash.isNullOrEmpty()) {
                    result.add(bufferHash)
                }
            } catch (t: Throwable) {
                Timber.w(t, "RetroAchievements: Failed to hash via buffer")
            }
        }
    }

    private fun resolveStatsKey(forceRefresh: Boolean = false): String? {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            val cached = prefs.cachedSyncValue
            val stamp = prefs.cachedSyncStamp
            if (cached.isNotBlank() && now - stamp < KEY_CACHE_TTL_MS) {
                return cached
            }
        }
        for (configUrl in STATS_CONFIG_URLS) {
            val resolvedKey =
                runCatching {
                    val req =
                        Request.Builder()
                            .url(configUrl)
                            .header("User-Agent", "AlphaLemuroid")
                            .get()
                            .build()
                    statsClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use null
                        val body = resp.body?.string() ?: return@use null
                        val obj = JSONObject(body)
                        obj.optString("v")
                            .ifBlank { obj.optString("key") }
                            .trim()
                            .takeIf { it.isNotEmpty() }
                    }
                }.getOrNull()
            if (resolvedKey != null) {
                prefs.cachedSyncValue = resolvedKey
                prefs.cachedSyncStamp = now
                return resolvedKey
            }
        }
        return null
    }

    private fun fetchGameStats(gameId: Int): AchievementStatsSnapshot? {
        if (gameId <= 0 || gameId >= RetroAchievementsManager.UNSUPPORTED_GAME_ID_OFFSET) {
            return null
        }
        val cached = readCachedStatsFromDisk(gameId)
        val now = System.currentTimeMillis()
        if (cached != null && now - cached.fetchedAt < STATS_CACHE_TTL_MS) {
            return cached
        }

        var apiKey = resolveStatsKey(forceRefresh = false) ?: return cached
        for (attempt in 0..1) {
            try {
                val url = "https://retroachievements.org/API/API_GetGameExtended.php?i=$gameId&y=$apiKey"
                val req = Request.Builder().url(url).get().build()
                statsClient.newCall(req).execute().use { resp ->
                    if ((resp.code == 401 || resp.code == 403) && attempt == 0) {
                        prefs.clearCachedSyncValue()
                        apiKey = resolveStatsKey(forceRefresh = true) ?: return cached
                        return@use
                    }
                    if (!resp.isSuccessful) return cached
                    val body = resp.body?.string()?.trim() ?: return cached
                    if (!body.startsWith("{")) return cached
                    val json = JSONObject(body)
                    val totalPlayers = json.optInt("NumDistinctPlayers", 0)
                        .takeIf { it > 0 }
                        ?: json.optInt("NumDistinctPlayersCasual", 0)
                    if (totalPlayers <= 0) return cached

                    val achObj = json.optJSONObject("Achievements") ?: return cached
                    val items = mutableMapOf<Int, Pair<Int, Int>>()
                    val keys = achObj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val entry = achObj.optJSONObject(key) ?: continue
                        val achId = entry.optInt("ID", key.toIntOrNull() ?: 0)
                        if (achId <= 0) continue
                        val awarded = entry.optInt("NumAwarded", 0)
                        val awardedHardcore = entry.optInt("NumAwardedHardcore", 0)
                        items[achId] = awarded to awardedHardcore
                    }
                    return AchievementStatsSnapshot(totalPlayers, now, items)
                }
            } catch (e: Exception) {
                Timber.w(e, "RetroAchievements: Failed to fetch extended stats for $gameId")
                return cached
            }
        }
        return cached
    }

    private fun readCachedStatsFromDisk(gameId: Int): AchievementStatsSnapshot? {
        return runCatching {
            val file = getCacheFile(gameId)
            if (!file.exists() || file.length() == 0L) return null
            val root = JSONObject(file.readText())
            parseStatsJson(root.optJSONObject("stats"))
        }.getOrNull()
    }

    private fun parseStatsJson(statsObj: JSONObject?): AchievementStatsSnapshot? {
        if (statsObj == null) return null
        val players = statsObj.optInt("players", 0)
        if (players <= 0) return null
        val fetchedAt = statsObj.optLong("fetchedAt", 0L)
        val itemsObj = statsObj.optJSONObject("items") ?: return null
        val items = mutableMapOf<Int, Pair<Int, Int>>()
        val keys = itemsObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val id = k.toIntOrNull() ?: continue
            val pairArr = itemsObj.optJSONArray(k) ?: continue
            if (pairArr.length() >= 2) {
                items[id] = pairArr.optInt(0, 0) to pairArr.optInt(1, 0)
            }
        }
        return AchievementStatsSnapshot(players, fetchedAt, items)
    }

    private fun getCacheFile(gameId: Int): File {
        val dir = File(context.cacheDir, RetroAchievementsManager.DETAILS_CACHE_DIRECTORY)
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "game_$gameId.json")
    }

    private fun saveToDiskCache(
        gameId: Int,
        patchJson: String,
        unlockedMap: Map<Int, Long>,
        hardcoreSet: Set<Int>,
        statsSnapshot: AchievementStatsSnapshot? = null,
    ) {
        try {
            val cacheObj = JSONObject()
            cacheObj.put("patch", patchJson)
            val unlocksObj = JSONObject()
            unlockedMap.forEach { (id, ts) -> unlocksObj.put(id.toString(), ts) }
            cacheObj.put("unlocks", unlocksObj)
            val hardcoreArr = JSONArray()
            hardcoreSet.forEach { hardcoreArr.put(it) }
            cacheObj.put("hardcore", hardcoreArr)
            if (statsSnapshot != null) {
                val statsObj = JSONObject()
                statsObj.put("players", statsSnapshot.numPlayers)
                statsObj.put("fetchedAt", statsSnapshot.fetchedAt)
                val itemsObj = JSONObject()
                statsSnapshot.items.forEach { (id, pair) ->
                    itemsObj.put(id.toString(), JSONArray().put(pair.first).put(pair.second))
                }
                statsObj.put("items", itemsObj)
                cacheObj.put("stats", statsObj)
            }
            getCacheFile(gameId).writeText(cacheObj.toString())
        } catch (e: Exception) {
            Timber.w(e, "RetroAchievements: Failed to write disk cache for $gameId")
        }
    }

    private fun loadFromDiskCache(gameId: Int): GameAchievementsData? {
        return try {
            val file = getCacheFile(gameId)
            if (file.exists() && file.length() > 0) {
                val content = file.readText()
                if (content.startsWith("{") && content.contains("\"patch\"")) {
                    val root = JSONObject(content)
                    val patchJson = root.getString("patch")
                    val unlockedMap = mutableMapOf<Int, Long>()
                    val hardcoreSet = mutableSetOf<Int>()
                    readCachedUnlocks(root, unlockedMap, hardcoreSet)
                    val statsSnapshot = parseStatsJson(root.optJSONObject("stats"))
                    parseAchievementsJson(gameId, patchJson, unlockedMap, hardcoreSet, statsSnapshot)
                } else {
                    parseAchievementsJson(gameId, content)
                }
            } else null
        } catch (e: Exception) {
            Timber.w(e, "RetroAchievements: Failed to read disk cache for $gameId")
            null
        }
    }
}
