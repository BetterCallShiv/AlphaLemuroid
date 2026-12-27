package com.swordfish.lemuroid.app.shared.covers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.utils.settings.safeGetBoolean
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.storage.local.DocumentFileParser
import com.swordfish.lemuroid.lib.storage.scanner.NintendoIconScanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap

object GameIcons {
    private const val MAX_CACHED_ICONS = 512
    private const val MAX_ICON_SIDE = 1024
    private const val MAX_PARALLEL_READS = 4

    private val javaSystems = setOf(SystemID.J2ME.dbname)
    private val nintendoSystems = setOf(SystemID.NDS.dbname, SystemID.NINTENDO_3DS.dbname)

    class Icon(val bitmap: Bitmap?)

    @OptIn(ExperimentalCoroutinesApi::class)
    val dispatcher = Dispatchers.IO.limitedParallelism(MAX_PARALLEL_READS)

    private val noIcon = Icon(null)
    private val icons = LruCache<String, Icon>(MAX_CACHED_ICONS)
    private val gamesWithoutIcon: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val locks = Array(MAX_PARALLEL_READS * 4) { Any() }

    var missingIconVersion by mutableIntStateOf(0)
        private set

    fun isSupported(game: Game): Boolean = game.systemId in javaSystems || game.systemId in nintendoSystems

    fun getPreferredSystems(context: Context): Set<String> {
        val prefs = SharedPreferencesHelper.getSharedPreferences(context)
        return getPreferredSystems(
            nintendo = prefs.safeGetBoolean(context.getString(R.string.pref_key_nintendo_game_icons), false),
            java = prefs.safeGetBoolean(context.getString(R.string.pref_key_java_game_icons), false),
        )
    }

    fun getPreferredSystems(
        nintendo: Boolean,
        java: Boolean,
    ): Set<String> =
        buildSet {
            if (nintendo) addAll(nintendoSystems)
            if (java) addAll(javaSystems)
        }

    fun isPreferred(
        game: Game,
        preferredSystems: Set<String>,
    ): Boolean = game.customCoverUri == null && game.systemId in preferredSystems

    fun isShown(
        game: Game,
        preferredSystems: Set<String>,
    ): Boolean =
        if (game.displayCoverUrl() == null) {
            isSupported(game)
        } else {
            isPreferred(game, preferredSystems) && getCached(game) !== noIcon
        }

    fun getCached(game: Game): Icon? = getCached(keyOf(game))

    private fun getCached(key: String): Icon? = icons[key] ?: noIcon.takeIf { key in gamesWithoutIcon }

    fun load(
        context: Context,
        game: Game,
    ): Icon {
        val key = keyOf(game)
        synchronized(locks[key.hashCode().mod(locks.size)]) {
            getCached(key)?.let { return it }
            val icon =
                runCatching {
                    when (game.systemId) {
                        in javaSystems -> loadJavaIcon(context, game)
                        in nintendoSystems -> loadNintendoIcon(context, game)
                        else -> null
                    }
                }
                    .onFailure { Timber.w(it, "Failed reading the icon of %s", game.fileName) }
                    .getOrNull()
                    ?: return noIcon
            if (icon.bitmap != null) {
                icons.put(key, icon)
                return icon
            }
            gamesWithoutIcon.add(key)
            if (game.displayCoverUrl() != null) countMissingIcon()
            return noIcon
        }
    }

    @Synchronized
    private fun countMissingIcon() {
        missingIconVersion++
    }

    private fun loadJavaIcon(
        context: Context,
        game: Game,
    ): Icon? =
        DocumentFileParser.readJavaIcon(context, Uri.parse(game.fileUri), game.fileName)?.let { Icon(decode(it)) }

    private fun loadNintendoIcon(
        context: Context,
        game: Game,
    ): Icon =
        Icon(DocumentFileParser.readNintendoIcon(context, Uri.parse(game.fileUri), game.fileName)?.let { toBitmap(it) })

    private fun toBitmap(icon: NintendoIconScanner.Icon): Bitmap =
        Bitmap.createBitmap(icon.pixels, icon.side, icon.side, Bitmap.Config.ARGB_8888)

    private fun decode(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth !in 1..MAX_ICON_SIDE || bounds.outHeight !in 1..MAX_ICON_SIDE) return null
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }

    private fun keyOf(game: Game): String = "${game.fileUri}|${game.fileName}"
}
