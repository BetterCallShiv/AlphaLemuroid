package com.swordfish.lemuroid.lib.cheats.cht

import com.swordfish.lemuroid.lib.cheats.CheatFormatter
import com.swordfish.lemuroid.lib.cheats.CheatSupport
import com.swordfish.lemuroid.lib.cheats.CheatType
import com.swordfish.lemuroid.lib.cheats.CheatValidator
import com.swordfish.lemuroid.lib.cheats.ValidationResult
import com.swordfish.lemuroid.lib.library.db.dao.CheatDao
import com.swordfish.lemuroid.lib.library.db.entity.Cheat
import com.swordfish.lemuroid.lib.library.db.entity.Game
import java.io.InputStream

enum class ImportMode {
    MERGE,
    REPLACE,
}

enum class CandidateStatus {
    VALID,
    DUPLICATE,
    UNSUPPORTED,
    INVALID,
}

data class ImportCandidate(
    val entry: ChtEntry,
    val title: String,
    val code: String,
    val detectedType: CheatType?,
    val enabled: Boolean,
    val isMasterCode: Boolean,
    val status: CandidateStatus,
    val reason: String? = null,
)

data class ImportPreview(
    val fileName: String,
    val systemId: String,
    val totalEntries: Int,
    val candidates: List<ImportCandidate>,
    val gameCode: String? = null,
    val versionMismatch: CheatVersionMismatch? = null,
) {
    val validEntries: List<ImportCandidate> get() = candidates.filter { it.status == CandidateStatus.VALID }
    val duplicateEntries: List<ImportCandidate> get() = candidates.filter { it.status == CandidateStatus.DUPLICATE }
    val unsupportedEntries: List<ImportCandidate> get() = candidates.filter { it.status == CandidateStatus.UNSUPPORTED }
    val invalidEntries: List<ImportCandidate> get() = candidates.filter { it.status == CandidateStatus.INVALID }
}

data class ImportResult(
    val importedCount: Int,
    val skippedDuplicatesCount: Int,
    val skippedUnsupportedCount: Int,
    val mode: ImportMode,
)

class ChtImportManager(
    private val cheatDao: CheatDao,
) {
    companion object {
        private val MASTER_CODE_REGEX =
            Regex("""\b(Master\s*Code|\(M\)|\[M\]|Enable\s*Code)\b""", RegexOption.IGNORE_CASE)
        private val NON_ALNUM_REGEX = Regex("[^0-9A-Za-z]")

        fun normalizeCode(code: String): String {
            return code.replace(NON_ALNUM_REGEX, "").uppercase()
        }

        fun formatEntryDescription(entry: ChtEntry): String? {
            val note = entry.extraFields["note"]?.trim()?.takeIf { it.isNotEmpty() }
            val author = entry.extraFields["author"]?.trim()?.takeIf { it.isNotEmpty() }
            return when {
                note != null && author != null -> "$note — by $author"
                note != null -> note
                author != null -> "by $author"
                else -> null
            }
        }

        fun filterImportableCandidates(
            preview: ImportPreview,
            mode: ImportMode,
            selectedCandidateIndices: Set<Int>? = null,
        ): List<ImportCandidate> {
            if (mode == ImportMode.MERGE) {
                return preview.candidates.filterIndexed { idx, candidate ->
                    candidate.status == CandidateStatus.VALID &&
                        (selectedCandidateIndices == null || idx in selectedCandidateIndices)
                }
            }
            val seen = mutableSetOf<String>()
            return preview.candidates.filterIndexed { idx, candidate ->
                val validStatus =
                    candidate.status == CandidateStatus.VALID ||
                        candidate.status == CandidateStatus.DUPLICATE
                validStatus &&
                    (selectedCandidateIndices == null || idx in selectedCandidateIndices) &&
                    seen.add(normalizeCode(candidate.code))
            }
        }
    }

    fun generatePreview(
        content: String,
        fileName: String,
        game: Game,
        existingCheats: List<Cheat>,
        preferredFormat: CheatEntryFormat? = null,
    ): ImportPreview {
        val effectiveFormat =
            preferredFormat ?: inferFormatForSystemAndFile(game.systemId, fileName, content)
        val chtFile = ChtParser.parse(content, effectiveFormat)
        return generatePreview(chtFile, fileName, game, existingCheats)
    }

    private fun inferFormatForSystemAndFile(
        systemId: String,
        fileName: String,
        content: String,
    ): CheatEntryFormat? {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when {
            systemId.equals(com.swordfish.lemuroid.lib.library.SystemID.PS2.dbname, ignoreCase = true) && ext == "pnach" ->
                CheatEntryFormat.PS2_PNACH
            (systemId.equals(com.swordfish.lemuroid.lib.library.SystemID.GAMECUBE.dbname, ignoreCase = true) ||
                systemId.equals(com.swordfish.lemuroid.lib.library.SystemID.WII.dbname, ignoreCase = true)) -> {
                when {
                    ext == "ini" || DolphinIniParser.looksLikeDolphinIni(content) -> CheatEntryFormat.DOLPHIN_INI
                    ext == "txt" -> CheatEntryFormat.DOLPHIN_WIIRD_TXT
                    else -> null
                }
            }
            systemId.equals(com.swordfish.lemuroid.lib.library.SystemID.NINTENDO_3DS.dbname, ignoreCase = true) && ext == "txt" ->
                CheatEntryFormat.N3DS_GATEWAY_TXT
            else -> null
        }
    }

    fun generatePreview(
        inputStream: InputStream,
        fileName: String,
        game: Game,
        existingCheats: List<Cheat>,
    ): ImportPreview {
        val chtFile = ChtParser.parse(inputStream)
        return generatePreview(chtFile, fileName, game, existingCheats)
    }

    fun generatePreview(
        chtFile: ChtFile,
        fileName: String,
        game: Game,
        existingCheats: List<Cheat>,
    ): ImportPreview {
        val isSystemSupported = CheatSupport.isSystemSupported(game.systemId)
        val existingNormalizedCodes = existingCheats.map { normalizeCode(it.code) }.toSet()
        val seenInFileNormalizedCodes = mutableSetOf<String>()

        val candidates =
            chtFile.entries.map { entry ->
                val title = entry.description.trim().ifEmpty { "Cheat ${entry.index}" }
                val formattedCode = CheatFormatter.normalizeEntryCode(game.systemId, entry.code)
                val isMaster = MASTER_CODE_REGEX.containsMatchIn(title)

                if (!isSystemSupported) {
                    return@map ImportCandidate(
                        entry = entry,
                        title = title,
                        code = formattedCode,
                        detectedType = null,
                        enabled = entry.enabled,
                        isMasterCode = isMaster,
                        status = CandidateStatus.UNSUPPORTED,
                        reason = "System '${game.systemId}' is not supported for cheats",
                    )
                }

                if (formattedCode.isEmpty() && (entry.handler == 1 || entry.extraFields.containsKey("address"))) {
                    return@map ImportCandidate(
                        entry = entry,
                        title = title,
                        code = formattedCode,
                        detectedType = null,
                        enabled = entry.enabled,
                        isMasterCode = isMaster,
                        status = CandidateStatus.UNSUPPORTED,
                        reason = "RetroArch RAM handler format is not supported",
                    )
                }

                if (formattedCode.isEmpty()) {
                    return@map ImportCandidate(
                        entry = entry,
                        title = title,
                        code = formattedCode,
                        detectedType = null,
                        enabled = entry.enabled,
                        isMasterCode = isMaster,
                        status = CandidateStatus.INVALID,
                        reason = "Cheat code is empty",
                    )
                }

                val normalized = normalizeCode(formattedCode)

                val hintedType =
                    entry.extraFields[EXTRA_CHEAT_TYPE_HINT]
                        ?.let { CheatType.findById(it) }
                        ?.takeIf { it.systemIds.contains(game.systemId.lowercase()) }
                val detectedType = hintedType ?: CheatValidator.detectType(game.systemId, formattedCode)
                if (detectedType == null) {
                    return@map ImportCandidate(
                        entry = entry,
                        title = title,
                        code = formattedCode,
                        detectedType = null,
                        enabled = entry.enabled,
                        isMasterCode = isMaster,
                        status = CandidateStatus.UNSUPPORTED,
                        reason = "Code format is not supported for ${game.systemId.uppercase()}",
                    )
                }

                val validation = CheatValidator.validate(detectedType, formattedCode, game.systemId)
                if (validation is ValidationResult.Invalid) {
                    return@map ImportCandidate(
                        entry = entry,
                        title = title,
                        code = formattedCode,
                        detectedType = detectedType,
                        enabled = entry.enabled,
                        isMasterCode = isMaster,
                        status = CandidateStatus.INVALID,
                        reason = validation.message,
                    )
                }

                if (existingNormalizedCodes.contains(normalized)) {
                    return@map ImportCandidate(
                        entry = entry,
                        title = title,
                        code = formattedCode,
                        detectedType = detectedType,
                        enabled = entry.enabled,
                        isMasterCode = isMaster,
                        status = CandidateStatus.DUPLICATE,
                        reason = "Already exists in current game cheats",
                    )
                }

                if (seenInFileNormalizedCodes.contains(normalized)) {
                    return@map ImportCandidate(
                        entry = entry,
                        title = title,
                        code = formattedCode,
                        detectedType = detectedType,
                        enabled = entry.enabled,
                        isMasterCode = isMaster,
                        status = CandidateStatus.DUPLICATE,
                        reason = "Duplicate entry within file",
                    )
                }

                seenInFileNormalizedCodes.add(normalized)

                ImportCandidate(
                    entry = entry,
                    title = title,
                    code = formattedCode,
                    detectedType = detectedType,
                    enabled = entry.enabled,
                    isMasterCode = isMaster,
                    status = CandidateStatus.VALID,
                )
            }

        return ImportPreview(
            fileName = fileName,
            systemId = game.systemId,
            totalEntries = chtFile.entries.size,
            candidates = candidates,
        )
    }

    suspend fun executeImport(
        game: Game,
        preview: ImportPreview,
        mode: ImportMode,
        selectedCandidateIndices: Set<Int>? = null,
    ): ImportResult {
        val toImport = filterImportableCandidates(preview, mode, selectedCandidateIndices)

        val existingCheats = cheatDao.getCheatsForGameSync(game.id)
        val startOrderIndex = if (mode == ImportMode.MERGE) existingCheats.size else 0

        val cheatEntities =
            toImport.mapIndexed { idx, candidate ->
                Cheat(
                    gameId = game.id,
                    title = candidate.title,
                    description = formatEntryDescription(candidate.entry),
                    systemId = game.systemId,
                    cheatType = candidate.detectedType?.id ?: "",
                    code = candidate.code,
                    enabled = candidate.enabled,
                    isMasterCode = candidate.isMasterCode,
                    orderIndex = startOrderIndex + idx,
                )
            }

        if (mode == ImportMode.REPLACE) {
            cheatDao.replaceCheatsForGame(game.id, cheatEntities)
        } else {
            cheatDao.insertCheats(cheatEntities)
        }

        val selectableCount =
            preview.candidates.withIndex().count { (idx, candidate) ->
                val importable =
                    candidate.status == CandidateStatus.VALID ||
                        (mode == ImportMode.REPLACE && candidate.status == CandidateStatus.DUPLICATE)
                importable && (selectedCandidateIndices == null || idx in selectedCandidateIndices)
            }
        val skippedDuplicates =
            (selectableCount - toImport.size +
                if (mode == ImportMode.MERGE) preview.duplicateEntries.size else 0)
                .coerceAtLeast(0)

        return ImportResult(
            importedCount = cheatEntities.size,
            skippedDuplicatesCount = skippedDuplicates,
            skippedUnsupportedCount = preview.unsupportedEntries.size + preview.invalidEntries.size,
            mode = mode,
        )
    }
}
