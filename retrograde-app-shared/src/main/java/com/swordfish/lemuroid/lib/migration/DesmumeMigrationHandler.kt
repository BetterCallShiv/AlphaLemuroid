package com.swordfish.lemuroid.lib.migration

import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import timber.log.Timber
import java.io.File

// TODO Get rid of this as soon as Desmume is gone
class DesmumeMigrationHandler(
    private val directoriesManager: DirectoriesManager,
) {
    fun resolveSaveData(
        game: Game,
        coreID: CoreID,
        defaultData: ByteArray?,
    ): SaveDataResult {
        if (coreID != CoreID.DESMUME && coreID != CoreID.MELONDS) {
            return SaveDataResult(defaultData, null)
        }

        val savesDirectory = directoriesManager.getSavesDirectory()
        val baseFileName = game.fileName.substringBeforeLast(".", game.fileName)
        val srmFile = File(savesDirectory, "$baseFileName.$SRM_EXTENSION")
        val savFile = File(savesDirectory, "$baseFileName.$SAV_EXTENSION")
        val dsvFile = File(savesDirectory, "$baseFileName.$DSV_EXTENSION")
        val resolvedSrmFile =
            when {
                srmFile.exists() && srmFile.length() > 0 -> srmFile
                savFile.exists() && savFile.length() > 0 -> savFile
                else -> srmFile
            }
        val srmData = defaultData?.takeIf { it.isNotEmpty() } ?: resolvedSrmFile.readBytesIfValid()
        val srmInfo = SaveCandidate(resolvedSrmFile, srmData)
        val dsvRawData = dsvFile.readBytesIfValid()?.let(::convertDsvToRaw)?.takeIf { it.isNotEmpty() }
        val dsvInfo = SaveCandidate(dsvFile, dsvRawData)

        return selectRawSave(baseFileName, coreID, srmInfo, dsvInfo)
    }

    data class SaveDataResult(val data: ByteArray?, val timestampOverride: Long?)

    fun hasPendingDesmumeSaves(): Boolean {
        return directoriesManager.getSavesDirectory().hasAnyFileWithExtension(DSV_EXTENSION)
    }

    private data class SaveCandidate(
        val file: File,
        val data: ByteArray?,
    ) {
        val isValid: Boolean = file.exists() && file.length() > 0 && data != null && data.isNotEmpty()
        val timestamp: Long = if (isValid) file.lastModified() else 0
    }

    private fun selectRawSave(
        baseFileName: String,
        coreID: CoreID,
        srmInfo: SaveCandidate,
        dsvInfo: SaveCandidate,
    ): SaveDataResult {
        if (dsvInfo.data != null && (!srmInfo.isValid || dsvInfo.timestamp > srmInfo.timestamp)) {
            Timber.i("Using DSV save (footer stripped) for %s when launching %s", baseFileName, coreID.coreName)
            return SaveDataResult(dsvInfo.data, dsvInfo.timestamp.takeIf { it > 0L })
        }

        if (srmInfo.data != null) {
            Timber.d("Using SRM save for %s when launching %s", baseFileName, coreID.coreName)
            return SaveDataResult(srmInfo.data, srmInfo.timestamp.takeIf { it > 0L })
        }

        Timber.d("No save available for %s when launching %s", baseFileName, coreID.coreName)
        return SaveDataResult(null, null)
    }

    private fun File.readBytesSafely(): ByteArray? {
        return runCatching { readBytes() }
            .getOrElse {
                Timber.w(it, "Unable to read save file %s", absolutePath)
                null
            }
    }

    private fun File.readBytesIfValid(): ByteArray? {
        return if (exists() && length() > 0) {
            readBytesSafely()
        } else {
            null
        }
    }

    private fun convertDsvToRaw(data: ByteArray): ByteArray {
        val footerIndex = data.indexOfSubArray(DESMUME_FOOTER_PREFIX)
        return if (footerIndex >= 0) {
            data.copyOf(footerIndex)
        } else {
            data
        }
    }

    private fun ByteArray.indexOfSubArray(pattern: ByteArray): Int {
        if (pattern.isEmpty() || this.size < pattern.size) return -1
        outer@ for (i in 0..this.size - pattern.size) {
            for (j in pattern.indices) {
                if (this[i + j] != pattern[j]) continue@outer
            }
            return i
        }
        return -1
    }

    private fun File.hasAnyFileWithExtension(extension: String): Boolean {
        val files = listFiles { _, name -> name.endsWith(".$extension", ignoreCase = true) }
        return files?.any { it.length() > 0 } == true
    }

    companion object {
        private const val SRM_EXTENSION = "srm"
        private const val SAV_EXTENSION = "sav"
        private const val DSV_EXTENSION = "dsv"
        private val DESMUME_FOOTER_PREFIX =
            "|<--Snip above here to create a raw sav by excluding this DeSmuME savedata footer:"
                .toByteArray(Charsets.US_ASCII)
    }
}
