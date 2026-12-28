package com.swordfish.lemuroid.app.mobile.feature.games

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.launch
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Scale
import com.google.accompanist.drawablepainter.rememberDrawablePainter
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.main.CarouselCoverSize
import com.swordfish.lemuroid.app.mobile.feature.main.CarouselOrientation
import com.swordfish.lemuroid.app.mobile.feature.main.LocalMainLayoutConfig
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.CoverBlurredBackdrop
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.GameQuickPlayBadge
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidEmptyView
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidGameListRow
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LocalGameLaunchTransition
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.centerFocusedItemInGrid
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.lemuroidFocusPopOut
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.lemuroidPressBounce
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.rememberCoverBlurredBackdrop
import com.swordfish.lemuroid.app.mobile.shared.controller.GameDetailsButtonIcon
import com.swordfish.lemuroid.app.mobile.shared.controller.carouselDirectionalNavigation
import com.swordfish.lemuroid.app.mobile.shared.controller.controllerSelectedGame
import com.swordfish.lemuroid.app.mobile.shared.controller.focusReturnGroup
import com.swordfish.lemuroid.app.mobile.shared.controller.focusReturnItem
import com.swordfish.lemuroid.app.mobile.shared.controller.rememberCarouselControllerNavigation
import com.swordfish.lemuroid.app.mobile.shared.controller.rememberGameLibraryControllerNavigation
import com.swordfish.lemuroid.app.shared.covers.CoverUtils
import com.swordfish.lemuroid.app.shared.covers.GameIcons
import com.swordfish.lemuroid.app.shared.covers.preferredIconSystems
import com.swordfish.lemuroid.app.shared.covers.rememberCoverUrl
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.db.dao.GameListItem
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.library.metaSystemID
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

internal object CoverAspectRatioCache {
    const val MIN_RATIO = 0.45f
    const val MAX_RATIO = 2.0f
    private const val ICON_RATIO = 1.0f
    private const val MAX_CACHE_ENTRIES = 4096
    private const val CACHE_FILE_NAME = "cover_aspect_ratios.tsv"
    private val ratios = ConcurrentHashMap<String, Float>()
    private val loaded = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val diskExecutor = Executors.newSingleThreadExecutor()
    private val bumpPending = AtomicBoolean(false)
    private val savePending = AtomicBoolean(false)
    @Volatile
    private var appCacheDir: File? = null

    var version by mutableIntStateOf(0)
        private set

    fun ensureLoaded(context: Context) {
        val dir = context.applicationContext.cacheDir
        appCacheDir = dir
        if (!loaded.compareAndSet(false, true)) return
        val file = File(dir, CACHE_FILE_NAME)
        if (!file.exists()) return
        var loadedCount = 0
        runCatching {
            file.bufferedReader().useLines { lines ->
                for (line in lines) {
                    val sep = line.lastIndexOf('\t')
                    if (sep <= 0 || sep >= line.length - 1) continue
                    val url = line.substring(0, sep)
                    val parsed = line.substring(sep + 1).toFloatOrNull() ?: continue
                    if (parsed.isFinite() && parsed > 0f) {
                        ratios.putIfAbsent(url, clampRatio(parsed))
                        loadedCount++
                        if (ratios.size >= MAX_CACHE_ENTRIES) break
                    }
                }
            }
        }
        if (loadedCount > 0) {
            scheduleVersionBump()
        }
    }

    fun get(url: String?): Float? = url?.let { ratios[it] }

    fun resolveAspectRatio(url: String?, systemId: String): Float =
        get(url) ?: defaultAspectRatioForSystem(systemId)

    fun resolveAspectRatio(game: Game, preferredIconSystems: Set<String>): Float =
        if (GameIcons.isShown(game, preferredIconSystems)) {
            ICON_RATIO
        } else {
            resolveAspectRatio(game.displayCoverUrl(), game.systemId)
        }

    fun clampRatio(ratio: Float): Float = ratio.coerceIn(MIN_RATIO, MAX_RATIO)

    fun isWithinUnclampedBounds(ratio: Float): Boolean = ratio > MIN_RATIO && ratio < MAX_RATIO

    fun put(url: String, ratio: Float) {
        putInternal(url, ratio)
    }

    fun put(context: Context, url: String, ratio: Float) {
        if (appCacheDir == null) {
            appCacheDir = context.applicationContext.cacheDir
        }
        putInternal(url, ratio)
    }

    private fun putInternal(url: String, ratio: Float) {
        val clamped = clampRatio(ratio)
        if (ratios.size >= MAX_CACHE_ENTRIES && !ratios.containsKey(url)) {
            ratios.clear()
        }
        val previous = ratios.put(url, clamped)
        if (previous == null || abs(previous - clamped) > 0.01f) {
            scheduleVersionBump()
            scheduleDiskSave()
        }
    }

    fun invalidate(url: String?) {
        if (url != null && ratios.remove(url) != null) {
            scheduleVersionBump()
            scheduleDiskSave()
        }
    }

    private fun scheduleVersionBump() {
        if (bumpPending.compareAndSet(false, true)) {
            mainHandler.postDelayed(
                {
                    bumpPending.set(false)
                    version += 1
                },
                40L,
            )
        }
    }

    private fun scheduleDiskSave() {
        val dir = appCacheDir ?: return
        if (savePending.compareAndSet(false, true)) {
            mainHandler.postDelayed(
                {
                    savePending.set(false)
                    diskExecutor.execute {
                        runCatching {
                            val target = File(dir, CACHE_FILE_NAME)
                            val temp = File(dir, "$CACHE_FILE_NAME.tmp")
                            temp.bufferedWriter().use { writer ->
                                for ((key, value) in ratios) {
                                    if (!key.contains('\n') && !key.contains('\r') && !key.contains('\t')) {
                                        writer.write(key)
                                        writer.write('\t'.code)
                                        writer.write(value.toString())
                                        writer.newLine()
                                    }
                                }
                            }
                            if (!temp.renameTo(target)) {
                                temp.copyTo(target, overwrite = true)
                                temp.delete()
                            }
                        }
                    }
                },
                1500L,
            )
        }
    }

    fun defaultAspectRatioForSystem(systemId: String): Float =
        when (systemId.lowercase(Locale.ROOT)) {
            "snes", "n64" -> 1.36f
            "gb", "gbc", "gba", "nds", "3ds", "psx", "dreamcast", "pokemini", "pce", "sgx" -> 1.0f
            "psp" -> 0.58f
            "psvita" -> 0.78f
            else -> 0.72f
        }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GamesScreen(
    modifier: Modifier = Modifier,
    viewModel: GamesViewModel,
    searchQuery: String = "",
    selectedGenres: Set<String> = emptySet(),
    onGenresChange: (Set<String>) -> Unit = {},
    selectedFamily: String? = null,
    onClearFamily: () -> Unit = {},
    selectedYear: String? = null,
    onClearYear: () -> Unit = {},
    selectedRating: Float? = null,
    onClearRating: () -> Unit = {},
    selectedTopStaff: Boolean = false,
    onToggleTopStaff: () -> Unit = {},
    onClearTopStaff: () -> Unit = {},
    sortOrder: GameSortOrder = GameSortOrder.NAME_ASC,
    isGridView: Boolean = false,
    showQuickPlayButton: Boolean = false,
    onGameClick: (Game) -> Unit,
    onGameQuickPlay: ((Game) -> Unit)? = null,
    onGameLongClick: (Game) -> Unit,
    onGameFavoriteToggle: (Game, Boolean) -> Unit,
) {
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val masonryState = rememberOriginalCoverMasonryState()
    val games by viewModel.games.collectAsState()
    val availableGenres by viewModel.availableGenres.collectAsState()
    val hasTopStaffGames by viewModel.hasTopStaffGames.collectAsState()

    var lastAppliedFilter by remember { mutableStateOf(listOf<Any?>(sortOrder, selectedGenres, selectedFamily, searchQuery, selectedYear, selectedRating, selectedTopStaff)) }
    var pendingScrollOldIds by remember { mutableStateOf<List<Int>?>(null) }
    var filterRevision by remember { mutableStateOf(0) }
    var listSyncedRevision by remember { mutableStateOf(0) }
    var gridSyncedRevision by remember { mutableStateOf(0) }
    var staggeredGridSyncedRevision by remember { mutableStateOf(0) }

    LaunchedEffect(searchQuery) {
        viewModel.changeSearchQuery(searchQuery)
    }
    LaunchedEffect(selectedGenres) {
        viewModel.changeSelectedGenres(selectedGenres)
    }
    LaunchedEffect(selectedFamily) {
        viewModel.changeSelectedFamily(selectedFamily)
    }
    LaunchedEffect(selectedYear) {
        viewModel.changeSelectedYear(selectedYear)
    }
    LaunchedEffect(selectedRating) {
        viewModel.changeSelectedRating(selectedRating)
    }
    LaunchedEffect(selectedTopStaff) {
        viewModel.changeSelectedTopStaff(selectedTopStaff)
    }
    LaunchedEffect(sortOrder) {
        viewModel.changeSortOrder(sortOrder)
    }

    LaunchedEffect(sortOrder, selectedGenres, selectedFamily, searchQuery, selectedYear, selectedRating, selectedTopStaff) {
        val current = listOf<Any?>(sortOrder, selectedGenres, selectedFamily, searchQuery, selectedYear, selectedRating, selectedTopStaff)
        if (current != lastAppliedFilter) {
            lastAppliedFilter = current
            filterRevision += 1
            pendingScrollOldIds = games.map { it.game.id }
        }
    }

    val layoutConfig = LocalMainLayoutConfig.current
    val useOriginalCoverGrid = isGridView && layoutConfig.originalCoverGrid

    LaunchedEffect(games, pendingScrollOldIds, isGridView, useOriginalCoverGrid) {
        val oldIds = pendingScrollOldIds ?: return@LaunchedEffect
        val currentIds = games.map { it.game.id }
        if (currentIds != oldIds) {
            when {
                useOriginalCoverGrid -> {
                    masonryState.scrollToTop()
                    staggeredGridSyncedRevision = filterRevision
                }
                isGridView -> {
                    gridState.scrollToItem(0)
                    gridSyncedRevision = filterRevision
                }
                else -> {
                    listState.scrollToItem(0)
                    listSyncedRevision = filterRevision
                }
            }
            pendingScrollOldIds = null
        } else {
            kotlinx.coroutines.delay(120)
            if (pendingScrollOldIds != null) {
                when {
                    useOriginalCoverGrid -> {
                        masonryState.scrollToTop()
                        staggeredGridSyncedRevision = filterRevision
                    }
                    isGridView -> {
                        gridState.scrollToItem(0)
                        gridSyncedRevision = filterRevision
                    }
                    else -> {
                        listState.scrollToItem(0)
                        listSyncedRevision = filterRevision
                    }
                }
                pendingScrollOldIds = null
            }
        }
    }

    LaunchedEffect(isGridView, useOriginalCoverGrid, filterRevision, games.isEmpty()) {
        if (games.isEmpty() || pendingScrollOldIds != null) return@LaunchedEffect
        when {
            useOriginalCoverGrid && staggeredGridSyncedRevision != filterRevision -> {
                masonryState.scrollToTop()
                staggeredGridSyncedRevision = filterRevision
            }
            isGridView && !useOriginalCoverGrid && gridSyncedRevision != filterRevision -> {
                gridState.scrollToItem(0)
                gridSyncedRevision = filterRevision
            }
            !isGridView && listSyncedRevision != filterRevision -> {
                listState.scrollToItem(0)
                listSyncedRevision = filterRevision
            }
        }
    }

    val hasFilterRow =
        availableGenres.isNotEmpty() ||
            hasTopStaffGames ||
            selectedFamily != null ||
            selectedYear != null ||
            selectedRating != null ||
            selectedTopStaff

    val controllerState =
        rememberGameLibraryControllerNavigation(
            games = games,
            sortOrder = sortOrder,
            isGridView = isGridView,
            useOriginalCoverGrid = useOriginalCoverGrid,
            hasFilterRow = hasFilterRow,
            listState = listState,
            gridState = gridState,
            masonryState = masonryState,
        )

    if (games.isEmpty()) {
        Column(modifier = modifier.fillMaxSize()) {
            if (hasFilterRow) {
                GamesFilterChipsRow(
                    horizontalPadding = 16.dp,
                    availableGenres = availableGenres,
                    hasTopStaffGames = hasTopStaffGames,
                    selectedGenres = selectedGenres,
                    onGenresChange = onGenresChange,
                    selectedFamily = selectedFamily,
                    onClearFamily = onClearFamily,
                    selectedYear = selectedYear,
                    onClearYear = onClearYear,
                    selectedRating = selectedRating,
                    onClearRating = onClearRating,
                    selectedTopStaff = selectedTopStaff,
                    onToggleTopStaff = onToggleTopStaff,
                    onClearTopStaff = onClearTopStaff,
                )
            }
            LemuroidEmptyView(modifier = Modifier.weight(1f))
        }
    } else if (isGridView) {
        val gridHorizontalPad = if (layoutConfig.compactSpacing) 8.dp else 12.dp
        val gridVerticalPad = if (layoutConfig.compactSpacing) 8.dp else 10.dp
        val gridSpacing = if (layoutConfig.compactSpacing) 8.dp else 10.dp
        val gridVerticalSpacing = if (layoutConfig.compactSpacing) 8.dp else 12.dp
        val minCellSize =
            when {
                layoutConfig.compactCoverOnlyGrid && layoutConfig.isLandscape -> 152.dp
                layoutConfig.isLandscape -> 148.dp
                layoutConfig.compactCoverOnlyGrid -> 104.dp
                else -> 112.dp
            }
        val showCardTitle = !layoutConfig.compactCoverOnlyGrid
        val coverAspect =
            if (layoutConfig.compactCoverOnlyGrid && layoutConfig.isLandscape) {
                0.92f
            } else {
                0.8f
            }

        val gridContentPadding =
            PaddingValues(
                start = gridHorizontalPad,
                top = if (hasFilterRow) 0.dp else gridVerticalPad,
                end = gridHorizontalPad,
                bottom = gridVerticalPad,
            )

        val fixedColumns = layoutConfig.fixedGridColumns
        val compactBadges =
            fixedColumns != null &&
                ((!layoutConfig.isLandscape && fixedColumns >= 4) || (layoutConfig.isLandscape && fixedColumns >= 6))

        if (useOriginalCoverGrid) {
            val preferredIconSystems = preferredIconSystems()
            OriginalCoverMasonryGrid(
                items = games,
                itemKey = { it.game.id },
                itemAspectRatio = { item ->
                    CoverAspectRatioCache.resolveAspectRatio(item.game, preferredIconSystems)
                },
                minCellSize = minCellSize,
                horizontalSpacing = gridSpacing,
                verticalSpacing = gridVerticalSpacing,
                contentPadding = gridContentPadding,
                showTitle = showCardTitle,
                state = masonryState,
                modifier = modifier.fillMaxSize().focusReturnGroup(),
                fixedColumns = fixedColumns,
                headerKey = if (hasFilterRow) "games_filter_row" else null,
                headerContent =
                    if (hasFilterRow) {
                        {
                            GamesFilterChipsRow(
                                horizontalPadding = 0.dp,
                                availableGenres = availableGenres,
                                hasTopStaffGames = hasTopStaffGames,
                                selectedGenres = selectedGenres,
                                onGenresChange = onGenresChange,
                                selectedFamily = selectedFamily,
                                onClearFamily = onClearFamily,
                                selectedYear = selectedYear,
                                onClearYear = onClearYear,
                                selectedRating = selectedRating,
                                onClearRating = onClearRating,
                                selectedTopStaff = selectedTopStaff,
                                onToggleTopStaff = onToggleTopStaff,
                                onClearTopStaff = onClearTopStaff,
                            )
                        }
                    } else {
                        null
                    },
            ) { item ->
                val game = item.game
                GameGridCard(
                    modifier = controllerState.itemFocusModifier(game.id),
                    game = game,
                    rating = item.rating,
                    showTitle = showCardTitle,
                    coverAspectRatio = coverAspect,
                    originalCoverAspectRatio = true,
                    forceCompactBadges = compactBadges,
                    onClick = { onGameClick(game) },
                    onLongClick = { onGameLongClick(game) },
                    onFavoriteToggle = { isFavorite -> onGameFavoriteToggle(game, isFavorite) },
                    onQuickPlayClick =
                        if (showQuickPlayButton && onGameQuickPlay != null) {
                            { onGameQuickPlay(game) }
                        } else {
                            null
                        },
                )
            }
        } else {
            LazyVerticalGrid(
                columns = fixedColumns?.let { GridCells.Fixed(it) } ?: GridCells.Adaptive(minSize = minCellSize),
                state = gridState,
                modifier = modifier.fillMaxSize().focusReturnGroup(),
                contentPadding = gridContentPadding,
                horizontalArrangement = Arrangement.spacedBy(gridSpacing),
                verticalArrangement = Arrangement.spacedBy(gridVerticalSpacing),
            ) {
                if (hasFilterRow) {
                    item(
                        key = "games_filter_row",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = "filter_row",
                    ) {
                        GamesFilterChipsRow(
                            horizontalPadding = 0.dp,
                            availableGenres = availableGenres,
                            hasTopStaffGames = hasTopStaffGames,
                            selectedGenres = selectedGenres,
                            onGenresChange = onGenresChange,
                            selectedFamily = selectedFamily,
                            onClearFamily = onClearFamily,
                            selectedYear = selectedYear,
                            onClearYear = onClearYear,
                            selectedRating = selectedRating,
                            onClearRating = onClearRating,
                            selectedTopStaff = selectedTopStaff,
                            onToggleTopStaff = onToggleTopStaff,
                            onClearTopStaff = onClearTopStaff,
                        )
                    }
                }
                gridItems(
                    items = games,
                    key = { it.game.id },
                    contentType = { "game_grid_card" },
                ) { item ->
                    val game = item.game
                    GameGridCard(
                        modifier =
                            Modifier
                                .centerFocusedItemInGrid(gridState, game.id)
                                .then(controllerState.itemFocusModifier(game.id)),
                        game = game,
                        rating = item.rating,
                        showTitle = showCardTitle,
                        coverAspectRatio = coverAspect,
                        forceCompactBadges = compactBadges,
                        onClick = { onGameClick(game) },
                        onLongClick = { onGameLongClick(game) },
                        onFavoriteToggle = { isFavorite -> onGameFavoriteToggle(game, isFavorite) },
                        onQuickPlayClick =
                            if (showQuickPlayButton && onGameQuickPlay != null) {
                                { onGameQuickPlay(game) }
                            } else {
                                null
                            },
                    )
                }
            }
        }
    } else {
        LazyColumn(
            state = listState,
            modifier = modifier.fillMaxSize().focusReturnGroup(),
        ) {
            if (hasFilterRow) {
                item(
                    key = "games_filter_row",
                    contentType = "filter_row",
                ) {
                    GamesFilterChipsRow(
                        horizontalPadding = 16.dp,
                        availableGenres = availableGenres,
                        hasTopStaffGames = hasTopStaffGames,
                        selectedGenres = selectedGenres,
                        onGenresChange = onGenresChange,
                        selectedFamily = selectedFamily,
                        onClearFamily = onClearFamily,
                        selectedYear = selectedYear,
                        onClearYear = onClearYear,
                        selectedRating = selectedRating,
                        onClearRating = onClearRating,
                        selectedTopStaff = selectedTopStaff,
                        onToggleTopStaff = onToggleTopStaff,
                        onClearTopStaff = onClearTopStaff,
                    )
                }
            }
            items(
                items = games,
                key = { it.game.id },
                contentType = { "game_row" },
            ) { item ->
                val game = item.game

                LemuroidGameListRow(
                    modifier = controllerState.itemFocusModifier(game.id),
                    game = game,
                    rating = item.rating,
                    publisher = item.publisher,
                    onClick = { onGameClick(game) },
                    onLongClick = { onGameLongClick(game) },
                    onFavoriteToggle = { isFavorite -> onGameFavoriteToggle(game, isFavorite) },
                    onQuickPlayClick =
                        if (showQuickPlayButton && onGameQuickPlay != null) {
                            { onGameQuickPlay(game) }
                        } else {
                            null
                        },
                )
            }
        }
    }
}

@Composable
private fun GamesFilterChipsRow(
    horizontalPadding: androidx.compose.ui.unit.Dp,
    availableGenres: List<String>,
    hasTopStaffGames: Boolean,
    selectedGenres: Set<String>,
    onGenresChange: (Set<String>) -> Unit,
    selectedFamily: String?,
    onClearFamily: () -> Unit,
    selectedYear: String?,
    onClearYear: () -> Unit,
    selectedRating: Float?,
    onClearRating: () -> Unit,
    selectedTopStaff: Boolean,
    onToggleTopStaff: () -> Unit,
    onClearTopStaff: () -> Unit,
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (selectedFamily != null) {
            item(key = "filter_family") {
                FilterChip(
                    selected = true,
                    onClick = onClearFamily,
                    label = { Text(text = selectedFamily) },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.close),
                            modifier = Modifier.size(16.dp),
                        )
                    },
                )
            }
        }
        if (selectedYear != null) {
            item(key = "filter_year") {
                FilterChip(
                    selected = true,
                    onClick = onClearYear,
                    label = { Text(text = selectedYear) },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.close),
                            modifier = Modifier.size(16.dp),
                        )
                    },
                )
            }
        }
        if (selectedRating != null) {
            item(key = "filter_rating") {
                FilterChip(
                    selected = true,
                    onClick = onClearRating,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = stringResource(R.string.content_desc_rating),
                            tint = Color(0xFFFFB300),
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = { Text(text = String.format(Locale.US, "%.1f", selectedRating)) },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.close),
                            modifier = Modifier.size(16.dp),
                        )
                    },
                )
            }
        }
        item(key = "genre_all") {
            FilterChip(
                selected = selectedGenres.isEmpty() && !selectedTopStaff,
                onClick = {
                    onGenresChange(emptySet())
                    onClearTopStaff()
                },
                label = { Text(text = stringResource(R.string.filter_genre_all)) },
            )
        }
        if (hasTopStaffGames || selectedTopStaff) {
            item(key = "filter_top_staff") {
                FilterChip(
                    selected = selectedTopStaff,
                    onClick = onToggleTopStaff,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.WorkspacePremium,
                            contentDescription = null,
                            tint = Color(0xFFFFB300),
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = { Text(text = stringResource(R.string.game_details_best_by_staff)) },
                )
            }
        }
        items(availableGenres, key = { it }) { genre ->
            val isSelected = selectedGenres.any { it.equals(genre, ignoreCase = true) }
            FilterChip(
                selected = isSelected,
                onClick = {
                    val updated =
                        if (isSelected) {
                            selectedGenres.filterNot { it.equals(genre, ignoreCase = true) }.toSet()
                        } else {
                            selectedGenres + genre
                        }
                    onGenresChange(updated)
                },
                label = { Text(text = genre) },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GameGridCard(
    game: Game,
    rating: Float?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onFavoriteToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onQuickPlayClick: (() -> Unit)? = null,
    showTitle: Boolean = true,
    coverAspectRatio: Float = 0.8f,
    originalCoverAspectRatio: Boolean = false,
    forceCompactBadges: Boolean = false,
) {
    val context = LocalContext.current
    val coverUrl = game.displayCoverUrl()
    val shownCoverUrl = rememberCoverUrl(game)
    val fallbackDrawable =
        remember(game.id, game.title, game.customName) { CoverUtils.getFallbackDrawable(context, game) }
    val fallbackPainter = rememberDrawablePainter(fallbackDrawable)
    val cacheVersion = if (originalCoverAspectRatio) CoverAspectRatioCache.version else 0
    val preferredIconSystems = preferredIconSystems()
    val showsIcon =
        remember(game, preferredIconSystems, GameIcons.missingIconVersion) {
            GameIcons.isShown(game, preferredIconSystems)
        }
    val initialCachedRatio =
        remember(coverUrl, originalCoverAspectRatio, cacheVersion) {
            if (originalCoverAspectRatio) CoverAspectRatioCache.get(coverUrl) else null
        }
    var naturalAspectRatio by remember(coverUrl, game.systemId, originalCoverAspectRatio) {
        mutableStateOf(
            if (originalCoverAspectRatio) {
                initialCachedRatio ?: CoverAspectRatioCache.defaultAspectRatioForSystem(game.systemId)
            } else {
                coverAspectRatio
            },
        )
    }
    var useMatchedCrop by remember(coverUrl, game.systemId, originalCoverAspectRatio) {
        mutableStateOf(
            originalCoverAspectRatio &&
                initialCachedRatio != null &&
                CoverAspectRatioCache.isWithinUnclampedBounds(initialCachedRatio),
        )
    }
    val effectiveAspectRatio =
        if (originalCoverAspectRatio && showsIcon) {
            CoverAspectRatioCache.resolveAspectRatio(game, preferredIconSystems)
        } else if (originalCoverAspectRatio) {
            initialCachedRatio ?: naturalAspectRatio
        } else {
            coverAspectRatio
        }
    val effectiveUseMatchedCrop =
        if (originalCoverAspectRatio && initialCachedRatio != null) {
            CoverAspectRatioCache.isWithinUnclampedBounds(initialCachedRatio)
        } else {
            useMatchedCrop
        }
    val compactCornerBadges = forceCompactBadges || (originalCoverAspectRatio && effectiveAspectRatio >= 1.45f)
    val imageRequest =
        remember(shownCoverUrl, originalCoverAspectRatio) {
            ImageRequest.Builder(context)
                .data(shownCoverUrl)
                .apply {
                    if (originalCoverAspectRatio) {
                        size(720, 1440)
                        scale(Scale.FIT)
                    } else {
                        size(720)
                        scale(Scale.FIT)
                    }
                }
                .crossfade(false)
                .build()
        }
    val cardShape = RoundedCornerShape(12.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val launchTransition = LocalGameLaunchTransition.current
    var coverBoundsInRoot by remember(game.id) { mutableStateOf<Rect?>(null) }
    var loadedCoverDrawable by remember(shownCoverUrl) { mutableStateOf<android.graphics.drawable.Drawable?>(null) }
    val isFittedCover = originalCoverAspectRatio && !effectiveUseMatchedCrop
    val coverBackdrop = rememberCoverBlurredBackdrop(shownCoverUrl, loadedCoverDrawable, isFittedCover)

    ElevatedCard(
        modifier =
            modifier
                .focusReturnItem(game.id)
                .controllerSelectedGame(game)
                .fillMaxWidth()
                .lemuroidFocusPopOut(
                    focusedScale = 1.07f,
                    shape = cardShape,
                    useHasFocus = true,
                )
                .lemuroidPressBounce(interactionSource)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    onClick = {
                        launchTransition?.prepareSource(game.id, coverBoundsInRoot, 12.dp)
                        onClick()
                    },
                    onLongClick = {
                        launchTransition?.clearPreparedSource()
                        onLongClick()
                    },
                ),
        shape = cardShape,
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(effectiveAspectRatio)
                        .background(MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp))
                        .onGloballyPositioned { coverBoundsInRoot = it.boundsInRoot() },
            ) {
                CoverBlurredBackdrop(backdrop = coverBackdrop)
                AsyncImage(
                    model = imageRequest,
                    contentDescription = game.displayName(),
                    modifier = Modifier.fillMaxSize(),
                    fallback = fallbackPainter,
                    error = fallbackPainter,
                    contentScale =
                        if (!isFittedCover) {
                            ContentScale.Crop
                        } else {
                            ContentScale.Fit
                        },
                    onSuccess = { state ->
                        val drawable = state.result.drawable
                        loadedCoverDrawable = drawable
                        if (originalCoverAspectRatio) {
                            val w = drawable.intrinsicWidth
                            val h = drawable.intrinsicHeight
                            if (w > 0 && h > 0) {
                                val rawRatio = w.toFloat() / h.toFloat()
                                val clampedRatio = CoverAspectRatioCache.clampRatio(rawRatio)
                                val isUnclamped = CoverAspectRatioCache.isWithinUnclampedBounds(rawRatio)
                                if (coverUrl != null) {
                                    CoverAspectRatioCache.put(context, coverUrl, clampedRatio)
                                }
                                if (abs(naturalAspectRatio - clampedRatio) > 0.002f) {
                                    naturalAspectRatio = clampedRatio
                                }
                                if (useMatchedCrop != isUnclamped) {
                                    useMatchedCrop = isUnclamped
                                }
                            }
                        }
                    },
                )

                val badgeOuterPad = if (compactCornerBadges) 4.dp else 6.dp
                rating?.takeIf { it > 0f }?.let { score ->
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.Black.copy(alpha = 0.72f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(badgeOuterPad),
                    ) {
                        Row(
                            modifier = Modifier.padding(
                                horizontal = if (compactCornerBadges) 4.dp else 5.dp,
                                vertical = if (compactCornerBadges) 1.dp else 2.dp,
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = null,
                                tint = Color(0xFFFFC107),
                                modifier = Modifier.size(11.dp),
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = String.format(Locale.US, "%.1f", score),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(badgeOuterPad)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.62f))
                        .focusProperties { canFocus = false }
                        .clickable { onFavoriteToggle(!game.isFavorite) }
                        .padding(if (compactCornerBadges) 4.dp else 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (game.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = stringResource(id = R.string.favorites),
                        tint = if (game.isFavorite) Color(0xFFFF5252) else Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(14.dp),
                    )
                }

                if (onQuickPlayClick != null) {
                    GameQuickPlayBadge(
                        onClick = {
                            launchTransition?.prepareSource(game.id, coverBoundsInRoot, 12.dp)
                            onQuickPlayClick()
                        },
                        compact = compactCornerBadges,
                    )
                }
            }

            if (showTitle) {
                Text(
                    text = game.displayName(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    minLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }
        }
    }
}

private val COVERFLOW_YEAR_REGEX = Regex("\\b(19|20)\\d{2}\\b")
private val COVERFLOW_GENRE_SPLIT_REGEX = Regex("[,|/•]")

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
fun GamesCoverflowScreen(
    modifier: Modifier = Modifier,
    viewModel: GamesViewModel,
    systemTitle: String,
    orientation: CarouselOrientation = CarouselOrientation.HORIZONTAL,
    coverSize: CarouselCoverSize = CarouselCoverSize.MEDIUM,
    isSearchActive: Boolean = false,
    searchQuery: String = "",
    sortOrder: GameSortOrder = GameSortOrder.NAME_ASC,
    contentPadding: PaddingValues = PaddingValues(),
    topBarSearchFocusRequester: FocusRequester? = null,
    onVerticalCoverFocusRequesterChange: ((FocusRequester?) -> Unit)? = null,
    directPlayOnTap: Boolean = false,
    onGameClick: (Game) -> Unit,
    onGameQuickPlay: ((Game) -> Unit)? = null,
    onGameDetails: ((Game) -> Unit)? = null,
    onGameLongClick: (Game) -> Unit,
) {
    val context = LocalContext.current
    val layoutConfig = LocalMainLayoutConfig.current
    val scope = rememberCoroutineScope()
    val launchTransition = LocalGameLaunchTransition.current
    val coverScale = coverSize.scale

    val games by viewModel.games.collectAsState()
    val activeBackdropUrl by viewModel.activeBackdropUrl.collectAsState()

    LaunchedEffect(searchQuery) {
        viewModel.changeSearchQuery(searchQuery)
    }
    LaunchedEffect(sortOrder) {
        viewModel.changeSortOrder(sortOrder)
    }

    var savedPageIndex by remember { mutableIntStateOf(0) }
    var lastFilterResetKey by remember { mutableStateOf(searchQuery to sortOrder) }
    var pendingPageReset by remember { mutableStateOf(false) }
    LaunchedEffect(searchQuery, sortOrder) {
        val currentKey = searchQuery to sortOrder
        if (currentKey != lastFilterResetKey) {
            lastFilterResetKey = currentKey
            pendingPageReset = true
            savedPageIndex = 0
        }
    }

    if (games.isEmpty()) {
        LemuroidEmptyView(modifier = modifier.padding(contentPadding))
        return
    }

    key(orientation) {
        val pagerState =
            rememberPagerState(
                initialPage = savedPageIndex.coerceIn(0, games.lastIndex),
                pageCount = { games.size },
            )
        LaunchedEffect(pagerState.currentPage) {
            savedPageIndex = pagerState.currentPage
        }
        LaunchedEffect(games, pendingPageReset) {
            if (games.isNotEmpty()) {
                if (pendingPageReset) {
                    pagerState.scrollToPage(0)
                    pendingPageReset = false
                } else if (pagerState.currentPage >= games.size) {
                    pagerState.scrollToPage(games.lastIndex)
                }
            }
        }

        val latestSortOrder by rememberUpdatedState(sortOrder)
        val carouselController =
            rememberCarouselControllerNavigation(
                pagerState = pagerState,
                items = games,
                orientation = orientation,
                titleSelector = { it.game.displayName() },
                canLetterJump = {
                    latestSortOrder == GameSortOrder.NAME_ASC || latestSortOrder == GameSortOrder.NAME_DESC
                },
                requiresNameSort = { true },
            )
        var readyCenterPage by remember { mutableIntStateOf(-1) }
        val centerItemReady = readyCenterPage == carouselController.targetPage
        val coverBoundsByGameId = remember { mutableStateMapOf<Int, Rect>() }

        DisposableEffect(orientation, centerItemReady, carouselController) {
            if (orientation == CarouselOrientation.VERTICAL && centerItemReady) {
                onVerticalCoverFocusRequesterChange?.invoke(carouselController.targetFocusRequester)
            } else if (orientation == CarouselOrientation.VERTICAL) {
                onVerticalCoverFocusRequesterChange?.invoke(null)
            }
            onDispose {
                if (orientation == CarouselOrientation.VERTICAL) {
                    onVerticalCoverFocusRequesterChange?.invoke(null)
                }
            }
        }

        val activeItem = games.getOrNull(pagerState.currentPage)
        LaunchedEffect(activeItem?.game?.id) {
            viewModel.setActiveBackdropGameId(activeItem?.game?.id)
        }

        val backgroundColor = MaterialTheme.colorScheme.background
        val backdropUrl = activeBackdropUrl ?: activeItem?.game?.displayCoverUrl()

        Box(modifier = modifier.fillMaxSize()) {
            Crossfade(
                targetState = backdropUrl,
                animationSpec = tween(durationMillis = 320),
                label = "coverflow_backdrop",
                modifier = Modifier.fillMaxSize(),
            ) { targetBackdrop ->
                if (targetBackdrop != null) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AsyncImage(
                            model =
                                ImageRequest.Builder(context)
                                    .data(targetBackdrop)
                                    .crossfade(false)
                                    .build(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                            alpha = 0.36f,
                        )
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            0.0f to backgroundColor.copy(alpha = 0.40f),
                                            0.36f to backgroundColor.copy(alpha = 0.22f),
                                            0.78f to backgroundColor.copy(alpha = 0.62f),
                                            1.0f to backgroundColor.copy(alpha = 0.92f),
                                        ),
                                    ),
                        )
                    }
                }
            }

            if (orientation == CarouselOrientation.HORIZONTAL) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(contentPadding),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (isSearchActive) {
                            Text(
                                text = systemTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                        Text(
                            text = "${pagerState.currentPage + 1} / ${games.size}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        )
                    }

                    BoxWithConstraints(
                        modifier =
                            Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        val isWideViewport = maxWidth >= 520.dp
                        val pageWidth =
                            if (isWideViewport) {
                                (maxWidth * 0.24f * coverScale).coerceIn(128.dp * coverScale, 300.dp * coverScale)
                            } else {
                                (maxWidth * 0.56f * coverScale).coerceIn(156.dp * coverScale, 280.dp * coverScale)
                            }
                        val sidePadding = ((maxWidth - pageWidth) / 2f).coerceAtLeast(0.dp)
                        val maxSafeHeight = (maxHeight * 0.92f).coerceAtLeast(96.dp)
                        val heightScale = coverScale.coerceAtMost(1f)
                        val pagerHeight =
                            (maxHeight * 0.90f * heightScale).coerceIn(minOf(136.dp * heightScale, maxSafeHeight), 460.dp)

                        HorizontalPager(
                            state = pagerState,
                            pageSize = PageSize.Fixed(pageWidth),
                            contentPadding = PaddingValues(horizontal = sidePadding),
                            beyondViewportPageCount = 2,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .height(pagerHeight)
                                    .carouselDirectionalNavigation(
                                        pagerState = pagerState,
                                        controllerState = carouselController,
                                        itemCount = games.size,
                                        orientation = CarouselOrientation.HORIZONTAL,
                                    )
                                    .focusProperties {
                                        enter = {
                                            if (centerItemReady) carouselController.targetFocusRequester else FocusRequester.Default
                                        }
                                    }.focusGroup(),
                        ) { page ->
                            val item = games[page]
                            if (page == carouselController.targetPage) {
                                DisposableEffect(page) {
                                    readyCenterPage = page
                                    onDispose {
                                        if (readyCenterPage == page) {
                                            readyCenterPage = -1
                                        }
                                    }
                                }
                            }
                            val game = item.game
                            val signedOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                            val pageOffset = abs(signedOffset)
                            val centerFactor = (1f - pageOffset).coerceIn(0f, 1f)
                            val secondaryFactor = (1f - (pageOffset - 1f).coerceIn(0f, 1f))
                            val outerFade = 1f - ((pageOffset - 2f) / 0.35f).coerceIn(0f, 1f)
                            val scale =
                                if (pageOffset <= 1f) {
                                    lerp(0.78f, 1.0f, centerFactor)
                                } else {
                                    lerp(0.62f, 0.78f, secondaryFactor)
                                }
                            val itemAlpha =
                                (if (pageOffset <= 1f) {
                                    lerp(0.58f, 1f, centerFactor)
                                } else {
                                    lerp(0.28f, 0.58f, secondaryFactor)
                                }) * outerFade

                            val slotRatio = pageWidth.value / pagerHeight.value
                            CoverflowGameCardSlot(
                                game = game,
                                page = page,
                                pagerState = pagerState,
                                carouselController = carouselController,
                                slotRatio = slotRatio,
                                scale = scale,
                                itemAlpha = itemAlpha,
                                centerFactor = centerFactor,
                                rotationXDeg = 0f,
                                rotationYDeg = (signedOffset * -8f).coerceIn(-12f, 12f),
                                translationYDp = (pageOffset * 6f).coerceAtMost(14f),
                                onBoundsChanged = { rect -> coverBoundsByGameId[game.id] = rect },
                                onClickCentered = { bounds ->
                                    launchTransition?.prepareSource(game.id, bounds, 10.dp)
                                    onGameClick(game)
                                },
                                onClickOther = {
                                    scope.launch { pagerState.animateScrollToPage(page) }
                                },
                                onLongClick = {
                                    launchTransition?.clearPreparedSource()
                                    onGameLongClick(game)
                                },
                            )
                        }
                    }

                    CoverflowMetadataFooter(
                        activePage = pagerState.currentPage,
                        activeItem = activeItem,
                        compactHeight = layoutConfig.isCompactHeight,
                        orientation = CarouselOrientation.HORIZONTAL,
                    )
                }
            } else {
                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize().padding(contentPadding),
                ) {
                    val isWideViewport = maxWidth >= 520.dp
                    if (isWideViewport) {
                        val actionButtonFocusRequester = remember { FocusRequester() }
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BoxWithConstraints(
                                modifier =
                                    Modifier
                                        .weight(0.45f)
                                        .fillMaxHeight(),
                                contentAlignment = Alignment.Center,
                            ) {
                                val pageHeight =
                                    (maxHeight * 0.42f * coverScale).coerceIn(108.dp * coverScale, 225.dp * coverScale)
                                val verticalSidePadding = ((maxHeight - pageHeight) / 2f).coerceAtLeast(0.dp)
                                val slotWidth = (maxWidth * 0.60f * coverScale).coerceAtLeast(82.5.dp * coverScale)
                                val slotRatio = slotWidth.value / pageHeight.value

                                VerticalPager(
                                    state = pagerState,
                                    pageSize = PageSize.Fixed(pageHeight),
                                    contentPadding = PaddingValues(vertical = verticalSidePadding),
                                    beyondViewportPageCount = 2,
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier =
                                        Modifier
                                            .fillMaxSize()
                                            .verticalCarouselEdgeFade()
                                            .carouselDirectionalNavigation(
                                                pagerState = pagerState,
                                                controllerState = carouselController,
                                                itemCount = games.size,
                                                orientation = CarouselOrientation.VERTICAL,
                                            )
                                            .focusProperties {
                                                enter = {
                                                    if (centerItemReady) carouselController.targetFocusRequester else FocusRequester.Default
                                                }
                                            }.focusGroup(),
                                ) { page ->
                                    val item = games[page]
                                    if (page == carouselController.targetPage) {
                                        DisposableEffect(page) {
                                            readyCenterPage = page
                                            onDispose {
                                                if (readyCenterPage == page) {
                                                    readyCenterPage = -1
                                                }
                                            }
                                        }
                                    }
                                    val game = item.game
                                    val signedOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                                    val pageOffset = abs(signedOffset)
                                    val centerFactor = (1f - pageOffset).coerceIn(0f, 1f)
                                    val secondaryFactor = (1f - (pageOffset - 1f).coerceIn(0f, 1f))
                                    val outerFade = 1f - ((pageOffset - 2f) / 0.35f).coerceIn(0f, 1f)
                                    val scale =
                                        if (pageOffset <= 1f) {
                                            lerp(0.74f, 1.0f, centerFactor)
                                        } else {
                                            lerp(0.58f, 0.74f, secondaryFactor)
                                        }
                                    val itemAlpha =
                                        (if (pageOffset <= 1f) {
                                            lerp(0.48f, 1f, centerFactor)
                                        } else {
                                            lerp(0.22f, 0.48f, secondaryFactor)
                                        }) * outerFade

                                    Box(
                                        modifier = Modifier.width(slotWidth).fillMaxHeight(),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CoverflowGameCardSlot(
                                            game = game,
                                            page = page,
                                            pagerState = pagerState,
                                            carouselController = carouselController,
                                            slotRatio = slotRatio,
                                            scale = scale,
                                            itemAlpha = itemAlpha,
                                            centerFactor = centerFactor,
                                            rotationXDeg = (signedOffset * 10f).coerceIn(-12f, 12f),
                                            rotationYDeg = 0f,
                                            translationYDp = 0f,
                                            rightFocusRequester = actionButtonFocusRequester,
                                            onBoundsChanged = { rect -> coverBoundsByGameId[game.id] = rect },
                                            onClickCentered = { bounds ->
                                                launchTransition?.prepareSource(game.id, bounds, 10.dp)
                                                onGameClick(game)
                                            },
                                            onClickOther = {
                                                scope.launch { pagerState.animateScrollToPage(page) }
                                            },
                                            onLongClick = {
                                                launchTransition?.clearPreparedSource()
                                                onGameLongClick(game)
                                            },
                                        )
                                    }
                                }
                            }

                            VerticalCoverflowLandscapeMetadataPane(
                                modifier =
                                    Modifier
                                        .weight(0.55f)
                                        .fillMaxHeight()
                                        .padding(start = 10.dp, end = 28.dp, top = 8.dp, bottom = 12.dp),
                                activePage = pagerState.currentPage,
                                totalCount = games.size,
                                activeItem = activeItem,
                                actionItem = games.getOrNull(carouselController.targetPage) ?: activeItem,
                                systemTitle = systemTitle,
                                isSearchActive = isSearchActive,
                                compactHeight = layoutConfig.isCompactHeight,
                                directPlayOnTap = directPlayOnTap,
                                actionButtonFocusRequester = actionButtonFocusRequester,
                                coverFocusRequester = carouselController.targetFocusRequester,
                                coverReady = centerItemReady,
                                topBarSearchFocusRequester = topBarSearchFocusRequester,
                                onStepGame = { delta ->
                                    carouselController.stepPage(
                                        pagerState = pagerState,
                                        scope = scope,
                                        itemCount = games.size,
                                        delta = delta,
                                        requestCoverFocus = false,
                                    )
                                },
                                onPlay = { game ->
                                    launchTransition?.prepareSource(game.id, coverBoundsByGameId[game.id], 10.dp)
                                    (onGameQuickPlay ?: onGameClick)(game)
                                },
                                onDetails = { game ->
                                    launchTransition?.clearPreparedSource()
                                    (onGameDetails ?: onGameClick)(game)
                                },
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (isSearchActive) {
                                    Text(
                                        text = systemTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                }
                                Text(
                                    text = "${pagerState.currentPage + 1} / ${games.size}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                )
                            }

                            BoxWithConstraints(
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                val pageHeight =
                                    (maxHeight * 0.42f * coverScale).coerceIn(117.dp * coverScale, 240.dp * coverScale)
                                val verticalSidePadding = ((maxHeight - pageHeight) / 2f).coerceAtLeast(0.dp)
                                val slotWidth =
                                    (maxWidth * 0.51f * coverScale).coerceIn(117.dp * coverScale, 240.dp * coverScale)
                                val slotRatio = slotWidth.value / pageHeight.value

                                VerticalPager(
                                    state = pagerState,
                                    pageSize = PageSize.Fixed(pageHeight),
                                    contentPadding = PaddingValues(vertical = verticalSidePadding),
                                    beyondViewportPageCount = 2,
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier =
                                        Modifier
                                            .fillMaxSize()
                                            .verticalCarouselEdgeFade()
                                            .carouselDirectionalNavigation(
                                                pagerState = pagerState,
                                                controllerState = carouselController,
                                                itemCount = games.size,
                                                orientation = CarouselOrientation.VERTICAL,
                                            )
                                            .focusProperties {
                                                enter = {
                                                    if (centerItemReady) carouselController.targetFocusRequester else FocusRequester.Default
                                                }
                                            }.focusGroup(),
                                ) { page ->
                                    val item = games[page]
                                    if (page == carouselController.targetPage) {
                                        DisposableEffect(page) {
                                            readyCenterPage = page
                                            onDispose {
                                                if (readyCenterPage == page) {
                                                    readyCenterPage = -1
                                                }
                                            }
                                        }
                                    }
                                    val game = item.game
                                    val signedOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                                    val pageOffset = abs(signedOffset)
                                    val centerFactor = (1f - pageOffset).coerceIn(0f, 1f)
                                    val secondaryFactor = (1f - (pageOffset - 1f).coerceIn(0f, 1f))
                                    val outerFade = 1f - ((pageOffset - 2f) / 0.35f).coerceIn(0f, 1f)
                                    val scale =
                                        if (pageOffset <= 1f) {
                                            lerp(0.74f, 1.0f, centerFactor)
                                        } else {
                                            lerp(0.58f, 0.74f, secondaryFactor)
                                        }
                                    val itemAlpha =
                                        (if (pageOffset <= 1f) {
                                            lerp(0.48f, 1f, centerFactor)
                                        } else {
                                            lerp(0.22f, 0.48f, secondaryFactor)
                                        }) * outerFade

                                    Box(
                                        modifier = Modifier.width(slotWidth).fillMaxHeight(),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CoverflowGameCardSlot(
                                            game = game,
                                            page = page,
                                            pagerState = pagerState,
                                            carouselController = carouselController,
                                            slotRatio = slotRatio,
                                            scale = scale,
                                            itemAlpha = itemAlpha,
                                            centerFactor = centerFactor,
                                            rotationXDeg = (signedOffset * 10f).coerceIn(-12f, 12f),
                                            rotationYDeg = 0f,
                                            translationYDp = 0f,
                                            onBoundsChanged = { rect -> coverBoundsByGameId[game.id] = rect },
                                            onClickCentered = { bounds ->
                                                launchTransition?.prepareSource(game.id, bounds, 10.dp)
                                                onGameClick(game)
                                            },
                                            onClickOther = {
                                                scope.launch { pagerState.animateScrollToPage(page) }
                                            },
                                            onLongClick = {
                                                launchTransition?.clearPreparedSource()
                                                onGameLongClick(game)
                                            },
                                        )
                                    }
                                }
                            }

                            CoverflowMetadataFooter(
                                activePage = pagerState.currentPage,
                                activeItem = activeItem,
                                compactHeight = layoutConfig.isCompactHeight,
                                orientation = CarouselOrientation.VERTICAL,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun Modifier.verticalCarouselEdgeFade(edgeFraction: Float = 0.14f): Modifier =
    this
        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            drawRect(
                brush =
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        edgeFraction to Color.Black,
                        (1f - edgeFraction) to Color.Black,
                        1f to Color.Transparent,
                    ),
                blendMode = BlendMode.DstIn,
            )
        }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CoverflowGameCardSlot(
    game: Game,
    page: Int,
    pagerState: androidx.compose.foundation.pager.PagerState,
    carouselController: com.swordfish.lemuroid.app.mobile.shared.controller.CarouselControllerState,
    slotRatio: Float,
    scale: Float,
    itemAlpha: Float,
    centerFactor: Float,
    rotationXDeg: Float,
    rotationYDeg: Float,
    translationYDp: Float,
    rightFocusRequester: FocusRequester? = null,
    onBoundsChanged: (Rect) -> Unit,
    onClickCentered: (Rect?) -> Unit,
    onClickOther: () -> Unit,
    onLongClick: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val coverUrl = game.displayCoverUrl()
    val shownCoverUrl = rememberCoverUrl(game)
    val coverAspect =
        CoverAspectRatioCache
            .resolveAspectRatio(game, preferredIconSystems())
            .coerceIn(0.62f, 1.45f)
    val fallbackDrawable =
        remember(game.id, game.title, game.customName) {
            CoverUtils.getFallbackDrawable(context, game)
        }
    val fallbackPainter = rememberDrawablePainter(fallbackDrawable)
    val coverRequest =
        remember(shownCoverUrl) {
            ImageRequest.Builder(context)
                .data(shownCoverUrl)
                .size(720, 1440)
                .scale(Scale.FIT)
                .crossfade(false)
                .build()
        }
    val cardShape = RoundedCornerShape(10.dp)
    val interactionSource = remember { MutableInteractionSource() }
    var coverBoundsInRoot by remember(game.id) { mutableStateOf<Rect?>(null) }
    var loadedCoverDrawable by remember(shownCoverUrl) { mutableStateOf<android.graphics.drawable.Drawable?>(null) }
    val coverBackdrop = rememberCoverBlurredBackdrop(shownCoverUrl, loadedCoverDrawable, isFitted = false)

    val cardSizeModifier =
        if (coverAspect >= slotRatio) {
            Modifier.fillMaxWidth().aspectRatio(coverAspect)
        } else {
            Modifier.fillMaxHeight().aspectRatio(coverAspect, matchHeightConstraintsFirst = true)
        }

    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .controllerSelectedGame(game)
                .onFocusChanged { focusState ->
                    if (focusState.hasFocus) {
                        carouselController.onPageFocused(page)
                        if (!carouselController.isProgrammaticScroll && pagerState.currentPage != page) {
                            scope.launch {
                                pagerState.animateScrollToPage(page)
                            }
                        }
                    }
                }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    alpha = itemAlpha
                    cameraDistance = 12f * density
                    rotationX = rotationXDeg
                    rotationY = rotationYDeg
                    translationY = translationYDp.dp.toPx()
                },
        contentAlignment = Alignment.Center,
    ) {
        ElevatedCard(
            modifier =
                cardSizeModifier
                    .then(carouselController.itemFocusModifier(page))
                    .then(
                        if (rightFocusRequester != null && page == carouselController.targetPage) {
                            Modifier.focusProperties { right = rightFocusRequester }
                        } else {
                            Modifier
                        },
                    )
                    .lemuroidFocusPopOut(
                        focusedScale = 1.04f,
                        focusedElevation = if (centerFactor > 0.5f) 10.dp else 2.dp,
                        borderWidth = 0.dp,
                        shape = cardShape,
                        useHasFocus = true,
                    )
                    .lemuroidPressBounce(interactionSource)
                    .combinedClickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        onClick = {
                            if (pagerState.currentPage == page) {
                                onClickCentered(coverBoundsInRoot)
                            } else {
                                onClickOther()
                            }
                        },
                        onLongClick = onLongClick,
                    ),
            shape = cardShape,
            elevation =
                CardDefaults.elevatedCardElevation(
                    defaultElevation = if (centerFactor > 0.5f) 8.dp else 2.dp,
                ),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                CoverBlurredBackdrop(backdrop = coverBackdrop)
                key(fallbackDrawable) {
                    AsyncImage(
                        model = coverRequest,
                        contentDescription = game.displayName(),
                        fallback = fallbackPainter,
                        error = fallbackPainter,
                        contentScale = ContentScale.Crop,
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .onGloballyPositioned { coords ->
                                    val rect = coords.boundsInRoot()
                                    coverBoundsInRoot = rect
                                    onBoundsChanged(rect)
                                },
                        onSuccess = { state ->
                            val drawable = state.result.drawable
                            loadedCoverDrawable = drawable
                            val w = drawable.intrinsicWidth
                            val h = drawable.intrinsicHeight
                            if (w > 0 && h > 0 && coverUrl != null) {
                                CoverAspectRatioCache.put(
                                    context,
                                    coverUrl,
                                    w.toFloat() / h.toFloat(),
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun VerticalCoverflowLandscapeMetadataPane(
    modifier: Modifier = Modifier,
    activePage: Int,
    totalCount: Int,
    activeItem: GameListItem?,
    actionItem: GameListItem?,
    systemTitle: String,
    isSearchActive: Boolean,
    compactHeight: Boolean,
    directPlayOnTap: Boolean,
    actionButtonFocusRequester: FocusRequester,
    coverFocusRequester: FocusRequester,
    coverReady: Boolean,
    topBarSearchFocusRequester: FocusRequester?,
    onStepGame: (Int) -> Unit,
    onPlay: (Game) -> Unit,
    onDetails: (Game) -> Unit,
) {
    val inputModeManager = LocalInputModeManager.current
    val buttonInteractionSource = remember { MutableInteractionSource() }
    var isButtonFocused by remember { mutableStateOf(false) }
    val isButtonActiveFocus = isButtonFocused && inputModeManager.inputMode != InputMode.Touch
    val buttonShape = CircleShape
    val buttonHeight = if (compactHeight) 40.dp else 44.dp
    val latestActionItem by rememberUpdatedState(actionItem)

    Column(
        modifier = modifier.padding(horizontal = 4.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        AnimatedContent(
            targetState = activePage to activeItem,
            contentKey = { it.second?.game?.id },
            transitionSpec = {
                val forward = targetState.first >= initialState.first
                val enterSign = if (forward) 1 else -1
                (
                    fadeIn(animationSpec = tween(180)) +
                        slideInVertically(animationSpec = tween(180)) { (it / 6) * enterSign }
                    )
                    .togetherWith(
                        fadeOut(animationSpec = tween(120)) +
                            slideOutVertically(animationSpec = tween(120)) { -(it / 8) * enterSign },
                    )
                    .using(SizeTransform(clip = false))
            },
            label = "vertical_coverflow_landscape_metadata",
        ) { (pageIndex, item) ->
            if (item != null) {
                val releaseYear =
                    remember(item.releaseDate) {
                        item.releaseDate?.let { COVERFLOW_YEAR_REGEX.find(it)?.value }
                    }
                val developer =
                    item.publisher?.trim()?.takeIf { it.isNotEmpty() }
                        ?: item.game.developer?.trim()?.takeIf { it.isNotEmpty() }
                val ratingScore = item.rating?.takeIf { it > 0f }
                val genreChips =
                    remember(item.genres) {
                        item.genres
                            ?.split(COVERFLOW_GENRE_SPLIT_REGEX)
                            ?.map { it.trim() }
                            ?.filter { it.isNotEmpty() }
                            ?.distinct()
                            ?.take(3)
                            .orEmpty()
                    }
                val gameSystem =
                    remember(item.game.systemId) {
                        runCatching { GameSystem.findById(item.game.systemId) }.getOrNull()
                    }
                val platformTitle = gameSystem?.let { stringResource(it.shortTitleResId) }
                val platformIconRes = gameSystem?.metaSystemID()?.imageResId

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(if (compactHeight) 6.dp else 10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "${pageIndex + 1} / $totalCount",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.80f),
                        )
                        if (platformTitle != null) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    if (platformIconRes != null) {
                                        Image(
                                            painter = painterResource(id = platformIconRes),
                                            contentDescription = null,
                                            colorFilter =
                                                ColorFilter.tint(
                                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.90f),
                                                ),
                                            modifier = Modifier.size(12.dp),
                                        )
                                    }
                                    Text(
                                        text = platformTitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.90f),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        if (isSearchActive) {
                            Text(
                                text = systemTitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Text(
                        text = item.game.displayName(),
                        style =
                            if (compactHeight) {
                                MaterialTheme.typography.titleLarge
                            } else {
                                MaterialTheme.typography.headlineSmall
                            },
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (releaseYear != null || ratingScore != null || developer != null) {
                        val metaStyle = MaterialTheme.typography.bodyMedium
                        val metaColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.76f)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (releaseYear != null) {
                                Text(text = releaseYear, style = metaStyle, color = metaColor, maxLines = 1)
                            }
                            if (releaseYear != null && (ratingScore != null || developer != null)) {
                                Text(text = "·", style = metaStyle, color = metaColor)
                            }
                            if (ratingScore != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Star,
                                        contentDescription = null,
                                        tint = Color(0xFFFFC107),
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = String.format(Locale.US, "%.1f", ratingScore),
                                        style = metaStyle,
                                        fontWeight = FontWeight.Medium,
                                        color = metaColor,
                                        maxLines = 1,
                                    )
                                }
                            }
                            if (ratingScore != null && developer != null) {
                                Text(text = "·", style = metaStyle, color = metaColor)
                            }
                            if (developer != null) {
                                Text(
                                    text = developer,
                                    style = metaStyle,
                                    color = metaColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                            }
                        }
                    }

                    if (genreChips.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            genreChips.forEach { genre ->
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                                ) {
                                    Text(
                                        text = genre,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (activeItem != null || actionItem != null) {
            Spacer(modifier = Modifier.height(if (compactHeight) 8.dp else 16.dp))

            Box(
                modifier =
                    Modifier.controllerSelectedGame(actionItem?.game).onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        val delta =
                            when (event.key) {
                                Key.DirectionUp -> -1
                                Key.DirectionDown -> 1
                                else -> 0
                            }
                        if (delta == 0) return@onPreviewKeyEvent false
                        onStepGame(delta)
                        true
                    },
            ) {
                if (directPlayOnTap) {
                    FilledTonalButton(
                        onClick = { latestActionItem?.game?.let(onDetails) },
                        interactionSource = buttonInteractionSource,
                        shape = buttonShape,
                        border =
                            if (isButtonActiveFocus) {
                                BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                            } else {
                                null
                            },
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                        modifier =
                            Modifier
                                .height(buttonHeight)
                                .focusRequester(actionButtonFocusRequester)
                                .focusProperties {
                                    left = if (coverReady) coverFocusRequester else FocusRequester.Default
                                    right = topBarSearchFocusRequester ?: FocusRequester.Default
                                }
                                .onFocusChanged { isButtonFocused = it.isFocused }
                                .lemuroidFocusPopOut(
                                    focusedScale = 1.06f,
                                    focusedElevation = 8.dp,
                                    borderWidth = 0.dp,
                                    shape = buttonShape,
                                    useHasFocus = false,
                                )
                                .lemuroidPressBounce(buttonInteractionSource, pressedScale = 0.96f),
                    ) {
                        GameDetailsButtonIcon(17.dp)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.home_continue_details),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                } else {
                    Button(
                        onClick = { latestActionItem?.game?.let(onPlay) },
                        interactionSource = buttonInteractionSource,
                        shape = buttonShape,
                        border =
                            if (isButtonActiveFocus) {
                                BorderStroke(2.5.dp, MaterialTheme.colorScheme.onSurface)
                            } else {
                                null
                            },
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 0.dp),
                        modifier =
                            Modifier
                                .height(buttonHeight)
                                .focusRequester(actionButtonFocusRequester)
                                .focusProperties {
                                    left = if (coverReady) coverFocusRequester else FocusRequester.Default
                                    right = topBarSearchFocusRequester ?: FocusRequester.Default
                                }
                                .onFocusChanged { isButtonFocused = it.isFocused }
                                .lemuroidFocusPopOut(
                                    focusedScale = 1.06f,
                                    focusedElevation = 10.dp,
                                    borderWidth = 0.dp,
                                    shape = buttonShape,
                                    useHasFocus = false,
                                )
                                .lemuroidPressBounce(buttonInteractionSource, pressedScale = 0.96f),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.game_details_play),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CoverflowMetadataFooter(
    activePage: Int,
    activeItem: GameListItem?,
    compactHeight: Boolean,
    orientation: CarouselOrientation = CarouselOrientation.HORIZONTAL,
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    AnimatedContent(
        targetState = activePage to activeItem,
        contentKey = { it.second?.game?.id },
        transitionSpec = {
            val forward = targetState.first >= initialState.first
            val enterSign = if (forward) 1 else -1
            when (orientation) {
                CarouselOrientation.HORIZONTAL -> {
                    val horizontalSign = if (isRtl) -enterSign else enterSign
                    (
                        fadeIn(animationSpec = tween(180)) +
                            slideInHorizontally(animationSpec = tween(180)) { (it / 6) * horizontalSign }
                        )
                        .togetherWith(
                            fadeOut(animationSpec = tween(120)) +
                                slideOutHorizontally(animationSpec = tween(120)) { -(it / 8) * horizontalSign },
                        )
                }
                CarouselOrientation.VERTICAL ->
                    (
                        fadeIn(animationSpec = tween(180)) +
                            slideInVertically(animationSpec = tween(180)) { (it / 6) * enterSign }
                        )
                        .togetherWith(
                            fadeOut(animationSpec = tween(120)) +
                                slideOutVertically(animationSpec = tween(120)) { -(it / 8) * enterSign },
                        )
            }
        },
        label = "coverflow_footer_metadata",
    ) { (_, item) ->
        if (item != null) {
            val releaseYear =
                remember(item.releaseDate) {
                    item.releaseDate?.let { COVERFLOW_YEAR_REGEX.find(it)?.value }
                }
            val developer =
                item.publisher?.trim()?.takeIf { it.isNotEmpty() }
                    ?: item.game.developer?.trim()?.takeIf { it.isNotEmpty() }
            val ratingScore = item.rating?.takeIf { it > 0f }
            val primaryGenre =
                remember(item.genres) {
                    item.genres
                        ?.split(COVERFLOW_GENRE_SPLIT_REGEX)
                        ?.map { it.trim() }
                        ?.firstOrNull { it.isNotEmpty() }
                }
            val gameSystem =
                remember(item.game.systemId) {
                    runCatching { GameSystem.findById(item.game.systemId) }.getOrNull()
                }
            val platformTitle = gameSystem?.let { stringResource(it.shortTitleResId) }
            val platformIconRes = gameSystem?.metaSystemID()?.imageResId

            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(
                            start = 24.dp,
                            end = 24.dp,
                            top = 4.dp,
                            bottom = if (compactHeight) 10.dp else 20.dp,
                        ),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = item.game.displayName(),
                    style =
                        if (compactHeight) {
                            MaterialTheme.typography.titleMedium
                        } else {
                            MaterialTheme.typography.titleLarge
                        },
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = if (compactHeight) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                if (releaseYear != null || ratingScore != null || developer != null) {
                    val metaStyle =
                        if (compactHeight) {
                            MaterialTheme.typography.bodySmall
                        } else {
                            MaterialTheme.typography.bodyMedium
                        }
                    val metaColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.74f)
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (releaseYear != null) {
                            Text(
                                text = releaseYear,
                                style = metaStyle,
                                color = metaColor,
                                maxLines = 1,
                            )
                        }
                        if (releaseYear != null && (ratingScore != null || developer != null)) {
                            Text(
                                text = "·",
                                style = metaStyle,
                                color = metaColor,
                            )
                        }
                        if (ratingScore != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Star,
                                    contentDescription = null,
                                    tint = Color(0xFFFFC107),
                                    modifier = Modifier.size(if (compactHeight) 13.dp else 15.dp),
                                )
                                Text(
                                    text = String.format(Locale.US, "%.1f", ratingScore),
                                    style = metaStyle,
                                    fontWeight = FontWeight.Medium,
                                    color = metaColor,
                                    maxLines = 1,
                                )
                            }
                        }
                        if (ratingScore != null && developer != null) {
                            Text(
                                text = "·",
                                style = metaStyle,
                                color = metaColor,
                            )
                        }
                        if (developer != null) {
                            Text(
                                text = developer,
                                style = metaStyle,
                                color = metaColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                    }
                }
                if (platformTitle != null || primaryGenre != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (platformTitle != null) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    if (platformIconRes != null) {
                                        Image(
                                            painter = painterResource(id = platformIconRes),
                                            contentDescription = null,
                                            colorFilter =
                                                ColorFilter.tint(
                                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.90f),
                                                ),
                                            modifier = Modifier.size(12.dp),
                                        )
                                    }
                                    Text(
                                        text = platformTitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.90f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        if (primaryGenre != null) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
                            ) {
                                Text(
                                    text = primaryGenre,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.90f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
