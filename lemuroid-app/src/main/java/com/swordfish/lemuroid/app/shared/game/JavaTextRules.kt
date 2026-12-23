package com.swordfish.lemuroid.app.shared.game

class JavaTextRules(
    constraints: Int,
    maxLength: Int,
    multiline: Boolean,
    currentText: String,
) {
    private val maxLength = maxLength.coerceAtLeast(0)
    val kind = constraints and KIND_MASK
    val isPassword = constraints and PASSWORD_FLAG != 0
    val isSingleLine = !multiline || (maxLength <= SINGLE_LINE_MAX_LENGTH && '\n' !in currentText)

    fun accept(
        oldText: String,
        newText: String,
        cursor: Int,
    ): Pair<String, Int>? {
        val text = clean(newText)
        if (text.length > maxLength && oldText.length >= maxLength) return null
        val accepted = text.take(maxLength)
        return accepted to clean(newText.take(cursor)).length.coerceAtMost(accepted.length)
    }

    private fun clean(text: String): String {
        val result = StringBuilder(text.length)
        text.forEach { char ->
            val typed = if (kind == KIND_DECIMAL && char == ',') '.' else char
            if (isAllowed(typed, result)) result.append(typed)
        }
        return result.toString()
    }

    private fun isAllowed(
        char: Char,
        before: CharSequence,
    ): Boolean =
        when (kind) {
            KIND_EMAIL, KIND_URL -> char in '!'..'~'
            KIND_NUMERIC -> char in '0'..'9'
            KIND_PHONE_NUMBER -> char in '0'..'9' || char in PHONE_NUMBER_EXTRAS
            KIND_DECIMAL ->
                char in '0'..'9' || (char == '-' && before.isEmpty()) || (char == '.' && '.' !in before)
            else -> !char.isSurrogate() && (char >= ' ' || (char == '\n' && !isSingleLine))
        }

    companion object {
        const val KIND_EMAIL = 1
        const val KIND_NUMERIC = 2
        const val KIND_PHONE_NUMBER = 3
        const val KIND_URL = 4
        const val KIND_DECIMAL = 5
        private const val KIND_MASK = 0xFFFF
        private const val PASSWORD_FLAG = 0x10000
        private const val SINGLE_LINE_MAX_LENGTH = 64
        private const val PHONE_NUMBER_EXTRAS = "+*#pw "
    }
}
