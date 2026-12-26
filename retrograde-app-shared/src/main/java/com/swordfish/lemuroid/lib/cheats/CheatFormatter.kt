package com.swordfish.lemuroid.lib.cheats

import com.swordfish.lemuroid.lib.library.SystemID

object CheatFormatter {
    private val LINE_SPLIT_REGEX = Regex("[\\r\\n+]+")
    private val GBA_TOKEN_SPLIT_REGEX = Regex("[\\r\\n+\\s]+")
    private val PSX_TOKEN_SPLIT_REGEX = Regex("[\\r\\n+\\s:]+")
    private val SEMICOLON_PAIRED_SPLIT_REGEX = Regex("[\\r\\n+;\\s:]+")
    private val PSP_TOKEN_SPLIT_REGEX = Regex("[\\r\\n+;\\s]+")
    private val PC_ENGINE_VALUE_SEPARATOR_REGEX = Regex("[ \\t]*[:=][ \\t]*")
    private val PC_ENGINE_TOKEN_SPLIT_REGEX = Regex("[\\r\\n+;,\\s]+")
    private val PNACH_NEWLINE_SPLIT_REGEX = Regex("[\\r\\n]+")
    private val PNACH_PLUS_DIRECTIVE_SPLIT_REGEX =
        Regex("\\+(?=(?:patch|dpatch|gsaspectratio|gsinterlacemode)\\s*=)", RegexOption.IGNORE_CASE)
    private val DOLPHIN_PATCH_LINE_REGEX =
        Regex("""^(?:0x)?([0-9A-Fa-f]{1,8})\s*:\s*(byte|word|dword)\s*:\s*(?:0x)?([0-9A-Fa-f]{1,8})(?:\s*:\s*(?:0x)?([0-9A-Fa-f]{1,8}))?$""", RegexOption.IGNORE_CASE)
    private val DOLPHIN_ENCRYPTED_AR_REGEX = Regex("""^[0-9A-Za-z]{4}-[0-9A-Za-z]{4}-[0-9A-Za-z]{5}$""")
    private val DOLPHIN_ENCRYPTED_AR_COMPACT_REGEX = Regex("""^[0-9A-Za-z]{13}$""")
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val GBC_9X_REGEX = Regex("^9[0-7][0-9A-F]{6}$")

    fun normalizeEntryCode(
        systemId: String,
        rawCode: String,
    ): String {
        if (rawCode.isBlank()) return ""
        val newlineNormalized =
            rawCode
                .split(LINE_SPLIT_REGEX)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .joinToString("\n")
        return when {
            systemId.equals(SystemID.GBA.dbname, ignoreCase = true) ->
                normalizeGbaLines(rawCode).joinToString("\n").ifEmpty { newlineNormalized }
            systemId.equals(SystemID.PSX.dbname, ignoreCase = true) ->
                normalizePsxLines(rawCode).joinToString("\n").ifEmpty { newlineNormalized }
            systemId.equals(SystemID.N64.dbname, ignoreCase = true) ->
                normalizeN64Lines(rawCode).joinToString("\n").ifEmpty { newlineNormalized }
            systemId.equals(SystemID.NDS.dbname, ignoreCase = true) ->
                normalizeNdsLines(rawCode).joinToString("\n").ifEmpty { newlineNormalized }
            systemId.equals(SystemID.PSP.dbname, ignoreCase = true) ->
                normalizePspLines(rawCode).joinToString("\n").ifEmpty { newlineNormalized }
            systemId.equals(SystemID.SATURN.dbname, ignoreCase = true) ->
                normalizeSaturnLines(rawCode).joinToString("\n").ifEmpty { newlineNormalized }
            systemId.equals(SystemID.SUPERGRAFX.dbname, ignoreCase = true) ->
                normalizePcEngineLines(rawCode).joinToString("\n").ifEmpty { newlineNormalized }
            systemId.equals(SystemID.PS2.dbname, ignoreCase = true) ->
                normalizePs2PnachLines(rawCode).joinToString("\n")
            systemId.equals(SystemID.GAMECUBE.dbname, ignoreCase = true) ||
                systemId.equals(SystemID.WII.dbname, ignoreCase = true) ->
                normalizeDolphinEntryLines(rawCode).joinToString("\n").ifEmpty { newlineNormalized }
            systemId.equals(SystemID.NINTENDO_3DS.dbname, ignoreCase = true) ->
                normalizeThreeDsLines(rawCode).joinToString("\n").ifEmpty { newlineNormalized }
            else -> newlineNormalized
        }
    }

    internal fun normalizeGbaLines(rawCode: String): List<String> =
        normalizePairedLines(rawCode, GBA_TOKEN_SPLIT_REGEX, allow16DigitPairs = true)

    internal fun normalizePsxLines(rawCode: String): List<String> =
        normalizePairedLines(rawCode, PSX_TOKEN_SPLIT_REGEX, allow16DigitPairs = false)

    internal fun normalizeN64Lines(rawCode: String): List<String> =
        normalizePairedLines(rawCode, SEMICOLON_PAIRED_SPLIT_REGEX, allow16DigitPairs = false)

    internal fun normalizeNdsLines(rawCode: String): List<String> =
        normalizePairedLines(rawCode, SEMICOLON_PAIRED_SPLIT_REGEX, allow16DigitPairs = true)

    internal fun normalizePspLines(rawCode: String): List<String> {
        val rawLines = rawCode.trim().split(LINE_SPLIT_REGEX).map { it.trim() }.filter { it.isNotEmpty() }
        if (rawLines.isEmpty()) return emptyList()

        val rawTokens = rawCode.trim().split(PSP_TOKEN_SPLIT_REGEX).filter { it.isNotEmpty() }
        if (rawTokens.any { it.equals("_M", ignoreCase = true) }) {
            return rawLines
        }

        val hexTokens =
            rawTokens
                .filterNot { it.equals("_L", ignoreCase = true) }
                .map { token ->
                    val cleaned = token.replace("-", "").replace(":", "").uppercase()
                    if (cleaned.startsWith("0X")) cleaned.substring(2) else cleaned
                }
                .filter { it.isNotEmpty() }

        if (hexTokens.isNotEmpty() &&
            hexTokens.size % 2 == 0 &&
            hexTokens.all { it.length == 8 && it.all { c -> c in '0'..'9' || c in 'A'..'F' } }
        ) {
            return hexTokens.chunked(2).map { "_L 0x${it[0]} 0x${it[1]}" }
        }

        if (hexTokens.isNotEmpty() &&
            hexTokens.all { it.length == 16 && it.all { c -> c in '0'..'9' || c in 'A'..'F' } }
        ) {
            return hexTokens.map { "_L 0x${it.substring(0, 8)} 0x${it.substring(8)}" }
        }

        return rawLines
    }

    internal fun normalizeSaturnLines(rawCode: String): List<String> {
        val tokens = rawCode.trim().split(SEMICOLON_PAIRED_SPLIT_REGEX).map { it.uppercase() }.filter { it.isNotEmpty() }
        val result = mutableListOf<String>()
        var index = 0
        while (index < tokens.size) {
            val token = tokens[index]
            val next = tokens.getOrNull(index + 1)
            if (token.length == 12) {
                result.add("${token.substring(0, 8)} ${token.substring(8)}")
                index += 1
            } else if (token.length == 8 && next?.length == 4) {
                result.add("$token $next")
                index += 2
            } else {
                return normalizeSaturnRawLines(rawCode)
            }
        }
        return result
    }

    private fun normalizeSaturnRawLines(rawCode: String): List<String> {
        return rawCode.trim().split(LINE_SPLIT_REGEX).map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
            val cleaned = line.replace(WHITESPACE_REGEX, "").replace("-", "").replace(":", "").replace(";", "").uppercase()
            if (cleaned.length == 12) "${cleaned.substring(0, 8)} ${cleaned.substring(8)}" else line
        }
    }

    internal fun normalizePcEngineLines(rawCode: String): List<String> {
        val tokens =
            rawCode.trim()
                .replace(PC_ENGINE_VALUE_SEPARATOR_REGEX, ":")
                .split(PC_ENGINE_TOKEN_SPLIT_REGEX)
                .map { it.uppercase() }
                .filter { it.isNotEmpty() }
        val result = mutableListOf<String>()
        var index = 0
        while (index < tokens.size) {
            val token = tokens[index]
            val next = tokens.getOrNull(index + 1)
            if (token.length == 6 && next?.length == 2) {
                result.add("$token:$next")
                index += 2
            } else {
                result.add(if (token.length == 8 && !token.contains(":")) "${token.substring(0, 6)}:${token.substring(6)}" else token)
                index += 1
            }
        }
        return result
    }

    internal fun normalizePs2PnachLines(rawCode: String): List<String> {
        if (rawCode.isBlank()) return emptyList()
        return rawCode
            .split(PNACH_NEWLINE_SPLIT_REGEX)
            .flatMap { it.split(PNACH_PLUS_DIRECTIVE_SPLIT_REGEX) }
            .map { it.substringBefore("//").trim() }
            .filter { it.isNotEmpty() }
            .map { formatPs2PnachLine(it) }
    }

    internal fun formatPs2PnachLine(rawLine: String): String {
        val cleaned = rawLine.substringBefore("//").trim()
        val eqIdx = cleaned.indexOf('=')
        if (eqIdx <= 0) return cleaned
        val key = cleaned.substring(0, eqIdx).trim().lowercase()
        val value = cleaned.substring(eqIdx + 1).trim()
        return when (key) {
            "patch" -> {
                val pieces = value.split(',').map { it.trim() }
                if (pieces.size == 5) {
                    val place = pieces[0]
                    val cpu = pieces[1].uppercase()
                    val addr = pieces[2].removePrefix("0x").removePrefix("0X").uppercase()
                    val opType = pieces[3].lowercase()
                    val data = pieces[4].removePrefix("0x").removePrefix("0X").uppercase()
                    "patch=$place,$cpu,$addr,$opType,$data"
                } else {
                    "patch=$value"
                }
            }
            "dpatch" -> {
                val pieces = value.split(',').map { it.trim().removePrefix("0x").removePrefix("0X").uppercase() }
                "dpatch=${pieces.joinToString(",")}"
            }
            "gsaspectratio" -> "gsaspectratio=${value.replace(" ", "")}"
            "gsinterlacemode" -> "gsinterlacemode=$value"
            else -> cleaned
        }
    }

    internal fun normalizeDolphinEntryLines(rawCode: String): List<String> {
        val rawLines = rawCode.trim().split(LINE_SPLIT_REGEX).map { it.trim() }.filter { it.isNotEmpty() }
        if (rawLines.isEmpty()) return emptyList()
        if (rawLines.all { DOLPHIN_PATCH_LINE_REGEX.matches(it) }) {
            return rawLines.map { formatDolphinPatchLine(it) }
        }
        if (rawLines.all { isDolphinEncryptedArLine(it) }) {
            return rawLines.map { formatDolphinEncryptedArLine(it) }
        }
        return normalizeDolphinGeckoLines(rawCode)
    }

    internal fun normalizeDolphinGeckoLines(rawCode: String): List<String> =
        normalizePairedLines(rawCode, SEMICOLON_PAIRED_SPLIT_REGEX, allow16DigitPairs = true)

    internal fun normalizeThreeDsLines(rawCode: String): List<String> =
        normalizePairedLines(rawCode, SEMICOLON_PAIRED_SPLIT_REGEX, allow16DigitPairs = true)

    internal fun normalizeDolphinActionReplayLines(rawCode: String): List<String> {
        val rawLines = rawCode.trim().split(LINE_SPLIT_REGEX).map { it.trim() }.filter { it.isNotEmpty() }
        if (rawLines.isEmpty()) return emptyList()
        if (rawLines.any { isDolphinEncryptedArLine(it) }) {
            return rawLines.map { line ->
                if (isDolphinEncryptedArLine(line)) {
                    formatDolphinEncryptedArLine(line)
                } else {
                    normalizeDolphinGeckoLines(line).firstOrNull() ?: line
                }
            }
        }
        return normalizeDolphinGeckoLines(rawCode)
    }

    internal fun normalizeDolphinPatchLines(rawCode: String): List<String> {
        if (rawCode.isBlank()) return emptyList()
        return rawCode
            .trim()
            .split(LINE_SPLIT_REGEX)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { formatDolphinPatchLine(it) }
    }

    internal fun formatDolphinPatchLine(rawLine: String): String {
        val trimmed = rawLine.trim()
        val match = DOLPHIN_PATCH_LINE_REGEX.matchEntire(trimmed) ?: return trimmed
        val addr = match.groupValues[1].uppercase()
        val opType = match.groupValues[2].lowercase()
        val value = match.groupValues[3].uppercase()
        val comparand = match.groupValues[4].uppercase()
        return if (comparand.isNotEmpty()) {
            "0x$addr:$opType:0x$value:0x$comparand"
        } else {
            "0x$addr:$opType:0x$value"
        }
    }

    internal fun isDolphinEncryptedArLine(line: String): Boolean {
        val trimmed = line.trim()
        if (DOLPHIN_ENCRYPTED_AR_REGEX.matches(trimmed)) return true
        val compact = trimmed.replace(" ", "").replace("-", "")
        return DOLPHIN_ENCRYPTED_AR_COMPACT_REGEX.matches(compact)
    }

    private fun formatDolphinEncryptedArLine(line: String): String {
        val compact = line.trim().replace(" ", "").replace("-", "").uppercase()
        return if (compact.length == 13) {
            "${compact.substring(0, 4)}-${compact.substring(4, 8)}-${compact.substring(8, 13)}"
        } else {
            line.trim().uppercase()
        }
    }

    private fun normalizePairedLines(
        rawCode: String,
        tokenSplitRegex: Regex,
        allow16DigitPairs: Boolean,
    ): List<String> {
        val tokens = rawCode.trim()
            .split(tokenSplitRegex)
            .map { it.trim().replace("-", "").uppercase() }
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()

        if (tokens.size % 2 == 0) {
            if (allow16DigitPairs && tokens.all { it.length == 8 }) {
                return tokens.chunked(2).map { "${it[0]} ${it[1]}" }
            }
            if (tokens.chunked(2).all { it[0].length == 8 && it[1].length == 4 }) {
                return tokens.chunked(2).map { "${it[0]} ${it[1]}" }
            }
        }

        if (tokens.all { it.length == 12 || (allow16DigitPairs && it.length == 16) }) {
            return tokens.map { "${it.substring(0, 8)} ${it.substring(8)}" }
        }

        val rawLines = rawCode.trim().split(LINE_SPLIT_REGEX).map { it.trim() }.filter { it.isNotEmpty() }
        return rawLines.map { line ->
            val cleaned = line.replace(" ", "").replace("-", "").replace(":", "").uppercase()
            if (cleaned.length == 12 || (allow16DigitPairs && cleaned.length == 16)) {
                "${cleaned.substring(0, 8)} ${cleaned.substring(8)}"
            } else {
                line
            }
        }
    }

    fun splitCodeLines(
        type: CheatType,
        rawCode: String,
    ): List<String> {
        if (type == CheatType.GBA_ACTION_REPLAY_V3 || type == CheatType.GBA_CODEBREAKER) {
            return normalizeGbaLines(rawCode)
        }
        if (type == CheatType.PSX_GAMESHARK) {
            return normalizePsxLines(rawCode)
        }
        if (type == CheatType.N64_GAMESHARK) {
            return normalizeN64Lines(rawCode)
        }
        if (type == CheatType.NDS_ACTION_REPLAY) {
            return normalizeNdsLines(rawCode)
        }
        if (type == CheatType.PSP_CWCHEAT) {
            return normalizePspLines(rawCode)
        }
        if (type == CheatType.SATURN_ACTION_REPLAY) {
            return normalizeSaturnLines(rawCode)
        }
        if (type == CheatType.PC_ENGINE_RAW) {
            return normalizePcEngineLines(rawCode)
        }
        if (type == CheatType.PS2_PNACH) {
            return normalizePs2PnachLines(rawCode)
        }
        if (type == CheatType.DOLPHIN_GECKO) {
            return normalizeDolphinGeckoLines(rawCode)
        }
        if (type == CheatType.DOLPHIN_ACTION_REPLAY) {
            return normalizeDolphinActionReplayLines(rawCode)
        }
        if (type == CheatType.DOLPHIN_PATCH) {
            return normalizeDolphinPatchLines(rawCode)
        }
        if (type == CheatType.N3DS_GATEWAY) {
            return normalizeThreeDsLines(rawCode)
        }
        val rawLines = rawCode.trim().split(LINE_SPLIT_REGEX).map { it.trim() }.filter { it.isNotEmpty() }
        if (rawLines.isEmpty()) return emptyList()

        val result = mutableListOf<String>()
        for (line in rawLines) {
            when (type) {
                CheatType.GB_GAMESHARK -> {
                    val tokens = line.trim().split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
                    if (tokens.size > 1 && tokens.all { it.replace("-", "").length == 8 }) {
                        result.addAll(tokens)
                    } else if (tokens.size == 2 && tokens[0].length == 4 && tokens[1].length == 4) {
                        result.add(tokens.joinToString(""))
                    } else {
                        result.add(line)
                    }
                }
                CheatType.GB_GAME_GENIE,
                CheatType.SMS_GAME_GENIE,
                -> {
                    val tokens = line.trim().split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
                    if (tokens.size > 1 && tokens.all { it.replace("-", "").length in listOf(6, 9) }) {
                        result.addAll(tokens)
                    } else {
                        result.add(line)
                    }
                }
                CheatType.SNES_GAME_GENIE,
                CheatType.GENESIS_GAME_GENIE,
                -> {
                    val tokens = line.trim().split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
                    if (tokens.size > 1 && tokens.all { it.replace("-", "").length == 8 }) {
                        result.addAll(tokens)
                    } else {
                        result.add(line)
                    }
                }
                CheatType.GENESIS_ACTION_REPLAY -> {
                    val tokens = line.trim().split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
                    if (tokens.size == 2 && tokens[0].length == 6 && tokens[1].length in listOf(2, 4) &&
                        !tokens[0].contains(":") && !tokens[1].contains(":")
                    ) {
                        result.add("${tokens[0]}:${tokens[1]}")
                    } else if (tokens.size > 1 &&
                        tokens.all {
                            val stripped = it.replace(":", "").replace("=", "").replace("-", "")
                            stripped.length in listOf(8, 10)
                        }
                    ) {
                        result.addAll(tokens)
                    } else {
                        result.add(line)
                    }
                }
                CheatType.SMS_ACTION_REPLAY -> {
                    val tokens = line.trim().split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
                    if (tokens.size == 2 && tokens[0].length == 4 && tokens[1].length == 4 &&
                        !tokens[0].contains("-") && !tokens[0].contains(":") &&
                        !tokens[1].contains("-") && !tokens[1].contains(":")
                    ) {
                        result.add("${tokens[0]}-${tokens[1]}")
                    } else if (tokens.size > 1 &&
                        tokens.all {
                            val stripped = it.replace("-", "").replace(":", "").replace("=", "")
                            stripped.length in listOf(6, 8)
                        }
                    ) {
                        result.addAll(tokens)
                    } else {
                        result.add(line)
                    }
                }
                CheatType.SNES_PRO_ACTION_REPLAY -> {
                    val tokens = line.trim().split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
                    if (tokens.size > 1 && tokens.all { it.replace(":", "").length == 8 }) {
                        result.addAll(tokens)
                    } else {
                        result.add(line)
                    }
                }
                CheatType.NES_GAME_GENIE -> {
                    val tokens = line.trim().split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
                    if (tokens.size > 1 && tokens.all { it.replace("-", "").length in listOf(6, 8) }) {
                        result.addAll(tokens)
                    } else {
                        result.add(line)
                    }
                }
                CheatType.NES_PRO_ACTION_REPLAY -> {
                    val tokens = line.trim().split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
                    if (tokens.size > 1 && tokens.all { it.replace(":", "").length in listOf(6, 8) }) {
                        result.addAll(tokens)
                    } else {
                        result.add(line)
                    }
                }
                CheatType.SNES_RAW,
                CheatType.NES_RAW,
                -> {
                    result.add(line)
                }
                CheatType.GBA_ACTION_REPLAY_V3,
                CheatType.GBA_CODEBREAKER,
                CheatType.PSX_GAMESHARK,
                CheatType.N64_GAMESHARK,
                CheatType.NDS_ACTION_REPLAY,
                CheatType.PSP_CWCHEAT,
                CheatType.SATURN_ACTION_REPLAY,
                CheatType.PC_ENGINE_RAW,
                CheatType.PS2_PNACH,
                CheatType.DOLPHIN_GECKO,
                CheatType.DOLPHIN_ACTION_REPLAY,
                CheatType.DOLPHIN_PATCH,
                CheatType.N3DS_GATEWAY,
                -> Unit
            }
        }
        return result
    }

    /**
     * Returns individual formatted code lines ready for separate retro_cheat_set calls
     * Each line is a single cheat code that should be sent to the core with its own index
     */

    fun formatLinesForCore(
        systemId: String,
        cheatType: String,
        rawCode: String,
    ): List<String> {
        val type = CheatType.findById(cheatType) ?: return listOf(rawCode.trim().uppercase()).filter { it.isNotEmpty() }
        val lines = splitCodeLines(type, rawCode)
        if (lines.isEmpty()) return emptyList()

        val formatted = lines.map { formatSingleLine(type, it) }
        if (type == CheatType.SMS_ACTION_REPLAY && systemId.equals(SystemID.SG1000.dbname, ignoreCase = true)) {
            return formatted.map { formatSg1000ActionReplay(it) }
        }
        return formatted
    }

    private fun formatSg1000ActionReplay(line: String): String {
        val parts = line.split(":")
        if (parts.size != 2 || parts[0].length != 4 || parts[1].length != 2) return line
        return "00${parts[0].substring(0, 2)}-${parts[0].substring(2)}${parts[1]}"
    }

    fun formatForCore(
        systemId: String,
        cheatType: String,
        rawCode: String,
    ): String {
        return formatLinesForCore(systemId, cheatType, rawCode).joinToString("+")
    }

    private fun formatSingleLine(
        type: CheatType,
        line: String,
    ): String {
        return when (type) {
            CheatType.NES_GAME_GENIE -> {
                line.replace("-", "").replace(" ", "").uppercase()
            }
            CheatType.NES_PRO_ACTION_REPLAY -> {
                line.replace(" ", "").uppercase()
            }
            CheatType.NES_RAW -> {
                line.replace(" ", "").replace("=", ":").uppercase()
            }
            CheatType.SNES_GAME_GENIE,
            CheatType.GENESIS_GAME_GENIE,
            -> {
                val cleaned = line.replace(" ", "").replace("-", "").uppercase()
                if (cleaned.length == 8) {
                    "${cleaned.substring(0, 4)}-${cleaned.substring(4)}"
                } else {
                    cleaned
                }
            }
            CheatType.GENESIS_ACTION_REPLAY -> {
                val tokens = line.trim().split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
                if (tokens.size == 2 && tokens[0].length == 6 && tokens[1].length in listOf(2, 4)) {
                    "${tokens[0].uppercase()}:${tokens[1].uppercase().padStart(4, '0')}"
                } else {
                    val normalized = line.replace(" ", "").replace("=", ":").replace("-", ":").uppercase()
                    if (normalized.contains(":")) {
                        val parts = normalized.split(":")
                        if (parts.size == 2 && parts[0].length == 6 && parts[1].length in listOf(2, 4)) {
                            "${parts[0]}:${parts[1].padStart(4, '0')}"
                        } else {
                            normalized
                        }
                    } else if (normalized.length == 10) {
                        "${normalized.substring(0, 6)}:${normalized.substring(6)}"
                    } else if (normalized.length == 8) {
                        "${normalized.substring(0, 6)}:${normalized.substring(6).padStart(4, '0')}"
                    } else {
                        normalized
                    }
                }
            }
            CheatType.SNES_PRO_ACTION_REPLAY,
            CheatType.SNES_RAW,
            CheatType.PC_ENGINE_RAW,
            -> {
                line.replace(" ", "").uppercase()
            }
            CheatType.GB_GAME_GENIE,
            CheatType.SMS_GAME_GENIE,
            -> {
                val cleaned = line.replace(" ", "").replace("-", "").uppercase()
                if (cleaned.length == 9) {
                    "${cleaned.substring(0, 3)}-${cleaned.substring(3, 6)}-${cleaned.substring(6)}"
                } else if (cleaned.length == 6) {
                    "${cleaned.substring(0, 3)}-${cleaned.substring(3)}"
                } else {
                    line.replace(" ", "").uppercase()
                }
            }
            CheatType.SMS_ACTION_REPLAY -> {
                val normalized = line.replace(" ", "").replace("=", ":").uppercase()
                if (normalized.contains(":")) {
                    normalized
                } else {
                    val cleaned = normalized.replace("-", "")
                    if (cleaned.length == 8) {
                        "${cleaned.substring(0, 4)}-${cleaned.substring(4)}"
                    } else {
                        normalized
                    }
                }
            }
            CheatType.GB_GAMESHARK -> {
                val cleaned = line.replace(" ", "").replace("-", "").uppercase()
                // Game Boy Color GameShark v3 uses 90-97 prefixes for banked RAM writes
                // Gambatte core only implements 01 and ignores 9x codes so we will map 90-97 to 01 so the address is written
                if (cleaned.length == 8 && GBC_9X_REGEX.matches(cleaned)) {
                    "01" + cleaned.substring(2)
                } else {
                    cleaned
                }
            }
            CheatType.GBA_ACTION_REPLAY_V3,
            CheatType.NDS_ACTION_REPLAY,
            CheatType.DOLPHIN_GECKO,
            CheatType.N3DS_GATEWAY,
            -> {
                val tokens = line.trim().split(WHITESPACE_REGEX)
                if (tokens.size == 2) {
                    "${tokens[0].uppercase()} ${tokens[1].uppercase()}"
                } else {
                    val cleaned = line.replace(" ", "").replace("-", "").uppercase()
                    if (cleaned.length == 16) {
                        "${cleaned.substring(0, 8)} ${cleaned.substring(8)}"
                    } else {
                        cleaned
                    }
                }
            }
            CheatType.GBA_CODEBREAKER,
            CheatType.PSX_GAMESHARK,
            CheatType.N64_GAMESHARK,
            CheatType.SATURN_ACTION_REPLAY,
            -> {
                val tokens = line.trim().split(WHITESPACE_REGEX)
                if (tokens.size == 2) {
                    "${tokens[0].uppercase()} ${tokens[1].uppercase()}"
                } else {
                    val cleaned = line.replace(" ", "").replace("-", "").replace(":", "").uppercase()
                    if (cleaned.length == 12) {
                        "${cleaned.substring(0, 8)} ${cleaned.substring(8)}"
                    } else {
                        cleaned
                    }
                }
            }
            CheatType.PSP_CWCHEAT -> {
                val hexTokens =
                    line.trim()
                        .split(WHITESPACE_REGEX)
                        .filter { it.isNotEmpty() && !it.equals("_L", ignoreCase = true) }
                        .map { token ->
                            val upper = token.replace("-", "").replace(":", "").uppercase()
                            if (upper.startsWith("0X")) upper.substring(2) else upper
                        }
                if (hexTokens.size == 2 && hexTokens[0].length == 8 && hexTokens[1].length == 8) {
                    "_L 0x${hexTokens[0]} 0x${hexTokens[1]}"
                } else if (hexTokens.size == 1 && hexTokens[0].length == 16) {
                    "_L 0x${hexTokens[0].substring(0, 8)} 0x${hexTokens[0].substring(8)}"
                } else {
                    line.trim()
                }
            }
            CheatType.PS2_PNACH -> formatPs2PnachLine(line)
            CheatType.DOLPHIN_ACTION_REPLAY -> {
                if (isDolphinEncryptedArLine(line)) {
                    formatDolphinEncryptedArLine(line)
                } else {
                    val tokens = line.trim().split(WHITESPACE_REGEX)
                    if (tokens.size == 2) {
                        "${tokens[0].uppercase()} ${tokens[1].uppercase()}"
                    } else {
                        val cleaned = line.replace(" ", "").replace("-", "").uppercase()
                        if (cleaned.length == 16) {
                            "${cleaned.substring(0, 8)} ${cleaned.substring(8)}"
                        } else {
                            cleaned
                        }
                    }
                }
            }
            CheatType.DOLPHIN_PATCH -> formatDolphinPatchLine(line)
        }
    }
}
