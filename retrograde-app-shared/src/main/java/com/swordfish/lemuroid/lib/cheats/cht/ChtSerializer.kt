package com.swordfish.lemuroid.lib.cheats.cht

import com.swordfish.lemuroid.lib.cheats.CheatFormatter
import com.swordfish.lemuroid.lib.cheats.CheatType
import com.swordfish.lemuroid.lib.cheats.CheatValidator
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Cheat
import java.io.OutputStream

object ChtSerializer {
    private fun escapeValue(value: String): String =
        value.replace("\\", "\\\\").replace("\"", "\\\"")

    fun serialize(cheats: List<Cheat>): String {
        val sb = StringBuilder()
        sb.append("cheats = ${cheats.size}\n\n")

        for ((idx, cheat) in cheats.withIndex()) {
            val escapedDesc = escapeValue(cheat.title)
            val chtCode =
                cheat.code
                    .split(Regex("[\\r\\n+]+"))
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .joinToString("+")

            sb.append("cheat${idx}_desc = \"$escapedDesc\"\n")
            sb.append("cheat${idx}_code = \"$chtCode\"\n")
            sb.append("cheat${idx}_enable = ${cheat.enabled}\n\n")
        }

        return sb.toString()
    }

    fun serialize(
        outputStream: OutputStream,
        cheats: List<Cheat>,
    ) {
        val content = serialize(cheats)
        outputStream.write(content.toByteArray(Charsets.UTF_8))
        outputStream.flush()
    }

    fun serializePnach(cheats: List<Cheat>): String {
        val sb = StringBuilder()
        sb.append("// Exported by AlphaLemuroid\n\n")
        for (cheat in cheats) {
            val cleanTitle = cheat.title.replace('[', '(').replace(']', ')').replace('\n', ' ').trim()
            sb.append("[$cleanTitle]\n")
            cheat.description?.trim()?.takeIf { it.isNotEmpty() }?.let { desc ->
                sb.append("description=").append(desc.replace('\n', ' ')).append('\n')
            }
            cheat.code
                .lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .forEach { line ->
                    sb.append(line).append('\n')
                }
            sb.append('\n')
        }
        return sb.toString()
    }

    fun serializePnach(
        outputStream: OutputStream,
        cheats: List<Cheat>,
    ) {
        val content = serializePnach(cheats)
        outputStream.write(content.toByteArray(Charsets.UTF_8))
        outputStream.flush()
    }

    fun serializeDolphinIni(cheats: List<Cheat>): String {
        val gecko = mutableListOf<Pair<Cheat, List<String>>>()
        val ar = mutableListOf<Pair<Cheat, List<String>>>()
        val onFrame = mutableListOf<Pair<Cheat, List<String>>>()

        for (cheat in cheats) {
            val type =
                CheatType.findById(cheat.cheatType)
                    ?: CheatValidator.detectType(cheat.systemId, cheat.code)
                    ?: CheatType.DOLPHIN_GECKO
            val lines =
                CheatFormatter.formatLinesForCore(cheat.systemId, type.id, cheat.code)
                    .filter { it.isNotBlank() }
            if (lines.isEmpty()) continue
            when (type) {
                CheatType.DOLPHIN_ACTION_REPLAY -> ar.add(cheat to lines)
                CheatType.DOLPHIN_PATCH -> onFrame.add(cheat to lines)
                else -> gecko.add(cheat to lines)
            }
        }

        val sb = StringBuilder()
        sb.append("# Exported by AlphaLemuroid\n")

        fun appendSection(
            sectionName: String,
            enabledSectionName: String,
            items: List<Pair<Cheat, List<String>>>,
        ) {
            if (items.isEmpty()) return
            sb.append("\n[").append(sectionName).append("]\n")
            val enabledTitles = mutableListOf<String>()
            for ((cheat, lines) in items) {
                val cleanTitle = cheat.title.replace('\r', ' ').replace('\n', ' ').trim().removePrefix("$").ifEmpty { "Cheat" }
                sb.append('$').append(cleanTitle).append('\n')
                cheat.description?.trim()?.takeIf { it.isNotEmpty() }?.let { desc ->
                    desc.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.forEach { noteLine ->
                        sb.append('*').append(noteLine).append('\n')
                    }
                }
                for (line in lines) {
                    sb.append(line).append('\n')
                }
                if (cheat.enabled) {
                    enabledTitles.add(cleanTitle)
                }
            }
            if (enabledTitles.isNotEmpty()) {
                sb.append("\n[").append(enabledSectionName).append("]\n")
                for (title in enabledTitles) {
                    sb.append('$').append(title).append('\n')
                }
            }
        }

        appendSection("Gecko", "Gecko_Enabled", gecko)
        appendSection("ActionReplay", "ActionReplay_Enabled", ar)
        appendSection("OnFrame", "OnFrame_Enabled", onFrame)
        return sb.toString()
    }

    fun serializeDolphinIni(
        outputStream: OutputStream,
        cheats: List<Cheat>,
    ) {
        val content = serializeDolphinIni(cheats)
        outputStream.write(content.toByteArray(Charsets.UTF_8))
        outputStream.flush()
    }

    fun serializeThreeDsGateway(cheats: List<Cheat>): String {
        val sb = StringBuilder()
        for ((idx, cheat) in cheats.withIndex()) {
            val lines =
                CheatFormatter.formatLinesForCore(SystemID.NINTENDO_3DS.dbname, cheat.cheatType, cheat.code)
                    .filter { it.isNotBlank() }
            if (lines.isEmpty()) continue
            if (idx > 0 && sb.isNotEmpty()) sb.append('\n')
            val cleanTitle = cheat.title.replace('[', '(').replace(']', ')').replace('\n', ' ').trim().ifEmpty { "Cheat" }
            sb.append('[').append(cleanTitle).append("]\n")
            if (cheat.enabled) {
                sb.append("*citra_enabled\n")
            }
            cheat.description?.trim()?.takeIf { it.isNotEmpty() }?.let { desc ->
                desc.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.forEach { noteLine ->
                    if (!noteLine.equals("citra_enabled", ignoreCase = true)) {
                        sb.append('*').append(noteLine).append('\n')
                    }
                }
            }
            for (line in lines) {
                sb.append(line).append('\n')
            }
        }
        return sb.toString()
    }

    fun serializeThreeDsGateway(
        outputStream: OutputStream,
        cheats: List<Cheat>,
    ) {
        val content = serializeThreeDsGateway(cheats)
        outputStream.write(content.toByteArray(Charsets.UTF_8))
        outputStream.flush()
    }

    fun serializeEntries(entries: List<ChtEntry>): String {
        val sb = StringBuilder()
        sb.append("cheats = ${entries.size}\n\n")

        for ((idx, entry) in entries.withIndex()) {
            val escapedDesc = escapeValue(entry.description)
            val chtCode =
                entry.code
                    .split(Regex("[\\r\\n+]+"))
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .joinToString("+")

            sb.append("cheat${idx}_desc = \"$escapedDesc\"\n")
            sb.append("cheat${idx}_code = \"$chtCode\"\n")
            sb.append("cheat${idx}_enable = ${entry.enabled}\n")
            if (entry.handler != null) {
                sb.append("cheat${idx}_handler = ${entry.handler}\n")
            }
            if (entry.memorySearchSize != null) {
                sb.append("cheat${idx}_memory_search_size = ${entry.memorySearchSize}\n")
            }
            if (entry.cheatType != null) {
                sb.append("cheat${idx}_cheat_type = ${entry.cheatType}\n")
            }
            if (entry.repeatCount != null) {
                sb.append("cheat${idx}_repeat_count = ${entry.repeatCount}\n")
            }
            if (entry.repeatAddToValue != null) {
                sb.append("cheat${idx}_repeat_add_to_value = ${entry.repeatAddToValue}\n")
            }
            if (entry.repeatAddToAddress != null) {
                sb.append("cheat${idx}_repeat_add_to_address = ${entry.repeatAddToAddress}\n")
            }
            for ((k, v) in entry.extraFields) {
                sb.append("cheat${idx}_$k = \"${escapeValue(v)}\"\n")
            }
            sb.append("\n")
        }

        return sb.toString()
    }

    fun serializeEntries(
        outputStream: OutputStream,
        entries: List<ChtEntry>,
    ) {
        val content = serializeEntries(entries)
        outputStream.write(content.toByteArray(Charsets.UTF_8))
        outputStream.flush()
    }
}
