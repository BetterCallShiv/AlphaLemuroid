package com.swordfish.lemuroid.lib.cheats.sync

import com.swordfish.lemuroid.lib.cheats.CheatFormatter
import com.swordfish.lemuroid.lib.cheats.CheatSupport
import com.swordfish.lemuroid.lib.cheats.CheatType
import com.swordfish.lemuroid.lib.cheats.CheatValidator
import com.swordfish.lemuroid.lib.cheats.GameIdentity
import com.swordfish.lemuroid.lib.core.CoreVariable
import com.swordfish.lemuroid.lib.library.db.entity.Cheat
import com.swordfish.lemuroid.lib.library.db.entity.Game
import timber.log.Timber
import java.io.File
import java.util.Locale

object DolphinCheatSync {
    private const val GAME_SETTINGS_SUBDIR = "User/GameSettings"
    const val CORE_OPTION_CHEATS_ENABLED = "dolphin_cheats_enabled"
    const val CORE_OPTION_CHEATS_IMPORT = "dolphin_cheats_import"

    private const val APP_CHEAT_TAG = "(AlphaLemuroid)"
    private const val BYTE_ORDER_MARK = "\u00EF\u00BB\u00BF"
    private val MANAGED_CHEAT_SECTIONS =
        setOf(
            "gecko",
            "gecko_enabled",
            "actionreplay",
            "actionreplay_enabled",
            "onframe",
            "onframe_enabled",
        )

    private class IniBlock(
        val sectionName: String?,
        val lines: MutableList<String>,
    )

    internal data class CheatBlock(
        val title: String,
        val lines: List<String>,
    )

    fun sync(
        savesDir: File,
        game: Game,
        identity: GameIdentity,
        cheats: List<Cheat>,
        hardcoreActive: Boolean,
    ): NativeCheatSyncResult {
        val disabledOptions =
            listOf(
                CoreVariable(CORE_OPTION_CHEATS_ENABLED, "disabled"),
                CoreVariable(CORE_OPTION_CHEATS_IMPORT, "disabled"),
            )
        val enabledOptions =
            listOf(
                CoreVariable(CORE_OPTION_CHEATS_ENABLED, "enabled"),
                CoreVariable(CORE_OPTION_CHEATS_IMPORT, "disabled"),
            )

        val gameId6 =
            identity.nintendoGameId6
                ?.trim()
                ?.uppercase(Locale.ROOT)
                ?.takeIf { it.length == 6 }
        val settingsDir = File(savesDir, GAME_SETTINGS_SUBDIR)
        val targetFile = gameId6?.let { File(settingsDir, "$it.ini") }

        val applicable = if (hardcoreActive) emptyList() else CheatSupport.filterApplicableCheats(cheats)
        if (hardcoreActive || applicable.isEmpty()) {
            targetFile?.let { writeAppCheats(it, emptyList(), emptyList(), emptyList()) }
            Timber.i(
                "Dolphin cheat sync: disabled (hardcore=%s, activeCheats=%d, gameId=%s)",
                hardcoreActive,
                applicable.size,
                gameId6,
            )
            return NativeCheatSyncResult(
                extraCoreVariables = if (hardcoreActive) disabledOptions else emptyList(),
                syncedFilePath = null,
                missingIdentity = false,
            )
        }

        if (targetFile == null) {
            Timber.w("Dolphin cheat sync: unable to resolve 6-char Nintendo GameID for %s", game.fileName)
            return NativeCheatSyncResult(
                extraCoreVariables = emptyList(),
                syncedFilePath = null,
                missingIdentity = true,
            )
        }

        val geckoBlocks = mutableListOf<CheatBlock>()
        val arBlocks = mutableListOf<CheatBlock>()
        val onFrameBlocks = mutableListOf<CheatBlock>()

        for (cheat in applicable) {
            val type =
                CheatType.findById(cheat.cheatType)
                    ?: CheatValidator.detectType(game.systemId, cheat.code)
                    ?: CheatType.DOLPHIN_GECKO
            val formattedLines =
                CheatFormatter.formatLinesForCore(game.systemId, type.id, cheat.code)
                    .filter { it.isNotBlank() }
            if (formattedLines.isEmpty()) continue

            val targetList =
                when (type) {
                    CheatType.DOLPHIN_ACTION_REPLAY -> arBlocks
                    CheatType.DOLPHIN_PATCH -> onFrameBlocks
                    else -> geckoBlocks
                }
            val uniqueTitle = makeUniqueTitle(cheat.title, targetList)
            targetList.add(CheatBlock(uniqueTitle, formattedLines))
        }

        writeAppCheats(targetFile, geckoBlocks, arBlocks, onFrameBlocks)
        if (geckoBlocks.isEmpty() && arBlocks.isEmpty() && onFrameBlocks.isEmpty()) {
            return NativeCheatSyncResult(
                extraCoreVariables = emptyList(),
                syncedFilePath = null,
                missingIdentity = false,
            )
        }

        Timber.i(
            "Dolphin cheat sync: wrote %d Gecko, %d AR, %d OnFrame cheats to %s",
            geckoBlocks.size,
            arBlocks.size,
            onFrameBlocks.size,
            targetFile.absolutePath,
        )
        return NativeCheatSyncResult(
            extraCoreVariables = enabledOptions,
            syncedFilePath = targetFile.absolutePath,
            missingIdentity = false,
        )
    }

    private fun writeAppCheats(
        file: File,
        gecko: List<CheatBlock>,
        actionReplay: List<CheatBlock>,
        onFrame: List<CheatBlock>,
    ) {
        val existing = if (file.isFile) file.readText(Charsets.ISO_8859_1) else ""
        val merged = mergeIniWithCheats(existing, gecko, actionReplay, onFrame)
        when {
            merged == existing -> return
            merged.isBlank() -> file.delete()
            else -> {
                file.parentFile?.mkdirs()
                writeAtomic(file, merged)
            }
        }
    }

    internal fun mergeIniWithCheats(
        existingIni: String?,
        gecko: List<CheatBlock>,
        actionReplay: List<CheatBlock>,
        onFrame: List<CheatBlock>,
    ): String {
        val existing = existingIni.orEmpty()
        val blocks = splitIniBlocks(existing).toMutableList()
        var changed = false
        val iterator = blocks.iterator()
        while (iterator.hasNext()) {
            val block = iterator.next()
            if (!removeAppCheats(block)) continue
            changed = true
            if (block.lines.drop(1).all { it.isBlank() }) iterator.remove()
        }

        fun addLines(
            sectionName: String,
            lines: List<String>,
        ) {
            if (lines.isEmpty()) return
            changed = true
            val section =
                blocks.lastOrNull { sectionName.equals(it.sectionName, ignoreCase = true) }
                    ?: IniBlock(sectionName, mutableListOf("[$sectionName]")).also { blocks.add(it) }
            section.lines.addAll(lines)
        }

        fun addCheatSection(
            sectionName: String,
            enabledSectionName: String,
            cheats: List<CheatBlock>,
        ) {
            addLines(sectionName, cheats.flatMap { listOf("$${it.title}") + it.lines })
            addLines(enabledSectionName, cheats.map { "$${it.title}" })
        }

        addCheatSection("Gecko", "Gecko_Enabled", gecko)
        addCheatSection("ActionReplay", "ActionReplay_Enabled", actionReplay)
        addCheatSection("OnFrame", "OnFrame_Enabled", onFrame)

        if (!changed) return existing
        return blocks.flatMap { it.lines }.joinToString("") { "$it\n" }
    }

    private fun splitIniBlocks(ini: String): List<IniBlock> {
        if (ini.isEmpty()) return emptyList()
        val blocks = mutableListOf<IniBlock>()
        for (line in ini.removeSuffix("\n").split('\n')) {
            val header = if (blocks.isEmpty()) line.removePrefix(BYTE_ORDER_MARK) else line
            if (header.startsWith("[") && header.contains(']')) {
                blocks.add(IniBlock(header.substring(1, header.indexOf(']')), mutableListOf(line)))
            } else {
                if (blocks.isEmpty()) blocks.add(IniBlock(null, mutableListOf()))
                blocks.last().lines.add(line)
            }
        }
        return blocks
    }

    private fun removeAppCheats(block: IniBlock): Boolean {
        if (block.sectionName?.lowercase(Locale.ROOT) !in MANAGED_CHEAT_SECTIONS) return false
        var insideAppCheat = false
        return block.lines.removeAll { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("$") || trimmed.startsWith("+")) {
                insideAppCheat = trimmed.endsWith(APP_CHEAT_TAG)
            }
            insideAppCheat && trimmed.isNotEmpty() && !trimmed.startsWith("#")
        }
    }

    private fun makeUniqueTitle(
        rawTitle: String,
        existing: List<CheatBlock>,
    ): String {
        val base =
            rawTitle
                .replace('\r', ' ')
                .replace('\n', ' ')
                .replace('[', '(')
                .replace(']', ')')
                .replace("#", "")
                .trim()
                .removePrefix("$")
                .removeSuffix(APP_CHEAT_TAG)
                .trim()
                .ifEmpty { "Cheat" }
                .toByteArray(Charsets.UTF_8)
                .toString(Charsets.ISO_8859_1)
        val usedNames = existing.map { it.title }.toSet()
        if ("$base $APP_CHEAT_TAG" !in usedNames) return "$base $APP_CHEAT_TAG"
        var suffix = 2
        while ("$base ($suffix) $APP_CHEAT_TAG" in usedNames) {
            suffix++
        }
        return "$base ($suffix) $APP_CHEAT_TAG"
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
