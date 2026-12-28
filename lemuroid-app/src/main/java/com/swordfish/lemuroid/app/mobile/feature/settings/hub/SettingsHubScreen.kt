package com.swordfish.lemuroid.app.mobile.feature.settings.hub

import android.content.SharedPreferences
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.swordfish.lemuroid.app.shared.settings.GameSpeed
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavController
import com.swordfish.lemuroid.BuildConfig
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.main.MainRoute
import com.swordfish.lemuroid.app.mobile.feature.main.navigateToRoute
import com.swordfish.lemuroid.app.mobile.feature.main.navigateToSettingsRoute
import com.swordfish.lemuroid.app.mobile.feature.settings.SettingsManager
import com.swordfish.lemuroid.app.mobile.feature.settings.general.SettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.search.SettingsSearchIds
import com.swordfish.lemuroid.app.mobile.feature.settings.search.SettingsSearchRegistry
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.AppThemeOption
import com.swordfish.lemuroid.app.shared.retroachievements.RetroAchievementsPreferences
import com.swordfish.lemuroid.app.shared.settings.DisplayFilterCatalog
import com.swordfish.lemuroid.app.utils.android.ComposableLifecycle
import com.swordfish.lemuroid.app.utils.android.getGLSLVersion
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsMenuLink
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsPage
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSwitch
import com.swordfish.lemuroid.app.utils.android.settings.booleanPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.indexPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.intIndexPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.settingsHighlightTarget
import com.swordfish.lemuroid.app.utils.settings.safeGetString
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.storage.DirectoriesManager

@Composable
fun SettingsHubScreen(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel,
    navController: NavController,
    isSettingsSearchActive: Boolean = false,
    settingsSearchQuery: String = "",
    onSearchResultHandled: () -> Unit = {},
    isCheckingUpdates: Boolean = false,
    onCheckForUpdatesClick: () -> Unit = {},
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val state = viewModel.uiState.collectAsState(SettingsViewModel.State()).value
    val scanInProgress = viewModel.directoryScanInProgress.collectAsState(false).value
    val prefs = remember(context) { SharedPreferencesHelper.getSharedPreferences(context) }
    val raPrefs = remember(context) { RetroAchievementsPreferences(context) }
    var hubHighlightKey by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(hubHighlightKey) {
        if (hubHighlightKey != null) {
            delay(2200)
            hubHighlightKey = null
        }
    }

    var raRefreshTick by remember { mutableStateOf(0) }
    ComposableLifecycle { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) {
            viewModel.updatePermissions()
            raRefreshTick++
        }
    }

    if (isSettingsSearchActive && settingsSearchQuery.isNotBlank()) {
        val searchResults =
            remember(context, settingsSearchQuery, state.isSaveSyncSupported) {
                SettingsSearchRegistry.filter(
                    context = context,
                    rawQuery = settingsSearchQuery,
                    isSaveSyncSupported = state.isSaveSyncSupported,
                )
            }

        if (searchResults.isEmpty()) {
            Box(
                modifier = modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(id = R.string.settings_search_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LemuroidSettingsPage(modifier = modifier) {
                LemuroidCardSettingsGroup {
                    searchResults.forEach { entry ->
                        val categoryLabel = stringResource(id = entry.categoryTitleRes)
                        val subtitleText =
                            if (entry.subtitleRes != null) {
                                "$categoryLabel • ${stringResource(id = entry.subtitleRes)}"
                            } else {
                                stringResource(id = R.string.settings_search_in_category, categoryLabel)
                            }
                        LemuroidSettingsMenuLink(
                            title = { Text(text = stringResource(id = entry.titleRes)) },
                            subtitle = { Text(text = subtitleText) },
                            action = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            onClick = {
                                focusManager.clearFocus()
                                if (entry.targetRoute == MainRoute.SETTINGS) {
                                    onSearchResultHandled()
                                    hubHighlightKey = entry.id
                                } else {
                                    navController.navigateToSettingsRoute(
                                        route = entry.targetRoute,
                                        highlightId = entry.id,
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
        return
    }

    val themePrefKey = stringResource(id = R.string.pref_key_app_theme)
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

    val amoledState = booleanPreferenceState(R.string.pref_key_amoled_black, false)
    val themeLabel = stringResource(id = AppThemeOption.resolve(storedThemeKey).labelRes)
    val appearanceSubtitle =
        if (amoledState.value) {
            "$themeLabel • ${stringResource(id = R.string.settings_hub_summary_amoled_suffix)}"
        } else {
            themeLabel
        }

    val storageSubtitle =
        when {
            scanInProgress ->
                stringResource(id = R.string.settings_hub_summary_storage_rescanning)
            state.dataRootStatus == DirectoriesManager.DataRootStatus.CUSTOM_MISSING_ALL_FILES_ACCESS ||
                state.dataRootStatus == DirectoriesManager.DataRootStatus.CUSTOM_UNAVAILABLE ->
                stringResource(id = R.string.settings_hub_summary_storage_warning)
            state.currentDirectories.isEmpty() ->
                stringResource(id = R.string.settings_hub_summary_storage_no_folders)
            state.customDataFolderPath != null ->
                stringResource(id = R.string.settings_hub_summary_storage_folders_custom, state.currentDirectories.size)
            else ->
                stringResource(id = R.string.settings_hub_summary_storage_folders_default, state.currentDirectories.size)
        }

    val autosaveEnabled = booleanPreferenceState(R.string.pref_key_autosave, true).value
    val rewindEnabled = booleanPreferenceState(R.string.pref_key_rewind_enabled, false).value
    val fastForwardSpeedIndex =
        intIndexPreferenceState(R.string.pref_key_fast_forward_speed, GameSpeed.DEFAULT, GameSpeed.OPTIONS).value
    val gameSpeed = GameSpeed.OPTIONS.getOrElse(fastForwardSpeedIndex) { GameSpeed.DEFAULT }
    val gameplaySubtitle =
        buildString {
            append(stringResource(id = R.string.settings_title_enable_autosave))
            append(if (autosaveEnabled) ": On" else ": Off")
            append(" • ")
            append(stringResource(id = R.string.settings_group_rewind))
            append(if (rewindEnabled) ": On" else ": Off")
            append(" • ${GameSpeed.label(gameSpeed)}")
        }

    val isGles3 = remember(context) { context.getGLSLVersion() >= 3 }
    val hdModeEnabled = booleanPreferenceState(R.string.pref_key_hd_mode, false).value
    val filterKeys = remember { DisplayFilterCatalog.options.map { it.key } }
    val filterState = indexPreferenceState(R.string.pref_key_shader_filter, "auto", filterKeys)
    val activeFilterOption =
        DisplayFilterCatalog.resolveOption(filterKeys.getOrElse(filterState.value) { "auto" }, isGles3)
    val displaySubtitle =
        if (hdModeEnabled) {
            "${stringResource(id = R.string.settings_title_hd_mode)}: On"
        } else {
            "${stringResource(id = R.string.settings_title_hd_mode)}: Off • ${stringResource(id = activeFilterOption.labelRes)}"
        }

    val scraperModeValues =
        listOf(
            SettingsManager.SCRAPER_MODE_AUTOMATIC,
            SettingsManager.SCRAPER_MODE_MANUAL,
            SettingsManager.SCRAPER_MODE_DISABLED,
        )
    val scraperModeIndex =
        indexPreferenceState(
            R.string.pref_key_scraper_mode,
            SettingsManager.SCRAPER_MODE_AUTOMATIC,
            scraperModeValues,
        ).value
    val scraperModeLabels =
        listOf(
            stringResource(id = R.string.settings_scraper_mode_automatic),
            stringResource(id = R.string.settings_scraper_mode_manual),
            stringResource(id = R.string.settings_scraper_mode_disabled),
        )
    val scraperPriorityIndex =
        indexPreferenceState(
            R.string.pref_key_scraper_priority,
            "MIXED",
            listOf("SCREENSCRAPER", "IGDB", "MIXED"),
        ).value
    val scraperPriorityLabels =
        listOf(
            stringResource(id = R.string.settings_scraper_priority_screenscraper),
            stringResource(id = R.string.settings_scraper_priority_igdb),
            stringResource(id = R.string.settings_scraper_priority_mixed),
        )
    val scraperModeText = scraperModeLabels.getOrElse(scraperModeIndex) { scraperModeLabels.first() }
    val scraperSubtitle =
        if (scraperModeIndex == 2) {
            scraperModeText
        } else {
            "$scraperModeText • ${scraperPriorityLabels.getOrElse(scraperPriorityIndex) { scraperPriorityLabels.last() }}"
        }

    val raEnabled = booleanPreferenceState(RetroAchievementsPreferences.KEY_ENABLED, false).value
    val raSubtitle =
        remember(raEnabled, raRefreshTick) {
            val username = raPrefs.username
            val token = raPrefs.token
            when {
                !raEnabled -> context.getString(R.string.settings_hub_summary_ra_disabled)
                username.isNotEmpty() && token.isNotEmpty() ->
                    context.getString(R.string.settings_hub_summary_ra_connected, username)
                else -> context.getString(R.string.settings_hub_summary_ra_not_signed_in)
            }
        }

    LemuroidSettingsPage(modifier = modifier) {
        LemuroidCardSettingsGroup(
            title = { Text(text = stringResource(id = R.string.settings_hub_group_app_library)) },
        ) {
            SettingsHubCategoryRow(
                icon = Icons.Outlined.Folder,
                title = stringResource(id = R.string.settings_category_library_storage),
                subtitle = storageSubtitle,
                onClick = { navController.navigateToRoute(MainRoute.SETTINGS_STORAGE) },
            )
            SettingsHubCategoryRow(
                icon = Icons.Outlined.Palette,
                title = stringResource(id = R.string.settings_category_appearance),
                subtitle = appearanceSubtitle,
                onClick = { navController.navigateToRoute(MainRoute.SETTINGS_APPEARANCE) },
            )
        }

        LemuroidCardSettingsGroup(
            title = { Text(text = stringResource(id = R.string.settings_hub_group_emulation_controls)) },
        ) {
            SettingsHubCategoryRow(
                icon = Icons.Outlined.SportsEsports,
                title = stringResource(id = R.string.settings_category_gameplay),
                subtitle = gameplaySubtitle,
                onClick = { navController.navigateToRoute(MainRoute.SETTINGS_GAMEPLAY) },
            )
            SettingsHubCategoryRow(
                icon = Icons.Outlined.Tv,
                title = stringResource(id = R.string.settings_category_display),
                subtitle = displaySubtitle,
                onClick = { navController.navigateToRoute(MainRoute.SETTINGS_DISPLAY) },
            )
            SettingsHubCategoryRow(
                icon = Icons.Outlined.Gamepad,
                title = stringResource(id = R.string.settings_category_controls),
                subtitle = stringResource(id = R.string.settings_hub_summary_controls),
                onClick = { navController.navigateToRoute(MainRoute.SETTINGS_CONTROLS) },
            )
            SettingsHubCategoryRow(
                icon = Icons.Outlined.Memory,
                title = stringResource(id = R.string.settings_category_system),
                subtitle = stringResource(id = R.string.settings_hub_summary_system),
                onClick = { navController.navigateToRoute(MainRoute.SETTINGS_SYSTEM) },
            )
        }

        LemuroidCardSettingsGroup(
            title = { Text(text = stringResource(id = R.string.settings_hub_group_online)) },
        ) {
            SettingsHubCategoryRow(
                icon = Icons.Outlined.Collections,
                title = stringResource(id = R.string.settings_category_scraper),
                subtitle = scraperSubtitle,
                onClick = { navController.navigateToRoute(MainRoute.SETTINGS_SCRAPER) },
            )
            SettingsHubCategoryRow(
                icon = Icons.Outlined.EmojiEvents,
                title = stringResource(id = R.string.settings_category_retroachievements),
                subtitle = raSubtitle,
                onClick = { navController.navigateToRoute(MainRoute.SETTINGS_RETROACHIEVEMENTS) },
            )
        }

        LemuroidCardSettingsGroup(
            title = { Text(text = stringResource(id = R.string.settings_category_about)) },
        ) {
            LemuroidSettingsMenuLink(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.CHECK_UPDATES, hubHighlightKey),
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                    )
                },
                title = { Text(text = stringResource(id = R.string.settings_title_check_updates)) },
                subtitle = {
                    Text(
                        text =
                            stringResource(
                                id = R.string.settings_description_check_updates,
                                BuildConfig.VERSION_NAME,
                            ),
                    )
                },
                enabled = !isCheckingUpdates,
                action =
                    if (isCheckingUpdates) {
                        {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                            )
                        }
                    } else {
                        null
                    },
                onClick = onCheckForUpdatesClick,
            )
            LemuroidSettingsSwitch(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.AUTO_CHECK_UPDATES, hubHighlightKey),
                state = booleanPreferenceState(R.string.pref_key_auto_check_updates, true),
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.Update,
                        contentDescription = null,
                    )
                },
                title = { Text(text = stringResource(id = R.string.settings_title_auto_check_updates)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_auto_check_updates)) },
            )
            LemuroidSettingsSwitch(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.AUTO_CHECK_CORE_UPDATES, hubHighlightKey),
                state = booleanPreferenceState(R.string.pref_key_auto_check_core_updates, false),
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.Update,
                        contentDescription = null,
                    )
                },
                title = { Text(text = stringResource(id = R.string.settings_title_auto_check_core_updates)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_auto_check_core_updates)) },
            )
            SettingsHubCategoryRow(
                icon = Icons.Outlined.Info,
                title = stringResource(id = R.string.settings_title_about),
                subtitle = stringResource(id = R.string.settings_description_about),
                onClick = { navController.navigateToRoute(MainRoute.SETTINGS_ABOUT) },
            )
        }
    }
}

@Composable
private fun SettingsHubCategoryRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    LemuroidSettingsMenuLink(
        icon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
            )
        },
        title = { Text(text = title) },
        subtitle = { Text(text = subtitle) },
        action = {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        onClick = onClick,
    )
}
