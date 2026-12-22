package com.swordfish.lemuroid.lib.game

import android.os.ParcelFileDescriptor
import com.swordfish.lemuroid.lib.library.StorageFilesMerger
import com.swordfish.lemuroid.lib.storage.RomFiles
import com.swordfish.lemuroid.lib.storage.scanner.FileDiscSource
import java.io.File

internal object Ps2DiscFiles {
    private const val MAX_DESCRIPTOR_BYTES = 256L * 1024L
    private const val MAX_DEPTH = 2
    private val TRACK_LIST_EXTENSIONS = setOf("cue", "ccd")
    private val DESCRIPTOR_EXTENSIONS = TRACK_LIST_EXTENSIONS + "m3u"
    private val DISC_IMAGE_EXTENSIONS = setOf("bin", "img", "iso", "mdf")

    fun resolve(romFiles: RomFiles): RomFiles {
        return when (romFiles) {
            is RomFiles.Standard -> RomFiles.Standard(resolveFiles(romFiles.files))
            is RomFiles.Virtual ->
                RomFiles.Virtual(
                    withDiscImageFirst(
                        files = romFiles.files,
                        nameOf = { it.filePath.substringAfterLast('/') },
                        readLines = { readLines(it.fd) },
                    ),
                )
        }
    }

    private fun resolveFiles(files: List<File>): List<File> {
        val primary = files.firstOrNull() ?: return files
        if (primary.name.extension() !in DESCRIPTOR_EXTENSIONS) return files
        val candidates =
            if (files.size > 1) {
                files
            } else {
                val siblings = primary.parentFile?.listFiles().orEmpty().filter { it.isFile && it != primary }
                files + siblings.sortedBy { it.name }
            }
        val resolved = withDiscImageFirst(candidates, { it.name }, { readLines(it) })
        return if (resolved.first() == primary) files else resolved
    }

    internal fun <T> withDiscImageFirst(
        files: List<T>,
        nameOf: (T) -> String,
        readLines: (T) -> List<String>,
    ): List<T> {
        val primary = files.firstOrNull() ?: return files
        val image = findDiscImage(primary, files, nameOf, readLines, 0) ?: return files
        return if (image == primary) files else listOf(image) + files.filter { it != image }
    }

    private fun <T> findDiscImage(
        file: T,
        files: List<T>,
        nameOf: (T) -> String,
        readLines: (T) -> List<String>,
        depth: Int,
    ): T? {
        if (depth > MAX_DEPTH) return null
        val name = nameOf(file)
        val fileWithName = { wanted: String -> files.firstOrNull { nameOf(it).equals(wanted, ignoreCase = true) } }
        return when (name.extension()) {
            "cue" ->
                runCatching { StorageFilesMerger.parseCueFileLines(readLines(file)) }.getOrDefault(emptyList())
                    .firstNotNullOfOrNull { fileWithName(it) }
                    ?: files.firstOrNull { nameOf(it).extension() in DISC_IMAGE_EXTENSIONS }
            "ccd" -> fileWithName("${name.substringBeforeLast('.')}.img")
            "m3u" -> {
                val discs = runCatching { StorageFilesMerger.parseM3ULines(readLines(file)) }.getOrDefault(emptyList())
                if (discs.none { it.extension() in TRACK_LIST_EXTENSIONS }) {
                    file
                } else {
                    discs.firstNotNullOfOrNull { fileWithName(it) }
                        ?.let { findDiscImage(it, files, nameOf, readLines, depth + 1) }
                }
            }
            else -> file
        }
    }

    private fun String.extension(): String = substringAfterLast('.', "").lowercase()

    private fun readLines(file: File): List<String> {
        return if (file.length() <= MAX_DESCRIPTOR_BYTES) file.readLines() else emptyList()
    }

    private fun readLines(descriptor: ParcelFileDescriptor): List<String> {
        val size = descriptor.statSize
        if (size !in 1L..MAX_DESCRIPTOR_BYTES) return emptyList()
        val bytes =
            ParcelFileDescriptor.AutoCloseInputStream(descriptor.dup()).use { stream ->
                FileDiscSource(stream.channel).read(0L, size.toInt())
            }
        return bytes?.let { String(it).lines() }.orEmpty()
    }
}
