package com.swordfish.lemuroid.lib.storage.local

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.swordfish.lemuroid.common.kotlin.ArchiveDirectoryEntry
import com.swordfish.lemuroid.common.kotlin.calculateCrc32
import com.swordfish.lemuroid.common.kotlin.extractEntryForUri
import com.swordfish.lemuroid.common.kotlin.extractEntryToFile
import com.swordfish.lemuroid.common.kotlin.listEntriesForUri
import com.swordfish.lemuroid.common.kotlin.moveToGameEntry
import com.swordfish.lemuroid.common.kotlin.openUriInputStream
import com.swordfish.lemuroid.common.kotlin.readEntryHeadForUri
import com.swordfish.lemuroid.common.kotlin.readZipDirectory
import com.swordfish.lemuroid.common.kotlin.toBufferedZipInputStream
import com.swordfish.lemuroid.common.kotlin.toStringCRC32
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.DataFile
import com.swordfish.lemuroid.lib.storage.BaseStorageFile
import com.swordfish.lemuroid.lib.storage.StorageFile
import com.swordfish.lemuroid.lib.storage.scanner.CompressedDiscSource
import com.swordfish.lemuroid.lib.storage.scanner.DiscIconDecoders
import com.swordfish.lemuroid.lib.storage.scanner.DiscSource
import com.swordfish.lemuroid.lib.storage.scanner.FileDiscSource
import com.swordfish.lemuroid.lib.storage.scanner.JarReader
import com.swordfish.lemuroid.lib.storage.scanner.JavaScanner
import com.swordfish.lemuroid.lib.storage.scanner.JavaScreenSize
import com.swordfish.lemuroid.lib.storage.scanner.NintendoIconScanner
import com.swordfish.lemuroid.lib.storage.scanner.ParamSfo
import com.swordfish.lemuroid.lib.storage.scanner.PlayStationDisc
import com.swordfish.lemuroid.lib.storage.scanner.SerialScanner
import com.swordfish.lemuroid.lib.storage.scanner.VitaScanner
import timber.log.Timber
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

object DocumentFileParser {
    private const val ARCHIVE_MAGIC_SIZE = 4
    private val ZIP_MAGIC = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
    private val SEVEN_ZIP_MAGIC = byteArrayOf(0x37, 0x7A, 0xBC.toByte(), 0xAF.toByte())
    private val PBP_MAGIC = byteArrayOf(0x00, 0x50, 0x42, 0x50)
    private val CHD_MAGIC = "MComprHD".toByteArray(Charsets.US_ASCII)
    private const val PSP_ICON_PATH = "PSP_GAME/ICON0.PNG"
    private const val DREAMCAST_ICON_NAME = "0GDTEX.PVR"
    private const val DREAMCAST_BASE_SECTOR = 45000L
    private const val MAX_DREAMCAST_PVR_BYTES = 1024 * 1024
    private const val PLAYLIST_EXTENSION = "m3u"
    private const val GAMECUBE_DISC_SIZE = 1_459_978_240L
    private val GAMECUBE_PACKED_EXTENSIONS = setOf("rvz", "ciso", "gcz")
    private const val MAX_DESCRIPTOR_BYTES = 256 * 1024
    private const val MAX_PLAYSTATION_ICON_BYTES = 2 * 1024 * 1024
    private const val MAX_ARCHIVED_PBP_ICON_END = 4L * 1024L * 1024L
    private const val MAX_ARCHIVED_DISC_HEAD_BYTES = 4 * 1024 * 1024
    private const val MAX_ZIP_ICON_OFFSET = 64L * 1024L * 1024L
    private const val MAX_SEVEN_ZIP_ICON_END = 16L * 1024L * 1024L
    private val sevenZipIconLock = Any()
    private const val MAX_CHECKED_ENTRIES = 32
    private const val MAX_DISC_CHECKED_ENTRIES = 128
    private const val MAX_SIZE_CRC32 = 1_000_000_000L
    private const val MAX_SIZE_DISC_OR_BIOS_CRC32 = 64L * 1024L * 1024L
    private const val MAX_SIZE_UNKNOWN_EXT_CRC32 = 4L * 1024L * 1024L
    private const val MAX_SIZE_ARCADE_SET = 128L * 1024L * 1024L
    private const val SINGLE_ROM_SIZE_RATIO = 0.9f
    private const val SERIAL_SCAN_MAX_BYTES_ISO = 64 * 1024
    private const val SERIAL_SCAN_MAX_BYTES_CSO = 256 * 1024
    private const val SERIAL_SCAN_MAX_BYTES_PBP = 2 * 1024 * 1024

    init {
        LibretroDroidSevenZipBackend.ensureRegistered()
    }

    private val ARCADE_FOLDER_NORMALIZE_REGEX = Regex("[\\-_]+|\\s+")

    private val ARCADE_EXACT_ONLY_FOLDERS = setOf("neogeo", "neo geo")

    private val ARCADE_SYSTEM_FOLDERS = setOf(
        SystemID.FBNEO.dbname.lowercase(),
        "fba",
        "finalburn neo",
        "final burn neo",
        SystemID.MAME2003PLUS.dbname.lowercase(),
        "mame2003 plus",
        "mame 2003 plus",
        "mame2003",
        "mame",
        "arcade",
        "neogeo",
        "neo geo",
        "cps1",
        "cps2",
        "cps3",
    )

    private val ARCADE_BIOS_STEMS = setOf(
        "neogeo",
        "neocdz",
        "pgm",
        "skns",
        "decocass",
        "isgsm",
        "playch10",
        "nss",
        "stvbios",
        "awbios",
        "naomi",
        "hng64",
        "qsound",
        "qsound_hle",
        "ym2608",
        "megatech",
        "aleck64",
        "konamigv",
        "konamigx",
        "taitogn",
    )

    private val GLOBAL_ARCADE_BIOS_STEMS = setOf(
        "neogeo",
        "neocdz",
    )

    private val NON_ROM_EXTENSIONS = setOf(
        "ips", "ups", "bps", "xdelta", "cht", "pnach", "ini", "txt", "nfo", "diz",
        "xml", "htm", "html", "png", "jpg", "jpeg", "bmp", "gif",
        "pdf", "sav", "srm", "state", "url", "zip", "rar", "7z", "tar", "gz",
        "rtf", "doc", "docx", "sfv", "md5", "sha1", "log"
    )

    private val NON_ROM_DOC_FILENAMES = setOf(
        "readme.md", "changelog.md", "license.md", "credits.md", "notes.md"
    )

    private val DISC_DESCRIPTOR_EXTENSIONS = setOf("cue", "gdi", "ccd")

    private val DISC_TRACK_EXTENSIONS = setOf(
        "bin", "raw", "iso", "img", "wav", "sub", "ccd", "cue", "gdi", "chd", "cdi"
    )

    private val SERIAL_SCAN_EXTENSIONS = setOf(
        "pbp", "iso", "bin", "cso", "zso", "img", "mdf", "3ds", "cci", "cxi", "app",
        "gcm", "tgc", "wbfs", "rvz", "wia", "ciso", "gcz", "wad",
    )

    private val NO_CRC32_EXTENSIONS = setOf(
        "chd", "cdi", "gdi", "cue", "ccd", "cso", "zso", "pbp", "m3u", "sbi",
        "zip", "7z", "rar", "cci", "cxi", "zcci", "zcxi", "z3dsx", "bcci", "bcxi", "app", "dosz",
        "gcm", "tgc", "wbfs", "rvz", "wia", "ciso", "gcz", "wad",
    )

    private val CRC32_CARTRIDGE_EXTENSIONS = setOf(
        "nes", "unh", "unf",
        "sfc", "smc", "fig", "bs",
        "gb", "gbc", "gbx", "sgb",
        "gba",
        "md", "smd", "gen", "sgd",
        "sms", "gg",
        "n64", "z64", "v64", "sm",
        "nds", "bcn", "ids",
        "a26", "a52", "a78",
        "lnx", "lyx", "bll", "o",
        "pce", "sgx",
        "ngp", "ngc",
        "ws", "wsc",
        "3ds",
        "32x", "sg", "sf", "vb", "vboy", "min", "vec",
        "col", "cv", "j64", "jag", "abs", "cof", "prg",
        "atr", "atx", "xfd", "dcm", "xex", "car", "cas",
        "mx1", "mx2", "ri", "dsk",
    )

    private val CRC32_SMALL_FILE_EXTENSIONS = setOf("bin", "iso", "img", "rom", "u2")

    private val KNOWN_ROM_EXTENSIONS = setOf(
        "gb", "gbc", "gba", "nes", "sfc", "smc", "fig", "bs", "gen", "smd", "md",
        "sms", "gg", "n64", "z64", "v64", "nds", "a26", "a52", "a78", "lnx",
        "pce", "ngp", "ngc", "npc", "ws", "wsc", "dosz", "3ds", "cci", "cxi", "zcci", "zcxi", "bcci", "bcxi", "3dsx", "z3dsx", "iso", "cso", "zso",
        "chd", "pbp", "32x", "sg", "sgx", "vb", "vboy", "min", "vec", "col", "cv", "cdi", "gdi", "cue",
        "j64", "jag", "abs", "cof", "prg", "rom",
        "atr", "atx", "xfd", "dcm", "xex", "car", "cas",
        "mx1", "mx2", "ri", "dsk",
        "gcm", "tgc", "wbfs", "rvz", "wia", "ciso", "gcz",
    )

    fun parseDocumentFile(
        context: Context,
        baseStorageFile: BaseStorageFile,
    ): StorageFile? {
        val isZip = baseStorageFile.extension.equals("zip", ignoreCase = true)
        val isSevenZip = baseStorageFile.extension.equals("7z", ignoreCase = true)
        val isVpk = baseStorageFile.extension.equals("vpk", ignoreCase = true)
        val isJar = baseStorageFile.extension.equals(JavaScanner.JAR_EXTENSION, ignoreCase = true)
        if ((isZip || isSevenZip) && isArcadeBiosArchive(baseStorageFile)) {
            Timber.d("Skipping arcade BIOS archive from game indexing: ${baseStorageFile.name}")
            return null
        }
        if (VitaScanner.isLicenceFile(baseStorageFile.name)) {
            Timber.d("Skipping PS Vita licence file from game indexing: ${baseStorageFile.name}")
            return null
        }
        return when {
            isZip && isArcadeArchive(baseStorageFile) -> parseArcadeFile(baseStorageFile)
            isSevenZip && isArcadeArchive(baseStorageFile) -> {
                Timber.d("Skipping unsupported .7z in arcade folder: ${baseStorageFile.name}")
                parseArcadeFile(baseStorageFile)
            }
            isZip -> {
                Timber.d("Detected zip file. ${baseStorageFile.name}")
                parseZipFile(context, baseStorageFile)
            }
            isSevenZip -> {
                Timber.d("Detected 7z file. ${baseStorageFile.name}")
                parseSevenZipFile(context, baseStorageFile)
            }
            isVpk -> {
                Timber.d("Detected vpk file. ${baseStorageFile.name}")
                val detection =
                    readZipDirectoryEntries(context, baseStorageFile)
                        ?.let { detectVitaArchive(context, baseStorageFile, it) }
                        ?: VitaScanner.Detection.NotVita
                resolveVitaDetection(baseStorageFile, detection) { parseStandardFile(context, baseStorageFile) }
            }
            isJar -> {
                Timber.d("Detected jar file. ${baseStorageFile.name}")
                parseJavaGame(baseStorageFile, baseStorageFile.name, baseStorageFile.size) { detect ->
                    withJarChannel(context, baseStorageFile.uri, detect)
                }
            }
            else -> {
                Timber.d("Detected standard file. ${baseStorageFile.name}")
                resolveVitaDetection(baseStorageFile, detectVitaStandardFile(context, baseStorageFile)) {
                    parseStandardFile(context, baseStorageFile)
                }
            }
        }
    }

    private fun parseJavaGame(
        baseStorageFile: BaseStorageFile,
        jarName: String,
        jarSize: Long,
        openJar: ((FileChannel) -> JavaScanner.Info?) -> JavaScanner.Info?,
    ): StorageFile? {
        if (jarSize > JavaScanner.MAX_JAR_SIZE) {
            Timber.i("Skipping jar file %s: too large (%d bytes)", jarName, jarSize)
            return null
        }
        var rejection = "not readable"
        val info =
            runCatching {
                openJar { channel ->
                    JavaScanner.detect(channel).also {
                        if (it == null) rejection = JavaScanner.describeRejection(channel)
                    }
                }
            }
                .onFailure { Timber.w(it, "Failed reading jar file: %s", jarName) }
                .getOrNull()
        if (info == null) {
            Timber.i("Skipping jar file which is not a Java phone game: %s (%s)", jarName, rejection)
            return null
        }
        return StorageFile(
            name = jarName,
            size = jarSize,
            crc = null,
            serial = null,
            uri = baseStorageFile.uri,
            path = baseStorageFile.uri.path,
            systemID = SystemID.J2ME,
            title = info.title,
            developer = info.developer,
        )
    }

    private fun parseArchivedJavaGame(
        context: Context,
        baseStorageFile: BaseStorageFile,
        entries: List<ArchiveDirectoryEntry>,
        selected: ArchiveDirectoryEntry?,
    ): StorageFile? {
        if (selected != null && !isJarEntry(selected)) return null
        val entry = selected ?: entries.firstOrNull { isJarEntry(it) } ?: return null
        return parseJavaGame(baseStorageFile, entry.name, entry.size) { detect ->
            withArchivedJarChannel(context, baseStorageFile.uri, baseStorageFile.name, entry.name, detect)
        }
    }

    private fun isJarEntry(entry: ArchiveDirectoryEntry): Boolean =
        !entry.isDirectory && !isIgnoredEntryName(entry.name) && entryExt(entry.name) == JavaScanner.JAR_EXTENSION

    fun isPlainJavaGame(
        context: Context,
        fileUri: Uri,
        systemId: String,
    ): Boolean =
        systemId == SystemID.J2ME.dbname &&
            runCatching { withJarChannel(context, fileUri, JavaScanner::detect) != null }.getOrDefault(false)

    fun detectJavaScreenSize(
        context: Context,
        fileUri: Uri,
        fileName: String,
    ): String? {
        val path = javaGamePath(fileUri, fileName)
        val detect = { channel: FileChannel -> JavaScreenSize.detect(channel, path) }
        return runCatching {
            withJarChannel(context, fileUri, detect)
                ?: withArchivedJarChannel(context, fileUri, Uri.decode(fileUri.toString()), fileName, detect)
        }.onFailure {
            Timber.w(it, "Failed detecting the screen size of %s", fileName)
        }.getOrNull()
    }

    fun readJavaMidlets(
        context: Context,
        fileUri: Uri,
        fileName: String,
    ): List<JavaScanner.Midlet> {
        val read = { channel: FileChannel -> JavaScanner.readMidlets(channel) }
        return runCatching {
            withJarChannel(context, fileUri, read)
                ?: withArchivedJarChannel(context, fileUri, Uri.decode(fileUri.toString()), fileName, read)
        }.onFailure {
            Timber.w(it, "Failed reading the games of %s", fileName)
        }.getOrNull().orEmpty()
    }

    fun readJavaTitle(
        context: Context,
        fileUri: Uri,
        fileName: String,
    ): String? =
        runCatching {
            withJarChannel(context, fileUri, JavaScanner::detect)
                ?: withArchivedJarChannel(
                    context,
                    fileUri,
                    Uri.decode(fileUri.toString()),
                    fileName,
                    JavaScanner::detect,
                )
        }.onFailure {
            Timber.w(it, "Failed reading the title of %s", fileName)
        }.getOrNull()?.title

    fun readJavaProgram(
        context: Context,
        fileUri: Uri,
        fileName: String,
    ): String? =
        runCatching {
            withJarChannel(context, fileUri, JavaScanner::readProgram)
                ?: withArchivedJarChannel(
                    context,
                    fileUri,
                    Uri.decode(fileUri.toString()),
                    fileName,
                    JavaScanner::readProgram,
                )
        }.onFailure {
            Timber.w(it, "Failed reading the program of %s", fileName)
        }.getOrNull()

    fun readJavaIcon(
        context: Context,
        fileUri: Uri,
        fileName: String,
    ): ByteArray? =
        runCatching {
            withJarChannel(context, fileUri, JavaScanner::readIcon)
                ?: withArchivedJarChannel(
                    context,
                    fileUri,
                    Uri.decode(fileUri.toString()),
                    fileName,
                    JavaScanner::readIcon,
                )
        }.onFailure {
            Timber.w(it, "Failed reading the icon of %s", fileName)
        }.getOrNull()

    fun readNintendoIcon(
        context: Context,
        fileUri: Uri,
        fileName: String,
    ): NintendoIconScanner.Icon? =
        context.contentResolver.openFileDescriptor(fileUri, "r")?.use { descriptor ->
            FileInputStream(descriptor.fileDescriptor).use { input ->
                val magic = readAt(input.channel, 0, ARCHIVE_MAGIC_SIZE)
                when {
                    magic.contentEquals(ZIP_MAGIC) ->
                        context.openUriInputStream(fileUri)?.toBufferedZipInputStream()?.use { zip ->
                            zip.moveToGameEntry(fileName)
                            NintendoIconScanner.read(forwardSource(zip))
                        }
                    magic.contentEquals(SEVEN_ZIP_MAGIC) ->
                        synchronized(sevenZipIconLock) {
                            NintendoIconScanner.read(
                                { offset, size ->
                                    val end = offset + size
                                    LibretroDroidSevenZipBackend.takeIf { end <= MAX_SEVEN_ZIP_ICON_END }
                                        ?.readEntryHeadForUri(context, fileUri, fileName, end.toInt())
                                        ?.takeIf { it.size >= end }
                                        ?.copyOfRange(offset.toInt(), end.toInt())
                                },
                            )
                        }
                    else -> NintendoIconScanner.read({ offset, size -> readAt(input.channel, offset, size) })
                }
            }
        }

    fun readPspIcon(
        context: Context,
        fileUri: Uri,
        fileName: String,
    ): ByteArray? =
        runCatching {
            openReadOnlyDescriptor(context, fileUri)?.use { descriptor ->
                FileInputStream(descriptor.fileDescriptor).use { input ->
                    val magic = readAt(input.channel, 0, CHD_MAGIC.size) ?: return@use null
                    when {
                        magic.contentEquals(CHD_MAGIC) ->
                            LibretroDroidChdReader.readFile(descriptor, PSP_ICON_PATH, MAX_PLAYSTATION_ICON_BYTES)
                                ?.takeIf { PlayStationDisc.isPng(it) }
                        magic.startsWithBytes(PBP_MAGIC) ->
                            PlayStationDisc.readPbpIcon(FileDiscSource(input.channel), MAX_PLAYSTATION_ICON_BYTES)
                        magic.startsWithBytes(ZIP_MAGIC) ->
                            if (fileName.endsWith(".pbp", ignoreCase = true)) {
                                readZippedPbpIcon(context, fileUri, fileName)
                            } else {
                                null
                            }
                        magic.startsWithBytes(SEVEN_ZIP_MAGIC) ->
                            if (fileName.endsWith(".pbp", ignoreCase = true)) {
                                readSevenZipPbpIcon(context, fileUri, fileName)
                            } else {
                                null
                            }
                        else -> {
                            val fileSource = FileDiscSource(input.channel)
                            val discSource = CompressedDiscSource.open(fileSource) ?: fileSource
                            PlayStationDisc.readFile(discSource, PSP_ICON_PATH, MAX_PLAYSTATION_ICON_BYTES)
                                ?.takeIf { PlayStationDisc.isPng(it) }
                        }
                    }
                }
            }
        }.onFailure {
            Timber.w(it, "Failed reading the PSP icon of %s", fileName)
        }.getOrNull()

    fun readPbpIcon(
        context: Context,
        fileUri: Uri,
        fileName: String,
    ): ByteArray? {
        if (!fileName.endsWith(".pbp", ignoreCase = true)) return null
        return runCatching {
            openReadOnlyDescriptor(context, fileUri)?.use { descriptor ->
                FileInputStream(descriptor.fileDescriptor).use { input ->
                    val magic = readAt(input.channel, 0, ARCHIVE_MAGIC_SIZE) ?: return@use null
                    when {
                        magic.contentEquals(PBP_MAGIC) ->
                            PlayStationDisc.readPbpIcon(FileDiscSource(input.channel), MAX_PLAYSTATION_ICON_BYTES)
                        magic.contentEquals(ZIP_MAGIC) ->
                            readZippedPbpIcon(context, fileUri, fileName)
                        magic.contentEquals(SEVEN_ZIP_MAGIC) ->
                            readSevenZipPbpIcon(context, fileUri, fileName)
                        else -> null
                    }
                }
            }
        }.onFailure {
            Timber.w(it, "Failed reading the PBP icon of %s", fileName)
        }.getOrNull()
    }

    fun readVitaIcon(
        context: Context,
        fileUri: Uri,
        fileName: String,
    ): ByteArray? {
        if (fileName.endsWith(".pkg", ignoreCase = true)) return null
        return runCatching {
            if (VitaScanner.isEboot(fileName)) {
                val eboot = ExternalStorageHelper.resolveUriToFile(fileUri)?.takeIf { it.isFile }
                val folder = eboot?.parentFile ?: return@runCatching null
                val iconFile = VitaScanner.findIcon(folder) ?: return@runCatching null
                if (iconFile.length() !in 1L..MAX_PLAYSTATION_ICON_BYTES.toLong()) return@runCatching null
                iconFile.inputStream().use { readBoundedBytes(it, MAX_PLAYSTATION_ICON_BYTES) }
                    ?.takeIf { PlayStationDisc.isPng(it) }
            } else {
                JarReader.use(context, fileUri, ::readVitaArchiveIcon)
            }
        }.onFailure {
            Timber.w(it, "Failed reading the PS Vita icon of %s", fileName)
        }.getOrNull()
    }

    private fun readVitaArchiveIcon(archive: JarReader): ByteArray? =
        VitaScanner.findArchiveIconEntry(archive.entries.map { it.name })
            ?.let { archive.findEntry(it) }
            ?.takeIf { it.size in 1L..MAX_PLAYSTATION_ICON_BYTES.toLong() }
            ?.let { archive.read(it, MAX_PLAYSTATION_ICON_BYTES) }
            ?.takeIf { PlayStationDisc.isPng(it) }

    fun readDreamcastIcon(
        context: Context,
        fileUri: Uri,
        fileName: String,
        dataFiles: List<DataFile> = emptyList(),
    ): DiscIconDecoders.DecodedIcon? {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext == PLAYLIST_EXTENSION) {
            val (discName, discUri) = resolvePlaylistDisc(context, fileUri, dataFiles) ?: return null
            return readDreamcastIcon(context, discUri, discName, dataFiles)
        }
        if (ext != "chd" && ext != "gdi" && ext != "cue") return null
        return runCatching {
            val pvrBytes =
                when (ext) {
                    "chd" -> readDreamcastChdPvr(context, fileUri)
                    "gdi" -> readDreamcastGdiPvr(context, fileUri, dataFiles)
                    "cue" -> readDreamcastCuePvr(context, fileUri, dataFiles)
                    else -> null
                } ?: return@runCatching null
            DiscIconDecoders.decodePvr(pvrBytes)
        }.onFailure {
            Timber.w(it, "Failed reading the Dreamcast icon of %s", fileName)
        }.getOrNull()
    }

    fun readGameCubeIcon(
        context: Context,
        fileUri: Uri,
        fileName: String,
        dataFiles: List<DataFile> = emptyList(),
    ): DiscIconDecoders.DecodedIcon? {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext == PLAYLIST_EXTENSION) {
            val (discName, discUri) = resolvePlaylistDisc(context, fileUri, dataFiles) ?: return null
            return readGameCubeIcon(context, discUri, discName, dataFiles)
        }
        val isPacked = ext in GAMECUBE_PACKED_EXTENSIONS
        if (!isPacked && ext != "iso" && ext != "gcm") return null
        return runCatching {
            openReadOnlyDescriptor(context, fileUri)?.use { descriptor ->
                if (isPacked) {
                    return@runCatching DiscIconDecoders.readGameCubeOpeningBnr(
                        LibretroDroidDiscSource(descriptor),
                        GAMECUBE_DISC_SIZE,
                    )
                }
                FileInputStream(descriptor.fileDescriptor).use { input ->
                    val channel = input.channel
                    DiscIconDecoders.readGameCubeOpeningBnr(FileDiscSource(channel), channel.size())
                }
            }
        }.onFailure {
            Timber.w(it, "Failed reading the GameCube icon of %s", fileName)
        }.getOrNull()
    }

    fun readWiiGameId6(
        context: Context,
        fileUri: Uri,
        fileName: String,
    ): String? {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext !in SerialScanner.NINTENDO_DISC_EXTENSIONS) return null
        return runCatching {
            openReadOnlyDescriptor(context, fileUri)?.use { descriptor ->
                FileInputStream(descriptor.fileDescriptor).use { input ->
                    val magic = readAt(input.channel, 0, ARCHIVE_MAGIC_SIZE)
                    when {
                        magic.contentEquals(ZIP_MAGIC) ->
                            context.openUriInputStream(fileUri)?.toBufferedZipInputStream()?.use { zip ->
                                zip.moveToGameEntry(fileName)
                                SerialScanner.extractNintendoGameId6(fileName, zip)
                            }
                        magic.contentEquals(SEVEN_ZIP_MAGIC) ->
                            synchronized(sevenZipIconLock) {
                                LibretroDroidSevenZipBackend.readEntryHeadForUri(
                                    context,
                                    fileUri,
                                    fileName,
                                    MAX_ARCHIVED_DISC_HEAD_BYTES,
                                )
                            }?.let { SerialScanner.extractNintendoGameId6(fileName, it.inputStream()) }
                        else -> SerialScanner.extractNintendoGameId6(fileName, input)
                    }
                }
            }
        }.onFailure {
            Timber.w(it, "Failed reading the Wii game ID of %s", fileName)
        }.getOrNull()
    }

    fun readWiiBannerIcon(
        savesDir: File,
        gameId6: String,
    ): DiscIconDecoders.DecodedIcon? {
        if (gameId6.length < 4) return null
        val idBytes = gameId6.substring(0, 4).toByteArray(Charsets.US_ASCII)
        if (idBytes.size != 4 || idBytes.any { (it.toInt() and 0xFF) !in 0x20..0x7E }) return null
        val titleHex = idBytes.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
        return runCatching {
            val bannerFile =
                listOf("00010000", "00010004")
                    .map { group -> File(savesDir, "User/Wii/title/$group/$titleHex/data/banner.bin") }
                    .firstOrNull { it.isFile }
                    ?: return@runCatching null
            val bytes =
                bannerFile.inputStream().use { input ->
                    readUpToBytes(input, DiscIconDecoders.WII_BANNER_READ_LIMIT)
                }
            DiscIconDecoders.decodeWiiBanner(bytes)
        }.onFailure {
            Timber.w(it, "Failed reading the Wii banner icon for %s", gameId6)
        }.getOrNull()
    }

    private data class GdiTrack(
        val trackNumber: Int,
        val startLba: Long,
        val type: Int,
        val sectorSize: Int,
        val fileName: String,
    )

    private fun readDreamcastChdPvr(
        context: Context,
        fileUri: Uri,
    ): ByteArray? =
        openReadOnlyDescriptor(context, fileUri)?.use { descriptor ->
            FileInputStream(descriptor.fileDescriptor).use { input ->
                val magic = readAt(input.channel, 0, CHD_MAGIC.size) ?: return@use null
                if (!magic.contentEquals(CHD_MAGIC)) return@use null
                LibretroDroidChdReader.readGdRomFile(
                    descriptor = descriptor,
                    chdFile = FileDiscSource(input.channel),
                    fileName = DREAMCAST_ICON_NAME,
                    maxBytes = MAX_DREAMCAST_PVR_BYTES,
                    gameTrackStart = DREAMCAST_BASE_SECTOR,
                )
            }
        }

    private fun readDreamcastGdiPvr(
        context: Context,
        gdiUri: Uri,
        dataFiles: List<DataFile>,
    ): ByteArray? {
        val text = readDescriptorText(context, gdiUri) ?: return null
        return readDreamcastTracksPvr(context, gdiUri, parseGdiTracks(text), dataFiles)
    }

    private fun readDreamcastTracksPvr(
        context: Context,
        descriptorUri: Uri,
        tracks: List<GdiTrack>,
        dataFiles: List<DataFile>,
    ): ByteArray? {
        val track3 = tracks.firstOrNull { it.trackNumber == 3 } ?: return null
        if (track3.sectorSize != 2352 && track3.sectorSize != 2048) return null
        val track3Uri = resolveTrackUri(descriptorUri, track3.fileName, dataFiles) ?: return null
        val baseSector = track3.startLba
        if (baseSector < 0L) return null

        val entry =
            openReadOnlyDescriptor(context, track3Uri)?.use { descriptor ->
                FileInputStream(descriptor.fileDescriptor).use { input ->
                    val channel = input.channel
                    val source = FileDiscSource(channel)
                    val resolved = PlayStationDisc.findRootFile(source, DREAMCAST_ICON_NAME, baseSector) ?: return@use null
                    if (resolved.size <= 0L || resolved.size > MAX_DREAMCAST_PVR_BYTES.toLong()) return@use null
                    val dataOffset = if (track3.sectorSize == 2352) 16 else 0
                    val track3Sectors = channel.size() / track3.sectorSize
                    val sectorsNeeded = (resolved.size + 2047L) / 2048L
                    if (resolved.sector >= baseSector &&
                        resolved.sector - baseSector + sectorsNeeded <= track3Sectors
                    ) {
                        return PlayStationDisc.readFileAt(
                            source = source,
                            entrySector = resolved.sector,
                            entrySize = resolved.size,
                            maxBytes = MAX_DREAMCAST_PVR_BYTES,
                            sectorSize = track3.sectorSize,
                            dataOffset = dataOffset,
                            baseSector = baseSector,
                        )
                    }
                    resolved
                }
            } ?: return null

        val laterTrack =
            tracks
                .filter { it.trackNumber > 3 && it.type == 4 && (it.sectorSize == 2352 || it.sectorSize == 2048) }
                .filter { it.startLba in baseSector..entry.sector }
                .maxByOrNull { it.startLba }
                ?: return null
        val laterUri = resolveTrackUri(descriptorUri, laterTrack.fileName, dataFiles) ?: return null
        return openReadOnlyDescriptor(context, laterUri)?.use { descriptor ->
            FileInputStream(descriptor.fileDescriptor).use { input ->
                val dataOffset = if (laterTrack.sectorSize == 2352) 16 else 0
                PlayStationDisc.readFileAt(
                    source = FileDiscSource(input.channel),
                    entrySector = entry.sector,
                    entrySize = entry.size,
                    maxBytes = MAX_DREAMCAST_PVR_BYTES,
                    sectorSize = laterTrack.sectorSize,
                    dataOffset = dataOffset,
                    baseSector = laterTrack.startLba,
                )
            }
        }
    }

    private fun readDreamcastCuePvr(
        context: Context,
        cueUri: Uri,
        dataFiles: List<DataFile>,
    ): ByteArray? {
        val text = readDescriptorText(context, cueUri) ?: return null
        val tracks =
            parseCueTracks(text) { trackFileName ->
                resolveTrackUri(cueUri, trackFileName, dataFiles)
                    ?.let { uri -> openReadOnlyDescriptor(context, uri)?.use { it.statSize } }
            }
        return readDreamcastTracksPvr(context, cueUri, tracks, dataFiles)
    }

    private fun readDescriptorText(
        context: Context,
        uri: Uri,
    ): String? =
        context.openUriInputStream(uri)?.use { input ->
            readBoundedBytes(input, MAX_DESCRIPTOR_BYTES)?.toString(Charsets.UTF_8)
        }

    private fun parseGdiTracks(text: String): List<GdiTrack> {
        val regex = Regex("""^\s*(\d+)\s+(\d+)\s+(\d+)\s+(\d+)\s+(?:"([^"]+)"|(\S+))""")
        return text.lineSequence().mapNotNull { rawLine ->
            val match = regex.find(rawLine.removePrefix("\uFEFF")) ?: return@mapNotNull null
            val trackNumber = match.groupValues[1].toIntOrNull() ?: return@mapNotNull null
            val startLba = match.groupValues[2].toLongOrNull() ?: return@mapNotNull null
            val type = match.groupValues[3].toIntOrNull() ?: return@mapNotNull null
            val sectorSize = match.groupValues[4].toIntOrNull() ?: return@mapNotNull null
            val rawName = match.groupValues[5].ifEmpty { match.groupValues[6] }.trim()
            val fileName = rawName.substringAfterLast('/').substringAfterLast('\\')
            if (fileName.isEmpty()) return@mapNotNull null
            GdiTrack(trackNumber, startLba, type, sectorSize, fileName)
        }.toList()
    }

    private fun parseCueTracks(
        text: String,
        sizeOf: (String) -> Long?,
    ): List<GdiTrack> {
        val fileRegex = Regex("""^\s*FILE\s+(?:"([^"]+)"|(\S+))""", RegexOption.IGNORE_CASE)
        val trackRegex = Regex("""^\s*TRACK\s+0*(\d+)\s+(\S+)""", RegexOption.IGNORE_CASE)
        val tracks = ArrayList<GdiTrack>()
        var nextStart = DREAMCAST_BASE_SECTOR
        var currentFile: String? = null
        for (rawLine in text.lineSequence()) {
            val line = rawLine.removePrefix("\uFEFF")
            val fileMatch = fileRegex.find(line)
            if (fileMatch != null) {
                val raw = fileMatch.groupValues[1].ifEmpty { fileMatch.groupValues[2] }.trim()
                currentFile = raw.substringAfterLast('/').substringAfterLast('\\').takeIf { it.isNotEmpty() }
                continue
            }
            val trackMatch = trackRegex.find(line) ?: continue
            val trackNumber = trackMatch.groupValues[1].toIntOrNull() ?: break
            val fileName = currentFile ?: break
            currentFile = null
            if (trackNumber < 3) continue
            val mode = trackMatch.groupValues[2]
            val type = if (mode.equals("AUDIO", ignoreCase = true)) 0 else 4
            val sectorSize = if (mode.endsWith("/2048")) 2048 else 2352
            tracks.add(GdiTrack(trackNumber, nextStart, type, sectorSize, fileName))
            nextStart += (sizeOf(fileName) ?: break) / sectorSize
        }
        return tracks
    }

    private fun resolvePlaylistDisc(
        context: Context,
        playlistUri: Uri,
        dataFiles: List<DataFile>,
    ): Pair<String, Uri>? =
        runCatching {
            val discName =
                readDescriptorText(context, playlistUri)
                    ?.lineSequence()
                    ?.map { it.removePrefix("\uFEFF").trim() }
                    ?.firstOrNull { it.isNotEmpty() && !it.startsWith("#") }
                    ?.substringAfterLast('/')
                    ?.substringAfterLast('\\')
                    ?.takeIf { it.isNotEmpty() && !it.endsWith(".$PLAYLIST_EXTENSION", ignoreCase = true) }
                    ?: return@runCatching null
            resolveTrackUri(playlistUri, discName, dataFiles)?.let { discName to it }
        }.onFailure {
            Timber.w(it, "Failed reading the playlist %s", playlistUri)
        }.getOrNull()

    private fun resolveTrackUri(
        descriptorUri: Uri,
        trackFileName: String,
        dataFiles: List<DataFile>,
    ): Uri? {
        dataFiles
            .firstOrNull { it.fileName.equals(trackFileName, ignoreCase = true) }
            ?.let { return Uri.parse(it.fileUri) }
        val parent = ExternalStorageHelper.resolveUriToFile(descriptorUri)?.parentFile ?: return null
        val direct = File(parent, trackFileName)
        if (direct.isFile) return Uri.fromFile(direct)
        val matched = parent.listFiles()?.firstOrNull { it.isFile && it.name.equals(trackFileName, ignoreCase = true) }
        return matched?.let { Uri.fromFile(it) }
    }

    private fun readUpToBytes(
        input: InputStream,
        maxBytes: Int,
    ): ByteArray {
        val buffer = ByteArray(maxBytes)
        var total = 0
        while (total < maxBytes) {
            val read = input.read(buffer, total, maxBytes - total)
            if (read <= 0) break
            total += read
        }
        return if (total < maxBytes) buffer.copyOf(total) else buffer
    }

    private fun readZippedPbpIcon(
        context: Context,
        fileUri: Uri,
        fileName: String,
    ): ByteArray? =
        context.openUriInputStream(fileUri)?.toBufferedZipInputStream()?.use { zip ->
            zip.moveToGameEntry(fileName)
            PlayStationDisc.readPbpIcon(forwardDiscSource(zip, MAX_ARCHIVED_PBP_ICON_END), MAX_PLAYSTATION_ICON_BYTES)
        }

    private fun readSevenZipPbpIcon(
        context: Context,
        fileUri: Uri,
        fileName: String,
    ): ByteArray? =
        synchronized(sevenZipIconLock) {
            PlayStationDisc.readPbpIcon(
                source =
                    object : DiscSource {
                        override fun read(
                            offset: Long,
                            size: Int,
                        ): ByteArray? {
                            val end = offset + size
                            if (offset < 0L || size <= 0 || end > MAX_ARCHIVED_PBP_ICON_END) return null
                            val head =
                                LibretroDroidSevenZipBackend.readEntryHeadForUri(context, fileUri, fileName, end.toInt())
                                    ?: return null
                            if (head.size < end) return null
                            return head.copyOfRange(offset.toInt(), end.toInt())
                        }
                    },
                maxBytes = MAX_PLAYSTATION_ICON_BYTES,
            )
        }

    private fun openReadOnlyDescriptor(
        context: Context,
        uri: Uri,
    ): ParcelFileDescriptor? {
        val file = ExternalStorageHelper.resolveUriToFile(uri)?.takeIf { it.isFile }
        return if (file != null) {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        } else {
            context.contentResolver.openFileDescriptor(uri, "r")
        }
    }

    private fun forwardDiscSource(
        stream: InputStream,
        maxEnd: Long,
    ): DiscSource {
        var position = 0L
        return object : DiscSource {
            override fun read(
                offset: Long,
                size: Int,
            ): ByteArray? {
                if (offset < position || size <= 0 || offset + size > maxEnd) return null
                val scratch = ByteArray(4096)
                while (position < offset) {
                    val skipped = stream.skip(offset - position)
                    if (skipped > 0L) {
                        position += skipped
                    } else {
                        val read = stream.read(scratch, 0, minOf(offset - position, scratch.size.toLong()).toInt())
                        if (read < 0) return null
                        position += read
                    }
                }
                val bytes = ByteArray(size)
                var filled = 0
                while (filled < size) {
                    val count = stream.read(bytes, filled, size - filled)
                    if (count < 0) return null
                    filled += count
                }
                position += size
                return bytes
            }
        }
    }

    private fun ByteArray.startsWithBytes(prefix: ByteArray): Boolean {
        if (size < prefix.size) return false
        for (index in prefix.indices) {
            if (this[index] != prefix[index]) return false
        }
        return true
    }

    private fun readAt(
        channel: FileChannel,
        offset: Long,
        size: Int,
    ): ByteArray? {
        val buffer = ByteBuffer.allocate(size)
        while (buffer.hasRemaining()) {
            if (channel.read(buffer, offset + buffer.position()) < 0) return null
        }
        return buffer.array()
    }

    private fun forwardSource(stream: InputStream): NintendoIconScanner.Source {
        var position = 0L
        return NintendoIconScanner.Source { offset, size ->
            if (offset < position || offset > MAX_ZIP_ICON_OFFSET) return@Source null
            while (position < offset) {
                val skipped = stream.skip(offset - position)
                if (skipped <= 0) return@Source null
                position += skipped
            }
            val bytes = ByteArray(size)
            var filled = 0
            while (filled < size) {
                val count = stream.read(bytes, filled, size - filled)
                if (count < 0) return@Source null
                filled += count
            }
            position += size
            bytes
        }
    }

    fun javaGamePath(
        fileUri: Uri,
        fileName: String,
    ): String {
        val path = Uri.decode(fileUri.toString())
        return if (path.endsWith(fileName)) path else "$path/$fileName"
    }

    private fun <T> withJarChannel(
        context: Context,
        uri: Uri,
        block: (FileChannel) -> T?,
    ): T? =
        context.contentResolver.openFileDescriptor(uri, "r")?.use { descriptor ->
            FileInputStream(descriptor.fileDescriptor).use { block(it.channel) }
        }

    private fun <T> withArchivedJarChannel(
        context: Context,
        archiveUri: Uri,
        archiveName: String,
        entryName: String,
        block: (FileChannel) -> T?,
    ): T? {
        val jarFile = File.createTempFile("j2me", ".jar", context.cacheDir)
        return try {
            val extracted =
                if (archiveName.endsWith(".7z", ignoreCase = true)) {
                    LibretroDroidSevenZipBackend.extractEntryForUri(context, archiveUri, entryName, jarFile)
                } else {
                    context.openUriInputStream(archiveUri)!!
                        .toBufferedZipInputStream()
                        .extractEntryToFile(entryName, jarFile)
                    true
                }
            if (extracted) FileInputStream(jarFile).use { block(it.channel) } else null
        } finally {
            jarFile.delete()
        }
    }

    private fun resolveVitaDetection(
        baseStorageFile: BaseStorageFile,
        detection: VitaScanner.Detection,
        fallback: () -> StorageFile?,
    ): StorageFile? {
        return when (detection) {
            is VitaScanner.Detection.Game -> {
                Timber.d("Detected PS Vita game ${detection.titleId}: ${baseStorageFile.name}")
                StorageFile(
                    name = baseStorageFile.name,
                    size = baseStorageFile.size,
                    crc = null,
                    serial = detection.titleId,
                    uri = baseStorageFile.uri,
                    path = baseStorageFile.uri.path,
                    systemID = SystemID.PSVITA,
                    title = detection.title,
                )
            }
            VitaScanner.Detection.NotAGame -> {
                Timber.d("Skipping PS Vita update or DLC from game indexing: ${baseStorageFile.name}")
                null
            }
            VitaScanner.Detection.NotVita -> fallback()
        }
    }

    private fun detectVitaStandardFile(
        context: Context,
        baseStorageFile: BaseStorageFile,
    ): VitaScanner.Detection {
        return when {
            baseStorageFile.extension.equals("pkg", ignoreCase = true) ->
                runCatching {
                    context.openUriInputStream(baseStorageFile.uri)?.use { VitaScanner.detectPkg(it) }
                }.getOrNull() ?: VitaScanner.Detection.NotVita
            VitaScanner.isEboot(baseStorageFile.name) ->
                runCatching {
                    ExternalStorageHelper.resolveUriToFile(baseStorageFile.uri)
                        ?.takeIf { it.isFile }
                        ?.let { VitaScanner.detectEboot(it) }
                }.getOrNull() ?: VitaScanner.Detection.NotVita
            else -> VitaScanner.Detection.NotVita
        }
    }

    private fun detectVitaArchive(
        context: Context,
        baseStorageFile: BaseStorageFile,
        entries: List<ArchiveDirectoryEntry>,
    ): VitaScanner.Detection {
        val contentRoots = VitaScanner.findArchiveContentRoots(entries.filterNot { it.isDirectory }.map { it.name })
        if (contentRoots.isEmpty()) return VitaScanner.Detection.NotVita
        val localFile = ExternalStorageHelper.resolveUriToFile(baseStorageFile.uri)?.takeIf { it.isFile }
        return runCatching {
            if (localFile != null) {
                detectVitaZip(localFile, contentRoots)
            } else {
                context.contentResolver.openFileDescriptor(baseStorageFile.uri, "r")?.use { descriptor ->
                    detectVitaZip(File("/proc/self/fd/${descriptor.fd}"), contentRoots)
                }
            }
        }.getOrNull() ?: VitaScanner.detectArchive(contentRoots) { null }
    }

    private fun detectVitaZip(
        file: File,
        contentRoots: List<VitaScanner.ContentRoot>,
    ): VitaScanner.Detection =
        ZipFile(file).use { zip ->
            VitaScanner.detectArchive(contentRoots) { entryName ->
                zip.getEntry(entryName)
                    ?.takeIf { it.size in 1..ParamSfo.MAX_SIZE.toLong() }
                    ?.let { entry -> zip.getInputStream(entry).use { readBoundedBytes(it, ParamSfo.MAX_SIZE) } }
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

    private fun readZipDirectoryEntries(
        context: Context,
        baseStorageFile: BaseStorageFile,
    ): List<ArchiveDirectoryEntry>? {
        return runCatching {
            context.contentResolver.openFileDescriptor(baseStorageFile.uri, "r")
                ?.let { readZipDirectory(it) }
                ?.map {
                    ArchiveDirectoryEntry(
                        name = it.name,
                        size = it.size,
                        compressedSize = it.compressedSize,
                        crc = it.crc,
                        isDirectory = it.name.endsWith("/") || it.name.endsWith("\\"),
                    )
                }
        }.getOrNull()
    }

    private fun parseArcadeFile(baseStorageFile: BaseStorageFile): StorageFile {
        Timber.d("Detected arcade archive. ${baseStorageFile.name}")
        return StorageFile(
            name = baseStorageFile.name,
            size = baseStorageFile.size,
            crc = null,
            serial = null,
            uri = baseStorageFile.uri,
            path = baseStorageFile.uri.path,
            systemID = null,
        )
    }

    internal fun isArcadeBiosArchive(baseStorageFile: BaseStorageFile): Boolean {
        val ext = baseStorageFile.extension.lowercase()
        if (ext != "zip" && ext != "7z") return false
        val stem = baseStorageFile.extensionlessName.lowercase()
        return stem in GLOBAL_ARCADE_BIOS_STEMS ||
            (isArcadeArchive(baseStorageFile) && stem in ARCADE_BIOS_STEMS)
    }

    internal fun isArcadeArchive(baseStorageFile: BaseStorageFile): Boolean {
        return isArcadePath(baseStorageFile.path) || isArcadePath(baseStorageFile.uri.path)
    }

    internal fun isArcadePath(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        val segments = path.lowercase()
            .split('/', '\\', ':')
            .filter { it.isNotBlank() }
        if (segments.size <= 1) return false
        val parentSegments =
            segments.dropLast(1).map { raw ->
                raw.replace(ARCADE_FOLDER_NORMALIZE_REGEX, " ").trim()
            }
        return parentSegments.any { it in ARCADE_SYSTEM_FOLDERS } ||
            ARCADE_SYSTEM_FOLDERS.any { alias -> containsArcadeWord(parentSegments.last(), alias) }
    }

    private fun containsArcadeWord(
        segment: String,
        alias: String,
    ): Boolean {
        if (alias.length <= 3 || alias in ARCADE_EXACT_ONLY_FOLDERS) return segment == alias
        return segment == alias ||
            segment.startsWith("$alias ") ||
            segment.endsWith(" $alias") ||
            segment.contains(" $alias ")
    }

    private fun parseSevenZipFile(
        context: Context,
        baseStorageFile: BaseStorageFile,
    ): StorageFile {
        val directoryEntries =
            runCatching {
                LibretroDroidSevenZipBackend.listEntriesForUri(context, baseStorageFile.uri)
            }.getOrNull()

        val selected =
            directoryEntries?.let { entries ->
                selectBestArchiveEntry(entries, baseStorageFile.size, useCompressedSizeRatio = false)
            }

        directoryEntries
            ?.let { parseArchivedJavaGame(context, baseStorageFile, it, selected) }
            ?.let { return it }

        if (selected != null) {
            Timber.d("Handling 7z file as compressed game: ${baseStorageFile.name} -> ${selected.name}")
            val ext = entryExt(selected.name)
            val diskInfo =
                if (ext in SERIAL_SCAN_EXTENSIONS) {
                    val maxBytes =
                        when (ext) {
                            "pbp" -> SERIAL_SCAN_MAX_BYTES_PBP
                            "cso" -> SERIAL_SCAN_MAX_BYTES_CSO
                            else -> SERIAL_SCAN_MAX_BYTES_ISO
                        }
                    runCatching {
                        LibretroDroidSevenZipBackend.readEntryHeadForUri(
                            context = context,
                            uri = baseStorageFile.uri,
                            entryName = selected.name,
                            maxBytes = maxBytes,
                        )?.let { headBytes ->
                            ByteArrayInputStream(headBytes).use { stream ->
                                SerialScanner.extractInfo(selected.name, stream)
                            }
                        }
                    }.getOrNull()
                } else {
                    null
                }

            return StorageFile(
                name = selected.name,
                size = selected.size,
                crc = selected.crc?.takeIf { it >= 0L }?.toStringCRC32(),
                serial = diskInfo?.serial,
                uri = baseStorageFile.uri,
                path = baseStorageFile.uri.path,
                systemID = diskInfo?.systemID,
            )
        }

        Timber.d("Handling 7z file without valid ROM entry as non-ROM: ${baseStorageFile.name}")
        return StorageFile(
            name = baseStorageFile.name,
            size = baseStorageFile.size,
            crc = null,
            serial = null,
            uri = baseStorageFile.uri,
            path = baseStorageFile.uri.path,
            systemID = null,
        )
    }

    private fun parseZipFile(
        context: Context,
        baseStorageFile: BaseStorageFile,
    ): StorageFile? {
        val directoryEntries = readZipDirectoryEntries(context, baseStorageFile)

        if (directoryEntries != null) {
            val vitaDetection = detectVitaArchive(context, baseStorageFile, directoryEntries)
            if (vitaDetection != VitaScanner.Detection.NotVita) {
                return resolveVitaDetection(baseStorageFile, vitaDetection) { null }
            }
            val selected = selectBestArchiveEntry(directoryEntries, baseStorageFile.size, useCompressedSizeRatio = true)
            parseArchivedJavaGame(context, baseStorageFile, directoryEntries, selected)?.let { return it }
            val storageFile =
                if (selected != null) {
                    Timber.d("Handing zip file as compressed game: ${baseStorageFile.name}")
                    parseCompressedDirectoryEntry(context, baseStorageFile, selected)
                } else {
                    Timber.d("Handing zip file as standard: ${baseStorageFile.name}")
                    parseStandardFile(context, baseStorageFile)
                }
            return if (isPossibleArcadeSet(directoryEntries, selected)) {
                storageFile.copy(archiveCrc = calculateArcadeSetCrc32(context, baseStorageFile))
            } else {
                storageFile
            }
        }

        val inputStream = context.contentResolver.openInputStream(baseStorageFile.uri)
        return ZipInputStream(inputStream).use {
            val gameEntry = findGameEntry(it, baseStorageFile.size)
            if (gameEntry != null) {
                Timber.d("Handing zip file as compressed game: ${baseStorageFile.name}")
                parseCompressedGame(baseStorageFile, gameEntry, it)
            } else {
                Timber.d("Handing zip file as standard: ${baseStorageFile.name}")
                parseStandardFile(context, baseStorageFile)
                    .copy(archiveCrc = calculateArcadeSetCrc32(context, baseStorageFile))
            }
        }
    }

    private fun isPossibleArcadeSet(
        entries: List<ArchiveDirectoryEntry>,
        selected: ArchiveDirectoryEntry?,
    ): Boolean {
        val files =
            entries.filterNot { entry ->
                entry.isDirectory || isIgnoredEntryName(entry.name) || isNonRomEntryName(entry.name)
            }
        if (files.size < 2 || files.any { entryExt(it.name) in DISC_DESCRIPTOR_EXTENSIONS }) return false
        val totalSize = files.sumOf { maxOf(it.size, 0L) }
        return selected == null || selected.size <= totalSize * SINGLE_ROM_SIZE_RATIO
    }

    private fun calculateArcadeSetCrc32(
        context: Context,
        baseStorageFile: BaseStorageFile,
    ): String? {
        if (baseStorageFile.size !in 1L..MAX_SIZE_ARCADE_SET) return null
        return runCatching { context.openUriInputStream(baseStorageFile.uri)?.calculateCrc32() }
            .onFailure { Timber.w(it, "Failed reading the checksum of %s", baseStorageFile.name) }
            .getOrNull()
    }

    private fun parseCompressedDirectoryEntry(
        context: Context,
        baseStorageFile: BaseStorageFile,
        entry: ArchiveDirectoryEntry,
    ): StorageFile {
        val ext = entry.name.substringAfterLast('.', "").lowercase()
        val diskInfo =
            if (ext in SERIAL_SCAN_EXTENSIONS) {
                val localFile = ExternalStorageHelper.resolveUriToFile(baseStorageFile.uri)
                if (localFile != null && localFile.isFile) {
                    runCatching {
                        ZipFile(localFile).use { zip ->
                            zip.getEntry(entry.name)?.let { zipEntry ->
                                zip.getInputStream(zipEntry).use { stream ->
                                    SerialScanner.extractInfo(entry.name, stream)
                                }
                            }
                        }
                    }.getOrNull()
                } else {
                    context.openUriInputStream(baseStorageFile.uri)?.let { raw ->
                        ZipInputStream(raw).use { zip ->
                            var current = zip.nextEntry
                            while (current != null && current.name != entry.name) {
                                zip.closeEntry()
                                current = zip.nextEntry
                            }
                            if (current != null) {
                                SerialScanner.extractInfo(entry.name, zip)
                            } else {
                                null
                            }
                        }
                    }
                }
            } else {
                null
            }

        return StorageFile(
            entry.name,
            entry.size,
            entry.crc?.takeIf { it >= 0L }?.toStringCRC32(),
            diskInfo?.serial,
            baseStorageFile.uri,
            baseStorageFile.uri.path,
            diskInfo?.systemID,
        )
    }

    private fun selectBestArchiveEntry(
        entries: List<ArchiveDirectoryEntry>,
        fileSize: Long,
        useCompressedSizeRatio: Boolean,
    ): ArchiveDirectoryEntry? {
        val valid =
            entries.filterNot { entry ->
                entry.isDirectory ||
                    entry.name.endsWith("/") ||
                    entry.name.endsWith("\\") ||
                    isIgnoredEntryName(entry.name)
            }
        val candidates = valid.filterNot { isNonRomEntryName(it.name) }
        val totalUncompressedSize = candidates.sumOf { maxOf(it.size, 0L) }
        return valid.firstOrNull { entryExt(it.name) in DISC_DESCRIPTOR_EXTENSIONS }
            ?: candidates.firstOrNull { entryExt(it.name) in KNOWN_ROM_EXTENSIONS }
            ?: candidates.firstOrNull { entry ->
                if (totalUncompressedSize > 0L && entry.size > 0L) {
                    (entry.size.toFloat() / totalUncompressedSize.toFloat()) > SINGLE_ROM_SIZE_RATIO
                } else if (useCompressedSizeRatio && fileSize > 0L && (entry.compressedSize ?: 0L) > 0L) {
                    ((entry.compressedSize ?: 0L).toFloat() / fileSize.toFloat()) > SINGLE_ROM_SIZE_RATIO
                } else {
                    false
                }
            }
    }

    private fun parseCompressedGame(
        baseStorageFile: BaseStorageFile,
        entry: ZipEntry,
        zipInputStream: ZipInputStream,
    ): StorageFile {
        Timber.d("Processing zipped entry: ${entry.name}")

        val diskInfo = SerialScanner.extractInfo(entry.name, zipInputStream)

        val ext = entryExt(entry.name)
        if ((entry.size < 0L || entry.crc < 0L) &&
            diskInfo.serial == null &&
            shouldCalculateCrc32(ext, maxOf(baseStorageFile.size, 0L))
        ) {
            runCatching { zipInputStream.closeEntry() }
        }

        return StorageFile(
            entry.name,
            maxOf(entry.size, 0L),
            entry.crc.takeIf { it >= 0L }?.toStringCRC32(),
            diskInfo.serial,
            baseStorageFile.uri,
            baseStorageFile.uri.path,
            diskInfo.systemID,
        )
    }

    private fun shouldCalculateCrc32(
        ext: String,
        size: Long,
    ): Boolean {
        if (size < 0L || ext in NO_CRC32_EXTENSIONS || ext in NON_ROM_EXTENSIONS) {
            return false
        }
        return when (ext) {
            in CRC32_CARTRIDGE_EXTENSIONS -> size < MAX_SIZE_CRC32
            in CRC32_SMALL_FILE_EXTENSIONS -> size <= MAX_SIZE_DISC_OR_BIOS_CRC32
            else -> size <= MAX_SIZE_UNKNOWN_EXT_CRC32
        }
    }

    private fun parseStandardFile(
        context: Context,
        baseStorageFile: BaseStorageFile,
    ): StorageFile {
        val ext = baseStorageFile.extension.lowercase()
        val diskInfo =
            if (ext == "chd" && !isArcadeArchive(baseStorageFile)) {
                LibretroDroidChdReader.extractInfo(context, baseStorageFile.uri)
            } else if (ext in SERIAL_SCAN_EXTENSIONS) {
                context.openUriInputStream(baseStorageFile.uri)
                    ?.let { inputStream -> SerialScanner.extractInfo(baseStorageFile.name, inputStream) }
            } else {
                null
            }

        val crc32 =
            if (diskInfo?.serial == null && shouldCalculateCrc32(ext, baseStorageFile.size)) {
                context.openUriInputStream(baseStorageFile.uri)?.calculateCrc32()
            } else {
                null
            }

        Timber.d("Parsed standard file: $baseStorageFile")

        return StorageFile(
            baseStorageFile.name,
            baseStorageFile.size,
            crc32,
            diskInfo?.serial,
            baseStorageFile.uri,
            baseStorageFile.uri.path,
            diskInfo?.systemID,
        )
    }

    fun findGameEntry(
        openedInputStream: ZipInputStream,
        fileSize: Long = -1,
    ): ZipEntry? {
        var checkedEntries = 0
        var allDiscCandidates = true
        var firstKnownEntry: ZipEntry? = null
        while (checkedEntries < (if (allDiscCandidates) MAX_DISC_CHECKED_ENTRIES else MAX_CHECKED_ENTRIES)) {
            val entry = openedInputStream.nextEntry ?: break
            if (isIgnoredEntry(entry)) continue
            checkedEntries++
            val ext = entryExt(entry.name)
            if (ext !in DISC_TRACK_EXTENSIONS && !isNonRomEntryName(entry.name)) {
                allDiscCandidates = false
            }
            if (ext in DISC_DESCRIPTOR_EXTENSIONS) {
                return entry
            }
            if (firstKnownEntry == null && isGameEntry(entry, fileSize)) {
                firstKnownEntry = entry
                if (!allDiscCandidates) {
                    return firstKnownEntry
                }
            }
        }
        return firstKnownEntry
    }

    internal fun isIgnoredEntryName(name: String): Boolean {
        val normalized = name.replace('\\', '/')
        return normalized.startsWith("__MACOSX/", ignoreCase = true) ||
            normalized.contains("/__MACOSX/", ignoreCase = true) ||
            normalized.substringAfterLast('/').startsWith("._")
    }

    private fun entryExt(name: String): String = name.substringAfterLast('.', "").lowercase()

    private fun isNonRomEntryName(name: String): Boolean {
        val fileName = name.replace('\\', '/').substringAfterLast('/').lowercase()
        val ext = fileName.substringAfterLast('.', "")
        return ext in NON_ROM_EXTENSIONS || fileName in NON_ROM_DOC_FILENAMES
    }

    private fun isIgnoredEntry(entry: ZipEntry): Boolean {
        if (entry.isDirectory) return true
        return isIgnoredEntryName(entry.name)
    }

    private fun isGameEntry(
        entry: ZipEntry,
        fileSize: Long,
    ): Boolean {
        if (isIgnoredEntry(entry)) return false
        val ext = entryExt(entry.name)
        if (isNonRomEntryName(entry.name)) {
            return false
        }
        if (ext in KNOWN_ROM_EXTENSIONS) {
            return true
        }
        if (fileSize > 0 && entry.compressedSize > 0) {
            return (entry.compressedSize.toFloat() / fileSize.toFloat()) > SINGLE_ROM_SIZE_RATIO
        }
        return entry.compressedSize < 0 && entry.size < 0 && ext !in DISC_TRACK_EXTENSIONS
    }
}
