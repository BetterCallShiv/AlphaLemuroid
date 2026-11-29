package com.swordfish.lemuroid.common.kotlin

fun String.startsWithAny(strings: Collection<String>) = strings.any { this.startsWith(it) }

private val HTML_ENTITY_REGEX = Regex("&(#[xX][0-9A-Fa-f]+|#[0-9]+|[A-Za-z][A-Za-z0-9]*);")
private val PAIRED_LOW_DOUBLE_QUOTE_REGEX = Regex("„([^“\\r\\n]+?)“")
private val PAIRED_LOW_SINGLE_QUOTE_REGEX = Regex("‚([^‘\\r\\n]+?)‘")
private val LINE_BOUNDARY_WHITESPACE_REGEX = Regex("[ \\t]*\\n[ \\t]*")
private val HORIZONTAL_WHITESPACE_REGEX = Regex("[ \\t]{2,}")
private val EXCESS_NEWLINES_REGEX = Regex("\\n{3,}")

private val NAMED_HTML_ENTITIES =
    mapOf(
        "amp" to "&",
        "lt" to "<",
        "gt" to ">",
        "quot" to "\"",
        "apos" to "'",
        "nbsp" to " ",
        "ensp" to " ",
        "emsp" to " ",
        "thinsp" to " ",
        "lsquo" to "‘",
        "rsquo" to "’",
        "ldquo" to "“",
        "rdquo" to "”",
        "bdquo" to "„",
        "sbquo" to "‚",
        "laquo" to "«",
        "raquo" to "»",
        "lsaquo" to "‹",
        "rsaquo" to "›",
        "eacute" to "é",
        "Eacute" to "É",
        "egrave" to "è",
        "Egrave" to "È",
        "ecirc" to "ê",
        "Ecirc" to "Ê",
        "euml" to "ë",
        "Euml" to "Ë",
        "agrave" to "à",
        "Agrave" to "À",
        "aacute" to "á",
        "Aacute" to "Á",
        "acirc" to "â",
        "Acirc" to "Â",
        "icirc" to "î",
        "Icirc" to "Î",
        "iuml" to "ï",
        "Iuml" to "Ï",
        "ocirc" to "ô",
        "Ocirc" to "Ô",
        "ugrave" to "ù",
        "Ugrave" to "Ù",
        "ucirc" to "û",
        "Ucirc" to "Û",
        "uuml" to "ü",
        "Uuml" to "Ü",
        "ouml" to "ö",
        "Ouml" to "Ö",
        "auml" to "ä",
        "Auml" to "Ä",
        "ntilde" to "ñ",
        "Ntilde" to "Ñ",
        "ccedil" to "ç",
        "Ccedil" to "Ç",
        "deg" to "°",
        "copy" to "©",
        "reg" to "®",
        "trade" to "™",
        "sect" to "§",
        "para" to "¶",
        "plusmn" to "±",
        "ordf" to "ª",
        "ordm" to "º",
        "cent" to "¢",
        "pound" to "£",
        "yen" to "¥",
        "euro" to "€",
        "mdash" to "—",
        "ndash" to "–",
        "hellip" to "…",
        "bull" to "•",
        "middot" to "·",
        "times" to "×",
        "frac14" to "¼",
        "frac12" to "½",
        "frac34" to "¾",
        "sup2" to "²",
        "sup3" to "³",
    )

fun String.decodeHtmlEntities(): String {
    if ('&' !in this) return this
    var current = this
    repeat(2) {
        val decoded =
            HTML_ENTITY_REGEX.replace(current) { match ->
                val token = match.groupValues[1]
                when {
                    token.startsWith("#x", ignoreCase = true) ->
                        token.substring(2).toIntOrNull(16)?.takeIf { Character.isValidCodePoint(it) }
                            ?.let { String(Character.toChars(it)) } ?: match.value
                    token.startsWith("#") ->
                        token.substring(1).toIntOrNull()?.takeIf { Character.isValidCodePoint(it) }
                            ?.let { String(Character.toChars(it)) } ?: match.value
                    else -> NAMED_HTML_ENTITIES[token] ?: NAMED_HTML_ENTITIES[token.lowercase()] ?: match.value
                }
            }
        if (decoded == current || '&' !in decoded) return decoded
        current = decoded
    }
    return current
}

fun String.cleanDescriptionText(): String {
    if (isBlank()) return ""
    var cleaned = decodeHtmlEntities()
    cleaned = PAIRED_LOW_DOUBLE_QUOTE_REGEX.replace(cleaned, "“$1”")
    cleaned = PAIRED_LOW_SINGLE_QUOTE_REGEX.replace(cleaned, "‘$1’")
    cleaned = cleaned.replace('„', '“').replace('‚', '‘')
    cleaned = cleaned.replace("\r\n", "\n").replace('\r', '\n')
    cleaned = LINE_BOUNDARY_WHITESPACE_REGEX.replace(cleaned, "\n")
    cleaned = HORIZONTAL_WHITESPACE_REGEX.replace(cleaned, " ")
    cleaned = EXCESS_NEWLINES_REGEX.replace(cleaned, "\n\n")
    return cleaned.trim()
}
