package com.swordfish.lemuroid.app.mobile.feature.settings

import android.content.Context
import android.content.SharedPreferences
import com.fredporciuncula.flow.preferences.FlowSharedPreferences
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.main.CarouselCoverSize
import com.swordfish.lemuroid.app.mobile.feature.main.LibraryLayoutMigration
import com.swordfish.lemuroid.app.mobile.feature.main.PlatformGamesLayoutMode
import com.swordfish.lemuroid.app.mobile.feature.main.PlatformGamesLayouts
import com.swordfish.lemuroid.app.mobile.feature.main.PlatformLayoutMode
import com.swordfish.lemuroid.app.mobile.feature.main.UiFullscreenMode
import com.swordfish.lemuroid.app.mobile.shared.controller.ControllerScrollStickMode
import com.swordfish.lemuroid.app.shared.settings.GameSpeed
import com.swordfish.lemuroid.app.utils.settings.safeGetBoolean
import com.swordfish.lemuroid.app.utils.settings.safeGetString
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.app.shared.covers.GameIcons
import com.swordfish.lemuroid.app.shared.settings.GameProfileConfig
import com.swordfish.lemuroid.app.shared.settings.HDModeQuality
import com.swordfish.lemuroid.app.shared.settings.OverscanCropConfig
import com.swordfish.lemuroid.app.shared.settings.SettingsScope
import com.swordfish.lemuroid.common.math.Fraction
import com.swordfish.lemuroid.lib.scraper.MediaQuality
import com.swordfish.lemuroid.lib.scraper.MediaQualityConfig
import com.swordfish.lemuroid.lib.scraper.ScreenScraperClient
import com.swordfish.lemuroid.lib.storage.cache.CacheCleaner
import com.swordfish.touchinput.radial.HudVisualStyle
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

class SettingsManager(private val context: Context, sharedPreferences: Lazy<SharedPreferences>) {
    private val sharedPreferences by lazy { FlowSharedPreferences(sharedPreferences.get()) }

    private fun getString(resId: Int) = context.getString(resId)

    suspend fun autoSave() = booleanPreference(R.string.pref_key_autosave, true)

    suspend fun hapticFeedbackMode() = stringPreference(R.string.pref_key_haptic_feedback_mode, "press")

    fun touchHudStyleFlow(): Flow<HudVisualStyle> =
        sharedPreferences.getString(getString(R.string.pref_key_touch_hud_style), "default")
            .asFlow()
            .map { HudVisualStyle.parse(it) }

    fun setTouchHudStyle(style: HudVisualStyle) {
        val raw =
            when (style) {
                HudVisualStyle.DEFAULT -> "default"
                HudVisualStyle.OUTLINE -> "outline"
                HudVisualStyle.GLASS -> "glass"
                HudVisualStyle.FLAT -> "flat"
            }
        sharedPreferences.getString(getString(R.string.pref_key_touch_hud_style), "default").set(raw)
    }

    suspend fun lowLatencyAudio() = booleanPreference(R.string.pref_key_low_latency_audio, true)

    suspend fun lowLatencyVideo() = booleanPreference(R.string.pref_key_low_latency_video, false)

    suspend fun screenFilter() =
        stringPreference(
            R.string.pref_key_shader_filter,
            context.resources.getStringArray(R.array.pref_key_shader_filter_values).first(),
        )

    suspend fun motionBlurMixFrames() = booleanPreference(R.string.pref_key_motion_blur_mix_frames, false)

    suspend fun casSharpening() = booleanPreference(R.string.pref_key_cas_sharpening, false)

    suspend fun showFpsCounter() = booleanPreference(R.string.pref_key_show_fps, false)

    suspend fun hdMode() = booleanPreference(R.string.pref_key_hd_mode, false)

    suspend fun viewportAlignment() = stringPreference(R.string.pref_key_viewport_alignment, "center")

    fun viewportAlignmentFlow(): Flow<String> =
        sharedPreferences.getString(getString(R.string.pref_key_viewport_alignment), "center").asFlow()

    suspend fun aspectRatioMode() = stringPreference(R.string.pref_key_aspect_ratio_mode, "original")

    fun aspectRatioModeFlow(): Flow<String> =
        sharedPreferences.getString(getString(R.string.pref_key_aspect_ratio_mode), "original").asFlow()

    suspend fun overscanCrop(
        gameId: Int,
        systemId: String,
    ): OverscanCropConfig =
        withContext(Dispatchers.IO) {
            val prefs = SharedPreferencesHelper.getSharedPreferences(context)
            OverscanCropConfig.resolve(prefs, gameId, systemId)
        }

    suspend fun avoidDisplayCutout() = booleanPreference(R.string.pref_key_avoid_display_cutout, true)

    fun avoidDisplayCutoutFlow(): Flow<Boolean> =
        sharedPreferences.getBoolean(getString(R.string.pref_key_avoid_display_cutout), true).asFlow()

    fun isAvoidDisplayCutoutNow(): Boolean =
        SharedPreferencesHelper.getSharedPreferences(context)
            .safeGetBoolean(getString(R.string.pref_key_avoid_display_cutout), true)

    fun screenRotationFlow(): Flow<String> =
        sharedPreferences.getString(
            getString(R.string.pref_key_screen_rotation),
            GameProfileConfig.SCREEN_ROTATION_AUTO,
        ).asFlow()

    suspend fun hideScreenshotButton() = booleanPreference(R.string.pref_key_hide_screenshot_button, false)

    fun hideScreenshotButtonFlow(): Flow<Boolean> =
        sharedPreferences.getBoolean(getString(R.string.pref_key_hide_screenshot_button), false).asFlow()

    fun beanLrButtonsFlow(): Flow<Boolean> =
        sharedPreferences.getBoolean(getString(R.string.pref_key_bean_lr_buttons), false).asFlow()

    fun psxLeftJoystickFlow(): Flow<Boolean> =
        sharedPreferences.getBoolean(getString(R.string.pref_key_psx_left_joystick), false).asFlow()

    fun swapThreeDsDpadJoystickFlow(): Flow<Boolean> =
        sharedPreferences.getBoolean(getString(R.string.pref_key_swap_3ds_dpad_joystick), false).asFlow()

    suspend fun appTheme() = stringPreference(R.string.pref_key_app_theme, "auto")

    fun appThemeFlow(): Flow<String> =
        sharedPreferences.getString(getString(R.string.pref_key_app_theme), "auto").asFlow()

    suspend fun amoledBlack() = booleanPreference(R.string.pref_key_amoled_black, false)

    fun amoledBlackFlow(): Flow<Boolean> =
        sharedPreferences.getBoolean(getString(R.string.pref_key_amoled_black), false).asFlow()

    fun isAmoledBlackNow(): Boolean =
        SharedPreferencesHelper.getSharedPreferences(context)
            .safeGetBoolean(getString(R.string.pref_key_amoled_black), false)

    suspend fun fastForwardSpeed(): Int =
        withContext(Dispatchers.IO) {
            val key = getString(R.string.pref_key_fast_forward_speed)
            val asInt = runCatching { sharedPreferences.getInt(key, 2).get() }.getOrNull()
            if (asInt != null) return@withContext GameSpeed.normalize(asInt)
            val asStr = runCatching { sharedPreferences.getString(key, "2").get() }.getOrNull()
            GameSpeed.normalize(asStr?.toIntOrNull() ?: GameSpeed.DEFAULT)
        }

    suspend fun rewindEnabled(): Boolean = booleanPreference(R.string.pref_key_rewind_enabled, false)

    fun rewindEnabledFlow(): Flow<Boolean> =
        sharedPreferences.getBoolean(getString(R.string.pref_key_rewind_enabled), false).asFlow()

    fun setRewindEnabled(enabled: Boolean) {
        sharedPreferences.getBoolean(getString(R.string.pref_key_rewind_enabled), false).set(enabled)
    }

    suspend fun rewindMode(): String = stringPreference(R.string.pref_key_rewind_mode, "hold")

    fun setRewindMode(mode: String) {
        sharedPreferences.getString(getString(R.string.pref_key_rewind_mode), "hold").set(mode)
    }

    suspend fun rewindSpeed(): Int =
        withContext(Dispatchers.IO) {
            val key = getString(R.string.pref_key_rewind_speed)
            val asStr = runCatching { sharedPreferences.getString(key, "1").get() }.getOrNull()
            val strVal = asStr?.toIntOrNull()
            if (strVal != null) return@withContext strVal.coerceIn(1, 3)
            val asInt = runCatching { sharedPreferences.getInt(key, 1).get() }.getOrNull()
            (asInt ?: 1).coerceIn(1, 3)
        }

    fun setRewindSpeed(speed: Int) {
        sharedPreferences.getString(getString(R.string.pref_key_rewind_speed), "1")
            .set(speed.coerceIn(1, 3).toString())
    }

    suspend fun rewindBufferMb(): Int =
        withContext(Dispatchers.IO) {
            val key = getString(R.string.pref_key_rewind_buffer_mb)
            val asStr = runCatching { sharedPreferences.getString(key, "64").get() }.getOrNull()
            val strVal = asStr?.toIntOrNull()
            if (strVal != null) return@withContext strVal.coerceIn(32, 256)
            val asInt = runCatching { sharedPreferences.getInt(key, 64).get() }.getOrNull()
            (asInt ?: 64).coerceIn(32, 256)
        }

    suspend fun hdModeQuality() = HDModeQuality.parse(intPreference(R.string.pref_key_hd_mode_quality, 2))

    suspend fun tiltSensitivity() = floatPreference(R.string.pref_key_tilt_sensitivity_index, 10, 6)

    suspend fun autoSaveSync() = booleanPreference(R.string.pref_key_save_sync_auto, false)

    suspend fun syncSaves() = booleanPreference(R.string.pref_key_save_sync_enable, true)

    suspend fun syncStatesCores() = stringSetPreference(R.string.pref_key_save_sync_cores, setOf())

    suspend fun enableRumble() = booleanPreference(R.string.pref_key_enable_rumble, false)

    suspend fun enableDeviceRumble() = booleanPreference(R.string.pref_key_enable_device_rumble, false)

    suspend fun enableImmersiveMode() = booleanPreference(R.string.pref_key_enable_immersive_mode, false)

    suspend fun cacheSizeBytes() =
        stringPreference(
            R.string.pref_key_max_cache_size,
            CacheCleaner.getDefaultCacheLimit().toString(),
        )

    suspend fun allowDirectGameLoad() = booleanPreference(R.string.pref_key_allow_direct_game_load, true)

    suspend fun directPlayOnTap() = booleanPreference(R.string.pref_key_direct_play_on_tap, false)

    fun directPlayOnTapFlow() = sharedPreferences.getBoolean(getString(R.string.pref_key_direct_play_on_tap), false).asFlow()

    fun gridQuickPlayFlow() = sharedPreferences.getBoolean(getString(R.string.pref_key_grid_quick_play), false).asFlow()

    fun autoplayVideoPreviewFlow() =
        sharedPreferences.getBoolean(getString(R.string.pref_key_autoplay_video_preview), false).asFlow()

    fun uiLaunchAnimationsFlow() =
        sharedPreferences.getBoolean(getString(R.string.pref_key_ui_launch_animations), false).asFlow()

    fun preferredIconSystemsFlow(): Flow<Set<String>> =
        callbackFlow {
            val prefs = SharedPreferencesHelper.getSharedPreferences(context)
            GameIcons.ensureMigrated(context, prefs)
            val gameIconsKey = getString(R.string.pref_key_game_icons)
            val nintendoKey = getString(R.string.pref_key_nintendo_game_icons)
            val javaKey = getString(R.string.pref_key_java_game_icons)
            val emitCurrent = { trySend(GameIcons.getPreferredSystems(context)) }
            emitCurrent()
            val listener =
                SharedPreferences.OnSharedPreferenceChangeListener { _, changedKey ->
                    if (changedKey == null ||
                        changedKey == gameIconsKey ||
                        changedKey == nintendoKey ||
                        changedKey == javaKey
                    ) {
                        emitCurrent()
                    }
                }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }

    fun controllerScrollStickFlow(): Flow<ControllerScrollStickMode> =
        sharedPreferences.getString(
            getString(R.string.pref_key_controller_scroll_stick),
            ControllerScrollStickMode.RIGHT.prefValue,
        ).asFlow()
            .map { ControllerScrollStickMode.fromPreference(it) }

    fun ensureLayoutModesMigrated() {
        LibraryLayoutMigration.ensureMigrated(
            context = context,
            prefs = SharedPreferencesHelper.getSharedPreferences(context),
        )
    }

    fun platformLayoutModeFlow(): Flow<PlatformLayoutMode> {
        ensureLayoutModesMigrated()
        return sharedPreferences.getString(
            getString(R.string.pref_key_platform_layout_mode),
            PlatformLayoutMode.GRID.prefValue,
        ).asFlow()
            .map { PlatformLayoutMode.parse(it) }
    }

    fun setPlatformLayoutMode(mode: PlatformLayoutMode) {
        ensureLayoutModesMigrated()
        sharedPreferences.getString(
            getString(R.string.pref_key_platform_layout_mode),
            PlatformLayoutMode.GRID.prefValue,
        ).set(mode.prefValue)
    }

    fun platformLayoutModeNow(): PlatformLayoutMode {
        ensureLayoutModesMigrated()
        return PlatformLayoutMode.parse(
            SharedPreferencesHelper.getSharedPreferences(context)
                .safeGetString(getString(R.string.pref_key_platform_layout_mode), PlatformLayoutMode.GRID.prefValue),
        )
    }

    private fun defaultPlatformGamesLayoutPreference() =
        sharedPreferences.getString(
            getString(R.string.pref_key_platform_games_layout_mode),
            PlatformGamesLayoutMode.GRID.prefValue,
        )

    private fun ownPlatformGamesLayoutsPreference() =
        sharedPreferences.getString(getString(R.string.pref_key_platform_games_own_layout_modes), "")

    fun platformGamesLayoutsFlow(): Flow<PlatformGamesLayouts> {
        ensureLayoutModesMigrated()
        return combine(
            defaultPlatformGamesLayoutPreference().asFlow(),
            ownPlatformGamesLayoutsPreference().asFlow(),
            ::parsePlatformGamesLayouts,
        )
    }

    fun platformGamesLayoutsNow(): PlatformGamesLayouts {
        ensureLayoutModesMigrated()
        return parsePlatformGamesLayouts(
            defaultPlatformGamesLayoutPreference().get(),
            ownPlatformGamesLayoutsPreference().get(),
        )
    }

    private fun parsePlatformGamesLayouts(
        defaultMode: String,
        ownModes: String,
    ) = PlatformGamesLayouts(PlatformGamesLayoutMode.parse(defaultMode), PlatformGamesLayouts.parseOwnModes(ownModes))

    fun setPlatformGamesLayoutMode(
        platformId: String,
        mode: PlatformGamesLayoutMode?,
    ) {
        val preference = ownPlatformGamesLayoutsPreference()
        val otherModes = PlatformGamesLayouts.parseOwnModes(preference.get()) - platformId
        val ownModes = if (mode != null) otherModes + (platformId to mode) else otherModes
        preference.set(PlatformGamesLayouts.formatOwnModes(ownModes))
    }

    private fun carouselCoverSizePreference() =
        sharedPreferences.getString(
            getString(R.string.pref_key_carousel_cover_size),
            CarouselCoverSize.MEDIUM.prefValue,
        )

    fun carouselCoverSizeFlow(): Flow<CarouselCoverSize> =
        carouselCoverSizePreference().asFlow().map { CarouselCoverSize.parse(it) }

    fun carouselCoverSizeNow(): CarouselCoverSize = CarouselCoverSize.parse(carouselCoverSizePreference().get())

    fun amoledSystemTrayFlow(): Flow<Boolean> =
        callbackFlow {
            val prefs = SharedPreferencesHelper.getSharedPreferences(context)
            val trayKey = getString(R.string.pref_key_amoled_system_tray)
            val amoledKey = getString(R.string.pref_key_amoled_black)
            val listener =
                SharedPreferences.OnSharedPreferenceChangeListener { _, changedKey ->
                    if (changedKey == null || changedKey == trayKey || changedKey == amoledKey) {
                        trySend(isAmoledSystemTrayNow())
                    }
                }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            trySend(isAmoledSystemTrayNow())
            awaitClose {
                prefs.unregisterOnSharedPreferenceChangeListener(listener)
            }
        }

    fun isAmoledSystemTrayNow(): Boolean =
        SharedPreferencesHelper.getSharedPreferences(context)
            .safeGetBoolean(getString(R.string.pref_key_amoled_system_tray), isAmoledBlackNow())

    suspend fun screenScraperUser() = stringPreference(R.string.pref_key_screenscraper_user, "")

    suspend fun screenScraperPassword() = stringPreference(R.string.pref_key_screenscraper_password, "")

    suspend fun screenScraperThreads(): Int =
        stringPreference(
            R.string.pref_key_screenscraper_threads,
            ScreenScraperClient.DEFAULT_API_THREADS.toString(),
        ).trim().toIntOrNull()?.coerceIn(
            ScreenScraperClient.MIN_USER_API_THREADS,
            ScreenScraperClient.MAX_USER_API_THREADS,
        ) ?: ScreenScraperClient.DEFAULT_API_THREADS

    suspend fun screenScraperDevId() = stringPreference(R.string.pref_key_screenscraper_devid, "")

    suspend fun screenScraperDevPassword() = stringPreference(R.string.pref_key_screenscraper_devpassword, "")

    suspend fun screenScraperBoxArtFormat() = stringPreference(R.string.pref_key_screenscraper_box_art_format, "2D")

    private suspend fun readMediaQuality(keyResId: Int): MediaQuality =
        MediaQuality.fromPreference(stringPreference(keyResId, MediaQuality.DEFAULT.prefValue))

    private suspend fun readMediaQualityPercent(keyResId: Int): Int =
        MediaQuality.clampPercent(intPreference(keyResId, MediaQuality.DEFAULT_ADVANCED_PERCENT))

    suspend fun mediaQualityConfig(): MediaQualityConfig =
        MediaQualityConfig(
            boxArt = readMediaQuality(R.string.pref_key_box_art_quality),
            banner = readMediaQuality(R.string.pref_key_banner_quality),
            logo = readMediaQuality(R.string.pref_key_logo_quality),
            screenshots = readMediaQuality(R.string.pref_key_screenshot_quality),
            titles = readMediaQuality(R.string.pref_key_title_screen_quality),
            fanart = readMediaQuality(R.string.pref_key_fanart_quality),
            video = readMediaQuality(R.string.pref_key_video_quality),
            advancedEnabled = booleanPreference(R.string.pref_key_media_quality_advanced_enabled, false),
            advancedDownscaleResolution = booleanPreference(R.string.pref_key_media_quality_advanced_downscale, false),
            advancedVideoRaw = booleanPreference(R.string.pref_key_video_quality_advanced_raw, false),
            boxArtPercent = readMediaQualityPercent(R.string.pref_key_box_art_quality_percent),
            bannerPercent = readMediaQualityPercent(R.string.pref_key_banner_quality_percent),
            logoPercent = readMediaQualityPercent(R.string.pref_key_logo_quality_percent),
            screenshotsPercent = readMediaQualityPercent(R.string.pref_key_screenshot_quality_percent),
            titlesPercent = readMediaQualityPercent(R.string.pref_key_title_screen_quality_percent),
            fanartPercent = readMediaQualityPercent(R.string.pref_key_fanart_quality_percent),
        )

    fun scraperModeFlow(): Flow<String> =
        sharedPreferences.getString(getString(R.string.pref_key_scraper_mode), SCRAPER_MODE_AUTOMATIC).asFlow()

    suspend fun scraperMode(): String =
        stringPreference(R.string.pref_key_scraper_mode, SCRAPER_MODE_AUTOMATIC)

    suspend fun scraperPriority() = stringPreference(R.string.pref_key_scraper_priority, "MIXED")

    fun enableGameManualsFlow(): Flow<Boolean> =
        sharedPreferences.getBoolean(getString(R.string.pref_key_enable_game_manuals), true).asFlow()

    suspend fun enableGameManuals(): Boolean = booleanPreference(R.string.pref_key_enable_game_manuals, true)

    fun autoCheckUpdatesFlow(): Flow<Boolean> =
        sharedPreferences.getBoolean(getString(R.string.pref_key_auto_check_updates), true).asFlow()

    suspend fun autoCheckUpdates(): Boolean = booleanPreference(R.string.pref_key_auto_check_updates, true)

    suspend fun autoCheckCoreUpdates(): Boolean = booleanPreference(R.string.pref_key_auto_check_core_updates, false)

    fun manualLanguageFlow(): Flow<String> =
        sharedPreferences.getString(getString(R.string.pref_key_manual_language), "auto_en").asFlow()

    suspend fun manualLanguage(): String = stringPreference(R.string.pref_key_manual_language, "auto_en")

    suspend fun screenScraperMediaSources(): Set<String> =
        withContext(Dispatchers.IO) {
            val key = getString(R.string.pref_key_screenscraper_media_sources)
            val strVal = runCatching { sharedPreferences.getString(key, "__UNSET__").get() }.getOrNull()
            if (strVal != null && strVal != "__UNSET__") {
                return@withContext if (strVal.isEmpty() || strVal == "__NONE__") {
                    emptySet()
                } else {
                    strVal.split(",").filter { it.isNotBlank() }.toSet()
                }
            }
            val setVal = runCatching { sharedPreferences.getStringSet(key, emptySet()).get() }.getOrNull()
            setVal ?: emptySet()
        }

    fun gameSortOrderFlow(): kotlinx.coroutines.flow.Flow<String> =
        sharedPreferences.getString(getString(R.string.pref_key_game_sort_order), "NAME_ASC").asFlow()

    fun setGameSortOrder(sortOrder: String) {
        sharedPreferences.getString(getString(R.string.pref_key_game_sort_order), "NAME_ASC").set(sortOrder)
    }

    fun gameViewModeFlow(): kotlinx.coroutines.flow.Flow<String> =
        sharedPreferences.getString(getString(R.string.pref_key_game_view_mode), "LIST").asFlow()

    fun currentGameViewMode(): String =
        SharedPreferencesHelper.getSharedPreferences(context)
            .safeGetString(getString(R.string.pref_key_game_view_mode), "LIST")
            ?: "LIST"

    fun setGameViewMode(viewMode: String) {
        sharedPreferences.getString(getString(R.string.pref_key_game_view_mode), "LIST").set(viewMode)
    }

    fun handheldCompactModeFlow(): Flow<String> =
        sharedPreferences.getString(getString(R.string.pref_key_handheld_compact_mode), "auto").asFlow()

    fun currentHandheldCompactMode(): String =
        SharedPreferencesHelper.getSharedPreferences(context)
            .safeGetString(getString(R.string.pref_key_handheld_compact_mode), "auto")
            ?: "auto"

    fun setHandheldCompactMode(mode: String) {
        sharedPreferences.getString(getString(R.string.pref_key_handheld_compact_mode), "auto").set(mode)
    }

    fun uiFullscreenModeFlow(): Flow<String> {
        val rawPrefs = SharedPreferencesHelper.getSharedPreferences(context)
        val modeKey = getString(R.string.pref_key_ui_fullscreen_orientation)
        val legacyKey = getString(R.string.pref_key_ui_fullscreen_mode)
        if (!rawPrefs.contains(modeKey) && rawPrefs.contains(legacyKey)) {
            val migrated =
                if (rawPrefs.safeGetBoolean(legacyKey, true)) {
                    UiFullscreenMode.LANDSCAPE
                } else {
                    UiFullscreenMode.OFF
                }
            rawPrefs.edit().putString(modeKey, migrated).apply()
        }
        return sharedPreferences.getString(modeKey, UiFullscreenMode.DEFAULT).asFlow()
    }

    fun hideTopBarOnScrollFlow(): Flow<Boolean> =
        sharedPreferences.getBoolean(getString(R.string.pref_key_hide_top_bar_on_scroll), true).asFlow()

    fun originalCoverGridFlow(): Flow<Boolean> =
        sharedPreferences.getBoolean(getString(R.string.pref_key_original_cover_grid), false).asFlow()

    fun isOriginalCoverGridEnabled(): Boolean =
        SharedPreferencesHelper.getSharedPreferences(context)
            .safeGetBoolean(getString(R.string.pref_key_original_cover_grid), false)

    fun setOriginalCoverGrid(enabled: Boolean) {
        sharedPreferences.getBoolean(getString(R.string.pref_key_original_cover_grid), false).set(enabled)
    }

    fun gridColumnsPortraitFlow(): Flow<Int> =
        sharedPreferences.getString(getString(R.string.pref_key_grid_columns_portrait), "0")
            .asFlow()
            .map { com.swordfish.lemuroid.app.mobile.feature.main.GridColumnsHelper.parseRaw(it) }

    fun currentGridColumnsPortrait(): Int =
        com.swordfish.lemuroid.app.mobile.feature.main.GridColumnsHelper.parseRaw(
            SharedPreferencesHelper.getSharedPreferences(context)
                .safeGetString(getString(R.string.pref_key_grid_columns_portrait), "0"),
        )

    fun setGridColumnsPortrait(columns: Int) {
        sharedPreferences.getString(getString(R.string.pref_key_grid_columns_portrait), "0")
            .set(columns.coerceAtLeast(0).toString())
    }

    fun gridColumnsLandscapeFlow(): Flow<Int> =
        sharedPreferences.getString(getString(R.string.pref_key_grid_columns_landscape), "0")
            .asFlow()
            .map { com.swordfish.lemuroid.app.mobile.feature.main.GridColumnsHelper.parseRaw(it) }

    fun currentGridColumnsLandscape(): Int =
        com.swordfish.lemuroid.app.mobile.feature.main.GridColumnsHelper.parseRaw(
            SharedPreferencesHelper.getSharedPreferences(context)
                .safeGetString(getString(R.string.pref_key_grid_columns_landscape), "0"),
        )

    fun setGridColumnsLandscape(columns: Int) {
        sharedPreferences.getString(getString(R.string.pref_key_grid_columns_landscape), "0")
            .set(columns.coerceAtLeast(0).toString())
    }

    fun recentSearchesFlow(): Flow<List<String>> =
        sharedPreferences.getString(getString(R.string.pref_key_recent_searches), "[]")
            .asFlow()
            .map(::decodeRecentSearches)

    fun addRecentSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        val pref = sharedPreferences.getString(getString(R.string.pref_key_recent_searches), "[]")
        val updated = (listOf(trimmed) + decodeRecentSearches(pref.get()).filterNot { it.equals(trimmed, ignoreCase = true) })
            .take(MAX_RECENT_SEARCHES)
        pref.set(Json.encodeToString(RECENT_SEARCHES_SERIALIZER, updated))
    }

    fun removeRecentSearch(query: String) {
        val pref = sharedPreferences.getString(getString(R.string.pref_key_recent_searches), "[]")
        val updated = decodeRecentSearches(pref.get()).filterNot { it.equals(query, ignoreCase = true) }
        pref.set(Json.encodeToString(RECENT_SEARCHES_SERIALIZER, updated))
    }

    fun clearRecentSearches() {
        sharedPreferences.getString(getString(R.string.pref_key_recent_searches), "[]").set("[]")
    }

    private fun decodeRecentSearches(raw: String): List<String> =
        runCatching {
            Json.decodeFromString(RECENT_SEARCHES_SERIALIZER, raw)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
        }.getOrDefault(emptyList())

    suspend fun resolveDisplay(
        gameId: Int,
        systemId: String,
        defaultGraphicsApi: String = GameProfileConfig.GRAPHICS_API_OPENGL,
    ): GameProfileConfig.DisplayProfileValues =
        withContext(Dispatchers.IO) {
            GameProfileConfig.resolveDisplay(
                prefs = SharedPreferencesHelper.getSharedPreferences(context),
                scope = SettingsScope.GAME,
                gameId = gameId,
                systemId = systemId,
                globalKeys = globalDisplayKeys(context),
                defaultGraphicsApi = defaultGraphicsApi,
            )
        }

    suspend fun resolveGameplay(
        gameId: Int,
        systemId: String,
    ): GameProfileConfig.GameplayProfileValues =
        withContext(Dispatchers.IO) {
            GameProfileConfig.resolveGameplay(
                prefs = SharedPreferencesHelper.getSharedPreferences(context),
                scope = SettingsScope.GAME,
                gameId = gameId,
                systemId = systemId,
                globalKeys = globalGameplayKeys(context),
            )
        }
    companion object {
        const val SCRAPER_MODE_AUTOMATIC = "AUTOMATIC"
        const val SCRAPER_MODE_MANUAL = "MANUAL"
        const val SCRAPER_MODE_DISABLED = "DISABLED"

        fun globalDisplayKeys(context: Context): GameProfileConfig.GlobalDisplayKeys =
            GameProfileConfig.GlobalDisplayKeys(
                shaderKey = context.getString(R.string.pref_key_shader_filter),
                defaultShader = context.resources.getStringArray(R.array.pref_key_shader_filter_values).first(),
                hdModeKey = context.getString(R.string.pref_key_hd_mode),
                casKey = context.getString(R.string.pref_key_cas_sharpening),
                aspectRatioKey = context.getString(R.string.pref_key_aspect_ratio_mode),
                showFpsKey = context.getString(R.string.pref_key_show_fps),
                avoidCutoutKey = context.getString(R.string.pref_key_avoid_display_cutout),
                graphicsApiKey = context.getString(R.string.pref_key_graphics_api),
                gpuDriverKey = context.getString(R.string.pref_key_gpu_driver),
                screenRotationKey = context.getString(R.string.pref_key_screen_rotation),
            )

        fun globalGameplayKeys(context: Context): GameProfileConfig.GlobalGameplayKeys =
            GameProfileConfig.GlobalGameplayKeys(
                fastForwardSpeedKey = context.getString(R.string.pref_key_fast_forward_speed),
                rewindEnabledKey = context.getString(R.string.pref_key_rewind_enabled),
                rewindSpeedKey = context.getString(R.string.pref_key_rewind_speed),
                rewindModeKey = context.getString(R.string.pref_key_rewind_mode),
            )

        private const val MAX_RECENT_SEARCHES = 10
        private val RECENT_SEARCHES_SERIALIZER = ListSerializer(String.serializer())
    }

    private suspend fun booleanPreference(
        keyId: Int,
        default: Boolean,
    ): Boolean =
        withContext(Dispatchers.IO) {
            sharedPreferences.getBoolean(getString(keyId), default)
                .asFlow()
                .first()
        }

    private suspend fun stringPreference(
        keyId: Int,
        default: String,
    ): String =
        withContext(Dispatchers.IO) {
            sharedPreferences.getString(getString(keyId), default)
                .asFlow()
                .first()
        }

    private suspend fun stringSetPreference(
        keyId: Int,
        default: Set<String>,
    ): Set<String> =
        withContext(Dispatchers.IO) {
            sharedPreferences.getStringSet(getString(keyId), default)
                .asFlow()
                .first()
        }

    private suspend fun floatPreference(
        keyId: Int,
        denominator: Int,
        defaultNumerator: Int,
    ): Float =
        withContext(Dispatchers.IO) {
            sharedPreferences.getInt(getString(keyId), defaultNumerator)
                .asFlow()
                .map { Fraction(it, denominator).floatValue }
                .first()
        }

    private suspend fun intPreference(
        keyId: Int,
        default: Int,
    ): Int =
        withContext(Dispatchers.IO) {
            sharedPreferences.getInt(getString(keyId), default)
                .asFlow()
                .first()
        }
}
