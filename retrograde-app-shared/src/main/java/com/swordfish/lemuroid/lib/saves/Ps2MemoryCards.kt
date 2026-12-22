package com.swordfish.lemuroid.lib.saves

import android.content.Context
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.storage.NomediaManager
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipInputStream

object Ps2MemoryCards {
    private const val ASSET_ZIP_NAME = "armsx2-memory-card.zip"
    private const val CORE_FOLDER = "pcsx2"
    private const val CARDS_FOLDER = "$CORE_FOLDER/memcards"
    private const val GAME_CARDS_FOLDER = "$CARDS_FOLDER/games"
    private const val REPLACED_CARDS_FOLDER = "$CORE_FOLDER/memcards-previous"
    private const val SLOT_FILE = "$CARDS_FOLDER/Mcd001.ps2"
    private const val SLOT_OWNER_FILE = "$CARDS_FOLDER/slot1.txt"
    private const val INSERTED_CARD_TEMP_FILE = "$CORE_FOLDER/memcard-inserted.tmp"
    private const val STORED_CARD_TEMP_FILE = "$CORE_FOLDER/memcard-stored.tmp"
    private const val BACKUP_CARD_TEMP_FILE = "$CORE_FOLDER/memcard-backup.tmp"
    private const val OWNER_TEMP_FILE = "$CORE_FOLDER/memcard-owner.tmp"
    private const val RESTORED_CARD_TEMP_FILE = "$CORE_FOLDER/memcard-restored.tmp"
    private const val COPIED_CARD_TEMP_FILE = "$CORE_FOLDER/memcard-copied.tmp"
    private const val CARD_EXTENSION = "ps2"
    private const val PACKED_EXTENSION = "gz"
    private const val MAX_REPLACED_FOLDERS = 3
    private const val COMPARE_BUFFER_BYTES = 64 * 1024
    private val DISC_TAG_REGEX =
        Regex("\\s*[(\\[](?:disc|disk|cd|dvd)\\s*\\d+(?:\\s*of\\s*\\d+)?[)\\]]", RegexOption.IGNORE_CASE)

    fun insertCard(
        context: Context,
        systemDirectory: File,
        game: Game,
    ) {
        val cardName = cardNameOf(game.fileName)
        val slot = File(systemDirectory, SLOT_FILE)
        val owner = readSlotOwner(systemDirectory)
        val hasStoredCard = storedCardsOf(systemDirectory, cardName).any { it.exists() }
        val keepsSlotCard = slot.exists() && !hasStoredCard && (owner == null || owner == cardName)
        if (!keepsSlotCard) ejectCard(systemDirectory)

        writeSynced(File(systemDirectory, OWNER_TEMP_FILE), File(systemDirectory, SLOT_OWNER_FILE)) {
            it.write(cardName.toByteArray())
        }
        if (!keepsSlotCard) takeStoredCard(context, systemDirectory, cardName, slot)
        Timber.i("Inserted the PS2 memory card %s", cardName)
    }

    fun ejectCard(systemDirectory: File) {
        val replacedCards = ReplacedCards(systemDirectory)
        packLooseCards(systemDirectory, replacedCards)
        val slot = File(systemDirectory, SLOT_FILE)
        if (slot.exists()) {
            val cardName = readSlotOwner(systemDirectory) ?: slot.name
            val storedCard = storedCardsOf(systemDirectory, cardName).firstOrNull { it.exists() }
            when {
                storedCard != null -> {
                    if (!hasSameContent(slot, storedCard)) replacedCards.keepCopy(slot)
                    deleteCard(slot)
                }
                slot.isDirectory -> moveCard(slot, File(systemDirectory, "$GAME_CARDS_FOLDER/$cardName"))
                else -> packCard(systemDirectory, slot, packedCardOf(systemDirectory, cardName))
            }
        }
        File(systemDirectory, SLOT_OWNER_FILE).delete()
    }

    fun copyCardForRenamedGame(
        systemDirectory: File,
        oldFileName: String,
        newFileName: String,
    ) {
        val oldCardName = cardNameOf(oldFileName)
        val newCardName = cardNameOf(newFileName)
        if (oldCardName == newCardName || findCardOf(systemDirectory, newCardName) != null) return
        val card = findCardOf(systemDirectory, oldCardName) ?: return
        val tempFile = File(systemDirectory, COPIED_CARD_TEMP_FILE)
        if (card.isDirectory) {
            try {
                tempFile.deleteRecursively()
                card.copyRecursively(tempFile)
                moveCard(tempFile, File(systemDirectory, "$GAME_CARDS_FOLDER/$newCardName"))
            } finally {
                tempFile.deleteRecursively()
            }
        } else {
            writeSynced(tempFile, packedCardOf(systemDirectory, newCardName)) { output ->
                if (card.extension == PACKED_EXTENSION) {
                    card.inputStream().use { it.copyTo(output) }
                } else {
                    writePacked(card, output)
                }
            }
        }
        Timber.i("Copied the PS2 memory card %s to %s", oldCardName, newCardName)
    }

    fun collectBackupFiles(systemDirectory: File): List<File> {
        val outdatedCards =
            readSlotOwner(systemDirectory)
                ?.takeIf { File(systemDirectory, SLOT_FILE).exists() }
                ?.let { storedCardsOf(systemDirectory, it) }
                .orEmpty()
        val ownerFile = File(systemDirectory, SLOT_OWNER_FILE)
        return File(systemDirectory, CARDS_FOLDER).walkTopDown()
            .onEnter { it !in outdatedCards }
            .filter { it.isFile && it != ownerFile && it !in outdatedCards && !NomediaManager.isNomediaFile(it) }
            .toList()
    }

    fun backupPathOf(
        systemDirectory: File,
        file: File,
    ): String {
        val slot = File(systemDirectory, SLOT_FILE)
        val owner = if (findCard(systemDirectory, file) == slot) readSlotOwner(systemDirectory) else null
        val storedFile =
            when {
                owner == null -> file
                file == slot -> packedCardOf(systemDirectory, owner)
                else -> File(systemDirectory, "$GAME_CARDS_FOLDER/$owner/${file.relativeTo(slot).path}")
            }
        return storedFile.relativeTo(systemDirectory).path.replace('\\', '/')
    }

    fun <T> withBackupContent(
        systemDirectory: File,
        file: File,
        block: (File) -> T,
    ): T {
        if (findCard(systemDirectory, file) != null && !file.exists()) {
            throw IOException("The PS2 memory card ${file.path} was moved during the backup")
        }
        val isSlotCard = file == File(systemDirectory, SLOT_FILE) && readSlotOwner(systemDirectory) != null
        if (!isSlotCard) return block(file)
        val packedFile = File(systemDirectory, BACKUP_CARD_TEMP_FILE)
        return try {
            FileOutputStream(packedFile).use { writePacked(file, it) }
            block(packedFile)
        } finally {
            packedFile.delete()
        }
    }

    fun isCardPath(relativePath: String): Boolean = relativePath.startsWith("$CARDS_FOLDER/")

    fun findCard(
        systemDirectory: File,
        file: File,
    ): File? {
        val cardsFolder = File(systemDirectory, CARDS_FOLDER)
        val gameCardsFolder = File(systemDirectory, GAME_CARDS_FOLDER)
        return generateSequence(file) { it.parentFile }
            .firstOrNull { it.parentFile == gameCardsFolder || (it.parentFile == cardsFolder && it != gameCardsFolder) }
    }

    fun hasSameContent(
        first: File,
        second: File,
    ): Boolean {
        if (first.isDirectory || second.isDirectory) return false
        return openCard(first).use { firstStream -> openCard(second).use { hasSameContent(firstStream, it) } }
    }

    class ReplacedCards(private val systemDirectory: File) {
        private val copiedCards = hashSetOf<File>()
        private var folder: File? = null

        fun replaceFile(
            target: File,
            write: (OutputStream) -> Unit,
        ) {
            val tempFile = File(systemDirectory, RESTORED_CARD_TEMP_FILE)
            val keepReplacedCard = {
                val card = findCard(systemDirectory, target)
                if (card != null && card.exists() && !(target.isFile && hasSameBytes(tempFile, target))) {
                    keepCopy(card)
                }
            }
            writeSynced(tempFile, target, keepReplacedCard, write)
        }

        fun keepCopy(
            card: File,
            cardSystemDirectory: File = systemDirectory,
        ) {
            if (!copiedCards.add(card)) return
            val copyFolder = folder ?: createFolder().also { folder = it }
            val copy = File(copyFolder, card.relativeTo(File(cardSystemDirectory, CARDS_FOLDER)).path)
            card.walkTopDown().filter { it.isFile }.forEach { file ->
                val target = if (file == card) copy else File(copy, file.relativeTo(card).path)
                target.parentFile?.mkdirs()
                file.inputStream().use { input ->
                    FileOutputStream(target).use { output ->
                        input.copyTo(output)
                        output.fd.sync()
                    }
                }
            }
            Timber.i("Kept a copy of the PS2 memory card %s in %s", card.name, copyFolder.name)
        }

        private fun createFolder(): File {
            val root = File(systemDirectory, REPLACED_CARDS_FOLDER)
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

    private fun cardNameOf(fileName: String): String {
        val baseName = fileName.substringBeforeLast('.')
        val nameWithoutDisc = DISC_TAG_REGEX.replace(baseName, "").trim()
        return "${nameWithoutDisc.ifEmpty { baseName }}.$CARD_EXTENSION"
    }

    private fun readSlotOwner(systemDirectory: File): String? {
        val ownerFile = File(systemDirectory, SLOT_OWNER_FILE)
        return if (ownerFile.isFile) ownerFile.readText().takeIf { it.isNotBlank() } else null
    }

    private fun packedCardOf(
        systemDirectory: File,
        cardName: String,
    ): File = File(systemDirectory, "$GAME_CARDS_FOLDER/$cardName.$PACKED_EXTENSION")

    private fun storedCardsOf(
        systemDirectory: File,
        cardName: String,
    ): List<File> {
        val unpackedCard = File(systemDirectory, "$GAME_CARDS_FOLDER/$cardName")
        return listOf(unpackedCard, packedCardOf(systemDirectory, cardName))
    }

    private fun findCardOf(
        systemDirectory: File,
        cardName: String,
    ): File? {
        return storedCardsOf(systemDirectory, cardName).firstOrNull { it.exists() }
            ?: File(systemDirectory, SLOT_FILE).takeIf { it.exists() && readSlotOwner(systemDirectory) == cardName }
    }

    private fun takeStoredCard(
        context: Context,
        systemDirectory: File,
        cardName: String,
        slot: File,
    ) {
        val folderCard = File(systemDirectory, "$GAME_CARDS_FOLDER/$cardName")
        val packedCard = packedCardOf(systemDirectory, cardName)
        val tempFile = File(systemDirectory, INSERTED_CARD_TEMP_FILE)
        when {
            folderCard.exists() -> moveCard(folderCard, slot)
            packedCard.exists() -> {
                openCard(packedCard).use { input -> writeSynced(tempFile, slot) { input.copyTo(it) } }
                deleteCard(packedCard)
            }
            else ->
                runCatching { writeFormattedCard(context, tempFile, slot) }
                    .onFailure { Timber.w(it, "Failed to prepare a formatted PS2 memory card") }
        }
    }

    private fun packLooseCards(
        systemDirectory: File,
        replacedCards: ReplacedCards,
    ) {
        File(systemDirectory, GAME_CARDS_FOLDER).listFiles().orEmpty()
            .filter { it.isFile && it.extension.lowercase() == CARD_EXTENSION }
            .forEach { looseCard ->
                val packedCard = packedCardOf(systemDirectory, "${looseCard.nameWithoutExtension}.$CARD_EXTENSION")
                if (packedCard.exists() && !hasSameContent(looseCard, packedCard)) {
                    replacedCards.keepCopy(packedCard)
                }
                packCard(systemDirectory, looseCard, packedCard)
            }
    }

    private fun packCard(
        systemDirectory: File,
        card: File,
        packedCard: File,
    ) {
        val tempFile = File(systemDirectory, STORED_CARD_TEMP_FILE)
        val checkPackedCard = {
            val isSame =
                card.inputStream().use { original ->
                    GZIPInputStream(tempFile.inputStream()).use { hasSameContent(original, it) }
                }
            if (!isSame) throw IOException("The packed PS2 memory card ${packedCard.name} differs from the original")
        }
        writeSynced(tempFile, packedCard, checkPackedCard) { writePacked(card, it) }
        deleteCard(card)
    }

    private fun writePacked(
        card: File,
        output: OutputStream,
    ) {
        val packedOutput = GZIPOutputStream(output)
        card.inputStream().use { it.copyTo(packedOutput) }
        packedOutput.finish()
    }

    private fun openCard(card: File): InputStream {
        val input = card.inputStream()
        return if (card.extension == PACKED_EXTENSION) GZIPInputStream(input) else input
    }

    private fun hasSameBytes(
        first: File,
        second: File,
    ): Boolean {
        return first.inputStream().use { firstStream ->
            second.inputStream().use { hasSameContent(firstStream, it) }
        }
    }

    private fun hasSameContent(
        first: InputStream,
        second: InputStream,
    ): Boolean {
        val firstBuffer = ByteArray(COMPARE_BUFFER_BYTES)
        val secondBuffer = ByteArray(COMPARE_BUFFER_BYTES)
        do {
            val size = readChunk(first, firstBuffer)
            if (size != readChunk(second, secondBuffer) || !firstBuffer.contentEquals(secondBuffer)) return false
        } while (size == COMPARE_BUFFER_BYTES)
        return true
    }

    private fun readChunk(
        input: InputStream,
        buffer: ByteArray,
    ): Int {
        var size = 0
        while (size < buffer.size) {
            val count = input.read(buffer, size, buffer.size - size)
            if (count < 0) break
            size += count
        }
        return size
    }

    private fun deleteCard(card: File) {
        if (!card.deleteRecursively()) throw IOException("Cannot delete ${card.path}")
    }

    private fun writeFormattedCard(
        context: Context,
        tempFile: File,
        slot: File,
    ) {
        context.assets.open(ASSET_ZIP_NAME).use { assetStream ->
            ZipInputStream(assetStream.buffered()).use { zipStream ->
                if (zipStream.nextEntry == null) throw IOException("$ASSET_ZIP_NAME is empty")
                writeSynced(tempFile, slot) { zipStream.copyTo(it) }
            }
        }
    }

    private fun writeSynced(
        tempFile: File,
        target: File,
        beforeReplace: () -> Unit = {},
        write: (OutputStream) -> Unit,
    ) {
        try {
            tempFile.parentFile?.mkdirs()
            FileOutputStream(tempFile).use { output ->
                write(output)
                output.fd.sync()
            }
            beforeReplace()
            moveCard(tempFile, target)
        } finally {
            tempFile.delete()
        }
    }

    private fun moveCard(
        source: File,
        target: File,
    ) {
        target.parentFile?.mkdirs()
        if (!source.renameTo(target)) throw IOException("Cannot move ${source.path} to ${target.path}")
    }
}
