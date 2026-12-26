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

    private const val GENESIS_GG_ORDER = "ABCDEFGHJKLMNPRSTVWXYZ0123456789"
    private val CORE_CHECKED_SYSTEMS =
        setOf(
            SystemID.SATURN.dbname,
            SystemID.SEGA_32X.dbname,
            SystemID.SG1000.dbname,
            SystemID.SUPERGRAFX.dbname,
        )
    private val PS2_PNACH_PLACES = setOf("0", "1", "2", "3")
    private val PS2_PNACH_CPUS = setOf("EE", "IOP")
    private val PS2_PNACH_STRETCH_NAMES = setOf("stretch", "strech")
    private val PS2_PNACH_TYPES =
        setOf(
            "byte",
            "short",
            "word",
            "double",
            "extended",
            "beshort",
            "beword",
            "bedouble",
            "bytes",
        )
    private val PS2_DIRECTIVE_PREFIXES = listOf("patch=", "dpatch=", "gsaspectratio=", "gsinterlacemode=")
    private val DOLPHIN_PATCH_REGEX =
        Regex("""^(?:0x)?[0-9A-Fa-f]{1,8}\s*:\s*(?:byte|word|dword)\s*:\s*(?:0x)?[0-9A-Fa-f]{1,8}(?:\s*:\s*(?:0x)?[0-9A-Fa-f]{1,8})?$""", RegexOption.IGNORE_CASE)
    private val DOLPHIN_ENCRYPTED_AR_REGEX = Regex("""^[0-9A-Za-z]{4}-[0-9A-Za-z]{4}-[0-9A-Za-z]{5}$""")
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
            SystemID.GENESIS.dbname, SystemID.SEGACD.dbname, SystemID.SEGA_32X.dbname -> {
                val allowGameGenie = !systemId.equals(SystemID.SEGACD.dbname, ignoreCase = true)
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
            SystemID.SMS.dbname, SystemID.GG.dbname, SystemID.SG1000.dbname -> {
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
            SystemID.SATURN.dbname -> CheatType.SATURN_ACTION_REPLAY
            SystemID.SUPERGRAFX.dbname -> CheatType.PC_ENGINE_RAW
            SystemID.PS2.dbname -> {
                val pnachLines = CheatFormatter.normalizePs2PnachLines(code)
                val first = pnachLines.firstOrNull()?.lowercase() ?: return null
                if (PS2_DIRECTIVE_PREFIXES.any { first.startsWith(it) }) {
                    CheatType.PS2_PNACH
                } else {
                    null
                }
            }
            SystemID.GAMECUBE.dbname,
            SystemID.WII.dbname,
            -> {
                val normalized = CheatFormatter.normalizeDolphinEntryLines(code)
                val first = normalized.firstOrNull() ?: return null
                when {
                    DOLPHIN_PATCH_REGEX.matches(first) -> CheatType.DOLPHIN_PATCH
                    CheatFormatter.isDolphinEncryptedArLine(first) -> CheatType.DOLPHIN_ACTION_REPLAY
                    is8Plus8Pair(normalized) -> CheatType.DOLPHIN_GECKO
                    else -> null
                }
            }
            SystemID.NINTENDO_3DS.dbname -> {
                if (is8Plus8Pair(CheatFormatter.normalizeThreeDsLines(code))) {
                    CheatType.N3DS_GATEWAY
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
        systemId: String? = null,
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
            val result = validateLineForSystem(systemId, type, line)
            if (result is ValidationResult.Invalid) {
                return if (lines.size > 1) {
                    ValidationResult.Invalid("Line $lineNumber: ${result.message}")
                } else {
                    result
                }
            }
        }

        if (type == CheatType.SATURN_ACTION_REPLAY) {
            return validateSaturnConditions(lines)
        }

        return ValidationResult.Valid
    }

    private fun validateLineForSystem(
        systemId: String?,
        type: CheatType,
        line: String,
    ): ValidationResult {
        val checkedSystem = systemId?.lowercase()?.takeIf { it in CORE_CHECKED_SYSTEMS } ?: return validateSingleLine(type, line)
        if (line.contains('?')) {
            return ValidationResult.Invalid("This code needs your own value. Replace every ? with a hex digit")
        }
        val result = validateSingleLine(type, line)
        if (result is ValidationResult.Invalid) return result
        return when (checkedSystem) {
            SystemID.SATURN.dbname -> validateSaturnLine(line)
            SystemID.SEGA_32X.dbname -> validate32xLine(type, line)
            SystemID.SG1000.dbname -> validateSg1000Line(type, line)
            else -> validatePcEngineAddress(line)
        }
    }

    private fun validateSaturnLine(line: String): ValidationResult {
        val prefix = line.first()
        if (prefix == 'F' || prefix == 'B') {
            return ValidationResult.Invalid("Codes starting with F or B are for a real Action Replay. The Saturn core does not need them")
        }
        if (prefix != '1' && prefix != '3' && prefix != 'D') {
            return ValidationResult.Invalid("The Saturn core only supports codes starting with 1, 3 or D")
        }
        if (prefix != '3' && line.substring(0, 8).toLong(16) % 2 != 0L) {
            return ValidationResult.Invalid("Codes starting with 1 or D need an even address")
        }
        return ValidationResult.Valid
    }

    private fun validateSaturnConditions(lines: List<String>): ValidationResult {
        val prefixes = lines.map { it.first() }
        if (prefixes.last() == 'D') {
            return ValidationResult.Invalid("A condition (code starting with D) must stand before the code it belongs to")
        }
        val firstCondition = prefixes.indexOf('D')
        if (firstCondition != -1) {
            val afterCondition = prefixes.drop(firstCondition).dropWhile { it == 'D' }
            if (afterCondition.contains('D')) {
                return ValidationResult.Invalid("The Saturn core only supports one condition (code starting with D) per cheat")
            }
        }
        return ValidationResult.Valid
    }

    private fun validate32xLine(
        type: CheatType,
        line: String,
    ): ValidationResult {
        if (type == CheatType.GENESIS_GAME_GENIE) {
            val digits = line.uppercase().filter { it in GENESIS_GG_ORDER }.map { GENESIS_GG_ORDER.indexOf(it) }
            val writesFfff =
                digits[0] == 31 && digits[1] shr 2 == 7 && digits[4] and 1 == 1 &&
                    digits[5] == 31 && digits[6] shr 3 == 3
            return if (writesFfff) invalid32xValue() else ValidationResult.Valid
        }
        val digits = line.filter { it in HEX_CHARS }.uppercase()
        if (digits.length != 10) {
            return ValidationResult.Invalid("The 32X core needs 4 digits after the address (e.g. FF8D67:0065)")
        }
        if (digits.endsWith("FFFF")) return invalid32xValue()
        val address = digits.substring(0, 6).toInt(16)
        if (address < 0x400000 && address % 2 != 0) {
            return ValidationResult.Invalid("A ROM address must be even")
        }
        if (address in 0x880000..0x9FFFFF) {
            return ValidationResult.Invalid("The 32X core cannot change addresses from 880000 to 9FFFFF. Use the ROM address (000000 to 3FFFFF)")
        }
        return ValidationResult.Valid
    }

    private fun invalid32xValue(): ValidationResult = ValidationResult.Invalid("The 32X core ignores codes with the value FFFF")

    private fun validateSg1000Line(
        type: CheatType,
        line: String,
    ): ValidationResult {
        if (type != CheatType.SMS_ACTION_REPLAY) return ValidationResult.Valid
        val digits = line.filter { it in HEX_CHARS }
        val isRaw = line.contains(":") || line.contains("=")
        if (isRaw && digits.length != 6) {
            return ValidationResult.Invalid("The SG-1000 core only supports XXXX:YY or 00XX-XXYY")
        }
        val address = (if (isRaw) digits.substring(0, 4) else digits.substring(2, 6)).toInt(16)
        if (address < 0x2000 || address in 0x4000..0x7FFF) {
            return ValidationResult.Invalid("This address is in the ROM. The code needs a RAM address (C000 to FFFF)")
        }
        return ValidationResult.Valid
    }

    private fun validatePcEngineAddress(line: String): ValidationResult {
        val address = line.substringBefore(":").toInt(16)
        if (address in 0x1F0000..0x1F1FFF || address in 0xF82000..0xF83FFF) {
            return ValidationResult.Valid
        }
        return ValidationResult.Invalid("The SuperGrafx core only supports addresses from 1F0000 to 1F1FFF or F82000 to F83FFF")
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
            CheatType.SATURN_ACTION_REPLAY -> validate8Plus4Hex(line, "Saturn code must be 12 hex characters (XXXXXXXX YYYY)")
            CheatType.PC_ENGINE_RAW -> validatePcEngineRaw(line)
            CheatType.PS2_PNACH -> validatePs2Pnach(line)
            CheatType.DOLPHIN_GECKO -> validateCompleteLine(line, "Dolphin Gecko code must be 16 hex characters (XXXXXXXX YYYYYYYY)")
            CheatType.DOLPHIN_ACTION_REPLAY -> validateDolphinActionReplay(line)
            CheatType.DOLPHIN_PATCH -> validateDolphinPatch(line)
            CheatType.N3DS_GATEWAY -> validateCompleteLine(line, "3DS Gateway / AR code must be 16 hex characters (XXXXXXXX YYYYYYYY)")
        }
    }

    private fun validatePs2Pnach(line: String): ValidationResult {
        val cleaned = line.substringBefore("//").trim()
        val eqIdx = cleaned.indexOf('=')
        if (eqIdx <= 0) {
            return ValidationResult.Invalid("PS2 PNACH line must be a directive like patch=1,EE,2028F840,extended,24120052")
        }
        val key = cleaned.substring(0, eqIdx).trim().lowercase()
        val value = cleaned.substring(eqIdx + 1).trim()
        return when (key) {
            "patch" -> {
                val pieces = value.split(',').map { it.trim() }
                if (pieces.size != 5) {
                    return ValidationResult.Invalid("PNACH patch= requires 5 comma-separated fields: place,cpu,addr,type,data")
                }
                val place = pieces[0]
                val cpu = pieces[1].uppercase()
                val addr = pieces[2].removePrefix("0x").removePrefix("0X")
                val opType = pieces[3].lowercase()
                val data = pieces[4].removePrefix("0x").removePrefix("0X")

                if (place !in PS2_PNACH_PLACES) {
                    return ValidationResult.Invalid("Invalid PNACH place '$place' (expected 0, 1, 2, or 3)")
                }
                if (cpu !in PS2_PNACH_CPUS) {
                    return ValidationResult.Invalid("Invalid PNACH CPU '$cpu' (expected EE or IOP)")
                }
                if (addr.isEmpty() || addr.length > 8 || !addr.all { it in HEX_CHARS }) {
                    return ValidationResult.Invalid("Invalid PNACH address '${pieces[2]}' (expected 1-8 hex digits)")
                }
                if (opType !in PS2_PNACH_TYPES) {
                    return ValidationResult.Invalid("Invalid PNACH operand type '${pieces[3]}'")
                }
                if (opType == "bytes") {
                    if (data.isEmpty() || data.length % 2 != 0 || !data.all { it in HEX_CHARS }) {
                        return ValidationResult.Invalid("PNACH bytes data must be an even-length hex string")
                    }
                } else {
                    if (data.isEmpty() || data.length > 16 || !data.all { it in HEX_CHARS }) {
                        return ValidationResult.Invalid("Invalid PNACH data '${pieces[4]}' (expected 1-16 hex digits)")
                    }
                }
                ValidationResult.Valid
            }
            "dpatch" -> {
                val pieces = value.split(',').map { it.trim().removePrefix("0x").removePrefix("0X") }
                if (pieces.size < 3 || pieces[0] != "0") {
                    return ValidationResult.Invalid("Invalid PNACH dpatch= format (expected dpatch=0,patterns,replacements,...)")
                }
                val numPatterns = pieces[1].toIntOrNull(16)
                val numReplacements = pieces[2].toIntOrNull(16)
                if (numPatterns == null || numReplacements == null || numPatterns < 0 || numReplacements < 0) {
                    return ValidationResult.Invalid("Invalid PNACH dpatch pattern/replacement count")
                }
                val expectedSize = (numPatterns * 2) + (numReplacements * 2) + 3
                if (pieces.size != expectedSize) {
                    return ValidationResult.Invalid("PNACH dpatch expected $expectedSize fields, got ${pieces.size}")
                }
                for (i in 3 until pieces.size) {
                    if (pieces[i].isEmpty() || pieces[i].length > 8 || !pieces[i].all { it in HEX_CHARS }) {
                        return ValidationResult.Invalid("Invalid hex token '${pieces[i]}' in PNACH dpatch")
                    }
                }
                ValidationResult.Valid
            }
            "gsaspectratio" -> {
                val parts = value.split(':')
                val w = parts.getOrNull(0)?.trim()?.toFloatOrNull()
                val h = parts.getOrNull(1)?.trim()?.toFloatOrNull()
                val isRatio =
                    parts.size == 2 && w != null && h != null && w > 0f && h > 0f && w.isFinite() && h.isFinite()
                if (isRatio || value.lowercase() in PS2_PNACH_STRETCH_NAMES) {
                    ValidationResult.Valid
                } else {
                    ValidationResult.Invalid("Invalid gsaspectratio value '$value' (expected e.g. 16:9 or Stretch)")
                }
            }
            "gsinterlacemode" -> {
                val mode = value.toIntOrNull()
                if (mode != null && mode in 0..7) {
                    ValidationResult.Valid
                } else {
                    ValidationResult.Invalid("Invalid gsinterlacemode value '$value' (expected 0-7)")
                }
            }
            else -> ValidationResult.Invalid("Unsupported PNACH directive '$key=' (expected patch=, dpatch=, gsaspectratio=, or gsinterlacemode=)")
        }
    }

    private fun validatePcEngineRaw(line: String): ValidationResult {
        val parts = line.split(":")
        if (parts.size == 2 &&
            parts[0].length == 6 && parts[0].all { it in HEX_CHARS } &&
            parts[1].length == 2 && parts[1].all { it in HEX_CHARS }
        ) {
            return ValidationResult.Valid
        }
        return ValidationResult.Invalid("SuperGrafx code must be XXXXXX:YY (e.g. 1F0820:03)")
    }

    private fun validateDolphinActionReplay(line: String): ValidationResult {
        val trimmed = line.trim()
        if (DOLPHIN_ENCRYPTED_AR_REGEX.matches(trimmed)) {
            return ValidationResult.Valid
        }
        val compact = trimmed.replace(" ", "").replace("-", "")
        if (compact.length == 13 && compact.all { it.isLetterOrDigit() }) {
            return ValidationResult.Valid
        }
        return validateCompleteLine(
            trimmed,
            "Dolphin Action Replay code must be XXXXXXXX YYYYYYYY or XXXX-XXXX-XXXXX",
        )
    }

    private fun validateCompleteLine(
        line: String,
        errorMessage: String,
    ): ValidationResult {
        val placeholder = CheatCodeLine.placeholderIn(line) ?: return validate8Plus8Hex(line, errorMessage)
        return ValidationResult.Invalid("This code needs your own value. Replace every $placeholder with a hex digit")
    }

    private fun validateDolphinPatch(line: String): ValidationResult {
        val trimmed = line.trim()
        if (DOLPHIN_PATCH_REGEX.matches(trimmed)) {
            return ValidationResult.Valid
        }
        return ValidationResult.Invalid(
            "Dolphin OnFrame patch must be 0xXXXXXXXX:(byte|word|dword):0xYYYYYYYY",
        )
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
