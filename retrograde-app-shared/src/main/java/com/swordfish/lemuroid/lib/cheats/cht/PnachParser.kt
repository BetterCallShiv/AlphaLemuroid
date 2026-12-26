package com.swordfish.lemuroid.lib.cheats.cht

import com.swordfish.lemuroid.lib.cheats.CheatFormatter
import java.util.Locale

object PnachParser {
    private val DIRECTIVE_KEYS = setOf("patch", "dpatch", "gsaspectratio", "gsinterlacemode")
    private val COMMENTED_OUT_DIRECTIVE_REGEX =
        Regex("""^(?:patch|dpatch|gsaspectratio|gsinterlacemode)\s*=""", RegexOption.IGNORE_CASE)

    fun parse(content: String): ChtFile {
        val cleanContent = if (content.startsWith("\uFEFF")) content.substring(1) else content
        val lines = cleanContent.lines()
        val hasLabelledSections =
            lines.any { raw ->
                val trimmed = stripLineComment(raw)
                trimmed.length > 2 && trimmed.startsWith("[") && trimmed.endsWith("]")
            }

        val entries =
            if (hasLabelledSections) {
                parseV2(lines)
            } else {
                parseV1(lines)
            }

        return ChtFile(
            cheatCountHeader = entries.size.takeIf { it > 0 },
            entries = entries,
        )
    }

    private fun parseV2(lines: List<String>): List<ChtEntry> {
        val entries = mutableListOf<ChtEntry>()
        var currentTitle: String? = null
        var currentAuthor: String? = null
        var currentDescription: String? = null
        var currentComment: String? = null
        val currentCodeLines = mutableListOf<String>()
        var fileGameTitle: String? = null
        var pendingUnlabelledComment: String? = null

        fun flush() {
            if (currentCodeLines.isNotEmpty()) {
                val idx = entries.size
                val title =
                    currentTitle?.trim()?.takeIf { it.isNotEmpty() }
                        ?: pendingUnlabelledComment?.takeIf { it.isNotEmpty() }
                        ?: fileGameTitle?.takeIf { it.isNotEmpty() }
                        ?: "PS2 Patch ${idx + 1}"
                val note = currentDescription ?: currentComment
                val extras =
                    buildMap {
                        currentAuthor?.takeIf { it.isNotBlank() }?.let { put("author", it) }
                        note?.takeIf { it.isNotBlank() }?.let { put("note", it) }
                    }
                entries.add(
                    ChtEntry(
                        index = idx,
                        description = title,
                        code = currentCodeLines.joinToString("\n"),
                        enabled = false,
                        extraFields = extras,
                    ),
                )
            }
            currentTitle = null
            currentAuthor = null
            currentDescription = null
            currentComment = null
            currentCodeLines.clear()
            pendingUnlabelledComment = null
        }

        for (rawLine in lines) {
            val trimmedRaw = rawLine.trim()
            if (trimmedRaw.isEmpty()) continue
            if (trimmedRaw.startsWith("//")) {
                if (currentTitle == null && currentCodeLines.isEmpty()) {
                    val text = trimmedRaw.removePrefix("//").trim()
                    if (text.isNotEmpty() && !COMMENTED_OUT_DIRECTIVE_REGEX.containsMatchIn(text)) {
                        pendingUnlabelledComment = text
                    }
                }
                continue
            }

            val line = stripLineComment(trimmedRaw)
            if (line.isEmpty()) continue

            if (line.length > 2 && line.startsWith("[") && line.endsWith("]")) {
                flush()
                currentTitle = line.substring(1, line.length - 1).trim()
                continue
            }

            val eqIdx = line.indexOf('=')
            if (eqIdx <= 0) continue
            val key = line.substring(0, eqIdx).trim().lowercase(Locale.ROOT)
            val value = line.substring(eqIdx + 1).trim()

            when (key) {
                "gametitle" -> if (fileGameTitle == null && value.isNotEmpty()) fileGameTitle = value
                "author" -> if (value.isNotEmpty()) currentAuthor = value
                "description" -> if (value.isNotEmpty()) currentDescription = value
                "comment" -> if (value.isNotEmpty() && currentComment == null) currentComment = value
                in DIRECTIVE_KEYS -> {
                    val formatted = CheatFormatter.formatPs2PnachLine(line)
                    if (formatted.isNotEmpty()) {
                        currentCodeLines.add(formatted)
                    }
                }
            }
        }

        flush()
        return entries
    }

    private fun parseV1(lines: List<String>): List<ChtEntry> {
        val entries = mutableListOf<ChtEntry>()
        var fileGameTitle: String? = null
        var fileComment: String? = null
        var currentTitle: String? = null
        val currentCodeLines = mutableListOf<String>()
        var sawBlankSinceLastCode = false

        fun flush() {
            if (currentCodeLines.isNotEmpty()) {
                val idx = entries.size
                val title =
                    currentTitle?.takeIf { it.isNotBlank() }
                        ?: fileComment?.takeIf { it.isNotBlank() && entries.isEmpty() }
                        ?: fileGameTitle?.takeIf { it.isNotBlank() && entries.isEmpty() }
                        ?: "PS2 Cheat ${idx + 1}"
                val extras =
                    buildMap {
                        if (fileComment != null && fileComment != title) {
                            put("note", fileComment!!)
                        }
                    }
                entries.add(
                    ChtEntry(
                        index = idx,
                        description = title,
                        code = currentCodeLines.joinToString("\n"),
                        enabled = false,
                        extraFields = extras,
                    ),
                )
            }
            currentTitle = null
            currentCodeLines.clear()
        }

        for (rawLine in lines) {
            val trimmedRaw = rawLine.trim()
            if (trimmedRaw.isEmpty()) {
                if (currentCodeLines.isNotEmpty()) {
                    sawBlankSinceLastCode = true
                }
                continue
            }

            if (trimmedRaw.startsWith("//")) {
                val commentText = trimmedRaw.removePrefix("//").trim()
                if (commentText.isEmpty() || COMMENTED_OUT_DIRECTIVE_REGEX.containsMatchIn(commentText)) {
                    continue
                }
                if (currentCodeLines.isNotEmpty() && sawBlankSinceLastCode) {
                    flush()
                    sawBlankSinceLastCode = false
                }
                if (currentCodeLines.isEmpty()) {
                    currentTitle = commentText
                }
                continue
            }

            val line = stripLineComment(trimmedRaw)
            if (line.isEmpty()) continue
            val eqIdx = line.indexOf('=')
            if (eqIdx <= 0) continue

            val key = line.substring(0, eqIdx).trim().lowercase(Locale.ROOT)
            val value = line.substring(eqIdx + 1).trim()
            when (key) {
                "gametitle" -> if (fileGameTitle == null && value.isNotEmpty()) fileGameTitle = value
                "comment" -> if (value.isNotEmpty()) fileComment = value
                in DIRECTIVE_KEYS -> {
                    sawBlankSinceLastCode = false
                    val formatted = CheatFormatter.formatPs2PnachLine(line)
                    if (formatted.isNotEmpty()) {
                        currentCodeLines.add(formatted)
                    }
                }
            }
        }

        flush()
        return entries
    }

    private fun stripLineComment(line: String): String {
        val trimmed = line.trim()
        if (trimmed.startsWith("//")) return ""
        val idx = trimmed.indexOf("//")
        return if (idx >= 0) trimmed.substring(0, idx).trim() else trimmed
    }

    fun isLikelyPnach(content: String): Boolean {
        val clean = if (content.startsWith("\uFEFF")) content.substring(1) else content
        return clean.lineSequence().any { raw ->
            val line = stripLineComment(raw).lowercase(Locale.ROOT)
            line.startsWith("patch=") ||
                line.startsWith("dpatch=") ||
                line.startsWith("gsaspectratio=") ||
                line.startsWith("gsinterlacemode=")
        }
    }
}
