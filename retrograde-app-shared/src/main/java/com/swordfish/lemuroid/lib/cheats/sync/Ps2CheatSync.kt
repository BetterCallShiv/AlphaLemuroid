package com.swordfish.lemuroid.lib.cheats.sync

import com.swordfish.lemuroid.lib.cheats.CheatFormatter
import com.swordfish.lemuroid.lib.cheats.CheatSupport
import com.swordfish.lemuroid.lib.cheats.GameIdentity
import com.swordfish.lemuroid.lib.core.CoreVariable
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Cheat
import com.swordfish.lemuroid.lib.library.db.entity.Game
import timber.log.Timber
import java.io.File
import java.util.Locale

object Ps2CheatSync {
    private const val CHEATS_SUBDIR = "pcsx2/cheats"
    private const val MANAGED_SUFFIX = "_alphalemuroid.pnach"
    const val CORE_OPTION_CHEATS = "armsx2_cheats"

    fun sync(
        systemDir: File,
        game: Game,
        identity: GameIdentity,
        cheats: List<Cheat>,
        hardcoreActive: Boolean,
    ): NativeCheatSyncResult {
        val cheatsDir = File(systemDir, CHEATS_SUBDIR)
        val serial = identity.serial?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
        val crc = identity.ps2ElfCrc?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }

        val serialFile = serial?.let { File(cheatsDir, "$it$MANAGED_SUFFIX") }
        val crcFile = crc?.let { File(cheatsDir, "$it$MANAGED_SUFFIX") }

        fun deleteManagedFiles() {
            serialFile?.let { if (it.isFile) it.delete() }
            crcFile?.let { if (it.isFile) it.delete() }
        }

        val applicable = if (hardcoreActive) emptyList() else CheatSupport.filterApplicableCheats(cheats)
        if (hardcoreActive || applicable.isEmpty()) {
            deleteManagedFiles()
            Timber.i(
                "PS2 cheat sync: disabled (hardcore=%s, activeCheats=%d, serial=%s)",
                hardcoreActive,
                applicable.size,
                serial,
            )
            return NativeCheatSyncResult(
                extraCoreVariables = listOf(CoreVariable(CORE_OPTION_CHEATS, "disabled")),
                syncedFilePath = null,
                missingIdentity = false,
            )
        }

        val formattedBlocks =
            applicable.mapNotNull { cheat ->
                val lines =
                    CheatFormatter.formatLinesForCore(
                        systemId = SystemID.PS2.dbname,
                        cheatType = cheat.cheatType,
                        rawCode = cheat.code,
                    ).filter { it.isNotBlank() }
                if (lines.isEmpty()) null else cheat.title to lines
            }

        if (formattedBlocks.isEmpty()) {
            deleteManagedFiles()
            return NativeCheatSyncResult(
                extraCoreVariables = listOf(CoreVariable(CORE_OPTION_CHEATS, "disabled")),
                syncedFilePath = null,
                missingIdentity = false,
            )
        }

        val targetFile = serialFile ?: crcFile
        if (targetFile == null) {
            Timber.w("PS2 cheat sync: unable to resolve serial or ELF CRC for %s", game.fileName)
            return NativeCheatSyncResult(
                extraCoreVariables = listOf(CoreVariable(CORE_OPTION_CHEATS, "disabled")),
                syncedFilePath = null,
                missingIdentity = true,
            )
        }

        if (serialFile != null && crcFile != null && crcFile != serialFile && crcFile.isFile) {
            crcFile.delete()
        }

        val content = buildUnlabelledPnach(game.displayName(), serial ?: crc.orEmpty(), formattedBlocks)
        cheatsDir.mkdirs()
        writeAtomic(targetFile, content)

        val lineCount = formattedBlocks.sumOf { it.second.size }
        Timber.i(
            "PS2 cheat sync: wrote %d active cheats (%d directives) to %s",
            formattedBlocks.size,
            lineCount,
            targetFile.absolutePath,
        )
        return NativeCheatSyncResult(
            extraCoreVariables = listOf(CoreVariable(CORE_OPTION_CHEATS, "enabled")),
            syncedFilePath = targetFile.absolutePath,
            missingIdentity = false,
        )
    }

    internal fun buildUnlabelledPnach(
        gameTitle: String,
        gameCode: String,
        blocks: List<Pair<String, List<String>>>,
    ): String {
        val sb = StringBuilder()
        sb.append("// AlphaLemuroid managed PS2 cheats & patches\n")
        sb.append("// Game: ").append(gameTitle.replace('\n', ' '))
        if (gameCode.isNotBlank()) {
            sb.append(" (").append(gameCode).append(')')
        }
        sb.append("\n")

        for ((title, lines) in blocks) {
            sb.append("\n// [").append(title.replace('\n', ' ')).append("]\n")
            for (line in lines) {
                sb.append(line).append('\n')
            }
        }
        return sb.toString()
    }

    private fun writeAtomic(
        targetFile: File,
        content: String,
    ) {
        val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
        try {
            tempFile.writeText(content, Charsets.UTF_8)
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
            }
        } finally {
            if (tempFile.exists()) {
                tempFile.delete()
            }
        }
    }
}
