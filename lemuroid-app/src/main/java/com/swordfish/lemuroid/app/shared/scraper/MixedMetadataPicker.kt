package com.swordfish.lemuroid.app.shared.scraper

import java.util.Locale

object MixedMetadataPicker {
    private const val MIN_IGDB_RATING_VOTES = 5
    private const val MAX_SCORED_LENGTH = 600
    private const val LENGTH_SCORE_DIVISOR = 30
    private const val MIN_GOOD_LENGTH = 80
    private const val SHORT_PENALTY = 20
    private const val LINK_PENALTY = 15
    private const val MARKUP_PENALTY = 10
    private const val LEGAL_PENALTY_PER_KIND = 10
    private const val MAX_LEGAL_PENALTY = 20
    private const val MIN_FEATURE_LIST_LINES = 3
    private const val MIN_INLINE_BULLETS = 3
    private const val FEATURE_LIST_PENALTY = 10
    private const val MIN_SHOUTING_LETTERS = 40
    private const val MAX_CAPITAL_PERCENT = 30
    private const val SHOUTING_PENALTY = 10
    private const val MIN_REPEAT_SENTENCE_LENGTH = 20
    private const val REPETITION_PENALTY = 10
    private const val MIN_MARKETING_WORDS = 2
    private const val MARKETING_PENALTY = 10
    private const val MOSTLY_ASCII_RATIO = 0.80
    private const val NON_ASCII_RATIO = 0.50
    private const val NON_ASCII_PENALTY = 10

    private val DATE_PART_REGEX = Regex("\\d+")
    private val LINK_REGEX = Regex("https?://|www\\.", RegexOption.IGNORE_CASE)
    private val MARKUP_REGEX =
        Regex(
            "</?(?:br|p|div|span|b|i|u|strong|em|ul|ol|li|a|h[1-6])\\b[^>]*>|&(?:amp|quot|lt|gt|nbsp|apos|#\\d+|#x[0-9a-fA-F]+);",
            RegexOption.IGNORE_CASE,
        )
    private val COPYRIGHT_TEXT_REGEX =
        Regex("\\(c\\)\\s*\\d{4}|\\bcopyright\\b\\s*(?:©|\\(c\\)|\\d{4}|by\\b)", RegexOption.IGNORE_CASE)
    private val FEATURE_LIST_LINE_REGEX = Regex("^\\s*[-•*·]")
    private val INLINE_BULLET_REGEX = Regex("•")
    private val FEATURE_HEADER_REGEX =
        Regex("\\bfeatures\\s*:[ \\t]*(?:\\r?\\n|[-•*])", RegexOption.IGNORE_CASE)
    private val SENTENCE_SPLIT_REGEX = Regex("[.!?]+")
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val PARENTHESES_REGEX = Regex("\\(([^)]*)\\)")
    private val ABBREVIATION_REGEX = Regex("[A-Z]{2,}")
    private val NON_ALPHANUMERIC_REGEX = Regex("[^\\p{L}\\p{N}]")
    private val MARKETING_WORD_REGEXES =
        listOf(
            Regex("\\bbuy\\s+now\\b", RegexOption.IGNORE_CASE),
            Regex("\\bdownload\\s+now\\b", RegexOption.IGNORE_CASE),
            Regex("\\bavailable\\s+now\\b", RegexOption.IGNORE_CASE),
            Regex("\\bpre-order\\b", RegexOption.IGNORE_CASE),
            Regex("\\bdlc\\b", RegexOption.IGNORE_CASE),
            Regex("\\bseason\\s+pass\\b", RegexOption.IGNORE_CASE),
            Regex("\\bin-app\\b", RegexOption.IGNORE_CASE),
        )

    fun synopsis(
        screenScraper: String?,
        igdb: String?,
    ): String? {
        val ss = screenScraper?.trim()?.takeIf { it.isNotEmpty() }
        val ig = igdb?.trim()?.takeIf { it.isNotEmpty() }
        if (ss == null) return ig
        if (ig == null) return ss

        var ssScore = scoreSynopsis(ss)
        var igScore = scoreSynopsis(ig)

        val ssAsciiRatio = asciiLetterRatio(ss)
        val igAsciiRatio = asciiLetterRatio(ig)
        if (ssAsciiRatio > MOSTLY_ASCII_RATIO && igAsciiRatio < NON_ASCII_RATIO) {
            igScore -= NON_ASCII_PENALTY
        } else if (igAsciiRatio > MOSTLY_ASCII_RATIO && ssAsciiRatio < NON_ASCII_RATIO) {
            ssScore -= NON_ASCII_PENALTY
        }

        return if (ssScore >= igScore) ss else ig
    }

    private fun scoreSynopsis(text: String): Int {
        var score = minOf(text.length, MAX_SCORED_LENGTH) / LENGTH_SCORE_DIVISOR

        if (text.length < MIN_GOOD_LENGTH) {
            score -= SHORT_PENALTY
        }

        if (LINK_REGEX.containsMatchIn(text)) {
            score -= LINK_PENALTY
        }

        if (MARKUP_REGEX.containsMatchIn(text)) {
            score -= MARKUP_PENALTY
        }

        score -= legalTextPenalty(text)

        if (isFeatureList(text)) {
            score -= FEATURE_LIST_PENALTY
        }

        if (isShouting(text)) {
            score -= SHOUTING_PENALTY
        }

        if (hasRepeatedSentence(text)) {
            score -= REPETITION_PENALTY
        }

        if (MARKETING_WORD_REGEXES.count { it.containsMatchIn(text) } >= MIN_MARKETING_WORDS) {
            score -= MARKETING_PENALTY
        }

        return score
    }

    private fun legalTextPenalty(text: String): Int {
        var kinds = 0
        if (text.contains('©') || COPYRIGHT_TEXT_REGEX.containsMatchIn(text)) kinds++
        if (text.contains("all rights reserved", ignoreCase = true)) kinds++
        if (text.contains("trademark", ignoreCase = true)) kinds++
        if (text.contains('™')) kinds++
        if (text.contains('®')) kinds++
        return minOf(kinds * LEGAL_PENALTY_PER_KIND, MAX_LEGAL_PENALTY)
    }

    private fun isFeatureList(text: String): Boolean {
        if (text.lineSequence().count { FEATURE_LIST_LINE_REGEX.containsMatchIn(it) } >= MIN_FEATURE_LIST_LINES) {
            return true
        }
        if (INLINE_BULLET_REGEX.findAll(text).take(MIN_INLINE_BULLETS).count() >= MIN_INLINE_BULLETS) {
            return true
        }
        return FEATURE_HEADER_REGEX.containsMatchIn(text)
    }

    private fun isShouting(text: String): Boolean {
        var letters = 0
        var capitals = 0
        for (ch in text) {
            if (ch.isLetter()) {
                letters++
                if (ch.isUpperCase()) {
                    capitals++
                }
            }
        }
        return letters >= MIN_SHOUTING_LETTERS && capitals * 100 > letters * MAX_CAPITAL_PERCENT
    }

    private fun hasRepeatedSentence(text: String): Boolean {
        val seen = HashSet<String>()
        for (part in text.split(SENTENCE_SPLIT_REGEX)) {
            val normalized = part.trim().replace(WHITESPACE_REGEX, " ").lowercase(Locale.ROOT)
            if (normalized.length >= MIN_REPEAT_SENTENCE_LENGTH && !seen.add(normalized)) {
                return true
            }
        }
        return false
    }

    private fun asciiLetterRatio(text: String): Double {
        var letters = 0
        var asciiLetters = 0
        for (ch in text) {
            if (ch.isLetter()) {
                letters++
                if (ch in 'A'..'Z' || ch in 'a'..'z') {
                    asciiLetters++
                }
            }
        }
        return if (letters == 0) 0.0 else asciiLetters.toDouble() / letters
    }

    fun releaseDate(
        screenScraper: String?,
        igdb: String?,
    ): String? =
        listOfNotNull(screenScraper, igdb)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .maxByOrNull { date -> DATE_PART_REGEX.findAll(date).count() }

    fun rating(
        screenScraper: Float?,
        igdb: Float?,
        igdbVotes: Int?,
    ): Float? {
        val ss = screenScraper?.takeIf { it > 0 }
        val ig = igdb?.takeIf { it > 0 }
        if (ig != null && (ss == null || (igdbVotes ?: 0) >= MIN_IGDB_RATING_VOTES)) return ig
        return ss
    }

    fun genres(
        screenScraper: String?,
        igdb: String?,
    ): String? {
        val seen = HashSet<String>()
        val result = ArrayList<String>()
        for (genre in listOfNotNull(screenScraper, igdb).flatMap { it.split(',') }) {
            val name = genre.trim()
            val keys = genreKeys(name)
            if (keys.isEmpty() || keys.any { it in seen }) continue
            seen.addAll(keys)
            result.add(name)
        }
        return result.joinToString(", ").takeIf { it.isNotEmpty() }
    }

    private fun genreKeys(genre: String): Set<String> {
        val abbreviations =
            PARENTHESES_REGEX.findAll(genre)
                .map { it.groupValues[1].trim() }
                .filter { ABBREVIATION_REGEX.matches(it) }
        return (sequenceOf(genre.replace(PARENTHESES_REGEX, " ")) + abbreviations)
            .map { it.lowercase(Locale.ROOT).replace(NON_ALPHANUMERIC_REGEX, "") }
            .filter { it.isNotEmpty() }
            .toSet()
    }
}
