package com.swordfish.lemuroid.app.mobile.feature.settings.appearance

import android.content.SharedPreferences
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.main.GridColumnsHelper
import com.swordfish.lemuroid.app.mobile.feature.main.CarouselCoverSize
import com.swordfish.lemuroid.app.mobile.feature.main.LibraryLayoutMigration
import com.swordfish.lemuroid.app.mobile.feature.main.PlatformGamesLayoutMode
import com.swordfish.lemuroid.app.mobile.feature.main.PlatformLayoutMode
import com.swordfish.lemuroid.app.mobile.feature.main.UiFullscreenMode
import com.swordfish.lemuroid.app.mobile.feature.settings.search.SettingsSearchIds
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.AppThemeOption
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.app.shared.covers.GameIcons
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsList
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsListMultiSelect
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsMenuLink
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsPage
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSwitch
import com.swordfish.lemuroid.app.utils.android.settings.booleanPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.indexPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.settingsHighlightTarget
import com.swordfish.lemuroid.app.utils.android.settings.stringsSetPreferenceState
import com.swordfish.lemuroid.app.utils.android.stringListResource
import com.swordfish.lemuroid.app.utils.settings.safeGetBoolean
import com.swordfish.lemuroid.app.utils.settings.safeGetString
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper

@Composable
fun AppearanceSettingsScreen(
    modifier: Modifier = Modifier,
    highlightKey: String? = null,
) {
    val context = LocalContext.current
    val prefs = remember(context) { SharedPreferencesHelper.getSharedPreferences(context) }
    val themePrefKey = stringResource(id = R.string.pref_key_app_theme)
    val amoledState = booleanPreferenceState(R.string.pref_key_amoled_black, false)
    val amoledSystemTrayState = booleanPreferenceState(R.string.pref_key_amoled_system_tray, amoledState.value)

    var previousAmoled by remember { mutableStateOf(amoledState.value) }
    LaunchedEffect(amoledState.value) {
        if (!previousAmoled && amoledState.value) {
            amoledSystemTrayState.value = true
        }
        previousAmoled = amoledState.value
    }

    var storedThemeKey by remember(prefs, themePrefKey) {
        mutableStateOf(prefs.safeGetString(themePrefKey, AppThemeOption.AUTO_KEY))
    }

    DisposableEffect(prefs, themePrefKey) {
        val listener =
            SharedPreferences.OnSharedPreferenceChangeListener { _, changedKey ->
                if (changedKey == null || changedKey == themePrefKey) {
                    storedThemeKey = prefs.safeGetString(themePrefKey, AppThemeOption.AUTO_KEY)
                }
            }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    val selectedOption = remember(storedThemeKey) { AppThemeOption.resolve(storedThemeKey) }
    val selectedScheme =
        remember(selectedOption, amoledState.value) {
            selectedOption.resolveColorScheme(context, amoledBlack = amoledState.value)
        }
    var showThemeDialog by remember { mutableStateOf(false) }

    LemuroidSettingsPage(modifier = modifier) {
        LemuroidCardSettingsGroup(
            title = { Text(text = stringResource(id = R.string.settings_group_theme_colors)) },
        ) {
            LemuroidSettingsMenuLink(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.APP_THEME, highlightKey),
                title = { Text(text = stringResource(id = R.string.settings_title_app_theme)) },
                subtitle = { Text(text = stringResource(id = selectedOption.labelRes)) },
                action = {
                    ThemePreviewSwatch(
                        scheme = selectedScheme,
                        modifier = Modifier.size(28.dp),
                    )
                },
                onClick = { showThemeDialog = true },
            )
            LemuroidSettingsSwitch(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.AMOLED_BLACK, highlightKey),
                state = amoledState,
                title = { Text(text = stringResource(id = R.string.settings_title_amoled_black)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_amoled_black)) },
            )
        }

        LemuroidCardSettingsGroup(
            title = { Text(text = stringResource(id = R.string.settings_group_library_grid)) },
        ) {
            LemuroidSettingsList(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.HANDHELD_COMPACT_MODE, highlightKey),
                state =
                    indexPreferenceState(
                        R.string.pref_key_handheld_compact_mode,
                        "auto",
                        stringListResource(R.array.pref_key_handheld_compact_mode_values),
                    ),
                title = { Text(text = stringResource(id = R.string.settings_title_handheld_compact_mode)) },
                items = stringListResource(R.array.pref_key_handheld_compact_mode_display_names),
            )
            LemuroidSettingsSwitch(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.ORIGINAL_COVER_GRID, highlightKey),
                state = booleanPreferenceState(R.string.pref_key_original_cover_grid, false),
                title = { Text(text = stringResource(id = R.string.settings_title_original_cover_grid)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_original_cover_grid)) },
            )
            val gameIconsMigrated =
                remember(prefs) {
                    GameIcons.ensureMigrated(context, prefs)
                    true
                }
            if (gameIconsMigrated) {
                val gameIconValues =
                    listOf(
                        GameIcons.OPTION_NINTENDO,
                        GameIcons.OPTION_JAVA,
                        GameIcons.OPTION_PSP_PS1,
                        GameIcons.OPTION_PSVITA,
                        GameIcons.OPTION_DREAMCAST,
                        GameIcons.OPTION_GAMECUBE,
                        GameIcons.OPTION_WII,
                    )
                val gameIconTitles =
                    listOf(
                        stringResource(id = R.string.settings_game_icons_nintendo),
                        stringResource(id = R.string.settings_game_icons_java),
                        stringResource(id = R.string.settings_game_icons_psp_ps1),
                        stringResource(id = R.string.settings_game_icons_psvita),
                        stringResource(id = R.string.settings_game_icons_dreamcast),
                        stringResource(id = R.string.settings_game_icons_gamecube),
                        stringResource(id = R.string.settings_game_icons_wii),
                    )
                val gameIconsState =
                    stringsSetPreferenceState(
                        R.string.pref_key_game_icons,
                        emptySet(),
                    )
                LemuroidSettingsListMultiSelect(
                    modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.GAME_ICONS, highlightKey),
                    state = gameIconsState,
                    title = { Text(text = stringResource(id = R.string.settings_title_game_icons)) },
                    subtitle = {
                        val labels =
                            gameIconValues.mapIndexedNotNull { index, value ->
                                if (gameIconsState.value.contains(value)) gameIconTitles[index] else null
                            }
                        Text(
                            text =
                                if (labels.isNotEmpty()) {
                                    labels.joinToString(", ")
                                } else {
                                    stringResource(id = R.string.settings_description_game_icons)
                                },
                        )
                    },
                    dialogSubtitle = {
                        Text(
                            text = stringResource(id = R.string.settings_description_game_icons),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    entryValues = gameIconValues,
                    entries = gameIconTitles,
                    confirmButton = stringResource(android.R.string.ok),
                )
            }
            val layoutMigrationApplied =
                remember(prefs) {
                    LibraryLayoutMigration.ensureMigrated(context, prefs)
                    true
                }
            val effectivePlatformHighlightKey =
                if (highlightKey == SettingsSearchIds.CAROUSEL_VIEW) {
                    SettingsSearchIds.PLATFORM_LAYOUT
                } else {
                    highlightKey
                }
            if (layoutMigrationApplied) {
                LemuroidSettingsList(
                    modifier =
                        Modifier.settingsHighlightTarget(
                            SettingsSearchIds.PLATFORM_LAYOUT,
                            effectivePlatformHighlightKey,
                        ),
                    state =
                        indexPreferenceState(
                            R.string.pref_key_platform_layout_mode,
                            PlatformLayoutMode.GRID.prefValue,
                            stringListResource(R.array.pref_key_platform_layout_mode_values),
                        ),
                    title = { Text(text = stringResource(id = R.string.settings_title_platform_layout)) },
                    items = stringListResource(R.array.pref_key_platform_layout_mode_display_names),
                )
                LemuroidSettingsList(
                    modifier =
                        Modifier.settingsHighlightTarget(
                            SettingsSearchIds.PLATFORM_GAMES_LAYOUT,
                            highlightKey,
                        ),
                    state =
                        indexPreferenceState(
                            R.string.pref_key_platform_games_layout_mode,
                            PlatformGamesLayoutMode.GRID.prefValue,
                            stringListResource(R.array.pref_key_platform_games_layout_mode_values),
                        ),
                    title = { Text(text = stringResource(id = R.string.settings_title_platform_games_layout)) },
                    items = stringListResource(R.array.pref_key_platform_games_layout_mode_display_names),
                )
            }
            LemuroidSettingsList(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.CAROUSEL_COVER_SIZE, highlightKey),
                state =
                    indexPreferenceState(
                        R.string.pref_key_carousel_cover_size,
                        CarouselCoverSize.MEDIUM.prefValue,
                        stringListResource(R.array.pref_key_carousel_cover_size_values),
                    ),
                title = { Text(text = stringResource(id = R.string.settings_title_carousel_cover_size)) },
                items = stringListResource(R.array.pref_key_carousel_cover_size_display_names),
            )
            LemuroidSettingsSwitch(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.AMOLED_SYSTEM_TRAY, highlightKey),
                state = amoledSystemTrayState,
                title = { Text(text = stringResource(id = R.string.settings_title_amoled_system_tray)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_amoled_system_tray)) },
            )
            val settingsConfiguration = LocalConfiguration.current
            val autoColumnsLabel = stringResource(id = R.string.grid_columns_auto)
            val portraitColumnOptions =
                remember(settingsConfiguration.screenWidthDp, settingsConfiguration.screenHeightDp) {
                    GridColumnsHelper.availablePortraitOptions(
                        settingsConfiguration.screenWidthDp,
                        settingsConfiguration.screenHeightDp,
                    )
                }
            val portraitColumnValues = remember(portraitColumnOptions) { portraitColumnOptions.map { it.toString() } }
            val portraitColumnLabels =
                portraitColumnOptions.map { count ->
                    if (count == GridColumnsHelper.AUTO) {
                        autoColumnsLabel
                    } else {
                        stringResource(id = R.string.grid_columns_count, count)
                    }
                }
            LemuroidSettingsList(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.GRID_COLUMNS_PORTRAIT, highlightKey),
                state =
                    indexPreferenceState(
                        R.string.pref_key_grid_columns_portrait,
                        GridColumnsHelper.AUTO.toString(),
                        portraitColumnValues,
                    ),
                title = { Text(text = stringResource(id = R.string.settings_title_grid_columns_portrait)) },
                items = portraitColumnLabels,
            )
            val landscapeColumnOptions =
                remember(settingsConfiguration.screenWidthDp, settingsConfiguration.screenHeightDp) {
                    GridColumnsHelper.availableLandscapeOptions(
                        settingsConfiguration.screenWidthDp,
                        settingsConfiguration.screenHeightDp,
                    )
                }
            val landscapeColumnValues = remember(landscapeColumnOptions) { landscapeColumnOptions.map { it.toString() } }
            val landscapeColumnLabels =
                landscapeColumnOptions.map { count ->
                    if (count == GridColumnsHelper.AUTO) {
                        autoColumnsLabel
                    } else {
                        stringResource(id = R.string.grid_columns_count, count)
                    }
                }
            LemuroidSettingsList(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.GRID_COLUMNS_LANDSCAPE, highlightKey),
                state =
                    indexPreferenceState(
                        R.string.pref_key_grid_columns_landscape,
                        GridColumnsHelper.AUTO.toString(),
                        landscapeColumnValues,
                    ),
                title = { Text(text = stringResource(id = R.string.settings_title_grid_columns_landscape)) },
                items = landscapeColumnLabels,
            )
            val defaultFullscreenMode =
                remember(prefs) {
                    val modeKey = context.getString(R.string.pref_key_ui_fullscreen_orientation)
                    val legacyKey = context.getString(R.string.pref_key_ui_fullscreen_mode)
                    if (!prefs.contains(modeKey) && prefs.contains(legacyKey)) {
                        val migrated =
                            if (prefs.safeGetBoolean(legacyKey, true)) {
                                UiFullscreenMode.LANDSCAPE
                            } else {
                                UiFullscreenMode.OFF
                            }
                        prefs.edit().putString(modeKey, migrated).apply()
                    }
                    UiFullscreenMode.DEFAULT
                }
            LemuroidSettingsList(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.UI_FULLSCREEN_MODE, highlightKey),
                state =
                    indexPreferenceState(
                        R.string.pref_key_ui_fullscreen_orientation,
                        defaultFullscreenMode,
                        stringListResource(R.array.pref_key_ui_fullscreen_orientation_values),
                    ),
                title = { Text(text = stringResource(id = R.string.settings_title_ui_fullscreen_mode)) },
                items = stringListResource(R.array.pref_key_ui_fullscreen_orientation_display_names),
            )
            LemuroidSettingsSwitch(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.HIDE_TOP_BAR_ON_SCROLL, highlightKey),
                state = booleanPreferenceState(R.string.pref_key_hide_top_bar_on_scroll, true),
                title = { Text(text = stringResource(id = R.string.settings_title_hide_top_bar_on_scroll)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_hide_top_bar_on_scroll)) },
            )
            LemuroidSettingsSwitch(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.UI_LAUNCH_ANIMATIONS, highlightKey),
                state = booleanPreferenceState(R.string.pref_key_ui_launch_animations, false),
                title = { Text(text = stringResource(id = R.string.settings_title_ui_launch_animations)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_ui_launch_animations)) },
            )
        }

        LemuroidCardSettingsGroup(
            title = { Text(text = stringResource(id = R.string.settings_group_home_screen)) },
        ) {
            LemuroidSettingsSwitch(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.HOME_SHOW_TOP_RATED, highlightKey),
                state = booleanPreferenceState(R.string.pref_key_home_show_top_rated, true),
                title = { Text(text = stringResource(id = R.string.settings_title_home_show_top_rated)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_home_show_top_rated)) },
            )
            LemuroidSettingsSwitch(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.HOME_SHOW_COLLECTIONS, highlightKey),
                state = booleanPreferenceState(R.string.pref_key_home_show_collections, true),
                title = { Text(text = stringResource(id = R.string.settings_title_home_show_collections)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_home_show_collections)) },
            )
            LemuroidSettingsSwitch(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.HOME_SHOW_DISCOVER, highlightKey),
                state = booleanPreferenceState(R.string.pref_key_home_show_discover, true),
                title = { Text(text = stringResource(id = R.string.settings_title_home_show_discover)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_home_show_discover)) },
            )
            LemuroidSettingsSwitch(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.HOME_SHOW_PLAY_ACTIVITY, highlightKey),
                state = booleanPreferenceState(R.string.pref_key_home_show_play_activity, true),
                title = { Text(text = stringResource(id = R.string.settings_title_home_show_play_activity)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_home_show_play_activity)) },
            )
            LemuroidSettingsSwitch(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.HOME_SHOW_LIBRARY_STATS, highlightKey),
                state = booleanPreferenceState(R.string.pref_key_home_show_library_stats, true),
                title = { Text(text = stringResource(id = R.string.settings_title_home_show_library_stats)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_home_show_library_stats)) },
            )
        }
    }

    if (showThemeDialog) {
        ThemePickerDialog(
            selectedOption = selectedOption,
            amoledBlack = amoledState.value,
            onSelect = { option ->
                storedThemeKey = option.key
                prefs.edit().putString(themePrefKey, option.key).apply()
            },
            onDismiss = { showThemeDialog = false },
        )
    }
}

@Composable
private fun ThemePickerDialog(
    selectedOption: AppThemeOption,
    amoledBlack: Boolean,
    onSelect: (AppThemeOption) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val options = remember { AppThemeOption.availableOptions() }
    val scrollState = rememberScrollState()

    LemuroidAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(id = R.string.theme_dialog_title)) },
        text = {
            val isCompactHeight = LocalConfiguration.current.screenHeightDp < 500
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 2.dp else 4.dp),
            ) {
                options.forEach { option ->
                    val optionScheme =
                        remember(option, amoledBlack) {
                            option.resolveColorScheme(context, amoledBlack = amoledBlack)
                        }
                    val isSelected = option == selectedOption
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .selectable(
                                    selected = isSelected,
                                    onClick = { onSelect(option) },
                                    role = Role.RadioButton,
                                )
                                .padding(horizontal = 8.dp, vertical = if (isCompactHeight) 6.dp else 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ThemePreviewSwatch(
                            scheme = optionScheme,
                            modifier = Modifier.size(32.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(id = option.labelRes),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            if (option == AppThemeOption.DYNAMIC) {
                                Text(
                                    text = stringResource(id = R.string.theme_option_dynamic_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        RadioButton(
                            selected = isSelected,
                            onClick = null,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(id = R.string.ok))
            }
        },
    )
}

@Composable
private fun ThemePreviewSwatch(
    scheme: ColorScheme,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val diameter = size.minDimension
        val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
        val arcSize = Size(diameter, diameter)

        drawArc(
            color = scheme.primary,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = topLeft,
            size = arcSize,
        )
        drawArc(
            color = scheme.primaryContainer,
            startAngle = 90f,
            sweepAngle = 90f,
            useCenter = true,
            topLeft = topLeft,
            size = arcSize,
        )
        drawArc(
            color = scheme.surfaceContainerHigh,
            startAngle = 0f,
            sweepAngle = 90f,
            useCenter = true,
            topLeft = topLeft,
            size = arcSize,
        )
        drawCircle(
            color = scheme.outline.copy(alpha = 0.7f),
            radius = diameter / 2f,
            style = Stroke(width = 1.5.dp.toPx()),
        )
    }
}
