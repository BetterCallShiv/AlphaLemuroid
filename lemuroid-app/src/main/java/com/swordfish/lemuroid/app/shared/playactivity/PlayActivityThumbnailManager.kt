package com.swordfish.lemuroid.app.shared.playactivity

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Scale
import com.swordfish.lemuroid.app.shared.covers.CoverUtils
import com.swordfish.lemuroid.app.shared.covers.GameIcons
import com.swordfish.lemuroid.common.bitmap.cropToSquare
import com.swordfish.lemuroid.common.bitmap.toBitmap
import com.swordfish.lemuroid.lib.library.LibraryGameArchiveManager
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale

object PlayActivityThumbnailManager {
    const val DIRECTORY_NAME = "session_thumbs"
    private const val PREFS_NAME = "session_thumbnail_signatures"
    private const val THUMB_SIZE_PX = 128
    private const val WEBP_QUALITY = 75

    sealed class ThumbnailResult {
        data class Ready(val key: String) : ThumbnailResult()

        data object NoArtwork : ThumbnailResult()

        data object Failed : ThumbnailResult()
    }

    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun refreshForGameAsync(
        context: Context,
        retrogradeDb: RetrogradeDatabase,
        game: Game,
        onlyIfTracked: Boolean = true,
    ) {
        val appContext = context.applicationContext
        backgroundScope.launch {
            runCatching {
                if (onlyIfTracked) {
                    val hasExistingFile = existingFileForKey(appContext, keyForGame(game)) != null
                    if (!hasExistingFile && retrogradeDb.playSessionDao().selectIdsForGameSync(game.id).isEmpty()) {
                        return@runCatching
                    }
                }
                when (val result = ensureThumbnail(appContext, game)) {
                    is ThumbnailResult.Ready ->
                        retrogradeDb.playSessionDao().updateThumbnailKeyForGame(game.id, result.key)
                    ThumbnailResult.NoArtwork ->
                        retrogradeDb.playSessionDao().clearThumbnailKeyForGame(game.id)
                    ThumbnailResult.Failed -> Unit
                }
            }
        }
    }

    fun thumbsDirectory(context: Context): File = File(context.applicationContext.filesDir, DIRECTORY_NAME)

    fun keyForGame(game: Game): String {
        val identity = LibraryGameArchiveManager.identityName(game).lowercase(Locale.ROOT)
        val raw =
            if (game.systemId == SystemID.J2ME.dbname) {
                "${game.systemId}|$identity|${game.title.lowercase(Locale.ROOT)}"
            } else {
                "${game.systemId}|$identity"
            }
        return MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray(Charsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
    }

    fun fileForKey(
        context: Context,
        key: String?,
    ): File? {
        val safeKey = key?.takeIf { it.isNotEmpty() && it.all { c -> c.isLetterOrDigit() || c == '_' || c == '-' } }
            ?: return null
        return File(thumbsDirectory(context), "$safeKey.webp")
    }

    fun existingFileForKey(
        context: Context,
        key: String?,
    ): File? = fileForKey(context, key)?.takeIf { it.isFile && it.length() > 0L }

    fun artworkSignature(
        context: Context,
        game: Game,
    ): String {
        val appContext = context.applicationContext
        val prefersIcon = GameIcons.isPreferred(game, GameIcons.getPreferredSystems(appContext))
        val customStamp = uriSignature(game.customCoverUri)
        val scrapedStamp = uriSignature(game.resolvedCoverFrontUrl())
        return "$prefersIcon|$customStamp|$scrapedStamp"
    }

    fun isFresh(
        context: Context,
        game: Game,
        thumbnailKey: String?,
    ): Boolean {
        val appContext = context.applicationContext
        val expectedKey = keyForGame(game)
        if (thumbnailKey != expectedKey) return false
        val file = existingFileForKey(appContext, expectedKey) ?: return false
        if (!file.isFile) return false
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(expectedKey, null) == artworkSignature(appContext, game)
    }

    fun needsRefresh(
        context: Context,
        game: Game,
        thumbnailKey: String?,
    ): Boolean = !isFresh(context, game, thumbnailKey)

    suspend fun ensureThumbnail(
        context: Context,
        game: Game,
    ): ThumbnailResult =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            val key = keyForGame(game)
            val targetFile = fileForKey(appContext, key) ?: return@withContext ThumbnailResult.Failed
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val prefersIcon = GameIcons.isPreferred(game, GameIcons.getPreferredSystems(appContext))
            val signature = artworkSignature(appContext, game)

            if (targetFile.isFile && targetFile.length() > 0L && prefs.getString(key, null) == signature) {
                return@withContext ThumbnailResult.Ready(key)
            }

            val candidates = listOfNotNull(game.customCoverUri, game.resolvedCoverFrontUrl()).distinct()
            val hasIcon = GameIcons.isSupported(game) && GameIcons.load(appContext, game).bitmap != null

            if (candidates.isEmpty() && !hasIcon) {
                if (targetFile.exists()) {
                    targetFile.delete()
                }
                if (prefs.contains(key)) {
                    prefs.edit().remove(key).apply()
                }
                _revision.value = _revision.value + 1L
                return@withContext ThumbnailResult.NoArtwork
            }

            val bitmap = loadThumbnailBitmap(appContext, game, prefersIcon, candidates, hasIcon)
                ?: return@withContext ThumbnailResult.Failed

            val scaled =
                if (bitmap.width > THUMB_SIZE_PX || bitmap.height > THUMB_SIZE_PX) {
                    Bitmap.createScaledBitmap(bitmap, THUMB_SIZE_PX, THUMB_SIZE_PX, true)
                } else {
                    bitmap
                }

            val saved = saveCompressedWebp(targetFile, scaled)
            if (scaled !== bitmap) {
                scaled.recycle()
            }
            if (saved) {
                prefs.edit().putString(key, signature).apply()
                _revision.value = _revision.value + 1L
                ThumbnailResult.Ready(key)
            } else {
                ThumbnailResult.Failed
            }
        }

    suspend fun pruneOrphaned(
        context: Context,
        activeKeys: Set<String>,
    ) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val dir = thumbsDirectory(appContext)
        if (!dir.isDirectory) return@withContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        var prefsChanged = false
        var deletedAny = false
        dir.listFiles()?.forEach { file ->
            if (!file.isFile) return@forEach
            val key = file.nameWithoutExtension
            if (key !in activeKeys) {
                if (file.delete()) {
                    deletedAny = true
                }
                if (prefs.contains(key)) {
                    editor.remove(key)
                    prefsChanged = true
                }
            }
        }
        if (prefsChanged) {
            editor.apply()
        }
        if (deletedAny) {
            _revision.value = _revision.value + 1L
        }
    }

    private fun localFileFromUri(uriString: String): File? {
        val path =
            when {
                uriString.startsWith("file://") -> runCatching { Uri.parse(uriString).path }.getOrNull()
                uriString.startsWith("/") -> uriString
                else -> null
            } ?: return null
        return File(path).takeIf { it.isFile }
    }

    private fun uriSignature(uriString: String?): String {
        if (uriString.isNullOrBlank()) return ""
        val file = localFileFromUri(uriString) ?: return uriString
        return "$uriString@${file.lastModified()}:${file.length()}"
    }

    private suspend fun loadThumbnailBitmap(
        appContext: Context,
        game: Game,
        prefersIcon: Boolean,
        candidates: List<String>,
        hasIcon: Boolean,
    ): Bitmap? {
        if (prefersIcon && hasIcon) {
            return runCatching {
                CoverUtils.getFallbackDrawable(appContext, game).toBitmap(THUMB_SIZE_PX, THUMB_SIZE_PX)
            }.getOrNull()
        }

        for (coverUrl in candidates) {
            val loaded = loadSquareCoverBitmap(appContext, coverUrl)
            if (loaded != null) return loaded
        }

        if (hasIcon) {
            return runCatching {
                CoverUtils.getFallbackDrawable(appContext, game).toBitmap(THUMB_SIZE_PX, THUMB_SIZE_PX)
            }.getOrNull()
        }

        return null
    }

    private suspend fun loadSquareCoverBitmap(
        appContext: Context,
        coverUrl: String,
    ): Bitmap? =
        runCatching {
            val localFile = localFileFromUri(coverUrl)
            val requestBuilder =
                ImageRequest.Builder(appContext)
                    .data(localFile ?: coverUrl)
                    .size(THUMB_SIZE_PX, THUMB_SIZE_PX)
                    .scale(Scale.FILL)
                    .allowHardware(false)
            if (localFile != null) {
                requestBuilder
                    .memoryCachePolicy(CachePolicy.DISABLED)
                    .diskCachePolicy(CachePolicy.DISABLED)
            }
            val result = appContext.imageLoader.execute(requestBuilder.build()) as? SuccessResult
                ?: return@runCatching null
            val drawable = result.drawable
            val bitmap =
                (drawable as? BitmapDrawable)?.bitmap
                    ?: drawable.toBitmap(THUMB_SIZE_PX, THUMB_SIZE_PX)
            bitmap.cropToSquare()
        }.getOrNull()

    private fun saveCompressedWebp(
        targetFile: File,
        bitmap: Bitmap,
    ): Boolean =
        runCatching {
            targetFile.parentFile?.mkdirs()
            val tmpFile = File(targetFile.parentFile, "${targetFile.name}.${System.nanoTime()}.tmp")
            val format =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
            FileOutputStream(tmpFile).use { out ->
                bitmap.compress(format, WEBP_QUALITY, out)
            }
            if (targetFile.exists()) {
                targetFile.delete()
            }
            if (!tmpFile.renameTo(targetFile)) {
                tmpFile.copyTo(targetFile, overwrite = true)
                tmpFile.delete()
            }
            targetFile.isFile && targetFile.length() > 0L
        }.getOrDefault(false)
}
