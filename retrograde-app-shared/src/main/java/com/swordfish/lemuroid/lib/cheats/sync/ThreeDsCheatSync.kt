package com.swordfish.lemuroid.lib.cheats.sync

import com.swordfish.lemuroid.lib.cheats.CheatFormatter
import com.swordfish.lemuroid.lib.cheats.CheatSupport
import com.swordfish.lemuroid.lib.cheats.GameIdentity
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Cheat
import com.swordfish.lemuroid.lib.library.db.entity.Game
import timber.log.Timber
import java.io.File
import java.util.Locale

object ThreeDsCheatSync {
    private val TITLE_ID_REGEX = Regex("""^[0-9A-Fa-f]{16}$""")
    private const val AZAHAR_DIR = "Azahar"
    private const val CITRA_DIR = "Citra"
    private const val CHEATS_SUBDIR = "cheats"
    private const val APP_CHEAT_TAG = "*AlphaLemuroid"

    fun resolveUserDirs(
        savesDir: File,
        coreId: CoreID?,
    ): List<File> {
        val azaharDir = File(savesDir, AZAHAR_DIR)
        val citraDir = File(savesDir, CITRA_DIR)
        return when (coreId) {
            CoreID.CITRA -> listOfNotNull(citraDir, azaharDir.takeIf { it.isDirectory })
            CoreID.AZAHAR -> listOfNotNull(azaharDir, citraDir.takeIf { it.isDirectory })
            else -> listOfNotNull(azaharDir, citraDir.takeIf { it.isDirectory })
        }
    }

    fun sync(
        savesDir: File,
        coreId: CoreID?,
        game: Game,
        identity: GameIdentity,
        cheats: List<Cheat>,
        hardcoreActive: Boolean,
    ): NativeCheatSyncResult {
        val titleId = normalizeTitleId(identity.threeDsTitleId)

        val applicable = if (hardcoreActive) emptyList() else CheatSupport.filterApplicableCheats(cheats)
        if (hardcoreActive || applicable.isEmpty()) {
            removeAppCheats(savesDir, coreId, titleId)
            Timber.i(
                "3DS cheat sync: disabled (hardcore=%s, activeCheats=%d, titleId=%s)",
                hardcoreActive,
                applicable.size,
                titleId,
            )
            return NativeCheatSyncResult(
                extraCoreVariables = emptyList(),
                syncedFilePath = null,
                missingIdentity = false,
            )
        }

        if (titleId == null) {
            Timber.w("3DS cheat sync: unable to resolve 16-hex TitleID for %s", game.fileName)
            return NativeCheatSyncResult(
                extraCoreVariables = emptyList(),
                syncedFilePath = null,
                missingIdentity = true,
            )
        }

        val formattedBlocks =
            applicable.mapNotNull { cheat ->
                val lines =
                    CheatFormatter.formatLinesForCore(
                        systemId = SystemID.NINTENDO_3DS.dbname,
                        cheatType = cheat.cheatType,
                        rawCode = cheat.code,
                    ).filter { it.isNotBlank() }
                if (lines.isEmpty()) null else sanitizeTitle(cheat.title) to lines
            }

        if (formattedBlocks.isEmpty()) {
            removeAppCheats(savesDir, coreId, titleId)
            return NativeCheatSyncResult(
                extraCoreVariables = emptyList(),
                syncedFilePath = null,
                missingIdentity = false,
            )
        }

        val content = buildGatewayTxt(formattedBlocks)
        val targetFiles = cheatFiles(savesDir, coreId, titleId)
        targetFiles.forEach { writeAppCheats(it, content) }
        val primaryPath = targetFiles.first().absolutePath

        Timber.i(
            "3DS cheat sync: wrote %d active cheats to %s",
            formattedBlocks.size,
            primaryPath,
        )
        return NativeCheatSyncResult(
            extraCoreVariables = emptyList(),
            syncedFilePath = primaryPath,
            missingIdentity = false,
        )
    }

    fun removeAppCheats(
        savesDir: File,
        coreId: CoreID?,
        titleId: String?,
    ) {
        val normalizedTitleId = normalizeTitleId(titleId) ?: return
        cheatFiles(savesDir, coreId, normalizedTitleId).forEach { writeAppCheats(it, "") }
    }

    private fun normalizeTitleId(titleId: String?): String? =
        titleId?.trim()?.uppercase(Locale.ROOT)?.takeIf { TITLE_ID_REGEX.matches(it) }

    private fun cheatFiles(
        savesDir: File,
        coreId: CoreID?,
        titleId: String,
    ): List<File> =
        resolveUserDirs(savesDir, coreId).map { File(File(it, CHEATS_SUBDIR), "$titleId.txt") }

    private fun writeAppCheats(
        file: File,
        appCheats: String,
    ) {
        val existing = if (file.isFile) file.readText(Charsets.ISO_8859_1) else ""
        val own = withoutAppCheats(existing)
        val lineEnd = if (appCheats.isEmpty() || own.isEmpty() || own.endsWith("\n")) "" else "\n"
        val updated = own + lineEnd + appCheats
        when {
            updated == existing -> return
            updated.isBlank() -> file.delete()
            else -> {
                file.parentFile?.mkdirs()
                writeAtomic(file, updated)
            }
        }
    }

    private fun withoutAppCheats(content: String): String {
        if (content.lineSequence().none { it.trim() == APP_CHEAT_TAG }) return content
        val blocks = mutableListOf(mutableListOf<String>())
        for (line in content.removeSuffix("\n").split('\n')) {
            if (line.trimStart().startsWith("[")) blocks.add(mutableListOf())
            blocks.last().add(line)
        }
        return blocks
            .filter { block -> block.none { it.trim() == APP_CHEAT_TAG } }
            .flatten()
            .joinToString("") { "$it\n" }
    }

    internal fun buildGatewayTxt(blocks: List<Pair<String, List<String>>>): String {
        val sb = StringBuilder()
        blocks.forEach { (title, lines) ->
            sb.append('[').append(title).append("]\n")
            sb.append(APP_CHEAT_TAG).append('\n')
            sb.append("*citra_enabled\n")
            for (line in lines) {
                sb.append(line).append('\n')
            }
        }
        return sb.toString()
    }

    private fun sanitizeTitle(rawTitle: String): String {
        return rawTitle
            .replace('\r', ' ')
            .replace('\n', ' ')
            .replace('[', '(')
            .replace(']', ')')
            .trim()
            .ifEmpty { "Cheat" }
            .toByteArray(Charsets.UTF_8)
            .toString(Charsets.ISO_8859_1)
    }

    private fun writeAtomic(
        target: File,
        content: String,
    ) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(content, Charsets.ISO_8859_1)
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }
}
