package com.swordfish.lemuroid.lib.library

import android.content.Context
import android.net.Uri
import android.os.StatFs
import com.swordfish.lemuroid.lib.bios.VitaFirmware
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.storage.local.ExternalStorageHelper
import com.swordfish.lemuroid.lib.storage.scanner.ParamSfo
import com.swordfish.lemuroid.lib.storage.scanner.VitaScanner
import timber.log.Timber
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipFile

object VitaInstallation {
    const val RUN_MODE_KEY = "vita3k_pkg_mode"
    const val RUN_MODE_RUN = "run"
    const val RUN_MODE_INSTALL = "install"

    private const val FOLDER = "vita3k"
    private const val PKG_EXTENSION = "pkg"
    private const val CONTENT_ID_DASH = 6
    private const val CONTENT_ID_TITLE_START = 7
    private const val CONTENT_ID_TITLE_END = 16
    private val deletingTitleIds = ConcurrentHashMap.newKeySet<String>()

    fun tryBeginDeletingTitleData(titleId: String): Boolean = deletingTitleIds.add(titleId)

    fun endDeletingTitleData(titleId: String) {
        deletingTitleIds.remove(titleId)
    }

    fun isDeletingTitleData(titleId: String?): Boolean = titleId != null && titleId in deletingTitleIds

    enum class Format { PKG, ARCHIVE, FOLDER }

    data class Content(
        val titleId: String?,
        val format: Format,
        val installBytes: Long,
    )

    fun isVita(game: Game): Boolean = game.systemId == SystemID.PSVITA.dbname

    fun realFile(game: Game): File? = ExternalStorageHelper.resolveUriToFile(Uri.parse(game.fileUri))?.takeIf { it.isFile }

    fun formatOf(fileName: String): Format =
        when {
            fileName.substringAfterLast('.', "").equals(PKG_EXTENSION, ignoreCase = true) -> Format.PKG
            VitaScanner.isEboot(fileName) -> Format.FOLDER
            else -> Format.ARCHIVE
        }

    fun readContent(
        context: Context,
        game: Game,
    ): Content? = readGame(context, game, true)

    fun readTitleId(
        context: Context,
        game: Game,
    ): String? = readGame(context, game, false)?.titleId

    private fun readGame(
        context: Context,
        game: Game,
        withSize: Boolean,
    ): Content? {
        realFile(game)?.let { file ->
            return runCatching { readFile(file, file.name, withSize) }
                .onFailure { Timber.w(it, "Failed reading Vita game file: %s", game.fileName) }
                .getOrNull()
        }
        if (formatOf(game.fileName) == Format.FOLDER) return null
        return runCatching {
            context.contentResolver.openFileDescriptor(Uri.parse(game.fileUri), "r")?.use { descriptor ->
                readFile(
                    file = File("/proc/self/fd/${descriptor.fd}"),
                    fileName = game.fileName,
                    withSize = withSize,
                    sizeHint = descriptor.statSize.takeIf { it > 0L },
                )
            }
        }.onFailure {
            Timber.w(it, "Failed reading Vita game via descriptor: %s", game.fileName)
        }.getOrNull()
    }

    private fun readFile(
        file: File,
        fileName: String,
        withSize: Boolean,
        sizeHint: Long? = null,
    ): Content {
        return when (val format = formatOf(fileName)) {
            Format.PKG -> {
                val detection = file.inputStream().buffered().use { VitaScanner.detectPkg(it) }
                Content(titleIdOf(detection), format, sizeHint ?: file.length())
            }
            Format.FOLDER -> {
                val folder = file.parentFile
                val size = if (withSize) folder?.let { directoryBytes(it) } ?: 0L else 0L
                Content(titleIdOf(VitaScanner.detectEboot(file)), format, size)
            }
            Format.ARCHIVE ->
                ZipFile(file).use { zip ->
                    val entries = zip.entries().toList().filterNot { it.isDirectory }
                    val roots = VitaScanner.findArchiveContentRoots(entries.map { it.name })
                    val detection =
                        VitaScanner.detectArchive(roots) { entryName ->
                            zip.getEntry(entryName)
                                ?.takeIf { it.size in 1..ParamSfo.MAX_SIZE.toLong() }
                                ?.let { entry -> zip.getInputStream(entry).use { readBoundedBytes(it, ParamSfo.MAX_SIZE) } }
                        }
                    Content(titleIdOf(detection), format, entries.sumOf { it.size.coerceAtLeast(0L) })
                }
        }
    }

    private fun readBoundedBytes(
        input: java.io.InputStream,
        maxBytes: Int,
    ): ByteArray? {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) return null
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    private fun titleIdOf(detection: VitaScanner.Detection): String? =
        (detection as? VitaScanner.Detection.Game)?.titleId?.takeIf { ParamSfo.isTitleId(it) }

    fun availableBytes(systemDir: File): Long? {
        val root = File(systemDir, FOLDER).takeIf { it.isDirectory } ?: systemDir
        return runCatching { StatFs(root.path).availableBytes }.getOrNull()
    }

    fun requiredInstallBytes(
        systemDir: File,
        content: Content,
    ): Long {
        val firmware = if (VitaFirmware.hasPendingInstall(systemDir)) VitaFirmware.INSTALL_BYTES else 0L
        return content.installBytes + firmware
    }

    fun isInstalled(
        systemDir: File,
        titleId: String?,
    ): Boolean {
        if (!ParamSfo.isTitleId(titleId)) return false
        val root = File(systemDir, FOLDER)
        return File(root, "ux0/app/$titleId/eboot.bin").isFile &&
            !File(root, "ux0/libretro_pkg/lazy_$titleId").exists()
    }

    fun titleDataBytes(
        systemDir: File,
        titleId: String?,
    ): Long {
        if (!ParamSfo.isTitleId(titleId)) return 0L
        return titleDataDirectories(File(systemDir, FOLDER), titleId!!).sumOf { directoryBytes(it) }
    }

    fun removeTitleData(
        systemDir: File,
        titleId: String?,
    ): Boolean {
        if (!ParamSfo.isTitleId(titleId)) return false
        val root = File(systemDir, FOLDER).takeIf { it.isDirectory } ?: return true
        val rootPath = root.canonicalPath + File.separator
        val notes = File(root, "ux0/libretro_pkg")
        notes.listFiles()
            ?.filter { it.isFile && (isInstallMarkerOf(it.name, titleId!!) || it.name == "patch_$titleId") }
            ?.forEach { it.delete() }
        val removed =
            titleDataDirectories(root, titleId!!)
                .filter { it.exists() && it.canonicalPath.startsWith(rootPath) }
                .map { it.deleteRecursively() }
                .all { it }
        if (removed) {
            File(notes, "lazy_$titleId").delete()
        }
        Timber.i("Removed Vita title data for %s (removed=%s)", titleId, removed)
        return removed
    }

    private fun isInstallMarkerOf(
        name: String,
        titleId: String,
    ): Boolean =
        name.length > CONTENT_ID_TITLE_END &&
            name[CONTENT_ID_DASH] == '-' &&
            name.substring(CONTENT_ID_TITLE_START, CONTENT_ID_TITLE_END) == titleId

    private fun titleDataDirectories(
        root: File,
        titleId: String,
    ): List<File> {
        val fixed =
            listOf(
                "ux0/app/$titleId",
                "ux0/patch/$titleId",
                "ux0/addcont/$titleId",
                "ux0/license/$titleId",
                "ux0/libretro_pkg/off/patch/$titleId",
                "ux0/libretro_pkg/off/addcont/$titleId",
                "cache/shaders/$titleId",
            ).map { File(root, it) }
        val persistentCache =
            File(root, "cache/pkg").listFiles()
                ?.filter { it.isDirectory && (it.name == titleId || it.name.startsWith("${titleId}_")) }
                .orEmpty()
        return fixed + persistentCache
    }

    private fun directoryBytes(directory: File): Long =
        directory.walkTopDown().filter { it.isFile }.sumOf { it.length() }
}
