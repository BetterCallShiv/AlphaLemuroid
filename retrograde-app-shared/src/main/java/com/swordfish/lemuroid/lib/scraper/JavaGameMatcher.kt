package com.swordfish.lemuroid.lib.scraper

import java.text.Normalizer
import java.util.Locale

object JavaGameMatcher {
    private const val MIN_WORD_START_LENGTH = 3
    private const val MIN_PARTIAL_WORD_LENGTH = 4

    private val EXTENSION_REGEX = Regex("\\.(jar|jad|zip|7z)$", RegexOption.IGNORE_CASE)
    private val SCREEN_SIZE_REGEX = Regex("(?<!\\d)\\d{2,3}[xX*]\\d{2,3}(?!\\d)")
    private val VERSION_REGEX = Regex("(?<![\\p{L}\\d])[vV]?\\d+(?:\\.\\d+)+")
    private val TAG_REGEX = Regex("\\([^)]*\\)|\\[[^]]*]")
    private val SEPARATOR_REGEX = Regex("[_\\-+]+")
    private val MOBILE_SUFFIX_REGEX = Regex("\\s+mobile$", RegexOption.IGNORE_CASE)
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val WORD_START_REGEX =
        Regex(
            "(?<=\\p{Ll})(?=\\p{Lu})" +
                "|(?<=\\p{Lu})(?=\\p{Lu}\\p{Ll})" +
                "|(?<=\\p{L})(?=\\d)" +
                "|(?<=\\d)(?=\\p{L})(?![dD](?!\\p{Ll}))",
        )
    private val MARK_REGEX = Regex("\\p{M}")
    private val APOSTROPHE_REGEX = Regex("['’`]")
    private val NON_WORD_REGEX = Regex("[^a-z0-9]+")
    private val SCREEN_SIDES =
        setOf("96", "101", "120", "128", "130", "132", "160", "162", "176", "208", "220", "240", "320", "352", "360", "400", "480", "640")
    private val FILLER_WORDS = setOf("the", "and", "mobile", "java", "j2me", "midlet", "2d", "3d")
    private val ROMAN_NUMERALS =
        mapOf("ii" to "2", "iii" to "3", "iv" to "4", "vi" to "6", "vii" to "7", "viii" to "8", "ix" to "9")

    fun titleFromFileName(fileName: String): String {
        val name = fileName.substringAfterLast('/').replace(EXTENSION_REGEX, "")
        val words =
            name
                .replace(TAG_REGEX, " ")
                .replace(SCREEN_SIZE_REGEX, " ")
                .replace(VERSION_REGEX, " ")
                .replace(SEPARATOR_REGEX, " ")
                .let { splitWords(it) }
                .split(' ')
        val title = words.filterIndexed { index, word -> index == 0 || word !in SCREEN_SIDES }
        return title.joinToString(" ").trim().ifEmpty { name }
    }

    fun alternativeTitle(
        title: String,
        fileName: String,
    ): String =
        title.replace(MOBILE_SUFFIX_REGEX, "").takeIf { it != title && it.isNotBlank() }
            ?: titleFromFileName(fileName)

    private fun splitWords(title: String): String =
        title
            .replace(WORD_START_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()

    fun isSameGame(
        ownTitles: List<String>,
        foundTitles: List<String>,
    ): Boolean {
        val own = ownTitles.filter { isLatin(it) }.map { toWords(it) }.filter { it.isNotEmpty() }
        val found = foundTitles.map { toWords(it) }.filter { it.isNotEmpty() }
        if (own.isEmpty() || found.isEmpty()) return true
        return own.any { ownWords -> found.any { covers(it, ownWords) } }
    }

    private fun covers(
        found: List<String>,
        own: List<String>,
    ): Boolean {
        val foundText = found.joinToString("")
        val ownText = own.joinToString("")
        if (foundText == ownText) return true
        if (ownText.length >= MIN_PARTIAL_WORD_LENGTH && foundText.contains(ownText)) return true
        val foundWords = withoutFillers(found)
        val foundInitials = foundWords.filter { it[0].isLetter() }.joinToString("") { it.take(1) }
        return withoutFillers(own).all { word ->
            when {
                word in foundWords -> true
                word[0].isDigit() || word.length < 2 -> false
                foundInitials.contains(word) -> true
                word.length >= MIN_WORD_START_LENGTH && foundWords.any { it.startsWith(word) } -> true
                else -> word.length >= MIN_PARTIAL_WORD_LENGTH && foundText.contains(word)
            }
        }
    }

    private fun withoutFillers(words: List<String>): List<String> =
        words.filterNot { it in FILLER_WORDS }.ifEmpty { words }

    private fun isLatin(title: String): Boolean =
        withoutAccents(title).none { it.isLetter() && it !in 'a'..'z' }

    private fun withoutAccents(title: String): String =
        Normalizer.normalize(title, Normalizer.Form.NFD)
            .replace(MARK_REGEX, "")
            .lowercase(Locale.ROOT)

    private fun toWords(title: String): List<String> =
        withoutAccents(splitWords(title.replace(APOSTROPHE_REGEX, "")))
            .replace(NON_WORD_REGEX, " ")
            .trim()
            .split(' ')
            .filter { it.isNotEmpty() }
            .map { ROMAN_NUMERALS[it] ?: it }
}
