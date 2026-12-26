package com.swordfish.lemuroid.lib.cheats

import java.util.Locale

internal object CheatCodeLine {
    private const val WORD_LENGTH = 8
    private const val HEX_DIGITS = "0123456789ABCDEFabcdef"
    private const val PLACEHOLDERS = "XYZNxyzn?#*_"
    private const val MIN_DIGITS_IN_MISTYPED_WORD = 4
    private val MISTYPED_LINE_LENGTHS = 14..18
    private val WHITESPACE_REGEX = Regex("\\s+")

    fun readHexPair(line: String): String? {
        val words = line.trim().split(WHITESPACE_REGEX)
        if (words.size < 2 || !isHexWord(words[0]) || !isHexWord(words[1])) return null
        return "${words[0]} ${words[1]}".uppercase(Locale.ROOT)
    }

    fun looksLikeCode(line: String): Boolean {
        val words = line.trim().split(WHITESPACE_REGEX)
        val pair = words.take(2)
        val isPair = pair.size == 2 && pair.all { it.length == WORD_LENGTH }
        val isMistypedLine = words.size <= 2 && words.sumOf { it.length } in MISTYPED_LINE_LENGTHS
        if (!isPair && !isMistypedLine) return false
        return pair.all { isCodeWord(it) } &&
            pair.any { word -> word.any { it.isDigit() } || word.none { it in HEX_DIGITS } }
    }

    fun placeholderIn(line: String): Char? = line.takeIf { looksLikeCode(it) }?.firstOrNull { it in PLACEHOLDERS }

    private fun isHexWord(word: String): Boolean = word.length == WORD_LENGTH && word.all { it in HEX_DIGITS }

    private fun isCodeWord(word: String): Boolean {
        val others = word.filter { it !in HEX_DIGITS }
        val onlyPlaceholders =
            others.all { char -> char in PLACEHOLDERS || (char.isLetter() && others.count { it == char } > 1) }
        val isMistyped = others.all { it.isLetter() } && word.count { it.isDigit() } >= MIN_DIGITS_IN_MISTYPED_WORD
        return onlyPlaceholders || isMistyped
    }
}
