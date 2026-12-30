package com.swordfish.lemuroid.app.mobile.feature.playactivity

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.main.CompactCollapsibleTopBar
import com.swordfish.lemuroid.app.mobile.feature.main.LemuroidSearchView
import com.swordfish.lemuroid.app.mobile.feature.main.LocalMainLayoutConfig
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidDialog
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidDropdownMenu
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidSmallGameImage
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LocalAmoledBlack
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LocalAmoledSystemTray
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.amoledOverlayBorder
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.lemuroidFocusPopOut
import com.swordfish.lemuroid.app.mobile.shared.controller.AcquireControllerModalBlock
import com.swordfish.lemuroid.app.mobile.shared.controller.RegisterControllerScrollTarget
import com.swordfish.lemuroid.app.mobile.shared.controller.controllerSelectedGame
import com.swordfish.lemuroid.app.mobile.shared.controller.focusReturnGroup
import com.swordfish.lemuroid.app.mobile.shared.controller.focusReturnItem
import com.swordfish.lemuroid.app.shared.playactivity.PlayActivityThumbnailManager
import com.swordfish.lemuroid.app.utils.android.ComposableLifecycle
import com.swordfish.lemuroid.app.utils.games.PlayTimeFormatter
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.MetaSystemID
import com.swordfish.lemuroid.lib.library.db.entity.Game
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val PAGE_RANGES = listOf(
    PlayActivityTimeRange.ALL_TIME,
    PlayActivityTimeRange.TODAY,
    PlayActivityTimeRange.SEVEN_DAYS,
    PlayActivityTimeRange.MONTH,
    PlayActivityTimeRange.YEAR,
)

private val DELETED_THUMB_GRAYSCALE_FILTER =
    ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

private object FallbackFilterFocusKey

private const val STREAK_MIN_DAILY_DURATION_MS = 10L * 60L * 1000L
private const val MAX_ALL_TIME_BARS = 12

private enum class HighlightDialogType {
    CURRENT_STREAK,
    BEST_STREAK,
    LONGEST_PLAY,
    TOP_GAME,
    TOP_SYSTEM,
}

private data class LongestPlayHighlight(
    val entry: PlayActivityEntry,
    val averageMs: Long,
    val periodTotalMs: Long,
    val periodTitle: String,
)

private data class TopGameHighlight(
    val game: Game?,
    val displayTitle: String,
    val systemId: String,
    val thumbnailKey: String?,
    val totalDurationMs: Long,
    val sessionCount: Int,
    val periodTotalMs: Long,
    val periodTitle: String,
    val runnerUpTitle: String?,
    val runnerUpDurationMs: Long,
)

private data class TopSystemHighlight(
    val systemId: String,
    val totalDurationMs: Long,
    val sessionCount: Int,
    val distinctGameCount: Int,
    val periodTotalMs: Long,
    val periodTitle: String,
    val topGameTitle: String?,
    val topGameDurationMs: Long,
)

private data class ActivityBucket(
    val startMs: Long,
    val endMs: Long,
    val shortLabel: String,
    val compactLabel: String,
    val detailLabel: String,
    val durationMs: Long,
    val sessionCount: Int,
    val isCurrent: Boolean,
)

private data class ActivityChartModel(
    val title: String,
    val summaryHeading: String,
    val windowStartMs: Long,
    val windowEndMs: Long,
    val usesOverlapFiltering: Boolean,
    val buckets: List<ActivityBucket>,
    val supportsStepping: Boolean,
    val canStepBack: Boolean,
    val canStepForward: Boolean,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun PlayActivityScreen(
    modifier: Modifier = Modifier,
    viewModel: PlayActivityViewModel,
    onBack: () -> Unit,
    onGameDetails: (Game) -> Unit,
    contentFocusRequester: FocusRequester? = null,
    onContentFocusChanged: ((Boolean) -> Unit)? = null,
    onTopBarFocusChanged: ((Boolean) -> Unit)? = null,
) {
    ComposableLifecycle { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) {
            viewModel.refreshReferenceTime()
        }
    }

    val context = LocalContext.current
    val state by viewModel.state.collectAsState()
    val layoutConfig = LocalMainLayoutConfig.current
    val configuration = LocalConfiguration.current
    val isTwoPane =
        configuration.screenWidthDp > configuration.screenHeightDp &&
            configuration.screenWidthDp >= 560
    val leftPaneWidth = if (configuration.screenWidthDp >= 760) 292.dp else 256.dp

    var isSearchActive by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedRange by rememberSaveable { mutableStateOf(PlayActivityTimeRange.ALL_TIME) }
    var periodOffset by rememberSaveable { mutableStateOf(0) }
    var pickedDateStartMs by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedBucketStartMs by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedSystemIds by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    var sortOrder by rememberSaveable { mutableStateOf(PlayActivitySortOrder.NEWEST) }
    var groupByGame by rememberSaveable { mutableStateOf(false) }
    var platformMenuExpanded by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var showDatePickerDialog by rememberSaveable { mutableStateOf(false) }
    var activeHighlightDialog by rememberSaveable { mutableStateOf<HighlightDialogType?>(null) }
    var pendingDeleteSession by remember { mutableStateOf<PlayActivityEntry?>(null) }
    var pendingDeleteGroup by remember { mutableStateOf<GroupedPlayActivity?>(null) }
    var pendingDeleteAll by remember { mutableStateOf(false) }
    var pendingFocusAfterDeleteKey by remember { mutableStateOf<Any?>(null) }

    val rowFocusRequesters = remember { mutableMapOf<Any, FocusRequester>() }
    val rightPaneFocusRequester = remember { FocusRequester() }
    val fallbackFilterFocusRequester = remember { FocusRequester() }
    val calendarFocusRequester = remember { FocusRequester() }
    val inputModeManager = LocalInputModeManager.current
    var calendarFocusRequestToken by remember { mutableStateOf(0) }

    LaunchedEffect(calendarFocusRequestToken) {
        if (calendarFocusRequestToken > 0 && inputModeManager.inputMode != InputMode.Touch) {
            withFrameNanos { }
            withFrameNanos { }
            runCatching { calendarFocusRequester.requestFocus() }
        }
    }

    BackHandler(enabled = isSearchActive) {
        searchQuery = ""
        isSearchActive = false
    }

    val listState = rememberLazyListState()
    RegisterControllerScrollTarget(listState)
    AcquireControllerModalBlock(
        showDatePickerDialog ||
            activeHighlightDialog != null ||
            pendingDeleteSession != null ||
            pendingDeleteGroup != null ||
            pendingDeleteAll,
    )

    val allSessions = state.sessions
    val systemCounts = remember(allSessions) {
        allSessions
            .groupingBy { it.systemId }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
    }
    val availableSystems = remember(systemCounts) { systemCounts.map { it.key } }
    val effectiveSystemIds = remember(selectedSystemIds, availableSystems) {
        val availableSet = availableSystems.toHashSet()
        selectedSystemIds.filterTo(LinkedHashSet()) { it in availableSet }
    }
    val normalizedQuery = remember(searchQuery) { searchQuery.trim().lowercase(Locale.ROOT) }

    val queryAndPlatformSessions = remember(allSessions, effectiveSystemIds, normalizedQuery, context) {
        if (effectiveSystemIds.isEmpty() && normalizedQuery.isEmpty()) {
            allSessions
        } else {
            allSessions.filter { session ->
                val matchesPlatform = effectiveSystemIds.isEmpty() || session.systemId in effectiveSystemIds
                if (!matchesPlatform) return@filter false
                if (normalizedQuery.isEmpty()) return@filter true
                if (session.displayTitle.lowercase(Locale.ROOT).contains(normalizedQuery)) return@filter true
                val system = GameSystem.findById(session.systemId)
                val shortName = system?.let { context.getString(it.shortTitleResId) }.orEmpty().lowercase(Locale.ROOT)
                val fullName = system?.let { context.getString(it.titleResId) }.orEmpty().lowercase(Locale.ROOT)
                shortName.contains(normalizedQuery) || fullName.contains(normalizedQuery)
            }
        }
    }

    val is24Hour = remember(context, state.referenceTimeMs) { DateFormat.is24HourFormat(context) }
    val todayLabel = stringResource(R.string.home_play_activity_date_today)
    val yesterdayLabel = stringResource(R.string.home_play_activity_date_yesterday)
    val activityTodayTitle = stringResource(R.string.home_play_activity_today)
    val activity7DaysTitle = stringResource(R.string.home_play_activity_7_days)
    val activityAllTimeTitle = stringResource(R.string.home_play_activity_all_time)
    val allTimeRangeLabel = stringResource(R.string.home_play_activity_range_all_time)

    val chartModel = remember(
        queryAndPlatformSessions,
        selectedRange,
        periodOffset,
        pickedDateStartMs,
        state.referenceTimeMs,
        is24Hour,
        todayLabel,
        yesterdayLabel,
        activityTodayTitle,
        activity7DaysTitle,
        activityAllTimeTitle,
        allTimeRangeLabel,
    ) {
        buildActivityChartModel(
            sessions = queryAndPlatformSessions,
            selectedRange = selectedRange,
            periodOffset = periodOffset,
            pickedDateStartMs = pickedDateStartMs,
            referenceTimeMs = state.referenceTimeMs,
            is24Hour = is24Hour,
            todayLabel = todayLabel,
            yesterdayLabel = yesterdayLabel,
            activityTodayTitle = activityTodayTitle,
            activity7DaysTitle = activity7DaysTitle,
            activityAllTimeTitle = activityAllTimeTitle,
            allTimeRangeLabel = allTimeRangeLabel,
        )
    }

    val effectiveBucket = remember(chartModel, selectedBucketStartMs) {
        selectedBucketStartMs?.let { startMs ->
            chartModel.buckets.firstOrNull { it.startMs == startMs }
        }
    }

    val filteredSessions = remember(
        queryAndPlatformSessions,
        selectedRange,
        periodOffset,
        pickedDateStartMs,
        chartModel,
        effectiveBucket,
        sortOrder,
    ) {
        if (
            effectiveBucket == null &&
            pickedDateStartMs == null &&
            selectedRange == PlayActivityTimeRange.ALL_TIME &&
            sortOrder == PlayActivitySortOrder.NEWEST
        ) {
            queryAndPlatformSessions
        } else {
            val filtered =
                if (effectiveBucket != null) {
                    if (chartModel.usesOverlapFiltering) {
                        val isFirstBar = effectiveBucket.startMs == chartModel.windowStartMs
                        queryAndPlatformSessions.filter { session ->
                            val sEnd = session.endedAt
                            if (sEnd < chartModel.windowStartMs || sEnd >= chartModel.windowEndMs) {
                                return@filter false
                            }
                            val sStart = effectiveSessionStart(session)
                            if (isFirstBar && sStart < chartModel.windowStartMs) {
                                true
                            } else {
                                sStart < effectiveBucket.endMs &&
                                    (sEnd > effectiveBucket.startMs || (isFirstBar && sEnd == effectiveBucket.startMs))
                            }
                        }
                    } else {
                        queryAndPlatformSessions.filter {
                            it.endedAt >= effectiveBucket.startMs && it.endedAt < effectiveBucket.endMs
                        }
                    }
                } else if (pickedDateStartMs == null && selectedRange == PlayActivityTimeRange.ALL_TIME) {
                    queryAndPlatformSessions
                } else if (pickedDateStartMs == null && periodOffset == 0 && !chartModel.usesOverlapFiltering) {
                    queryAndPlatformSessions.filter { it.endedAt >= chartModel.windowStartMs }
                } else {
                    queryAndPlatformSessions.filter {
                        it.endedAt >= chartModel.windowStartMs && it.endedAt < chartModel.windowEndMs
                    }
                }
            when (sortOrder) {
                PlayActivitySortOrder.NEWEST -> filtered
                PlayActivitySortOrder.OLDEST ->
                    filtered.sortedWith(compareBy<PlayActivityEntry> { it.endedAt }.thenBy { it.id })
                PlayActivitySortOrder.LONGEST ->
                    filtered.sortedWith(compareByDescending<PlayActivityEntry> { it.durationMs }.thenByDescending { it.endedAt })
                PlayActivitySortOrder.SHORTEST ->
                    filtered.sortedWith(compareBy<PlayActivityEntry> { it.durationMs }.thenByDescending { it.endedAt })
            }
        }
    }

    val groupedSessions = remember(filteredSessions, sortOrder, groupByGame) {
        if (!groupByGame) {
            emptyList()
        } else {
            val groups = filteredSessions
                .groupBy { session ->
                    session.game?.id?.let { "game:$it" }
                        ?: "deleted:${session.systemId}::${session.displayTitle.lowercase(Locale.ROOT)}"
                }
                .map { (key, entries) ->
                    val latest = entries.maxBy { it.endedAt }
                    val activeGame = entries.firstOrNull { it.game != null }?.game
                    val thumbKey = entries.firstNotNullOfOrNull { it.thumbnailKey }
                    GroupedPlayActivity(
                        key = key,
                        game = activeGame,
                        displayTitle = activeGame?.displayName() ?: latest.displayTitle,
                        systemId = latest.systemId,
                        sessionCount = entries.size,
                        totalDurationMs = entries.sumOf { it.durationMs },
                        latestEndedAt = latest.endedAt,
                        sessionIds = entries.map { it.id },
                        thumbnailKey = thumbKey,
                    )
                }
            when (sortOrder) {
                PlayActivitySortOrder.NEWEST ->
                    groups.sortedByDescending { it.latestEndedAt }
                PlayActivitySortOrder.OLDEST ->
                    groups.sortedBy { it.latestEndedAt }
                PlayActivitySortOrder.LONGEST ->
                    groups.sortedWith(compareByDescending<GroupedPlayActivity> { it.totalDurationMs }.thenByDescending { it.latestEndedAt })
                PlayActivitySortOrder.SHORTEST ->
                    groups.sortedWith(compareBy<GroupedPlayActivity> { it.totalDurationMs }.thenByDescending { it.latestEndedAt })
            }
        }
    }

    val filteredTotalDurationMs = remember(filteredSessions) {
        filteredSessions.sumOf { it.durationMs }
    }
    val heroDisplayDurationMs =
        if (effectiveBucket != null && chartModel.usesOverlapFiltering) {
            effectiveBucket.durationMs
        } else {
            filteredTotalDurationMs
        }
    val filteredAverageMs = remember(filteredSessions, heroDisplayDurationMs) {
        if (filteredSessions.isNotEmpty()) heroDisplayDurationMs / filteredSessions.size else 0L
    }
    val activePeriodLabel =
        when {
            effectiveBucket != null -> effectiveBucket.detailLabel
            pickedDateStartMs != null -> chartModel.title
            selectedRange == PlayActivityTimeRange.ALL_TIME -> allTimeRangeLabel
            selectedRange == PlayActivityTimeRange.TODAY && periodOffset == 0 -> todayLabel
            else -> chartModel.title
        }
    val longestSessionEntry = remember(filteredSessions) {
        if (filteredSessions.size > 1) {
            filteredSessions.maxWithOrNull(
                compareBy<PlayActivityEntry> { it.durationMs }.thenBy { it.endedAt },
            )
        } else {
            null
        }
    }
    val longestSessionMs = longestSessionEntry?.durationMs ?: 0L
    val longestPlayHighlight =
        remember(longestSessionEntry, filteredAverageMs, filteredTotalDurationMs, activePeriodLabel) {
            longestSessionEntry?.let { entry ->
                LongestPlayHighlight(
                    entry = entry,
                    averageMs = filteredAverageMs,
                    periodTotalMs = filteredTotalDurationMs,
                    periodTitle = activePeriodLabel,
                )
            }
        }
    val topSystemHighlight = remember(filteredSessions, filteredTotalDurationMs, activePeriodLabel) {
        val groupedBySystem = filteredSessions.groupBy { it.systemId }
        if (groupedBySystem.size <= 1) {
            null
        } else {
            val topEntry =
                groupedBySystem.entries.maxWithOrNull(
                    compareBy<Map.Entry<String, List<PlayActivityEntry>>> { (_, entries) -> entries.sumOf { it.durationMs } }
                        .thenBy { (_, entries) -> entries.maxOf { it.endedAt } },
                ) ?: return@remember null
            val sysEntries = topEntry.value
            val gamesOnSystem =
                sysEntries.groupBy { session ->
                    session.game?.id?.let { "game:$it" } ?: "deleted:${session.systemId}:${session.displayTitle}"
                }
            val topGameOnSystem =
                gamesOnSystem.values.maxWithOrNull(
                    compareBy<List<PlayActivityEntry>> { entries -> entries.sumOf { it.durationMs } }
                        .thenBy { entries -> entries.maxOf { it.endedAt } },
                )
            TopSystemHighlight(
                systemId = topEntry.key,
                totalDurationMs = sysEntries.sumOf { it.durationMs },
                sessionCount = sysEntries.size,
                distinctGameCount = gamesOnSystem.size,
                periodTotalMs = filteredTotalDurationMs,
                periodTitle = activePeriodLabel,
                topGameTitle = topGameOnSystem?.firstOrNull()?.displayTitle,
                topGameDurationMs = topGameOnSystem?.sumOf { it.durationMs } ?: 0L,
            )
        }
    }
    val topPlatformSystemId = topSystemHighlight?.systemId
    val topGameHighlight = remember(filteredSessions, filteredTotalDurationMs, activePeriodLabel) {
        val grouped =
            filteredSessions.groupBy { session ->
                session.game?.id?.let { "game:$it" } ?: "deleted:${session.systemId}:${session.displayTitle}"
            }
        if (grouped.size <= 1) {
            null
        } else {
            val ranked =
                grouped.values.sortedWith(
                    compareByDescending<List<PlayActivityEntry>> { entries -> entries.sumOf { it.durationMs } }
                        .thenByDescending { entries -> entries.maxOf { it.endedAt } },
                )
            val topEntries = ranked.firstOrNull() ?: return@remember null
            val latestTop = topEntries.maxByOrNull { it.endedAt } ?: topEntries.first()
            val runnerUpEntries = ranked.getOrNull(1)
            TopGameHighlight(
                game = topEntries.firstNotNullOfOrNull { it.game },
                displayTitle = latestTop.displayTitle,
                systemId = latestTop.systemId,
                thumbnailKey = topEntries.firstNotNullOfOrNull { it.thumbnailKey },
                totalDurationMs = topEntries.sumOf { it.durationMs },
                sessionCount = topEntries.size,
                periodTotalMs = filteredTotalDurationMs,
                periodTitle = activePeriodLabel,
                runnerUpTitle = runnerUpEntries?.firstOrNull()?.displayTitle,
                runnerUpDurationMs = runnerUpEntries?.sumOf { it.durationMs } ?: 0L,
            )
        }
    }
    val topGameTitle = topGameHighlight?.displayTitle
    val streakStats = remember(allSessions, state.referenceTimeMs) {
        computePlayStreakStats(allSessions, state.referenceTimeMs)
    }

    val currentFilterSignature =
        "$selectedRange|$periodOffset|$pickedDateStartMs|${effectiveBucket?.startMs}|${effectiveSystemIds.joinToString(",")}|$sortOrder|$groupByGame|$normalizedQuery"

    val onStepPreviousPeriod = {
        selectedBucketStartMs = null
        val currentPicked = pickedDateStartMs
        if (currentPicked != null) {
            pickedDateStartMs = addLocalDays(currentPicked, -1)
        } else {
            periodOffset -= 1
        }
    }
    val onStepNextPeriod = {
        selectedBucketStartMs = null
        val currentPicked = pickedDateStartMs
        if (currentPicked != null) {
            pickedDateStartMs = addLocalDays(currentPicked, 1)
        } else if (periodOffset < 0) {
            periodOffset += 1
        }
    }
    val onSelectRange: (PlayActivityTimeRange) -> Unit = { range ->
        pickedDateStartMs = null
        periodOffset = 0
        selectedBucketStartMs = null
        selectedRange = range
    }
    var lastFilterSignature by rememberSaveable { mutableStateOf(currentFilterSignature) }
    LaunchedEffect(currentFilterSignature) {
        if (currentFilterSignature != lastFilterSignature) {
            lastFilterSignature = currentFilterSignature
            if (isTwoPane) {
                listState.scrollToItem(0)
            }
        }
    }

    LaunchedEffect(filteredSessions, groupedSessions, pendingFocusAfterDeleteKey) {
        val targetKey = pendingFocusAfterDeleteKey ?: return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        if (targetKey === FallbackFilterFocusKey) {
            runCatching { fallbackFilterFocusRequester.requestFocus() }
            pendingFocusAfterDeleteKey = null
        } else {
            val requester = rowFocusRequesters[targetKey]
            if (requester != null) {
                runCatching { requester.requestFocus() }
                pendingFocusAfterDeleteKey = null
            } else if ((groupByGame && groupedSessions.isEmpty()) || (!groupByGame && filteredSessions.isEmpty())) {
                runCatching { fallbackFilterFocusRequester.requestFocus() }
                pendingFocusAfterDeleteKey = null
            }
        }
    }

    val rightPaneEdgeTarget =
        if (filteredSessions.isNotEmpty()) rightPaneFocusRequester else FocusRequester.Cancel

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Box(
                modifier = Modifier.onFocusChanged { onTopBarFocusChanged?.invoke(it.hasFocus) },
            ) {
                CompactCollapsibleTopBar(
                    scrollBehavior = null,
                    barHeight = if (layoutConfig.useCompactTopBar) 46.dp else 48.dp,
                    hasLeadingIcon = true,
                    avoidTopCutoutInPortraitFullscreen = true,
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledStatusBarColor = MaterialTheme.colorScheme.background,
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                if (isSearchActive) {
                                    searchQuery = ""
                                    isSearchActive = false
                                } else {
                                    onBack()
                                }
                            },
                            modifier = Modifier.lemuroidFocusPopOut(
                                focusedScale = 1.12f,
                                focusedElevation = 0.dp,
                                borderWidth = 1.5.dp,
                                shape = CircleShape,
                                useHasFocus = false,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(id = R.string.back),
                            )
                        }
                    },
                    title = {
                        if (isSearchActive) {
                            LemuroidSearchView(
                                query = searchQuery,
                                placeholder = stringResource(R.string.home_play_activity_search_hint),
                                onUpdateQueryString = { searchQuery = it },
                                compactMode = layoutConfig.useCompactTopBar,
                                onClose = {
                                    if (searchQuery.isNotEmpty()) {
                                        searchQuery = ""
                                    } else {
                                        isSearchActive = false
                                    }
                                },
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.home_play_activity),
                                style =
                                    if (layoutConfig.useCompactTopBar) {
                                        MaterialTheme.typography.titleMedium
                                    } else {
                                        MaterialTheme.typography.titleLarge
                                    },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    actions = {
                        if (!state.isLoading && !isSearchActive && allSessions.isNotEmpty()) {
                            IconButton(
                                onClick = { isSearchActive = true },
                                modifier = Modifier.lemuroidFocusPopOut(
                                    focusedScale = 1.12f,
                                    focusedElevation = 0.dp,
                                    borderWidth = 1.5.dp,
                                    shape = CircleShape,
                                    useHasFocus = false,
                                ),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = stringResource(R.string.home_play_activity_search_hint),
                                )
                            }
                            IconButton(
                                onClick = { pendingDeleteAll = true },
                                modifier = Modifier.lemuroidFocusPopOut(
                                    focusedScale = 1.12f,
                                    focusedElevation = 0.dp,
                                    borderWidth = 1.5.dp,
                                    shape = CircleShape,
                                    useHasFocus = false,
                                ),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteSweep,
                                    contentDescription = stringResource(R.string.home_play_activity_delete_all_action),
                                )
                            }
                        }
                    },
                )
            }
        },
        contentWindowInsets =
            when {
                layoutConfig.isFullscreen && layoutConfig.avoidDisplayCutout ->
                    WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
                layoutConfig.isFullscreen ->
                    WindowInsets(0, 0, 0, 0)
                else ->
                    ScaffoldDefaults.contentWindowInsets
            },
    ) { padding ->
        val contentModifier =
            Modifier
                .fillMaxSize()
                .padding(padding)
                .focusReturnGroup()
                .let { base ->
                    if (contentFocusRequester != null) {
                        base
                            .focusRequester(contentFocusRequester)
                            .onFocusChanged { onContentFocusChanged?.invoke(it.hasFocus) }
                    } else {
                        base
                    }
                }

        if (state.isLoading) {
            Box(
                modifier = contentModifier,
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        } else if (isTwoPane) {
            Row(modifier = contentModifier) {
                Column(
                    modifier = Modifier
                        .width(leftPaneWidth)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PlayActivityHeroCard(
                        model = chartModel,
                        showChart = allSessions.isNotEmpty(),
                        selectedBucketStartMs = effectiveBucket?.startMs,
                        hasPickedDate = pickedDateStartMs != null,
                        displayDurationMs = heroDisplayDurationMs,
                        filteredCount = filteredSessions.size,
                        filteredAverageMs = filteredAverageMs,
                        streakDays = streakStats.currentDays,
                        bestStreakDays = streakStats.bestDays,
                        topGameTitle = topGameTitle,
                        topPlatformSystemId = topPlatformSystemId,
                        longestSessionMs = longestSessionMs,
                        onHighlightClick = { activeHighlightDialog = it },
                        onSelectBucket = { bucketStart ->
                            selectedBucketStartMs = if (selectedBucketStartMs == bucketStart) null else bucketStart
                        },
                        onStepPrevious = onStepPreviousPeriod,
                        onStepNext = onStepNextPeriod,
                        onOpenDatePicker = { showDatePickerDialog = true },
                        calendarFocusRequester = calendarFocusRequester,
                        compact = true,
                        leftEdgeTarget = FocusRequester.Cancel,
                        rightEdgeTarget = rightPaneEdgeTarget,
                    )

                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        itemsIndexed(PAGE_RANGES) { index, range ->
                            PlayActivityRangePill(
                                range = range,
                                selected = pickedDateStartMs == null && selectedRange == range,
                                onClick = { onSelectRange(range) },
                                extraModifier =
                                    Modifier
                                        .then(
                                            if (index == 0) {
                                                Modifier.focusRequester(fallbackFilterFocusRequester)
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .focusProperties {
                                            if (index == 0) left = FocusRequester.Cancel
                                            if (index == PAGE_RANGES.lastIndex) right = rightPaneEdgeTarget
                                        },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val hasPlatforms = availableSystems.size > 1
                        if (hasPlatforms) {
                            PlatformSelectorPill(
                                systemCounts = systemCounts,
                                totalCount = allSessions.size,
                                selectedSystemIds = effectiveSystemIds,
                                expanded = platformMenuExpanded,
                                onExpandedChange = { platformMenuExpanded = it },
                                onSelectAll = {
                                    selectedSystemIds = emptyList()
                                    platformMenuExpanded = false
                                },
                                onToggleSystem = { systemId ->
                                    selectedSystemIds =
                                        if (systemId in effectiveSystemIds) {
                                            effectiveSystemIds.filterNot { it == systemId }
                                        } else {
                                            effectiveSystemIds.toList() + systemId
                                        }
                                },
                                extraModifier = Modifier.focusProperties { left = FocusRequester.Cancel },
                            )
                        }
                        SortSelectorPill(
                            sortOrder = sortOrder,
                            groupByGame = groupByGame,
                            expanded = sortMenuExpanded,
                            onExpandedChange = { sortMenuExpanded = it },
                            onSelect = { sortOrder = it },
                            extraModifier =
                                if (!hasPlatforms) {
                                    Modifier.focusProperties { left = FocusRequester.Cancel }
                                } else {
                                    Modifier
                                },
                        )
                        GroupByGamePill(
                            selected = groupByGame,
                            onClick = { groupByGame = !groupByGame },
                            extraModifier = Modifier.focusProperties { right = rightPaneEdgeTarget },
                        )
                    }
                }

                VerticalDivider()

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .focusRequester(rightPaneFocusRequester)
                        .focusGroup(),
                ) {
                    PlayActivityListPane(
                        allEmpty = allSessions.isEmpty(),
                        filteredSessions = filteredSessions,
                        groupedSessions = groupedSessions,
                        groupByGame = groupByGame,
                        referenceTimeMs = state.referenceTimeMs,
                        listState = listState,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        blockRowLeftFocus = false,
                        rowFocusRequesters = rowFocusRequesters,
                        onGameDetails = onGameDetails,
                        onDeleteSession = { pendingDeleteSession = it },
                        onDeleteGroup = { pendingDeleteGroup = it },
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = contentModifier,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "hero_activity_card") {
                    PlayActivityHeroCard(
                        model = chartModel,
                        showChart = allSessions.isNotEmpty(),
                        selectedBucketStartMs = effectiveBucket?.startMs,
                        hasPickedDate = pickedDateStartMs != null,
                        displayDurationMs = heroDisplayDurationMs,
                        filteredCount = filteredSessions.size,
                        filteredAverageMs = filteredAverageMs,
                        streakDays = streakStats.currentDays,
                        bestStreakDays = streakStats.bestDays,
                        topGameTitle = topGameTitle,
                        topPlatformSystemId = topPlatformSystemId,
                        longestSessionMs = longestSessionMs,
                        onHighlightClick = { activeHighlightDialog = it },
                        onSelectBucket = { bucketStart ->
                            selectedBucketStartMs = if (selectedBucketStartMs == bucketStart) null else bucketStart
                        },
                        onStepPrevious = onStepPreviousPeriod,
                        onStepNext = onStepNextPeriod,
                        onOpenDatePicker = { showDatePickerDialog = true },
                        calendarFocusRequester = calendarFocusRequester,
                        compact = false,
                        leftEdgeTarget = FocusRequester.Cancel,
                        rightEdgeTarget = FocusRequester.Cancel,
                    )
                }

                item(key = "range_chips") {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        itemsIndexed(PAGE_RANGES) { index, range ->
                            PlayActivityRangePill(
                                range = range,
                                selected = pickedDateStartMs == null && selectedRange == range,
                                onClick = { onSelectRange(range) },
                                extraModifier =
                                    Modifier
                                        .then(
                                            if (index == 0) {
                                                Modifier.focusRequester(fallbackFilterFocusRequester)
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .focusProperties {
                                            if (index == 0) left = FocusRequester.Cancel
                                            if (index == PAGE_RANGES.lastIndex) right = FocusRequester.Cancel
                                        },
                            )
                        }
                    }
                }

                item(key = "controls_row") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val hasPlatforms = availableSystems.size > 1
                        if (hasPlatforms) {
                            PlatformSelectorPill(
                                systemCounts = systemCounts,
                                totalCount = allSessions.size,
                                selectedSystemIds = effectiveSystemIds,
                                expanded = platformMenuExpanded,
                                onExpandedChange = { platformMenuExpanded = it },
                                onSelectAll = {
                                    selectedSystemIds = emptyList()
                                    platformMenuExpanded = false
                                },
                                onToggleSystem = { systemId ->
                                    selectedSystemIds =
                                        if (systemId in effectiveSystemIds) {
                                            effectiveSystemIds.filterNot { it == systemId }
                                        } else {
                                            effectiveSystemIds.toList() + systemId
                                        }
                                },
                                extraModifier = Modifier.focusProperties { left = FocusRequester.Cancel },
                            )
                        }
                        SortSelectorPill(
                            sortOrder = sortOrder,
                            groupByGame = groupByGame,
                            expanded = sortMenuExpanded,
                            onExpandedChange = { sortMenuExpanded = it },
                            onSelect = { sortOrder = it },
                            extraModifier =
                                if (!hasPlatforms) {
                                    Modifier.focusProperties { left = FocusRequester.Cancel }
                                } else {
                                    Modifier
                                },
                        )
                        GroupByGamePill(
                            selected = groupByGame,
                            onClick = { groupByGame = !groupByGame },
                            extraModifier = Modifier.focusProperties { right = FocusRequester.Cancel },
                        )
                    }
                }

                if (filteredSessions.isEmpty()) {
                    item(key = "empty_state") {
                        Text(
                            text = stringResource(
                                if (allSessions.isEmpty()) R.string.home_play_activity_empty else R.string.home_play_activity_empty_filtered,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 28.dp),
                        )
                    }
                } else if (groupByGame) {
                    items(groupedSessions, key = { it.key }) { group ->
                        val rowRequester = remember(group.key) { FocusRequester() }
                        DisposableEffect(group.key) {
                            rowFocusRequesters[group.key] = rowRequester
                            onDispose { rowFocusRequesters.remove(group.key) }
                        }
                        GroupedPlayActivityRow(
                            group = group,
                            referenceTimeMs = state.referenceTimeMs,
                            onClick = group.game?.let { game -> { onGameDetails(game) } },
                            onDeleteClick = { pendingDeleteGroup = group },
                            rowFocusRequester = rowRequester,
                            blockLeftFocus = true,
                        )
                    }
                } else {
                    items(filteredSessions, key = { it.id }) { session ->
                        val rowRequester = remember(session.id) { FocusRequester() }
                        DisposableEffect(session.id) {
                            rowFocusRequesters[session.id] = rowRequester
                            onDispose { rowFocusRequesters.remove(session.id) }
                        }
                        PlayActivityRow(
                            session = session,
                            referenceTimeMs = state.referenceTimeMs,
                            onClick = session.game?.let { game -> { onGameDetails(game) } },
                            onDeleteClick = { pendingDeleteSession = session },
                            rowFocusRequester = rowRequester,
                            blockLeftFocus = true,
                        )
                    }
                }
            }
        }
    }

    pendingDeleteSession?.let { session ->
        DeletePlayActivityEntryDialog(
            session = session,
            onConfirm = {
                val idx = filteredSessions.indexOfFirst { it.id == session.id }
                pendingFocusAfterDeleteKey =
                    when {
                        idx >= 0 && idx + 1 < filteredSessions.size -> filteredSessions[idx + 1].id
                        idx > 0 -> filteredSessions[idx - 1].id
                        else -> FallbackFilterFocusKey
                    }
                viewModel.deleteSession(session.id)
                pendingDeleteSession = null
            },
            onDismiss = { pendingDeleteSession = null },
        )
    }

    pendingDeleteGroup?.let { group ->
        val countText = pluralStringResource(R.plurals.home_play_activity_count, group.sessionCount, group.sessionCount)
        LemuroidAlertDialog(
            onDismissRequest = { pendingDeleteGroup = null },
            title = { Text(text = stringResource(R.string.home_play_activity_delete_group_title)) },
            text = {
                Text(
                    text = stringResource(
                        R.string.home_play_activity_delete_group_message,
                        countText,
                        group.displayTitle,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val idx = groupedSessions.indexOfFirst { it.key == group.key }
                        pendingFocusAfterDeleteKey =
                            when {
                                idx >= 0 && idx + 1 < groupedSessions.size -> groupedSessions[idx + 1].key
                                idx > 0 -> groupedSessions[idx - 1].key
                                else -> FallbackFilterFocusKey
                            }
                        viewModel.deleteSessions(group.sessionIds)
                        pendingDeleteGroup = null
                    },
                ) {
                    Text(
                        text = stringResource(R.string.home_play_activity_delete_action),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteGroup = null }) {
                    Text(text = stringResource(android.R.string.cancel))
                }
            },
        )
    }

    if (pendingDeleteAll) {
        val countText = pluralStringResource(R.plurals.home_play_activity_count, allSessions.size, allSessions.size)
        LemuroidAlertDialog(
            onDismissRequest = { pendingDeleteAll = false },
            title = { Text(text = stringResource(R.string.home_play_activity_delete_all_title)) },
            text = {
                Text(
                    text = stringResource(
                        R.string.home_play_activity_delete_all_message,
                        countText,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingFocusAfterDeleteKey = FallbackFilterFocusKey
                        viewModel.deleteAllSessions()
                        pendingDeleteAll = false
                    },
                ) {
                    Text(
                        text = stringResource(R.string.home_play_activity_delete_all_action),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteAll = false }) {
                    Text(text = stringResource(android.R.string.cancel))
                }
            },
        )
    }

    if (showDatePickerDialog) {
        PlayActivityCalendarDialog(
            sessions = queryAndPlatformSessions,
            selectedDateStartMs = pickedDateStartMs,
            referenceTimeMs = state.referenceTimeMs,
            onSelectDate = { dayStart ->
                pickedDateStartMs = dayStart
                selectedBucketStartMs = null
                showDatePickerDialog = false
                calendarFocusRequestToken += 1
            },
            onClearDate = {
                pickedDateStartMs = null
                selectedBucketStartMs = null
                showDatePickerDialog = false
                calendarFocusRequestToken += 1
            },
            onDismiss = {
                showDatePickerDialog = false
                calendarFocusRequestToken += 1
            },
        )
    }

    activeHighlightDialog?.let { dialogType ->
        PlayActivityHighlightDialog(
            type = dialogType,
            streakStats = streakStats,
            longestPlay = longestPlayHighlight,
            topGame = topGameHighlight,
            topSystem = topSystemHighlight,
            referenceTimeMs = state.referenceTimeMs,
            onOpenCalendar = {
                activeHighlightDialog = null
                showDatePickerDialog = true
            },
            onOpenGameDetails = { game ->
                activeHighlightDialog = null
                onGameDetails(game)
            },
            onFilterSystem = { systemId ->
                activeHighlightDialog = null
                selectedSystemIds = listOf(systemId)
            },
            onDismiss = { activeHighlightDialog = null },
        )
    }
}

private fun startOfLocalDay(
    cal: Calendar,
    timestampMs: Long,
): Long {
    cal.timeInMillis = timestampMs
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
}

private fun addLocalDays(
    timestampMs: Long,
    deltaDays: Int,
): Long =
    Calendar.getInstance().apply {
        timeInMillis = timestampMs
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_YEAR, deltaDays)
    }.timeInMillis

private fun effectiveSessionStart(session: PlayActivityEntry): Long =
    session.startedAt
        .takeIf { it > 0L && it <= session.endedAt }
        ?: (session.endedAt - session.durationMs).coerceAtLeast(0L)

private data class PlayStreakStats(
    val currentDays: Int = 0,
    val currentStartDayMs: Long = 0L,
    val currentEndDayMs: Long = 0L,
    val currentTotalMs: Long = 0L,
    val todayDurationMs: Long = 0L,
    val bestDays: Int = 0,
    val bestStartDayMs: Long = 0L,
    val bestEndDayMs: Long = 0L,
    val bestTotalMs: Long = 0L,
)

private fun computePlayStreakStats(
    sessions: List<PlayActivityEntry>,
    referenceTimeMs: Long,
): PlayStreakStats {
    if (sessions.isEmpty()) return PlayStreakStats()
    val cal = Calendar.getInstance()
    val durationByDay = HashMap<Long, Long>()
    for (session in sessions) {
        val dayStart = startOfLocalDay(cal, session.endedAt)
        durationByDay[dayStart] = (durationByDay[dayStart] ?: 0L) + session.durationMs
    }
    val todayStartMs = startOfLocalDay(cal, referenceTimeMs)
    val todayDurationMs = durationByDay[todayStartMs] ?: 0L
    val qualifyingDays =
        durationByDay.entries
            .filter { it.value >= STREAK_MIN_DAILY_DURATION_MS }
            .map { it.key }
            .sorted()
    if (qualifyingDays.isEmpty()) return PlayStreakStats(todayDurationMs = todayDurationMs)

    var bestDays = 1
    var bestStart = qualifyingDays[0]
    var bestEnd = qualifyingDays[0]
    var bestTotal = durationByDay[qualifyingDays[0]] ?: 0L

    var runDays = 1
    var runStart = qualifyingDays[0]
    var runTotal = bestTotal
    for (index in 1 until qualifyingDays.size) {
        val dayMs = qualifyingDays[index]
        val dayDuration = durationByDay[dayMs] ?: 0L
        cal.timeInMillis = qualifyingDays[index - 1]
        cal.add(Calendar.DAY_OF_YEAR, 1)
        if (dayMs == cal.timeInMillis) {
            runDays++
            runTotal += dayDuration
        } else {
            runDays = 1
            runStart = dayMs
            runTotal = dayDuration
        }
        if (runDays >= bestDays) {
            bestDays = runDays
            bestStart = runStart
            bestEnd = dayMs
            bestTotal = runTotal
        }
    }

    cal.timeInMillis = todayStartMs
    var currentDays = 0
    var currentStart = 0L
    var currentEnd = 0L
    var currentTotal = 0L
    if (todayDurationMs < STREAK_MIN_DAILY_DURATION_MS) {
        cal.add(Calendar.DAY_OF_YEAR, -1)
    }
    while ((durationByDay[cal.timeInMillis] ?: 0L) >= STREAK_MIN_DAILY_DURATION_MS) {
        val dayMs = cal.timeInMillis
        if (currentDays == 0) currentEnd = dayMs
        currentStart = dayMs
        currentTotal += durationByDay[dayMs] ?: 0L
        currentDays++
        cal.add(Calendar.DAY_OF_YEAR, -1)
    }
    return PlayStreakStats(
        currentDays = currentDays,
        currentStartDayMs = currentStart,
        currentEndDayMs = currentEnd,
        currentTotalMs = currentTotal,
        todayDurationMs = todayDurationMs,
        bestDays = maxOf(bestDays, currentDays),
        bestStartDayMs = bestStart,
        bestEndDayMs = bestEnd,
        bestTotalMs = bestTotal,
    )
}

private fun formatSingleDayHeading(
    dayStartMs: Long,
    todayStartMs: Long,
    yesterdayStartMs: Long,
    referenceYear: Int,
    todayLabel: String,
    yesterdayLabel: String,
    locale: Locale,
    cal: Calendar,
): String {
    if (dayStartMs == todayStartMs) return todayLabel
    if (dayStartMs == yesterdayStartMs) return yesterdayLabel
    cal.timeInMillis = dayStartMs
    val pattern =
        if (cal.get(Calendar.YEAR) == referenceYear) {
            "EEE, MMM d"
        } else {
            "EEE, MMM d, yyyy"
        }
    return SimpleDateFormat(pattern, locale).format(Date(dayStartMs))
}

private fun formatDateSpan(
    startMs: Long,
    inclusiveEndMs: Long,
    referenceYear: Int,
    locale: Locale,
    cal: Calendar,
): String {
    cal.timeInMillis = startMs
    val startYear = cal.get(Calendar.YEAR)
    cal.timeInMillis = inclusiveEndMs
    val endYear = cal.get(Calendar.YEAR)
    val startDate = Date(startMs)
    val endDate = Date(inclusiveEndMs)
    return when {
        startYear != endYear -> {
            val fmt = SimpleDateFormat("MMM d, yyyy", locale)
            "${fmt.format(startDate)} – ${fmt.format(endDate)}"
        }
        startYear != referenceYear -> {
            val startFmt = SimpleDateFormat("MMM d", locale)
            val endFmt = SimpleDateFormat("MMM d, yyyy", locale)
            "${startFmt.format(startDate)} – ${endFmt.format(endDate)}"
        }
        else -> {
            val fmt = SimpleDateFormat("MMM d", locale)
            "${fmt.format(startDate)} – ${fmt.format(endDate)}"
        }
    }
}

private fun buildActivityChartModel(
    sessions: List<PlayActivityEntry>,
    selectedRange: PlayActivityTimeRange,
    periodOffset: Int,
    pickedDateStartMs: Long?,
    referenceTimeMs: Long,
    is24Hour: Boolean,
    todayLabel: String,
    yesterdayLabel: String,
    activityTodayTitle: String,
    activity7DaysTitle: String,
    activityAllTimeTitle: String,
    allTimeRangeLabel: String,
): ActivityChartModel {
    val cal = Calendar.getInstance()
    val locale = Locale.getDefault()
    val todayStart = startOfLocalDay(cal, referenceTimeMs)
    cal.timeInMillis = todayStart
    val referenceYear = cal.get(Calendar.YEAR)
    cal.add(Calendar.DAY_OF_YEAR, -1)
    val yesterdayStart = cal.timeInMillis
    val oldestMs = sessions.lastOrNull()?.endedAt

    if (pickedDateStartMs != null) {
        val dayStart = startOfLocalDay(cal, pickedDateStartMs)
        val dayHeading =
            formatSingleDayHeading(
                dayStartMs = dayStart,
                todayStartMs = todayStart,
                yesterdayStartMs = yesterdayStart,
                referenceYear = referenceYear,
                todayLabel = todayLabel,
                yesterdayLabel = yesterdayLabel,
                locale = locale,
                cal = cal,
            )
        return buildSingleDayModel(
            sessions = sessions,
            dayStartMs = dayStart,
            todayStartMs = todayStart,
            referenceTimeMs = referenceTimeMs,
            oldestMs = oldestMs,
            title = dayHeading,
            summaryHeading = dayHeading,
            is24Hour = is24Hour,
            cal = cal,
        )
    }

    return when (selectedRange) {
        PlayActivityTimeRange.TODAY -> {
            cal.timeInMillis = todayStart
            cal.add(Calendar.DAY_OF_YEAR, periodOffset)
            val dayStart = cal.timeInMillis
            val dayHeading =
                formatSingleDayHeading(
                    dayStartMs = dayStart,
                    todayStartMs = todayStart,
                    yesterdayStartMs = yesterdayStart,
                    referenceYear = referenceYear,
                    todayLabel = todayLabel,
                    yesterdayLabel = yesterdayLabel,
                    locale = locale,
                    cal = cal,
                )
            buildSingleDayModel(
                sessions = sessions,
                dayStartMs = dayStart,
                todayStartMs = todayStart,
                referenceTimeMs = referenceTimeMs,
                oldestMs = oldestMs,
                title = if (periodOffset == 0) activityTodayTitle else dayHeading,
                summaryHeading = dayHeading,
                is24Hour = is24Hour,
                cal = cal,
            )
        }
        PlayActivityTimeRange.SEVEN_DAYS ->
            buildMultiDayModel(
                sessions = sessions,
                dayCount = 7,
                periodOffset = periodOffset,
                todayStartMs = todayStart,
                yesterdayStartMs = yesterdayStart,
                referenceYear = referenceYear,
                oldestMs = oldestMs,
                currentTitle = activity7DaysTitle,
                todayLabel = todayLabel,
                yesterdayLabel = yesterdayLabel,
                locale = locale,
                cal = cal,
            )
        PlayActivityTimeRange.MONTH ->
            buildCalendarMonthModel(
                sessions = sessions,
                periodOffset = periodOffset,
                todayStartMs = todayStart,
                referenceTimeMs = referenceTimeMs,
                referenceYear = referenceYear,
                oldestMs = oldestMs,
                locale = locale,
                cal = cal,
            )
        PlayActivityTimeRange.YEAR ->
            buildCalendarYearModel(
                sessions = sessions,
                periodOffset = periodOffset,
                todayStartMs = todayStart,
                referenceTimeMs = referenceTimeMs,
                oldestMs = oldestMs,
                locale = locale,
                cal = cal,
            )
        PlayActivityTimeRange.ALL_TIME ->
            buildAllTimeModel(
                sessions = sessions,
                todayStartMs = todayStart,
                yesterdayStartMs = yesterdayStart,
                referenceTimeMs = referenceTimeMs,
                referenceYear = referenceYear,
                oldestMs = oldestMs,
                title = activityAllTimeTitle,
                summaryHeading = allTimeRangeLabel,
                todayLabel = todayLabel,
                yesterdayLabel = yesterdayLabel,
                locale = locale,
                cal = cal,
            )
    }
}

private fun buildSingleDayModel(
    sessions: List<PlayActivityEntry>,
    dayStartMs: Long,
    todayStartMs: Long,
    referenceTimeMs: Long,
    oldestMs: Long?,
    title: String,
    summaryHeading: String,
    is24Hour: Boolean,
    cal: Calendar,
): ActivityChartModel {
    val blockBounds = LongArray(7)
    for (i in 0..6) {
        cal.timeInMillis = dayStartMs
        if (i < 6) {
            cal.set(Calendar.HOUR_OF_DAY, i * 4)
        } else {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        blockBounds[i] = cal.timeInMillis
    }
    val dayEndMs = blockBounds[6]
    val durationByBlock = LongArray(6)
    val countByBlock = IntArray(6)
    val rawOverlaps = LongArray(6)
    for (session in sessions) {
        if (session.durationMs <= 0L) continue
        val sEnd = session.endedAt
        if (sEnd < dayStartMs || sEnd >= dayEndMs) continue
        val sStart = effectiveSessionStart(session)
        val wallSpan = sEnd - sStart
        if (wallSpan <= 0L) {
            for (i in 0 until 6) {
                if (sEnd >= blockBounds[i] && sEnd < blockBounds[i + 1]) {
                    durationByBlock[i] += session.durationMs
                    countByBlock[i] += 1
                    break
                }
            }
            continue
        }
        var totalRaw = 0L
        var lastHitIndex = -1
        for (i in 0 until 6) {
            val bStart = blockBounds[i]
            val bEnd = blockBounds[i + 1]
            val preMidnight = if (i == 0 && sStart < dayStartMs) dayStartMs - sStart else 0L
            val inBar =
                if (sStart < bEnd && sEnd > bStart) {
                    (minOf(sEnd, bEnd) - maxOf(sStart, bStart)).coerceAtLeast(0L)
                } else {
                    0L
                }
            val raw = preMidnight + inBar
            rawOverlaps[i] = raw
            if (raw > 0L) {
                totalRaw += raw
                lastHitIndex = i
            }
        }
        if (totalRaw <= 0L || lastHitIndex < 0) continue
        var allocated = 0L
        for (i in 0 until 6) {
            val raw = rawOverlaps[i]
            if (raw <= 0L) continue
            val slice =
                if (i == lastHitIndex) {
                    (session.durationMs - allocated).coerceAtLeast(0L)
                } else {
                    ((raw.toDouble() / totalRaw.toDouble()) * session.durationMs).toLong()
                }
            allocated += slice
            durationByBlock[i] += slice
            countByBlock[i] += 1
        }
    }
    val shortLabels =
        if (is24Hour) {
            arrayOf("0", "4", "8", "12", "16", "20")
        } else {
            arrayOf("12a", "4a", "8a", "12p", "4p", "8p")
        }
    val detailRanges =
        if (is24Hour) {
            arrayOf("00:00–04:00", "04:00–08:00", "08:00–12:00", "12:00–16:00", "16:00–20:00", "20:00–24:00")
        } else {
            arrayOf("12 AM–4 AM", "4 AM–8 AM", "8 AM–12 PM", "12 PM–4 PM", "4 PM–8 PM", "8 PM–12 AM")
        }
    val buckets = ArrayList<ActivityBucket>(6)
    for (i in 0 until 6) {
        val bStart = blockBounds[i]
        val bEnd = blockBounds[i + 1]
        buckets.add(
            ActivityBucket(
                startMs = bStart,
                endMs = bEnd,
                shortLabel = shortLabels[i],
                compactLabel = shortLabels[i],
                detailLabel = detailRanges[i],
                durationMs = durationByBlock[i],
                sessionCount = countByBlock[i],
                isCurrent = dayStartMs == todayStartMs && referenceTimeMs in bStart until bEnd,
            ),
        )
    }
    return ActivityChartModel(
        title = title,
        summaryHeading = summaryHeading,
        windowStartMs = dayStartMs,
        windowEndMs = dayEndMs,
        usesOverlapFiltering = true,
        buckets = buckets,
        supportsStepping = true,
        canStepBack = oldestMs != null && oldestMs < dayStartMs,
        canStepForward = dayStartMs < todayStartMs,
    )
}

private fun buildMultiDayModel(
    sessions: List<PlayActivityEntry>,
    dayCount: Int,
    periodOffset: Int,
    todayStartMs: Long,
    yesterdayStartMs: Long,
    referenceYear: Int,
    oldestMs: Long?,
    currentTitle: String,
    todayLabel: String,
    yesterdayLabel: String,
    locale: Locale,
    cal: Calendar,
): ActivityChartModel {
    val dayBounds = LongArray(dayCount + 1)
    cal.timeInMillis = todayStartMs
    cal.add(Calendar.DAY_OF_YEAR, 1 + periodOffset * dayCount - dayCount)
    val windowStart = cal.timeInMillis
    for (i in 0..dayCount) {
        cal.timeInMillis = windowStart
        cal.add(Calendar.DAY_OF_YEAR, i)
        dayBounds[i] = cal.timeInMillis
    }
    val windowEnd = dayBounds[dayCount]
    val durationByDay = LongArray(dayCount)
    val countByDay = IntArray(dayCount)
    for (session in sessions) {
        val endedAt = session.endedAt
        if (endedAt < windowStart || (periodOffset < 0 && endedAt >= windowEnd)) continue
        for (i in 0 until dayCount) {
            if (endedAt >= dayBounds[i] && endedAt < dayBounds[i + 1]) {
                durationByDay[i] += session.durationMs
                countByDay[i] += 1
                break
            }
        }
    }
    val shortDayFormat = SimpleDateFormat("EEE", locale)
    val narrowDayFormat = SimpleDateFormat("EEEEE", locale)
    val buckets = ArrayList<ActivityBucket>(dayCount)
    for (i in 0 until dayCount) {
        val dayStart = dayBounds[i]
        val dayEnd = dayBounds[i + 1]
        val date = Date(dayStart)
        val shortLabel = shortDayFormat.format(date)
        val narrowLabel = runCatching { narrowDayFormat.format(date) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: shortLabel.takeLast(1)
        val detailLabel =
            formatSingleDayHeading(
                dayStartMs = dayStart,
                todayStartMs = todayStartMs,
                yesterdayStartMs = yesterdayStartMs,
                referenceYear = referenceYear,
                todayLabel = todayLabel,
                yesterdayLabel = yesterdayLabel,
                locale = locale,
                cal = cal,
            )
        buckets.add(
            ActivityBucket(
                startMs = dayStart,
                endMs = dayEnd,
                shortLabel = shortLabel,
                compactLabel = if (dayCount <= 3) shortLabel else narrowLabel,
                detailLabel = detailLabel,
                durationMs = durationByDay[i],
                sessionCount = countByDay[i],
                isCurrent = dayStart == todayStartMs,
            ),
        )
    }
    val spanHeading =
        if (periodOffset == 0) {
            currentTitle
        } else {
            formatDateSpan(
                startMs = windowStart,
                inclusiveEndMs = dayBounds[dayCount - 1],
                referenceYear = referenceYear,
                locale = locale,
                cal = cal,
            )
        }
    return ActivityChartModel(
        title = spanHeading,
        summaryHeading = spanHeading,
        windowStartMs = windowStart,
        windowEndMs = windowEnd,
        usesOverlapFiltering = false,
        buckets = buckets,
        supportsStepping = true,
        canStepBack = oldestMs != null && oldestMs < windowStart,
        canStepForward = periodOffset < 0,
    )
}

private fun buildCalendarMonthModel(
    sessions: List<PlayActivityEntry>,
    periodOffset: Int,
    todayStartMs: Long,
    referenceTimeMs: Long,
    referenceYear: Int,
    oldestMs: Long?,
    locale: Locale,
    cal: Calendar,
): ActivityChartModel {
    cal.timeInMillis = todayStartMs
    cal.set(Calendar.DAY_OF_MONTH, 1)
    cal.add(Calendar.MONTH, periodOffset)
    val monthStart = cal.timeInMillis
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val bucketCount = if (daysInMonth > 28) 5 else 4
    val bucketBounds = LongArray(bucketCount + 1)
    val startDays = IntArray(bucketCount)
    val endDays = IntArray(bucketCount)
    for (i in 0 until bucketCount) {
        val startDay = i * 7 + 1
        val endDay = minOf(startDay + 6, daysInMonth)
        startDays[i] = startDay
        endDays[i] = endDay
        cal.timeInMillis = monthStart
        cal.set(Calendar.DAY_OF_MONTH, startDay)
        bucketBounds[i] = cal.timeInMillis
    }
    cal.timeInMillis = monthStart
    cal.add(Calendar.MONTH, 1)
    val monthEnd = cal.timeInMillis
    bucketBounds[bucketCount] = monthEnd

    val durationByBucket = LongArray(bucketCount)
    val countByBucket = IntArray(bucketCount)
    for (session in sessions) {
        val endedAt = session.endedAt
        if (endedAt < monthStart || (periodOffset < 0 && endedAt >= monthEnd)) continue
        for (i in 0 until bucketCount) {
            if (endedAt >= bucketBounds[i] && endedAt < bucketBounds[i + 1]) {
                durationByBucket[i] += session.durationMs
                countByBucket[i] += 1
                break
            }
        }
    }
    val monthTitle = SimpleDateFormat("MMMM yyyy", locale).format(Date(monthStart))
    val shortMonthName = SimpleDateFormat("MMM", locale).format(Date(monthStart))
    val buckets = ArrayList<ActivityBucket>(bucketCount)
    for (i in 0 until bucketCount) {
        val bStart = bucketBounds[i]
        val bEnd = bucketBounds[i + 1]
        val startDay = startDays[i]
        val endDay = endDays[i]
        val rangeLabel = if (startDay == endDay) "$startDay" else "$startDay–$endDay"
        val detailLabel =
            if (startDay == endDay) {
                formatDateSpan(bStart, bStart, referenceYear, locale, cal).substringBefore(" – ")
            } else {
                "$shortMonthName $startDay–$endDay"
            }
        buckets.add(
            ActivityBucket(
                startMs = bStart,
                endMs = bEnd,
                shortLabel = rangeLabel,
                compactLabel = rangeLabel,
                detailLabel = detailLabel,
                durationMs = durationByBucket[i],
                sessionCount = countByBucket[i],
                isCurrent = referenceTimeMs in bStart until bEnd,
            ),
        )
    }
    return ActivityChartModel(
        title = monthTitle,
        summaryHeading = monthTitle,
        windowStartMs = monthStart,
        windowEndMs = monthEnd,
        usesOverlapFiltering = false,
        buckets = buckets,
        supportsStepping = true,
        canStepBack = oldestMs != null && oldestMs < monthStart,
        canStepForward = periodOffset < 0,
    )
}

private fun buildCalendarYearModel(
    sessions: List<PlayActivityEntry>,
    periodOffset: Int,
    todayStartMs: Long,
    referenceTimeMs: Long,
    oldestMs: Long?,
    locale: Locale,
    cal: Calendar,
): ActivityChartModel {
    cal.timeInMillis = todayStartMs
    val targetYear = cal.get(Calendar.YEAR) + periodOffset
    val bounds = LongArray(13)
    for (i in 0..12) {
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.YEAR, targetYear + if (i == 12) 1 else 0)
        cal.set(Calendar.MONTH, if (i == 12) Calendar.JANUARY else i)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        bounds[i] = cal.timeInMillis
    }
    val yearStart = bounds[0]
    val yearEnd = bounds[12]
    val durationByMonth = LongArray(12)
    val countByMonth = IntArray(12)
    for (session in sessions) {
        val endedAt = session.endedAt
        if (endedAt < yearStart || (periodOffset < 0 && endedAt >= yearEnd)) continue
        for (i in 0 until 12) {
            if (endedAt >= bounds[i] && endedAt < bounds[i + 1]) {
                durationByMonth[i] += session.durationMs
                countByMonth[i] += 1
                break
            }
        }
    }
    val shortFmt = SimpleDateFormat("MMM", locale)
    val narrowFmt = SimpleDateFormat("MMMMM", locale)
    val detailFmt = SimpleDateFormat("MMM yyyy", locale)
    val buckets = ArrayList<ActivityBucket>(12)
    for (i in 0 until 12) {
        val bStart = bounds[i]
        val bEnd = bounds[i + 1]
        val date = Date(bStart)
        val shortLabel = shortFmt.format(date)
        val narrowLabel = runCatching { narrowFmt.format(date) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: shortLabel.take(1)
        buckets.add(
            ActivityBucket(
                startMs = bStart,
                endMs = bEnd,
                shortLabel = shortLabel,
                compactLabel = narrowLabel,
                detailLabel = detailFmt.format(date),
                durationMs = durationByMonth[i],
                sessionCount = countByMonth[i],
                isCurrent = referenceTimeMs in bStart until bEnd,
            ),
        )
    }
    val yearText = targetYear.toString()
    return ActivityChartModel(
        title = yearText,
        summaryHeading = yearText,
        windowStartMs = yearStart,
        windowEndMs = yearEnd,
        usesOverlapFiltering = false,
        buckets = buckets,
        supportsStepping = true,
        canStepBack = oldestMs != null && oldestMs < yearStart,
        canStepForward = periodOffset < 0,
    )
}

private fun buildAllTimeModel(
    sessions: List<PlayActivityEntry>,
    todayStartMs: Long,
    yesterdayStartMs: Long,
    referenceTimeMs: Long,
    referenceYear: Int,
    oldestMs: Long?,
    title: String,
    summaryHeading: String,
    todayLabel: String,
    yesterdayLabel: String,
    locale: Locale,
    cal: Calendar,
): ActivityChartModel {
    if (oldestMs == null) {
        val daily =
            buildMultiDayModel(
                sessions = sessions,
                dayCount = 7,
                periodOffset = 0,
                todayStartMs = todayStartMs,
                yesterdayStartMs = yesterdayStartMs,
                referenceYear = referenceYear,
                oldestMs = null,
                currentTitle = title,
                todayLabel = todayLabel,
                yesterdayLabel = yesterdayLabel,
                locale = locale,
                cal = cal,
            )
        return daily.copy(
            title = title,
            summaryHeading = summaryHeading,
            windowStartMs = 0L,
            windowEndMs = Long.MAX_VALUE,
            supportsStepping = false,
            canStepBack = false,
            canStepForward = false,
        )
    }

    val oldestDayStart = startOfLocalDay(cal, oldestMs)
    val spanDays =
        if (oldestDayStart >= todayStartMs) {
            1
        } else {
            ((todayStartMs - oldestDayStart) / (24L * 60L * 60L * 1000L)).toInt() + 1
        }

    if (spanDays <= 7) {
        val daily =
            buildMultiDayModel(
                sessions = sessions,
                dayCount = 7,
                periodOffset = 0,
                todayStartMs = todayStartMs,
                yesterdayStartMs = yesterdayStartMs,
                referenceYear = referenceYear,
                oldestMs = oldestMs,
                currentTitle = title,
                todayLabel = todayLabel,
                yesterdayLabel = yesterdayLabel,
                locale = locale,
                cal = cal,
            )
        return daily.copy(
            title = title,
            summaryHeading = summaryHeading,
            windowStartMs = 0L,
            windowEndMs = Long.MAX_VALUE,
            supportsStepping = false,
            canStepBack = false,
            canStepForward = false,
        )
    }

    if (spanDays <= 56) {
        val weekCount = ((spanDays + 6) / 7).coerceIn(2, 8)
        val bounds = LongArray(weekCount + 1)
        cal.timeInMillis = todayStartMs
        cal.add(Calendar.DAY_OF_YEAR, 1 - weekCount * 7)
        val firstStart = cal.timeInMillis
        for (i in 0..weekCount) {
            cal.timeInMillis = firstStart
            cal.add(Calendar.DAY_OF_YEAR, i * 7)
            bounds[i] = cal.timeInMillis
        }
        val durationByWeek = LongArray(weekCount)
        val countByWeek = IntArray(weekCount)
        for (session in sessions) {
            val endedAt = session.endedAt
            if (endedAt < bounds[0] || endedAt >= bounds[weekCount]) continue
            for (i in 0 until weekCount) {
                if (endedAt >= bounds[i] && endedAt < bounds[i + 1]) {
                    durationByWeek[i] += session.durationMs
                    countByWeek[i] += 1
                    break
                }
            }
        }
        val shortFmt = SimpleDateFormat(if (weekCount <= 4) "MMM d" else "M/d", locale)
        val compactFmt = SimpleDateFormat(if (weekCount <= 4) "M/d" else "d", locale)
        val buckets = ArrayList<ActivityBucket>(weekCount)
        for (i in 0 until weekCount) {
            val bStart = bounds[i]
            val bEnd = bounds[i + 1]
            cal.timeInMillis = bEnd
            cal.add(Calendar.DAY_OF_YEAR, -1)
            val inclusiveEnd = cal.timeInMillis
            buckets.add(
                ActivityBucket(
                    startMs = bStart,
                    endMs = bEnd,
                    shortLabel = shortFmt.format(Date(bStart)),
                    compactLabel = compactFmt.format(Date(bStart)),
                    detailLabel = formatDateSpan(bStart, inclusiveEnd, referenceYear, locale, cal),
                    durationMs = durationByWeek[i],
                    sessionCount = countByWeek[i],
                    isCurrent = referenceTimeMs in bStart until bEnd,
                ),
            )
        }
        return ActivityChartModel(
            title = title,
            summaryHeading = summaryHeading,
            windowStartMs = 0L,
            windowEndMs = Long.MAX_VALUE,
            usesOverlapFiltering = false,
            buckets = buckets,
            supportsStepping = false,
            canStepBack = false,
            canStepForward = false,
        )
    }

    cal.timeInMillis = oldestDayStart
    val oldestYear = cal.get(Calendar.YEAR)
    val oldestMonth = cal.get(Calendar.MONTH)
    cal.timeInMillis = todayStartMs
    val todayYear = cal.get(Calendar.YEAR)
    val todayMonth = cal.get(Calendar.MONTH)
    val monthSpan = (todayYear - oldestYear) * 12 + (todayMonth - oldestMonth) + 1

    if (monthSpan in 2..MAX_ALL_TIME_BARS) {
        val bounds = LongArray(monthSpan + 1)
        for (i in 0..monthSpan) {
            cal.timeInMillis = todayStartMs
            cal.set(Calendar.DAY_OF_MONTH, 1)
            cal.add(Calendar.MONTH, i - (monthSpan - 1))
            bounds[i] = cal.timeInMillis
        }
        val durationByMonth = LongArray(monthSpan)
        val countByMonth = IntArray(monthSpan)
        for (session in sessions) {
            val endedAt = session.endedAt
            if (endedAt < bounds[0] || endedAt >= bounds[monthSpan]) continue
            for (i in 0 until monthSpan) {
                if (endedAt >= bounds[i] && endedAt < bounds[i + 1]) {
                    durationByMonth[i] += session.durationMs
                    countByMonth[i] += 1
                    break
                }
            }
        }
        val shortFmt = SimpleDateFormat("MMM", locale)
        val narrowFmt = SimpleDateFormat("MMMMM", locale)
        val detailFmt = SimpleDateFormat("MMM yyyy", locale)
        val buckets = ArrayList<ActivityBucket>(monthSpan)
        for (i in 0 until monthSpan) {
            val bStart = bounds[i]
            val bEnd = bounds[i + 1]
            val date = Date(bStart)
            val shortLabel = shortFmt.format(date)
            val narrowLabel = runCatching { narrowFmt.format(date) }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: shortLabel.take(1)
            buckets.add(
                ActivityBucket(
                    startMs = bStart,
                    endMs = bEnd,
                    shortLabel = shortLabel,
                    compactLabel = if (monthSpan > 6) narrowLabel else shortLabel,
                    detailLabel = detailFmt.format(date),
                    durationMs = durationByMonth[i],
                    sessionCount = countByMonth[i],
                    isCurrent = referenceTimeMs in bStart until bEnd,
                ),
            )
        }
        return ActivityChartModel(
            title = title,
            summaryHeading = summaryHeading,
            windowStartMs = 0L,
            windowEndMs = Long.MAX_VALUE,
            usesOverlapFiltering = false,
            buckets = buckets,
            supportsStepping = false,
            canStepBack = false,
            canStepForward = false,
        )
    }

    val endYear = maxOf(todayYear, oldestYear)
    val startYear = maxOf(oldestYear, endYear - (MAX_ALL_TIME_BARS - 1))
    val yearCount = (endYear - startYear + 1).coerceIn(1, MAX_ALL_TIME_BARS)
    val bounds = LongArray(yearCount + 1)
    for (i in 0..yearCount) {
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.YEAR, startYear + i)
        cal.set(Calendar.MONTH, Calendar.JANUARY)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        bounds[i] = cal.timeInMillis
    }
    val durationByYear = LongArray(yearCount)
    val countByYear = IntArray(yearCount)
    for (session in sessions) {
        val endedAt = session.endedAt
        if (endedAt < bounds[0] || endedAt >= bounds[yearCount]) continue
        for (i in 0 until yearCount) {
            if (endedAt >= bounds[i] && endedAt < bounds[i + 1]) {
                durationByYear[i] += session.durationMs
                countByYear[i] += 1
                break
            }
        }
    }
    val buckets = ArrayList<ActivityBucket>(yearCount)
    for (i in 0 until yearCount) {
        val year = startYear + i
        val yearText = year.toString()
        val shortYearText = (year % 100).toString().padStart(2, '0')
        buckets.add(
            ActivityBucket(
                startMs = bounds[i],
                endMs = bounds[i + 1],
                shortLabel = if (yearCount > 8) shortYearText else yearText,
                compactLabel = if (yearCount > 5) shortYearText else yearText,
                detailLabel = yearText,
                durationMs = durationByYear[i],
                sessionCount = countByYear[i],
                isCurrent = year == todayYear,
            ),
        )
    }
    return ActivityChartModel(
        title = title,
        summaryHeading = summaryHeading,
        windowStartMs = 0L,
        windowEndMs = Long.MAX_VALUE,
        usesOverlapFiltering = false,
        buckets = buckets,
        supportsStepping = false,
        canStepBack = false,
        canStepForward = false,
    )
}

@Composable
private fun PlayActivityHighlightPill(
    label: String,
    value: String,
    leading: @Composable () -> Unit,
    onClick: () -> Unit,
    maxValueWidth: Dp = Dp.Unspecified,
    modifier: Modifier = Modifier,
) {
    val pillShape = RoundedCornerShape(10.5.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val textStyle = MaterialTheme.typography.labelMedium.copy(
        fontSize = 12.8.sp,
        lineHeight = 17.sp,
    )
    Surface(
        shape = pillShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
            .clip(pillShape)
            .lemuroidFocusPopOut(
                focusedScale = 1.04f,
                focusedElevation = 0.dp,
                borderWidth = 1.5.dp,
                shape = pillShape,
                useHasFocus = false,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading()
            Spacer(modifier = Modifier.width(5.5.dp))
            Text(
                text = label,
                style = textStyle,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = "•",
                style = textStyle,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 2.5.dp),
            )
            Text(
                text = value,
                style = textStyle,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    if (maxValueWidth != Dp.Unspecified) {
                        Modifier.widthIn(max = maxValueWidth)
                    } else {
                        Modifier
                    },
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ChartHeaderIconButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean = true,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val tint =
        when {
            !active -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
            highlighted -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(
                if (highlighted && active) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                } else {
                    Color.Transparent
                },
            )
            .lemuroidFocusPopOut(
                focusedScale = 1.08f,
                focusedElevation = 0.dp,
                borderWidth = 1.5.dp,
                shape = CircleShape,
                useHasFocus = false,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = if (active) LocalIndication.current else null,
                onClick = {
                    if (active) {
                        onClick()
                    }
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun PlayActivityHeroCard(
    model: ActivityChartModel,
    showChart: Boolean,
    selectedBucketStartMs: Long?,
    hasPickedDate: Boolean,
    displayDurationMs: Long,
    filteredCount: Int,
    filteredAverageMs: Long,
    streakDays: Int,
    bestStreakDays: Int,
    topGameTitle: String?,
    topPlatformSystemId: String?,
    longestSessionMs: Long,
    onHighlightClick: (HighlightDialogType) -> Unit,
    onSelectBucket: (Long) -> Unit,
    onStepPrevious: () -> Unit,
    onStepNext: () -> Unit,
    onOpenDatePicker: () -> Unit,
    calendarFocusRequester: FocusRequester,
    compact: Boolean,
    leftEdgeTarget: FocusRequester,
    rightEdgeTarget: FocusRequester,
) {
    val buckets = model.buckets
    val maxDurationMs = remember(buckets) { buckets.maxOfOrNull { it.durationMs } ?: 0L }
    val selectedBucket = remember(buckets, selectedBucketStartMs) {
        buckets.firstOrNull { it.startMs == selectedBucketStartMs }
    }
    val topPlatformName = topPlatformSystemId?.let { id ->
        GameSystem.findById(id)?.let { stringResource(it.shortTitleResId) } ?: id.uppercase(Locale.ROOT)
    }
    val countText = pluralStringResource(R.plurals.home_play_activity_count, filteredCount, filteredCount)
    val subtitleText =
        if (selectedBucket != null) {
            val bucketCountText =
                pluralStringResource(
                    R.plurals.home_play_activity_count,
                    selectedBucket.sessionCount,
                    selectedBucket.sessionCount,
                )
            stringResource(
                R.string.home_play_activity_subtitle_format,
                selectedBucket.detailLabel,
                bucketCountText,
            )
        } else if (filteredCount > 0 && filteredAverageMs > 0L) {
            stringResource(
                R.string.home_play_activity_subtitle_format,
                countText,
                stringResource(
                    R.string.home_play_activity_avg_inline_format,
                    PlayTimeFormatter.format(filteredAverageMs),
                ),
            )
        } else {
            countText
        }

    val showBestStreak = bestStreakDays >= 2 && bestStreakDays > streakDays
    val hasHighlights =
        streakDays >= 2 ||
            showBestStreak ||
            longestSessionMs > 0L ||
            topGameTitle != null ||
            topPlatformName != null
    val barAreaHeight = if (compact) 52.dp else 72.dp
    val maxBarWidth =
        when {
            buckets.size > 8 -> 16.dp
            compact -> 18.dp
            else -> 20.dp
        }
    val guideLineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f)

    val controlsRow: @Composable () -> Unit = {
        Row(
            modifier = Modifier.focusGroup(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (model.supportsStepping) {
                ChartHeaderIconButton(
                    icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.home_play_activity_chart_prev_period),
                    active = model.canStepBack,
                    onClick = onStepPrevious,
                    modifier = Modifier
                        .focusReturnItem()
                        .focusProperties { left = leftEdgeTarget },
                )
                ChartHeaderIconButton(
                    icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.home_play_activity_chart_next_period),
                    active = model.canStepForward,
                    onClick = onStepNext,
                    modifier = Modifier.focusReturnItem(),
                )
            }
            ChartHeaderIconButton(
                icon = Icons.Outlined.CalendarToday,
                contentDescription = stringResource(R.string.home_play_activity_pick_date),
                active = true,
                highlighted = hasPickedDate,
                onClick = onOpenDatePicker,
                modifier = Modifier
                    .focusReturnItem()
                    .focusRequester(calendarFocusRequester)
                    .focusProperties {
                        if (!model.supportsStepping) left = leftEdgeTarget
                        right = rightEdgeTarget
                    },
            )
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.50f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (compact) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = model.title,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = PlayTimeFormatter.format(displayDurationMs),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selectedBucket != null) FontWeight.Medium else FontWeight.Normal,
                        color =
                            if (selectedBucket != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (showChart) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        controlsRow()
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = model.title,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = PlayTimeFormatter.format(displayDurationMs),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selectedBucket != null) FontWeight.Medium else FontWeight.Normal,
                            color =
                                if (selectedBucket != null) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (showChart) {
                        controlsRow()
                    }
                }
            }

            if (showChart) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (maxDurationMs > 0L) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Canvas(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(1.dp),
                            ) {
                                drawLine(
                                    color = guideLineColor,
                                    start = Offset(0f, size.height / 2f),
                                    end = Offset(size.width, size.height / 2f),
                                    strokeWidth = size.height,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
                                )
                            }
                            Text(
                                text = PlayTimeFormatter.format(maxDurationMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                maxLines = 1,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusGroup(),
                        horizontalArrangement = Arrangement.spacedBy(if (buckets.size > 8) 2.dp else 6.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        buckets.forEachIndexed { index, bucket ->
                            val isSelected = selectedBucket?.startMs == bucket.startMs
                            val fraction =
                                if (maxDurationMs > 0L && bucket.durationMs > 0L) {
                                    (bucket.durationMs.toFloat() / maxDurationMs.toFloat()).coerceIn(0.10f, 1f)
                                } else {
                                    0f
                                }
                            val barColor =
                                when {
                                    isSelected -> MaterialTheme.colorScheme.primary
                                    bucket.durationMs <= 0L -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                    bucket.isCurrent -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.58f)
                                }
                            val interactionSource = remember { MutableInteractionSource() }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (isSelected) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                        } else {
                                            Color.Transparent
                                        },
                                    )
                                    .focusReturnItem()
                                    .focusProperties {
                                        if (index == 0) left = leftEdgeTarget
                                        if (index == buckets.lastIndex) right = rightEdgeTarget
                                    }
                                    .lemuroidFocusPopOut(
                                        focusedScale = 1.06f,
                                        focusedElevation = 0.dp,
                                        borderWidth = 1.5.dp,
                                        shape = RoundedCornerShape(8.dp),
                                        useHasFocus = false,
                                    )
                                    .clickable(
                                        interactionSource = interactionSource,
                                        indication = LocalIndication.current,
                                        onClick = { onSelectBucket(bucket.startMs) },
                                    )
                                    .padding(vertical = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(barAreaHeight),
                                    contentAlignment = Alignment.BottomCenter,
                                ) {
                                    val barHeight = if (fraction > 0f) barAreaHeight * fraction else 4.dp
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(if (buckets.size > 8) 0.68f else 0.58f),
                                        contentAlignment = Alignment.BottomCenter,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .widthIn(max = maxBarWidth)
                                                .fillMaxWidth()
                                                .height(barHeight)
                                                .clip(
                                                    RoundedCornerShape(
                                                        topStart = 5.dp,
                                                        topEnd = 5.dp,
                                                        bottomStart = 2.dp,
                                                        bottomEnd = 2.dp,
                                                    ),
                                                )
                                                .background(barColor),
                                        )
                                    }
                                }
                                Text(
                                    text = if (compact) bucket.compactLabel else bucket.shortLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (bucket.isCurrent || isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color =
                                        if (bucket.isCurrent || isSelected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Clip,
                                )
                            }
                        }
                    }
                }
            }

            if (hasHighlights) {
                val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
                val streakAccent = if (isDarkTheme) Color(0xFFFF9800) else Color(0xFFE65100)
                val bestStreakAccent = if (isDarkTheme) Color(0xFFFF7043) else Color(0xFFD84315)
                val goldAccent = if (isDarkTheme) Color(0xFFFFC107) else Color(0xFFB8860B)
                val topGameAccent = if (isDarkTheme) Color(0xFF42A5F5) else Color(0xFF1565C0)
                val visibleHighlightTypes = buildList {
                    if (streakDays >= 2) add(HighlightDialogType.CURRENT_STREAK)
                    if (showBestStreak) add(HighlightDialogType.BEST_STREAK)
                    if (longestSessionMs > 0L) add(HighlightDialogType.LONGEST_PLAY)
                    if (topGameTitle != null) add(HighlightDialogType.TOP_GAME)
                    if (topPlatformSystemId != null && topPlatformName != null) add(HighlightDialogType.TOP_SYSTEM)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    visibleHighlightTypes.forEachIndexed { index, type ->
                        val edgeModifier = Modifier.focusProperties {
                            if (index == 0) left = leftEdgeTarget
                            if (index == visibleHighlightTypes.lastIndex) right = rightEdgeTarget
                        }
                        when (type) {
                            HighlightDialogType.CURRENT_STREAK ->
                                PlayActivityHighlightPill(
                                    label = stringResource(R.string.home_play_activity_streak_label),
                                    value = pluralStringResource(
                                        R.plurals.home_play_activity_days_count,
                                        streakDays,
                                        streakDays,
                                    ),
                                    onClick = { onHighlightClick(HighlightDialogType.CURRENT_STREAK) },
                                    modifier = edgeModifier,
                                    leading = {
                                        Icon(
                                            imageVector = Icons.Default.LocalFireDepartment,
                                            contentDescription = null,
                                            tint = streakAccent,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    },
                                )
                            HighlightDialogType.BEST_STREAK ->
                                PlayActivityHighlightPill(
                                    label = stringResource(R.string.home_play_activity_best_streak_label),
                                    value = pluralStringResource(
                                        R.plurals.home_play_activity_days_count,
                                        bestStreakDays,
                                        bestStreakDays,
                                    ),
                                    onClick = { onHighlightClick(HighlightDialogType.BEST_STREAK) },
                                    modifier = edgeModifier,
                                    leading = {
                                        Icon(
                                            imageVector = Icons.Default.MilitaryTech,
                                            contentDescription = null,
                                            tint = bestStreakAccent,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    },
                                )
                            HighlightDialogType.LONGEST_PLAY ->
                                PlayActivityHighlightPill(
                                    label = stringResource(R.string.home_play_activity_longest_label),
                                    value = PlayTimeFormatter.format(longestSessionMs),
                                    onClick = { onHighlightClick(HighlightDialogType.LONGEST_PLAY) },
                                    modifier = edgeModifier,
                                    leading = {
                                        Icon(
                                            imageVector = Icons.Default.EmojiEvents,
                                            contentDescription = null,
                                            tint = goldAccent,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    },
                                )
                            HighlightDialogType.TOP_GAME ->
                                PlayActivityHighlightPill(
                                    label = stringResource(R.string.home_play_activity_top_game_label),
                                    value = topGameTitle.orEmpty(),
                                    onClick = { onHighlightClick(HighlightDialogType.TOP_GAME) },
                                    maxValueWidth = 165.dp,
                                    modifier = edgeModifier,
                                    leading = {
                                        Icon(
                                            imageVector = Icons.Default.Star,
                                            contentDescription = null,
                                            tint = topGameAccent,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    },
                                )
                            HighlightDialogType.TOP_SYSTEM ->
                                PlayActivityHighlightPill(
                                    label = stringResource(R.string.home_play_activity_top_platform_label),
                                    value = topPlatformName.orEmpty(),
                                    onClick = { onHighlightClick(HighlightDialogType.TOP_SYSTEM) },
                                    modifier = edgeModifier,
                                    leading = {
                                        PlayActivityPlatformBadge(
                                            systemId = topPlatformSystemId.orEmpty(),
                                            systemLabel = topPlatformName.orEmpty(),
                                            sizeDp = 18,
                                        )
                                    },
                                )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
private fun PlayActivityHighlightDialog(
    type: HighlightDialogType,
    streakStats: PlayStreakStats,
    longestPlay: LongestPlayHighlight?,
    topGame: TopGameHighlight?,
    topSystem: TopSystemHighlight?,
    referenceTimeMs: Long,
    onOpenCalendar: () -> Unit,
    onOpenGameDetails: (Game) -> Unit,
    onFilterSystem: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val locale = Locale.getDefault()
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val isAmoled = LocalAmoledBlack.current
    val amoledSystemTray = LocalAmoledSystemTray.current
    val thumbRevision by PlayActivityThumbnailManager.revision.collectAsState()
    val maxDialogHeight = (LocalConfiguration.current.screenHeightDp * 0.90f).dp
    val referenceYear = remember(referenceTimeMs) {
        Calendar.getInstance().apply { timeInMillis = referenceTimeMs }.get(Calendar.YEAR)
    }

    val streakAccent = if (isDarkTheme) Color(0xFFFF9800) else Color(0xFFE65100)
    val bestStreakAccent = if (isDarkTheme) Color(0xFFFF7043) else Color(0xFFD84315)
    val activeGreenAccent = if (isDarkTheme) Color(0xFF66BB6A) else Color(0xFF2E7D32)
    val goldAccent = if (isDarkTheme) Color(0xFFFFC107) else Color(0xFFB8860B)
    val topGameAccent = if (isDarkTheme) Color(0xFF42A5F5) else Color(0xFF1565C0)
    val defaultSystemAccent = MaterialTheme.colorScheme.primary

    val hasValidContent =
        when (type) {
            HighlightDialogType.CURRENT_STREAK -> streakStats.currentDays >= 2
            HighlightDialogType.BEST_STREAK -> streakStats.bestDays >= 2
            HighlightDialogType.LONGEST_PLAY -> longestPlay != null
            HighlightDialogType.TOP_GAME -> topGame != null
            HighlightDialogType.TOP_SYSTEM -> topSystem != null
        }
    if (!hasValidContent) {
        LaunchedEffect(type) { onDismiss() }
        return
    }

    val systemAccentFor: (String) -> Color = { systemId ->
        val meta = GameSystem.findById(systemId)?.id?.let(MetaSystemID::fromSystemID)
        if (meta != null && !amoledSystemTray) {
            Color(meta.color())
        } else {
            defaultSystemAccent
        }
    }

    val accentColor =
        when (type) {
            HighlightDialogType.CURRENT_STREAK -> streakAccent
            HighlightDialogType.BEST_STREAK -> bestStreakAccent
            HighlightDialogType.LONGEST_PLAY -> goldAccent
            HighlightDialogType.TOP_GAME -> topGameAccent
            HighlightDialogType.TOP_SYSTEM -> systemAccentFor(topSystem!!.systemId)
        }

    LemuroidDialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (isAmoled) Color.Black else MaterialTheme.colorScheme.surface,
            tonalElevation = if (isAmoled) 0.dp else 6.dp,
            border = amoledOverlayBorder(),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxDialogHeight),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(
                            width = 2.dp,
                            color = accentColor,
                            shape = RoundedCornerShape(14.dp),
                        )
                        .background(accentColor.copy(alpha = if (isDarkTheme) 0.14f else 0.10f)),
                    contentAlignment = Alignment.Center,
                ) {
                    when (type) {
                        HighlightDialogType.CURRENT_STREAK ->
                            Icon(
                                imageVector = Icons.Default.LocalFireDepartment,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(40.dp),
                            )
                        HighlightDialogType.BEST_STREAK ->
                            Icon(
                                imageVector = Icons.Default.MilitaryTech,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(40.dp),
                            )
                        HighlightDialogType.LONGEST_PLAY -> {
                            val entry = longestPlay!!.entry
                            val hasThumb = remember(entry.game, entry.thumbnailKey, thumbRevision) {
                                entry.game != null ||
                                    PlayActivityThumbnailManager.existingFileForKey(context, entry.thumbnailKey) != null
                            }
                            if (hasThumb) {
                                PlayActivityGameThumbnail(
                                    game = entry.game,
                                    thumbnailKey = entry.thumbnailKey,
                                    displayTitle = entry.displayTitle,
                                    sizeDp = 66,
                                    cornerRadiusDp = 10,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.EmojiEvents,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(40.dp),
                                )
                            }
                        }
                        HighlightDialogType.TOP_GAME -> {
                            val top = topGame!!
                            val hasThumb = remember(top.game, top.thumbnailKey, thumbRevision) {
                                top.game != null ||
                                    PlayActivityThumbnailManager.existingFileForKey(context, top.thumbnailKey) != null
                            }
                            if (hasThumb) {
                                PlayActivityGameThumbnail(
                                    game = top.game,
                                    thumbnailKey = top.thumbnailKey,
                                    displayTitle = top.displayTitle,
                                    sizeDp = 66,
                                    cornerRadiusDp = 10,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(40.dp),
                                )
                            }
                        }
                        HighlightDialogType.TOP_SYSTEM -> {
                            val sys = topSystem!!
                            val gameSystem = remember(sys.systemId) { GameSystem.findById(sys.systemId) }
                            val metaSystem = remember(gameSystem) { gameSystem?.id?.let(MetaSystemID::fromSystemID) }
                            val label = gameSystem?.let { stringResource(it.shortTitleResId) }
                                ?: sys.systemId.uppercase(Locale.ROOT)
                            if (metaSystem != null) {
                                Image(
                                    painter = painterResource(id = metaSystem.imageResId),
                                    contentDescription = label,
                                    contentScale = ContentScale.Fit,
                                    colorFilter =
                                        if (amoledSystemTray) {
                                            ColorFilter.tint(MaterialTheme.colorScheme.onSurface)
                                        } else {
                                            null
                                        },
                                    modifier = Modifier.size(46.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.SportsEsports,
                                    contentDescription = label,
                                    tint = accentColor,
                                    modifier = Modifier.size(40.dp),
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                var primaryActionLabel: String? = null
                var primaryAction: (() -> Unit)? = null

                when (type) {
                    HighlightDialogType.CURRENT_STREAK -> {
                        val cal = remember { Calendar.getInstance() }
                        val spanText = remember(streakStats.currentStartDayMs, streakStats.currentEndDayMs, referenceYear, locale) {
                            formatDateSpan(
                                streakStats.currentStartDayMs,
                                streakStats.currentEndDayMs,
                                referenceYear,
                                locale,
                                cal,
                            )
                        }
                        val dailyAvgMs =
                            if (streakStats.currentDays > 0) streakStats.currentTotalMs / streakStats.currentDays else 0L
                        val todayGoalDone = streakStats.todayDurationMs >= STREAK_MIN_DAILY_DURATION_MS
                        val remainingMs = (STREAK_MIN_DAILY_DURATION_MS - streakStats.todayDurationMs).coerceAtLeast(0L)
                        val remainingMinutes = ((remainingMs + 59_999L) / 60_000L).coerceAtLeast(1L)
                        val progressFraction =
                            (streakStats.todayDurationMs.toFloat() / STREAK_MIN_DAILY_DURATION_MS.toFloat())
                                .coerceIn(0f, 1f)
                        val barColor = if (todayGoalDone) activeGreenAccent else streakAccent

                        Text(
                            text = pluralStringResource(
                                R.plurals.home_play_activity_dialog_streak_title,
                                streakStats.currentDays,
                                streakStats.currentDays,
                            ),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = streakAccent,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = spanText,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            HighlightDialogBadge(
                                text =
                                    if (todayGoalDone) {
                                        stringResource(R.string.home_play_activity_dialog_active_today)
                                    } else {
                                        stringResource(
                                            R.string.home_play_activity_dialog_today_progress,
                                            PlayTimeFormatter.format(streakStats.todayDurationMs),
                                        )
                                    },
                                accentColor = barColor,
                            )
                            HighlightDialogBadge(
                                text = stringResource(
                                    R.string.home_play_activity_dialog_total_format,
                                    PlayTimeFormatter.format(streakStats.currentTotalMs),
                                ),
                            )
                            HighlightDialogBadge(
                                text = stringResource(
                                    R.string.home_play_activity_dialog_daily_avg_format,
                                    PlayTimeFormatter.format(dailyAvgMs),
                                ),
                            )
                            if (streakStats.bestDays > streakStats.currentDays) {
                                HighlightDialogBadge(
                                    text = pluralStringResource(
                                        R.plurals.home_play_activity_dialog_best_days,
                                        streakStats.bestDays,
                                        streakStats.bestDays,
                                    ),
                                    accentColor = bestStreakAccent,
                                )
                            } else {
                                HighlightDialogBadge(
                                    text = stringResource(R.string.home_play_activity_dialog_all_time_record),
                                    accentColor = streakAccent,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        HighlightDialogProgressBar(
                            fraction = progressFraction,
                            color = barColor,
                            caption =
                                if (todayGoalDone) {
                                    stringResource(
                                        R.string.home_play_activity_dialog_today_goal_done,
                                        PlayTimeFormatter.format(streakStats.todayDurationMs),
                                    )
                                } else {
                                    stringResource(
                                        R.string.home_play_activity_dialog_today_goal_remaining,
                                        PlayTimeFormatter.format(remainingMinutes * 60_000L),
                                    )
                                },
                        )

                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.home_play_activity_streak_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            textAlign = TextAlign.Center,
                        )

                        primaryActionLabel = stringResource(R.string.home_play_activity_dialog_open_calendar)
                        primaryAction = onOpenCalendar
                    }

                    HighlightDialogType.BEST_STREAK -> {
                        val cal = remember { Calendar.getInstance() }
                        val spanText = remember(streakStats.bestStartDayMs, streakStats.bestEndDayMs, referenceYear, locale) {
                            formatDateSpan(
                                streakStats.bestStartDayMs,
                                streakStats.bestEndDayMs,
                                referenceYear,
                                locale,
                                cal,
                            )
                        }
                        val dailyAvgMs =
                            if (streakStats.bestDays > 0) streakStats.bestTotalMs / streakStats.bestDays else 0L
                        val remainingToTie = (streakStats.bestDays - streakStats.currentDays).coerceAtLeast(1)
                        val progressFraction =
                            if (streakStats.bestDays > 0) {
                                (streakStats.currentDays.toFloat() / streakStats.bestDays.toFloat()).coerceIn(0f, 1f)
                            } else {
                                0f
                            }

                        Text(
                            text = pluralStringResource(
                                R.plurals.home_play_activity_dialog_best_streak_title,
                                streakStats.bestDays,
                                streakStats.bestDays,
                            ),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = bestStreakAccent,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = spanText,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            HighlightDialogBadge(
                                text = stringResource(R.string.home_play_activity_dialog_all_time_record),
                                accentColor = bestStreakAccent,
                            )
                            HighlightDialogBadge(
                                text = stringResource(
                                    R.string.home_play_activity_dialog_total_format,
                                    PlayTimeFormatter.format(streakStats.bestTotalMs),
                                ),
                            )
                            HighlightDialogBadge(
                                text = stringResource(
                                    R.string.home_play_activity_dialog_daily_avg_format,
                                    PlayTimeFormatter.format(dailyAvgMs),
                                ),
                            )
                            if (streakStats.currentDays > 0) {
                                HighlightDialogBadge(
                                    text = pluralStringResource(
                                        R.plurals.home_play_activity_dialog_current_days,
                                        streakStats.currentDays,
                                        streakStats.currentDays,
                                    ),
                                    accentColor = streakAccent,
                                )
                            } else {
                                HighlightDialogBadge(
                                    text = stringResource(R.string.home_play_activity_dialog_no_active_streak),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        HighlightDialogProgressBar(
                            fraction = progressFraction,
                            color = bestStreakAccent,
                            caption = pluralStringResource(
                                R.plurals.home_play_activity_dialog_best_progress,
                                remainingToTie,
                                streakStats.currentDays,
                                streakStats.bestDays,
                                remainingToTie,
                            ),
                        )

                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.home_play_activity_streak_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            textAlign = TextAlign.Center,
                        )

                        primaryActionLabel = stringResource(R.string.home_play_activity_dialog_open_calendar)
                        primaryAction = onOpenCalendar
                    }

                    HighlightDialogType.LONGEST_PLAY -> {
                        val data = longestPlay!!
                        val entry = data.entry
                        val systemShort = GameSystem.findById(entry.systemId)
                            ?.let { stringResource(it.shortTitleResId) }
                            ?: entry.systemId.uppercase(Locale.ROOT)
                        val sysAccent = systemAccentFor(entry.systemId)
                        val datePart = formatPlayActivityDate(entry.endedAt, referenceTimeMs, includeTime = false)
                        val timeFmt = remember(context) { DateFormat.getTimeFormat(context) }
                        val startTimeText = remember(entry.startedAt, entry.endedAt, entry.durationMs, timeFmt) {
                            timeFmt.format(Date(effectiveSessionStart(entry)))
                        }
                        val endTimeText = remember(entry.endedAt, timeFmt) {
                            timeFmt.format(Date(entry.endedAt))
                        }
                        val dateSpanBadge =
                            if (startTimeText != endTimeText) {
                                stringResource(
                                    R.string.home_play_activity_dialog_time_span_format,
                                    datePart,
                                    startTimeText,
                                    endTimeText,
                                )
                            } else {
                                stringResource(R.string.home_play_activity_subtitle_format, datePart, endTimeText)
                            }
                        val multiplierText =
                            if (data.averageMs > 0L && entry.durationMs > data.averageMs) {
                                val ratio = entry.durationMs.toDouble() / data.averageMs.toDouble()
                                if (ratio >= 1.15) {
                                    stringResource(
                                        R.string.home_play_activity_dialog_avg_multiplier_format,
                                        String.format(locale, "%.1f", ratio),
                                    )
                                } else {
                                    null
                                }
                            } else {
                                null
                            }
                        val shareFraction =
                            if (data.periodTotalMs > 0L) {
                                (entry.durationMs.toFloat() / data.periodTotalMs.toFloat()).coerceIn(0f, 1f)
                            } else {
                                0f
                            }
                        val sharePercent = (shareFraction * 100f).roundToInt().coerceIn(0, 100)

                        Text(
                            text = PlayTimeFormatter.format(entry.durationMs),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = goldAccent,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = entry.displayTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            HighlightDialogBadge(text = systemShort, accentColor = sysAccent)
                            HighlightDialogBadge(text = dateSpanBadge)
                            if (multiplierText != null) {
                                HighlightDialogBadge(text = multiplierText, accentColor = goldAccent)
                            }
                            if (entry.game == null) {
                                HighlightDialogBadge(
                                    text = stringResource(R.string.home_play_activity_dialog_removed_from_library),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(
                                R.string.home_play_activity_dialog_longest_subtitle_format,
                                data.periodTitle,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )

                        if (data.periodTotalMs > entry.durationMs) {
                            Spacer(modifier = Modifier.height(10.dp))
                            HighlightDialogProgressBar(
                                fraction = shareFraction,
                                color = goldAccent,
                                caption = stringResource(
                                    R.string.home_play_activity_dialog_period_share_format,
                                    sharePercent,
                                    data.periodTitle,
                                ),
                            )
                        }

                        entry.game?.let { game ->
                            primaryActionLabel = stringResource(R.string.home_play_activity_dialog_game_details)
                            primaryAction = { onOpenGameDetails(game) }
                        }
                    }

                    HighlightDialogType.TOP_GAME -> {
                        val data = topGame!!
                        val systemShort = GameSystem.findById(data.systemId)
                            ?.let { stringResource(it.shortTitleResId) }
                            ?: data.systemId.uppercase(Locale.ROOT)
                        val sysAccent = systemAccentFor(data.systemId)
                        val avgMs = if (data.sessionCount > 0) data.totalDurationMs / data.sessionCount else 0L
                        val shareFraction =
                            if (data.periodTotalMs > 0L) {
                                (data.totalDurationMs.toFloat() / data.periodTotalMs.toFloat()).coerceIn(0f, 1f)
                            } else {
                                0f
                            }
                        val sharePercent = (shareFraction * 100f).roundToInt().coerceIn(0, 100)

                        Text(
                            text = data.displayTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = stringResource(
                                R.string.home_play_activity_dialog_top_game_subtitle_format,
                                data.periodTitle,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            HighlightDialogBadge(
                                text = PlayTimeFormatter.format(data.totalDurationMs),
                                accentColor = topGameAccent,
                            )
                            HighlightDialogBadge(
                                text = pluralStringResource(
                                    R.plurals.home_play_activity_count,
                                    data.sessionCount,
                                    data.sessionCount,
                                ),
                            )
                            if (avgMs > 0L) {
                                HighlightDialogBadge(
                                    text = stringResource(
                                        R.string.home_play_activity_avg_inline_format,
                                        PlayTimeFormatter.format(avgMs),
                                    ),
                                )
                            }
                            HighlightDialogBadge(text = systemShort, accentColor = sysAccent)
                            if (data.game == null) {
                                HighlightDialogBadge(
                                    text = stringResource(R.string.home_play_activity_dialog_removed_from_library),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        HighlightDialogProgressBar(
                            fraction = shareFraction,
                            color = topGameAccent,
                            caption = stringResource(
                                R.string.home_play_activity_dialog_period_share_format,
                                sharePercent,
                                data.periodTitle,
                            ),
                        )

                        if (data.runnerUpTitle != null && data.runnerUpDurationMs > 0L) {
                            Spacer(modifier = Modifier.height(10.dp))
                            HighlightDialogSecondaryRow(
                                label = stringResource(R.string.home_play_activity_dialog_runner_up_label),
                                title = data.runnerUpTitle,
                                duration = PlayTimeFormatter.format(data.runnerUpDurationMs),
                            )
                        }

                        data.game?.let { game ->
                            primaryActionLabel = stringResource(R.string.home_play_activity_dialog_game_details)
                            primaryAction = { onOpenGameDetails(game) }
                        }
                    }

                    HighlightDialogType.TOP_SYSTEM -> {
                        val data = topSystem!!
                        val gameSystem = GameSystem.findById(data.systemId)
                        val fullName = gameSystem?.let { stringResource(it.titleResId) } ?: data.systemId.uppercase(Locale.ROOT)
                        val shareFraction =
                            if (data.periodTotalMs > 0L) {
                                (data.totalDurationMs.toFloat() / data.periodTotalMs.toFloat()).coerceIn(0f, 1f)
                            } else {
                                0f
                            }
                        val sharePercent = (shareFraction * 100f).roundToInt().coerceIn(0, 100)

                        Text(
                            text = fullName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = stringResource(
                                R.string.home_play_activity_dialog_top_system_subtitle_format,
                                data.periodTitle,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            HighlightDialogBadge(
                                text = PlayTimeFormatter.format(data.totalDurationMs),
                                accentColor = accentColor,
                            )
                            HighlightDialogBadge(
                                text = pluralStringResource(
                                    R.plurals.home_play_activity_count,
                                    data.sessionCount,
                                    data.sessionCount,
                                ),
                            )
                            HighlightDialogBadge(
                                text = pluralStringResource(
                                    R.plurals.home_play_activity_dialog_games_count,
                                    data.distinctGameCount,
                                    data.distinctGameCount,
                                ),
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        HighlightDialogProgressBar(
                            fraction = shareFraction,
                            color = accentColor,
                            caption = stringResource(
                                R.string.home_play_activity_dialog_period_share_format,
                                sharePercent,
                                data.periodTitle,
                            ),
                        )

                        if (data.topGameTitle != null && data.topGameDurationMs > 0L) {
                            Spacer(modifier = Modifier.height(10.dp))
                            HighlightDialogSecondaryRow(
                                label = stringResource(R.string.home_play_activity_dialog_top_game_label),
                                title = data.topGameTitle,
                                duration = PlayTimeFormatter.format(data.topGameDurationMs),
                            )
                        }

                        primaryActionLabel = stringResource(R.string.home_play_activity_dialog_filter_system)
                        primaryAction = { onFilterSystem(data.systemId) }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                val resolvedActionLabel = primaryActionLabel
                val resolvedAction = primaryAction

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement =
                        if (resolvedAction != null) Arrangement.SpaceBetween else Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (resolvedActionLabel != null && resolvedAction != null) {
                        val actionShape = RoundedCornerShape(10.dp)
                        val actionInteraction = remember { MutableInteractionSource() }
                        Surface(
                            shape = actionShape,
                            color = accentColor.copy(alpha = if (isDarkTheme) 0.18f else 0.13f),
                            modifier = Modifier
                                .clip(actionShape)
                                .lemuroidFocusPopOut(
                                    focusedScale = 1.04f,
                                    focusedElevation = 0.dp,
                                    borderWidth = 1.5.dp,
                                    shape = actionShape,
                                    useHasFocus = false,
                                )
                                .clickable(
                                    interactionSource = actionInteraction,
                                    indication = LocalIndication.current,
                                    onClick = resolvedAction,
                                ),
                        ) {
                            Text(
                                text = resolvedActionLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = accentColor,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            )
                        }
                    }

                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.lemuroidFocusPopOut(
                            focusedScale = 1.04f,
                            focusedElevation = 0.dp,
                            borderWidth = 1.5.dp,
                            shape = RoundedCornerShape(10.dp),
                            useHasFocus = false,
                        ),
                    ) {
                        Text(text = stringResource(R.string.close))
                    }
                }
            }
        }
    }
}

@Composable
private fun HighlightDialogBadge(
    text: String,
    accentColor: Color? = null,
) {
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Surface(
        shape = RoundedCornerShape(6.dp),
        color =
            accentColor?.copy(alpha = if (isDarkTheme) 0.18f else 0.13f)
                ?: MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (accentColor != null) FontWeight.Bold else FontWeight.Medium,
            color = accentColor ?: MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun HighlightDialogProgressBar(
    fraction: Float,
    color: Color,
    caption: String,
) {
    val clamped = fraction.coerceIn(0f, 1f)
    val visibleFraction = if (clamped > 0f) clamped.coerceAtLeast(0.035f) else 0f
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)),
        ) {
            if (visibleFraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(visibleFraction)
                        .clip(RoundedCornerShape(3.dp))
                        .background(color),
                )
            }
        }
        Text(
            text = caption,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun HighlightDialogSecondaryRow(
    label: String,
    title: String,
    duration: String,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = duration,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
@Composable
private fun PlayActivityCalendarDialog(
    sessions: List<PlayActivityEntry>,
    selectedDateStartMs: Long?,
    referenceTimeMs: Long,
    onSelectDate: (Long) -> Unit,
    onClearDate: () -> Unit,
    onDismiss: () -> Unit,
) {
    val locale = Locale.getDefault()
    val compactCalendar = LocalConfiguration.current.screenHeightDp < 500
    val cellHeight = if (compactCalendar) 28.dp else 36.dp
    val rowSpacing = if (compactCalendar) 2.dp else 4.dp
    val todayStartMs = remember(referenceTimeMs) {
        startOfLocalDay(Calendar.getInstance(), referenceTimeMs)
    }
    val todayYearMonth = remember(todayStartMs) {
        Calendar.getInstance().apply { timeInMillis = todayStartMs }.let {
            it.get(Calendar.YEAR) to it.get(Calendar.MONTH)
        }
    }
    val initialYearMonth = remember(selectedDateStartMs, todayStartMs) {
        Calendar.getInstance().apply { timeInMillis = selectedDateStartMs ?: todayStartMs }.let {
            it.get(Calendar.YEAR) to it.get(Calendar.MONTH)
        }
    }
    var displayedYear by remember { mutableStateOf(initialYearMonth.first) }
    var displayedMonth by remember { mutableStateOf(initialYearMonth.second) }
    var focusTargetTrigger by remember { mutableStateOf(0) }
    val initialDayFocusRequester = remember { FocusRequester() }
    val bringIntoViewRequester = remember { BringIntoViewRequester() }

    val durationByDay = remember(sessions) {
        val cal = Calendar.getInstance()
        val map = HashMap<Long, Long>()
        for (session in sessions) {
            val dayStart = startOfLocalDay(cal, session.endedAt)
            map[dayStart] = (map[dayStart] ?: 0L) + session.durationMs
        }
        map
    }

    val minYearMonth = remember(sessions, selectedDateStartMs, todayStartMs) {
        val oldest = sessions.lastOrNull()?.endedAt
        val earliestMs = listOfNotNull(oldest, selectedDateStartMs, todayStartMs).minOrNull() ?: todayStartMs
        Calendar.getInstance().apply { timeInMillis = earliestMs }.let {
            it.get(Calendar.YEAR) to it.get(Calendar.MONTH)
        }
    }

    val canStepPrevMonth =
        displayedYear > minYearMonth.first ||
            (displayedYear == minYearMonth.first && displayedMonth > minYearMonth.second)
    val canStepNextMonth =
        displayedYear < todayYearMonth.first ||
            (displayedYear == todayYearMonth.first && displayedMonth < todayYearMonth.second)

    val weekdayHeaders = remember(locale) {
        val cal = Calendar.getInstance(locale)
        val firstDay = cal.firstDayOfWeek
        val fmt = SimpleDateFormat("EEEEE", locale)
        val fallbackFmt = SimpleDateFormat("EEE", locale)
        List(7) { offset ->
            val dow = ((firstDay - 1 + offset) % 7) + 1
            cal.set(Calendar.DAY_OF_WEEK, dow)
            val date = cal.time
            runCatching { fmt.format(date) }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: fallbackFmt.format(date).take(1)
        }
    }

    val monthGrid = remember(displayedYear, displayedMonth, locale) {
        val cal = Calendar.getInstance(locale).apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.YEAR, displayedYear)
            set(Calendar.MONTH, displayedMonth)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val firstDayOfWeek = cal.firstDayOfWeek
        val leadingEmpty = (cal.get(Calendar.DAY_OF_WEEK) - firstDayOfWeek + 7) % 7
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val totalSlots = ((leadingEmpty + daysInMonth + 6) / 7) * 7
        val cells = ArrayList<Pair<Int, Long>?>(totalSlots)
        for (i in 0 until leadingEmpty) {
            cells.add(null)
        }
        for (day in 1..daysInMonth) {
            cal.set(Calendar.DAY_OF_MONTH, day)
            cells.add(day to cal.timeInMillis)
        }
        while (cells.size < totalSlots) {
            cells.add(null)
        }
        cells.chunked(7)
    }

    val monthMaxDurationMs = remember(monthGrid, durationByDay) {
        var maxMs = 0L
        for (week in monthGrid) {
            for (cell in week) {
                if (cell != null) {
                    val d = durationByDay[cell.second] ?: 0L
                    if (d > maxMs) maxMs = d
                }
            }
        }
        maxMs
    }

    val monthLabel = remember(displayedYear, displayedMonth, locale) {
        val cal = Calendar.getInstance(locale).apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.YEAR, displayedYear)
            set(Calendar.MONTH, displayedMonth)
        }
        SimpleDateFormat("MMMM yyyy", locale).format(cal.time)
    }

    val targetFocusDayMs =
        if (focusTargetTrigger > 0) {
            todayStartMs
        } else {
            selectedDateStartMs ?: todayStartMs
        }

    LaunchedEffect(focusTargetTrigger) {
        withFrameNanos { }
        withFrameNanos { }
        runCatching { bringIntoViewRequester.bringIntoView() }
        runCatching { initialDayFocusRequester.requestFocus() }
    }

    LemuroidAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .focusGroup(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                ChartHeaderIconButton(
                    icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.home_play_activity_calendar_prev_month),
                    active = canStepPrevMonth,
                    onClick = {
                        if (displayedMonth == Calendar.JANUARY) {
                            displayedYear -= 1
                            displayedMonth = Calendar.DECEMBER
                        } else {
                            displayedMonth -= 1
                        }
                    },
                    modifier = Modifier.focusProperties { left = FocusRequester.Cancel },
                )
                Text(
                    text = monthLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                ChartHeaderIconButton(
                    icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.home_play_activity_calendar_next_month),
                    active = canStepNextMonth,
                    onClick = {
                        if (displayedMonth == Calendar.DECEMBER) {
                            displayedYear += 1
                            displayedMonth = Calendar.JANUARY
                        } else {
                            displayedMonth += 1
                        }
                    },
                    modifier = Modifier.focusProperties { right = FocusRequester.Cancel },
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(if (compactCalendar) 4.dp else 8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    weekdayHeaders.forEach { header ->
                        Text(
                            text = header,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(rowSpacing),
                ) {
                    monthGrid.forEach { week ->
                        val firstEnabledCol = week.indexOfFirst { it != null && it.second <= todayStartMs }
                        val lastEnabledCol = week.indexOfLast { it != null && it.second <= todayStartMs }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            week.forEachIndexed { colIndex, cell ->
                                if (cell == null) {
                                    Spacer(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(cellHeight),
                                    )
                                } else {
                                    val (dayNum, dayStart) = cell
                                    val isFuture = dayStart > todayStartMs
                                    val isSelected = selectedDateStartMs == dayStart
                                    val isToday = dayStart == todayStartMs
                                    val durationMs = durationByDay[dayStart] ?: 0L
                                    val ratio =
                                        if (monthMaxDurationMs > 0L && durationMs > 0L) {
                                            durationMs.toFloat() / monthMaxDurationMs.toFloat()
                                        } else {
                                            0f
                                        }
                                    val heatAlpha =
                                        when {
                                            ratio <= 0f -> 0f
                                            ratio <= 0.25f -> 0.18f
                                            ratio <= 0.50f -> 0.34f
                                            ratio <= 0.75f -> 0.54f
                                            else -> 0.80f
                                        }
                                    val cellShape = RoundedCornerShape(if (compactCalendar) 8.dp else 10.dp)
                                    val bgColor =
                                        when {
                                            isSelected -> MaterialTheme.colorScheme.primary
                                            heatAlpha > 0f -> MaterialTheme.colorScheme.primary.copy(alpha = heatAlpha)
                                            else -> Color.Transparent
                                        }
                                    val textColor =
                                        when {
                                            isFuture -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.32f)
                                            isSelected -> MaterialTheme.colorScheme.onPrimary
                                            heatAlpha >= 0.75f -> MaterialTheme.colorScheme.onPrimary
                                            isToday && heatAlpha == 0f -> MaterialTheme.colorScheme.primary
                                            else -> MaterialTheme.colorScheme.onSurface
                                        }
                                    val borderModifier =
                                        when {
                                            isSelected -> Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, cellShape)
                                            isToday -> Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, cellShape)
                                            else -> Modifier
                                        }
                                    val isInitialFocus = dayStart == targetFocusDayMs && !isFuture
                                    val interactionSource = remember { MutableInteractionSource() }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(cellHeight)
                                            .then(
                                                if (isInitialFocus) {
                                                    Modifier
                                                        .bringIntoViewRequester(bringIntoViewRequester)
                                                        .focusRequester(initialDayFocusRequester)
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .clip(cellShape)
                                            .background(bgColor)
                                            .then(borderModifier)
                                            .then(
                                                if (!isFuture) {
                                                    Modifier
                                                        .focusProperties {
                                                            if (colIndex == firstEnabledCol) left = FocusRequester.Cancel
                                                            if (colIndex == lastEnabledCol || isToday) right = FocusRequester.Cancel
                                                        }
                                                        .lemuroidFocusPopOut(
                                                            focusedScale = 1.08f,
                                                            focusedElevation = 0.dp,
                                                            borderWidth = 1.5.dp,
                                                            shape = cellShape,
                                                            useHasFocus = false,
                                                        )
                                                        .clickable(
                                                            interactionSource = interactionSource,
                                                            indication = LocalIndication.current,
                                                            onClick = { onSelectDate(dayStart) },
                                                        )
                                                } else {
                                                    Modifier
                                                },
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = dayNum.toString(),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight =
                                                if (isSelected || isToday || heatAlpha >= 0.75f) {
                                                    FontWeight.Bold
                                                } else {
                                                    FontWeight.Normal
                                                },
                                            color = textColor,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.home_play_activity_streak_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        },
        dismissButton = {
            if (selectedDateStartMs != null) {
                TextButton(onClick = onClearDate) {
                    Text(text = stringResource(R.string.home_play_activity_calendar_clear_date))
                }
            } else if (displayedYear != todayYearMonth.first || displayedMonth != todayYearMonth.second) {
                TextButton(
                    onClick = {
                        displayedYear = todayYearMonth.first
                        displayedMonth = todayYearMonth.second
                        focusTargetTrigger += 1
                    },
                ) {
                    Text(text = stringResource(R.string.home_play_activity_calendar_today))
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
private fun PlayActivityTonalPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val pillShape = RoundedCornerShape(12.dp)
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        shape = pillShape,
        color =
            if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            },
        modifier = modifier
            .focusReturnItem()
            .clip(pillShape)
            .lemuroidFocusPopOut(
                focusedScale = 1.04f,
                focusedElevation = 0.dp,
                borderWidth = 1.5.dp,
                shape = pillShape,
                useHasFocus = false,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
    ) {
        Row(
            modifier = Modifier.padding(
                start = if (leading != null) 8.dp else 11.dp,
                end = if (trailing != null) 4.dp else 11.dp,
                top = 7.dp,
                bottom = 7.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            leading?.invoke()
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color =
                    if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            trailing?.invoke()
        }
    }
}

@Composable
private fun PlayActivityRangePill(
    range: PlayActivityTimeRange,
    selected: Boolean,
    onClick: () -> Unit,
    extraModifier: Modifier = Modifier,
) {
    PlayActivityTonalPill(
        label = playActivityTimeRangeLabel(range),
        selected = selected,
        onClick = onClick,
        modifier = extraModifier,
    )
}

@Composable
private fun PlatformSelectorPill(
    systemCounts: List<Map.Entry<String, Int>>,
    totalCount: Int,
    selectedSystemIds: Set<String>,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelectAll: () -> Unit,
    onToggleSystem: (String) -> Unit,
    extraModifier: Modifier = Modifier,
) {
    val singleSelectedId = selectedSystemIds.singleOrNull()
    val singleSystemLabel = singleSelectedId?.let { id ->
        GameSystem.findById(id)?.let { stringResource(it.shortTitleResId) } ?: id.uppercase(Locale.ROOT)
    }
    val pillLabel =
        when {
            selectedSystemIds.isEmpty() -> stringResource(R.string.home_play_activity_platform_all)
            singleSystemLabel != null -> singleSystemLabel
            else ->
                pluralStringResource(
                    R.plurals.home_play_activity_platforms_selected,
                    selectedSystemIds.size,
                    selectedSystemIds.size,
                )
        }
    val isActive = selectedSystemIds.isNotEmpty() || expanded
    val itemShape = RoundedCornerShape(10.dp)

    Box {
        PlayActivityTonalPill(
            label = pillLabel,
            selected = isActive,
            onClick = { onExpandedChange(true) },
            modifier = extraModifier,
            leading = {
                if (singleSelectedId != null && singleSystemLabel != null) {
                    PlayActivityPlatformBadge(
                        systemId = singleSelectedId,
                        systemLabel = singleSystemLabel,
                        sizeDp = 18,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.SportsEsports,
                        contentDescription = null,
                        tint =
                            if (isActive) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        modifier = Modifier.size(16.dp),
                    )
                }
            },
            trailing = {
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    tint =
                        if (isActive) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    modifier = Modifier.size(18.dp),
                )
            },
        )
        LemuroidDropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) },
            modifier = Modifier.heightIn(max = 260.dp),
        ) {
            val allSelected = selectedSystemIds.isEmpty()
            DropdownMenuItem(
                modifier = Modifier
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .height(40.dp)
                    .clip(itemShape)
                    .background(
                        if (allSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            Color.Transparent
                        },
                    ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.SportsEsports,
                        contentDescription = null,
                        tint =
                            if (allSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        modifier = Modifier.size(18.dp),
                    )
                },
                text = {
                    Text(
                        text = stringResource(R.string.home_play_activity_platform_all),
                        fontWeight = if (allSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color =
                            if (allSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                    )
                },
                trailingIcon = {
                    Text(
                        text = totalCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color =
                            if (allSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                    )
                },
                onClick = onSelectAll,
            )
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
            )
            systemCounts.forEach { (systemId, count) ->
                val selected = systemId in selectedSystemIds
                val gameSystem = remember(systemId) { GameSystem.findById(systemId) }
                val shortLabel = gameSystem?.let { stringResource(it.shortTitleResId) } ?: systemId.uppercase(Locale.ROOT)
                DropdownMenuItem(
                    modifier = Modifier
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .height(40.dp)
                        .clip(itemShape)
                        .background(
                            if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                Color.Transparent
                            },
                        ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    leadingIcon = {
                        PlayActivityPlatformBadge(
                            systemId = systemId,
                            systemLabel = shortLabel,
                            sizeDp = 18,
                        )
                    },
                    text = {
                        Text(
                            text = shortLabel,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color =
                                if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                        )
                    },
                    trailingIcon = {
                        Text(
                            text = count.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color =
                                if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                        )
                    },
                    onClick = { onToggleSystem(systemId) },
                )
            }
        }
    }
}

private fun playActivitySortIcon(sortOrder: PlayActivitySortOrder): ImageVector =
    when (sortOrder) {
        PlayActivitySortOrder.NEWEST -> Icons.Default.Schedule
        PlayActivitySortOrder.OLDEST -> Icons.Default.History
        PlayActivitySortOrder.LONGEST -> Icons.AutoMirrored.Filled.TrendingUp
        PlayActivitySortOrder.SHORTEST -> Icons.AutoMirrored.Filled.TrendingDown
    }

@Composable
private fun SortSelectorPill(
    sortOrder: PlayActivitySortOrder,
    groupByGame: Boolean,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelect: (PlayActivitySortOrder) -> Unit,
    extraModifier: Modifier = Modifier,
) {
    val isActive = sortOrder != PlayActivitySortOrder.NEWEST || expanded
    val itemShape = RoundedCornerShape(10.dp)
    Box {
        PlayActivityTonalPill(
            label = playActivitySortLabel(sortOrder, groupByGame),
            selected = isActive,
            onClick = { onExpandedChange(true) },
            modifier = extraModifier,
            leading = {
                Icon(
                    imageVector = playActivitySortIcon(sortOrder),
                    contentDescription = null,
                    tint =
                        if (isActive) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    modifier = Modifier.size(16.dp),
                )
            },
            trailing = {
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    tint =
                        if (isActive) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    modifier = Modifier.size(18.dp),
                )
            },
        )
        LemuroidDropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) },
        ) {
            PlayActivitySortOrder.entries.forEach { option ->
                val selected = option == sortOrder
                DropdownMenuItem(
                    modifier = Modifier
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .height(40.dp)
                        .clip(itemShape)
                        .background(
                            if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                Color.Transparent
                            },
                        ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    leadingIcon = {
                        Icon(
                            imageVector = playActivitySortIcon(option),
                            contentDescription = null,
                            tint =
                                if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    text = {
                        Text(
                            text = playActivitySortLabel(option, groupByGame),
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color =
                                if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                        )
                    },
                    onClick = {
                        onSelect(option)
                        onExpandedChange(false)
                    },
                )
            }
        }
    }
}

@Composable
private fun GroupByGamePill(
    selected: Boolean,
    onClick: () -> Unit,
    extraModifier: Modifier = Modifier,
) {
    PlayActivityTonalPill(
        label = stringResource(R.string.home_play_activity_group_by_game),
        selected = selected,
        onClick = onClick,
        modifier = extraModifier,
        leading = {
            Icon(
                imageVector = Icons.Default.Layers,
                contentDescription = null,
                tint =
                    if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                modifier = Modifier.size(16.dp),
            )
        },
    )
}

@Composable
private fun PlayActivityListPane(
    allEmpty: Boolean,
    filteredSessions: List<PlayActivityEntry>,
    groupedSessions: List<GroupedPlayActivity>,
    groupByGame: Boolean,
    referenceTimeMs: Long,
    listState: LazyListState,
    contentPadding: PaddingValues,
    blockRowLeftFocus: Boolean,
    rowFocusRequesters: MutableMap<Any, FocusRequester>,
    onGameDetails: (Game) -> Unit,
    onDeleteSession: (PlayActivityEntry) -> Unit,
    onDeleteGroup: (GroupedPlayActivity) -> Unit,
) {
    if (filteredSessions.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(
                    if (allEmpty) R.string.home_play_activity_empty else R.string.home_play_activity_empty_filtered,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
        }
    } else {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (groupByGame) {
                items(groupedSessions, key = { it.key }) { group ->
                    val rowRequester = remember(group.key) { FocusRequester() }
                    DisposableEffect(group.key) {
                        rowFocusRequesters[group.key] = rowRequester
                        onDispose { rowFocusRequesters.remove(group.key) }
                    }
                    GroupedPlayActivityRow(
                        group = group,
                        referenceTimeMs = referenceTimeMs,
                        onClick = group.game?.let { game -> { onGameDetails(game) } },
                        onDeleteClick = { onDeleteGroup(group) },
                        rowFocusRequester = rowRequester,
                        blockLeftFocus = blockRowLeftFocus,
                    )
                }
            } else {
                items(filteredSessions, key = { it.id }) { session ->
                    val rowRequester = remember(session.id) { FocusRequester() }
                    DisposableEffect(session.id) {
                        rowFocusRequesters[session.id] = rowRequester
                        onDispose { rowFocusRequesters.remove(session.id) }
                    }
                    PlayActivityRow(
                        session = session,
                        referenceTimeMs = referenceTimeMs,
                        onClick = session.game?.let { game -> { onGameDetails(game) } },
                        onDeleteClick = { onDeleteSession(session) },
                        rowFocusRequester = rowRequester,
                        blockLeftFocus = blockRowLeftFocus,
                    )
                }
            }
        }
    }
}

@Composable
fun playActivityTimeRangeLabel(range: PlayActivityTimeRange): String =
    when (range) {
        PlayActivityTimeRange.TODAY -> stringResource(R.string.home_play_activity_date_today)
        PlayActivityTimeRange.SEVEN_DAYS -> stringResource(R.string.home_play_activity_range_7_days)
        PlayActivityTimeRange.MONTH -> stringResource(R.string.home_play_activity_range_month)
        PlayActivityTimeRange.YEAR -> stringResource(R.string.home_play_activity_range_year)
        PlayActivityTimeRange.ALL_TIME -> stringResource(R.string.home_play_activity_range_all_time)
    }

@Composable
private fun playActivitySortLabel(
    sortOrder: PlayActivitySortOrder,
    grouped: Boolean,
): String =
    when (sortOrder) {
        PlayActivitySortOrder.NEWEST ->
            stringResource(if (grouped) R.string.home_play_activity_sort_last_played else R.string.home_play_activity_sort_newest)
        PlayActivitySortOrder.OLDEST ->
            stringResource(if (grouped) R.string.home_play_activity_sort_oldest_played else R.string.home_play_activity_sort_oldest)
        PlayActivitySortOrder.LONGEST ->
            stringResource(if (grouped) R.string.home_play_activity_sort_most_played else R.string.home_play_activity_sort_longest)
        PlayActivitySortOrder.SHORTEST ->
            stringResource(if (grouped) R.string.home_play_activity_sort_least_played else R.string.home_play_activity_sort_shortest)
    }

@Composable
fun PlayActivityPlatformBadge(
    systemId: String,
    systemLabel: String,
    sizeDp: Int = 36,
) {
    val amoledSystemTray = LocalAmoledSystemTray.current
    val gameSystem = remember(systemId) { GameSystem.findById(systemId) }
    val metaSystem = remember(gameSystem) { gameSystem?.id?.let(MetaSystemID::fromSystemID) }
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(if (sizeDp <= 20) 5.dp else 10.dp))
            .background(
                if (metaSystem != null && !amoledSystemTray) {
                    Color(metaSystem.color())
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (metaSystem != null) {
            Image(
                painter = painterResource(id = metaSystem.imageResId),
                contentDescription = systemLabel,
                contentScale = ContentScale.Fit,
                colorFilter = if (amoledSystemTray) ColorFilter.tint(MaterialTheme.colorScheme.onSurface) else null,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(if (sizeDp <= 20) 2.dp else 5.dp),
            )
        } else {
            Icon(
                imageVector = Icons.Default.SportsEsports,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size((sizeDp * 0.56f).dp),
            )
        }
    }
}

@Composable
private fun PlayActivityGameThumbnail(
    game: Game?,
    thumbnailKey: String?,
    displayTitle: String,
    sizeDp: Int = 40,
    cornerRadiusDp: Int = 10,
) {
    val context = LocalContext.current
    val thumbRevision by PlayActivityThumbnailManager.revision.collectAsState()
    val isFresh =
        remember(game, thumbnailKey, thumbRevision) {
            game != null && PlayActivityThumbnailManager.isFresh(context, game, thumbnailKey)
        }
    val cachedFile =
        remember(thumbnailKey, thumbRevision) {
            PlayActivityThumbnailManager.existingFileForKey(context, thumbnailKey)
        }
    val thumbShape = RoundedCornerShape(cornerRadiusDp.dp)

    if (game != null) {
        if (isFresh && cachedFile != null) {
            val cacheBust = "${cachedFile.path}@${cachedFile.lastModified()}:${cachedFile.length()}:$thumbRevision"
            val request = remember(cacheBust) {
                ImageRequest.Builder(context)
                    .data(cachedFile)
                    .memoryCacheKey(cacheBust)
                    .diskCacheKey(cacheBust)
                    .size(128)
                    .crossfade(false)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = displayTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(sizeDp.dp)
                    .clip(thumbShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(sizeDp.dp)
                    .clip(thumbShape),
            ) {
                LemuroidSmallGameImage(
                    modifier = Modifier.fillMaxSize(),
                    game = game,
                )
            }
        }
    } else if (cachedFile != null) {
        val cacheBust = "${cachedFile.path}@${cachedFile.lastModified()}:${cachedFile.length()}:$thumbRevision"
        val request = remember(cacheBust) {
            ImageRequest.Builder(context)
                .data(cachedFile)
                .memoryCacheKey(cacheBust)
                .diskCacheKey(cacheBust)
                .size(128)
                .crossfade(false)
                .build()
        }
        AsyncImage(
            model = request,
            contentDescription = displayTitle,
            contentScale = ContentScale.Crop,
            colorFilter = DELETED_THUMB_GRAYSCALE_FILTER,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(thumbShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .alpha(0.65f),
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PlayActivityRow(
    session: PlayActivityEntry,
    referenceTimeMs: Long,
    onClick: (() -> Unit)?,
    onDeleteClick: (() -> Unit)? = null,
    enableFocusReturn: Boolean = true,
    rowFocusRequester: FocusRequester? = null,
    blockLeftFocus: Boolean = false,
) {
    val gameSystem = remember(session.systemId) { GameSystem.findById(session.systemId) }
    val systemLabel = gameSystem?.let { stringResource(it.shortTitleResId) } ?: session.systemId.uppercase(Locale.ROOT)
    val dateLabel = formatPlayActivityDate(session.endedAt, referenceTimeMs, includeTime = true)
    val rowShape = RoundedCornerShape(12.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val internalCardFocusRequester = remember { FocusRequester() }
    val cardFocusRequester = rowFocusRequester ?: internalCardFocusRequester
    val deleteFocusRequester = remember { FocusRequester() }

    val cardFocusModifier =
        Modifier
            .fillMaxWidth()
            .then(if (enableFocusReturn) Modifier.focusReturnItem() else Modifier)
            .focusRequester(cardFocusRequester)
            .then(if (session.game != null) Modifier.controllerSelectedGame(session.game) else Modifier)
            .focusProperties {
                if (blockLeftFocus) left = FocusRequester.Cancel
                right = if (onDeleteClick != null) deleteFocusRequester else FocusRequester.Cancel
            }
            .lemuroidFocusPopOut(
                focusedScale = 1.02f,
                focusedElevation = 0.dp,
                borderWidth = 1.5.dp,
                shape = rowShape,
                useHasFocus = false,
            )
            .clip(rowShape)
            .background(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = rowShape,
            )
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        onClick = onClick,
                    )
                } else {
                    Modifier.focusable(interactionSource = interactionSource)
                },
            )

    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = cardFocusModifier.padding(
                start = 10.dp,
                end = if (onDeleteClick != null) 46.dp else 10.dp,
                top = 8.dp,
                bottom = 8.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PlayActivityGameThumbnail(
                game = session.game,
                thumbnailKey = session.thumbnailKey,
                displayTitle = session.displayTitle,
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = session.displayTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color =
                        if (session.game != null) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.home_play_activity_subtitle_format, systemLabel, dateLabel),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Text(
                    text = PlayTimeFormatter.format(session.durationMs),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }

        if (onDeleteClick != null) {
            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 4.dp)
                    .size(34.dp)
                    .zIndex(2f)
                    .focusRequester(deleteFocusRequester)
                    .focusProperties {
                        left = cardFocusRequester
                        right = FocusRequester.Cancel
                    }
                    .lemuroidFocusPopOut(
                        focusedScale = 1.1f,
                        focusedElevation = 0.dp,
                        borderWidth = 1.5.dp,
                        shape = CircleShape,
                        useHasFocus = false,
                    ),
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = stringResource(R.string.home_play_activity_delete_action),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun GroupedPlayActivityRow(
    group: GroupedPlayActivity,
    referenceTimeMs: Long,
    onClick: (() -> Unit)?,
    onDeleteClick: () -> Unit,
    rowFocusRequester: FocusRequester? = null,
    blockLeftFocus: Boolean = false,
) {
    val gameSystem = remember(group.systemId) { GameSystem.findById(group.systemId) }
    val systemLabel = gameSystem?.let { stringResource(it.shortTitleResId) } ?: group.systemId.uppercase(Locale.ROOT)
    val countLabel = pluralStringResource(R.plurals.home_play_activity_count, group.sessionCount, group.sessionCount)
    val dateLabel = formatPlayActivityDate(group.latestEndedAt, referenceTimeMs, includeTime = false)
    val rowShape = RoundedCornerShape(12.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val internalCardFocusRequester = remember { FocusRequester() }
    val cardFocusRequester = rowFocusRequester ?: internalCardFocusRequester
    val deleteFocusRequester = remember { FocusRequester() }

    val cardFocusModifier =
        Modifier
            .fillMaxWidth()
            .focusReturnItem()
            .focusRequester(cardFocusRequester)
            .then(if (group.game != null) Modifier.controllerSelectedGame(group.game) else Modifier)
            .focusProperties {
                if (blockLeftFocus) left = FocusRequester.Cancel
                right = deleteFocusRequester
            }
            .lemuroidFocusPopOut(
                focusedScale = 1.02f,
                focusedElevation = 0.dp,
                borderWidth = 1.5.dp,
                shape = rowShape,
                useHasFocus = false,
            )
            .clip(rowShape)
            .background(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = rowShape,
            )
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        onClick = onClick,
                    )
                } else {
                    Modifier.focusable(interactionSource = interactionSource)
                },
            )

    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = cardFocusModifier.padding(
                start = 10.dp,
                end = 46.dp,
                top = 8.dp,
                bottom = 8.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PlayActivityGameThumbnail(
                game = group.game,
                thumbnailKey = group.thumbnailKey,
                displayTitle = group.displayTitle,
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = group.displayTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color =
                        if (group.game != null) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(
                        R.string.home_play_activity_grouped_subtitle_format,
                        systemLabel,
                        countLabel,
                        dateLabel,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Text(
                    text = PlayTimeFormatter.format(group.totalDurationMs),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }

        IconButton(
            onClick = onDeleteClick,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 4.dp)
                .size(34.dp)
                .zIndex(2f)
                .focusRequester(deleteFocusRequester)
                .focusProperties {
                    left = cardFocusRequester
                    right = FocusRequester.Cancel
                }
                .lemuroidFocusPopOut(
                    focusedScale = 1.1f,
                    focusedElevation = 0.dp,
                    borderWidth = 1.5.dp,
                    shape = CircleShape,
                    useHasFocus = false,
                ),
        ) {
            Icon(
                imageVector = Icons.Default.DeleteOutline,
                contentDescription = stringResource(R.string.home_play_activity_delete_action),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
fun DeletePlayActivityEntryDialog(
    session: PlayActivityEntry,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    LemuroidAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.home_play_activity_delete_single_title)) },
        text = {
            Text(
                text = stringResource(
                    R.string.home_play_activity_delete_single_message,
                    PlayTimeFormatter.format(session.durationMs),
                    session.displayTitle,
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = stringResource(R.string.home_play_activity_delete_action),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(android.R.string.cancel))
            }
        },
    )
}

@Composable
fun formatPlayActivityDate(
    timestampMs: Long,
    referenceTimeMs: Long,
    includeTime: Boolean = true,
): String {
    val context = LocalContext.current
    val todayLabel = stringResource(R.string.home_play_activity_date_today)
    val yesterdayLabel = stringResource(R.string.home_play_activity_date_yesterday)
    val dateTimeFormat = stringResource(R.string.home_play_activity_date_time_format)
    val locale = Locale.getDefault()
    return remember(timestampMs, referenceTimeMs, includeTime, todayLabel, yesterdayLabel, dateTimeFormat, locale) {
        val nowCal = Calendar.getInstance().apply { timeInMillis = referenceTimeMs }
        val targetCal = Calendar.getInstance().apply { timeInMillis = timestampMs }
        val sameYear = nowCal.get(Calendar.YEAR) == targetCal.get(Calendar.YEAR)
        val dayDiff = nowCal.get(Calendar.DAY_OF_YEAR) - targetCal.get(Calendar.DAY_OF_YEAR)
        val yesterdayCal = (nowCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
        val isYesterday =
            yesterdayCal.get(Calendar.YEAR) == targetCal.get(Calendar.YEAR) &&
                yesterdayCal.get(Calendar.DAY_OF_YEAR) == targetCal.get(Calendar.DAY_OF_YEAR)
        val date = Date(timestampMs)
        val dayPart =
            when {
                sameYear && dayDiff == 0 -> todayLabel
                isYesterday -> yesterdayLabel
                sameYear -> SimpleDateFormat("MMM d", locale).format(date)
                else -> SimpleDateFormat("MMM d, yyyy", locale).format(date)
            }
        if (includeTime) {
            val timePart = DateFormat.getTimeFormat(context).format(date)
            String.format(locale, dateTimeFormat, dayPart, timePart)
        } else {
            dayPart
        }
    }
}
