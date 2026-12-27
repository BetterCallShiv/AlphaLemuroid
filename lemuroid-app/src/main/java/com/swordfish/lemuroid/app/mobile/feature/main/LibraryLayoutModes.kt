package com.swordfish.lemuroid.app.mobile.feature.main

import android.content.Context
import android.content.SharedPreferences
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.utils.settings.safeGetBoolean
import com.swordfish.lemuroid.app.utils.settings.safeGetString

enum class PlatformLayoutMode(val prefValue: String) {
    GRID("grid"),
    HORIZONTAL_CAROUSEL("horizontal_carousel"),
    VERTICAL_CAROUSEL("vertical_carousel"),
    ;

    val isCarousel: Boolean
        get() = this != GRID

    val carouselOrientation: CarouselOrientation?
        get() =
            when (this) {
                GRID -> null
                HORIZONTAL_CAROUSEL -> CarouselOrientation.HORIZONTAL
                VERTICAL_CAROUSEL -> CarouselOrientation.VERTICAL
            }

    companion object {
        fun parse(raw: String?): PlatformLayoutMode =
            entries.firstOrNull { it.prefValue == raw } ?: GRID
    }
}

enum class PlatformGamesLayoutMode(val prefValue: String) {
    GRID("grid"),
    LIST("list"),
    HORIZONTAL_CAROUSEL("horizontal_carousel"),
    VERTICAL_CAROUSEL("vertical_carousel"),
    ;

    val isCarousel: Boolean
        get() = this == HORIZONTAL_CAROUSEL || this == VERTICAL_CAROUSEL

    val carouselOrientation: CarouselOrientation?
        get() =
            when (this) {
                GRID, LIST -> null
                HORIZONTAL_CAROUSEL -> CarouselOrientation.HORIZONTAL
                VERTICAL_CAROUSEL -> CarouselOrientation.VERTICAL
            }

    companion object {
        fun parse(raw: String?): PlatformGamesLayoutMode =
            entries.firstOrNull { it.prefValue == raw } ?: GRID
    }
}

class PlatformGamesLayouts(
    private val defaultMode: PlatformGamesLayoutMode,
    private val ownModes: Map<String, PlatformGamesLayoutMode>,
) {
    fun modeOf(platformId: String?): PlatformGamesLayoutMode = ownModes[platformId] ?: defaultMode

    fun hasOwnMode(platformId: String?): Boolean = ownModes.containsKey(platformId)

    companion object {
        fun parseOwnModes(raw: String): Map<String, PlatformGamesLayoutMode> =
            raw.split(';').mapNotNull { entry ->
                val mode = PlatformGamesLayoutMode.entries.firstOrNull { it.prefValue == entry.substringAfter('=', "") }
                mode?.let { entry.substringBefore('=') to it }
            }.toMap()

        fun formatOwnModes(ownModes: Map<String, PlatformGamesLayoutMode>): String =
            ownModes.entries.joinToString(";") { (platformId, mode) -> "$platformId=${mode.prefValue}" }
    }
}

enum class CarouselOrientation {
    HORIZONTAL,
    VERTICAL,
}

enum class CarouselCoverSize(val prefValue: String, val scale: Float) {
    SMALL("small", 0.75f),
    MEDIUM("medium", 1f),
    LARGE("large", 4f / 3f),
    ;

    companion object {
        fun parse(raw: String?): CarouselCoverSize =
            entries.firstOrNull { it.prefValue == raw } ?: MEDIUM
    }
}

object LibraryLayoutMigration {
    fun resolvePlatformLayout(
        explicitRaw: String?,
        legacyCarouselEnabled: Boolean,
    ): PlatformLayoutMode {
        if (!explicitRaw.isNullOrBlank()) {
            return PlatformLayoutMode.parse(explicitRaw)
        }
        return if (legacyCarouselEnabled) {
            PlatformLayoutMode.HORIZONTAL_CAROUSEL
        } else {
            PlatformLayoutMode.GRID
        }
    }

    fun resolvePlatformGamesLayout(
        explicitRaw: String?,
        legacyCarouselEnabled: Boolean,
        legacyGameViewMode: String?,
    ): PlatformGamesLayoutMode {
        if (!explicitRaw.isNullOrBlank()) {
            return PlatformGamesLayoutMode.parse(explicitRaw)
        }
        return when {
            legacyCarouselEnabled -> PlatformGamesLayoutMode.HORIZONTAL_CAROUSEL
            legacyGameViewMode.equals("LIST", ignoreCase = true) -> PlatformGamesLayoutMode.LIST
            else -> PlatformGamesLayoutMode.GRID
        }
    }

    fun ensureMigrated(
        context: Context,
        prefs: SharedPreferences,
    ) {
        val platformKey = context.getString(R.string.pref_key_platform_layout_mode)
        val gamesKey = context.getString(R.string.pref_key_platform_games_layout_mode)
        val needsPlatform = !prefs.contains(platformKey)
        val needsGames = !prefs.contains(gamesKey)
        if (!needsPlatform && !needsGames) return

        val legacyCarouselKey = context.getString(R.string.pref_key_carousel_view)
        val legacyCarouselEnabled = prefs.safeGetBoolean(legacyCarouselKey, false)
        val legacyViewKey = context.getString(R.string.pref_key_game_view_mode)
        val legacyViewMode =
            if (prefs.contains(legacyViewKey)) {
                prefs.safeGetString(legacyViewKey, null)
            } else {
                null
            }

        prefs.edit().apply {
            if (needsPlatform) {
                putString(
                    platformKey,
                    resolvePlatformLayout(null, legacyCarouselEnabled).prefValue,
                )
            }
            if (needsGames) {
                putString(
                    gamesKey,
                    resolvePlatformGamesLayout(null, legacyCarouselEnabled, legacyViewMode).prefValue,
                )
            }
        }.apply()
    }
}
