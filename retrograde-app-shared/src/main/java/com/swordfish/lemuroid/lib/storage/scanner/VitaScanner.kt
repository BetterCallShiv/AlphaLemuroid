package com.swordfish.lemuroid.lib.storage.scanner

import timber.log.Timber
import java.io.File
import java.io.InputStream

object VitaScanner {
    const val PARAM_SFO_PATH = "sce_sys/param.sfo"
    const val ICON_PATH = "sce_sys/icon0.png"
    const val EBOOT_NAME = "eboot.bin"

    private const val PARAM_SFO_NAME = "param.sfo"
    private const val ICON_NAME = "icon0.png"

    private const val MAX_CONTENT_ROOTS = 8
    private const val LICENCE_FILE_NAME = "work.bin"
    private val LICENCE_EXTENSIONS = setOf("rif", "zrif")

    private const val PKG_HEADER_SIZE = 0xC0
    private const val PKG_HEAD_READ_SIZE = 64 * 1024
    private const val PKG_MAX_SFO_OFFSET = 16L * 1024L * 1024L
    private const val PKG_MAX_INFO_BLOCKS = 64
    private const val PKG_CONTENT_ID_OFFSET = 0x30
    private const val PKG_CONTENT_ID_SIZE = 0x30
    private const val PKG_TITLE_ID_START = 7
    private const val PKG_TITLE_ID_END = 16
    private const val PKG_INFO_CONTENT_TYPE = 2L
    private const val PKG_INFO_SFO = 14L
    private const val PKG_CONTENT_TYPE_GAME = 0x15L
    private const val PKG_CONTENT_TYPE_ADDITIONAL_CONTENT = 0x16L
    private val PKG_MAGIC = byteArrayOf(0x7F, 0x50, 0x4B, 0x47)

    sealed class Detection {
        object NotVita : Detection()

        object NotAGame : Detection()

        data class Game(val titleId: String?, val title: String?) : Detection()
    }

    data class ContentRoot(val paramSfoEntry: String, val hasEboot: Boolean)

    fun isLicenceFile(fileName: String): Boolean {
        val name = fileName.replace('\\', '/').substringAfterLast('/')
        return name.equals(LICENCE_FILE_NAME, ignoreCase = true) ||
            name.substringAfterLast('.', "").lowercase() in LICENCE_EXTENSIONS
    }

    fun isEboot(fileName: String): Boolean = fileName.equals(EBOOT_NAME, ignoreCase = true)

    fun findArchiveContentRoots(entryNames: Collection<String>): List<ContentRoot> {
        if (entryNames.none { it.endsWith(PARAM_SFO_NAME, ignoreCase = true) }) return emptyList()
        val names = HashMap<String, String>()
        entryNames.forEach { names.putIfAbsent(it.replace('\\', '/').lowercase(), it) }
        return names.keys
            .asSequence()
            .filter { it.endsWith(PARAM_SFO_PATH) }
            .map { it.removeSuffix(PARAM_SFO_PATH) }
            .filter { it.isEmpty() || it.endsWith("/") }
            .map { root -> root to ("$root$EBOOT_NAME" in names) }
            .sortedWith(compareBy({ !it.second }, { it.first }))
            .take(MAX_CONTENT_ROOTS)
            .map { (root, hasEboot) -> ContentRoot(names.getValue("$root$PARAM_SFO_PATH"), hasEboot) }
            .toList()
    }

    fun detectArchive(
        contentRoots: List<ContentRoot>,
        readEntry: (String) -> ByteArray?,
    ): Detection {
        if (contentRoots.isEmpty()) return Detection.NotVita
        val gameRoots = contentRoots.filter { it.hasEboot }
        if (gameRoots.isEmpty()) {
            val onlyExtraContent =
                contentRoots.any { root ->
                    runCatching { readEntry(root.paramSfoEntry)?.let { ParamSfo.parse(it) } }.getOrNull()?.isGame == false
                }
            return if (onlyExtraContent) Detection.NotAGame else Detection.NotVita
        }
        var unreadable = false
        for (root in gameRoots) {
            val info =
                runCatching { readEntry(root.paramSfoEntry)?.let { ParamSfo.parse(it) } }
                    .onFailure { Timber.w(it, "Failed parsing Vita archive param.sfo: %s", root.paramSfoEntry) }
                    .getOrNull()
            when {
                info == null -> unreadable = true
                info.isGame -> return Detection.Game(info.titleId, info.title)
            }
        }
        return if (unreadable) Detection.Game(null, null) else Detection.NotAGame
    }

    fun findArchiveIconEntry(entryNames: Collection<String>): String? {
        val roots = findArchiveContentRoots(entryNames)
        if (roots.isEmpty()) return null
        val candidates = roots.filter { it.hasEboot }.ifEmpty { roots }
        val names = HashMap<String, String>()
        entryNames.forEach { names.putIfAbsent(it.replace('\\', '/').lowercase(), it) }
        for (root in candidates) {
            val normalizedSfo = root.paramSfoEntry.replace('\\', '/').lowercase()
            val rootPrefix = normalizedSfo.removeSuffix(PARAM_SFO_PATH)
            names["$rootPrefix$ICON_PATH"]?.let { return it }
        }
        return null
    }

    fun findParamSfo(folder: File): File? {
        val direct = File(folder, PARAM_SFO_PATH)
        if (direct.isFile) return direct
        val sceSys =
            folder.listFiles()?.firstOrNull { it.isDirectory && it.name.equals("sce_sys", ignoreCase = true) }
                ?: return null
        return sceSys.listFiles()?.firstOrNull { it.isFile && it.name.equals(PARAM_SFO_NAME, ignoreCase = true) }
    }

    fun findIcon(folder: File): File? {
        val direct = File(folder, ICON_PATH)
        if (direct.isFile) return direct
        val sceSys =
            folder.listFiles()?.firstOrNull { it.isDirectory && it.name.equals("sce_sys", ignoreCase = true) }
                ?: return null
        return sceSys.listFiles()?.firstOrNull { it.isFile && it.name.equals(ICON_NAME, ignoreCase = true) }
    }

    fun detectEboot(eboot: File): Detection {
        val folder = eboot.parentFile ?: return Detection.NotVita
        val paramSfo = findParamSfo(folder) ?: return Detection.NotVita
        val info =
            runCatching {
                if (paramSfo.length() in 1..ParamSfo.MAX_SIZE.toLong()) ParamSfo.parse(paramSfo.readBytes()) else null
            }.onFailure {
                Timber.w(it, "Failed parsing Vita folder param.sfo: %s", paramSfo.absolutePath)
            }.getOrNull()
        return when {
            info == null -> Detection.Game(null, folder.name)
            info.isGame -> Detection.Game(info.titleId, info.title ?: folder.name)
            else -> Detection.NotAGame
        }
    }

    fun detectPkg(inputStream: InputStream): Detection {
        val head = readUpTo(inputStream, PKG_HEAD_READ_SIZE)
        if (head.size < PKG_HEADER_SIZE || !head.startsWith(PKG_MAGIC)) return Detection.NotVita

        val contentId =
            String(head, PKG_CONTENT_ID_OFFSET, PKG_CONTENT_ID_SIZE, Charsets.US_ASCII).substringBefore('\u0000')
        val contentIdTitleId =
            contentId
                .takeIf { it.length >= PKG_TITLE_ID_END }
                ?.substring(PKG_TITLE_ID_START, PKG_TITLE_ID_END)
                ?.takeIf { ParamSfo.isTitleId(it) }

        var contentType: Long? = null
        var sfoOffset = 0L
        var sfoSize = 0L
        var blockOffset = readUInt32BE(head, 0x08)
        val blockCount = minOf(readUInt32BE(head, 0x0C), PKG_MAX_INFO_BLOCKS.toLong()).toInt()
        for (i in 0 until blockCount) {
            if (blockOffset < PKG_HEADER_SIZE || blockOffset + 16 > head.size) break
            val offset = blockOffset.toInt()
            when (readUInt32BE(head, offset)) {
                PKG_INFO_CONTENT_TYPE -> contentType = readUInt32BE(head, offset + 8)
                PKG_INFO_SFO -> {
                    sfoOffset = readUInt32BE(head, offset + 8)
                    sfoSize = readUInt32BE(head, offset + 12)
                }
            }
            blockOffset += 8L + readUInt32BE(head, offset + 4)
        }

        when (contentType) {
            PKG_CONTENT_TYPE_GAME -> Unit
            PKG_CONTENT_TYPE_ADDITIONAL_CONTENT -> return Detection.NotAGame
            else -> return Detection.NotVita
        }

        val info =
            readPkgParamSfo(inputStream, head, sfoOffset, sfoSize)?.let {
                runCatching { ParamSfo.parse(it) }
                    .onFailure { err -> Timber.w(err, "Failed parsing Vita PKG param.sfo (titleId=%s)", contentIdTitleId) }
                    .getOrNull()
            }
        return when {
            info == null -> Detection.Game(contentIdTitleId, null)
            info.isGame -> Detection.Game(info.titleId ?: contentIdTitleId, info.title)
            else -> Detection.NotAGame
        }
    }

    private fun readPkgParamSfo(
        inputStream: InputStream,
        head: ByteArray,
        sfoOffset: Long,
        sfoSize: Long,
    ): ByteArray? {
        if (sfoSize <= 0L || sfoSize > ParamSfo.MAX_SIZE || sfoOffset < PKG_HEADER_SIZE) return null
        if (sfoOffset + sfoSize <= head.size) {
            return head.copyOfRange(sfoOffset.toInt(), (sfoOffset + sfoSize).toInt())
        }
        if (sfoOffset < head.size) {
            if (head.size < PKG_HEAD_READ_SIZE) return null
            val restSize = (sfoOffset + sfoSize - head.size).toInt()
            val rest = runCatching { readUpTo(inputStream, restSize) }.getOrNull() ?: return null
            if (rest.size != restSize) return null
            return head.copyOfRange(sfoOffset.toInt(), head.size) + rest
        }
        if (sfoOffset > PKG_MAX_SFO_OFFSET) return null
        return runCatching {
            if (!skipFully(inputStream, sfoOffset - head.size)) return@runCatching null
            readUpTo(inputStream, sfoSize.toInt()).takeIf { it.size.toLong() == sfoSize }
        }.getOrNull()
    }

    private fun ByteArray.startsWith(prefix: ByteArray): Boolean {
        if (size < prefix.size) return false
        for (i in prefix.indices) {
            if (this[i] != prefix[i]) return false
        }
        return true
    }

    private fun readUInt32BE(
        bytes: ByteArray,
        offset: Int,
    ): Long {
        return ((bytes[offset].toLong() and 0xFFL) shl 24) or
            ((bytes[offset + 1].toLong() and 0xFFL) shl 16) or
            ((bytes[offset + 2].toLong() and 0xFFL) shl 8) or
            (bytes[offset + 3].toLong() and 0xFFL)
    }

    private fun readUpTo(
        inputStream: InputStream,
        maxBytes: Int,
    ): ByteArray {
        val buffer = ByteArray(maxBytes)
        var total = 0
        while (total < maxBytes) {
            val read = inputStream.read(buffer, total, maxBytes - total)
            if (read <= 0) break
            total += read
        }
        return if (total < maxBytes) buffer.copyOf(total) else buffer
    }

    private fun skipFully(
        inputStream: InputStream,
        bytesToSkip: Long,
    ): Boolean {
        var remaining = bytesToSkip
        val scratch = ByteArray(4096)
        while (remaining > 0L) {
            val skipped = inputStream.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
                continue
            }
            val read = inputStream.read(scratch, 0, minOf(remaining, scratch.size.toLong()).toInt())
            if (read < 0) return false
            remaining -= read
        }
        return true
    }
}
