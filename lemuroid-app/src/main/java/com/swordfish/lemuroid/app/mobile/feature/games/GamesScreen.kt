package com.swordfish.lemuroid.app.mobile.feature.games

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Scale
import com.google.accompanist.drawablepainter.rememberDrawablePainter
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.main.LocalMainLayoutConfig
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.GameQuickPlayBadge
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidEmptyView
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidGameListRow
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LocalGameLaunchTransition
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.centerFocusedItemInGrid
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.lemuroidFocusPopOut
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.lemuroidPressBounce
import com.swordfish.lemuroid.app.mobile.shared.controller.rememberGameLibraryControllerNavigation
import com.swordfish.lemuroid.app.shared.covers.CoverUtils
import com.swordfish.lemuroid.lib.library.db.entity.Game
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

internal object CoverAspectRatioCache {
    const val MIN_RATIO = 0.45f
    const val MAX_RATIO = 2.0f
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
            OriginalCoverMasonryGrid(
                items = games,
                itemKey = { it.game.id },
                itemAspectRatio = { item ->
                    CoverAspectRatioCache.resolveAspectRatio(
                        item.game.displayCoverUrl(),
                        item.game.systemId,
                    )
                },
                minCellSize = minCellSize,
                horizontalSpacing = gridSpacing,
                verticalSpacing = gridVerticalSpacing,
                contentPadding = gridContentPadding,
                showTitle = showCardTitle,
                state = masonryState,
                modifier = modifier.fillMaxSize(),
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
                modifier = modifier.fillMaxSize(),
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
            modifier = modifier.fillMaxSize(),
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
    val fallbackDrawable = remember(game.id, game.title, game.customName) { CoverUtils.getFallbackDrawable(game) }
    val fallbackPainter = rememberDrawablePainter(fallbackDrawable)
    val cacheVersion = if (originalCoverAspectRatio) CoverAspectRatioCache.version else 0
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
        if (originalCoverAspectRatio) {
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
        remember(coverUrl, originalCoverAspectRatio) {
            ImageRequest.Builder(context)
                .data(coverUrl)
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

    ElevatedCard(
        modifier =
            modifier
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
                AsyncImage(
                    model = imageRequest,
                    contentDescription = game.displayName(),
                    modifier = Modifier.fillMaxSize(),
                    fallback = fallbackPainter,
                    error = fallbackPainter,
                    contentScale =
                        if (!originalCoverAspectRatio || effectiveUseMatchedCrop) {
                            ContentScale.Crop
                        } else {
                            ContentScale.Fit
                        },
                    onSuccess =
                        if (originalCoverAspectRatio) {
                            { state ->
                                val drawable = state.result.drawable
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
                        } else {
                            null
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
