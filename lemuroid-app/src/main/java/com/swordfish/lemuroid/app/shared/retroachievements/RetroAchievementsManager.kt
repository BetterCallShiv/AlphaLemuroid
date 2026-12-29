package com.swordfish.lemuroid.app.shared.retroachievements

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Build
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
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import timber.log.Timber
import java.io.File
import java.io.IOException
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
    internal const val UNSUPPORTED_GAME_ID_OFFSET = 1_000_000_000
    internal const val GAMECUBE_CONSOLE_ID = 16
    internal const val WII_CONSOLE_ID = 19
    private const val DOS_CONSOLE_ID = 26
    private const val NINTENDO_3DS_CONSOLE_ID = 62
    private const val PS2_CONSOLE_ID = 21

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private const val SERVER_CLIENT_ERROR = -1
    private const val SERVER_RETRYABLE_CLIENT_ERROR = -2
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

        val banner = AchievementBannerNotification(
            category = "ACHIEVEMENT UNLOCKED",
            categoryResId = R.string.ra_achievement_unlocked,
            title = title,
            subtitle = description,
            badgeUrl = finalBadgeUrl,
            badgeLabel = "+$points",
        )
        showBanner(banner)
        _unlockEvents.tryEmit(AchievementUnlockNotification(id, title, description, points, finalBadgeUrl))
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
        val loadGeneration = sessionGeneration.get()
        activeLoadJob = scope.launch(Dispatchers.IO) {
            if (sessionGeneration.get() != loadGeneration) return@launch
            Timber.i("RetroAchievements does not allow hardcore for this app; continuing in casual mode.")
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
        val msg = appContext?.getString(R.string.ra_game_mastered) ?: "Mastery! All achievements completed!"
        _statusMessages.tryEmit(msg)
    }

    override fun onServerRequest(
        url: String,
        postData: String?,
        contentType: String?,
        requestId: Long,
    ) {
        scope.launch {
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

                okHttpClient.newCall(requestBuilder.build()).execute().use { response ->
                    val statusCode = response.code
                    val body = response.body?.string() ?: ""
                    Timber.d(
                        "RetroAchievements HTTP response (%d) for %s (%d bytes)",
                        statusCode,
                        sanitizeUrlForLog(url),
                        body.length,
                    )
                    LibretroDroid.sendRetroAchievementsServerResponse(requestId, statusCode, body)
                }
            } catch (e: Exception) {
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

    private fun sanitizeUrlForLog(url: String): String {
        val parsed = url.toHttpUrlOrNull()
        return if (parsed != null) {
            "${parsed.scheme}://${parsed.host}${parsed.encodedPath}"
        } else {
            url.substringBefore('?')
        }
    }
}
