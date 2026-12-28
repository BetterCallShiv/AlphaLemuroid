package com.swordfish.lemuroid.app.mobile.feature.shortcuts

import android.app.ActivityManager
import android.content.Context
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Icon
import android.os.Build
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Scale
import com.swordfish.lemuroid.app.shared.covers.CoverUtils
import com.swordfish.lemuroid.app.shared.covers.GameIcons
import com.swordfish.lemuroid.app.shared.deeplink.DeepLink
import com.swordfish.lemuroid.common.bitmap.cropToSquare
import com.swordfish.lemuroid.common.bitmap.toBitmap
import com.swordfish.lemuroid.lib.library.db.entity.Game
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ShortcutsGenerator(
    private val appContext: Context,
) {
    suspend fun pinShortcutForGame(game: Game) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return
        }

        val shortcutManager = appContext.getSystemService(ShortcutManager::class.java)!!
        val bitmap = retrieveBitmap(game)

        val shortcutInfo =
            ShortcutInfo.Builder(appContext, "game_${game.id}")
                .setShortLabel(game.displayName())
                .setLongLabel(game.displayName())
                .setIntent(DeepLink.launchIntentForGame(appContext, game))
                .setIcon(Icon.createWithBitmap(bitmap))
                .build()

        shortcutManager.updateShortcuts(listOf(shortcutInfo))
        shortcutManager.requestPinShortcut(shortcutInfo, null)
    }

    private suspend fun retrieveBitmap(game: Game): Bitmap =
        withContext(Dispatchers.IO) {
            if (showsIcon(game)) return@withContext retrieveFallbackBitmap(game)
            val desiredSize = getDesiredIconSize()
            val candidates = listOfNotNull(game.customCoverUri, game.resolvedCoverFrontUrl()).distinct()
            for (coverUrl in candidates) {
                val bitmap = loadSquareBitmap(coverUrl, desiredSize)
                if (bitmap != null) return@withContext bitmap
            }
            retrieveFallbackBitmap(game)
        }

    private suspend fun loadSquareBitmap(
        coverUrl: String,
        desiredSize: Int,
    ): Bitmap? =
        runCatching {
            val request =
                ImageRequest.Builder(appContext)
                    .data(coverUrl)
                    .size(desiredSize, desiredSize)
                    .scale(Scale.FILL)
                    .allowHardware(false)
                    .build()
            val result = appContext.imageLoader.execute(request) as? SuccessResult ?: return@runCatching null
            val drawable = result.drawable
            val bitmap =
                (drawable as? BitmapDrawable)?.bitmap
                    ?: drawable.toBitmap(desiredSize, desiredSize)
            bitmap.cropToSquare()
        }.getOrNull()

    private fun showsIcon(game: Game): Boolean =
        GameIcons.isPreferred(game, GameIcons.getPreferredSystems(appContext)) &&
            GameIcons.load(appContext, game).bitmap != null

    private fun retrieveFallbackBitmap(game: Game): Bitmap {
        val desiredIconSize = getDesiredIconSize()
        GameIcons.load(appContext, game)
        return CoverUtils.getFallbackDrawable(appContext, game).toBitmap(desiredIconSize, desiredIconSize)
    }

    private fun getDesiredIconSize(): Int {
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager?
        return am?.launcherLargeIconSize ?: 256
    }

    fun supportShortcuts(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return false
        }

        val shortcutManager = appContext.getSystemService(ShortcutManager::class.java)!!
        return shortcutManager.isRequestPinShortcutSupported
    }
}
