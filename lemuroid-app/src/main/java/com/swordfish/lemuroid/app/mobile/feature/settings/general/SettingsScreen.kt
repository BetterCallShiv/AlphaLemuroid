package com.swordfish.lemuroid.app.mobile.feature.settings.general

import android.content.SharedPreferences
import android.net.Uri
import android.provider.DocumentsContract
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavController
import coil.imageLoader
import com.swordfish.lemuroid.BuildConfig
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.main.GridColumnsHelper
import com.swordfish.lemuroid.app.mobile.feature.main.MainRoute
import com.swordfish.lemuroid.app.mobile.feature.main.navigateToRoute
import com.swordfish.lemuroid.app.mobile.feature.main.UiFullscreenMode
import com.swordfish.lemuroid.app.mobile.feature.settings.SettingsManager
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.AppThemeOption
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.DisplayFilterSheet
import com.swordfish.lemuroid.app.shared.library.LibraryIndexScheduler
import com.swordfish.lemuroid.app.shared.scraper.BatchScraperScheduler
import com.swordfish.lemuroid.app.shared.settings.DisplayFilterCatalog
import com.swordfish.lemuroid.app.shared.settings.HDModeQuality
import com.swordfish.lemuroid.app.utils.android.ComposableLifecycle
import com.swordfish.lemuroid.app.utils.android.getGLSLVersion
import com.swordfish.lemuroid.app.utils.android.rememberAllFilesAccessLauncher
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsList
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsListMultiSelect
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsMenuLink
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsPage
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSlider
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSwitch
import com.swordfish.lemuroid.app.utils.android.settings.booleanPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.indexPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.intIndexPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.intPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.stringsSetPreferenceState
import com.swordfish.lemuroid.app.utils.android.stringListResource
import com.swordfish.lemuroid.app.utils.settings.safeGetBoolean
import com.swordfish.lemuroid.app.utils.settings.safeGetString
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.scraper.MediaQuality
import com.swordfish.lemuroid.lib.scraper.MediaStorageManager
import com.swordfish.lemuroid.lib.scraper.ScreenScraperClient
import com.swordfish.lemuroid.lib.storage.DataFolderMigrationManager
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@androidx.annotation.StringRes
private fun MediaStorageManager.MediaType.labelRes(): Int =
    when (this) {
        MediaStorageManager.MediaType.BOXART -> R.string.media_type_boxart
        MediaStorageManager.MediaType.BOXART_BACK -> R.string.media_type_boxart_back
        MediaStorageManager.MediaType.BANNERS -> R.string.media_type_banners
        MediaStorageManager.MediaType.FANART -> R.string.media_type_fanart
        MediaStorageManager.MediaType.LOGOS -> R.string.media_type_logos
        MediaStorageManager.MediaType.SCREENSHOTS -> R.string.media_type_screenshots
        MediaStorageManager.MediaType.TITLES -> R.string.settings_media_source_sstitle
        MediaStorageManager.MediaType.VIDEOS -> R.string.settings_media_source_video
        MediaStorageManager.MediaType.MANUALS -> R.string.media_type_manuals
    }

@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel,
    navController: NavController,
    isCheckingUpdates: Boolean = false,
    onCheckForUpdatesClick: () -> Unit = {},
) {
    val state =
        viewModel.uiState
            .collectAsState(SettingsViewModel.State())
            .value

    val scanInProgress =
        viewModel.directoryScanInProgress
            .collectAsState(false)
            .value

    val indexingInProgress =
        viewModel.indexingInProgress
            .collectAsState(false)
            .value

    val anyOperationInProgress =
        viewModel.anyBackgroundOperationInProgress
            .collectAsState(false)
            .value

    val dataFolderState by viewModel.dataFolderUiState.collectAsState()
    val context = LocalContext.current

    val dataFolderPickerLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocumentTree(),
        ) { pickedUri ->
            if (pickedUri != null) {
                viewModel.onChangeDataFolderPicked(pickedUri)
            }
        }

    LaunchedEffect(dataFolderState.successMessage) {
        val message = dataFolderState.successMessage
        if (!message.isNullOrBlank()) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            viewModel.consumeSuccessMessage()
        }
    }

    ComposableLifecycle { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) {
            viewModel.updatePermissions()
        }
    }

    val requestAllFilesAccess =
        rememberAllFilesAccessLauncher {
            viewModel.updatePermissions()
        }

    LemuroidSettingsPage(modifier = modifier) {
        RomsSettings(
            state = state,
            onAddFolder = { viewModel.changeLocalStorageFolder() },
            onRemoveFolder = { viewModel.removeFolder(it) },
            onAllFilesAccessClick = requestAllFilesAccess,
            indexingInProgress = indexingInProgress,
            scanInProgress = scanInProgress,
        )
        DataFolderSettings(
            state = state,
            isBusy = anyOperationInProgress || dataFolderState.isInspecting || dataFolderState.isMigrating,
            onChangeFolderClick = {
                if (!state.hasAllFilesAccess) {
                    viewModel.requestAllFilesDialog()
                } else {
                    runCatching { dataFolderPickerLauncher.launch(null) }
                        .onFailure { viewModel.onDataFolderPickerUnavailable() }
                }
            },
            onResetFolderClick = { viewModel.requestResetDataFolderToDefault() },
            onResolveWarningClick = requestAllFilesAccess,
        )
        AppearanceSettings()
        GeneralSettings(navController)
        ScraperSettings(
            customDataFolderPath = state.customDataFolderPath,
            viewModel = viewModel,
        )
        RetroAchievementsSettings()
        InputSettings(navController = navController)
        MiscSettings(
            indexingInProgress = indexingInProgress,
            isSaveSyncSupported = state.isSaveSyncSupported,
            navController = navController,
        )
        AboutSettings(
            navController = navController,
            isCheckingUpdates = isCheckingUpdates,
            onCheckForUpdatesClick = onCheckForUpdatesClick,
        )
    }

    DataFolderDialogs(
        uiState = dataFolderState,
        onGrantAllFilesAccess = {
            viewModel.dismissAllFilesDialog()
            requestAllFilesAccess()
        },
        onDismissAllFilesDialog = { viewModel.dismissAllFilesDialog() },
        onConfirmMove = { resolution -> viewModel.confirmPendingMigration(resolution) },
        onConfirmUnreachableSwitch = { viewModel.confirmUnreachableSwitch() },
        onCancelMove = { viewModel.cancelPendingMigration() },
        onCancelRunningMigration = { viewModel.cancelRunningMigration() },
        onDismissError = { viewModel.dismissError() },
    )
}

@Composable
private fun AboutSettings(
    navController: NavController,
    isCheckingUpdates: Boolean,
    onCheckForUpdatesClick: () -> Unit,
) {
    LemuroidCardSettingsGroup(
        title = { Text(text = stringResource(id = R.string.settings_category_about)) },
    ) {
        LemuroidSettingsMenuLink(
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
            state = booleanPreferenceState(R.string.pref_key_auto_check_updates, true),
            title = { Text(text = stringResource(id = R.string.settings_title_auto_check_updates)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_auto_check_updates)) },
        )
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.settings_title_about)) },
            subtitle = {
                Text(
                    text = stringResource(id = R.string.settings_description_about),
                )
            },
            onClick = { navController.navigateToRoute(MainRoute.SETTINGS_ABOUT) },
        )
    }
}

@Composable
private fun MiscSettings(
    indexingInProgress: Boolean,
    isSaveSyncSupported: Boolean,
    navController: NavController,
) {
    LemuroidCardSettingsGroup(
        title = { Text(text = stringResource(id = R.string.settings_category_misc)) },
    ) {
        if (isSaveSyncSupported) {
            LemuroidSettingsMenuLink(
                title = { Text(text = stringResource(id = R.string.settings_title_save_sync)) },
                subtitle = {
                    Text(text = stringResource(id = R.string.settings_description_save_sync))
                },
                onClick = { navController.navigateToRoute(MainRoute.SETTINGS_SAVE_SYNC) },
            )
        }
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.settings_title_backup_restore)) },
            subtitle = {
                Text(text = stringResource(id = R.string.settings_description_backup_restore))
            },
            onClick = { navController.navigateToRoute(MainRoute.SETTINGS_BACKUP_RESTORE) },
        )
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.settings_title_open_cores_selection)) },
            subtitle = {
                Text(text = stringResource(id = R.string.settings_description_open_cores_selection))
            },
            onClick = { navController.navigateToRoute(MainRoute.SETTINGS_CORES_SELECTION) },
        )
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.settings_title_display_bios_info)) },
            subtitle = {
                Text(text = stringResource(id = R.string.settings_description_display_bios_info))
            },
            enabled = !indexingInProgress,
            onClick = { navController.navigateToRoute(MainRoute.SETTINGS_BIOS) },
        )
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.settings_title_advanced_settings)) },
            subtitle = {
                Text(text = stringResource(id = R.string.settings_description_advanced_settings))
            },
            onClick = { navController.navigateToRoute(MainRoute.SETTINGS_ADVANCED) },
        )
    }
}

@Composable
private fun InputSettings(navController: NavController) {
    LemuroidCardSettingsGroup(
        title = { Text(text = stringResource(id = R.string.settings_category_input)) },
    ) {
        LemuroidSettingsList(
            state =
                indexPreferenceState(
                    R.string.pref_key_touch_hud_style,
                    "default",
                    stringListResource(R.array.pref_key_touch_hud_style_values),
                ),
            title = {
                Text(text = stringResource(id = R.string.settings_title_touch_hud_style))
            },
            items = stringListResource(R.array.pref_key_touch_hud_style_display_names),
        )
        LemuroidSettingsList(
            state =
                indexPreferenceState(
                    R.string.pref_key_haptic_feedback_mode,
                    "press",
                    stringListResource(R.array.pref_key_haptic_feedback_mode_values),
                ),
            title = {
                Text(text = stringResource(id = R.string.settings_title_enable_touch_feedback))
            },
            items = stringListResource(R.array.pref_key_haptic_feedback_mode_display_names),
        )
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.settings_title_gamepad_settings)) },
            subtitle = {
                Text(text = stringResource(id = R.string.settings_description_gamepad_settings))
            },
            onClick = { navController.navigateToRoute(MainRoute.SETTINGS_INPUT_DEVICES) },
        )
    }
}

@androidx.annotation.StringRes
private fun MediaQuality.labelRes(): Int =
    when (this) {
        MediaQuality.LOW -> R.string.settings_media_quality_low
        MediaQuality.MEDIUM -> R.string.settings_media_quality_medium
        MediaQuality.MAX -> R.string.settings_media_quality_max
    }

private data class MediaQualitySettingItem(
    val keyRes: Int,
    val labelRes: Int,
    val descRes: Int,
)

private val MEDIA_QUALITY_ITEMS = listOf(
    MediaQualitySettingItem(
        R.string.pref_key_box_art_quality,
        R.string.settings_media_quality_box_art,
        R.string.settings_media_quality_box_art_desc,
    ),
    MediaQualitySettingItem(
        R.string.pref_key_banner_quality,
        R.string.settings_media_quality_banner,
        R.string.settings_media_quality_banner_desc,
    ),
    MediaQualitySettingItem(
        R.string.pref_key_logo_quality,
        R.string.settings_media_quality_logo,
        R.string.settings_media_quality_logo_desc,
    ),
    MediaQualitySettingItem(
        R.string.pref_key_screenshot_quality,
        R.string.settings_media_quality_screenshots,
        R.string.settings_media_quality_screenshots_desc,
    ),
    MediaQualitySettingItem(
        R.string.pref_key_title_screen_quality,
        R.string.settings_media_quality_titles,
        R.string.settings_media_quality_titles_desc,
    ),
    MediaQualitySettingItem(
        R.string.pref_key_fanart_quality,
        R.string.settings_media_quality_fanart,
        R.string.settings_media_quality_fanart_desc,
    ),
    MediaQualitySettingItem(
        R.string.pref_key_video_quality,
        R.string.settings_media_quality_video,
        R.string.settings_media_quality_video_desc,
    ),
)

@Composable
private fun ScraperSettings(
    customDataFolderPath: String?,
    viewModel: SettingsViewModel,
) {
    val context = LocalContext.current
    val prefs = remember { SharedPreferencesHelper.getSharedPreferences(context) }
    var username by remember {
        mutableStateOf(
            prefs.getString(context.getString(R.string.pref_key_screenscraper_user), "") ?: ""
        )
    }
    var password by remember {
        mutableStateOf(
            prefs.getString(context.getString(R.string.pref_key_screenscraper_password), "") ?: ""
        )
    }
    var threads by remember {
        mutableStateOf(
            ScreenScraperClient.getConfiguredApiThreads(context).toString()
        )
    }
    var showDialog by remember { mutableStateOf(false) }
    var showMediaQualityDialog by remember { mutableStateOf(false) }
    var showMediaStorageDialog by remember { mutableStateOf(false) }
    var showClearAllConfirmDialog by remember { mutableStateOf(false) }
    val mediaStorageManager = remember { MediaStorageManager(context.applicationContext) }
    val coroutineScope = rememberCoroutineScope()
    var storageStats by remember { mutableStateOf(MediaStorageManager.MediaStorageStats()) }
    var scrapedMetadataCount by remember { mutableIntStateOf(0) }
    var statsLoaded by remember { mutableStateOf(false) }
    var isCalculatingStorage by remember { mutableStateOf(true) }
    var isClearingMedia by remember { mutableStateOf(false) }
    var hasMediaFiles by remember { mutableStateOf(false) }
    var storageScanJob by remember { mutableStateOf<Job?>(null) }

    fun refreshStorageStats(force: Boolean = false) {
        if (!force && storageScanJob?.isActive == true) return
        if (force) {
            storageScanJob?.cancel()
        }
        isCalculatingStorage = true
        storageScanJob =
            coroutineScope.launch {
                try {
                    val quickHasMedia =
                        withContext(Dispatchers.IO) {
                            mediaStorageManager.hasAnyMedia()
                        }
                    val dbCount = viewModel.countScrapedMetadata()
                    scrapedMetadataCount = dbCount
                    hasMediaFiles = quickHasMedia
                    if (!quickHasMedia) {
                        storageStats = MediaStorageManager.MediaStorageStats()
                        statsLoaded = true
                        return@launch
                    }
                    val updatedStats = mediaStorageManager.calculateStorageStatsAsync()
                    storageStats = updatedStats
                    hasMediaFiles = updatedStats.fileCount > 0
                    scrapedMetadataCount = viewModel.countScrapedMetadata()
                    statsLoaded = true
                } finally {
                    if (storageScanJob == kotlin.coroutines.coroutineContext[Job]) {
                        isCalculatingStorage = false
                    }
                }
            }
    }

    fun clearMediaWithFeedback(action: suspend () -> Unit) {
        if (isClearingMedia) return
        isClearingMedia = true
        coroutineScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    action()
                }
                Toast.makeText(
                    context,
                    context.getString(R.string.toast_media_cleared),
                    Toast.LENGTH_SHORT,
                ).show()
                refreshStorageStats(force = true)
            } finally {
                isClearingMedia = false
            }
        }
    }

    LaunchedEffect(customDataFolderPath) {
        refreshStorageStats(force = true)
    }

    val scraperModeValues =
        listOf(
            SettingsManager.SCRAPER_MODE_AUTOMATIC,
            SettingsManager.SCRAPER_MODE_MANUAL,
            SettingsManager.SCRAPER_MODE_DISABLED,
        )
    val scraperModeState =
        indexPreferenceState(
            R.string.pref_key_scraper_mode,
            SettingsManager.SCRAPER_MODE_AUTOMATIC,
            scraperModeValues,
        )
    val scraperEnabled = scraperModeState.value != 2

    LemuroidCardSettingsGroup(
        title = { Text(text = stringResource(id = R.string.settings_category_scraper)) },
    ) {
        LemuroidSettingsList(
            state = scraperModeState,
            title = { Text(text = stringResource(id = R.string.settings_title_scraper_mode)) },
            items = listOf(
                stringResource(id = R.string.settings_scraper_mode_automatic),
                stringResource(id = R.string.settings_scraper_mode_manual),
                stringResource(id = R.string.settings_scraper_mode_disabled),
            ),
            onItemSelected = { index, _ ->
                if (index == 2) {
                    BatchScraperScheduler.cancelBatchScrape(context.applicationContext)
                }
            },
        )

        LemuroidSettingsList(
            enabled = scraperEnabled,
            state = indexPreferenceState(
                R.string.pref_key_scraper_priority,
                "MIXED",
                listOf("SCREENSCRAPER", "IGDB", "MIXED"),
            ),
            title = { Text(text = stringResource(id = R.string.settings_title_scraper_priority)) },
            items = listOf(
                stringResource(id = R.string.settings_scraper_priority_screenscraper),
                stringResource(id = R.string.settings_scraper_priority_igdb),
                stringResource(id = R.string.settings_scraper_priority_mixed),
            ),
        )

        LemuroidSettingsMenuLink(
            enabled = scraperEnabled,
            title = { Text(text = stringResource(id = R.string.settings_title_screenscraper_account)) },
            subtitle = {
                val threadCount = threads.toIntOrNull() ?: ScreenScraperClient.DEFAULT_API_THREADS
                val threadLabel = if (threadCount == 1) "1 thread" else "$threadCount threads"
                Text(
                    text = if (username.isNotBlank()) {
                        "Logged in as: $username ($threadLabel)"
                    } else {
                        "${stringResource(id = R.string.settings_description_screenscraper_account)} ($threadLabel)"
                    },
                )
            },
            onClick = { showDialog = true },
        )

        LemuroidSettingsList(
            enabled = scraperEnabled,
            state = indexPreferenceState(
                R.string.pref_key_screenscraper_box_art_format,
                "2D",
                listOf("2D", "3D"),
            ),
            title = { Text(text = stringResource(id = R.string.settings_title_box_art_format)) },
            items = listOf(
                stringResource(id = R.string.settings_box_art_format_2d),
                stringResource(id = R.string.settings_box_art_format_3d),
            ),
        )

        val mediaQualityKeys = remember(context) {
            MEDIA_QUALITY_ITEMS.map { context.getString(it.keyRes) }
        }
        fun readMediaQualities(): List<MediaQuality> =
            mediaQualityKeys.map { key ->
                MediaQuality.fromPreference(prefs.safeGetString(key, MediaQuality.MAX.prefValue))
            }
        var selectedQualities by remember(prefs, mediaQualityKeys) {
            mutableStateOf(readMediaQualities())
        }
        DisposableEffect(prefs, mediaQualityKeys) {
            val keySet = mediaQualityKeys.toSet()
            val listener =
                SharedPreferences.OnSharedPreferenceChangeListener { _, changedKey ->
                    if (changedKey == null || changedKey in keySet) {
                        selectedQualities = readMediaQualities()
                    }
                }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            onDispose {
                prefs.unregisterOnSharedPreferenceChangeListener(listener)
            }
        }
        val firstQuality = selectedQualities.firstOrNull() ?: MediaQuality.MAX
        val mediaQualitySummary =
            if (selectedQualities.all { it == firstQuality }) {
                stringResource(
                    R.string.settings_media_quality_summary_all,
                    stringResource(firstQuality.labelRes()),
                )
            } else {
                stringResource(
                    R.string.settings_media_quality_summary_custom,
                    selectedQualities.count { it == MediaQuality.MAX },
                    selectedQualities.count { it == MediaQuality.MEDIUM },
                    selectedQualities.count { it == MediaQuality.LOW },
                )
            }

        LemuroidSettingsMenuLink(
            enabled = scraperEnabled,
            title = { Text(text = stringResource(id = R.string.settings_title_media_quality)) },
            subtitle = { Text(text = mediaQualitySummary) },
            onClick = { showMediaQualityDialog = true },
        )

        val mediaValues = listOf("banner", "ss", "sstitle", "video", "fanart")
        val mediaTitles = listOf(
            stringResource(id = R.string.settings_media_source_banner),
            stringResource(id = R.string.settings_media_source_ss),
            stringResource(id = R.string.settings_media_source_sstitle),
            stringResource(id = R.string.settings_media_source_video),
            stringResource(id = R.string.settings_media_source_fanart),
        )
        val mediaState = stringsSetPreferenceState(
            R.string.pref_key_screenscraper_media_sources,
            emptySet(),
        )
        LemuroidSettingsListMultiSelect(
            enabled = scraperEnabled,
            state = mediaState,
            title = { Text(text = stringResource(id = R.string.settings_title_media_sources)) },
            subtitle = {
                val labels = mediaValues.mapIndexedNotNull { index, value ->
                    if (mediaState.value.contains(value)) mediaTitles[index] else null
                }
                Text(
                    text = if (labels.isNotEmpty()) labels.joinToString(", ") else stringResource(R.string.none),
                )
            },
            entryValues = mediaValues,
            entries = mediaTitles,
            confirmButton = stringResource(android.R.string.ok),
        )

        LemuroidSettingsSwitch(
            enabled = scraperEnabled,
            state = booleanPreferenceState(R.string.pref_key_autoplay_video_preview, false),
            title = { Text(text = stringResource(id = R.string.settings_title_autoplay_video_preview)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_autoplay_video_preview)) },
        )

        val enableGameManuals = booleanPreferenceState(R.string.pref_key_enable_game_manuals, true)
        LemuroidSettingsSwitch(
            enabled = scraperEnabled,
            state = enableGameManuals,
            title = { Text(text = stringResource(id = R.string.settings_title_game_manuals)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_game_manuals)) },
        )

        val manualLanguageValues = listOf("ask", "auto_en", "jp", "fr", "de", "sp", "br", "it", "nl")
        val manualLanguageTitles = listOf(
            stringResource(id = R.string.settings_manual_lang_ask),
            stringResource(id = R.string.settings_manual_lang_english),
            stringResource(id = R.string.settings_manual_lang_japanese),
            stringResource(id = R.string.settings_manual_lang_french),
            stringResource(id = R.string.settings_manual_lang_german),
            stringResource(id = R.string.settings_manual_lang_spanish),
            stringResource(id = R.string.settings_manual_lang_portuguese),
            stringResource(id = R.string.settings_manual_lang_italian),
            stringResource(id = R.string.settings_manual_lang_dutch),
        )
        LemuroidSettingsList(
            enabled = scraperEnabled && enableGameManuals.value,
            state = indexPreferenceState(
                R.string.pref_key_manual_language,
                "auto_en",
                manualLanguageValues,
            ),
            title = { Text(text = stringResource(id = R.string.settings_title_manual_language)) },
            items = manualLanguageTitles,
        )

        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.settings_title_media_storage)) },
            subtitle = {
                val formatted =
                    when {
                        isClearingMedia -> stringResource(id = R.string.settings_media_storage_clearing)
                        isCalculatingStorage && !statsLoaded -> stringResource(id = R.string.settings_media_storage_calculating)
                        storageStats.fileCount > 0 ->
                            stringResource(
                                id = R.string.settings_media_storage_summary,
                                Formatter.formatShortFileSize(context, storageStats.totalBytes),
                                storageStats.fileCount,
                            )
                        scrapedMetadataCount > 0 ->
                            stringResource(
                                id = R.string.settings_media_storage_metadata_present,
                                scrapedMetadataCount,
                            )
                        else -> stringResource(id = R.string.settings_media_storage_empty)
                    }
                Text(text = formatted)
            },
            onClick = {
                showMediaStorageDialog = true
                if (!isClearingMedia) {
                    refreshStorageStats(force = false)
                }
            },
        )
    }

    if (showMediaStorageDialog) {
        val totalFormatted = Formatter.formatShortFileSize(context, storageStats.totalBytes)
        var expandedSystems by remember { mutableStateOf<Set<String>>(emptySet()) }

        LemuroidAlertDialog(
            onDismissRequest = {
                if (!isClearingMedia) {
                    showMediaStorageDialog = false
                }
            },
            title = { Text(text = stringResource(R.string.settings_title_media_storage)) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (isClearingMedia) {
                        Text(
                            text = stringResource(R.string.settings_media_storage_clearing),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else if (isCalculatingStorage && !statsLoaded) {
                        Text(
                            text = stringResource(R.string.settings_media_storage_calculating),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else {
                        if (isCalculatingStorage) {
                            Text(
                                text = stringResource(R.string.settings_media_storage_updating),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                        Text(
                            text = when {
                                storageStats.fileCount > 0 ->
                                    stringResource(
                                        R.string.settings_media_storage_summary,
                                        totalFormatted,
                                        storageStats.fileCount,
                                    )
                                scrapedMetadataCount > 0 ->
                                    stringResource(
                                        R.string.settings_media_storage_metadata_present,
                                        scrapedMetadataCount,
                                    )
                                else ->
                                    stringResource(R.string.settings_media_storage_empty)
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    if (storageStats.perSystemBytes.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(8.dp))

                        storageStats.perSystemBytes.forEach { (systemId, bytes) ->
                            val systemLabel = runCatching {
                                stringResource(GameSystem.findById(systemId).titleResId)
                            }.getOrElse { systemId.uppercase() }
                            val typeBreakdown = storageStats.perSystemTypeBytes[systemId].orEmpty()
                            val isExpanded = expandedSystems.contains(systemId)

                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(enabled = typeBreakdown.isNotEmpty()) {
                                            expandedSystems = if (isExpanded) {
                                                expandedSystems - systemId
                                            } else {
                                                expandedSystems + systemId
                                            }
                                        }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                text = systemLabel,
                                                style = MaterialTheme.typography.bodyMedium,
                                            )
                                            if (typeBreakdown.isNotEmpty()) {
                                                Icon(
                                                    imageVector = if (isExpanded) {
                                                        Icons.Filled.ExpandLess
                                                    } else {
                                                        Icons.Filled.ExpandMore
                                                    },
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                        Text(
                                            text = Formatter.formatShortFileSize(context, bytes),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(
                                        enabled = !isClearingMedia,
                                        onClick = {
                                            expandedSystems = expandedSystems - systemId
                                            clearMediaWithFeedback {
                                                mediaStorageManager.clearSystemMedia(systemId)
                                                context.imageLoader.memoryCache?.clear()
                                            }
                                        },
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Delete,
                                            contentDescription = stringResource(R.string.settings_media_storage_clear_all),
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }

                                AnimatedVisibility(visible = isExpanded && typeBreakdown.isNotEmpty()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 14.dp, bottom = 6.dp),
                                    ) {
                                        typeBreakdown.forEach { (type, typeBytes) ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = stringResource(type.labelRes()),
                                                        style = MaterialTheme.typography.bodySmall,
                                                    )
                                                    Text(
                                                        text = Formatter.formatShortFileSize(context, typeBytes),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                                IconButton(
                                                    enabled = !isClearingMedia,
                                                    onClick = {
                                                        clearMediaWithFeedback {
                                                            mediaStorageManager.clearMediaType(systemId, type)
                                                            context.imageLoader.memoryCache?.clear()
                                                        }
                                                    },
                                                    modifier = Modifier.size(36.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Delete,
                                                        contentDescription = stringResource(type.labelRes()),
                                                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isClearingMedia,
                    onClick = { showMediaStorageDialog = false },
                ) {
                    Text(stringResource(android.R.string.ok))
                }
            },
            dismissButton = {
                val hasFiles = storageStats.fileCount > 0 || hasMediaFiles
                if (!isClearingMedia && (hasFiles || scrapedMetadataCount > 0)) {
                    TextButton(
                        onClick = {
                            showMediaStorageDialog = false
                            showClearAllConfirmDialog = true
                        },
                    ) {
                        Text(
                            text = stringResource(
                                if (hasFiles) {
                                    R.string.settings_media_storage_clear_all
                                } else {
                                    R.string.settings_media_storage_clear_metadata_only
                                },
                            ),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
        )
    }

    if (showClearAllConfirmDialog) {
        val hasFiles = storageStats.fileCount > 0 || hasMediaFiles
        var alsoClearMetadata by remember(showClearAllConfirmDialog, hasFiles) {
            mutableStateOf(!hasFiles)
        }
        val totalFormatted =
            if (statsLoaded && storageStats.fileCount > 0) {
                Formatter.formatShortFileSize(context, storageStats.totalBytes)
            } else {
                stringResource(R.string.settings_media_storage_all_cached)
            }
        LemuroidAlertDialog(
            onDismissRequest = { showClearAllConfirmDialog = false },
            title = {
                Text(
                    text = stringResource(
                        if (hasFiles) {
                            R.string.settings_media_storage_clear_confirm_title
                        } else {
                            R.string.settings_media_storage_clear_metadata_only
                        },
                    ),
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = if (hasFiles) {
                            stringResource(
                                R.string.settings_media_storage_clear_confirm_message,
                                totalFormatted,
                            )
                        } else {
                            stringResource(
                                R.string.settings_media_storage_clear_metadata_confirm_message,
                                scrapedMetadataCount,
                            )
                        },
                    )
                    if (hasFiles && scrapedMetadataCount > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .toggleable(
                                    value = alsoClearMetadata,
                                    role = Role.Checkbox,
                                    onValueChange = { alsoClearMetadata = it },
                                )
                                .padding(vertical = 4.dp),
                        ) {
                            Checkbox(
                                checked = alsoClearMetadata,
                                onCheckedChange = null,
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_media_storage_also_clear_metadata),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = stringResource(R.string.settings_media_storage_also_clear_metadata_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearAllConfirmDialog = false
                        showMediaStorageDialog = true
                        clearMediaWithFeedback {
                            if (hasFiles) {
                                mediaStorageManager.clearAllMediaAsync()
                            }
                            context.imageLoader.memoryCache?.clear()
                            context.imageLoader.diskCache?.clear()
                            if (alsoClearMetadata) {
                                viewModel.clearScrapedMetadata()
                            }
                        }
                    },
                ) {
                    Text(
                        text = stringResource(
                            if (hasFiles) {
                                R.string.settings_media_storage_clear_all
                            } else {
                                R.string.settings_media_storage_clear_metadata_only
                            },
                        ),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllConfirmDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }

    if (showDialog) {
        var tempUser by remember { mutableStateOf(username) }
        var tempPass by remember { mutableStateOf(password) }
        var tempThreads by remember { mutableStateOf(threads) }
        var isVerifying by remember { mutableStateOf(false) }
        val parsedThreads = tempThreads.trim().let { raw ->
            if (raw.isEmpty()) ScreenScraperClient.DEFAULT_API_THREADS else raw.toIntOrNull()
        }
        val isThreadsValid = parsedThreads != null &&
            parsedThreads in ScreenScraperClient.MIN_USER_API_THREADS..ScreenScraperClient.MAX_USER_API_THREADS

        LemuroidAlertDialog(
            onDismissRequest = { if (!isVerifying) showDialog = false },
            title = { Text(text = stringResource(R.string.settings_title_screenscraper_account)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = stringResource(R.string.settings_screenscraper_dialog_description),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = tempUser,
                        onValueChange = { tempUser = it },
                        label = { Text(stringResource(R.string.settings_screenscraper_username)) },
                        singleLine = true,
                        enabled = !isVerifying,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = tempPass,
                        onValueChange = { tempPass = it },
                        label = { Text(stringResource(R.string.settings_screenscraper_password)) },
                        singleLine = true,
                        enabled = !isVerifying,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = tempThreads,
                        onValueChange = { input ->
                            tempThreads = input.filter { it.isDigit() }.take(2)
                        },
                        label = { Text(stringResource(R.string.settings_screenscraper_threads)) },
                        placeholder = { Text(ScreenScraperClient.DEFAULT_API_THREADS.toString()) },
                        isError = tempThreads.isNotBlank() && !isThreadsValid,
                        singleLine = true,
                        enabled = !isVerifying,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (isVerifying) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier
                                    .padding(end = 10.dp)
                                    .size(20.dp),
                                strokeWidth = 2.5.dp,
                            )
                            Text(
                                text = stringResource(R.string.ra_dialog_logging_in),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isVerifying && isThreadsValid,
                    onClick = {
                        val u = tempUser.trim()
                        val p = tempPass.trim()
                        val resolvedThreads = (parsedThreads ?: ScreenScraperClient.DEFAULT_API_THREADS)
                            .coerceIn(
                                ScreenScraperClient.MIN_USER_API_THREADS,
                                ScreenScraperClient.MAX_USER_API_THREADS,
                            )
                            .toString()

                        if (u.isEmpty() && p.isEmpty()) {
                            val wasLoggedIn = username.isNotBlank() || password.isNotBlank()
                            prefs.edit()
                                .putString(context.getString(R.string.pref_key_screenscraper_user), "")
                                .putString(context.getString(R.string.pref_key_screenscraper_password), "")
                                .putString(context.getString(R.string.pref_key_screenscraper_threads), resolvedThreads)
                                .apply()
                            username = ""
                            password = ""
                            threads = resolvedThreads
                            ScreenScraperClient.refreshThreadLimit(context.applicationContext)
                            showDialog = false
                            if (wasLoggedIn) {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.settings_screenscraper_logged_out),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        } else if (u.isEmpty() || p.isEmpty()) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.settings_screenscraper_login_failed, "Enter both username and password"),
                                Toast.LENGTH_SHORT,
                            ).show()
                        } else if (u == username && p == password) {
                            prefs.edit()
                                .putString(context.getString(R.string.pref_key_screenscraper_threads), resolvedThreads)
                                .apply()
                            threads = resolvedThreads
                            ScreenScraperClient.refreshThreadLimit(context.applicationContext)
                            showDialog = false
                        } else {
                            isVerifying = true
                            coroutineScope.launch {
                                val result = ScreenScraperClient(context.applicationContext)
                                    .verifyUserCredentials(u, p)
                                isVerifying = false
                                when (result) {
                                    is ScreenScraperClient.AccountVerifyResult.Success -> {
                                        prefs.edit()
                                            .putString(context.getString(R.string.pref_key_screenscraper_user), u)
                                            .putString(context.getString(R.string.pref_key_screenscraper_password), p)
                                            .putString(context.getString(R.string.pref_key_screenscraper_threads), resolvedThreads)
                                            .apply()
                                        username = u
                                        password = p
                                        threads = resolvedThreads
                                        ScreenScraperClient.refreshThreadLimit(context.applicationContext)
                                        showDialog = false
                                        Toast.makeText(
                                            context,
                                            context.getString(
                                                R.string.settings_screenscraper_login_success,
                                                result.username,
                                                result.maxThreads,
                                            ),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                    is ScreenScraperClient.AccountVerifyResult.InvalidCredentials -> {
                                        Toast.makeText(
                                            context,
                                            context.getString(
                                                R.string.settings_screenscraper_login_failed,
                                                result.message ?: "Invalid username or password",
                                            ),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                    is ScreenScraperClient.AccountVerifyResult.ServerBusy -> {
                                        Toast.makeText(
                                            context,
                                            context.getString(
                                                R.string.settings_screenscraper_login_failed,
                                                "Server busy or quota limit (HTTP ${result.httpCode})",
                                            ),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                    is ScreenScraperClient.AccountVerifyResult.NetworkError -> {
                                        Toast.makeText(
                                            context,
                                            context.getString(
                                                R.string.settings_screenscraper_login_failed,
                                                result.message ?: "Check your connection",
                                            ),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            }
                        }
                    },
                ) {
                    Text(stringResource(R.string.game_menu_save))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDialog = false },
                    enabled = !isVerifying,
                ) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showMediaQualityDialog) {
        MediaQualityDialog(
            prefs = prefs,
            keys = MEDIA_QUALITY_ITEMS.map { stringResource(it.keyRes) },
            onDismiss = { showMediaQualityDialog = false },
        )
    }
}

@Composable
private fun MediaQualityDialog(
    prefs: SharedPreferences,
    keys: List<String>,
    onDismiss: () -> Unit,
) {
    fun readQualities(): List<MediaQuality> =
        keys.map { key ->
            MediaQuality.fromPreference(prefs.safeGetString(key, MediaQuality.MAX.prefValue))
        }

    var currentQualities by remember(prefs, keys) { mutableStateOf(readQualities()) }
    DisposableEffect(prefs, keys) {
        val keySet = keys.toSet()
        val listener =
            SharedPreferences.OnSharedPreferenceChangeListener { _, changedKey ->
                if (changedKey == null || changedKey in keySet) {
                    currentQualities = readQualities()
                }
            }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    val firstQuality = currentQualities.firstOrNull()
    val uniformSelection =
        if (firstQuality != null && currentQualities.all { it == firstQuality }) {
            firstQuality
        } else {
            null
        }
    val isWideLayout = LocalConfiguration.current.screenWidthDp >= 520

    LemuroidAlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .widthIn(max = if (isWideLayout) 560.dp else 420.dp)
            .fillMaxWidth(0.92f),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = { Text(text = stringResource(R.string.settings_title_media_quality)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_media_quality_dialog_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                MediaQualitySettingRow(
                    title = stringResource(R.string.settings_media_quality_apply_all),
                    subtitle = null,
                    selected = uniformSelection,
                    isWideLayout = isWideLayout,
                    onSelect = { tier ->
                        val editor = prefs.edit()
                        keys.forEach { key -> editor.putString(key, tier.prefValue) }
                        editor.apply()
                        currentQualities = List(keys.size) { tier }
                    },
                )
                HorizontalDivider()
                MEDIA_QUALITY_ITEMS.forEachIndexed { index, item ->
                    val itemKey = keys[index]
                    val selectedQuality = currentQualities.getOrElse(index) { MediaQuality.MAX }
                    MediaQualitySettingRow(
                        title = stringResource(item.labelRes),
                        subtitle = stringResource(item.descRes),
                        selected = selectedQuality,
                        isWideLayout = isWideLayout,
                        onSelect = { tier ->
                            prefs.edit().putString(itemKey, tier.prefValue).apply()
                            currentQualities =
                                currentQualities.mapIndexed { i, old ->
                                    if (i == index) tier else old
                                }
                        },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.close))
            }
        },
    )
}

@Composable
private fun MediaQualitySettingRow(
    title: String,
    subtitle: String?,
    selected: MediaQuality?,
    isWideLayout: Boolean,
    onSelect: (MediaQuality) -> Unit,
) {
    val labelContent: @Composable (Modifier) -> Unit = { colModifier ->
        Column(modifier = colModifier) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (isWideLayout) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            labelContent(Modifier.weight(1f))
            MediaQualityTierSelector(
                selected = selected,
                onSelect = onSelect,
                modifier = Modifier.width(216.dp),
            )
        }
    } else {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            labelContent(Modifier.fillMaxWidth())
            MediaQualityTierSelector(
                selected = selected,
                onSelect = onSelect,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun MediaQualityTierSelector(
    selected: MediaQuality?,
    onSelect: (MediaQuality) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        MediaQuality.entries.forEach { tier ->
            val isSelected = selected == tier
            val containerColor =
                if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                }
            val contentColor =
                if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            val borderColor =
                if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                }
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onSelect(tier) },
                shape = RoundedCornerShape(8.dp),
                color = containerColor,
                border = BorderStroke(1.dp, borderColor),
            ) {
                Box(
                    modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(tier.labelRes()),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = contentColor,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun AppearanceSettings() {
    val context = LocalContext.current
    val prefs = remember(context) { SharedPreferencesHelper.getSharedPreferences(context) }
    val themePrefKey = stringResource(id = R.string.pref_key_app_theme)
    val amoledState = booleanPreferenceState(R.string.pref_key_amoled_black, false)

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

    LemuroidCardSettingsGroup(
        title = { Text(text = stringResource(id = R.string.settings_category_appearance)) },
    ) {
        LemuroidSettingsMenuLink(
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
            state = amoledState,
            title = { Text(text = stringResource(id = R.string.settings_title_amoled_black)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_amoled_black)) },
        )
        LemuroidSettingsList(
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
            state = booleanPreferenceState(R.string.pref_key_original_cover_grid, false),
            title = { Text(text = stringResource(id = R.string.settings_title_original_cover_grid)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_original_cover_grid)) },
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
            state = booleanPreferenceState(R.string.pref_key_hide_top_bar_on_scroll, true),
            title = { Text(text = stringResource(id = R.string.settings_title_hide_top_bar_on_scroll)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_hide_top_bar_on_scroll)) },
        )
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
            val isCompactHeight = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 500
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

@Composable
private fun GeneralSettings(navController: NavController) {
    val hdMode = booleanPreferenceState(R.string.pref_key_hd_mode, false)
    val immersiveMode = booleanPreferenceState(R.string.pref_key_enable_immersive_mode, false)

    LemuroidCardSettingsGroup(
        title = { Text(text = stringResource(id = R.string.settings_category_general)) },
    ) {
        LemuroidSettingsSwitch(
            state = booleanPreferenceState(R.string.pref_key_autosave, true),
            title = { Text(text = stringResource(id = R.string.settings_title_enable_autosave)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_enable_autosave)) },
        )
        val rewindEnabled = booleanPreferenceState(R.string.pref_key_rewind_enabled, false)
        LemuroidSettingsSwitch(
            state = rewindEnabled,
            title = { Text(text = stringResource(id = R.string.settings_title_enable_rewind)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_enable_rewind)) },
        )
        LemuroidSettingsList(
            enabled = rewindEnabled.value,
            state =
                indexPreferenceState(
                    R.string.pref_key_rewind_mode,
                    "hold",
                    stringListResource(R.array.pref_key_rewind_mode_values),
                ),
            title = { Text(text = stringResource(id = R.string.settings_title_rewind_mode)) },
            items = stringListResource(R.array.pref_key_rewind_mode_display_names),
        )
        LemuroidSettingsList(
            enabled = rewindEnabled.value,
            state =
                indexPreferenceState(
                    R.string.pref_key_rewind_speed,
                    "1",
                    stringListResource(R.array.pref_key_rewind_speed_values),
                ),
            title = { Text(text = stringResource(id = R.string.settings_title_rewind_speed)) },
            items = stringListResource(R.array.pref_key_rewind_speed_display_names),
        )
        LemuroidSettingsList(
            enabled = rewindEnabled.value,
            state =
                indexPreferenceState(
                    R.string.pref_key_rewind_buffer_mb,
                    "64",
                    stringListResource(R.array.pref_key_rewind_buffer_values),
                ),
            title = { Text(text = stringResource(id = R.string.settings_title_rewind_buffer)) },
            items = stringListResource(R.array.pref_key_rewind_buffer_display_names),
        )
        LemuroidSettingsSwitch(
            state = booleanPreferenceState(R.string.pref_key_direct_play_on_tap, false),
            title = { Text(text = stringResource(id = R.string.settings_title_direct_play_on_tap)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_direct_play_on_tap)) },
        )
        LemuroidSettingsSwitch(
            state = booleanPreferenceState(R.string.pref_key_grid_quick_play, false),
            title = { Text(text = stringResource(id = R.string.settings_title_grid_quick_play)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_grid_quick_play)) },
        )
        LemuroidSettingsSwitch(
            state = immersiveMode,
            title = { Text(text = stringResource(id = R.string.settings_title_immersive_mode)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_immersive_mode)) },
        )
        LemuroidSettingsSwitch(
            state = hdMode,
            title = { Text(text = stringResource(id = R.string.settings_title_hd_mode)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_hd_mode)) },
        )
        val hdModeQualityState =
            intPreferenceState(
                key = stringResource(id = R.string.pref_key_hd_mode_quality),
                default = 2,
            )
        val hdModeQualityLabel =
            stringResource(id = HDModeQuality.parse(hdModeQualityState.value).labelResId())
        LemuroidSettingsSlider(
            enabled = hdMode.value,
            state = hdModeQualityState,
            steps = 3,
            valueRange = 0f..4f,
            title = { Text(text = stringResource(R.string.settings_title_hd_quality)) },
            subtitle = {
                Text(
                    text = "${stringResource(id = R.string.settings_description_hd_quality)} ($hdModeQualityLabel)",
                )
            },
        )
        val settingsContext = LocalContext.current
        val isGles3 = remember(settingsContext) { settingsContext.getGLSLVersion() >= 3 }
        val filterKeys = remember { DisplayFilterCatalog.options.map { it.key } }
        val shaderFilterState =
            indexPreferenceState(
                R.string.pref_key_shader_filter,
                "auto",
                filterKeys,
            )
        val activeFilterOption =
            DisplayFilterCatalog.resolveOption(
                filterKeys.getOrElse(shaderFilterState.value) { "auto" },
                isGles3,
            )
        var showDisplayFilterSheet by remember { mutableStateOf(false) }

        LemuroidSettingsMenuLink(
            enabled = !hdMode.value,
            title = { Text(text = stringResource(id = R.string.display_filter)) },
            subtitle = {
                Text(
                    text =
                        if (hdMode.value) {
                            stringResource(id = R.string.game_menu_display_filter_hd_disabled)
                        } else {
                            "${stringResource(id = activeFilterOption.labelRes)} " +
                                "(${stringResource(id = activeFilterOption.category.titleRes)})"
                        },
                )
            },
            onClick = { showDisplayFilterSheet = true },
        )

        if (showDisplayFilterSheet) {
            DisplayFilterSheet(
                selectedKey = activeFilterOption.key,
                isGles3 = isGles3,
                onSelect = { selectedKey ->
                    val newIndex = filterKeys.indexOf(selectedKey)
                    if (newIndex >= 0) {
                        shaderFilterState.value = newIndex
                    }
                },
                onDismiss = { showDisplayFilterSheet = false },
            )
        }

        LemuroidSettingsSwitch(
            enabled = isGles3,
            state = booleanPreferenceState(R.string.pref_key_motion_blur_mix_frames, false),
            title = { Text(text = stringResource(id = R.string.settings_title_motion_blur)) },
            subtitle = {
                Text(
                    text =
                        stringResource(
                            id =
                                if (isGles3) {
                                    R.string.settings_description_motion_blur
                                } else {
                                    R.string.shader_filter_gles2_note
                                },
                        ),
                )
            },
        )
        LemuroidSettingsSwitch(
            enabled = isGles3,
            state = booleanPreferenceState(R.string.pref_key_cas_sharpening, false),
            title = { Text(text = stringResource(id = R.string.settings_title_cas_sharpening)) },
            subtitle = {
                Text(
                    text =
                        stringResource(
                            id =
                                if (isGles3) {
                                    R.string.settings_description_cas_sharpening
                                } else {
                                    R.string.shader_filter_cas_gles2_note
                                },
                        ),
                )
            },
        )
        LemuroidSettingsSwitch(
            state = booleanPreferenceState(R.string.pref_key_show_fps, false),
            title = { Text(text = stringResource(id = R.string.settings_title_show_fps)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_show_fps)) },
        )
        LemuroidSettingsMenuLink(
            title = { Text(text = stringResource(id = R.string.settings_title_overlays)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_overlays)) },
            onClick = { navController.navigateToRoute(MainRoute.SETTINGS_OVERLAYS) },
        )
        LemuroidSettingsList(
            state =
                indexPreferenceState(
                    R.string.pref_key_viewport_alignment,
                    "center",
                    stringListResource(R.array.pref_key_viewport_alignment_values).toList(),
                ),
            title = { Text(text = stringResource(id = R.string.settings_title_viewport_alignment)) },
            items = stringListResource(R.array.pref_key_viewport_alignment_display_names),
        )
        LemuroidSettingsList(
            state =
                indexPreferenceState(
                    R.string.pref_key_aspect_ratio_mode,
                    "original",
                    stringListResource(R.array.pref_key_aspect_ratio_mode_values).toList(),
                ),
            title = { Text(text = stringResource(id = R.string.settings_title_aspect_ratio_mode)) },
            items = stringListResource(R.array.pref_key_aspect_ratio_mode_display_names),
        )
        LemuroidSettingsSwitch(
            state = booleanPreferenceState(R.string.pref_key_avoid_display_cutout, true),
            title = { Text(text = stringResource(id = R.string.settings_title_avoid_display_cutout)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_description_avoid_display_cutout)) },
        )
        LemuroidSettingsList(
            state =
                intIndexPreferenceState(
                    R.string.pref_key_fast_forward_speed,
                    2,
                    listOf(2, 3, 4, 5),
                ),
            title = { Text(text = stringResource(id = R.string.settings_title_fast_forward_speed)) },
            items = listOf(
                stringResource(R.string.fast_forward_speed_2x),
                stringResource(R.string.fast_forward_speed_3x),
                stringResource(R.string.fast_forward_speed_4x),
                stringResource(R.string.fast_forward_speed_5x),
            ),
        )
    }
}

private fun formatFolderUri(folderUri: String): String {
    return runCatching {
        val uri = Uri.parse(folderUri)
        val docId = DocumentsContract.getTreeDocumentId(uri)
        docId.replace(":", "/").trimEnd('/')
    }.getOrElse {
        val decoded = Uri.decode(folderUri)
        val treeIdx = decoded.indexOf("/tree/")
        if (treeIdx != -1) {
            decoded.substring(treeIdx + "/tree/".length).replace(":", "/").trimEnd('/')
        } else {
            folderUri
        }
    }
}

@Composable
private fun RomsSettings(
    state: SettingsViewModel.State,
    onAddFolder: () -> Unit,
    onRemoveFolder: (String) -> Unit,
    onAllFilesAccessClick: () -> Unit,
    indexingInProgress: Boolean,
    scanInProgress: Boolean,
) {
    val context = LocalContext.current
    val folders = state.currentDirectories.toList()
    var folderToRemove by remember { mutableStateOf<Pair<String, String>?>(null) }
    var isExpanded by rememberSaveable { mutableStateOf(false) }

    LemuroidCardSettingsGroup(title = { Text(text = stringResource(id = R.string.roms)) }) {
        if (folders.isEmpty()) {
            LemuroidSettingsMenuLink(
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.Folder,
                        contentDescription = null,
                    )
                },
                title = { Text(text = stringResource(id = R.string.directory)) },
                subtitle = { Text(text = stringResource(id = R.string.none)) },
                onClick = onAddFolder,
                enabled = !indexingInProgress,
            )
        } else {
            val folderSummary = remember(folders) {
                if (folders.size == 1) {
                    formatFolderUri(folders.first())
                } else {
                    folders.joinToString(", ") { formatFolderUri(it).substringAfterLast('/') }
                }
            }

            LemuroidSettingsMenuLink(
                icon = {
                    Icon(
                        imageVector = if (isExpanded) Icons.Outlined.FolderOpen else Icons.Outlined.Folder,
                        contentDescription = null,
                    )
                },
                title = { Text(text = stringResource(id = R.string.rom_folders_count, folders.size)) },
                subtitle = { Text(text = folderSummary) },
                action = {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = stringResource(if (isExpanded) R.string.action_collapse else R.string.action_expand),
                    )
                },
                onClick = { isExpanded = !isExpanded },
                enabled = !indexingInProgress,
            )

            AnimatedVisibility(visible = isExpanded) {
                Column {
                    folders.forEach { folderUri ->
                        val formattedPath = remember(folderUri) { formatFolderUri(folderUri) }
                        val folderName = remember(folderUri, formattedPath) {
                            runCatching {
                                DocumentFile.fromTreeUri(context, Uri.parse(folderUri))?.name
                            }.getOrNull()?.takeIf { it.isNotBlank() } ?: formattedPath.substringAfterLast('/')
                        }

                        LemuroidSettingsMenuLink(
                            modifier = Modifier.padding(start = 12.dp),
                            icon = {
                                Icon(
                                    imageVector = Icons.Outlined.Folder,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            title = { Text(text = folderName) },
                            subtitle = { Text(text = formattedPath) },
                            action = {
                                IconButton(
                                    onClick = { folderToRemove = folderUri to folderName },
                                    enabled = !indexingInProgress,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = stringResource(id = R.string.remove_rom_folder_confirm),
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            },
                            onClick = {},
                            enabled = !indexingInProgress,
                        )
                    }

                    LemuroidSettingsMenuLink(
                        modifier = Modifier.padding(start = 12.dp),
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        title = { Text(text = stringResource(id = R.string.add_rom_folder)) },
                        onClick = onAddFolder,
                        enabled = !indexingInProgress,
                    )
                }
            }
        }

        LemuroidSettingsMenuLink(
            icon = {
                if (state.hasAllFilesAccess) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.FolderOpen,
                        contentDescription = null,
                    )
                }
            },
            title = { Text(text = stringResource(id = R.string.settings_title_all_files_access)) },
            subtitle = {
                Text(
                    text =
                        stringResource(
                            id =
                                if (state.hasAllFilesAccess) {
                                    R.string.settings_description_all_files_access_granted
                                } else {
                                    R.string.home_all_files_message
                                },
                        ),
                )
            },
            onClick = onAllFilesAccessClick,
            enabled = !indexingInProgress,
        )

        if (scanInProgress) {
            LemuroidSettingsMenuLink(
                icon = {
                    Icon(
                        imageVector = Icons.Default.Stop,
                        contentDescription = null,
                    )
                },
                title = { Text(text = stringResource(id = R.string.stop)) },
                onClick = { LibraryIndexScheduler.cancelLibrarySync(context) },
            )
        } else {
            LemuroidSettingsMenuLink(
                icon = {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                    )
                },
                title = { Text(text = stringResource(id = R.string.rescan)) },
                onClick = { LibraryIndexScheduler.scheduleLibrarySync(context) },
                enabled = !indexingInProgress,
            )
        }
    }

    folderToRemove?.let { (uri, name) ->
        LemuroidAlertDialog(
            onDismissRequest = { folderToRemove = null },
            title = { Text(text = stringResource(id = R.string.remove_rom_folder_title)) },
            text = {
                Text(text = stringResource(id = R.string.remove_rom_folder_message, name))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRemoveFolder(uri)
                        folderToRemove = null
                    },
                ) {
                    Text(
                        text = stringResource(id = R.string.remove_rom_folder_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { folderToRemove = null }) {
                    Text(text = stringResource(id = R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun DataFolderSettings(
    state: SettingsViewModel.State,
    isBusy: Boolean,
    onChangeFolderClick: () -> Unit,
    onResetFolderClick: () -> Unit,
    onResolveWarningClick: () -> Unit,
) {
    val activePath = state.customDataFolderPath
    val isWarningStatus =
        state.dataRootStatus == DirectoriesManager.DataRootStatus.CUSTOM_MISSING_ALL_FILES_ACCESS ||
            state.dataRootStatus == DirectoriesManager.DataRootStatus.CUSTOM_UNAVAILABLE

    val statusText =
        when (state.dataRootStatus) {
            DirectoriesManager.DataRootStatus.DEFAULT ->
                "${stringResource(R.string.settings_data_folder_default)}\n${stringResource(R.string.settings_data_folder_description)}"
            DirectoriesManager.DataRootStatus.CUSTOM_ACCESSIBLE ->
                activePath ?: stringResource(R.string.settings_data_folder_default)
            DirectoriesManager.DataRootStatus.CUSTOM_MISSING_ALL_FILES_ACCESS ->
                stringResource(R.string.settings_data_folder_status_missing_permission, activePath.orEmpty())
            DirectoriesManager.DataRootStatus.CUSTOM_UNAVAILABLE ->
                stringResource(R.string.settings_data_folder_status_unavailable, activePath.orEmpty())
        }

    LemuroidCardSettingsGroup(title = { Text(text = stringResource(id = R.string.settings_category_data_folder)) }) {
        LemuroidSettingsMenuLink(
            icon = {
                Icon(
                    imageVector = if (isWarningStatus) Icons.Outlined.Warning else Icons.Outlined.Storage,
                    contentDescription = null,
                    tint = if (isWarningStatus) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            title = { Text(text = stringResource(id = R.string.settings_title_data_folder)) },
            subtitle = { Text(text = statusText) },
            onClick = {
                if (state.dataRootStatus == DirectoriesManager.DataRootStatus.CUSTOM_MISSING_ALL_FILES_ACCESS) {
                    onResolveWarningClick()
                }
            },
        )
        LemuroidSettingsMenuLink(
            icon = {
                Icon(
                    imageVector = Icons.Outlined.FolderOpen,
                    contentDescription = null,
                )
            },
            title = { Text(text = stringResource(id = R.string.settings_data_folder_change)) },
            subtitle = { Text(text = stringResource(id = R.string.settings_data_folder_change_subtitle)) },
            enabled = !isBusy,
            onClick = onChangeFolderClick,
        )
        if (activePath != null) {
            LemuroidSettingsMenuLink(
                icon = {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                    )
                },
                title = { Text(text = stringResource(id = R.string.settings_data_folder_reset)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_data_folder_reset_subtitle)) },
                enabled = !isBusy,
                onClick = onResetFolderClick,
            )
        }
    }
}

@Composable
private fun DataFolderDialogs(
    uiState: SettingsViewModel.DataFolderUiState,
    onGrantAllFilesAccess: () -> Unit,
    onDismissAllFilesDialog: () -> Unit,
    onConfirmMove: (DataFolderMigrationManager.ConflictResolution) -> Unit,
    onConfirmUnreachableSwitch: () -> Unit,
    onCancelMove: () -> Unit,
    onCancelRunningMigration: () -> Unit,
    onDismissError: () -> Unit,
) {
    val context = LocalContext.current

    if (uiState.showAllFilesRequiredDialog) {
        LemuroidAlertDialog(
            onDismissRequest = onDismissAllFilesDialog,
            title = { Text(stringResource(R.string.data_folder_all_files_required_title)) },
            text = { Text(stringResource(R.string.data_folder_all_files_required_message)) },
            confirmButton = {
                TextButton(onClick = onGrantAllFilesAccess) {
                    Text(stringResource(R.string.data_folder_grant_permission))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissAllFilesDialog) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    uiState.pendingUnreachableSwitch?.let { unreachable ->
        val targetDisplay =
            unreachable.targetCustomPath ?: stringResource(R.string.settings_data_folder_default)
        LemuroidAlertDialog(
            onDismissRequest = onCancelMove,
            title = { Text(stringResource(R.string.data_folder_unreachable_source_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.data_folder_unreachable_source_message,
                        unreachable.unavailablePath,
                        targetDisplay,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = onConfirmUnreachableSwitch) {
                    Text(
                        text = stringResource(R.string.data_folder_action_switch_anyway),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = onCancelMove) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    uiState.pendingPlan?.let { plan ->
        val isResetToDefault = plan.targetCustomPath == null
        val targetDisplay =
            plan.targetCustomPath ?: stringResource(R.string.settings_data_folder_default)
        val sizeStr = Formatter.formatShortFileSize(context, plan.sourceTotalBytes)
        val freeStr = Formatter.formatShortFileSize(context, plan.destinationAvailableBytes)
        val baseMessage =
            stringResource(
                R.string.data_folder_confirm_message,
                targetDisplay,
                plan.sourceFileCount,
                sizeStr,
                freeStr,
            )

        LemuroidAlertDialog(
            onDismissRequest = onCancelMove,
            title = {
                Text(
                    stringResource(
                        if (isResetToDefault) {
                            R.string.data_folder_confirm_reset_title
                        } else {
                            R.string.data_folder_confirm_title
                        },
                    ),
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = baseMessage,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (plan.usedAutoSubfolder) {
                        Text(
                            text = stringResource(R.string.data_folder_auto_subfolder_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (plan.conflictingFileCount > 0) {
                        Text(
                            text =
                                stringResource(
                                    R.string.data_folder_conflict_notice,
                                    plan.destinationExistingFileCount,
                                    plan.conflictingFileCount,
                                ),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            TextButton(
                                onClick = { onConfirmMove(DataFolderMigrationManager.ConflictResolution.KEEP_EXISTING) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.data_folder_action_keep_existing))
                            }
                            TextButton(
                                onClick = { onConfirmMove(DataFolderMigrationManager.ConflictResolution.OVERWRITE_FROM_SOURCE) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = stringResource(R.string.data_folder_action_overwrite),
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (plan.conflictingFileCount == 0) {
                    TextButton(
                        onClick = { onConfirmMove(DataFolderMigrationManager.ConflictResolution.OVERWRITE_FROM_SOURCE) },
                    ) {
                        Text(stringResource(R.string.data_folder_action_move))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = onCancelMove) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (uiState.isInspecting) {
        LemuroidAlertDialog(
            onDismissRequest = onCancelMove,
            properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false),
            title = { Text(stringResource(R.string.data_folder_checking_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text =
                            if (uiState.inspectingFileCount > 0) {
                                stringResource(R.string.data_folder_checking_count, uiState.inspectingFileCount)
                            } else {
                                stringResource(R.string.data_folder_checking_message)
                            },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            },
            dismissButton = {
                TextButton(onClick = onCancelMove) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (uiState.isMigrating) {
        val progress = uiState.migrationProgress
        val phase = progress?.phase
        val canCancelPhase =
            phase == null ||
                phase == DataFolderMigrationManager.MigrationPhase.PREPARING ||
                phase == DataFolderMigrationManager.MigrationPhase.COPYING ||
                phase == DataFolderMigrationManager.MigrationPhase.VERIFYING
        val isShowingCancelling =
            phase == DataFolderMigrationManager.MigrationPhase.CANCELLING ||
                (uiState.isCancellingMigration && canCancelPhase)
        val phaseLabel =
            when {
                isShowingCancelling ->
                    stringResource(R.string.data_folder_phase_cancelling)
                phase == DataFolderMigrationManager.MigrationPhase.PREPARING || phase == null ->
                    stringResource(R.string.data_folder_phase_preparing)
                phase == DataFolderMigrationManager.MigrationPhase.COPYING ->
                    stringResource(
                        R.string.data_folder_phase_copying,
                        (progress.processedFiles + 1).coerceAtMost(progress.totalFiles.coerceAtLeast(1)),
                        progress.totalFiles.coerceAtLeast(1),
                        progress.currentFileName,
                    )
                phase == DataFolderMigrationManager.MigrationPhase.VERIFYING ->
                    stringResource(R.string.data_folder_phase_verifying)
                phase == DataFolderMigrationManager.MigrationPhase.UPDATING_DATABASE ->
                    stringResource(R.string.data_folder_phase_updating_db)
                phase == DataFolderMigrationManager.MigrationPhase.CLEANING_OLD ->
                    stringResource(R.string.data_folder_phase_cleaning)
                else ->
                    stringResource(R.string.data_folder_phase_preparing)
            }

        LemuroidAlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            title = { Text(stringResource(R.string.data_folder_moving_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = phaseLabel,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (progress != null && !isShowingCancelling && phase == DataFolderMigrationManager.MigrationPhase.COPYING && progress.totalBytes > 0L) {
                        val fraction = (progress.copiedBytes.toFloat() / progress.totalBytes.toFloat()).coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = "${Formatter.formatShortFileSize(context, progress.copiedBytes)} / ${Formatter.formatShortFileSize(context, progress.totalBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            dismissButton = {
                if (canCancelPhase || isShowingCancelling) {
                    TextButton(
                        onClick = onCancelRunningMigration,
                        enabled = !isShowingCancelling,
                    ) {
                        Text(
                            text =
                                if (isShowingCancelling) {
                                    stringResource(R.string.data_folder_action_cancelling)
                                } else {
                                    stringResource(R.string.cancel)
                                },
                        )
                    }
                }
            },
        )
    }

    uiState.errorMessage?.let { message ->
        LemuroidAlertDialog(
            onDismissRequest = onDismissError,
            title = { Text(stringResource(R.string.data_folder_error_title)) },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = onDismissError) {
                    Text(stringResource(R.string.ok))
                }
            },
        )
    }
}
