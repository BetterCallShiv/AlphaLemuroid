package com.swordfish.lemuroid.app.mobile.feature.settings.about

sealed interface ReleaseNoteBlock {
    data class Heading(val text: String, val level: Int) : ReleaseNoteBlock

    data class BulletItem(val text: String, val indentLevel: Int) : ReleaseNoteBlock

    data class NumberedItem(val number: String, val text: String, val indentLevel: Int) : ReleaseNoteBlock

    data class Quote(val text: String) : ReleaseNoteBlock

    data class Paragraph(val text: String) : ReleaseNoteBlock

    data object Divider : ReleaseNoteBlock
}

sealed interface ReleaseNoteSpan {
    data class Text(val value: String) : ReleaseNoteSpan

    data class Bold(val value: String) : ReleaseNoteSpan

    data class Italic(val value: String) : ReleaseNoteSpan

    data class Code(val value: String) : ReleaseNoteSpan

    data class Link(val label: String, val url: String) : ReleaseNoteSpan
}

object ReleaseNotesParser {
    private val HEADING_REGEX = Regex("^(#{1,6})\\s+(.+)$")
    private val BULLET_REGEX = Regex("^([ \\t]*)(?:[-*+]|\\u2022)\\s+(.+)$")
    private val NUMBERED_REGEX = Regex("^([ \\t]*)(\\d{1,3})[.)]\\s+(.+)$")
    private val QUOTE_REGEX = Regex("^>\\s?(.*)$")
    private val DIVIDER_REGEX = Regex("^(?:-{3,}|\\*{3,}|_{3,})$")
    private val REDUNDANT_HEADER_REGEX =
        Regex("^(?:what['’]?s\\s+new|changelog|release\\s+notes)$", RegexOption.IGNORE_CASE)
    private val INLINE_TOKEN_REGEX =
        Regex(
            "`([^`]+)`|\\[([^\\]]+)]\\((https?://[^)\\s]+)\\)|\\*\\*([^*]+)\\*\\*|__([^_]+)__|\\*([^*\\s][^*]*?)\\*|(?<![\\p{L}\\p{N}])_([^_\\s][^_]*?)_(?![\\p{L}\\p{N}])|(https?://[^\\s<>()]+)",
        )

    fun parse(rawChangelog: String): List<ReleaseNoteBlock> {
        val normalized = rawChangelog.replace("\r\n", "\n").replace('\r', '\n').trim()
        if (normalized.isEmpty()) return emptyList()

        val lines = normalized.lines()
        val blocks = mutableListOf<ReleaseNoteBlock>()
        var index = 0

        while (index < lines.size) {
            val rawLine = lines[index]
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) {
                index++
                continue
            }

            if (DIVIDER_REGEX.matches(trimmed)) {
                blocks += ReleaseNoteBlock.Divider
                index++
                continue
            }

            val headingMatch = HEADING_REGEX.matchEntire(trimmed)
            if (headingMatch != null) {
                val level = headingMatch.groupValues[1].length.coerceIn(1, 4)
                val title = headingMatch.groupValues[2].trim()
                if (!(blocks.isEmpty() && isRedundantTopHeading(title))) {
                    blocks += ReleaseNoteBlock.Heading(title, level)
                }
                index++
                continue
            }

            val bulletMatch = BULLET_REGEX.matchEntire(rawLine)
            if (bulletMatch != null) {
                val indent = computeIndentLevel(bulletMatch.groupValues[1])
                val textBuilder = StringBuilder(bulletMatch.groupValues[2].trim())
                index++
                while (index < lines.size && isListContinuation(lines[index])) {
                    textBuilder.append(' ').append(lines[index].trim())
                    index++
                }
                blocks += ReleaseNoteBlock.BulletItem(textBuilder.toString(), indent)
                continue
            }

            val numberedMatch = NUMBERED_REGEX.matchEntire(rawLine)
            if (numberedMatch != null) {
                val indent = computeIndentLevel(numberedMatch.groupValues[1])
                val number = numberedMatch.groupValues[2]
                val textBuilder = StringBuilder(numberedMatch.groupValues[3].trim())
                index++
                while (index < lines.size && isListContinuation(lines[index])) {
                    textBuilder.append(' ').append(lines[index].trim())
                    index++
                }
                blocks += ReleaseNoteBlock.NumberedItem(number, textBuilder.toString(), indent)
                continue
            }

            val quoteMatch = QUOTE_REGEX.matchEntire(trimmed)
            if (quoteMatch != null) {
                val quoteBuilder = StringBuilder(quoteMatch.groupValues[1].trim())
                index++
                while (index < lines.size) {
                    val nextTrimmed = lines[index].trim()
                    val nextMatch = QUOTE_REGEX.matchEntire(nextTrimmed) ?: break
                    if (quoteBuilder.isNotEmpty()) quoteBuilder.append(' ')
                    quoteBuilder.append(nextMatch.groupValues[1].trim())
                    index++
                }
                val quoteText = quoteBuilder.toString().trim()
                if (quoteText.isNotEmpty()) {
                    blocks += ReleaseNoteBlock.Quote(quoteText)
                }
                continue
            }

            if (isStandaloneHeading(lines, index)) {
                val headingText = trimmed.trimEnd(':').trim()
                if (blocks.isEmpty() && isRedundantTopHeading(headingText)) {
                    index++
                    continue
                }
                blocks += ReleaseNoteBlock.Heading(headingText, level = 2)
                index++
                continue
            }

            val paragraphBuilder = StringBuilder(trimmed)
            index++
            while (index < lines.size) {
                val nextRaw = lines[index]
                val nextTrimmed = nextRaw.trim()
                if (
                    nextTrimmed.isEmpty() ||
                    DIVIDER_REGEX.matches(nextTrimmed) ||
                    HEADING_REGEX.matches(nextTrimmed) ||
                    BULLET_REGEX.matches(nextRaw) ||
                    NUMBERED_REGEX.matches(nextRaw) ||
                    QUOTE_REGEX.matches(nextTrimmed)
                ) {
                    break
                }
                paragraphBuilder.append(' ').append(nextTrimmed)
                index++
            }
            blocks += ReleaseNoteBlock.Paragraph(paragraphBuilder.toString())
        }

        return blocks
    }

    fun parseInline(text: String): List<ReleaseNoteSpan> {
        if (text.isEmpty()) return emptyList()
        val spans = mutableListOf<ReleaseNoteSpan>()
        var cursor = 0

        for (match in INLINE_TOKEN_REGEX.findAll(text)) {
            if (match.range.first > cursor) {
                spans += ReleaseNoteSpan.Text(text.substring(cursor, match.range.first))
            }
            when {
                match.groupValues[1].isNotEmpty() -> {
                    spans += ReleaseNoteSpan.Code(match.groupValues[1])
                }
                match.groupValues[2].isNotEmpty() && match.groupValues[3].isNotEmpty() -> {
                    spans += ReleaseNoteSpan.Link(match.groupValues[2], match.groupValues[3])
                }
                match.groupValues[4].isNotEmpty() -> {
                    spans += ReleaseNoteSpan.Bold(match.groupValues[4])
                }
                match.groupValues[5].isNotEmpty() -> {
                    spans += ReleaseNoteSpan.Bold(match.groupValues[5])
                }
                match.groupValues[6].isNotEmpty() -> {
                    spans += ReleaseNoteSpan.Italic(match.groupValues[6])
                }
                match.groupValues[7].isNotEmpty() -> {
                    spans += ReleaseNoteSpan.Italic(match.groupValues[7])
                }
                match.groupValues[8].isNotEmpty() -> {
                    val rawUrl = match.groupValues[8]
                    val cleanedUrl = rawUrl.trimEnd('.', ',', ';', ')', ']')
                    spans += ReleaseNoteSpan.Link(cleanedUrl, cleanedUrl)
                    val trailing = rawUrl.substring(cleanedUrl.length)
                    if (trailing.isNotEmpty()) {
                        spans += ReleaseNoteSpan.Text(trailing)
                    }
                }
            }
            cursor = match.range.last + 1
        }

        if (cursor < text.length) {
            spans += ReleaseNoteSpan.Text(text.substring(cursor))
        }
        return spans
    }

    private fun computeIndentLevel(whitespace: String): Int {
        var spaces = 0
        for (ch in whitespace) {
            spaces += if (ch == '\t') 4 else 1
        }
        return (spaces / 2).coerceAtMost(2)
    }

    private fun isListContinuation(line: String): Boolean {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return false
        if (!line.startsWith(" ") && !line.startsWith("\t")) return false
        return !BULLET_REGEX.matches(line) &&
            !NUMBERED_REGEX.matches(line) &&
            !HEADING_REGEX.matches(trimmed) &&
            !DIVIDER_REGEX.matches(trimmed) &&
            !QUOTE_REGEX.matches(trimmed)
    }

    private fun isStandaloneHeading(
        lines: List<String>,
        index: Int,
    ): Boolean {
        val trimmed = lines[index].trim()
        if (trimmed.length > 60 || trimmed.isEmpty()) return false
        if (trimmed.endsWith('.') || trimmed.endsWith('!') || trimmed.endsWith('?') || trimmed.endsWith(',')) {
            return false
        }
        val prevIsBoundary = index == 0 || lines[index - 1].trim().isEmpty()
        val nextLine = lines.getOrNull(index + 1)
        val nextIsBoundaryOrList =
            nextLine == null ||
                nextLine.trim().isEmpty() ||
                BULLET_REGEX.matches(nextLine) ||
                NUMBERED_REGEX.matches(nextLine)
        return prevIsBoundary && nextIsBoundaryOrList
    }

    private fun isRedundantTopHeading(title: String): Boolean {
        val cleaned = title.trim().trimEnd(':').trim()
        return REDUNDANT_HEADER_REGEX.matches(cleaned)
    }
}
