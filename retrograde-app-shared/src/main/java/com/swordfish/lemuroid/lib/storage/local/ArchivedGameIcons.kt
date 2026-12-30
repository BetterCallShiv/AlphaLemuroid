package com.swordfish.lemuroid.lib.storage.local

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.VitaInstallation
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.storage.scanner.DiscIconDecoders
import com.swordfish.lemuroid.lib.storage.scanner.PlayStationDisc
import com.swordfish.lemuroid.lib.storage.scanner.VitaScanner
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest

object ArchivedGameIcons {
    private const val FOLDER_NAME = "archived_game_icons"
    private const val MAX_ICON_BYTES = 4L * 1024L * 1024L
    private val SYSTEMS = setOf(SystemID.DREAMCAST.dbname, SystemID.GAMECUBE.dbname, SystemID.PSP.dbname)
    private val ARCHIVE_EXTENSIONS = listOf(".zip", ".7z")

    fun isArchived(game: Game): Boolean =
        game.systemId in SYSTEMS &&
            ARCHIVE_EXTENSIONS.any { game.fileUri.endsWith(it, ignoreCase = true) } &&
            !game.fileName.endsWith(".pbp", ignoreCase = true)

    fun isVitaPackage(game: Game): Boolean =
        game.systemId == SystemID.PSVITA.dbname && game.fileName.endsWith(".pkg", ignoreCase = true)

    fun isRemembered(game: Game): Boolean = isArchived(game) || isVitaPackage(game)

    fun read(
        context: Context,
        game: Game,
    ): ByteArray? = iconFile(context, game).takeIf { it.isFile }?.readBytes()

    fun remember(
        context: Context,
        game: Game,
        files: List<File>,
    ) {
        if (!isArchived(game)) return
        save(context, game) { files.firstOrNull()?.let { readIcon(context, game, it) } }
    }

    fun rememberVitaPackage(
        context: Context,
        game: Game,
        systemDirectory: File,
    ) {
        if (!isVitaPackage(game)) return
        save(context, game) {
            VitaInstallation.readTitleId(context, game)
                ?.let { VitaScanner.findIcon(File(systemDirectory, "vita3k/ux0/app/$it")) }
                ?.takeIf { it.length() in 1L..MAX_ICON_BYTES }
                ?.readBytes()
                ?.takeIf { PlayStationDisc.isPng(it) }
        }
    }

    private fun save(
        context: Context,
        game: Game,
        readBytes: () -> ByteArray?,
    ) {
        val target = iconFile(context, game)
        if (target.isFile) return
        runCatching {
            val bytes = readBytes() ?: return
            target.parentFile?.mkdirs()
            val temporary = File.createTempFile("icon", null, target.parentFile)
            try {
                temporary.writeBytes(bytes)
                temporary.renameTo(target)
            } finally {
                temporary.delete()
            }
        }.onFailure {
            Timber.w(it, "Failed saving the icon of %s", game.fileName)
        }
    }

    private fun readIcon(
        context: Context,
        game: Game,
        file: File,
    ): ByteArray? {
        val uri = Uri.fromFile(file)
        return when (game.systemId) {
            SystemID.DREAMCAST.dbname -> DocumentFileParser.readDreamcastIcon(context, uri, file.name)?.let { toPng(it) }
            SystemID.GAMECUBE.dbname -> DocumentFileParser.readGameCubeIcon(context, uri, file.name)?.let { toPng(it) }
            else -> DocumentFileParser.readPspIcon(context, uri, file.name)
        }
    }

    private fun toPng(icon: DiscIconDecoders.DecodedIcon): ByteArray {
        val bitmap = Bitmap.createBitmap(icon.pixels, icon.width, icon.height, Bitmap.Config.ARGB_8888)
        return ByteArrayOutputStream().use { output ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
            output.toByteArray()
        }
    }

    private fun iconFile(
        context: Context,
        game: Game,
    ): File {
        val hash = MessageDigest.getInstance("SHA-1").digest("${game.fileUri}|${game.fileName}".toByteArray())
        return File(File(context.filesDir, FOLDER_NAME), hash.joinToString("") { "%02x".format(it) } + ".png")
    }
}
