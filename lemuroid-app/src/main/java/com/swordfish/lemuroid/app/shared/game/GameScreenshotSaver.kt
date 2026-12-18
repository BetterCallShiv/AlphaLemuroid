package com.swordfish.lemuroid.app.shared.game

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.swordfish.lemuroid.lib.library.GameSystem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal object GameScreenshotSaver {
    private const val SCREENSHOT_ALBUM = "AlphaLemuroid"

    suspend fun saveScreenshot(
        context: Context,
        gameTitle: String,
        systemId: String,
        bitmap: Bitmap,
    ): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val fileName = buildFileName(context, gameTitle, systemId)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    saveViaMediaStore(context, fileName, bitmap)
                } else {
                    saveLegacyFile(context, fileName, bitmap)
                }
            }.onFailure {
                Timber.e(it, "Failed saving screenshot for %s (%s)", gameTitle, systemId)
            }.also {
                if (!bitmap.isRecycled) {
                    bitmap.recycle()
                }
            }
        }

    private fun buildFileName(
        context: Context,
        gameTitle: String,
        systemId: String,
    ): String {
        val sanitizedTitle = sanitizeSegment(gameTitle, 64, "Game")
        val rawPlatform =
            runCatching { context.getString(GameSystem.findById(systemId).shortTitleResId) }
                .getOrDefault(systemId)
        val sanitizedPlatform = sanitizeSegment(rawPlatform, 16, "SYSTEM").uppercase(Locale.US)
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        return "${SCREENSHOT_ALBUM}_${sanitizedTitle}_${sanitizedPlatform}_$timestamp.png"
    }

    private fun sanitizeSegment(
        raw: String,
        maxLength: Int,
        fallback: String,
    ): String =
        raw
            .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
            .trim()
            .replace(Regex("\\s+"), "_")
            .take(maxLength)
            .ifEmpty { fallback }

    private fun saveViaMediaStore(
        context: Context,
        fileName: String,
        bitmap: Bitmap,
    ): String {
        val relativePath = "${Environment.DIRECTORY_PICTURES}/$SCREENSHOT_ALBUM"
        val values =
            ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, relativePath)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        val resolver = context.contentResolver
        val uri =
            resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Failed to create MediaStore screenshot entry")
        try {
            resolver.openOutputStream(uri)?.use { out ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    "Failed to encode screenshot PNG"
                }
            } ?: error("Failed to open MediaStore output stream")
            val finalized =
                ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
            resolver.update(uri, finalized, null, null)
            return "Pictures/$SCREENSHOT_ALBUM"
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
    }

    @Suppress("DEPRECATION")
    private fun saveLegacyFile(
        context: Context,
        fileName: String,
        bitmap: Bitmap,
    ): String {
        val hasLegacyWrite =
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ) == PackageManager.PERMISSION_GRANTED &&
                Environment.getExternalStorageState() == Environment.MEDIA_MOUNTED

        val (dir, displayFolder, scanMedia) =
            if (hasLegacyWrite) {
                Triple(
                    File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                        SCREENSHOT_ALBUM,
                    ),
                    "Pictures/$SCREENSHOT_ALBUM",
                    true,
                )
            } else {
                Triple(
                    File(
                        context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
                            ?: File(context.filesDir, "Pictures"),
                        SCREENSHOT_ALBUM,
                    ),
                    "App Pictures/$SCREENSHOT_ALBUM",
                    false,
                )
            }

        if (!dir.exists()) {
            check(dir.mkdirs()) { "Failed to create screenshot directory: ${dir.absolutePath}" }
        }
        val outFile = File(dir, fileName)
        outFile.outputStream().use { out ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                "Failed to encode screenshot PNG"
            }
        }
        if (scanMedia) {
            MediaScannerConnection.scanFile(
                context,
                arrayOf(outFile.absolutePath),
                arrayOf("image/png"),
                null,
            )
        }
        return displayFolder
    }
}
