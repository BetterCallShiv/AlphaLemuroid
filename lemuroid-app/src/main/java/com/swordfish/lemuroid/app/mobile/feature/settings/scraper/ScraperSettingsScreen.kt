package com.swordfish.lemuroid.app.mobile.feature.settings.scraper

import android.content.SharedPreferences
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import coil.imageLoader
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.settings.SettingsManager
import com.swordfish.lemuroid.app.mobile.feature.settings.general.SettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.search.SettingsSearchIds
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.app.mobile.shared.controller.trackControllerTextInputFocus
import com.swordfish.lemuroid.app.shared.scraper.BatchScraperScheduler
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
import com.swordfish.lemuroid.app.utils.settings.safeGetBoolean
import com.swordfish.lemuroid.app.utils.settings.safeGetInt
import com.swordfish.lemuroid.app.utils.settings.safeGetString
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.scraper.MediaQuality
import com.swordfish.lemuroid.lib.scraper.MediaStorageManager
import com.swordfish.lemuroid.lib.scraper.ScreenScraperClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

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
    val descRes: Int? = null,
    val percentKeyRes: Int? = null,
)

private val MEDIA_QUALITY_ITEMS =
    listOf(
        MediaQualitySettingItem(
            R.string.pref_key_box_art_quality,
            R.string.settings_media_quality_box_art,
            R.string.settings_media_quality_box_art_desc,
            R.string.pref_key_box_art_quality_percent,
        ),
        MediaQualitySettingItem(
            R.string.pref_key_banner_quality,
            R.string.settings_media_quality_banner,
            R.string.settings_media_quality_banner_desc,
            R.string.pref_key_banner_quality_percent,
        ),
        MediaQualitySettingItem(
            R.string.pref_key_logo_quality,
            R.string.settings_media_quality_logo,
            R.string.settings_media_quality_logo_desc,
            R.string.pref_key_logo_quality_percent,
        ),
        MediaQualitySettingItem(
            R.string.pref_key_screenshot_quality,
            R.string.settings_media_quality_screenshots,
            R.string.settings_media_quality_screenshots_desc,
            R.string.pref_key_screenshot_quality_percent,
        ),
        MediaQualitySettingItem(
            R.string.pref_key_title_screen_quality,
            R.string.settings_media_quality_titles,
            R.string.settings_media_quality_titles_desc,
            R.string.pref_key_title_screen_quality_percent,
        ),
        MediaQualitySettingItem(
            R.string.pref_key_fanart_quality,
            R.string.settings_media_quality_fanart,
            R.string.settings_media_quality_fanart_desc,
            R.string.pref_key_fanart_quality_percent,
        ),
        MediaQualitySettingItem(
            R.string.pref_key_video_quality,
            R.string.settings_media_quality_video,
        ),
    )

private val MEDIA_IMAGE_QUALITY_ITEMS = MEDIA_QUALITY_ITEMS.filter { it.percentKeyRes != null }

@Composable
fun ScraperSettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel,
    highlightKey: String? = null,
) {
    val state = viewModel.uiState.collectAsState(SettingsViewModel.State()).value
    val customDataFolderPath = state.customDataFolderPath
    val context = LocalContext.current
    val prefs = remember { SharedPreferencesHelper.getSharedPreferences(context) }

    var username by remember {
        mutableStateOf(prefs.safeGetString(context.getString(R.string.pref_key_screenscraper_user), "").orEmpty())
    }
    var password by remember {
        mutableStateOf(prefs.safeGetString(context.getString(R.string.pref_key_screenscraper_password), "").orEmpty())
    }
    var threads by remember {
        mutableStateOf(
            prefs.safeGetString(
                context.getString(R.string.pref_key_screenscraper_threads),
                ScreenScraperClient.DEFAULT_API_THREADS.toString(),
            ) ?: ScreenScraperClient.DEFAULT_API_THREADS.toString(),
        )
    }
    var showDialog by remember { mutableStateOf(false) }
    var showMediaQualityDialog by remember { mutableStateOf(false) }
    var showMediaStorageDialog by remember { mutableStateOf(false) }
    var showClearAllConfirmDialog by remember { mutableStateOf(false) }
    val mediaStorageManager = remember { MediaStorageManager(context.applicationContext) }
    val coroutineScope = rememberCoroutineScope()
    val mediaClearState = viewModel.mediaClearUiState.collectAsState().value
    var storageStats by remember { mutableStateOf(MediaStorageManager.MediaStorageStats()) }
    var scrapedMetadataCount by remember { mutableIntStateOf(0) }
    var statsLoaded by remember { mutableStateOf(false) }
    var isCalculatingStorage by remember { mutableStateOf(true) }
    val isClearingMedia = mediaClearState.isClearing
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

    fun clearMediaWithFeedback(
        totalFilesHint: Int = 0,
        cancelBackgroundScraper: Boolean = false,
        resetDisplayedStats: Boolean = false,
        clearMetadataInUi: Boolean = false,
        action: suspend (onFilesDeleted: (Int) -> Unit) -> Boolean,
    ) {
        if (isClearingMedia) return
        storageScanJob?.cancel()
        isCalculatingStorage = false
        if (resetDisplayedStats) {
            storageStats = MediaStorageManager.MediaStorageStats()
            hasMediaFiles = false
            statsLoaded = true
            if (clearMetadataInUi) {
                scrapedMetadataCount = 0
            }
        }
        viewModel.startMediaClear(
            totalFilesHint = totalFilesHint,
            cancelBackgroundScraper = cancelBackgroundScraper,
            action = action,
        )
    }

    LaunchedEffect(customDataFolderPath, mediaClearState.clearCompletedTick) {
        if (!mediaClearState.isClearing) {
            refreshStorageStats(force = true)
        }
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

    LemuroidSettingsPage(modifier = modifier) {
        LemuroidCardSettingsGroup(
            title = { Text(text = stringResource(id = R.string.settings_group_scraper_behavior)) },
        ) {
            LemuroidSettingsList(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.SCRAPER_MODE, highlightKey),
                state = scraperModeState,
                title = { Text(text = stringResource(id = R.string.settings_title_scraper_mode)) },
                items =
                    listOf(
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
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.SCRAPER_PRIORITY, highlightKey),
                enabled = scraperEnabled,
                state =
                    indexPreferenceState(
                        R.string.pref_key_scraper_priority,
                        "MIXED",
                        listOf("SCREENSCRAPER", "IGDB", "MIXED"),
                    ),
                title = { Text(text = stringResource(id = R.string.settings_title_scraper_priority)) },
                items =
                    listOf(
                        stringResource(id = R.string.settings_scraper_priority_screenscraper),
                        stringResource(id = R.string.settings_scraper_priority_igdb),
                        stringResource(id = R.string.settings_scraper_priority_mixed),
                    ),
            )

            LemuroidSettingsMenuLink(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.SCREENSCRAPER_ACCOUNT, highlightKey),
                enabled = scraperEnabled,
                title = { Text(text = stringResource(id = R.string.settings_title_screenscraper_account)) },
                subtitle = {
                    val threadCount = threads.toIntOrNull() ?: ScreenScraperClient.DEFAULT_API_THREADS
                    val threadLabel = pluralStringResource(R.plurals.settings_screenscraper_thread_count, threadCount, threadCount)
                    Text(
                        text =
                            if (username.isNotBlank()) {
                                stringResource(R.string.settings_screenscraper_account_summary, username, threadLabel)
                            } else {
                                "${stringResource(id = R.string.settings_description_screenscraper_account)} ($threadLabel)"
                            },
                    )
                },
                onClick = { showDialog = true },
            )
        }

        LemuroidCardSettingsGroup(
            title = { Text(text = stringResource(id = R.string.settings_group_scraper_media_storage)) },
        ) {
            LemuroidSettingsList(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.BOX_ART_FORMAT, highlightKey),
                enabled = scraperEnabled,
                state =
                    indexPreferenceState(
                        R.string.pref_key_screenscraper_box_art_format,
                        "2D",
                        listOf("2D", "3D"),
                    ),
                title = { Text(text = stringResource(id = R.string.settings_title_box_art_format)) },
                items =
                    listOf(
                        stringResource(id = R.string.settings_box_art_format_2d),
                        stringResource(id = R.string.settings_box_art_format_3d),
                    ),
            )

            val mediaQualityKeys = remember(context) {
                MEDIA_QUALITY_ITEMS.map { context.getString(it.keyRes) }
            }
            val mediaQualityAdvancedKey = remember(context) {
                context.getString(R.string.pref_key_media_quality_advanced_enabled)
            }
            val mediaQualityPercentKeys = remember(context) {
                MEDIA_IMAGE_QUALITY_ITEMS.map { context.getString(it.percentKeyRes!!) }
            }
            fun readMediaQualities(): List<MediaQuality> =
                mediaQualityKeys.map { key ->
                    MediaQuality.fromPreference(prefs.safeGetString(key, MediaQuality.DEFAULT.prefValue))
                }
            fun readMediaPercents(): List<Int> =
                mediaQualityPercentKeys.map { key ->
                    MediaQuality.clampPercent(prefs.safeGetInt(key, MediaQuality.DEFAULT_ADVANCED_PERCENT))
                }
            var selectedQualities by remember(prefs, mediaQualityKeys) {
                mutableStateOf(readMediaQualities())
            }
            var advancedQualityEnabled by remember(prefs, mediaQualityAdvancedKey) {
                mutableStateOf(prefs.safeGetBoolean(mediaQualityAdvancedKey, false))
            }
            var selectedPercents by remember(prefs, mediaQualityPercentKeys) {
                mutableStateOf(readMediaPercents())
            }
            DisposableEffect(prefs, mediaQualityKeys, mediaQualityAdvancedKey, mediaQualityPercentKeys) {
                val keySet = (mediaQualityKeys + mediaQualityAdvancedKey + mediaQualityPercentKeys).toSet()
                val listener =
                    SharedPreferences.OnSharedPreferenceChangeListener { _, changedKey ->
                        if (changedKey == null || changedKey in keySet) {
                            selectedQualities = readMediaQualities()
                            advancedQualityEnabled = prefs.safeGetBoolean(mediaQualityAdvancedKey, false)
                            selectedPercents = readMediaPercents()
                        }
                    }
                prefs.registerOnSharedPreferenceChangeListener(listener)
                onDispose {
                    prefs.unregisterOnSharedPreferenceChangeListener(listener)
                }
            }
            val firstQuality = selectedQualities.firstOrNull() ?: MediaQuality.DEFAULT
            val firstPercent = selectedPercents.firstOrNull() ?: MediaQuality.DEFAULT_ADVANCED_PERCENT
            val mediaQualitySummary =
                if (advancedQualityEnabled) {
                    if (selectedPercents.all { it == firstPercent }) {
                        stringResource(
                            R.string.settings_media_quality_summary_advanced_all,
                            firstPercent,
                        )
                    } else {
                        stringResource(
                            R.string.settings_media_quality_summary_advanced_custom,
                            selectedPercents.minOrNull() ?: MediaQuality.MIN_ADVANCED_PERCENT,
                            selectedPercents.maxOrNull() ?: MediaQuality.MAX_ADVANCED_PERCENT,
                        )
                    }
                } else if (selectedQualities.all { it == firstQuality }) {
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
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.MEDIA_QUALITY, highlightKey),
                enabled = scraperEnabled,
                title = { Text(text = stringResource(id = R.string.settings_title_media_quality)) },
                subtitle = { Text(text = mediaQualitySummary) },
                onClick = { showMediaQualityDialog = true },
            )

            val mediaValues = listOf("banner", "ss", "sstitle", "video", "fanart")
            val mediaTitles =
                listOf(
                    stringResource(id = R.string.settings_media_source_banner),
                    stringResource(id = R.string.settings_media_source_ss),
                    stringResource(id = R.string.settings_media_source_sstitle),
                    stringResource(id = R.string.settings_media_source_video),
                    stringResource(id = R.string.settings_media_source_fanart),
                )
            val mediaState =
                stringsSetPreferenceState(
                    R.string.pref_key_screenscraper_media_sources,
                    emptySet(),
                )
            LemuroidSettingsListMultiSelect(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.MEDIA_SOURCES, highlightKey),
                enabled = scraperEnabled,
                state = mediaState,
                title = { Text(text = stringResource(id = R.string.settings_title_media_sources)) },
                subtitle = {
                    val labels =
                        mediaValues.mapIndexedNotNull { index, value ->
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
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.AUTOPLAY_VIDEO, highlightKey),
                enabled = scraperEnabled,
                state = booleanPreferenceState(R.string.pref_key_autoplay_video_preview, false),
                title = { Text(text = stringResource(id = R.string.settings_title_autoplay_video_preview)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_autoplay_video_preview)) },
            )

            val enableGameManuals = booleanPreferenceState(R.string.pref_key_enable_game_manuals, true)
            LemuroidSettingsSwitch(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.GAME_MANUALS, highlightKey),
                enabled = scraperEnabled,
                state = enableGameManuals,
                title = { Text(text = stringResource(id = R.string.settings_title_game_manuals)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_game_manuals)) },
            )

            val manualLanguageValues = listOf("ask", "auto_en", "jp", "fr", "de", "sp", "br", "it", "nl")
            val manualLanguageTitles =
                listOf(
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
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.MANUAL_LANGUAGE, highlightKey),
                enabled = scraperEnabled && enableGameManuals.value,
                state =
                    indexPreferenceState(
                        R.string.pref_key_manual_language,
                        "auto_en",
                        manualLanguageValues,
                    ),
                title = { Text(text = stringResource(id = R.string.settings_title_manual_language)) },
                items = manualLanguageTitles,
            )

            LemuroidSettingsMenuLink(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.MEDIA_STORAGE, highlightKey),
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
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                ) {
                    if (isClearingMedia) {
                        val clearingLabel =
                            when {
                                mediaClearState.totalFiles > 0 ->
                                    stringResource(
                                        R.string.settings_media_storage_clearing_progress,
                                        mediaClearState.deletedFiles.coerceAtMost(mediaClearState.totalFiles),
                                        mediaClearState.totalFiles,
                                    )
                                mediaClearState.deletedFiles > 0 ->
                                    stringResource(
                                        R.string.settings_media_storage_clearing_count,
                                        mediaClearState.deletedFiles,
                                    )
                                else -> stringResource(R.string.settings_media_storage_clearing)
                            }
                        Text(
                            text = clearingLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        if (mediaClearState.totalFiles > 0) {
                            LinearProgressIndicator(
                                progress = {
                                    (mediaClearState.deletedFiles.toFloat() / mediaClearState.totalFiles.toFloat())
                                        .coerceIn(0f, 1f)
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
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
                            text =
                                when {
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
                            val systemLabel =
                                runCatching {
                                    stringResource(GameSystem.findById(systemId).titleResId)
                                }.getOrElse { systemId.uppercase() }
                            val typeBreakdown = storageStats.perSystemTypeBytes[systemId].orEmpty()
                            val isExpanded = expandedSystems.contains(systemId)

                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(enabled = typeBreakdown.isNotEmpty()) {
                                                expandedSystems =
                                                    if (isExpanded) {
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
                                                    imageVector =
                                                        if (isExpanded) {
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
                                            clearMediaWithFeedback(cancelBackgroundScraper = true) { onDeleted ->
                                                val ok = mediaStorageManager.clearSystemMediaAsync(systemId, onDeleted)
                                                runCatching { context.imageLoader.memoryCache?.clear() }
                                                ok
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
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .padding(start = 14.dp, bottom = 6.dp),
                                    ) {
                                        typeBreakdown.forEach { (type, typeBytes) ->
                                            Row(
                                                modifier =
                                                    Modifier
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
                                                        clearMediaWithFeedback(cancelBackgroundScraper = true) { onDeleted ->
                                                            val ok = mediaStorageManager.clearMediaTypeAsync(systemId, type, onDeleted)
                                                            runCatching { context.imageLoader.memoryCache?.clear() }
                                                            ok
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
                            text =
                                stringResource(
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
                    text =
                        stringResource(
                            if (hasFiles) {
                                R.string.settings_media_storage_clear_confirm_title
                            } else {
                                R.string.settings_media_storage_clear_metadata_only
                            },
                        ),
                )
            },
            text = {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text =
                            if (hasFiles) {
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
                            modifier =
                                Modifier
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
                        val totalFilesHint = if (hasFiles && statsLoaded) storageStats.fileCount else 0
                        val shouldDeleteFiles = hasFiles
                        val shouldClearMetadata = alsoClearMetadata
                        showClearAllConfirmDialog = false
                        showMediaStorageDialog = true
                        clearMediaWithFeedback(
                            totalFilesHint = totalFilesHint,
                            cancelBackgroundScraper = true,
                            resetDisplayedStats = shouldDeleteFiles,
                            clearMetadataInUi = shouldClearMetadata,
                        ) { onDeleted ->
                            coroutineScope {
                                val filesJob =
                                    async {
                                        if (shouldDeleteFiles) {
                                            mediaStorageManager.clearAllMediaAsync(onDeleted)
                                        } else {
                                            true
                                        }
                                    }
                                val metadataJob =
                                    async {
                                        if (shouldClearMetadata) {
                                            viewModel.clearScrapedMetadata()
                                        }
                                    }
                                val diskCacheJob =
                                    async {
                                        runCatching { context.imageLoader.diskCache?.clear() }
                                    }
                                runCatching { context.imageLoader.memoryCache?.clear() }
                                val filesOk = filesJob.await()
                                metadataJob.await()
                                diskCacheJob.await()
                                filesOk
                            }
                        }
                    },
                ) {
                    Text(
                        text =
                            stringResource(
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
        val parsedThreads =
            tempThreads.trim().let { raw ->
                if (raw.isEmpty()) ScreenScraperClient.DEFAULT_API_THREADS else raw.toIntOrNull()
            }
        val isThreadsValid =
            parsedThreads != null &&
                parsedThreads in ScreenScraperClient.MIN_USER_API_THREADS..ScreenScraperClient.MAX_USER_API_THREADS

        LemuroidAlertDialog(
            onDismissRequest = { if (!isVerifying) showDialog = false },
            title = { Text(text = stringResource(R.string.settings_title_screenscraper_account)) },
            text = {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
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
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .trackControllerTextInputFocus(),
                    )
                    OutlinedTextField(
                        value = tempPass,
                        onValueChange = { tempPass = it },
                        label = { Text(stringResource(R.string.settings_screenscraper_password)) },
                        singleLine = true,
                        enabled = !isVerifying,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .trackControllerTextInputFocus(),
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
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .trackControllerTextInputFocus(),
                    )
                    if (isVerifying) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            CircularProgressIndicator(
                                modifier =
                                    Modifier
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
                        val resolvedThreads =
                            (parsedThreads ?: ScreenScraperClient.DEFAULT_API_THREADS)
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
                                context.getString(
                                    R.string.settings_screenscraper_login_failed,
                                    context.getString(R.string.settings_screenscraper_error_missing_credentials),
                                ),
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
                                val result =
                                    ScreenScraperClient(context.applicationContext)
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
                                                result.message ?: context.getString(R.string.settings_screenscraper_error_invalid_credentials),
                                            ),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                    is ScreenScraperClient.AccountVerifyResult.ServerBusy -> {
                                        Toast.makeText(
                                            context,
                                            context.getString(
                                                R.string.settings_screenscraper_login_failed,
                                                context.getString(R.string.settings_screenscraper_error_server_busy, result.httpCode),
                                            ),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                    is ScreenScraperClient.AccountVerifyResult.NetworkError -> {
                                        Toast.makeText(
                                            context,
                                            context.getString(
                                                R.string.settings_screenscraper_login_failed,
                                                result.message ?: context.getString(R.string.settings_screenscraper_error_connection),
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
    val context = LocalContext.current
    val advancedKey = remember(context) { context.getString(R.string.pref_key_media_quality_advanced_enabled) }
    fun readQualities(): List<MediaQuality> =
        keys.map { key ->
            MediaQuality.fromPreference(prefs.safeGetString(key, MediaQuality.DEFAULT.prefValue))
        }

    var currentQualities by remember(prefs, keys) { mutableStateOf(readQualities()) }
    var advancedEnabled by remember(prefs, advancedKey) {
        mutableStateOf(prefs.safeGetBoolean(advancedKey, false))
    }
    var showAdvancedDialog by remember { mutableStateOf(false) }

    DisposableEffect(prefs, keys, advancedKey) {
        val keySet = (keys + advancedKey).toSet()
        val listener =
            SharedPreferences.OnSharedPreferenceChangeListener { _, changedKey ->
                if (changedKey == null || changedKey in keySet) {
                    currentQualities = readQualities()
                    advancedEnabled = prefs.safeGetBoolean(advancedKey, false)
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
        modifier =
            Modifier
                .widthIn(max = if (isWideLayout) 560.dp else 420.dp)
                .fillMaxWidth(0.92f),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = { Text(text = stringResource(R.string.settings_title_media_quality)) },
        text = {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_media_quality_dialog_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (advancedEnabled) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_media_quality_advanced_active_notice),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                }
                MediaQualitySettingRow(
                    title = stringResource(R.string.settings_media_quality_apply_all),
                    subtitle = null,
                    selected = uniformSelection,
                    isWideLayout = isWideLayout,
                    enabled = !advancedEnabled,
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
                    val selectedQuality = currentQualities.getOrElse(index) { MediaQuality.DEFAULT }
                    MediaQualitySettingRow(
                        title = stringResource(item.labelRes),
                        subtitle = item.descRes?.let { stringResource(it) },
                        selected = selectedQuality,
                        isWideLayout = isWideLayout,
                        enabled = !advancedEnabled,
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
        dismissButton = {
            TextButton(onClick = { showAdvancedDialog = true }) {
                Text(
                    text =
                        stringResource(
                            if (advancedEnabled) {
                                R.string.settings_media_quality_advanced_on
                            } else {
                                R.string.settings_media_quality_advanced
                            },
                        ),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.close))
            }
        },
    )

    if (showAdvancedDialog) {
        AdvancedMediaQualityDialog(
            prefs = prefs,
            onDismiss = { showAdvancedDialog = false },
        )
    }
}

@Composable
private fun AdvancedMediaQualityDialog(
    prefs: SharedPreferences,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val advancedKey = remember(context) { context.getString(R.string.pref_key_media_quality_advanced_enabled) }
    val downscaleKey = remember(context) { context.getString(R.string.pref_key_media_quality_advanced_downscale) }
    val videoRawKey = remember(context) { context.getString(R.string.pref_key_video_quality_advanced_raw) }
    val percentKeys = remember(context) {
        MEDIA_IMAGE_QUALITY_ITEMS.map { context.getString(it.percentKeyRes!!) }
    }

    fun readPercents(): List<Int> =
        percentKeys.map { key ->
            MediaQuality.clampPercent(prefs.safeGetInt(key, MediaQuality.DEFAULT_ADVANCED_PERCENT))
        }

    var advancedEnabled by remember(prefs, advancedKey) {
        mutableStateOf(prefs.safeGetBoolean(advancedKey, false))
    }
    var downscaleEnabled by remember(prefs, downscaleKey) {
        mutableStateOf(prefs.safeGetBoolean(downscaleKey, false))
    }
    var videoRaw by remember(prefs, videoRawKey) {
        mutableStateOf(prefs.safeGetBoolean(videoRawKey, false))
    }
    var percents by remember(prefs, percentKeys) { mutableStateOf(readPercents()) }

    DisposableEffect(prefs, advancedKey, downscaleKey, videoRawKey, percentKeys) {
        val keySet = (listOf(advancedKey, downscaleKey, videoRawKey) + percentKeys).toSet()
        val listener =
            SharedPreferences.OnSharedPreferenceChangeListener { _, changedKey ->
                if (changedKey == null || changedKey in keySet) {
                    advancedEnabled = prefs.safeGetBoolean(advancedKey, false)
                    downscaleEnabled = prefs.safeGetBoolean(downscaleKey, false)
                    videoRaw = prefs.safeGetBoolean(videoRawKey, false)
                    percents = readPercents()
                }
            }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    val isWideLayout = LocalConfiguration.current.screenWidthDp >= 520
    val firstPercent = percents.firstOrNull() ?: MediaQuality.DEFAULT_ADVANCED_PERCENT
    val uniformPercent = if (percents.all { it == firstPercent }) firstPercent else null
    val applyAllInitial = uniformPercent ?: (percents.sum() / percents.size.coerceAtLeast(1))
    var applyAllSliderValue by remember(uniformPercent, percents) {
        mutableIntStateOf(MediaQuality.clampPercent(applyAllInitial))
    }

    LemuroidAlertDialog(
        onDismissRequest = onDismiss,
        modifier =
            Modifier
                .widthIn(max = if (isWideLayout) 560.dp else 420.dp)
                .fillMaxWidth(0.92f),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = { Text(text = stringResource(R.string.settings_media_quality_advanced_title)) },
        text = {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                val next = !advancedEnabled
                                prefs.edit().putBoolean(advancedKey, next).apply()
                                advancedEnabled = next
                            }
                            .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_media_quality_advanced_enable),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.settings_media_quality_advanced_enable_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = advancedEnabled,
                        onCheckedChange = { checked ->
                            prefs.edit().putBoolean(advancedKey, checked).apply()
                            advancedEnabled = checked
                        },
                    )
                }

                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .alpha(if (advancedEnabled) 1f else 0.38f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = advancedEnabled) {
                                val next = !downscaleEnabled
                                prefs.edit().putBoolean(downscaleKey, next).apply()
                                downscaleEnabled = next
                            }
                            .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_media_quality_advanced_downscale),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.settings_media_quality_advanced_downscale_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = downscaleEnabled,
                        enabled = advancedEnabled,
                        onCheckedChange = { checked ->
                            prefs.edit().putBoolean(downscaleKey, checked).apply()
                            downscaleEnabled = checked
                        },
                    )
                }

                HorizontalDivider()

                MediaQualitySliderRow(
                    title = stringResource(R.string.settings_media_quality_advanced_apply_all_images),
                    subtitle = null,
                    percent = applyAllSliderValue,
                    valueLabel = uniformPercent?.let { "$it%" } ?: "${applyAllSliderValue}%",
                    enabled = advancedEnabled,
                    onPercentChange = { next ->
                        applyAllSliderValue = next
                        percents = List(percentKeys.size) { next }
                    },
                    onPercentCommit = { committed ->
                        val editor = prefs.edit()
                        percentKeys.forEach { key -> editor.putInt(key, committed) }
                        editor.apply()
                    },
                )

                HorizontalDivider()

                MEDIA_IMAGE_QUALITY_ITEMS.forEachIndexed { index, item ->
                    val itemKey = percentKeys[index]
                    val currentPercent = percents.getOrElse(index) { MediaQuality.DEFAULT_ADVANCED_PERCENT }
                    MediaQualitySliderRow(
                        title = stringResource(item.labelRes),
                        subtitle = item.descRes?.let { stringResource(it) }.orEmpty(),
                        percent = currentPercent,
                        valueLabel = "${currentPercent}%",
                        enabled = advancedEnabled,
                        onPercentChange = { next ->
                            percents =
                                percents.mapIndexed { i, old ->
                                    if (i == index) next else old
                                }
                        },
                        onPercentCommit = { committed ->
                            prefs.edit().putInt(itemKey, committed).apply()
                        },
                    )
                }

                HorizontalDivider()

                AdvancedVideoQualityRow(
                    title = stringResource(R.string.settings_media_quality_video),
                    isRawSelected = videoRaw,
                    isWideLayout = isWideLayout,
                    enabled = advancedEnabled,
                    onSelect = { raw ->
                        prefs.edit().putBoolean(videoRawKey, raw).apply()
                        videoRaw = raw
                    },
                )
            }
        },
        dismissButton = {
            TextButton(
                enabled = advancedEnabled,
                onClick = {
                    val editor = prefs.edit()
                    percentKeys.forEach { key -> editor.putInt(key, MediaQuality.DEFAULT_ADVANCED_PERCENT) }
                    editor.putBoolean(downscaleKey, false)
                    editor.putBoolean(videoRawKey, false)
                    editor.apply()
                    percents = List(percentKeys.size) { MediaQuality.DEFAULT_ADVANCED_PERCENT }
                    applyAllSliderValue = MediaQuality.DEFAULT_ADVANCED_PERCENT
                    downscaleEnabled = false
                    videoRaw = false
                },
            ) {
                Text(text = stringResource(R.string.settings_media_quality_advanced_reset))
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
private fun MediaQualitySliderRow(
    title: String,
    subtitle: String?,
    percent: Int,
    valueLabel: String,
    enabled: Boolean,
    onPercentChange: (Int) -> Unit,
    onPercentCommit: (Int) -> Unit,
) {
    var latestPercent by remember(percent) { mutableIntStateOf(percent) }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .alpha(if (enabled) 1f else 0.38f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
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
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Text(
                    text = valueLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        Slider(
            value = latestPercent.toFloat(),
            onValueChange = { raw ->
                val snapped = MediaQuality.clampPercent(raw.roundToInt())
                latestPercent = snapped
                onPercentChange(snapped)
            },
            onValueChangeFinished = {
                onPercentCommit(latestPercent)
            },
            valueRange = MediaQuality.MIN_ADVANCED_PERCENT.toFloat()..MediaQuality.MAX_ADVANCED_PERCENT.toFloat(),
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun AdvancedVideoQualityRow(
    title: String,
    isRawSelected: Boolean,
    isWideLayout: Boolean,
    enabled: Boolean,
    onSelect: (Boolean) -> Unit,
) {
    val labelContent: @Composable (Modifier) -> Unit = { colModifier ->
        Column(modifier = colModifier) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
    val selectorContent: @Composable (Modifier) -> Unit = { selectorModifier ->
        Row(
            modifier = selectorModifier,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val options =
                listOf(
                    false to R.string.settings_media_quality_advanced_video_normalized,
                    true to R.string.settings_media_quality_advanced_video_raw,
                )
            options.forEach { (rawValue, labelRes) ->
                val isSelected = isRawSelected == rawValue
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
                    modifier =
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = enabled) { onSelect(rawValue) },
                    shape = RoundedCornerShape(8.dp),
                    color = containerColor,
                    border = BorderStroke(1.dp, borderColor),
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(labelRes),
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
    if (isWideLayout) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .alpha(if (enabled) 1f else 0.38f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            labelContent(Modifier.weight(1f))
            selectorContent(Modifier.width(216.dp))
        }
    } else {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .alpha(if (enabled) 1f else 0.38f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            labelContent(Modifier.fillMaxWidth())
            selectorContent(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun MediaQualitySettingRow(
    title: String,
    subtitle: String?,
    selected: MediaQuality?,
    isWideLayout: Boolean,
    enabled: Boolean = true,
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
            modifier =
                Modifier
                    .fillMaxWidth()
                    .alpha(if (enabled) 1f else 0.38f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            labelContent(Modifier.weight(1f))
            MediaQualityTierSelector(
                selected = selected,
                enabled = enabled,
                onSelect = onSelect,
                modifier = Modifier.width(216.dp),
            )
        }
    } else {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .alpha(if (enabled) 1f else 0.38f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            labelContent(Modifier.fillMaxWidth())
            MediaQualityTierSelector(
                selected = selected,
                enabled = enabled,
                onSelect = onSelect,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun MediaQualityTierSelector(
    selected: MediaQuality?,
    enabled: Boolean = true,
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
                modifier =
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = enabled) { onSelect(tier) },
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
