package com.swordfish.lemuroid.app.shared.coreoptions

import android.content.Context
import com.swordfish.lemuroid.app.shared.retroachievements.RetroAchievementsPreferences
import com.swordfish.lemuroid.lib.library.CoreID
import timber.log.Timber

object HardcoreOptions {
    private const val PS2_CPU_CLOCK = "armsx2_ee_cycle_rate"
    private const val PS2_CPU_CYCLE_SKIP = "armsx2_ee_cycle_skip"
    private const val PS2_CHEATS = "armsx2_cheats"
    private const val DOLPHIN_CHEATS_ENABLED = "dolphin_cheats_enabled"
    private const val DOLPHIN_CHEATS_IMPORT = "dolphin_cheats_import"
    private const val FULL_CLOCK_PERCENT = 100

    private val OPTIONS =
        mapOf(
            CoreID.ARMSX2 to setOf(PS2_CPU_CLOCK, PS2_CPU_CYCLE_SKIP, PS2_CHEATS),
            CoreID.DOLPHIN to setOf(DOLPHIN_CHEATS_ENABLED, DOLPHIN_CHEATS_IMPORT),
        )

    fun lockedKeys(
        context: Context,
        coreId: CoreID,
    ): Set<String> {
        val keys = OPTIONS[coreId] ?: return emptySet()
        val preferences = RetroAchievementsPreferences(context)
        return if (preferences.enabled && preferences.hardcore) keys else emptySet()
    }

    fun allowedValue(
        key: String,
        value: String,
    ): String {
        val allowed =
            when (key) {
                PS2_CPU_CLOCK -> {
                    val percent = value.removeSuffix("%").toIntOrNull() ?: 0
                    if (percent < FULL_CLOCK_PERCENT) "$FULL_CLOCK_PERCENT%" else value
                }
                PS2_CPU_CYCLE_SKIP, PS2_CHEATS, DOLPHIN_CHEATS_ENABLED, DOLPHIN_CHEATS_IMPORT -> "disabled"
                else -> value
            }
        if (allowed != value) {
            Timber.i("Hardcore Mode overrode core option %s: %s -> %s", key, value, allowed)
        }
        return allowed
    }
}
