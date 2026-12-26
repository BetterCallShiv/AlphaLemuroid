package com.swordfish.lemuroid.app.shared.cheats

import android.content.Context
import com.swordfish.lemuroid.lib.cheats.CheatFormatter
import com.swordfish.lemuroid.lib.cheats.CheatSupport
import com.swordfish.lemuroid.lib.cheats.CheatType
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Cheat
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.libretrodroid.LibretroDroid
import com.swordfish.libretrodroid.RetroView
import timber.log.Timber
import java.lang.ref.WeakReference

object CheatManager {
    private const val PREF_PSP_INAPP_CHEATS_MANAGED_PREFIX = "pref_key_psp_inapp_cheats_managed_"
    private val PSP_LINE_PREFIX_REGEX = Regex("^_L\\s+", RegexOption.IGNORE_CASE)
    private val SATURN_LINE_REGEX = Regex("^[13D][0-9A-F]{7} [0-9A-F]{4}$")
    private val stateLock = Any()

    private var lastAppliedView: WeakReference<RetroView>? = null
    private var lastAppliedSignature: String? = null
    private var hasAppliedCheatsInSession: Boolean = false

    private fun isPspSystem(systemId: String?): Boolean =
        systemId != null && systemId.equals(SystemID.PSP.dbname, ignoreCase = true)

    private fun isStubRetroCheatCore(systemId: String?): Boolean =
        systemId != null && CheatSupport.isFileBackedSystem(systemId)

    private fun isPspInAppCheatsManaged(
        context: Context?,
        gameId: Int?,
    ): Boolean {
        if (context == null || gameId == null) return false
        return SharedPreferencesHelper.getSharedPreferences(context)
            .getBoolean("$PREF_PSP_INAPP_CHEATS_MANAGED_PREFIX$gameId", false)
    }

    private fun setPspInAppCheatsManaged(
        context: Context?,
        gameId: Int?,
        managed: Boolean,
    ) {
        if (context == null || gameId == null) return
        SharedPreferencesHelper.getSharedPreferences(context)
            .edit()
            .putBoolean("$PREF_PSP_INAPP_CHEATS_MANAGED_PREFIX$gameId", managed)
            .apply()
    }

    fun filterApplicableCheats(cheats: List<Cheat>): List<Cheat> =
        CheatSupport.filterApplicableCheats(cheats)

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

    private fun collectSaturnLines(
        systemId: String,
        applicable: List<Cheat>,
    ): List<Pair<Cheat, String>> {
        val always = mutableListOf<Pair<Cheat, String>>()
        val conditional = mutableListOf<Pair<Cheat, String>>()
        for (cheat in applicable) {
            val lines =
                CheatFormatter.formatLinesForCore(systemId, cheat.cheatType, cheat.code)
                    .filter { SATURN_LINE_REGEX.matches(it) }
            val firstCondition = lines.indexOfFirst { it.startsWith("D") }
            val alwaysCount = if (firstCondition == -1) lines.size else firstCondition
            lines.take(alwaysCount).mapTo(always) { cheat to it }
            lines.drop(alwaysCount).mapTo(conditional) { cheat to it }
        }
        return always + conditional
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
        if (systemId.equals(SystemID.SATURN.dbname, ignoreCase = true)) {
            return collectSaturnLines(systemId, applicable)
        }
        if (systemId.equals(SystemID.GAMECUBE.dbname, ignoreCase = true) ||
            systemId.equals(SystemID.WII.dbname, ignoreCase = true)
        ) {
            return applicable.mapNotNull { cheat ->
                if (cheat.cheatType == CheatType.DOLPHIN_PATCH.id) return@mapNotNull null
                val lines =
                    CheatFormatter.formatLinesForCore(systemId, cheat.cheatType, cheat.code)
                        .filter { it.isNotBlank() }
                if (lines.isNotEmpty()) cheat to lines.joinToString("+") else null
            }
        }
        if (isPspSystem(systemId)) {
            return applicable.mapNotNull { cheat ->
                val codeTokens =
                    CheatFormatter.formatLinesForCore(systemId, cheat.cheatType, cheat.code)
                        .map { line -> line.replaceFirst(PSP_LINE_PREFIX_REGEX, "").trim() }
                        .filter { it.isNotEmpty() }
                if (codeTokens.isNotEmpty()) cheat to codeTokens.joinToString(" ") else null
            }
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
        context: Context? = null,
        gameId: Int? = null,
    ) {
        if (retroGameView == null || isStubRetroCheatCore(systemId)) return

        val applicable = filterApplicableCheats(cheats)
        val linesToSend = collectLinesForCore(systemId, applicable)
        val isPsp = isPspSystem(systemId)

        val signature =
            linesToSend.joinToString("|") { (cheat, line) ->
                "${cheat.id}:${cheat.cheatType}:$line"
            }

        var prevView: WeakReference<RetroView>? = null
        var prevSignature: String? = null
        var prevManagedInSession = false

        synchronized(stateLock) {
            if (isPsp && linesToSend.isEmpty()) {
                val wasManaged = hasAppliedCheatsInSession || isPspInAppCheatsManaged(context, gameId)
                if (!wasManaged) {
                    lastAppliedView = WeakReference(retroGameView)
                    lastAppliedSignature = ""
                    return
                }
            }

            if (!force && lastAppliedView?.get() === retroGameView && lastAppliedSignature == signature) {
                Timber.d("Skipping redundant cheat apply ($systemId, count=${linesToSend.size})")
                return
            }

            prevView = lastAppliedView
            prevSignature = lastAppliedSignature
            prevManagedInSession = hasAppliedCheatsInSession

            lastAppliedView = WeakReference(retroGameView)
            lastAppliedSignature = signature
            if (isPsp) {
                val nowManaged = linesToSend.isNotEmpty()
                hasAppliedCheatsInSession = nowManaged
                setPspInAppCheatsManaged(context, gameId, nowManaged)
            }
        }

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
        }.onFailure { error ->
            synchronized(stateLock) {
                if (lastAppliedView?.get() === retroGameView && lastAppliedSignature == signature) {
                    lastAppliedView = prevView
                    lastAppliedSignature = prevSignature
                    hasAppliedCheatsInSession = prevManagedInSession
                }
            }
            Timber.w(error, "Cannot queue cheats on the game view")
        }
    }

    fun clearCheats(
        retroGameView: RetroView?,
        systemId: String? = null,
    ) {
        synchronized(stateLock) {
            if (retroGameView == null || lastAppliedView?.get() === retroGameView) {
                lastAppliedView = null
                lastAppliedSignature = null
                hasAppliedCheatsInSession = false
            }
        }
        if (retroGameView == null || isPspSystem(systemId) || isStubRetroCheatCore(systemId)) return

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
