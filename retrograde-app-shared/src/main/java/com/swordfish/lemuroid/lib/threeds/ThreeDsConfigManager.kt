package com.swordfish.lemuroid.lib.threeds

import com.swordfish.lemuroid.common.files.safeDelete
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import timber.log.Timber

class ThreeDsConfigManager internal constructor(
    private val savesDirProvider: () -> File,
) {
    constructor(directoriesManager: DirectoriesManager) : this(
        { directoriesManager.getSavesDirectory() },
    )
    data class NicknameState(
        val nickname: String,
        val isCustomConfigured: Boolean,
        val defaultNickname: String,
    )

    sealed class SaveResult {
        data class Success(val nickname: String) : SaveResult()

        data object InvalidNickname : SaveResult()

        data object CorruptConfigFile : SaveResult()

        data class IoError(val message: String) : SaveResult()
    }

    fun readNickname(preferredCoreId: CoreID = CoreID.AZAHAR): NicknameState =
        readNicknameFromSavesDir(savesDirProvider(), preferredCoreId)

    internal fun readNicknameFromSavesDir(
        savesDir: File,
        preferredCoreId: CoreID = CoreID.AZAHAR,
    ): NicknameState {
        val defaultName = defaultNicknameFor(preferredCoreId)
        val primaryConfig = configFileFor(savesDir, userDirFor(preferredCoreId))
        val siblingCore = if (preferredCoreId == CoreID.CITRA) CoreID.AZAHAR else CoreID.CITRA
        val siblingConfig = configFileFor(savesDir, userDirFor(siblingCore))

        val parsedPrimary = parseNicknameFromFile(primaryConfig)
        val parsed = parsedPrimary ?: parseNicknameFromFile(siblingConfig)
        if (parsed == null) {
            return NicknameState(
                nickname = defaultName,
                isCustomConfigured = false,
                defaultNickname = defaultName,
            )
        }
        return NicknameState(
            nickname = parsed.ifBlank { defaultName },
            isCustomConfigured = parsed.isNotBlank() && parsed != DEFAULT_AZAHAR_NICKNAME && parsed != DEFAULT_CITRA_NICKNAME,
            defaultNickname = defaultName,
        )
    }

    fun writeNickname(
        rawNickname: String,
        preferredCoreId: CoreID = CoreID.AZAHAR,
    ): SaveResult = writeNicknameToSavesDir(savesDirProvider(), rawNickname, preferredCoreId)

    internal fun writeNicknameToSavesDir(
        savesDir: File,
        rawNickname: String,
        preferredCoreId: CoreID = CoreID.AZAHAR,
    ): SaveResult {
        val sanitized = sanitizeNickname(rawNickname)
        if (sanitized.isEmpty()) {
            return SaveResult.InvalidNickname
        }
        return applyNicknameToTargets(savesDir, sanitized, preferredCoreId)
    }

    private fun applyNicknameToTargets(
        savesDir: File,
        nickname: String,
        preferredCoreId: CoreID,
    ): SaveResult {
        val targets = resolveTargetConfigFiles(savesDir, preferredCoreId)

        targets.forEach { targetFile ->
            val bytes =
                if (targetFile.exists()) {
                    val existing =
                        runCatching { targetFile.readBytes() }.getOrElse {
                            Timber.e(it, "Failed reading 3DS config %s", targetFile.absolutePath)
                            return SaveResult.IoError(it.message ?: "Failed reading config file.")
                        }
                    patchUsernameInConfigBytes(existing, nickname)
                        ?: run {
                            Timber.w("Corrupt 3DS config file at %s", targetFile.absolutePath)
                            return SaveResult.CorruptConfigFile
                        }
                } else {
                    synthesizeDefaultConfigBytes(nickname)
                }

            val writeResult = writeAtomic(targetFile, bytes)
            if (writeResult != null) {
                Timber.e("Failed writing 3DS config %s: %s", targetFile.absolutePath, writeResult)
                return SaveResult.IoError(writeResult)
            }
        }

        return SaveResult.Success(nickname)
    }

    private fun resolveTargetConfigFiles(
        savesDir: File,
        preferredCoreId: CoreID,
    ): List<File> {
        val azaharRoot = File(savesDir, AZAHAR_USER_DIR)
        val citraRoot = File(savesDir, CITRA_USER_DIR)
        val azaharConfig = configFileFor(savesDir, AZAHAR_USER_DIR)
        val citraConfig = configFileFor(savesDir, CITRA_USER_DIR)

        val result = LinkedHashSet<File>()
        if (preferredCoreId == CoreID.CITRA) {
            result.add(citraConfig)
            if (azaharRoot.exists() || azaharConfig.exists()) {
                result.add(azaharConfig)
            }
        } else {
            result.add(azaharConfig)
            if (citraRoot.exists() || citraConfig.exists()) {
                result.add(citraConfig)
            }
        }
        return result.toList()
    }

    private fun writeAtomic(
        targetFile: File,
        bytes: ByteArray,
    ): String? {
        return runCatching {
            targetFile.parentFile?.mkdirs()
            val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
            FileOutputStream(tempFile).use { out ->
                out.write(bytes)
                out.fd.sync()
            }
            if (!tempFile.renameTo(targetFile)) {
                if (targetFile.exists() && !targetFile.delete()) {
                    tempFile.safeDelete()
                    return "Unable to replace existing 3DS config file."
                }
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.inputStream().use { input ->
                        FileOutputStream(targetFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                    tempFile.safeDelete()
                }
            }
            null
        }.getOrElse { it.message ?: "Failed writing 3DS config file." }
    }

    companion object {
        const val MAX_USERNAME_CHARS = 10
        const val DEFAULT_AZAHAR_NICKNAME = "CITRA"
        const val DEFAULT_CITRA_NICKNAME = "CITRA"

        const val CONFIG_SAVEFILE_SIZE = 0x8000
        private const val HEADER_DATA_ENTRIES_OFFSET = 0x455C
        private const val MAX_BLOCK_ENTRIES = 1479
        private const val BLOCK_ENTRY_SIZE = 12

        private const val ACCESS_FLAG_SYSTEM = 0x000C
        private const val ACCESS_FLAG_GLOBAL = 0x000E

        private const val BLOCK_USER_TIME_OFFSET = 0x00030001
        private const val BLOCK_BACKLIGHT_CONTROLS = 0x00050001
        private const val BLOCK_STEREO_CAMERA_SETTINGS = 0x00050005
        private const val BLOCK_BACKLIGHT_NEW_3DS = 0x00050009
        private const val BLOCK_SOUND_OUTPUT_MODE = 0x00070001
        private const val BLOCK_CONSOLE_UNIQUE_ID_1 = 0x00090000
        private const val BLOCK_CONSOLE_UNIQUE_ID_2 = 0x00090001
        private const val BLOCK_CONSOLE_UNIQUE_ID_3 = 0x00090002
        private const val BLOCK_USERNAME = 0x000A0000
        private const val BLOCK_BIRTHDAY = 0x000A0001
        private const val BLOCK_LANGUAGE = 0x000A0002
        private const val BLOCK_COUNTRY_INFO = 0x000B0000
        private const val BLOCK_COUNTRY_NAME = 0x000B0001
        private const val BLOCK_STATE_NAME = 0x000B0002
        private const val BLOCK_LAT_LON = 0x000B0003
        private const val BLOCK_RESTRICTED_PHOTO = 0x000C0000
        private const val BLOCK_COPPACS = 0x000C0001
        private const val BLOCK_PARENTAL_EMAIL = 0x000C0002
        private const val BLOCK_EULA_VERSION = 0x000D0000
        private const val BLOCK_UNKNOWN_000E0000 = 0x000E0000
        private const val BLOCK_CONSOLE_MODEL = 0x000F0004
        private const val BLOCK_X_DEVICE_TOKEN = 0x000F0006
        private const val BLOCK_SYSTEM_SETUP_REQUIRED = 0x00110000
        private const val BLOCK_DEBUG_MODE = 0x00130000
        private const val BLOCK_CLOCK_SEQUENCE = 0x00150000
        private const val BLOCK_SERVER_TYPE = 0x00150002
        private const val BLOCK_UNKNOWN_00160000 = 0x00160000
        private const val BLOCK_MIIVERSE_ACCESS_KEY = 0x00170000

        private const val USERNAME_BLOCK_SIZE = 0x1C
        private const val USERNAME_UTF16_BYTES = 20

        private const val AZAHAR_USER_DIR = "Azahar"
        private const val CITRA_USER_DIR = "Citra"
        const val CONFIG_RELATIVE_PATH =
            "nand/data/00000000000000000000000000000000/sysdata/00010017/00000000/config"

        private val secureRandom = SecureRandom()

        fun defaultNicknameFor(coreID: CoreID): String =
            if (coreID == CoreID.CITRA) DEFAULT_CITRA_NICKNAME else DEFAULT_AZAHAR_NICKNAME

        private fun userDirFor(coreID: CoreID): String =
            if (coreID == CoreID.CITRA) CITRA_USER_DIR else AZAHAR_USER_DIR

        fun configFileFor(
            savesDir: File,
            userDirName: String,
        ): File = File(savesDir, "$userDirName/$CONFIG_RELATIVE_PATH")

        fun sanitizeNickname(raw: String): String {
            val cleaned =
                raw
                    .replace("\u0000", "")
                    .replace("\r", "")
                    .replace("\n", "")
                    .trim()
            if (cleaned.isEmpty()) return ""
            if (cleaned.length <= MAX_USERNAME_CHARS) return cleaned
            val truncated = cleaned.substring(0, MAX_USERNAME_CHARS)
            return if (Character.isHighSurrogate(truncated.last())) {
                truncated.dropLast(1)
            } else {
                truncated
            }
        }

        fun parseNicknameFromFile(file: File): String? {
            if (!file.exists() || !file.isFile || file.length() < HEADER_DATA_ENTRIES_OFFSET) {
                return null
            }
            val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
            return parseNicknameFromBytes(bytes)
        }

        fun parseNicknameFromBytes(bytes: ByteArray): String? {
            if (bytes.size < HEADER_DATA_ENTRIES_OFFSET) return null
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val totalEntries = buffer.getShort(0).toInt() and 0xFFFF
            val dataOffset = buffer.getShort(2).toInt() and 0xFFFF
            if (totalEntries > MAX_BLOCK_ENTRIES || dataOffset < HEADER_DATA_ENTRIES_OFFSET) {
                return null
            }

            for (i in 0 until totalEntries) {
                val entryOffset = 4 + i * BLOCK_ENTRY_SIZE
                val blockId = buffer.getInt(entryOffset)
                val offsetOrData = buffer.getInt(entryOffset + 4)
                val size = buffer.getShort(entryOffset + 8).toInt() and 0xFFFF
                if (blockId == BLOCK_USERNAME && size == USERNAME_BLOCK_SIZE) {
                    if (offsetOrData < dataOffset || offsetOrData.toLong() + size.toLong() > bytes.size.toLong()) {
                        return null
                    }
                    val utf16Bytes = bytes.copyOfRange(offsetOrData, offsetOrData + USERNAME_UTF16_BYTES)
                    val decoded = String(utf16Bytes, StandardCharsets.UTF_16LE)
                    val nullIdx = decoded.indexOf('\u0000')
                    return (if (nullIdx >= 0) decoded.substring(0, nullIdx) else decoded).trimEnd('\u0000')
                }
            }
            return null
        }

        fun patchUsernameInConfigBytes(
            originalBytes: ByteArray,
            nickname: String,
        ): ByteArray? {
            if (originalBytes.size < CONFIG_SAVEFILE_SIZE) return null
            val bytes = originalBytes.copyOf()
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val totalEntries = buffer.getShort(0).toInt() and 0xFFFF
            val dataOffset = buffer.getShort(2).toInt() and 0xFFFF
            if (totalEntries > MAX_BLOCK_ENTRIES || dataOffset != HEADER_DATA_ENTRIES_OFFSET) {
                return null
            }

            val encodedBlock = encodeUsernameBlock(nickname)
            var nextAppendOffset = dataOffset

            for (i in 0 until totalEntries) {
                val entryOffset = 4 + i * BLOCK_ENTRY_SIZE
                val blockId = buffer.getInt(entryOffset)
                val offsetOrData = buffer.getInt(entryOffset + 4)
                val size = buffer.getShort(entryOffset + 8).toInt() and 0xFFFF

                if (blockId == BLOCK_USERNAME && size == USERNAME_BLOCK_SIZE) {
                    if (offsetOrData < dataOffset || offsetOrData.toLong() + USERNAME_BLOCK_SIZE.toLong() > bytes.size.toLong()) {
                        return null
                    }
                    System.arraycopy(encodedBlock, 0, bytes, offsetOrData, USERNAME_BLOCK_SIZE)
                    return bytes
                }

                if (size > 4) {
                    if (offsetOrData < dataOffset || offsetOrData.toLong() + size.toLong() > bytes.size.toLong()) {
                        return null
                    }
                    val end = offsetOrData + size
                    if (end > nextAppendOffset) {
                        nextAppendOffset = end
                    }
                }
            }

            if (totalEntries >= MAX_BLOCK_ENTRIES || nextAppendOffset.toLong() + USERNAME_BLOCK_SIZE.toLong() > bytes.size.toLong()) {
                return null
            }
            val newEntryOffset = 4 + totalEntries * BLOCK_ENTRY_SIZE
            buffer.putInt(newEntryOffset, BLOCK_USERNAME)
            buffer.putInt(newEntryOffset + 4, nextAppendOffset)
            buffer.putShort(newEntryOffset + 8, USERNAME_BLOCK_SIZE.toShort())
            buffer.putShort(newEntryOffset + 10, ACCESS_FLAG_GLOBAL.toShort())
            System.arraycopy(encodedBlock, 0, bytes, nextAppendOffset, USERNAME_BLOCK_SIZE)
            buffer.putShort(0, (totalEntries + 1).toShort())
            return bytes
        }

        fun synthesizeDefaultConfigBytes(nickname: String): ByteArray {
            val bytes = ByteArray(CONFIG_SAVEFILE_SIZE)
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            buffer.putShort(2, HEADER_DATA_ENTRIES_OFFSET.toShort())

            val randomNumber = secureRandom.nextInt(0x10000)
            val friendCodeSeed = secureRandom.nextLong() and 0x3FFFFFFFFL
            val consoleId = friendCodeSeed or (randomNumber.toLong() shl 48)

            var entryIndex = 0
            var nextDataOffset = HEADER_DATA_ENTRIES_OFFSET

            fun addBlock(
                blockId: Int,
                accessFlags: Int,
                data: ByteArray,
            ) {
                val entryOffset = 4 + entryIndex * BLOCK_ENTRY_SIZE
                buffer.putInt(entryOffset, blockId)
                buffer.putShort(entryOffset + 8, data.size.toShort())
                buffer.putShort(entryOffset + 10, accessFlags.toShort())

                if (data.size <= 4) {
                    val inline = ByteArray(4)
                    System.arraycopy(data, 0, inline, 0, data.size)
                    System.arraycopy(inline, 0, bytes, entryOffset + 4, 4)
                } else {
                    check(nextDataOffset + data.size <= bytes.size) {
                        "3DS config savefile overflow"
                    }
                    buffer.putInt(entryOffset + 4, nextDataOffset)
                    System.arraycopy(data, 0, bytes, nextDataOffset, data.size)
                    nextDataOffset += data.size
                }
                entryIndex++
            }

            fun leLong(v: Long): ByteArray =
                ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(v).array()

            fun leInt(v: Int): ByteArray =
                ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()

            fun makeLocationNames(name: String): ByteArray {
                val entryBytes = ByteArray(0x40 * 2)
                val utf16 = name.toByteArray(StandardCharsets.UTF_16LE)
                System.arraycopy(utf16, 0, entryBytes, 0, utf16.size.coerceAtMost(entryBytes.size))
                val full = ByteArray(0x10 * entryBytes.size)
                for (slot in 0 until 0x10) {
                    System.arraycopy(entryBytes, 0, full, slot * entryBytes.size, entryBytes.size)
                }
                return full
            }

            val stereoCameraBytes =
                ByteBuffer.allocate(8 * 4).order(ByteOrder.LITTLE_ENDIAN).apply {
                    putFloat(62.0f)
                    putFloat(289.0f)
                    putFloat(76.80000305175781f)
                    putFloat(46.08000183105469f)
                    putFloat(10.0f)
                    putFloat(5.0f)
                    putFloat(55.58000183105469f)
                    putFloat(21.56999969482422f)
                }.array()

            addBlock(BLOCK_USER_TIME_OFFSET, ACCESS_FLAG_GLOBAL, leLong(0L))
            addBlock(BLOCK_BACKLIGHT_CONTROLS, ACCESS_FLAG_SYSTEM, byteArrayOf(0, 2))
            addBlock(BLOCK_STEREO_CAMERA_SETTINGS, ACCESS_FLAG_GLOBAL, stereoCameraBytes)
            addBlock(BLOCK_BACKLIGHT_NEW_3DS, ACCESS_FLAG_SYSTEM, ByteArray(8))
            addBlock(BLOCK_SOUND_OUTPUT_MODE, ACCESS_FLAG_GLOBAL, byteArrayOf(1))
            addBlock(BLOCK_CONSOLE_UNIQUE_ID_1, ACCESS_FLAG_GLOBAL, leLong(consoleId))
            addBlock(BLOCK_CONSOLE_UNIQUE_ID_2, ACCESS_FLAG_GLOBAL, leLong(consoleId))
            addBlock(BLOCK_CONSOLE_UNIQUE_ID_3, ACCESS_FLAG_GLOBAL, leInt(randomNumber))
            addBlock(BLOCK_USERNAME, ACCESS_FLAG_GLOBAL, encodeUsernameBlock(nickname))
            addBlock(BLOCK_BIRTHDAY, ACCESS_FLAG_GLOBAL, byteArrayOf(11, 7))
            addBlock(BLOCK_LANGUAGE, ACCESS_FLAG_GLOBAL, byteArrayOf(1))
            addBlock(BLOCK_COUNTRY_INFO, ACCESS_FLAG_GLOBAL, byteArrayOf(0, 0, 2, 49))
            addBlock(BLOCK_COUNTRY_NAME, ACCESS_FLAG_GLOBAL, makeLocationNames("United States"))
            addBlock(BLOCK_STATE_NAME, ACCESS_FLAG_GLOBAL, makeLocationNames("Washington DC"))
            addBlock(BLOCK_LAT_LON, ACCESS_FLAG_GLOBAL, leInt(0))
            addBlock(BLOCK_RESTRICTED_PHOTO, ACCESS_FLAG_GLOBAL, ByteArray(0xC0))
            addBlock(BLOCK_COPPACS, ACCESS_FLAG_GLOBAL, ByteArray(0x14))
            addBlock(BLOCK_PARENTAL_EMAIL, ACCESS_FLAG_GLOBAL, ByteArray(0x200))
            addBlock(BLOCK_EULA_VERSION, ACCESS_FLAG_GLOBAL, byteArrayOf(0x7F, 0x7F, 0, 0))
            addBlock(BLOCK_UNKNOWN_000E0000, ACCESS_FLAG_GLOBAL, byteArrayOf(0))
            addBlock(BLOCK_CONSOLE_MODEL, ACCESS_FLAG_SYSTEM, byteArrayOf(4, 0, 0, 0))
            addBlock(BLOCK_X_DEVICE_TOKEN, ACCESS_FLAG_SYSTEM, ByteArray(0x28))
            addBlock(BLOCK_SYSTEM_SETUP_REQUIRED, ACCESS_FLAG_SYSTEM, leInt(1))
            addBlock(BLOCK_DEBUG_MODE, ACCESS_FLAG_GLOBAL, leInt(0))
            addBlock(BLOCK_CLOCK_SEQUENCE, ACCESS_FLAG_SYSTEM, leInt(0))
            addBlock(BLOCK_SERVER_TYPE, ACCESS_FLAG_GLOBAL, byteArrayOf('L'.code.toByte(), '1'.code.toByte(), 0, 0))
            addBlock(BLOCK_UNKNOWN_00160000, ACCESS_FLAG_GLOBAL, leInt(0))
            addBlock(BLOCK_MIIVERSE_ACCESS_KEY, ACCESS_FLAG_GLOBAL, leInt(0))

            buffer.putShort(0, entryIndex.toShort())
            return bytes
        }

        private fun encodeUsernameBlock(nickname: String): ByteArray {
            val safe = sanitizeNickname(nickname)
            val block = ByteArray(USERNAME_BLOCK_SIZE)
            val utf16 = safe.toByteArray(StandardCharsets.UTF_16LE)
            System.arraycopy(utf16, 0, block, 0, utf16.size.coerceAtMost(USERNAME_UTF16_BYTES))
            return block
        }
    }
}
