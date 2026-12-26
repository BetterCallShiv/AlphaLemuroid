package com.swordfish.lemuroid.lib.cheats.cht

import com.swordfish.lemuroid.lib.cheats.CheatCodeLine
import com.swordfish.lemuroid.lib.cheats.CheatFormatter
import com.swordfish.lemuroid.lib.cheats.CheatType
import java.util.Locale

internal const val EXTRA_CHEAT_TYPE_HINT = "lemuroid_cheat_type"

object DolphinIniParser {
    private val SECTION_HEADER_REGEX = Regex("""^\[([^\]]+)]$""")
    private val HEX_16_REGEX = Regex("""^[0-9A-Fa-f]{16}$""")
    private val ENCRYPTED_AR_REGEX = Regex("""^[0-9A-Za-z]{4}-[0-9A-Za-z]{4}-[0-9A-Za-z]{5}$""")
    private val AUTHOR_SUFFIX_REGEX = Regex("""^(.*?)\s*\[([^\]\[]+)]\s*$""")

    private enum class Section {
        OTHER,
        GECKO,
        GECKO_ENABLED,
        ACTION_REPLAY,
        ACTION_REPLAY_ENABLED,
        ON_FRAME,
        ON_FRAME_ENABLED,
    }

    private data class ParsedItem(
        val rawTitle: String,
        val displayTitle: String,
        val author: String?,
        val notes: List<String>,
        val codeLines: List<String>,
        val type: CheatType,
    )

    fun looksLikeDolphinIni(content: String): Boolean {
        val clean = if (content.startsWith("\uFEFF")) content.substring(1) else content
        var hasDolphinSection = false
        for (rawLine in clean.lines()) {
            val trimmed = rawLine.trim()
            val match = SECTION_HEADER_REGEX.matchEntire(trimmed) ?: continue
            when (match.groupValues[1].trim().lowercase(Locale.ROOT)) {
                "gecko", "actionreplay", "onframe" -> {
                    hasDolphinSection = true
                    break
                }
            }
        }
        return hasDolphinSection
    }

    fun parse(content: String): ChtFile {
        val cleanContent = if (content.startsWith("\uFEFF")) content.substring(1) else content
        val enabledGecko = mutableSetOf<String>()
        val enabledAr = mutableSetOf<String>()
        val enabledPatch = mutableSetOf<String>()
        val items = mutableListOf<ParsedItem>()

        var currentSection = Section.OTHER
        var currentRawTitle: String? = null
        val currentCodeLines = mutableListOf<String>()
        val currentNotes = mutableListOf<String>()

        fun flushCurrent() {
            val rawTitle = currentRawTitle
            val targetType =
                when (currentSection) {
                    Section.GECKO -> CheatType.DOLPHIN_GECKO
                    Section.ACTION_REPLAY -> CheatType.DOLPHIN_ACTION_REPLAY
                    Section.ON_FRAME -> CheatType.DOLPHIN_PATCH
                    else -> null
                }
            if (rawTitle != null && targetType != null && currentCodeLines.isNotEmpty()) {
                val (cleanTitle, author) = splitTitleAndAuthor(rawTitle)
                items.add(
                    ParsedItem(
                        rawTitle = rawTitle,
                        displayTitle = cleanTitle,
                        author = author,
                        notes = currentNotes.toList(),
                        codeLines = currentCodeLines.toList(),
                        type = targetType,
                    ),
                )
            }
            currentRawTitle = null
            currentCodeLines.clear()
            currentNotes.clear()
        }

        for (rawLine in cleanContent.lines()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith(";")) {
                continue
            }

            val sectionMatch = SECTION_HEADER_REGEX.matchEntire(trimmed)
            if (sectionMatch != null) {
                flushCurrent()
                currentSection =
                    when (sectionMatch.groupValues[1].trim().lowercase(Locale.ROOT)) {
                        "gecko" -> Section.GECKO
                        "gecko_enabled" -> Section.GECKO_ENABLED
                        "actionreplay" -> Section.ACTION_REPLAY
                        "actionreplay_enabled" -> Section.ACTION_REPLAY_ENABLED
                        "onframe" -> Section.ON_FRAME
                        "onframe_enabled" -> Section.ON_FRAME_ENABLED
                        else -> Section.OTHER
                    }
                continue
            }

            when (currentSection) {
                Section.GECKO_ENABLED -> {
                    if (trimmed.startsWith("$")) {
                        enabledGecko.add(trimmed.substring(1).trim())
                    }
                }
                Section.ACTION_REPLAY_ENABLED -> {
                    if (trimmed.startsWith("$")) {
                        enabledAr.add(trimmed.substring(1).trim())
                    }
                }
                Section.ON_FRAME_ENABLED -> {
                    if (trimmed.startsWith("$")) {
                        enabledPatch.add(trimmed.substring(1).trim())
                    }
                }
                Section.GECKO, Section.ACTION_REPLAY, Section.ON_FRAME -> {
                    when {
                        trimmed.startsWith("$") -> {
                            flushCurrent()
                            val title = trimmed.substring(1).trim()
                            if (title.isNotEmpty()) {
                                currentRawTitle = title
                            }
                        }
                        trimmed.startsWith("*") -> {
                            if (currentRawTitle != null) {
                                val note = trimmed.substring(1).trim()
                                if (note.isNotEmpty()) currentNotes.add(note)
                            }
                        }
                        currentRawTitle != null -> {
                            val codeLine = trimmed.substringBefore('#').trim()
                            currentCodeLines.add(parseCodeLineForSection(currentSection, codeLine) ?: codeLine)
                        }
                    }
                }
                Section.OTHER -> Unit
            }
        }
        flushCurrent()

        val entries =
            items.mapIndexed { idx, item ->
                val isEnabled =
                    when (item.type) {
                        CheatType.DOLPHIN_GECKO -> item.rawTitle in enabledGecko || item.displayTitle in enabledGecko
                        CheatType.DOLPHIN_ACTION_REPLAY -> item.rawTitle in enabledAr || item.displayTitle in enabledAr
                        CheatType.DOLPHIN_PATCH -> item.rawTitle in enabledPatch || item.displayTitle in enabledPatch
                        else -> false
                    }
                val extras =
                    buildMap {
                        put(EXTRA_CHEAT_TYPE_HINT, item.type.id)
                        item.author?.takeIf { it.isNotBlank() }?.let { put("author", it) }
                        if (item.notes.isNotEmpty()) {
                            put("note", item.notes.joinToString("\n"))
                        }
                    }
                ChtEntry(
                    index = idx,
                    description = item.displayTitle,
                    code = item.codeLines.joinToString("\n"),
                    enabled = isEnabled,
                    extraFields = extras,
                )
            }

        return ChtFile(
            cheatCountHeader = entries.size.takeIf { it > 0 },
            entries = entries,
        )
    }

    private fun parseCodeLineForSection(
        section: Section,
        line: String,
    ): String? {
        return when (section) {
            Section.GECKO -> parseHexPair(line)
            Section.ACTION_REPLAY -> {
                parseHexPair(line)
                    ?: line.uppercase(Locale.ROOT).takeIf { ENCRYPTED_AR_REGEX.matches(it) }
            }
            Section.ON_FRAME -> CheatFormatter.formatDolphinPatchLine(line)
            else -> null
        }
    }

    private fun parseHexPair(line: String): String? {
        CheatCodeLine.readHexPair(line)?.let { return it }
        val compact = line.replace(" ", "").replace("-", "")
        if (HEX_16_REGEX.matches(compact)) {
            val upper = compact.uppercase(Locale.ROOT)
            return "${upper.substring(0, 8)} ${upper.substring(8)}"
        }
        return null
    }

    internal fun splitTitleAndAuthor(rawTitle: String): Pair<String, String?> {
        val match = AUTHOR_SUFFIX_REGEX.matchEntire(rawTitle.trim())
        if (match != null) {
            val base = match.groupValues[1].trim()
            val author = match.groupValues[2].trim()
            if (base.isNotEmpty() && author.isNotEmpty()) {
                return base to author
            }
        }
        return rawTitle.trim() to null
    }
}

object WiiRdTxtParser {
    private val GAME_ID_HEADER_REGEX = Regex("""^[A-Z0-9]{4,6}$""")
    private val HEX_PAIR_REGEX = Regex("""^[0-9A-Fa-f]{8}\s+[0-9A-Fa-f]{8}$""")
    private val SECTION_TAG_REGEX =
        Regex("""^(?:Version|Ver\.?|Rev\.?|v\d|NTSC|PAL|Disc|USA|EUR|JPN)\b.*""", RegexOption.IGNORE_CASE)

    private enum class State {
        EXPECTING_NAME,
        READING_CODES,
        READING_NOTES,
    }

    fun looksLikeWiiRdTxt(content: String): Boolean {
        val clean = if (content.startsWith("\uFEFF")) content.substring(1) else content
        val nonEmpty = clean.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (nonEmpty.size < 3) return false
        val hasGameIdHeader = GAME_ID_HEADER_REGEX.matches(nonEmpty[0])
        val hasBracketHeaders = nonEmpty.any { it.startsWith("[") && it.endsWith("]") }
        val hexPairs = nonEmpty.count { HEX_PAIR_REGEX.matches(it) }
        return hasGameIdHeader && !hasBracketHeaders && hexPairs > 0
    }

    fun parse(content: String): ChtFile {
        val cleanContent = if (content.startsWith("\uFEFF")) content.substring(1) else content
        val lines = cleanContent.lines()

        var startIndex = 0
        while (startIndex < lines.size && lines[startIndex].isBlank()) {
            startIndex++
        }
        if (startIndex < lines.size && GAME_ID_HEADER_REGEX.matches(lines[startIndex].trim())) {
            startIndex++
            if (startIndex < lines.size) {
                val maybeTitle = lines[startIndex].trim()
                if (maybeTitle.isNotEmpty() && !HEX_PAIR_REGEX.matches(maybeTitle)) {
                    startIndex++
                }
            }
        }

        val entries = mutableListOf<ChtEntry>()
        var state = State.EXPECTING_NAME
        var currentTitle: String? = null
        var currentSectionTag: String? = null
        val currentCodeLines = mutableListOf<String>()
        val currentNotes = mutableListOf<String>()

        fun flush() {
            val rawTitle = currentTitle?.trim()
            if (!rawTitle.isNullOrEmpty() && currentCodeLines.isNotEmpty()) {
                val (baseTitle, author) = DolphinIniParser.splitTitleAndAuthor(rawTitle)
                val finalTitle =
                    if (currentSectionTag != null && !baseTitle.contains(currentSectionTag!!, ignoreCase = true)) {
                        "$baseTitle ($currentSectionTag)"
                    } else {
                        baseTitle
                    }
                val extras =
                    buildMap {
                        put(EXTRA_CHEAT_TYPE_HINT, CheatType.DOLPHIN_GECKO.id)
                        author?.takeIf { it.isNotBlank() }?.let { put("author", it) }
                        if (currentNotes.isNotEmpty()) {
                            put("note", currentNotes.joinToString("\n"))
                        }
                    }
                entries.add(
                    ChtEntry(
                        index = entries.size,
                        description = finalTitle,
                        code = currentCodeLines.joinToString("\n"),
                        enabled = false,
                        extraFields = extras,
                    ),
                )
            } else if (!rawTitle.isNullOrEmpty() && currentCodeLines.isEmpty() && rawTitle.length <= 40 && SECTION_TAG_REGEX.matches(rawTitle)) {
                currentSectionTag = rawTitle
            }
            currentTitle = null
            currentCodeLines.clear()
            currentNotes.clear()
            state = State.EXPECTING_NAME
        }

        for (i in startIndex until lines.size) {
            val trimmed = lines[i].trim()
            val codeLine = CheatCodeLine.readHexPair(trimmed) ?: trimmed.takeIf { CheatCodeLine.looksLikeCode(it) }
            if (trimmed.isEmpty()) {
                if (state != State.EXPECTING_NAME) {
                    flush()
                }
                continue
            }

            when (state) {
                State.EXPECTING_NAME -> {
                    if (codeLine != null) {
                        currentTitle = "Gecko Cheat ${entries.size + 1}"
                        currentCodeLines.add(codeLine)
                        state = State.READING_CODES
                    } else {
                        currentTitle = trimmed
                        state = State.READING_CODES
                    }
                }
                State.READING_CODES -> {
                    if (codeLine != null) {
                        currentCodeLines.add(codeLine)
                    } else if (currentCodeLines.isNotEmpty() && trimmed.startsWith("*")) {
                        currentNotes.add(trimmed)
                    } else if (currentCodeLines.isNotEmpty()) {
                        currentNotes.add(trimmed)
                        state = State.READING_NOTES
                    } else {
                        val prev = currentTitle?.trim()
                        if (prev != null && prev.length <= 40 && SECTION_TAG_REGEX.matches(prev)) {
                            currentSectionTag = prev
                        }
                        currentTitle = trimmed
                    }
                }
                State.READING_NOTES -> {
                    currentNotes.add(trimmed)
                }
            }
        }
        if (state != State.EXPECTING_NAME) {
            flush()
        }

        return ChtFile(
            cheatCountHeader = entries.size.takeIf { it > 0 },
            entries = entries,
        )
    }
}
