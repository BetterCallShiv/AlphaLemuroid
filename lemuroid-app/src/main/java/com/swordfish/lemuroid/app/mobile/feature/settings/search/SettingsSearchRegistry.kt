package com.swordfish.lemuroid.app.mobile.feature.settings.search

import android.content.Context
import androidx.annotation.StringRes
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.main.MainRoute
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemID

object SettingsSearchIds {
    // Library & Storage
    const val ROM_FOLDERS = "rom_folders"
    const val ALL_FILES_ACCESS = "all_files_access"
    const val RESCAN_LIBRARY = "rescan_library"
    const val DATA_FOLDER = "data_folder"
    const val CHANGE_DATA_FOLDER = "change_data_folder"
    const val SAVE_SYNC = "save_sync"
    const val BACKUP_RESTORE = "backup_restore"
    const val RECORD_PLAY_ACTIVITY = "record_play_activity"
    const val RESET_TOTAL_PLAYTIME = "reset_total_playtime"
    const val CLEAR_RECENT_HISTORY = "clear_recent_history"

    // Appearance & Library UI
    const val APP_THEME = "app_theme"
    const val AMOLED_BLACK = "amoled_black"
    const val HANDHELD_COMPACT_MODE = "handheld_compact_mode"
    const val ORIGINAL_COVER_GRID = "original_cover_grid"
    const val GAME_ICONS = "game_icons"
    const val CAROUSEL_VIEW = "carousel_view"
    const val PLATFORM_LAYOUT = "platform_layout"
    const val PLATFORM_GAMES_LAYOUT = "platform_games_layout"
    const val CAROUSEL_COVER_SIZE = "carousel_cover_size"
    const val AMOLED_SYSTEM_TRAY = "amoled_system_tray"
    const val GRID_COLUMNS_PORTRAIT = "grid_columns_portrait"
    const val GRID_COLUMNS_LANDSCAPE = "grid_columns_landscape"
    const val UI_FULLSCREEN_MODE = "ui_fullscreen_mode"
    const val HIDE_TOP_BAR_ON_SCROLL = "hide_top_bar_on_scroll"
    const val UI_LAUNCH_ANIMATIONS = "ui_launch_animations"
    const val HOME_SHOW_TOP_RATED = "home_show_top_rated"
    const val HOME_SHOW_COLLECTIONS = "home_show_collections"
    const val HOME_SHOW_DISCOVER = "home_show_discover"
    const val HOME_SHOW_PLAY_ACTIVITY = "home_show_play_activity"
    const val HOME_SHOW_LIBRARY_STATS = "home_show_library_stats"

    // Gameplay & Saves
    const val AUTOSAVE = "autosave"
    const val DIRECT_PLAY_ON_TAP = "direct_play_on_tap"
    const val GRID_QUICK_PLAY = "grid_quick_play"
    const val BACK_OPENS_MENU = "back_opens_menu"
    const val VITA_EXIT_WARNING = "vita_exit_warning"
    const val FAST_FORWARD_SPEED = "fast_forward_speed"
    const val REWIND_ENABLED = "rewind_enabled"
    const val REWIND_MODE = "rewind_mode"
    const val REWIND_SPEED = "rewind_speed"
    const val REWIND_BUFFER = "rewind_buffer"

    // Display & Video
    const val GPU_DRIVERS = "gpu_drivers"
    const val IMMERSIVE_MODE = "immersive_mode"
    const val HD_MODE = "hd_mode"
    const val HD_QUALITY = "hd_quality"
    const val DISPLAY_FILTER = "display_filter"
    const val MOTION_BLUR = "motion_blur"
    const val CAS_SHARPENING = "cas_sharpening"
    const val SHOW_FPS = "show_fps"
    const val VIEWPORT_ALIGNMENT = "viewport_alignment"
    const val ASPECT_RATIO_MODE = "aspect_ratio_mode"
    const val AVOID_DISPLAY_CUTOUT = "avoid_display_cutout"
    const val SCREEN_ROTATION = "screen_rotation"

    // Controls & Overlays
    const val TOUCH_HUD_STYLE = "touch_hud_style"
    const val HAPTIC_FEEDBACK = "haptic_feedback"
    const val HIDE_SCREENSHOT_BUTTON = "hide_screenshot_button"
    const val BEAN_LR_BUTTONS = "bean_lr_buttons"
    const val PSX_LEFT_JOYSTICK = "psx_left_joystick"
    const val SWAP_3DS_DPAD_JOYSTICK = "swap_3ds_dpad_joystick"
    const val OVERLAYS = "overlays"
    const val GAMEPAD_INPUT = "gamepad_input"
    const val SWAP_MENU_BUTTONS = "swap_menu_buttons"

    // Media Scraper
    const val SCRAPER_MODE = "scraper_mode"
    const val SCRAPER_PRIORITY = "scraper_priority"
    const val SCREENSCRAPER_ACCOUNT = "screenscraper_account"
    const val BOX_ART_FORMAT = "box_art_format"
    const val MEDIA_QUALITY = "media_quality"
    const val MEDIA_SOURCES = "media_sources"
    const val AUTOPLAY_VIDEO = "autoplay_video"
    const val GAME_MANUALS = "game_manuals"
    const val MANUAL_LANGUAGE = "manual_language"
    const val MEDIA_STORAGE = "media_storage"

    // RetroAchievements
    const val RA_ENABLE = "ra_enable"
    const val RA_ACCOUNT = "ra_account"
    const val RA_HARDCORE = "ra_hardcore"
    const val RA_SPECTATOR = "ra_spectator"

    // System & Cores (+ Advanced sub-page)
    const val CORES_SELECTION = "cores_selection"
    const val CORE_SETTINGS = "core_settings"
    const val THREE_DS_NICKNAME = "three_ds_nickname"
    const val THREE_DS_NAND = "three_ds_nand"
    const val BIOS_INFO = "bios_info"
    const val ADVANCED_SETTINGS = "advanced_settings"
    const val RUMBLE = "rumble"
    const val DEVICE_RUMBLE = "device_rumble"
    const val TILT_SENSITIVITY = "tilt_sensitivity"
    const val LOW_LATENCY_AUDIO = "low_latency_audio"
    const val LOW_LATENCY_VIDEO = "low_latency_video"
    const val MAX_CACHE_SIZE = "max_cache_size"
    const val DIRECT_GAME_LOAD = "direct_game_load"
    const val RESET_SETTINGS = "reset_settings"
    const val LOGGING_SESSION = "logging_session"
    const val LIVE_LOGS = "live_logs"
    const val VERBOSE_NATIVE_LOGGING = "verbose_native_logging"
    const val CLEAR_LOGS = "clear_logs"

    // Updates & About (Root Hub + About sub-page)
    const val CHECK_UPDATES = "check_updates"
    const val AUTO_CHECK_UPDATES = "auto_check_updates"
    const val AUTO_CHECK_CORE_UPDATES = "auto_check_core_updates"
    const val ABOUT = "about"
}

data class SettingsSearchEntry(
    val id: String,
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int? = null,
    @StringRes val categoryTitleRes: Int,
    val keywords: List<String> = emptyList(),
    val targetRoute: MainRoute,
    val requiresSaveSyncSupport: Boolean = false,
    val requiresVitaSupport: Boolean = false,
)

object SettingsSearchRegistry {
    val entries: List<SettingsSearchEntry> =
        listOf(
            // Library & Storage
            SettingsSearchEntry(
                id = SettingsSearchIds.ROM_FOLDERS,
                titleRes = R.string.roms,
                categoryTitleRes = R.string.settings_category_library_storage,
                keywords = listOf("folder", "folders", "directory", "path", "storage", "roms"),
                targetRoute = MainRoute.SETTINGS_STORAGE,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.ALL_FILES_ACCESS,
                titleRes = R.string.settings_title_all_files_access,
                subtitleRes = R.string.settings_description_all_files_access_granted,
                categoryTitleRes = R.string.settings_category_library_storage,
                keywords = listOf("permission", "storage", "files", "sd card", "access"),
                targetRoute = MainRoute.SETTINGS_STORAGE,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.RESCAN_LIBRARY,
                titleRes = R.string.rescan,
                categoryTitleRes = R.string.settings_category_library_storage,
                keywords = listOf("scan", "refresh", "library", "index", "games"),
                targetRoute = MainRoute.SETTINGS_STORAGE,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.DATA_FOLDER,
                titleRes = R.string.settings_title_data_folder,
                subtitleRes = R.string.settings_data_folder_description,
                categoryTitleRes = R.string.settings_category_library_storage,
                keywords = listOf("saves", "states", "bios", "data", "directory", "migrate"),
                targetRoute = MainRoute.SETTINGS_STORAGE,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.CHANGE_DATA_FOLDER,
                titleRes = R.string.settings_data_folder_change,
                subtitleRes = R.string.settings_data_folder_change_subtitle,
                categoryTitleRes = R.string.settings_category_library_storage,
                keywords = listOf("move", "data folder", "sd", "external"),
                targetRoute = MainRoute.SETTINGS_STORAGE,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.SAVE_SYNC,
                titleRes = R.string.settings_title_save_sync,
                subtitleRes = R.string.settings_description_save_sync,
                categoryTitleRes = R.string.settings_category_library_storage,
                keywords = listOf("cloud", "google drive", "sync", "saves"),
                targetRoute = MainRoute.SETTINGS_SAVE_SYNC,
                requiresSaveSyncSupport = true,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.BACKUP_RESTORE,
                titleRes = R.string.settings_title_backup_restore,
                subtitleRes = R.string.settings_description_backup_restore,
                categoryTitleRes = R.string.settings_category_library_storage,
                keywords = listOf("export", "import", "zip", "backup", "restore", "saves", "states"),
                targetRoute = MainRoute.SETTINGS_BACKUP_RESTORE,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.RECORD_PLAY_ACTIVITY,
                titleRes = R.string.settings_title_record_play_activity,
                subtitleRes = R.string.settings_description_record_play_activity,
                categoryTitleRes = R.string.settings_category_library_storage,
                keywords = listOf("play activity", "activity", "play sessions", "sessions", "record", "history", "tracking", "privacy"),
                targetRoute = MainRoute.SETTINGS_STORAGE,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.RESET_TOTAL_PLAYTIME,
                titleRes = R.string.settings_title_reset_total_playtime,
                subtitleRes = R.string.settings_description_reset_total_playtime,
                categoryTitleRes = R.string.settings_category_library_storage,
                keywords = listOf("playtime", "play time", "stats", "reset", "clear", "played"),
                targetRoute = MainRoute.SETTINGS_STORAGE,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.CLEAR_RECENT_HISTORY,
                titleRes = R.string.settings_title_clear_recent_history,
                subtitleRes = R.string.settings_description_clear_recent_history,
                categoryTitleRes = R.string.settings_category_library_storage,
                keywords = listOf("recent", "history", "continue playing", "clear", "reset"),
                targetRoute = MainRoute.SETTINGS_STORAGE,
            ),
            // Appearance & Library UI
            SettingsSearchEntry(
                id = SettingsSearchIds.APP_THEME,
                titleRes = R.string.settings_title_app_theme,
                categoryTitleRes = R.string.settings_category_appearance,
                keywords = listOf("theme", "color", "palette", "material you", "dynamic", "dark", "light"),
                targetRoute = MainRoute.SETTINGS_APPEARANCE,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.AMOLED_BLACK,
                titleRes = R.string.settings_title_amoled_black,
                subtitleRes = R.string.settings_description_amoled_black,
                categoryTitleRes = R.string.settings_category_appearance,
                keywords = listOf("oled", "black", "dark", "pitch"),
                targetRoute = MainRoute.SETTINGS_APPEARANCE,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.HANDHELD_COMPACT_MODE,
                titleRes = R.string.settings_title_handheld_compact_mode,
                categoryTitleRes = R.string.settings_category_appearance,
                keywords = listOf("compact", "handheld", "layout", "cards"),
                targetRoute = MainRoute.SETTINGS_APPEARANCE,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.ORIGINAL_COVER_GRID,
                titleRes = R.string.settings_title_original_cover_grid,
                subtitleRes = R.string.settings_description_original_cover_grid,
                categoryTitleRes = R.string.settings_category_appearance,
                keywords = listOf("cover", "aspect", "grid", "box art"),
                targetRoute = MainRoute.SETTINGS_APPEARANCE,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.GAME_ICONS,
                titleRes = R.string.settings_title_game_icons,
                subtitleRes = R.string.settings_description_game_icons,
                categoryTitleRes = R.string.settings_category_appearance,
                keywords =
                    listOf(
                        "icon",
                        "icons",
                        "cover",
                        "box art",
                        "nds",
                        "3ds",
                        "nintendo",
                        "java",
                        "j2me",
                        "psp",
                        "ps1",
                        "psx",
                        "eboot",
                        "vita",
                        "psvita",
                        "dreamcast",
                        "dc",
                        "gamecube",
                        "gc",
                        "wii",
                    ),
                targetRoute = MainRoute.SETTINGS_APPEARANCE,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.PLATFORM_LAYOUT,
                titleRes = R.string.settings_title_platform_layout,
                subtitleRes = R.string.settings_description_platform_layout,
                categoryTitleRes = R.string.settings_category_appearance,
                keywords =
                    listOf(
                        "systems",
                        "platforms",
                        "carousel",
                        "vertical",
                        "horizontal",
                        "view",
                        "layout",
                        "mode",
                        "coverflow",
                        "grid",
                    ),
                targetRoute = MainRoute.SETTINGS_APPEARANCE,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.PLATFORM_GAMES_LAYOUT,
                titleRes = R.string.settings_title_platform_games_layout,
                subtitleRes = R.string.settings_description_platform_games_layout,
                categoryTitleRes = R.string.settings_category_appearance,
                keywords =
                    listOf(
                        "games",
                        "games layout",
                        "platforms",
                        "carousel",
                        "vertical",
                        "horizontal",
                        "coverflow",
                        "grid",
                        "list",
                    ),
                targetRoute = MainRoute.SETTINGS_APPEARANCE,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.CAROUSEL_COVER_SIZE,
                titleRes = R.string.settings_title_carousel_cover_size,
                subtitleRes = R.string.settings_description_carousel_cover_size,
                categoryTitleRes = R.string.settings_category_appearance,
                keywords = listOf("carousel", "coverflow", "covers", "size", "small", "medium", "large", "bigger", "smaller"),
                targetRoute = MainRoute.SETTINGS_APPEARANCE,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.AMOLED_SYSTEM_TRAY,
                titleRes = R.string.settings_title_amoled_system_tray,
                subtitleRes = R.string.settings_description_amoled_system_tray,
                categoryTitleRes = R.string.settings_category_appearance,
                keywords = listOf("systems", "tray", "icons", "amoled", "oled", "transparent", "minimal", "background"),
                targetRoute = MainRoute.SETTINGS_APPEARANCE,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.GRID_COLUMNS_PORTRAIT,
                titleRes = R.string.settings_title_grid_columns_portrait,
                categoryTitleRes = R.string.settings_category_appearance,
                keywords = listOf("columns", "grid", "portrait"),
                targetRoute = MainRoute.SETTINGS_APPEARANCE,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.GRID_COLUMNS_LANDSCAPE,
                titleRes = R.string.settings_title_grid_columns_landscape,
                categoryTitleRes = R.string.settings_category_appearance,
                keywords = listOf("columns", "grid", "landscape"),
                targetRoute = MainRoute.SETTINGS_APPEARANCE,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.UI_FULLSCREEN_MODE,
                titleRes = R.string.settings_title_ui_fullscreen_mode,
                categoryTitleRes = R.string.settings_category_appearance,
                keywords = listOf("fullscreen", "navigation", "bars", "orientation"),
                targetRoute = MainRoute.SETTINGS_APPEARANCE,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.HIDE_TOP_BAR_ON_SCROLL,
                titleRes = R.string.settings_title_hide_top_bar_on_scroll,
                subtitleRes = R.string.settings_description_hide_top_bar_on_scroll,
                categoryTitleRes = R.string.settings_category_appearance,
                keywords = listOf("toolbar", "top bar", "collapse", "scroll"),
                targetRoute = MainRoute.SETTINGS_APPEARANCE,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.UI_LAUNCH_ANIMATIONS,
                titleRes = R.string.settings_title_ui_launch_animations,
                subtitleRes = R.string.settings_description_ui_launch_animations,
                categoryTitleRes = R.string.settings_category_appearance,
                keywords = listOf("animation", "transition", "zoom", "bounce", "wobble", "launch"),
                targetRoute = MainRoute.SETTINGS_APPEARANCE,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.HOME_SHOW_TOP_RATED,
                titleRes = R.string.settings_title_home_show_top_rated,
                subtitleRes = R.string.settings_description_home_show_top_rated,
                categoryTitleRes = R.string.settings_category_appearance,
                keywords = listOf("home", "home screen", "top rated", "section", "hide", "show"),
                targetRoute = MainRoute.SETTINGS_APPEARANCE,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.HOME_SHOW_COLLECTIONS,
                titleRes = R.string.settings_title_home_show_collections,
                subtitleRes = R.string.settings_description_home_show_collections,
                categoryTitleRes = R.string.settings_category_appearance,
                keywords = listOf("home", "home screen", "collections", "section", "hide", "show"),
                targetRoute = MainRoute.SETTINGS_APPEARANCE,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.HOME_SHOW_DISCOVER,
                titleRes = R.string.settings_title_home_show_discover,
                subtitleRes = R.string.settings_description_home_show_discover,
                categoryTitleRes = R.string.settings_category_appearance,
                keywords = listOf("home", "home screen", "discover", "section", "hide", "show"),
                targetRoute = MainRoute.SETTINGS_APPEARANCE,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.HOME_SHOW_PLAY_ACTIVITY,
                titleRes = R.string.settings_title_home_show_play_activity,
                subtitleRes = R.string.settings_description_home_show_play_activity,
                categoryTitleRes = R.string.settings_category_appearance,
                keywords = listOf("home", "home screen", "play activity", "activity", "sessions", "play sessions", "playtime", "history", "recent", "section", "hide", "show"),
                targetRoute = MainRoute.SETTINGS_APPEARANCE,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.HOME_SHOW_LIBRARY_STATS,
                titleRes = R.string.settings_title_home_show_library_stats,
                subtitleRes = R.string.settings_description_home_show_library_stats,
                categoryTitleRes = R.string.settings_category_appearance,
                keywords = listOf("home", "home screen", "library stats", "stats", "section", "hide", "show"),
                targetRoute = MainRoute.SETTINGS_APPEARANCE,
            ),
            // Gameplay & Saves
            SettingsSearchEntry(
                id = SettingsSearchIds.AUTOSAVE,
                titleRes = R.string.settings_title_enable_autosave,
                subtitleRes = R.string.settings_description_enable_autosave,
                categoryTitleRes = R.string.settings_category_gameplay,
                keywords = listOf("autosave", "auto save", "state", "resume"),
                targetRoute = MainRoute.SETTINGS_GAMEPLAY,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.DIRECT_PLAY_ON_TAP,
                titleRes = R.string.settings_title_direct_play_on_tap,
                subtitleRes = R.string.settings_description_direct_play_on_tap,
                categoryTitleRes = R.string.settings_category_gameplay,
                keywords = listOf("launch", "tap", "details", "quick"),
                targetRoute = MainRoute.SETTINGS_GAMEPLAY,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.GRID_QUICK_PLAY,
                titleRes = R.string.settings_title_grid_quick_play,
                subtitleRes = R.string.settings_description_grid_quick_play,
                categoryTitleRes = R.string.settings_category_gameplay,
                keywords = listOf("play button", "grid", "shortcut"),
                targetRoute = MainRoute.SETTINGS_GAMEPLAY,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.BACK_OPENS_MENU,
                titleRes = R.string.settings_title_back_opens_menu,
                subtitleRes = R.string.settings_description_back_opens_menu,
                categoryTitleRes = R.string.settings_category_gameplay,
                keywords = listOf("back", "swipe", "pause", "menu", "exit", "gesture"),
                targetRoute = MainRoute.SETTINGS_GAMEPLAY,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.VITA_EXIT_WARNING,
                titleRes = R.string.settings_title_vita_exit_warning,
                subtitleRes = R.string.settings_description_vita_exit_warning,
                categoryTitleRes = R.string.settings_category_gameplay,
                keywords = listOf("vita", "exit", "quit", "leave", "warning", "save"),
                targetRoute = MainRoute.SETTINGS_GAMEPLAY,
                requiresVitaSupport = true,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.FAST_FORWARD_SPEED,
                titleRes = R.string.settings_title_fast_forward_speed,
                categoryTitleRes = R.string.settings_category_gameplay,
                keywords = listOf("fast forward", "slow motion", "slow", "turbo", "speed", "0.5x", "0.50x", "2x", "3x", "4x", "5x"),
                targetRoute = MainRoute.SETTINGS_GAMEPLAY,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.REWIND_ENABLED,
                titleRes = R.string.settings_title_enable_rewind,
                subtitleRes = R.string.settings_description_enable_rewind,
                categoryTitleRes = R.string.settings_category_gameplay,
                keywords = listOf("rewind", "reverse", "undo"),
                targetRoute = MainRoute.SETTINGS_GAMEPLAY,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.REWIND_MODE,
                titleRes = R.string.settings_title_rewind_mode,
                categoryTitleRes = R.string.settings_category_gameplay,
                keywords = listOf("rewind", "hold", "toggle"),
                targetRoute = MainRoute.SETTINGS_GAMEPLAY,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.REWIND_SPEED,
                titleRes = R.string.settings_title_rewind_speed,
                categoryTitleRes = R.string.settings_category_gameplay,
                keywords = listOf("rewind", "speed"),
                targetRoute = MainRoute.SETTINGS_GAMEPLAY,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.REWIND_BUFFER,
                titleRes = R.string.settings_title_rewind_buffer,
                categoryTitleRes = R.string.settings_category_gameplay,
                keywords = listOf("rewind", "memory", "ram", "buffer"),
                targetRoute = MainRoute.SETTINGS_GAMEPLAY,
            ),
            // Display & Video
            SettingsSearchEntry(
                id = SettingsSearchIds.GPU_DRIVERS,
                titleRes = R.string.settings_title_gpu_drivers,
                categoryTitleRes = R.string.settings_category_display,
                keywords = listOf("driver", "turnip", "mesa", "adreno", "vulkan", "gpu", "custom driver"),
                targetRoute = MainRoute.SETTINGS_GPU_DRIVERS,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.IMMERSIVE_MODE,
                titleRes = R.string.settings_title_immersive_mode,
                subtitleRes = R.string.settings_description_immersive_mode,
                categoryTitleRes = R.string.settings_category_display,
                keywords = listOf("fullscreen", "status bar", "navigation bar", "immersive"),
                targetRoute = MainRoute.SETTINGS_DISPLAY,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.HD_MODE,
                titleRes = R.string.settings_title_hd_mode,
                subtitleRes = R.string.settings_description_hd_mode,
                categoryTitleRes = R.string.settings_category_display,
                keywords = listOf("hd", "resolution", "upscale", "internal"),
                targetRoute = MainRoute.SETTINGS_DISPLAY,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.HD_QUALITY,
                titleRes = R.string.settings_title_hd_quality,
                subtitleRes = R.string.settings_description_hd_quality,
                categoryTitleRes = R.string.settings_category_display,
                keywords = listOf("hd", "quality", "resolution", "scale"),
                targetRoute = MainRoute.SETTINGS_DISPLAY,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.DISPLAY_FILTER,
                titleRes = R.string.display_filter,
                categoryTitleRes = R.string.settings_category_display,
                keywords = listOf("shader", "crt", "lcd", "xbrz", "scalefx", "scalefx hybrid", "raa", "bilinear", "sharp"),
                targetRoute = MainRoute.SETTINGS_DISPLAY,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.MOTION_BLUR,
                titleRes = R.string.settings_title_motion_blur,
                subtitleRes = R.string.settings_description_motion_blur,
                categoryTitleRes = R.string.settings_category_display,
                keywords = listOf("ghosting", "frame mix", "lcd", "blur"),
                targetRoute = MainRoute.SETTINGS_DISPLAY,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.CAS_SHARPENING,
                titleRes = R.string.settings_title_cas_sharpening,
                subtitleRes = R.string.settings_description_cas_sharpening,
                categoryTitleRes = R.string.settings_category_display,
                keywords = listOf("amd", "fidelityfx", "cas", "sharpen"),
                targetRoute = MainRoute.SETTINGS_DISPLAY,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.SHOW_FPS,
                titleRes = R.string.settings_title_show_fps,
                subtitleRes = R.string.settings_description_show_fps,
                categoryTitleRes = R.string.settings_category_display,
                keywords = listOf("fps", "framerate", "counter", "performance"),
                targetRoute = MainRoute.SETTINGS_DISPLAY,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.VIEWPORT_ALIGNMENT,
                titleRes = R.string.settings_title_viewport_alignment,
                categoryTitleRes = R.string.settings_category_display,
                keywords = listOf("viewport", "screen position", "top", "center", "bottom"),
                targetRoute = MainRoute.SETTINGS_DISPLAY,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.ASPECT_RATIO_MODE,
                titleRes = R.string.settings_title_aspect_ratio_mode,
                categoryTitleRes = R.string.settings_category_display,
                keywords = listOf("aspect", "ratio", "stretch", "widescreen", "4:3", "16:9"),
                targetRoute = MainRoute.SETTINGS_DISPLAY,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.AVOID_DISPLAY_CUTOUT,
                titleRes = R.string.settings_title_avoid_display_cutout,
                subtitleRes = R.string.settings_description_avoid_display_cutout,
                categoryTitleRes = R.string.settings_category_display,
                keywords = listOf("notch", "punch hole", "cutout", "bezel"),
                targetRoute = MainRoute.SETTINGS_DISPLAY,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.SCREEN_ROTATION,
                titleRes = R.string.settings_title_screen_rotation,
                categoryTitleRes = R.string.settings_category_display,
                keywords = listOf("orientation", "rotate", "portrait", "landscape", "reverse"),
                targetRoute = MainRoute.SETTINGS_DISPLAY,
            ),
            // Controls & Overlays
            SettingsSearchEntry(
                id = SettingsSearchIds.TOUCH_HUD_STYLE,
                titleRes = R.string.settings_title_touch_hud_style,
                categoryTitleRes = R.string.settings_category_controls,
                keywords = listOf("touch", "hud", "buttons", "on screen", "style"),
                targetRoute = MainRoute.SETTINGS_CONTROLS,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.HAPTIC_FEEDBACK,
                titleRes = R.string.settings_title_enable_touch_feedback,
                categoryTitleRes = R.string.settings_category_controls,
                keywords = listOf("haptic", "vibration", "touch", "feedback"),
                targetRoute = MainRoute.SETTINGS_CONTROLS,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.HIDE_SCREENSHOT_BUTTON,
                titleRes = R.string.settings_title_hide_screenshot_button,
                subtitleRes = R.string.settings_description_hide_screenshot_button,
                categoryTitleRes = R.string.settings_category_controls,
                keywords = listOf("screenshot", "hide", "button", "hud", "camera", "capture"),
                targetRoute = MainRoute.SETTINGS_CONTROLS,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.BEAN_LR_BUTTONS,
                titleRes = R.string.settings_title_bean_lr_buttons,
                subtitleRes = R.string.settings_description_bean_lr_buttons,
                categoryTitleRes = R.string.settings_category_controls,
                keywords = listOf("bean", "shoulder", "l", "r", "lr", "trigger", "button", "classic"),
                targetRoute = MainRoute.SETTINGS_CONTROLS,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.PSX_LEFT_JOYSTICK,
                titleRes = R.string.settings_title_psx_left_joystick,
                categoryTitleRes = R.string.settings_category_controls,
                keywords = listOf("playstation", "psx", "ps1", "joystick", "analog", "dpad", "d-pad", "arrows"),
                targetRoute = MainRoute.SETTINGS_CONTROLS,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.SWAP_3DS_DPAD_JOYSTICK,
                titleRes = R.string.settings_title_swap_3ds_dpad_joystick,
                categoryTitleRes = R.string.settings_category_controls,
                keywords = listOf("3ds", "nintendo", "circle pad", "joystick", "analog", "dpad", "d-pad", "arrows"),
                targetRoute = MainRoute.SETTINGS_CONTROLS,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.OVERLAYS,
                titleRes = R.string.settings_title_overlays,
                subtitleRes = R.string.settings_description_overlays,
                categoryTitleRes = R.string.settings_category_controls,
                keywords = listOf("overlay", "bezel", "scanline", "retroarch", "cfg", "skin"),
                targetRoute = MainRoute.SETTINGS_OVERLAYS,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.GAMEPAD_INPUT,
                titleRes = R.string.settings_title_gamepad_settings,
                subtitleRes = R.string.settings_description_gamepad_settings,
                categoryTitleRes = R.string.settings_category_controls,
                keywords = listOf("gamepad", "controller", "bindings", "remap", "bluetooth", "keys", "java", "j2me"),
                targetRoute = MainRoute.SETTINGS_INPUT_DEVICES,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.SWAP_MENU_BUTTONS,
                titleRes = R.string.settings_title_swap_menu_buttons,
                subtitleRes = R.string.settings_description_swap_menu_buttons,
                categoryTitleRes = R.string.settings_category_controls,
                keywords = listOf("gamepad", "controller", "confirm", "back", "swap", "nintendo", "buttons"),
                targetRoute = MainRoute.SETTINGS_INPUT_DEVICES,
            ),
            // Media Scraper
            SettingsSearchEntry(
                id = SettingsSearchIds.SCRAPER_MODE,
                titleRes = R.string.settings_title_scraper_mode,
                categoryTitleRes = R.string.settings_category_scraper,
                keywords = listOf("scraper", "automatic", "manual", "disabled", "metadata", "off"),
                targetRoute = MainRoute.SETTINGS_SCRAPER,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.SCRAPER_PRIORITY,
                titleRes = R.string.settings_title_scraper_priority,
                categoryTitleRes = R.string.settings_category_scraper,
                keywords = listOf("screenscraper", "igdb", "source", "priority"),
                targetRoute = MainRoute.SETTINGS_SCRAPER,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.SCREENSCRAPER_ACCOUNT,
                titleRes = R.string.settings_title_screenscraper_account,
                subtitleRes = R.string.settings_description_screenscraper_account,
                categoryTitleRes = R.string.settings_category_scraper,
                keywords = listOf("screenscraper", "login", "account", "threads"),
                targetRoute = MainRoute.SETTINGS_SCRAPER,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.BOX_ART_FORMAT,
                titleRes = R.string.settings_title_box_art_format,
                categoryTitleRes = R.string.settings_category_scraper,
                keywords = listOf("box art", "2d", "3d", "cover"),
                targetRoute = MainRoute.SETTINGS_SCRAPER,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.MEDIA_QUALITY,
                titleRes = R.string.settings_title_media_quality,
                categoryTitleRes = R.string.settings_category_scraper,
                keywords = listOf("quality", "resolution", "low", "medium", "max", "video", "screenshot"),
                targetRoute = MainRoute.SETTINGS_SCRAPER,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.MEDIA_SOURCES,
                titleRes = R.string.settings_title_media_sources,
                categoryTitleRes = R.string.settings_category_scraper,
                keywords = listOf("banner", "logo", "fanart", "screenshot", "video", "media"),
                targetRoute = MainRoute.SETTINGS_SCRAPER,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.AUTOPLAY_VIDEO,
                titleRes = R.string.settings_title_autoplay_video_preview,
                subtitleRes = R.string.settings_description_autoplay_video_preview,
                categoryTitleRes = R.string.settings_category_scraper,
                keywords = listOf("video", "preview", "autoplay", "trailer"),
                targetRoute = MainRoute.SETTINGS_SCRAPER,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.GAME_MANUALS,
                titleRes = R.string.settings_title_game_manuals,
                subtitleRes = R.string.settings_description_game_manuals,
                categoryTitleRes = R.string.settings_category_scraper,
                keywords = listOf("manual", "pdf", "booklet"),
                targetRoute = MainRoute.SETTINGS_SCRAPER,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.MANUAL_LANGUAGE,
                titleRes = R.string.settings_title_manual_language,
                categoryTitleRes = R.string.settings_category_scraper,
                keywords = listOf("manual", "language"),
                targetRoute = MainRoute.SETTINGS_SCRAPER,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.MEDIA_STORAGE,
                titleRes = R.string.settings_title_media_storage,
                categoryTitleRes = R.string.settings_category_scraper,
                keywords = listOf("cache", "storage", "clear", "metadata", "ratings", "delete"),
                targetRoute = MainRoute.SETTINGS_SCRAPER,
            ),
            // RetroAchievements
            SettingsSearchEntry(
                id = SettingsSearchIds.RA_ENABLE,
                titleRes = R.string.settings_title_retroachievements_enable,
                subtitleRes = R.string.settings_desc_retroachievements_enable,
                categoryTitleRes = R.string.settings_category_retroachievements,
                keywords = listOf("retroachievements", "achievements", "trophies", "ra"),
                targetRoute = MainRoute.SETTINGS_RETROACHIEVEMENTS,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.RA_ACCOUNT,
                titleRes = R.string.ra_settings_log_in,
                subtitleRes = R.string.ra_settings_log_in_desc,
                categoryTitleRes = R.string.settings_category_retroachievements,
                keywords = listOf("retroachievements", "login", "logout", "account", "sign in"),
                targetRoute = MainRoute.SETTINGS_RETROACHIEVEMENTS,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.RA_HARDCORE,
                titleRes = R.string.settings_title_retroachievements_hardcore,
                subtitleRes = R.string.settings_desc_retroachievements_hardcore,
                categoryTitleRes = R.string.settings_category_retroachievements,
                keywords = listOf("hardcore", "cheats", "save states", "retroachievements"),
                targetRoute = MainRoute.SETTINGS_RETROACHIEVEMENTS,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.RA_SPECTATOR,
                titleRes = R.string.settings_title_retroachievements_spectator,
                subtitleRes = R.string.settings_desc_retroachievements_spectator,
                categoryTitleRes = R.string.settings_category_retroachievements,
                keywords = listOf("spectator", "offline", "private", "local", "retroachievements"),
                targetRoute = MainRoute.SETTINGS_RETROACHIEVEMENTS,
            ),
            // System, Cores & Advanced
            SettingsSearchEntry(
                id = SettingsSearchIds.CORES_SELECTION,
                titleRes = R.string.settings_title_core_manager,
                subtitleRes = R.string.settings_description_core_manager,
                categoryTitleRes = R.string.settings_category_system,
                keywords = listOf("core", "cores", "manager", "update", "updater", "download", "download core", "download cores", "missing core", "missing cores", "all cores", "revert", "emulator", "libretro"),
                targetRoute = MainRoute.SETTINGS_CORES_SELECTION,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.CORE_SETTINGS,
                titleRes = R.string.settings_title_core_settings,
                subtitleRes = R.string.settings_description_core_settings,
                categoryTitleRes = R.string.settings_category_system,
                keywords = listOf("core", "settings", "options", "reset", "override", "vulkan", "opengl", "recovery", "export", "import", "backup", "preset", "vita", "vita3k", "ps2", "playstation 2", "armsx2", "pcsx2", "java", "j2me", "nano_j2me", "screen size"),
                targetRoute = MainRoute.SETTINGS_CORE_SETTINGS,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.BIOS_INFO,
                titleRes = R.string.settings_title_display_bios_info,
                subtitleRes = R.string.settings_description_display_bios_info,
                categoryTitleRes = R.string.settings_category_system,
                keywords = listOf("bios", "firmware", "psx", "ps1", "dc", "gba", "3ds", "nand", "gamecube", "gc", "ipl", "vita", "psvita", "pup", "ps2", "playstation 2"),
                targetRoute = MainRoute.SETTINGS_BIOS,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.THREE_DS_NICKNAME,
                titleRes = R.string.threeds_nickname_title,
                subtitleRes = R.string.threeds_nickname_dialog_hint,
                categoryTitleRes = R.string.settings_title_core_settings,
                keywords = listOf("3ds", "azahar", "citra", "nickname", "username", "keyboard", "swkbd"),
                targetRoute = MainRoute.SETTINGS_CORE_SETTINGS,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.THREE_DS_NAND,
                titleRes = R.string.threeds_nand_title,
                subtitleRes = R.string.threeds_nand_dialog_desc,
                categoryTitleRes = R.string.settings_title_display_bios_info,
                keywords = listOf("3ds", "azahar", "nand", "sysdata", "lle", "applets", "keyboard", "shared font", "swkbd"),
                targetRoute = MainRoute.SETTINGS_BIOS,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.ADVANCED_SETTINGS,
                titleRes = R.string.settings_title_advanced_settings,
                subtitleRes = R.string.settings_description_advanced_settings,
                categoryTitleRes = R.string.settings_category_system,
                keywords = listOf("advanced", "cache", "audio", "rumble", "reset"),
                targetRoute = MainRoute.SETTINGS_ADVANCED,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.RUMBLE,
                titleRes = R.string.settings_title_enable_rumble,
                subtitleRes = R.string.settings_description_enable_rumble,
                categoryTitleRes = R.string.settings_title_advanced_settings,
                keywords = listOf("rumble", "vibration", "controller"),
                targetRoute = MainRoute.SETTINGS_ADVANCED,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.DEVICE_RUMBLE,
                titleRes = R.string.settings_title_enable_device_rumble,
                subtitleRes = R.string.settings_description_enable_device_rumble,
                categoryTitleRes = R.string.settings_title_advanced_settings,
                keywords = listOf("phone vibration", "device rumble"),
                targetRoute = MainRoute.SETTINGS_ADVANCED,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.TILT_SENSITIVITY,
                titleRes = R.string.settings_title_tilt_sensitivity,
                categoryTitleRes = R.string.settings_title_advanced_settings,
                keywords = listOf("tilt", "gyro", "accelerometer", "motion"),
                targetRoute = MainRoute.SETTINGS_ADVANCED,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.LOW_LATENCY_AUDIO,
                titleRes = R.string.settings_title_low_latency_audio,
                subtitleRes = R.string.settings_description_low_latency_audio,
                categoryTitleRes = R.string.settings_title_advanced_settings,
                keywords = listOf("audio", "sound", "latency", "delay", "stutter"),
                targetRoute = MainRoute.SETTINGS_ADVANCED,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.LOW_LATENCY_VIDEO,
                titleRes = R.string.settings_title_low_latency_video,
                subtitleRes = R.string.settings_description_low_latency_video,
                categoryTitleRes = R.string.settings_title_advanced_settings,
                keywords = listOf("video", "input", "lag", "latency", "delay", "vulkan", "mailbox"),
                targetRoute = MainRoute.SETTINGS_ADVANCED,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.MAX_CACHE_SIZE,
                titleRes = R.string.settings_title_maximum_cache_usage,
                categoryTitleRes = R.string.settings_title_advanced_settings,
                keywords = listOf("cache", "temp", "storage", "limit"),
                targetRoute = MainRoute.SETTINGS_ADVANCED,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.DIRECT_GAME_LOAD,
                titleRes = R.string.settings_title_direct_game_load,
                subtitleRes = R.string.settings_description_direct_game_load,
                categoryTitleRes = R.string.settings_title_advanced_settings,
                keywords = listOf("direct load", "zip", "decompress"),
                targetRoute = MainRoute.SETTINGS_ADVANCED,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.RESET_SETTINGS,
                titleRes = R.string.settings_title_reset_settings,
                subtitleRes = R.string.settings_description_reset_settings,
                categoryTitleRes = R.string.settings_title_advanced_settings,
                keywords = listOf("reset", "factory", "default", "wipe"),
                targetRoute = MainRoute.SETTINGS_ADVANCED,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.LOGGING_SESSION,
                titleRes = R.string.logging_session_title,
                categoryTitleRes = R.string.settings_title_advanced_settings,
                keywords = listOf("log", "logging", "record", "debug", "diagnostics", "crash"),
                targetRoute = MainRoute.SETTINGS_ADVANCED,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.LIVE_LOGS,
                titleRes = R.string.settings_title_live_logs,
                categoryTitleRes = R.string.settings_title_advanced_settings,
                keywords =
                    listOf(
                        "live logs",
                        "console",
                        "logcat",
                        "core logs",
                        "vulkan logs",
                        "export logs",
                        "share logs",
                        "bug report",
                        "zip",
                        "diagnostics",
                    ),
                targetRoute = MainRoute.SETTINGS_ADVANCED,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.VERBOSE_NATIVE_LOGGING,
                titleRes = R.string.logging_verbose_title,
                subtitleRes = R.string.logging_verbose_subtitle,
                categoryTitleRes = R.string.settings_title_advanced_settings,
                keywords = listOf("verbose", "trace", "gles", "native log", "frame"),
                targetRoute = MainRoute.SETTINGS_ADVANCED,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.CLEAR_LOGS,
                titleRes = R.string.logging_clear_logs,
                categoryTitleRes = R.string.settings_title_advanced_settings,
                keywords = listOf("clear logs", "delete logs"),
                targetRoute = MainRoute.SETTINGS_ADVANCED,
            ),
            // Updates & About (Hub + About)
            SettingsSearchEntry(
                id = SettingsSearchIds.CHECK_UPDATES,
                titleRes = R.string.settings_title_check_updates,
                categoryTitleRes = R.string.settings_category_about,
                keywords = listOf("update", "version", "release", "github"),
                targetRoute = MainRoute.SETTINGS,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.AUTO_CHECK_UPDATES,
                titleRes = R.string.settings_title_auto_check_updates,
                subtitleRes = R.string.settings_description_auto_check_updates,
                categoryTitleRes = R.string.settings_category_about,
                keywords = listOf("update", "automatic", "startup"),
                targetRoute = MainRoute.SETTINGS,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.AUTO_CHECK_CORE_UPDATES,
                titleRes = R.string.settings_title_auto_check_core_updates,
                subtitleRes = R.string.settings_description_auto_check_core_updates,
                categoryTitleRes = R.string.settings_category_about,
                keywords = listOf("core", "update", "automatic", "startup"),
                targetRoute = MainRoute.SETTINGS,
            ),
            SettingsSearchEntry(
                id = SettingsSearchIds.ABOUT,
                titleRes = R.string.settings_title_about,
                subtitleRes = R.string.settings_description_about,
                categoryTitleRes = R.string.settings_category_about,
                keywords = listOf("about", "help", "license", "credits", "version", "github"),
                targetRoute = MainRoute.SETTINGS_ABOUT,
            ),
        )

    fun filter(
        context: Context,
        rawQuery: String,
        isSaveSyncSupported: Boolean,
    ): List<SettingsSearchEntry> {
        val query = rawQuery.trim()
        if (query.isEmpty()) return emptyList()

        val isVitaSupported =
            CoresSelection.supportedCoreConfigs(GameSystem.findById(SystemID.PSVITA.dbname)).isNotEmpty()

        return entries
            .asSequence()
            .filter { !it.requiresSaveSyncSupport || isSaveSyncSupported }
            .filter { !it.requiresVitaSupport || isVitaSupported }
            .mapNotNull { entry ->
                val score = matchScore(context, entry, query)
                if (score > 0) entry to score else null
            }
            .sortedWith(compareByDescending<Pair<SettingsSearchEntry, Int>> { it.second }.thenBy {
                context.getString(it.first.titleRes)
            })
            .map { it.first }
            .toList()
    }

    private fun matchScore(
        context: Context,
        entry: SettingsSearchEntry,
        query: String,
    ): Int {
        val title = context.getString(entry.titleRes)
        if (title.startsWith(query, ignoreCase = true)) return 4
        if (title.contains(query, ignoreCase = true)) return 3

        val subtitle = entry.subtitleRes?.let { context.getString(it) }
        if (subtitle?.contains(query, ignoreCase = true) == true) return 2

        val category = context.getString(entry.categoryTitleRes)
        if (category.contains(query, ignoreCase = true)) return 1
        if (entry.keywords.any { it.contains(query, ignoreCase = true) }) return 1

        return 0
    }
}
