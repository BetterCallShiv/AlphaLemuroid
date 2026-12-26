package com.swordfish.lemuroid.lib.cheats.cht

import com.swordfish.lemuroid.lib.cheats.CheatCodeLine
import com.swordfish.lemuroid.lib.cheats.CheatType
import java.util.Locale

object GatewayCheatParser {
    private val HEADER_REGEX = Regex("""^\[([^\]]+)]$""")
    private val HEX_PAIR_REGEX = Regex("""^([0-9A-Fa-f]{8})\s+([0-9A-Fa-f]{8})$""")
    private val HEX_16_REGEX = Regex("""^[0-9A-Fa-f]{16}$""")

    fun looksLikeGatewayTxt(content: String): Boolean {
        val clean = if (content.startsWith("\uFEFF")) content.substring(1) else content
        var sawBracketHeader = false
        var sawHexPair = false
        for (rawLine in clean.lines()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue
            if (HEADER_REGEX.matches(trimmed)) {
                val lower = trimmed.substring(1, trimmed.length - 1).trim().lowercase(Locale.ROOT)
                if (lower in setOf("gecko", "actionreplay", "onframe", "core", "video")) {
                    return false
                }
                sawBracketHeader = true
            } else if (sawBracketHeader && parseHexLine(trimmed) != null) {
                sawHexPair = true
                break
            }
        }
        return sawBracketHeader && sawHexPair
    }

    fun parse(content: String): ChtFile {
        val cleanContent = if (content.startsWith("\uFEFF")) content.substring(1) else content
        val entries = mutableListOf<ChtEntry>()

        var currentTitle: String? = null
        var currentEnabled = false
        val currentCodeLines = mutableListOf<String>()
        val currentNotes = mutableListOf<String>()
        var inBraceNote = false

        fun flush() {
            val title = currentTitle?.trim()
            if (!title.isNullOrEmpty() && currentCodeLines.isNotEmpty()) {
                val extras =
                    buildMap {
                        put(EXTRA_CHEAT_TYPE_HINT, CheatType.N3DS_GATEWAY.id)
                        if (currentNotes.isNotEmpty()) {
                            put("note", currentNotes.joinToString("\n"))
                        }
                    }
                entries.add(
                    ChtEntry(
                        index = entries.size,
                        description = title,
                        code = currentCodeLines.joinToString("\n"),
                        enabled = currentEnabled,
                        extraFields = extras,
                    ),
                )
            }
            currentTitle = null
            currentEnabled = false
            currentCodeLines.clear()
            currentNotes.clear()
            inBraceNote = false
        }

        for (rawLine in cleanContent.lines()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue

            if (inBraceNote) {
                val closingIdx = trimmed.indexOf('}')
                if (closingIdx >= 0) {
                    val piece = trimmed.substring(0, closingIdx).trim()
                    if (piece.isNotEmpty()) currentNotes.add(piece)
                    inBraceNote = false
                } else {
                    currentNotes.add(trimmed)
                }
                continue
            }

            if (trimmed.startsWith("[") && trimmed.length > 1) {
                flush()
                val title = trimmed.substring(1, trimmed.length - 1).trim()
                if (title.isNotEmpty()) {
                    currentTitle = title
                }
                continue
            }

            if (currentTitle == null) continue

            when {
                trimmed.equals("*citra_enabled", ignoreCase = true) -> {
                    currentEnabled = true
                }
                trimmed.startsWith("*") -> {
                    val note = trimmed.substring(1).trim()
                    if (note.isNotEmpty()) currentNotes.add(note)
                }
                trimmed.startsWith("{") -> {
                    val closingIdx = trimmed.indexOf('}', startIndex = 1)
                    if (closingIdx >= 0) {
                        val note = trimmed.substring(1, closingIdx).trim()
                        if (note.isNotEmpty()) currentNotes.add(note)
                    } else {
                        val note = trimmed.substring(1).trim()
                        if (note.isNotEmpty()) currentNotes.add(note)
                        inBraceNote = true
                    }
                }
                trimmed.startsWith("#") || trimmed.startsWith("//") -> Unit
                else -> {
                    val codeLine = parseHexLine(trimmed) ?: trimmed.takeIf { CheatCodeLine.looksLikeCode(it) }
                    if (codeLine != null) {
                        currentCodeLines.add(codeLine)
                    }
                }
            }
        }
        flush()

        return ChtFile(
            cheatCountHeader = entries.size.takeIf { it > 0 },
            entries = entries,
        )
    }

    private fun parseHexLine(rawLine: String): String? {
        val stripped = rawLine.substringBefore("//").substringBefore("#").trim()
        HEX_PAIR_REGEX.matchEntire(stripped)?.let { match ->
            return "${match.groupValues[1].uppercase(Locale.ROOT)} ${match.groupValues[2].uppercase(Locale.ROOT)}"
        }
        val compact = stripped.replace(" ", "").replace("-", "")
        if (HEX_16_REGEX.matches(compact)) {
            val upper = compact.uppercase(Locale.ROOT)
            return "${upper.substring(0, 8)} ${upper.substring(8)}"
        }
        return null
    }
}
