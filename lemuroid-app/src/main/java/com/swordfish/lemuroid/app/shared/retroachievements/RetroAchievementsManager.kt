package com.swordfish.lemuroid.app.shared.retroachievements

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.documentfile.provider.DocumentFile
import com.swordfish.lemuroid.BuildConfig
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.common.kotlin.hasSevenZipMagicHeader
import com.swordfish.lemuroid.common.kotlin.openUriInputStream
import com.swordfish.lemuroid.lib.logging.AppLoggingManager
import com.swordfish.libretrodroid.LibretroDroid
import com.swordfish.libretrodroid.RetroAchievementsListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicLong

data class AchievementUnlockNotification(
    val id: Int,
    val title: String,
    val description: String,
    val points: Int,
    val badgeUrl: String,
)

data class AchievementBannerNotification(
    val category: String,
    val categoryResId: Int = 0,
    val title: String,
    val subtitle: String,
    val badgeUrl: String,
    val badgeLabel: String,
)

data class AchievementProgressNotification(
    val id: Int,
    val title: String,
    val progress: String,
    val percent: Float,
)

object RetroAchievementsManager : RetroAchievementsListener {
    internal const val WARNING_ACHIEVEMENT_ID = 101_000_001
    internal const val DETAILS_CACHE_DIRECTORY = "retroachievements"
    internal const val UNSUPPORTED_GAME_ID_OFFSET = 1_000_000_000
    internal const val GAMECUBE_CONSOLE_ID = 16
    internal const val WII_CONSOLE_ID = 19
    private const val DOS_CONSOLE_ID = 26
    private const val NINTENDO_3DS_CONSOLE_ID = 62
    private const val PS2_CONSOLE_ID = 21

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private const val SERVER_CLIENT_ERROR = -1
    private const val SERVER_RETRYABLE_CLIENT_ERROR = -2
    private const val SERVER_OK = 200
    private const val SERVER_ERROR = 500
    private const val SERVER_URL = "https://retroachievements.org/dorequest.php"
    private const val REQUEST_LOGIN = "login2"
    private const val REQUEST_ACHIEVEMENT_SETS = "achievementsets"
    private const val REQUEST_START_SESSION = "startsession"
    private const val REQUEST_UNLOCKS = "unlocks"
    private const val REQUEST_AWARD = "awardachievement"
    private const val REQUEST_PING = "ping"
    private const val SESSION_START_RETRY_DELAY_MS = 1000L
    private val RETRYABLE_STATUS_CODES = setOf(401, 403, 408, 429)
    private val UNKNOWN_ACHIEVEMENT_STATUS_CODES = setOf(404, 422)
    private const val HARDCORE_BLOCKED_DESCRIPTION = "Hardcore unlocks cannot be earned"
    internal val USER_AGENT =
        "AlphaLemuroid/${BuildConfig.VERSION_NAME.substringBefore('-')} (Android ${Build.VERSION.RELEASE})"

    private val okHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", USER_AGENT)
                .build()
            chain.proceed(request)
        }
        .build()

    private val _unlockEvents = MutableSharedFlow<AchievementUnlockNotification>(extraBufferCapacity = 64)
    val unlockEvents = _unlockEvents.asSharedFlow()

    private val _bannerEvents = MutableSharedFlow<AchievementBannerNotification>(extraBufferCapacity = 64)
    val bannerEvents = _bannerEvents.asSharedFlow()

    private val _bannerState = MutableStateFlow<AchievementBannerNotification?>(null)
    val bannerFlow: StateFlow<AchievementBannerNotification?> = _bannerState.asStateFlow()

    fun showBanner(banner: AchievementBannerNotification) {
        _bannerState.value = banner
        _bannerEvents.tryEmit(banner)
    }

    fun dismissBanner(banner: AchievementBannerNotification) {
        if (_bannerState.value == banner) {
            _bannerState.value = null
        }
    }

    private val _progressEvents = MutableSharedFlow<AchievementProgressNotification>(extraBufferCapacity = 64)
    val progressEvents = _progressEvents.asSharedFlow()

    private val _statusMessages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val statusMessages = _statusMessages.asSharedFlow()

    sealed interface LoginResult {
        data class Success(val username: String) : LoginResult
        data class Failure(val error: String) : LoginResult
    }

    private val _loginEvents = MutableSharedFlow<LoginResult>(extraBufferCapacity = 8)
    val loginEvents = _loginEvents.asSharedFlow()

    private val JAGUAR_CD_EXTENSIONS = setOf("cue", "cdi", "chd")
    private val DOLPHIN_UNHASHABLE_EXTENSIONS = setOf("wia", "tgc", "dol", "elf")
    private val PS2_UNHASHABLE_EXTENSIONS = setOf("cso", "zso", "elf")
    private val CONSOLE_IDS_WITHOUT_SETS = setOf(DOS_CONSOLE_ID, NINTENDO_3DS_CONSOLE_ID)

    private var appContext: Context? = null
    private var activePreferences: RetroAchievementsPreferences? = null
    private var activeLoadJob: Job? = null
    private val sessionGeneration = AtomicLong(0L)
    private var currentGameKeys = listOf<String>()
    private var currentGameHashKeys = listOf<String>()
    private var currentGameHash: String = ""
    private var currentGamePath: String = ""
    private var currentConsoleId: Int = 0

    @Volatile
    private var isCasualSession: Boolean = false

    @Volatile
    private var isOfflineSession: Boolean = false

    @Volatile
    private var isCompletionShown: Boolean = false
    private val waitingUnlocksMutex = Mutex()

    private data class ServerAnswer(
        val statusCode: Int,
        val body: String,
    )
    private var currentGameFileStamp: String? = null
    private var cachedBannerShown: Boolean = false
    private var cachedSummary: CachedGameSummary? = null

    fun initialize(context: Context) {
        appContext = context.applicationContext
        activePreferences = RetroAchievementsPreferences(context.applicationContext)
    }

    fun shutdownSession() {
        sessionGeneration.incrementAndGet()
        activeLoadJob?.cancel()
        activeLoadJob = null
        currentGameKeys = emptyList()
        currentGameHashKeys = emptyList()
        currentGameHash = ""
        isCasualSession = false
        isOfflineSession = false
        isCompletionShown = false
        cachedBannerShown = false
        cachedSummary = null
        _bannerState.value = null
        runCatching {
            LibretroDroid.initRetroAchievements("", "", false, null)
        }
    }

    fun login(context: Context, username: String, passwordOrToken: String, isPassword: Boolean) {
        appContext = context.applicationContext
        scope.launch(Dispatchers.IO) {
            AppLoggingManager.ensureNativeLoggingConfigured(context)
            val prefs = activePreferences ?: RetroAchievementsPreferences(context.applicationContext).also { activePreferences = it }
            LibretroDroid.initRetroAchievements(
                username,
                if (!isPassword) passwordOrToken else "",
                prefs.hardcore,
                this@RetroAchievementsManager,
            )
            LibretroDroid.loginRetroAchievements(username, passwordOrToken, isPassword)
        }
    }

    fun logout(context: Context? = null) {
        val targetContext = context?.applicationContext ?: appContext
        if (targetContext != null) {
            val prefs = RetroAchievementsPreferences(targetContext)
            RetroAchievementsOfflineStore(targetContext).clearSavedGames()
            File(targetContext.cacheDir, DETAILS_CACHE_DIRECTORY).deleteRecursively()
            prefs.username = ""
            prefs.token = ""
        }
        activePreferences?.let {
            it.username = ""
            it.token = ""
        }
        shutdownSession()
        val msg = (context ?: appContext)?.getString(R.string.ra_toast_logged_out) ?: "Logged out"
        _statusMessages.tryEmit(msg)
    }

    fun onGameStart(
        context: Context,
        systemId: String,
        gameTitle: String = "",
        gameFileName: String = "",
        gamePath: String = "",
        gameUri: String = "",
    ) {
        appContext = context.applicationContext
        val prefs = RetroAchievementsPreferences(context.applicationContext).also { activePreferences = it }
        if (!prefs.enabled || prefs.username.isBlank() || prefs.token.isBlank()) {
            Timber.i("RetroAchievements disabled or not logged in; shutting down active session.")
            shutdownSession()
            return
        }

        sendWaitingUnlocks(context)
        activeLoadJob?.cancel()
        val loadGeneration = sessionGeneration.incrementAndGet()
        currentGameKeys = listOf(gameFileName, gameTitle, gamePath).filter { it.isNotEmpty() }.distinct()
        currentGameHashKeys =
            listOfNotNull(
                gameUri.takeIf { it.isNotEmpty() }?.let { "$systemId|$it" },
                gamePath.takeIf { it.isNotEmpty() && !it.startsWith("/virtual/") }?.let { "$systemId|$it" },
                gameUri.takeIf { it.isNotEmpty() },
                gamePath.takeIf { it.isNotEmpty() && !it.startsWith("/virtual/") },
            ).distinct()
        currentGameHash = ""
        isCasualSession = false
        isOfflineSession = false
        isCompletionShown = false
        cachedBannerShown = false
        cachedSummary = null
        _bannerState.value = null

        activeLoadJob = scope.launch(Dispatchers.IO) {
            AppLoggingManager.ensureNativeLoggingConfigured(context)
            val consoleId = getConsoleId(systemId, gameFileName.ifEmpty { gamePath })
            if (consoleId == 0) {
                Timber.w("No RetroAchievements console ID mapping for system: $systemId")
                return@launch
            }

            val fileStamp = getFileStamp(context, gameUri.ifEmpty { gamePath })
            var resolvedHash =
                currentGameHashKeys.firstNotNullOfOrNull { key ->
                    prefs.getCachedGameHash(key, fileStamp)
                } ?: ""

            val isArcade = systemId.equals("fbneo", ignoreCase = true) ||
                systemId.equals("mame2003plus", ignoreCase = true) ||
                systemId.equals("arcade", ignoreCase = true)

            if (resolvedHash.isEmpty() && gamePath.isNotEmpty()) {
                val isVirtualPath = gamePath.startsWith("/virtual/")
                val localFile = if (isVirtualPath) null else java.io.File(gamePath)
                val isNonArchiveOrArcade =
                    isArcade ||
                        (!gamePath.endsWith(".zip", ignoreCase = true) && !gamePath.endsWith(".7z", ignoreCase = true))
                if ((isVirtualPath || (localFile != null && localFile.exists() && localFile.isFile)) &&
                    isNonArchiveOrArcade
                ) {
                    resolvedHash =
                        runCatching {
                            LibretroDroid.generateRetroAchievementsHash(consoleId, gamePath, null)
                        }.onFailure {
                            Timber.w(it, "RetroAchievements: Failed to hash gamePath: $gamePath")
                        }.getOrNull().orEmpty()
                }
            }

            if (resolvedHash.isEmpty() && gameUri.isNotEmpty()) {
                val parsedUri = Uri.parse(gameUri)
                val isArchiveSource =
                    gameFileName.endsWith(".zip", ignoreCase = true) ||
                        gameUri.endsWith(".zip", ignoreCase = true) ||
                        gameFileName.endsWith(".7z", ignoreCase = true) ||
                        gameUri.endsWith(".7z", ignoreCase = true) ||
                        hasZipMagicHeader(context, parsedUri) ||
                        context.hasSevenZipMagicHeader(parsedUri)
                if (!isArchiveSource) {
                    resolvedHash = generateHashFromUri(
                        context = context,
                        consoleId = consoleId,
                        uri = parsedUri,
                        fileName = gameFileName,
                    )
                }
            }
            ensureActive()
            if (sessionGeneration.get() != loadGeneration) {
                Timber.i("RetroAchievements session superseded before core load; aborting init.")
                return@launch
            }

            val latestPrefs = RetroAchievementsPreferences(context.applicationContext).also { activePreferences = it }
            if (!latestPrefs.enabled || latestPrefs.username.isBlank() || latestPrefs.token.isBlank()) {
                Timber.i("RetroAchievements disabled before core load; aborting init.")
                shutdownSession()
                return@launch
            }

            currentGameHash = resolvedHash
            currentGamePath = gamePath
            currentConsoleId = consoleId
            isCasualSession = !latestPrefs.hardcore
            currentGameFileStamp = fileStamp

            Timber.i("Initializing RetroAchievements for user: ${latestPrefs.username}, hardcore: ${latestPrefs.hardcore}, consoleId: $consoleId")
            LibretroDroid.initRetroAchievements(
                latestPrefs.username,
                latestPrefs.token,
                latestPrefs.hardcore,
                this@RetroAchievementsManager,
            )

            LibretroDroid.loadRetroAchievementsGame(
                consoleId,
                resolvedHash,
                gamePath,
            )
        }
    }

    internal fun isZipMagicBytes(
        header: ByteArray,
        length: Int,
    ): Boolean {
        return length == 4 &&
            header[0] == 0x50.toByte() &&
            header[1] == 0x4B.toByte() &&
            header[2] == 0x03.toByte() &&
            header[3] == 0x04.toByte()
    }

    internal fun hasZipMagicHeader(
        context: Context,
        uri: Uri,
    ): Boolean {
        return runCatching {
            context.openUriInputStream(uri)?.use { stream ->
                val header = ByteArray(4)
                val read = stream.read(header)
                isZipMagicBytes(header, read)
            } ?: false
        }.getOrDefault(false)
    }

    fun generateHashFromUri(
        context: Context,
        consoleId: Int,
        uri: Uri,
        fileName: String,
    ): String = generateHashFromUriWithStatus(context, consoleId, uri, fileName).second.orEmpty()

    fun generateHashFromUriWithStatus(
        context: Context,
        consoleId: Int,
        uri: Uri,
        fileName: String,
    ): Pair<Boolean, String?> {
        if (consoleId <= 0 || fileName.isEmpty()) return Pair(false, null)
        AppLoggingManager.ensureNativeLoggingConfigured(context)
        return try {
            val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return Pair(false, null)
            pfd.use { descriptor ->
                val hash = LibretroDroid.generateRetroAchievementsHashFromFd(
                    consoleId,
                    descriptor.fd,
                    fileName,
                )
                Pair(true, hash?.takeIf { it.isNotEmpty() })
            }
        } catch (t: Throwable) {
            Timber.w(t, "RetroAchievements: Failed to hash URI via FD: $fileName")
            Pair(false, null)
        }
    }

    internal fun getFileStamp(
        context: Context,
        source: String,
    ): String? {
        if (source.isEmpty() || source.startsWith("/virtual/")) return null
        return runCatching {
            val uri = Uri.parse(source)
            val (size, modifiedAt) =
                if (uri.scheme.equals(ContentResolver.SCHEME_CONTENT, ignoreCase = true)) {
                    val document = DocumentFile.fromSingleUri(context, uri) ?: return null
                    document.length() to document.lastModified()
                } else {
                    val file = File(if (source.startsWith("/")) source else uri.path.orEmpty())
                    file.length() to file.lastModified()
                }
            "$size:$modifiedAt".takeIf { size > 0L }
        }.getOrNull()
    }

    fun isSystemSupported(systemId: String): Boolean = getConsoleId(systemId) > 0

    fun hasAchievementSets(systemId: String): Boolean = getConsoleId(systemId) !in CONSOLE_IDS_WITHOUT_SETS

    fun getConsoleId(systemId: String, fileName: String? = null): Int = when (systemId.lowercase()) {
        "nes" -> 7
        "snes" -> 3
        "gb" -> 4
        "gbc" -> 6
        "gba" -> 5
        "n64" -> 2
        "nds" -> 18
        "md", "genesis" -> 1
        "sms" -> 11
        "gg" -> 15
        "psx" -> 12
        "ps2" -> {
            val ext = fileName?.substringAfterLast('.', "")?.lowercase().orEmpty()
            if (ext in PS2_UNHASHABLE_EXTENSIONS) 0 else PS2_CONSOLE_ID
        }
        "psp" -> 41
        "atari2600" -> 25
        "atari5200" -> 0
        "atari7800" -> 51
        "atari800", "atari8bit" -> 0
        "lynx" -> 13
        "pce" -> 8
        "pcecd" -> 76
        "fbneo", "mame2003plus", "arcade" -> 27
        "scd", "segacd" -> 9
        "ngp", "ngpc", "ngc" -> 14
        "ws", "wsc" -> 53
        "dos" -> DOS_CONSOLE_ID
        "msx", "msx2" -> 29
        "3ds" -> NINTENDO_3DS_CONSOLE_ID
        "32x" -> 10
        "sg1000" -> 33
        "sgx" -> 8
        "vb" -> 28
        "pokemini" -> 24
        "vectrex" -> 46
        "dreamcast" -> 40
        "saturn" -> 39
        "coleco", "colecovision" -> 44
        "3do" -> 43
        "atarijaguar", "jaguar" -> {
            val ext = fileName?.substringAfterLast('.', "")?.lowercase().orEmpty()
            if (ext in JAGUAR_CD_EXTENSIONS) 77 else 17
        }
        "gc", "wii" -> {
            val ext = fileName?.substringAfterLast('.', "")?.lowercase().orEmpty()
            when {
                ext in DOLPHIN_UNHASHABLE_EXTENSIONS -> 0
                systemId.equals("wii", ignoreCase = true) -> WII_CONSOLE_ID
                else -> GAMECUBE_CONSOLE_ID
            }
        }
        else -> 0
    }

    override fun onLoginSuccess(username: String, token: String) {
        Timber.i("RetroAchievements logged in successfully as $username")
        val prefs = (appContext?.let { RetroAchievementsPreferences(it) }) ?: activePreferences
        prefs?.let {
            it.username = username
            if (token.isNotEmpty()) {
                it.token = token
            }
        }
        val msg = appContext?.getString(R.string.ra_toast_logged_in_as, username) ?: "Logged in as $username"
        _loginEvents.tryEmit(LoginResult.Success(username))
        _statusMessages.tryEmit(msg)
    }

    override fun onLoginFailure(error: String) {
        Timber.e("RetroAchievements login failed: $error")
        val msg = appContext?.getString(R.string.ra_toast_login_failed, error) ?: "RA Login Failed: $error"
        _loginEvents.tryEmit(LoginResult.Failure(error))
        _statusMessages.tryEmit(msg)
    }

    private fun isDisabledAndShutdown(): Boolean {
        val currentPrefs = appContext?.let { RetroAchievementsPreferences(it) } ?: activePreferences
        if (currentPrefs?.enabled == false) {
            shutdownSession()
            return true
        }
        return false
    }

    override fun onGameLoaded(
        gameId: Int,
        title: String,
        unlockedAchievements: Int,
        totalAchievements: Int,
        unlockedPoints: Int,
        totalPoints: Int,
        badgeUrl: String,
    ) {
        if (isDisabledAndShutdown()) return
        Timber.i("RetroAchievements game loaded: ID=$gameId, Title=$title, Achievements=$unlockedAchievements/$totalAchievements ($unlockedPoints/$totalPoints pts)")
        _statusMessages.tryEmit("$title ($totalAchievements achievements)")

        if (currentGameKeys.isNotEmpty() && gameId > 0 && gameId < UNSUPPORTED_GAME_ID_OFFSET) {
            activePreferences?.setCachedGameSummary(
                keys = currentGameKeys,
                title = title,
                unlockedAchievements = unlockedAchievements,
                totalAchievements = totalAchievements,
                unlockedPoints = unlockedPoints,
                totalPoints = totalPoints,
                badgeUrl = badgeUrl,
            )
        }
        if (gameId > 0 && gameId < UNSUPPORTED_GAME_ID_OFFSET && currentGameHash.isNotEmpty()) {
            activePreferences?.setCachedGameId(keys = listOf(currentGameHash), gameId = gameId)
            currentGameHashKeys.forEach { key ->
                activePreferences?.setCachedGameHash(key, currentGameHash, currentGameFileStamp)
            }
        }

        if (totalAchievements > 0) {
            val alreadyShown = cachedBannerShown
            val cached = cachedSummary
            if (alreadyShown && cached != null &&
                cached.title == title &&
                cached.unlockedAchievements == unlockedAchievements &&
                cached.totalAchievements == totalAchievements &&
                cached.unlockedPoints == unlockedPoints &&
                cached.totalPoints == totalPoints
            ) {
                Timber.i("Summary matches cached banner already displayed; skipping duplicate.")
                return
            }

            cachedSummary = CachedGameSummary(
                title = title,
                unlockedAchievements = unlockedAchievements,
                totalAchievements = totalAchievements,
                unlockedPoints = unlockedPoints,
                totalPoints = totalPoints,
                badgeUrl = badgeUrl,
            )

            val ctx = appContext
            val subtitleText = if (ctx != null) {
                if (unlockedAchievements > 0) {
                    ctx.getString(R.string.ra_achievements_summary_unlocked, unlockedAchievements, totalAchievements, unlockedPoints, totalPoints)
                } else {
                    ctx.getString(R.string.ra_achievements_summary_available, totalAchievements, totalPoints)
                }
            } else {
                if (unlockedAchievements > 0) {
                    "$unlockedAchievements of $totalAchievements Unlocked ($unlockedPoints/$totalPoints pts)"
                } else {
                    "$totalAchievements Achievements Available ($totalPoints pts)"
                }
            }
            val banner = AchievementBannerNotification(
                category = "",
                categoryResId = 0,
                title = title,
                subtitle = subtitleText,
                badgeUrl = badgeUrl,
                badgeLabel = "$unlockedAchievements/$totalAchievements",
            )
            showBanner(banner)
            cachedBannerShown = true
        }
    }

    override fun onGameLoadFailed(error: String) {
        Timber.w("RetroAchievements game load failed: $error")
    }

    override fun onAchievementUnlocked(
        id: Int,
        title: String,
        description: String,
        points: Int,
        badgeName: String,
        badgeUrl: String,
    ) {
        if (isDisabledAndShutdown()) return
        Timber.i("RetroAchievements Achievement Unlocked! ID=$id, Title='$title', Points=$points, Badge=$badgeName")
        val finalBadgeUrl = if (badgeUrl.isNotEmpty()) badgeUrl else "https://media.retroachievements.org/Badge/$badgeName.png"
        if (id >= WARNING_ACHIEVEMENT_ID && description.startsWith(HARDCORE_BLOCKED_DESCRIPTION)) {
            continueAsCasual(finalBadgeUrl)
            return
        }
        if (id >= WARNING_ACHIEVEMENT_ID || (points == 0 && title.equals("Unsupported Game Version", ignoreCase = true))) {
            showBanner(
                AchievementBannerNotification(
                    category = "",
                    categoryResId = R.string.ra_banner_category,
                    title = title,
                    subtitle = description,
                    badgeUrl = finalBadgeUrl,
                    badgeLabel = "",
                ),
            )
            return
        }

        cachedSummary?.let { old ->
            val updated = old.copy(
                unlockedAchievements = old.unlockedAchievements + 1,
                unlockedPoints = old.unlockedPoints + points,
            )
            cachedSummary = updated
            if (currentGameKeys.isNotEmpty()) {
                activePreferences?.setCachedGameSummary(
                    keys = currentGameKeys,
                    title = updated.title,
                    unlockedAchievements = updated.unlockedAchievements,
                    totalAchievements = updated.totalAchievements,
                    unlockedPoints = updated.unlockedPoints,
                    totalPoints = updated.totalPoints,
                    badgeUrl = updated.badgeUrl,
                )
            }
        }
        activePreferences?.markUnlockUpdated()

        val isSpectator = activePreferences?.spectator == true
        val banner = AchievementBannerNotification(
            category = "ACHIEVEMENT UNLOCKED",
            categoryResId =
                when {
                    isSpectator -> R.string.ra_unlocked_on_device
                    isOfflineSession -> R.string.ra_unlocked_offline
                    else -> R.string.ra_achievement_unlocked
                },
            title = title,
            subtitle = description,
            badgeUrl = finalBadgeUrl,
            badgeLabel = "+$points",
        )
        showBanner(banner)
        _unlockEvents.tryEmit(AchievementUnlockNotification(id, title, description, points, finalBadgeUrl))
        val summary = cachedSummary
        if ((isSpectator || isOfflineSession) && summary != null && summary.unlockedAchievements >= summary.totalAchievements) {
            onGameMastered()
        }
    }

    private fun continueAsCasual(badgeUrl: String) {
        val context = appContext ?: return
        val preferences = activePreferences ?: return
        if (isCasualSession) return
        isCasualSession = true
        showBanner(
            AchievementBannerNotification(
                category = "",
                categoryResId = R.string.ra_banner_category,
                title = context.getString(R.string.ra_casual_session_title),
                subtitle = context.getString(R.string.ra_casual_session_desc),
                badgeUrl = badgeUrl,
                badgeLabel = "",
            ),
        )
        Timber.i("RetroAchievements does not allow hardcore for this app; continuing in casual mode.")
        restartAsCasual(preferences)
    }

    private fun restartAsCasual(preferences: RetroAchievementsPreferences) {
        val loadGeneration = sessionGeneration.get()
        activeLoadJob = scope.launch(Dispatchers.IO) {
            if (sessionGeneration.get() != loadGeneration) return@launch
            LibretroDroid.initRetroAchievements(
                preferences.username,
                preferences.token,
                false,
                this@RetroAchievementsManager,
            )
            LibretroDroid.loadRetroAchievementsGame(
                currentConsoleId,
                currentGameHash,
                currentGamePath,
            )
        }
    }

    override fun onAchievementProgress(
        id: Int,
        title: String,
        progress: String,
        percent: Float,
    ) {
        if (isDisabledAndShutdown()) return
        _progressEvents.tryEmit(AchievementProgressNotification(id, title, progress, percent))
    }

    override fun onGameMastered() {
        if (isDisabledAndShutdown()) return
        val context = appContext ?: return
        if (isCompletionShown) return
        isCompletionShown = true
        showBanner(
            AchievementBannerNotification(
                category = "",
                categoryResId = R.string.ra_banner_category,
                title = context.getString(if (isCasualSession) R.string.ra_game_completed else R.string.ra_game_mastered),
                subtitle = cachedSummary?.title.orEmpty(),
                badgeUrl = cachedSummary?.badgeUrl.orEmpty(),
                badgeLabel = "",
            ),
        )
    }

    override fun onServerRequest(
        url: String,
        postData: String?,
        contentType: String?,
        requestId: Long,
    ) {
        scope.launch {
            val parameters = parseParameters(postData)
            if (parameters["r"] == REQUEST_ACHIEVEMENT_SETS && currentGameHash.isEmpty()) {
                currentGameHash = parameters["m"].orEmpty()
            }
            val localAnswer = answerWithoutServer(parameters)
            if (localAnswer != null) {
                LibretroDroid.sendRetroAchievementsServerResponse(requestId, localAnswer.statusCode, localAnswer.body)
                return@launch
            }
            rememberWaitingUnlock(parameters)
            try {
                val requestBuilder = Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                if (postData != null) {
                    val mediaType = (contentType ?: "application/x-www-form-urlencoded").toMediaTypeOrNull()
                    requestBuilder.post(postData.toRequestBody(mediaType))
                } else {
                    requestBuilder.get()
                }

                val request = requestBuilder.build()
                val answer = if (isSessionStart(parameters)) executeSessionStart(request) else execute(request)
                Timber.d(
                    "RetroAchievements HTTP response (%d) for %s (%d bytes)",
                    answer.statusCode,
                    sanitizeUrlForLog(url),
                    answer.body.length,
                )
                val body = handleServerAnswer(parameters, answer)
                LibretroDroid.sendRetroAchievementsServerResponse(requestId, answer.statusCode, body)
            } catch (e: Exception) {
                val offlineBody = if (e is IOException) findOfflineAnswer(parameters) else null
                if (offlineBody != null) {
                    if (!continueOffline()) {
                        LibretroDroid.sendRetroAchievementsServerResponse(requestId, SERVER_OK, offlineBody)
                    }
                    return@launch
                }
                Timber.e(
                    "RetroAchievements HTTP call failed for %s: %s",
                    sanitizeUrlForLog(url),
                    e.javaClass.simpleName,
                )
                val statusCode = if (e is IOException) SERVER_RETRYABLE_CLIENT_ERROR else SERVER_CLIENT_ERROR
                LibretroDroid.sendRetroAchievementsServerResponse(requestId, statusCode, "")
            }
        }
    }

    fun sendWaitingUnlocks(context: Context) {
        val applicationContext = context.applicationContext
        scope.launch(Dispatchers.IO) {
            if (!waitingUnlocksMutex.tryLock()) return@launch
            try {
                val preferences = RetroAchievementsPreferences(applicationContext)
                if (!preferences.enabled || preferences.spectator) return@launch
                if (preferences.username.isBlank() || preferences.token.isBlank()) return@launch
                val sentCount = sendWaitingUnlocks(preferences, RetroAchievementsOfflineStore(applicationContext))
                if (sentCount > 0) {
                    preferences.markUnlockUpdated()
                    withContext(Dispatchers.Main) {
                        val message = applicationContext.getString(R.string.ra_offline_sent, sentCount)
                        Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
                    }
                }
            } finally {
                waitingUnlocksMutex.unlock()
            }
        }
    }

    private suspend fun sendWaitingUnlocks(
        preferences: RetroAchievementsPreferences,
        store: RetroAchievementsOfflineStore,
    ): Int {
        val username = preferences.username
        var sentCount = 0
        for (unlock in store.getUnlocks(username, LocalUnlockState.WAITING)) {
            val answer =
                try {
                    execute(buildLateUnlockRequest(username, preferences.token, unlock))
                } catch (e: IOException) {
                    Timber.i("RetroAchievements: Still offline, keeping the waiting unlocks.")
                    return sentCount
                }
            if (answer.statusCode in RETRYABLE_STATUS_CODES || answer.statusCode >= SERVER_ERROR) return sentCount
            if (!isSettled(answer)) continue
            store.removeUnlock(username, LocalUnlockState.WAITING, unlock.achievementId)
            if (isAwarded(answer)) {
                sentCount++
            }
        }
        return sentCount
    }

    private fun buildLateUnlockRequest(
        username: String,
        token: String,
        unlock: LocalUnlock,
    ): Request {
        val achievementId = unlock.achievementId.toString()
        val elapsedSeconds = (System.currentTimeMillis() / 1000L - unlock.unlockedAt).coerceAtLeast(1L)
        val signature =
            MessageDigest.getInstance("MD5")
                .digest("$achievementId${username}0$achievementId$elapsedSeconds".toByteArray())
                .joinToString("") { "%02x".format(it) }
        val form =
            FormBody.Builder()
                .add("r", REQUEST_AWARD)
                .add("u", username)
                .add("t", token)
                .add("a", achievementId)
                .add("h", "0")
                .add("m", unlock.gameHash)
                .add("o", elapsedSeconds.toString())
                .add("v", signature)
                .build()
        return Request.Builder().url(SERVER_URL).post(form).build()
    }

    private fun execute(request: Request): ServerAnswer =
        okHttpClient.newCall(request).execute().use { ServerAnswer(it.code, it.body?.string().orEmpty()) }

    private suspend fun executeSessionStart(request: Request): ServerAnswer =
        try {
            executeOrFail(request)
        } catch (e: IOException) {
            delay(SESSION_START_RETRY_DELAY_MS)
            executeOrFail(request)
        }

    private fun executeOrFail(request: Request): ServerAnswer {
        val answer = execute(request)
        if (answer.statusCode >= SERVER_ERROR) throw IOException("Server error ${answer.statusCode}")
        return answer
    }

    private fun isAwarded(answer: ServerAnswer): Boolean =
        answer.statusCode == SERVER_OK &&
            runCatching { JSONObject(answer.body).optBoolean("Success", false) }.getOrDefault(false)

    private fun isSettled(answer: ServerAnswer): Boolean {
        if (isAwarded(answer) || answer.statusCode in UNKNOWN_ACHIEVEMENT_STATUS_CODES) return true
        val error = runCatching { JSONObject(answer.body).optString("Error") }.getOrDefault("")
        return answer.statusCode == SERVER_OK && error.contains("already", ignoreCase = true)
    }

    private fun parseParameters(postData: String?): Map<String, String> =
        postData.orEmpty().split("&").filter { it.contains("=") }.associate { part ->
            val value = part.substringAfter("=")
            part.substringBefore("=") to runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
        }

    private fun isSessionStart(parameters: Map<String, String>): Boolean =
        parameters["r"] == REQUEST_ACHIEVEMENT_SETS || parameters["r"] == REQUEST_START_SESSION

    private suspend fun answerWithoutServer(parameters: Map<String, String>): ServerAnswer? {
        val request = parameters["r"] ?: return null
        val preferences = activePreferences ?: return null
        if (isOfflineSession && isSessionStart(parameters)) {
            findOfflineAnswer(parameters)?.let { return ServerAnswer(SERVER_OK, it) }
        }
        if (!preferences.spectator) return null
        return when (request) {
            REQUEST_LOGIN, REQUEST_ACHIEVEMENT_SETS -> null
            REQUEST_START_SESSION -> ServerAnswer(SERVER_OK, buildSpectatorSession(preferences, parameters))
            REQUEST_AWARD -> {
                rememberUnlock(parameters, LocalUnlockState.DEVICE_ONLY)
                val body = JSONObject().put("Success", true).put("Score", 0).put("SoftcoreScore", 0)
                body.put("AchievementID", parameters["a"]?.toIntOrNull() ?: 0).put("AchievementsRemaining", 1)
                ServerAnswer(SERVER_OK, body.toString())
            }
            REQUEST_PING -> ServerAnswer(SERVER_OK, JSONObject().put("Success", true).toString())
            else -> ServerAnswer(SERVER_CLIENT_ERROR, "")
        }
    }

    private suspend fun buildSpectatorSession(
        preferences: RetroAchievementsPreferences,
        parameters: Map<String, String>,
    ): String {
        val username = preferences.username
        val gameId = parameters["g"]?.toIntOrNull() ?: 0
        val store = appContext?.let { RetroAchievementsOfflineStore(it) } ?: return JSONObject().put("Success", true).toString()
        val knownUnlocks =
            try {
                val form =
                    FormBody.Builder()
                        .add("r", REQUEST_UNLOCKS)
                        .add("u", username)
                        .add("t", preferences.token)
                        .add("g", gameId.toString())
                        .add("h", "0")
                        .build()
                val answer = execute(Request.Builder().url(SERVER_URL).post(form).build())
                val unlocks = runCatching { JSONObject(answer.body).optJSONArray("UserUnlocks") }.getOrNull()
                (0 until (unlocks?.length() ?: 0)).map { unlocks!!.optInt(it, 0) }
            } catch (e: IOException) {
                emptyList()
            }
        return store.mergeUnlocks(username, store.loadSession(username, gameId), LocalUnlockState.entries, knownUnlocks)
    }

    private fun rememberWaitingUnlock(parameters: Map<String, String>) {
        if (parameters["r"] == REQUEST_AWARD) {
            rememberUnlock(parameters, LocalUnlockState.WAITING)
        }
    }

    private fun rememberUnlock(
        parameters: Map<String, String>,
        state: LocalUnlockState,
    ) {
        val context = appContext ?: return
        val achievementId = parameters["a"]?.toIntOrNull() ?: return
        val unlockedAt = System.currentTimeMillis() / 1000L - (parameters["o"]?.toLongOrNull() ?: 0L)
        RetroAchievementsOfflineStore(context).addUnlock(
            username = parameters["u"].orEmpty(),
            state = state,
            unlock = LocalUnlock(achievementId, parameters["m"].orEmpty(), unlockedAt),
        )
    }

    private fun handleServerAnswer(
        parameters: Map<String, String>,
        answer: ServerAnswer,
    ): String {
        val context = appContext ?: return answer.body
        val username = parameters["u"].orEmpty()
        val store = RetroAchievementsOfflineStore(context)
        when (parameters["r"]) {
            REQUEST_ACHIEVEMENT_SETS -> store.saveAchievementSets(username, parameters["m"].orEmpty(), answer.body)
            REQUEST_START_SESSION -> {
                if (answer.statusCode != SERVER_OK) return answer.body
                store.saveSession(username, parameters["g"]?.toIntOrNull() ?: 0, answer.body)
                return store.mergeUnlocks(username, answer.body, listOf(LocalUnlockState.WAITING))
            }
            REQUEST_AWARD -> {
                if (isSettled(answer)) {
                    store.removeUnlock(username, LocalUnlockState.WAITING, parameters["a"]?.toIntOrNull() ?: 0)
                }
            }
        }
        return answer.body
    }

    private fun findOfflineAnswer(parameters: Map<String, String>): String? {
        val context = appContext ?: return null
        val username = parameters["u"].orEmpty()
        val store = RetroAchievementsOfflineStore(context)
        return when (parameters["r"]) {
            REQUEST_ACHIEVEMENT_SETS -> store.loadAchievementSets(username, parameters["m"].orEmpty())
            REQUEST_START_SESSION -> {
                val gameId = parameters["g"]?.toIntOrNull() ?: 0
                val states =
                    if (activePreferences?.spectator == true) LocalUnlockState.entries else listOf(LocalUnlockState.WAITING)
                store.mergeUnlocks(username, store.loadSession(username, gameId), states)
            }
            else -> null
        }
    }

    private fun continueOffline(): Boolean {
        val context = appContext ?: return false
        val preferences = activePreferences ?: return false
        if (isOfflineSession) return false
        isOfflineSession = true
        if (!preferences.spectator) {
            showBanner(
                AchievementBannerNotification(
                    category = "",
                    categoryResId = R.string.ra_banner_category,
                    title = context.getString(R.string.ra_offline_session_title),
                    subtitle = context.getString(R.string.ra_offline_session_desc),
                    badgeUrl = "",
                    badgeLabel = "",
                ),
            )
        }
        if (isCasualSession) return false
        isCasualSession = true
        restartAsCasual(preferences)
        return true
    }

    private fun sanitizeUrlForLog(url: String): String {
        val parsed = url.toHttpUrlOrNull()
        return if (parsed != null) {
            "${parsed.scheme}://${parsed.host}${parsed.encodedPath}"
        } else {
            url.substringBefore('?')
        }
    }
}
