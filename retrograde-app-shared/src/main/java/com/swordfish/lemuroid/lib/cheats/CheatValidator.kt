package com.swordfish.lemuroid.lib.cheats

import com.swordfish.lemuroid.lib.library.SystemID

sealed class ValidationResult {
    data object Valid : ValidationResult()

    data class Invalid(val message: String) : ValidationResult()
}

object CheatValidator {
    private val NES_GG_ALPHABET =
        setOf(
            'A', 'P', 'Z', 'L', 'G', 'I', 'T', 'Y',
            'E', 'O', 'X', 'U', 'K', 'S', 'V', 'N',
        )

    private val GENESIS_GG_ALPHABET =
        setOf(
            'A', 'B', 'C', 'D', 'E', 'F', 'G', 'H',
            'J', 'K', 'L', 'M', 'N', 'P', 'R', 'S',
            'T', 'V', 'W', 'X', 'Y', 'Z', '0', '1',
            '2', '3', '4', '5', '6', '7', '8', '9',
        )

    private val HEX_CHARS = "0123456789ABCDEFabcdef"
    private val LINE_SPLIT_REGEX = Regex("[\\r\\n+]+")
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val SNES_GG_HYPHEN_REGEX = Regex("^[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}$")
    private val SNES_RAW_REGEX = Regex("^[0-9A-Fa-f]{6}=[0-9A-Fa-f]{2}(\\?[0-9A-Fa-f]{2})?$")
    private val GB_GG_6_REGEX = Regex("^[0-9A-Fa-f]{3}-[0-9A-Fa-f]{3}$")
    private val GB_GG_9_REGEX = Regex("^[0-9A-Fa-f]{3}-[0-9A-Fa-f]{3}-[0-9A-Fa-f]{3}$")

    /**
     * Detects the cheat type based on the code and system
     * Returns null if the cheat type cannot be determined
     */
    fun detectType(
        systemId: String,
        code: String,
    ): CheatType? {
        val trimmed = code.trim()
        if (trimmed.isEmpty()) return null
        val lines = trimmed.split(LINE_SPLIT_REGEX).map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null
        val firstLine = lines.first()

        return when (systemId.lowercase()) {
            SystemID.GB.dbname, SystemID.GBC.dbname -> {
                val tokens = firstLine.trim().split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
                if (tokens.size > 1 &&
                    tokens.all {
                        it.replace("-", "").length == 8 &&
                            it.replace("-", "").all {
                                    c ->
                                c in HEX_CHARS
                            }
                    }
                ) {
                    CheatType.GB_GAMESHARK
                } else if (tokens.size > 1 &&
                    tokens.all {
                        it.replace("-", "").length in listOf(6, 9) &&
                            it.replace("-", "").all {
                                    c ->
                                c in HEX_CHARS
                            }
                    }
                ) {
                    CheatType.GB_GAME_GENIE
                } else {
                    val cleaned = firstLine.replace(" ", "").replace("-", "")
                    val isGgLen = cleaned.length == 6 || cleaned.length == 9
                    if (firstLine.contains("-") || isGgLen) {
                        CheatType.GB_GAME_GENIE
                    } else if (cleaned.length == 8 && cleaned.all { it in HEX_CHARS }) {
                        CheatType.GB_GAMESHARK
                    } else {
                        null
                    }
                }
            }
            SystemID.GBA.dbname -> {
                val gbaLines = CheatFormatter.normalizeGbaLines(code)
                val targetLine = gbaLines.firstOrNull() ?: return null
                val tokens = targetLine.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                val cleaned = targetLine.replace(" ", "").replace("-", "")
                val isArTokens = tokens.size == 2 && tokens[0].length == 8 && tokens[1].length == 8
                val isCbTokens = tokens.size == 2 && tokens[0].length == 8 && tokens[1].length == 4

                if (cleaned.length == 16 || isArTokens) {
                    CheatType.GBA_ACTION_REPLAY_V3
                } else if (cleaned.length == 12 || isCbTokens) {
                    CheatType.GBA_CODEBREAKER
                } else {
                    null
                }
            }
            SystemID.SNES.dbname -> {
                val cleaned = firstLine.replace(" ", "")
                if (cleaned.contains("=")) {
                    CheatType.SNES_RAW
                } else if (firstLine.contains("-")) {
                    CheatType.SNES_GAME_GENIE
                } else if (cleaned.contains(":") || (cleaned.length == 8 && cleaned.all { it in HEX_CHARS })) {
                    CheatType.SNES_PRO_ACTION_REPLAY
                } else {
                    null
                }
            }
            SystemID.NES.dbname -> {
                val cleaned = firstLine.replace(" ", "").replace("-", "")
                val isGgLen = cleaned.length == 6 || cleaned.length == 8
                val isGgAlpha = isGgLen && cleaned.uppercase().all { it in NES_GG_ALPHABET }
                if (cleaned.contains("=") || cleaned.count { it == ':' } >= 2) {
                    CheatType.NES_RAW
                } else if (firstLine.contains(":") || cleaned.any { it.isDigit() }) {
                    CheatType.NES_PRO_ACTION_REPLAY
                } else if (isGgAlpha) {
                    CheatType.NES_GAME_GENIE
                } else {
                    null
                }
            }
            SystemID.GENESIS.dbname, SystemID.SEGACD.dbname -> {
                val allowGameGenie = systemId.equals(SystemID.GENESIS.dbname, ignoreCase = true)
                val tokens = firstLine.trim().split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
                val cleaned = firstLine.replace(" ", "").replace("-", "").replace(":", "").replace("=", "")
                val isSplitPar =
                    tokens.size == 2 &&
                        tokens[0].length == 6 && tokens[0].all { it in HEX_CHARS } &&
                        tokens[1].length in listOf(2, 4) && tokens[1].all { it in HEX_CHARS }
                val isPar =
                    firstLine.contains(":") ||
                        firstLine.contains("=") ||
                        isSplitPar ||
                        ((cleaned.length == 10 || (!allowGameGenie && cleaned.length == 8)) && cleaned.all { it in HEX_CHARS })
                if (isPar) {
                    CheatType.GENESIS_ACTION_REPLAY
                } else if (allowGameGenie &&
                    (firstLine.contains("-") || (cleaned.length == 8 && cleaned.uppercase().all { it in GENESIS_GG_ALPHABET }))
                ) {
                    CheatType.GENESIS_GAME_GENIE
                } else {
                    null
                }
            }
            SystemID.SMS.dbname, SystemID.GG.dbname -> {
                val tokens = firstLine.trim().split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
                val cleaned = firstLine.replace(" ", "").replace("-", "")
                val isMultiPar =
                    tokens.size > 1 &&
                        tokens.all {
                            it.contains(":") ||
                                it.contains("=") ||
                                (it.replace("-", "").length == 8 && it.replace("-", "").all { c -> c in HEX_CHARS })
                        }
                val isMultiGg =
                    tokens.size > 1 &&
                        tokens.all {
                            it.replace("-", "").length in listOf(6, 9) &&
                                it.replace("-", "").all { c -> c in HEX_CHARS }
                        }
                if (firstLine.contains(":") ||
                    firstLine.contains("=") ||
                    isMultiPar ||
                    (cleaned.length == 8 && cleaned.all { it in HEX_CHARS }) ||
                    (firstLine.length == 9 && firstLine[4] == '-')
                ) {
                    CheatType.SMS_ACTION_REPLAY
                } else if (isMultiGg ||
                    ((cleaned.length == 6 || cleaned.length == 9) && cleaned.all { it in HEX_CHARS }) ||
                    (firstLine.contains("-") && cleaned.length != 8)
                ) {
                    CheatType.SMS_GAME_GENIE
                } else {
                    null
                }
            }
            SystemID.PSX.dbname -> {
                if (is8Plus4Pair(CheatFormatter.normalizePsxLines(code))) {
                    CheatType.PSX_GAMESHARK
                } else {
                    null
                }
            }
            SystemID.N64.dbname -> {
                if (is8Plus4Pair(CheatFormatter.normalizeN64Lines(code))) {
                    CheatType.N64_GAMESHARK
                } else {
                    null
                }
            }
            SystemID.NDS.dbname -> {
                if (is8Plus8Pair(CheatFormatter.normalizeNdsLines(code))) {
                    CheatType.NDS_ACTION_REPLAY
                } else {
                    null
                }
            }
            SystemID.PSP.dbname -> {
                val normalized = CheatFormatter.normalizePspLines(code)
                if (isPspCwCheat(normalized)) {
                    CheatType.PSP_CWCHEAT
                } else {
                    null
                }
            }
            else -> null
        }
    }

    fun validate(
        type: CheatType,
        code: String,
    ): ValidationResult {
        val trimmed = code.trim()
        if (trimmed.isEmpty()) {
            return ValidationResult.Invalid("Cheat code cannot be empty")
        }

        val lines = CheatFormatter.splitCodeLines(type, trimmed)
        if (lines.isEmpty()) {
            return ValidationResult.Invalid("Cheat code cannot be empty")
        }

        if (!type.isMultiLineSupported && lines.size > 1) {
            return ValidationResult.Invalid("${type.displayName} does not support multiple lines")
        }

        for ((index, line) in lines.withIndex()) {
            val lineNumber = index + 1
            val result = validateSingleLine(type, line)
            if (result is ValidationResult.Invalid) {
                return if (lines.size > 1) {
                    ValidationResult.Invalid("Line $lineNumber: ${result.message}")
                } else {
                    result
                }
            }
        }

        return ValidationResult.Valid
    }

    private fun validateSingleLine(
        type: CheatType,
        line: String,
    ): ValidationResult {
        return when (type) {
            CheatType.NES_GAME_GENIE -> validateNesGameGenie(line)
            CheatType.NES_PRO_ACTION_REPLAY -> validateNesPar(line)
            CheatType.NES_RAW -> validateNesRaw(line)
            CheatType.SNES_GAME_GENIE -> validateSnesGameGenie(line)
            CheatType.SNES_PRO_ACTION_REPLAY -> validateSnesPar(line)
            CheatType.SNES_RAW -> validateSnesRaw(line)
            CheatType.GB_GAME_GENIE -> validateGbGameGenie(line)
            CheatType.GB_GAMESHARK -> validateGbGameShark(line)
            CheatType.GBA_ACTION_REPLAY_V3 -> validateGbaActionReplay(line)
            CheatType.GBA_CODEBREAKER -> validateGbaCodeBreaker(line)
            CheatType.GENESIS_GAME_GENIE -> validateGenesisGameGenie(line)
            CheatType.GENESIS_ACTION_REPLAY -> validateGenesisActionReplay(line)
            CheatType.SMS_GAME_GENIE -> validateHexGameGenie(line, "Master System / Game Gear Game Genie code must be XXX-XXX or XXX-XXX-XXX")
            CheatType.SMS_ACTION_REPLAY -> validateSmsActionReplay(line)
            CheatType.PSX_GAMESHARK -> validatePsxGameShark(line)
            CheatType.N64_GAMESHARK -> validateN64GameShark(line)
            CheatType.NDS_ACTION_REPLAY -> validateNdsActionReplay(line)
            CheatType.PSP_CWCHEAT -> validatePspCwCheat(line)
        }
    }

    private fun validateNesGameGenie(line: String): ValidationResult {
        val cleaned = line.replace("-", "").replace(" ", "").uppercase()
        if (cleaned.length != 6 && cleaned.length != 8) {
            return ValidationResult.Invalid("NES Game Genie code must be 6 or 8 letters (got ${cleaned.length})")
        }
        for (char in cleaned) {
            if (char !in NES_GG_ALPHABET) {
                return ValidationResult.Invalid(
                    "Invalid NES Game Genie character '$char'. Allowed: A, P, Z, L, G, I, T, Y, E, O, X, U, K, S, V, N",
                )
            }
        }
        return ValidationResult.Valid
    }

    private fun validateNesPar(line: String): ValidationResult {
        val cleaned = line.replace(" ", "")
        if (cleaned.contains(":")) {
            val parts = cleaned.split(":")
            if (parts.size == 2 && parts[0].length == 4 && parts[1].length == 2 &&
                parts[0].all { it in HEX_CHARS } && parts[1].all { it in HEX_CHARS }
            ) {
                return ValidationResult.Valid
            }
            return ValidationResult.Invalid("Invalid NES PAR format. Expected XXXX:YY")
        }
        if (cleaned.length == 8 && cleaned.all { it in HEX_CHARS }) {
            return ValidationResult.Valid
        }
        return ValidationResult.Invalid("NES Pro Action Replay code must be 8 hex digits (e.g. 00XXXXYY or XXXX:YY)")
    }

    private fun validateNesRaw(line: String): ValidationResult {
        val cleaned = line.replace(" ", "").replace("=", ":")
        val parts = cleaned.split(":")
        if ((parts.size == 2 || parts.size == 3) &&
            parts[0].length == 4 && parts[0].all { it in HEX_CHARS } &&
            parts[1].length == 2 && parts[1].all { it in HEX_CHARS } &&
            (parts.size == 2 || (parts[2].length == 2 && parts[2].all { it in HEX_CHARS }))
        ) {
            return ValidationResult.Valid
        }
        return ValidationResult.Invalid("NES Raw code must be AAAA=VV, AAAA:VV, or AAAA:VV:CC")
    }

    private fun validateSnesGameGenie(line: String): ValidationResult {
        val cleaned = line.replace(" ", "")
        if (SNES_GG_HYPHEN_REGEX.matches(cleaned)) {
            return ValidationResult.Valid
        }
        val noHyphen = cleaned.replace("-", "")
        if (noHyphen.length == 8 && noHyphen.all { it in HEX_CHARS }) {
            return ValidationResult.Valid
        }
        return ValidationResult.Invalid("SNES Game Genie code must be 8 hex characters in XXXX-XXXX format")
    }

    private fun validateSnesPar(line: String): ValidationResult {
        val cleaned = line.replace(" ", "")
        if (cleaned.contains(":")) {
            val parts = cleaned.split(":")
            if (parts.size == 2 && parts[0].length == 6 && parts[1].length == 2 &&
                parts[0].all { it in HEX_CHARS } && parts[1].all { it in HEX_CHARS }
            ) {
                return ValidationResult.Valid
            }
            return ValidationResult.Invalid("Invalid SNES PAR format. Expected XXXXXX:YY")
        }
        if (cleaned.length == 8 && cleaned.all { it in HEX_CHARS }) {
            return ValidationResult.Valid
        }
        return ValidationResult.Invalid("SNES Pro Action Replay code must be 8 hex digits (e.g. XXXXXXYY)")
    }

    private fun validateSnesRaw(line: String): ValidationResult {
        val cleaned = line.replace(" ", "")
        if (SNES_RAW_REGEX.matches(cleaned)) {
            return ValidationResult.Valid
        }
        return ValidationResult.Invalid("SNES Raw code must be in address=byte format (e.g. 7E0010=99)")
    }

    private fun validateGbGameGenie(line: String): ValidationResult {
        return validateHexGameGenie(line, "Game Boy Game Genie code must be XXX-XXX or XXX-XXX-XXX")
    }

    private fun validateHexGameGenie(
        line: String,
        errorMessage: String,
    ): ValidationResult {
        val cleaned = line.replace(" ", "")
        if (GB_GG_6_REGEX.matches(cleaned) || GB_GG_9_REGEX.matches(cleaned)) {
            return ValidationResult.Valid
        }
        val noHyphen = cleaned.replace("-", "")
        if ((noHyphen.length == 6 || noHyphen.length == 9) && noHyphen.all { it in HEX_CHARS }) {
            return ValidationResult.Valid
        }
        return ValidationResult.Invalid(errorMessage)
    }

    private fun validateGbGameShark(line: String): ValidationResult {
        val cleaned = line.replace(" ", "").replace("-", "")
        if (cleaned.length == 8 && cleaned.all { it in HEX_CHARS }) {
            return ValidationResult.Valid
        }
        return ValidationResult.Invalid("Game Boy GameShark code must be 8 hex characters (e.g. 01XXYYZZ)")
    }

    private fun validateGbaActionReplay(line: String): ValidationResult {
        return validate8Plus8Hex(line, "GBA Action Replay code must be 16 hex characters (XXXXXXXX YYYYYYYY)")
    }

    private fun validateNdsActionReplay(line: String): ValidationResult {
        return validate8Plus8Hex(line, "Nintendo DS Action Replay code must be 16 hex characters (XXXXXXXX YYYYYYYY)")
    }

    private fun stripPspLinePrefix(line: String): String {
        return line.trim()
            .split(WHITESPACE_REGEX)
            .filter { it.isNotEmpty() && !it.equals("_L", ignoreCase = true) }
            .joinToString(" ") { token ->
                val upper = token.uppercase()
                if (upper.startsWith("0X")) token.substring(2) else token
            }
    }

    private fun isPspCwCheat(lines: List<String>): Boolean {
        if (lines.isEmpty()) return false
        if (lines.any { it.trim().startsWith("_M", ignoreCase = true) }) return false
        val strippedFirst = stripPspLinePrefix(lines.first())
        return is8Plus8Pair(listOf(strippedFirst))
    }

    private fun validatePspCwCheat(line: String): ValidationResult {
        val tokens = line.trim().split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
        if (tokens.any { it.equals("_M", ignoreCase = true) }) {
            return ValidationResult.Invalid("PSP _M (PSPAR) codes are not supported here; use CWCheat (_L) format")
        }
        val stripped = stripPspLinePrefix(line)
        return validate8Plus8Hex(stripped, "PSP CWCheat code must be _L 0xXXXXXXXX 0xYYYYYYYY (8+8 hex digits)")
    }

    private fun validate8Plus8Hex(
        line: String,
        errorMessage: String,
    ): ValidationResult {
        val tokens = line.trim().split(WHITESPACE_REGEX)
        if (tokens.size == 2 &&
            tokens[0].length == 8 && tokens[0].all { it in HEX_CHARS } &&
            tokens[1].length == 8 && tokens[1].all { it in HEX_CHARS }
        ) {
            return ValidationResult.Valid
        }
        val cleaned = line.replace(" ", "").replace("-", "").replace(":", "")
        if (cleaned.length == 16 && cleaned.all { it in HEX_CHARS }) {
            return ValidationResult.Valid
        }
        return ValidationResult.Invalid(errorMessage)
    }

    private fun validateGbaCodeBreaker(line: String): ValidationResult {
        return validate8Plus4Hex(line, "GBA CodeBreaker code must be 12 hex characters (XXXXXXXX YYYY)")
    }

    private fun is8Plus8Pair(lines: List<String>): Boolean {
        val targetLine = lines.firstOrNull() ?: return false
        val tokens = targetLine.trim().split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
        val cleaned = targetLine.replace(" ", "").replace("-", "").replace(":", "")
        return (tokens.size == 2 && tokens[0].length == 8 && tokens[1].length == 8) || cleaned.length == 16
    }

    private fun is8Plus4Pair(lines: List<String>): Boolean {
        val targetLine = lines.firstOrNull() ?: return false
        val tokens = targetLine.trim().split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
        val cleaned = targetLine.replace(" ", "").replace("-", "").replace(":", "")
        return (tokens.size == 2 && tokens[0].length == 8 && tokens[1].length == 4) || cleaned.length == 12
    }

    private fun validateN64GameShark(line: String): ValidationResult {
        return validate8Plus4Hex(line, "N64 GameShark code must be 12 hex characters (XXXXXXXX YYYY)")
    }

    private fun validatePsxGameShark(line: String): ValidationResult {
        val baseCheck = validate8Plus4Hex(line, "PS1 GameShark code must be 12 hex characters (XXXXXXXX YYYY)")
        if (baseCheck is ValidationResult.Invalid) return baseCheck
        val compact = line.replace(" ", "").replace("-", "").replace(":", "")
        if (compact.firstOrNull() == '0') {
            return ValidationResult.Invalid("PS1 GameShark code prefix must start with 1-F (e.g. 80XXXXXX YYYY)")
        }
        return ValidationResult.Valid
    }

    private fun validate8Plus4Hex(
        line: String,
        errorMessage: String,
    ): ValidationResult {
        val tokens = line.trim().split(WHITESPACE_REGEX)
        if (tokens.size == 2 &&
            tokens[0].length == 8 && tokens[0].all { it in HEX_CHARS } &&
            tokens[1].length == 4 && tokens[1].all { it in HEX_CHARS }
        ) {
            return ValidationResult.Valid
        }
        val cleaned = line.replace(" ", "").replace("-", "").replace(":", "")
        if (cleaned.length == 12 && cleaned.all { it in HEX_CHARS }) {
            return ValidationResult.Valid
        }
        return ValidationResult.Invalid(errorMessage)
    }

    private fun validateGenesisGameGenie(line: String): ValidationResult {
        val cleaned = line.replace("-", "").replace(" ", "").uppercase()
        if (cleaned.length != 8) {
            return ValidationResult.Invalid("Genesis Game Genie code must be 8 characters in XXXX-XXXX format (got ${cleaned.length})")
        }
        for (char in cleaned) {
            if (char !in GENESIS_GG_ALPHABET) {
                return ValidationResult.Invalid(
                    "Invalid Genesis Game Genie character '$char' (I, O, Q, U are not allowed)",
                )
            }
        }
        return ValidationResult.Valid
    }

    private fun validateGenesisActionReplay(line: String): ValidationResult {
        val tokens = line.trim().split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
        if (tokens.size == 2 &&
            tokens[0].length == 6 && tokens[0].all { it in HEX_CHARS } &&
            tokens[1].length in listOf(2, 4) && tokens[1].all { it in HEX_CHARS }
        ) {
            return ValidationResult.Valid
        }
        val normalized = line.replace(" ", "").replace("=", ":").replace("-", ":")
        if (normalized.contains(":")) {
            val parts = normalized.split(":")
            if (parts.size == 2 &&
                parts[0].length == 6 && parts[0].all { it in HEX_CHARS } &&
                parts[1].length in listOf(2, 4) && parts[1].all { it in HEX_CHARS }
            ) {
                return ValidationResult.Valid
            }
        } else if (normalized.length in listOf(8, 10) && normalized.all { it in HEX_CHARS }) {
            return ValidationResult.Valid
        }
        return ValidationResult.Invalid("Genesis Pro Action Replay code must be XXXXXX:YYYY (e.g. FFE4A2:0020)")
    }

    private fun validateSmsActionReplay(line: String): ValidationResult {
        val normalized = line.replace(" ", "").replace("=", ":")
        if (normalized.contains(":")) {
            val parts = normalized.split(":")
            if (parts.size == 2 &&
                parts[0].length in listOf(4, 6) && parts[0].all { it in HEX_CHARS } &&
                parts[1].length == 2 && parts[1].all { it in HEX_CHARS }
            ) {
                return ValidationResult.Valid
            }
            return ValidationResult.Invalid("SMS / Game Gear raw code must be XXXX:YY or XXXXXX:YY")
        }
        val cleaned = normalized.replace("-", "")
        if (cleaned.length == 8 && cleaned.all { it in HEX_CHARS }) {
            return ValidationResult.Valid
        }
        return ValidationResult.Invalid("SMS / Game Gear Pro Action Replay code must be 8 hex digits (e.g. 00DF-CE99)")
    }
}
