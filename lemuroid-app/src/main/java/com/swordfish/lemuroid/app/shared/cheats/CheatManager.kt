package com.swordfish.lemuroid.app.shared.cheats

import com.swordfish.lemuroid.lib.cheats.CheatFormatter
import com.swordfish.lemuroid.lib.cheats.CheatType
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Cheat
import com.swordfish.libretrodroid.LibretroDroid
import com.swordfish.libretrodroid.RetroView
import timber.log.Timber
import java.lang.ref.WeakReference

object CheatManager {
    @Volatile
    private var lastAppliedView: WeakReference<RetroView>? = null

    @Volatile
    private var lastAppliedSignature: String? = null

    fun filterApplicableCheats(cheats: List<Cheat>): List<Cheat> {
        val enabledCheats = cheats.filter { it.enabled }
        val enabledMasterCodeIds = enabledCheats.filter { it.isMasterCode }.map { it.id }.toSet()

        val validCheats =
            enabledCheats.filter { cheat ->
                if (cheat.isMasterCode) {
                    true
                } else if (cheat.masterCodeId != null) {
                    enabledMasterCodeIds.contains(cheat.masterCodeId)
                } else {
                    true
                }
            }

        return validCheats.sortedWith(
            compareByDescending<Cheat> { it.isMasterCode }
                .thenBy { it.orderIndex }
                .thenBy { it.id },
        )
    }

    private fun collectPairedBlockLines(
        systemId: String,
        applicable: List<Cheat>,
        compactLength: Int,
        separator: String,
        rejectZeroPrefix: Boolean = false,
    ): List<Pair<Cheat, String>> {
        return applicable.mapNotNull { cheat ->
            val validLines =
                CheatFormatter.formatLinesForCore(systemId, cheat.cheatType, cheat.code)
                    .filter { line ->
                        val compact = line.replace(" ", "").uppercase()
                        compact.length == compactLength &&
                            compact.all { it in '0'..'9' || it in 'A'..'F' } &&
                            (!rejectZeroPrefix || compact[0] != '0')
                    }
            if (validLines.isNotEmpty()) cheat to validLines.joinToString(separator) else null
        }
    }

    internal fun collectLinesForCore(
        systemId: String,
        applicable: List<Cheat>,
    ): List<Pair<Cheat, String>> {
        if (systemId.equals(SystemID.PSX.dbname, ignoreCase = true) ||
            systemId.equals(SystemID.N64.dbname, ignoreCase = true)
        ) {
            return collectPairedBlockLines(
                systemId = systemId,
                applicable = applicable,
                compactLength = 12,
                separator = "\n",
                rejectZeroPrefix = systemId.equals(SystemID.PSX.dbname, ignoreCase = true),
            )
        }
        if (systemId.equals(SystemID.NDS.dbname, ignoreCase = true)) {
            return collectPairedBlockLines(
                systemId = systemId,
                applicable = applicable,
                compactLength = 16,
                separator = " ",
            )
        }
        if (!systemId.equals(SystemID.GBA.dbname, ignoreCase = true)) {
            return applicable.flatMap { cheat ->
                CheatFormatter.formatLinesForCore(systemId, cheat.cheatType, cheat.code)
                    .filter { it.isNotEmpty() }
                    .map { line -> cheat to line }
            }
        }

        var hasCbSeed = false
        var hasArSeed = false
        val result = ArrayList<Pair<Cheat, String>>()

        for (cheat in applicable) {
            val formattedLines = CheatFormatter.formatLinesForCore(systemId, cheat.cheatType, cheat.code)
            for (line in formattedLines) {
                if (line.isEmpty()) continue
                val compact = line.replace(" ", "").uppercase()

                val isCbSeed =
                    cheat.cheatType == CheatType.GBA_CODEBREAKER.id &&
                        compact.length == 12 &&
                        compact.startsWith("9")
                if (isCbSeed) {
                    hasCbSeed = true
                    result.add(cheat to line)
                    continue
                }

                val isArSeed = compact.length == 16 && compact.startsWith("DEADFACE")
                if (isArSeed) {
                    hasArSeed = true
                    result.add(cheat to line)
                    continue
                }

                val isUnencryptedCbHookOrId =
                    !hasCbSeed && compact.length == 12 && (compact.startsWith("0000") || compact.startsWith("1"))
                val isUnencryptedArHook =
                    !hasArSeed && compact.length == 16 && compact.startsWith("C4")
                if (isUnencryptedCbHookOrId || isUnencryptedArHook) {
                    Timber.i("Skipping GBA ROM hook/ID code line for mGBA compatibility: $line")
                    continue
                }

                result.add(cheat to line)
            }
        }
        return result
    }

    fun applyCheats(
        retroGameView: RetroView?,
        systemId: String,
        cheats: List<Cheat>,
        force: Boolean = false,
    ) {
        if (retroGameView == null) return

        val applicable = filterApplicableCheats(cheats)
        val linesToSend = collectLinesForCore(systemId, applicable)

        val signature =
            linesToSend.joinToString("|") { (cheat, line) ->
                "${cheat.id}:${cheat.cheatType}:$line"
            }

        if (!force && lastAppliedView?.get() === retroGameView && lastAppliedSignature == signature) {
            Timber.d("Skipping redundant cheat apply ($systemId, count=${linesToSend.size})")
            return
        }

        lastAppliedView = WeakReference(retroGameView)
        lastAppliedSignature = signature

        runCatching {
            retroGameView.queueRenderEvent {
                try {
                    LibretroDroid.resetCheat()
                    Timber.i("Applying ${applicable.size} cheats (${linesToSend.size} lines) for system $systemId")
                    for ((globalIndex, pair) in linesToSend.withIndex()) {
                        val (cheat, codeLine) = pair
                        Timber.d(
                            "retro_cheat_set index=$globalIndex master=${cheat.isMasterCode} " +
                                "type=${cheat.cheatType} code=$codeLine",
                        )
                        LibretroDroid.setCheat(globalIndex, true, codeLine)
                    }
                    Timber.i("Total retro_cheat_set calls: ${linesToSend.size}")
                } catch (e: Throwable) {
                    Timber.e(e, "Error applying cheats to core")
                }
            }
        }.onFailure { Timber.w(it, "Cannot queue cheats on the game view") }
    }

    fun clearCheats(retroGameView: RetroView?) {
        lastAppliedView = null
        lastAppliedSignature = null
        if (retroGameView == null) return

        runCatching {
            retroGameView.queueRenderEvent {
                try {
                    Timber.i("Clearing all cheats from core")
                    LibretroDroid.resetCheat()
                } catch (e: Throwable) {
                    Timber.e(e, "Error clearing cheats from core")
                }
            }
        }.onFailure { Timber.w(it, "Cannot queue cheat reset on the game view") }
    }
}
