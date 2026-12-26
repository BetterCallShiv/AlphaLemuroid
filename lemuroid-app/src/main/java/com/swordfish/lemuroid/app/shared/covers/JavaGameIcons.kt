package com.swordfish.lemuroid.app.shared.covers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.storage.local.DocumentFileParser

object JavaGameIcons {
    private const val MAX_CACHED_ICONS = 512
    private const val MAX_ICON_SIDE = 1024

    class Icon(val bitmap: Bitmap?)

    private val icons = LruCache<String, Icon>(MAX_CACHED_ICONS)

    fun isJavaGame(game: Game): Boolean = game.systemId == SystemID.J2ME.dbname

    fun getCached(game: Game): Icon? = icons[keyOf(game)]

    fun load(
        context: Context,
        game: Game,
    ): Icon {
        getCached(game)?.let { return it }
        if (!isJavaGame(game)) return Icon(null)
        val bytes = DocumentFileParser.readJavaIcon(context, Uri.parse(game.fileUri), game.fileName)
        val icon = Icon(bytes?.let { decode(it) })
        if (bytes != null) icons.put(keyOf(game), icon)
        return icon
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth !in 1..MAX_ICON_SIDE || bounds.outHeight !in 1..MAX_ICON_SIDE) return null
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }

    private fun keyOf(game: Game): String = "${game.fileUri}|${game.fileName}"
}
