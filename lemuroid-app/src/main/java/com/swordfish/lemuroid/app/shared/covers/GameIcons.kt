package com.swordfish.lemuroid.app.shared.covers

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.utils.settings.safeGetBoolean
import com.swordfish.lemuroid.app.utils.settings.safeGetString
import com.swordfish.lemuroid.app.utils.settings.safeGetStringSet
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.dao.DataFileDao
import com.swordfish.lemuroid.lib.library.db.entity.DataFile
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.storage.local.ArchivedGameIcons
import com.swordfish.lemuroid.lib.storage.local.DocumentFileParser
import com.swordfish.lemuroid.lib.storage.scanner.DiscIconDecoders
import com.swordfish.lemuroid.lib.storage.scanner.NintendoIconScanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import timber.log.Timber
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

object GameIcons {
    const val OPTION_NINTENDO = "nintendo"
    const val OPTION_JAVA = "java"
    const val OPTION_PSP_PS1 = "psp_ps1"
    const val OPTION_PSVITA = "psvita"
    const val OPTION_DREAMCAST = "dreamcast"
    const val OPTION_GAMECUBE = "gamecube"
    const val OPTION_WII = "wii"

    private const val NONE_VALUE = "__NONE__"
    private const val MAX_CACHED_ICONS = 512
    private const val MAX_ICON_SIDE = 1024
    private const val MAX_PARALLEL_READS = 4

    private val javaSystems = setOf(SystemID.J2ME.dbname)
    private val nintendoSystems = setOf(SystemID.NDS.dbname, SystemID.NINTENDO_3DS.dbname)
    private val pspSystems = setOf(SystemID.PSP.dbname)
    private val ps1Systems = setOf(SystemID.PSX.dbname)
    private val vitaSystems = setOf(SystemID.PSVITA.dbname)
    private val dreamcastSystems = setOf(SystemID.DREAMCAST.dbname)
    private val gameCubeSystems = setOf(SystemID.GAMECUBE.dbname)
    private val wiiSystems = setOf(SystemID.WII.dbname)
    private val dreamcastIconExtensions = setOf("chd", "gdi", "cue", "m3u")
    private val gameCubeIconExtensions = setOf("iso", "gcm", "rvz", "ciso", "gcz", "m3u")
    private val descriptorExtensions = setOf("gdi", "cue", "m3u")
    private val wiiIconExtensions = setOf("iso", "wbfs", "rvz", "wia", "ciso", "gcz")

    class Icon(
        val bitmap: Bitmap?,
        val horizontalEdges: CoverBlurUtils.Edges? = null,
        val verticalEdges: CoverBlurUtils.Edges? = null,
        val blurredBackdrop: Bitmap? = null,
        val hasTransparency: Boolean = false,
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val dispatcher = Dispatchers.IO.limitedParallelism(MAX_PARALLEL_READS)

    @Volatile
    var dataFileDaoProvider: (() -> DataFileDao)? = null

    private val noIcon = Icon(null)
    private val icons = LruCache<String, Icon>(MAX_CACHED_ICONS)
    private val wiiGameIdCache = LruCache<String, String>(MAX_CACHED_ICONS)
    private val gamesWithoutIcon: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val locks = Array(MAX_PARALLEL_READS * 4) { Any() }
    private val dynamicDrawables = CopyOnWriteArrayList<WeakReference<GameIconDrawable>>()
    private val mainHandler = Handler(Looper.getMainLooper())

    var missingIconVersion by mutableIntStateOf(0)
        private set

    var refreshVersion by mutableIntStateOf(0)
        private set

    fun isDynamic(game: Game): Boolean = game.systemId in wiiSystems || ArchivedGameIcons.isRemembered(game)

    internal fun registerDynamicDrawable(drawable: GameIconDrawable) {
        dynamicDrawables.removeAll { it.get() == null || it.get() === drawable }
        dynamicDrawables.add(WeakReference(drawable))
    }

    fun refreshDynamicIcons() {
        val action = {
            refreshVersion++
            val iterator = dynamicDrawables.iterator()
            val stale = ArrayList<WeakReference<GameIconDrawable>>()
            while (iterator.hasNext()) {
                val ref = iterator.next()
                val drawable = ref.get()
                if (drawable == null) {
                    stale.add(ref)
                } else {
                    drawable.resetForRefresh()
                }
            }
            if (stale.isNotEmpty()) {
                dynamicDrawables.removeAll(stale.toSet())
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action()
        } else {
            mainHandler.post(action)
        }
    }

    fun isSupported(game: Game): Boolean =
        when (game.systemId) {
            in javaSystems, in nintendoSystems, in pspSystems, in vitaSystems -> true
            in ps1Systems -> game.fileName.endsWith(".pbp", ignoreCase = true)
            in dreamcastSystems -> extensionOf(game.fileName) in dreamcastIconExtensions
            in gameCubeSystems -> extensionOf(game.fileName) in gameCubeIconExtensions
            in wiiSystems -> extensionOf(game.fileName) in wiiIconExtensions
            else -> false
        }

    fun ensureMigrated(
        context: Context,
        prefs: SharedPreferences,
    ) {
        val gameIconsKey = context.getString(R.string.pref_key_game_icons)
        val nintendoKey = context.getString(R.string.pref_key_nintendo_game_icons)
        val javaKey = context.getString(R.string.pref_key_java_game_icons)
        val hasLegacy = prefs.contains(nintendoKey) || prefs.contains(javaKey)
        if (!hasLegacy) return
        val needsValue = !prefs.contains(gameIconsKey)
        val migrated =
            if (needsValue) {
                buildSet {
                    if (prefs.safeGetBoolean(nintendoKey, false)) add(OPTION_NINTENDO)
                    if (prefs.safeGetBoolean(javaKey, false)) add(OPTION_JAVA)
                }
            } else {
                emptySet()
            }
        prefs.edit().apply {
            if (needsValue) {
                putString(
                    gameIconsKey,
                    if (migrated.isEmpty()) NONE_VALUE else migrated.joinToString(","),
                )
            }
            remove(nintendoKey)
            remove(javaKey)
        }.apply()
    }

    fun getPreferredSystems(context: Context): Set<String> {
        val prefs = SharedPreferencesHelper.getSharedPreferences(context)
        ensureMigrated(context, prefs)
        val key = context.getString(R.string.pref_key_game_icons)
        val selected = readSelectedOptions(prefs, key)
        return getPreferredSystems(selected)
    }

    fun getPreferredSystems(selectedOptions: Set<String>): Set<String> =
        buildSet {
            if (OPTION_NINTENDO in selectedOptions) addAll(nintendoSystems)
            if (OPTION_JAVA in selectedOptions) addAll(javaSystems)
            if (OPTION_PSP_PS1 in selectedOptions) {
                addAll(pspSystems)
                addAll(ps1Systems)
            }
            if (OPTION_PSVITA in selectedOptions) addAll(vitaSystems)
            if (OPTION_DREAMCAST in selectedOptions) addAll(dreamcastSystems)
            if (OPTION_GAMECUBE in selectedOptions) addAll(gameCubeSystems)
            if (OPTION_WII in selectedOptions) addAll(wiiSystems)
        }

    private fun readSelectedOptions(
        prefs: SharedPreferences,
        key: String,
    ): Set<String> {
        if (!prefs.contains(key)) return emptySet()
        val strVal = prefs.safeGetString(key, null)
        if (strVal != null) {
            return if (strVal.isEmpty() || strVal == NONE_VALUE) {
                emptySet()
            } else {
                strVal.split(",").filter { it.isNotBlank() }.toSet()
            }
        }
        return prefs.safeGetStringSet(key, null) ?: emptySet()
    }

    fun isPreferred(
        game: Game,
        preferredSystems: Set<String>,
    ): Boolean = game.customCoverUri == null && isSupported(game) && game.systemId in preferredSystems

    fun isShown(
        game: Game,
        preferredSystems: Set<String>,
    ): Boolean =
        if (game.displayCoverUrl() == null) {
            isSupported(game)
        } else if (isDynamic(game)) {
            isPreferred(game, preferredSystems) && getCached(game)?.bitmap != null
        } else {
            isPreferred(game, preferredSystems) && getCached(game) !== noIcon
        }

    fun getCached(game: Game): Icon? = getCached(keyOf(game))

    private fun getCached(key: String): Icon? = icons[key] ?: noIcon.takeIf { key in gamesWithoutIcon }

    fun load(
        context: Context,
        game: Game,
    ): Icon {
        if (!isSupported(game)) return noIcon
        val key = keyOf(game)
        val dynamic = isDynamic(game)
        synchronized(locks[key.hashCode().mod(locks.size)]) {
            getCached(key)?.let { return it }
            val icon =
                runCatching {
                    if (ArchivedGameIcons.isRemembered(game)) {
                        return@runCatching iconFromBitmap(ArchivedGameIcons.read(context, game)?.let { decode(it) })
                    }
                    when (game.systemId) {
                        in javaSystems -> loadJavaIcon(context, game)
                        in nintendoSystems -> loadNintendoIcon(context, game)
                        in pspSystems -> loadPspIcon(context, game)
                        in ps1Systems -> loadPbpIcon(context, game)
                        in vitaSystems -> loadVitaIcon(context, game)
                        in dreamcastSystems -> loadDreamcastIcon(context, game)
                        in gameCubeSystems -> loadGameCubeIcon(context, game)
                        in wiiSystems -> loadWiiIcon(context, game, key)
                        else -> null
                    }
                }
                    .onFailure { Timber.w(it, "Failed reading the icon of %s", game.fileName) }
                    .getOrNull()
                    ?: return noIcon
            if (icon.bitmap != null) {
                icons.put(key, icon)
                if (dynamic) countIconChange()
                return icon
            }
            if (!dynamic) {
                gamesWithoutIcon.add(key)
                if (game.displayCoverUrl() != null) countIconChange()
            }
            return noIcon
        }
    }

    @Synchronized
    private fun countIconChange() {
        missingIconVersion++
    }

    private fun loadJavaIcon(
        context: Context,
        game: Game,
    ): Icon =
        iconFromBitmap(
            DocumentFileParser.readJavaIcon(context, Uri.parse(game.fileUri), game.fileName)?.let { decode(it) },
        )

    private fun loadNintendoIcon(
        context: Context,
        game: Game,
    ): Icon =
        iconFromBitmap(
            DocumentFileParser.readNintendoIcon(context, Uri.parse(game.fileUri), game.fileName)?.let { toBitmap(it) },
        )

    private fun loadPspIcon(
        context: Context,
        game: Game,
    ): Icon =
        iconFromBitmap(
            DocumentFileParser.readPspIcon(context, Uri.parse(game.fileUri), game.fileName)?.let { decode(it) },
        )

    private fun loadPbpIcon(
        context: Context,
        game: Game,
    ): Icon =
        iconFromBitmap(
            DocumentFileParser.readPbpIcon(context, Uri.parse(game.fileUri), game.fileName)?.let { decode(it) },
        )

    private fun loadVitaIcon(
        context: Context,
        game: Game,
    ): Icon =
        iconFromBitmap(
            DocumentFileParser.readVitaIcon(context, Uri.parse(game.fileUri), game.fileName)?.let { decode(it) },
        )

    private fun loadDreamcastIcon(
        context: Context,
        game: Game,
    ): Icon {
        val decoded =
            DocumentFileParser.readDreamcastIcon(context, Uri.parse(game.fileUri), game.fileName, dataFilesOf(game))
        return iconFromBitmap(decoded?.let { toBitmap(it) })
    }

    private fun dataFilesOf(game: Game): List<DataFile> =
        if (extensionOf(game.fileName) in descriptorExtensions) {
            runCatching { dataFileDaoProvider?.invoke()?.selectDataFilesForGame(game.id).orEmpty() }
                .getOrDefault(emptyList())
        } else {
            emptyList()
        }

    private fun loadGameCubeIcon(
        context: Context,
        game: Game,
    ): Icon {
        val decoded =
            DocumentFileParser.readGameCubeIcon(context, Uri.parse(game.fileUri), game.fileName, dataFilesOf(game))
        return iconFromBitmap(decoded?.let { toBitmap(it) })
    }

    private fun loadWiiIcon(
        context: Context,
        game: Game,
        key: String,
    ): Icon {
        val gameId6 =
            wiiGameIdCache[key]
                ?: DocumentFileParser.readWiiGameId6(context, Uri.parse(game.fileUri), game.fileName)?.also {
                    wiiGameIdCache.put(key, it)
                }
                ?: return noIcon
        val savesDir = DirectoriesManager(context.applicationContext).getSavesDirectory()
        val decoded = DocumentFileParser.readWiiBannerIcon(savesDir, gameId6)
        return iconFromBitmap(decoded?.let { toBitmap(it) })
    }

    private fun iconFromBitmap(bitmap: Bitmap?): Icon {
        if (bitmap == null) return noIcon
        val horizontalEdges = CoverBlurUtils.createHorizontalEdges(bitmap)
        val verticalEdges = CoverBlurUtils.createVerticalEdges(bitmap)
        return Icon(
            bitmap = bitmap,
            horizontalEdges = horizontalEdges,
            verticalEdges = verticalEdges,
            blurredBackdrop =
                if (horizontalEdges == null || verticalEdges == null) {
                    CoverBlurUtils.createBlurredBackdrop(bitmap)
                } else {
                    null
                },
            hasTransparency = CoverBlurUtils.hasTransparency(bitmap),
        )
    }

    private fun toBitmap(icon: NintendoIconScanner.Icon): Bitmap =
        Bitmap.createBitmap(icon.pixels, icon.side, icon.side, Bitmap.Config.ARGB_8888)

    private fun toBitmap(icon: DiscIconDecoders.DecodedIcon): Bitmap =
        Bitmap.createBitmap(icon.pixels, icon.width, icon.height, Bitmap.Config.ARGB_8888)

    private fun decode(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth !in 1..MAX_ICON_SIDE || bounds.outHeight !in 1..MAX_ICON_SIDE) return null
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }

    private fun extensionOf(fileName: String): String =
        fileName.substringAfterLast('.', "").lowercase()

    private fun keyOf(game: Game): String = "${game.fileUri}|${game.fileName}"
}
