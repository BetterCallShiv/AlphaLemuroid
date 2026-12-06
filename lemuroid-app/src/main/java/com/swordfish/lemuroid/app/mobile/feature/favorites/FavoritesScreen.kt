package com.swordfish.lemuroid.app.mobile.feature.favorites

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.games.GameGridCard
import com.swordfish.lemuroid.app.mobile.feature.games.GameSortOrder
import com.swordfish.lemuroid.app.mobile.feature.main.LocalMainLayoutConfig
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidEmptyView
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidGameListRow
import com.swordfish.lemuroid.lib.library.db.entity.Game

private val GENRE_SPLIT_REGEX = Regex("[,|/•]")

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FavoritesScreen(
    modifier: Modifier = Modifier,
    viewModel: FavoritesViewModel,
    searchQuery: String = "",
    sortOrder: GameSortOrder = GameSortOrder.NAME_ASC,
    isGridView: Boolean = true,
    showQuickPlayButton: Boolean = false,
    onGameClick: (Game) -> Unit,
    onGameQuickPlay: ((Game) -> Unit)? = null,
    onGameLongClick: (Game) -> Unit,
    onGameFavoriteToggle: (Game, Boolean) -> Unit,
) {
    LaunchedEffect(searchQuery) {
        viewModel.setSearchQuery(searchQuery)
    }

    LaunchedEffect(sortOrder) {
        viewModel.setSortOrder(sortOrder)
    }

    val allFavorites by viewModel.favorites.collectAsState()
    var selectedGenres by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedTopStaff by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val hasTopStaffFavorites = remember(allFavorites) { allFavorites.any { it.isTopStaff } }

    val availableGenres = remember(allFavorites) {
        allFavorites
            .flatMap { item ->
                item.genres.orEmpty()
                    .split(GENRE_SPLIT_REGEX)
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
            }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
    }

    val filteredGames = remember(allFavorites, selectedGenres, selectedTopStaff) {
        if (selectedGenres.isEmpty() && !selectedTopStaff) {
            allFavorites
        } else {
            val requiredLower = selectedGenres.map { it.lowercase() }
            allFavorites.filter { item ->
                val matchesGenres = if (requiredLower.isEmpty()) {
                    true
                } else {
                    val itemGenres = item.genres.orEmpty()
                        .split(GENRE_SPLIT_REGEX)
                        .map { it.trim().lowercase() }
                        .filter { it.isNotBlank() }
                        .toSet()
                    requiredLower.all { req -> itemGenres.contains(req) }
                }
                matchesGenres && (!selectedTopStaff || item.isTopStaff)
            }
        }
    }

    var lastAppliedFilter by remember { mutableStateOf(listOf<Any?>(sortOrder, selectedGenres, searchQuery, selectedTopStaff)) }
    var pendingScrollOldIds by remember { mutableStateOf<List<Int>?>(null) }

    LaunchedEffect(sortOrder, selectedGenres, searchQuery, selectedTopStaff) {
        val current = listOf<Any?>(sortOrder, selectedGenres, searchQuery, selectedTopStaff)
        if (current != lastAppliedFilter) {
            lastAppliedFilter = current
            pendingScrollOldIds = filteredGames.map { it.game.id }
        }
    }

    LaunchedEffect(filteredGames, pendingScrollOldIds, isGridView) {
        val oldIds = pendingScrollOldIds ?: return@LaunchedEffect
        val currentIds = filteredGames.map { it.game.id }
        if (currentIds != oldIds) {
            if (isGridView) gridState.scrollToItem(0) else listState.scrollToItem(0)
            pendingScrollOldIds = null
        } else {
            kotlinx.coroutines.delay(120)
            if (pendingScrollOldIds != null) {
                if (isGridView) gridState.scrollToItem(0) else listState.scrollToItem(0)
                pendingScrollOldIds = null
            }
        }
    }

    if (allFavorites.isEmpty()) {
        LemuroidEmptyView(modifier = modifier)
        return
    }

    val layoutConfig = LocalMainLayoutConfig.current
    val hasFilterRow = availableGenres.isNotEmpty() || hasTopStaffFavorites || selectedTopStaff

    if (filteredGames.isEmpty()) {
        Column(modifier = modifier.fillMaxSize()) {
            if (hasFilterRow) {
                FavoritesFilterChipsRow(
                    horizontalPadding = 12.dp,
                    availableGenres = availableGenres,
                    hasTopStaffFavorites = hasTopStaffFavorites,
                    selectedGenres = selectedGenres,
                    onSelectedGenresChange = { selectedGenres = it },
                    selectedTopStaff = selectedTopStaff,
                    onSelectedTopStaffChange = { selectedTopStaff = it },
                )
            }
            LemuroidEmptyView(modifier = Modifier.weight(1f))
        }
    } else if (isGridView) {
        val gridPad = if (layoutConfig.compactSpacing) 8.dp else 12.dp
        val gridSpacing = if (layoutConfig.compactSpacing) 8.dp else 10.dp
        val minCellSize =
            when {
                layoutConfig.compactCoverOnlyGrid && layoutConfig.isLandscape -> 124.dp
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

        LazyVerticalGrid(
            state = gridState,
            modifier = modifier.fillMaxSize(),
            contentPadding =
                PaddingValues(
                    start = gridPad,
                    top = if (hasFilterRow) 0.dp else gridPad,
                    end = gridPad,
                    bottom = gridPad,
                ),
            columns = GridCells.Adaptive(minCellSize),
            horizontalArrangement = Arrangement.spacedBy(gridSpacing),
            verticalArrangement = Arrangement.spacedBy(gridSpacing),
        ) {
            if (hasFilterRow) {
                item(
                    key = "favorites_filter_row",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "filter_row",
                ) {
                    FavoritesFilterChipsRow(
                        horizontalPadding = 0.dp,
                        availableGenres = availableGenres,
                        hasTopStaffFavorites = hasTopStaffFavorites,
                        selectedGenres = selectedGenres,
                        onSelectedGenresChange = { selectedGenres = it },
                        selectedTopStaff = selectedTopStaff,
                        onSelectedTopStaffChange = { selectedTopStaff = it },
                    )
                }
            }
            gridItems(
                items = filteredGames,
                key = { it.game.id },
                contentType = { "favorite_grid_card" },
            ) { item ->
                val game = item.game
                GameGridCard(
                    modifier = Modifier.animateItem(),
                    game = game,
                    rating = item.rating,
                    showTitle = showCardTitle,
                    coverAspectRatio = coverAspect,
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
    } else {
        LazyColumn(
            state = listState,
            modifier = modifier.fillMaxSize(),
        ) {
            if (hasFilterRow) {
                item(
                    key = "favorites_filter_row",
                    contentType = "filter_row",
                ) {
                    FavoritesFilterChipsRow(
                        horizontalPadding = 12.dp,
                        availableGenres = availableGenres,
                        hasTopStaffFavorites = hasTopStaffFavorites,
                        selectedGenres = selectedGenres,
                        onSelectedGenresChange = { selectedGenres = it },
                        selectedTopStaff = selectedTopStaff,
                        onSelectedTopStaffChange = { selectedTopStaff = it },
                    )
                }
            }
            items(
                items = filteredGames,
                key = { it.game.id },
                contentType = { "favorite_list_row" },
            ) { item ->
                val game = item.game
                LemuroidGameListRow(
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
private fun FavoritesFilterChipsRow(
    horizontalPadding: Dp,
    availableGenres: List<String>,
    hasTopStaffFavorites: Boolean,
    selectedGenres: Set<String>,
    onSelectedGenresChange: (Set<String>) -> Unit,
    selectedTopStaff: Boolean,
    onSelectedTopStaffChange: (Boolean) -> Unit,
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "fav_genre_all") {
            FilterChip(
                selected = selectedGenres.isEmpty() && !selectedTopStaff,
                onClick = {
                    onSelectedGenresChange(emptySet())
                    onSelectedTopStaffChange(false)
                },
                label = { Text(text = stringResource(id = R.string.filter_genre_all)) },
            )
        }
        if (hasTopStaffFavorites || selectedTopStaff) {
            item(key = "fav_top_staff") {
                FilterChip(
                    selected = selectedTopStaff,
                    onClick = { onSelectedTopStaffChange(!selectedTopStaff) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.WorkspacePremium,
                            contentDescription = null,
                            tint = Color(0xFFFFB300),
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = { Text(text = stringResource(id = R.string.game_details_best_by_staff)) },
                )
            }
        }
        items(
            items = availableGenres,
            key = { "fav_genre_$it" },
        ) { genre ->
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
                    onSelectedGenresChange(updated)
                },
                label = { Text(text = genre) },
            )
        }
    }
}
