package com.swordfish.lemuroid.lib.saves

import com.swordfish.lemuroid.lib.storage.NomediaManager
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.CRC32

object JavaGameSaves {
    const val REPLACED_SAVES_FOLDER = "nano_j2me-previous"
    const val COPIED_SAVE_TEMP_FOLDER = "nano_j2me-copied.tmp"
    const val RESTORED_SAVES_TEMP_FOLDER = "nano_j2me-restored.tmp"
    private const val SAVES_FOLDER = "nano_j2me"
    private const val EMPTY_NAME_FOLDER = "game"
    private const val FORBIDDEN_CHARACTERS = "/\\:*?\"<>|"
    private const val MAX_FOLDER_NAME_BYTES = 96
    private const val MAX_REPLACED_FOLDERS = 3

    fun folderNameOf(fileName: String): String {
        val name = fileName.substringAfterLast('/')
        val lastDot = name.lastIndexOf('.')
        val stem = if (lastDot > 0) name.substring(0, lastDot) else name
        val end = stem.trimEnd('.', ' ').length
        val folderName = StringBuilder()
        var usedBytes = 0
        var changed = false
        var index = 0
        while (index < stem.length) {
            val codePoint = stem.codePointAt(index)
            val isReplaced =
                index >= end ||
                    (index == 0 && codePoint == '.'.code) ||
                    codePoint < 0x20 ||
                    codePoint == 0x7F ||
                    (codePoint < 0x80 && codePoint.toChar() in FORBIDDEN_CHARACTERS)
            val width = if (isReplaced) 1 else utf8WidthOf(codePoint)
            if (usedBytes + width > MAX_FOLDER_NAME_BYTES) {
                changed = true
                break
            }
            if (isReplaced) {
                folderName.append('_')
                changed = true
            } else {
                folderName.appendCodePoint(codePoint)
            }
            usedBytes += width
            index += Character.charCount(codePoint)
        }
        if (folderName.isEmpty()) return EMPTY_NAME_FOLDER
        if (changed) {
            val checksum = CRC32().apply { update(stem.toByteArray(Charsets.UTF_8)) }.value
            folderName.append("-%08x".format(Locale.ROOT, checksum))
        }
        return folderName.toString()
    }

    fun hasSaves(
        savesDirectory: File,
        fileName: String,
    ): Boolean = filesOf(folderOf(savesDirectory, fileName)).isNotEmpty()

    fun lastModified(
        savesDirectory: File,
        fileName: String,
    ): Long? = filesOf(folderOf(savesDirectory, fileName)).maxOfOrNull { it.lastModified() }

    fun copyForRenamedGame(
        savesDirectory: File,
        oldFileName: String,
        newFileName: String,
    ) {
        val source = folderOf(savesDirectory, oldFileName)
        val target = folderOf(savesDirectory, newFileName)
        if (source.name == target.name) return
        if (filesOf(source).isEmpty() || filesOf(target).isNotEmpty()) return
        val tempFolder = File(savesDirectory, COPIED_SAVE_TEMP_FOLDER)
        try {
            tempFolder.deleteRecursively()
            copyFolder(source, tempFolder)
            moveFolder(tempFolder, target)
        } finally {
            tempFolder.deleteRecursively()
        }
        Timber.i("Copied the Java save %s to %s", source.name, target.name)
    }

    fun isSavePath(relativePath: String): Boolean =
        relativePath.startsWith("$SAVES_FOLDER/") && relativePath.count { it == '/' } > 1

    fun restoreFolders(
        savesDirectory: File,
        overwrite: Boolean,
    ): Int {
        val replacedSaves = ReplacedSaves(savesDirectory)
        var restoredFiles = 0
        File(savesDirectory, "$RESTORED_SAVES_TEMP_FOLDER/$SAVES_FOLDER").listFiles().orEmpty().forEach { restored ->
            val files = filesOf(restored)
            if (files.isEmpty()) return@forEach
            val target = File(savesDirectory, "$SAVES_FOLDER/${restored.name}")
            if (filesOf(target).isNotEmpty()) {
                if (!overwrite) return@forEach
                if (!hasSameFiles(restored, target)) replacedSaves.keepCopy(target)
            }
            moveFolder(restored, target)
            restoredFiles += files.size
        }
        return restoredFiles
    }

    fun findFolder(
        savesDirectory: File,
        file: File,
    ): File? {
        val savesFolder = File(savesDirectory, SAVES_FOLDER)
        return generateSequence(file.parentFile) { it.parentFile }.firstOrNull { it.parentFile == savesFolder }
    }

    fun filesOf(folder: File): List<File> =
        folder.walkTopDown().filter { it.isFile && !NomediaManager.isNomediaFile(it) }.toList()

    fun hasSameFiles(
        first: File,
        second: File,
    ): Boolean {
        val firstFiles = filesOf(first).associateBy { it.relativeTo(first).path }
        val secondFiles = filesOf(second).associateBy { it.relativeTo(second).path }
        return firstFiles.keys == secondFiles.keys &&
            firstFiles.all { (path, file) ->
                val other = secondFiles.getValue(path)
                file.length() == other.length() && file.readBytes().contentEquals(other.readBytes())
            }
    }

    internal fun folderOf(
        savesDirectory: File,
        fileName: String,
    ): File = File(savesDirectory, "$SAVES_FOLDER/${folderNameOf(fileName)}")

    private fun utf8WidthOf(codePoint: Int): Int =
        when {
            codePoint < 0x80 -> 1
            codePoint < 0x800 -> 2
            codePoint < 0x10000 -> 3
            else -> 4
        }

    private fun copyFolder(
        source: File,
        target: File,
    ) {
        filesOf(source).forEach { file ->
            val copy = File(target, file.relativeTo(source).path)
            copy.parentFile?.mkdirs()
            file.inputStream().use { input ->
                FileOutputStream(copy).use { output ->
                    input.copyTo(output)
                    output.fd.sync()
                }
            }
            copy.setLastModified(file.lastModified())
        }
    }

    private fun moveFolder(
        source: File,
        target: File,
    ) {
        target.deleteRecursively()
        target.parentFile?.mkdirs()
        if (!source.renameTo(target)) copyFolder(source, target)
    }

    class ReplacedSaves(private val savesDirectory: File) {
        private var folder: File? = null

        fun keepCopy(save: File) {
            val copyFolder = folder ?: createFolder().also { folder = it }
            copyFolder(save, File(copyFolder, save.name))
            Timber.i("Kept a copy of the Java save %s in %s", save.name, copyFolder.name)
        }

        private fun createFolder(): File {
            val root = File(savesDirectory, REPLACED_SAVES_FOLDER)
            val timestampFormat = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US)
            val created =
                generateSequence(System.currentTimeMillis()) { it + 1 }
                    .map { File(root, timestampFormat.format(Date(it))) }
                    .first { !it.exists() }
            if (!created.mkdirs()) throw IOException("Cannot create ${created.path}")
            root.listFiles().orEmpty()
                .filter { it.isDirectory && it != created }
                .sortedByDescending { it.name }
                .drop(MAX_REPLACED_FOLDERS - 1)
                .forEach { it.deleteRecursively() }
            return created
        }
    }
}
