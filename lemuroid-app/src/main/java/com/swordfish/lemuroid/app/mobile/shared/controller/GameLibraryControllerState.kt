package com.swordfish.lemuroid.app.mobile.shared.controller

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import com.swordfish.lemuroid.app.mobile.feature.games.GameSortOrder
import com.swordfish.lemuroid.app.mobile.feature.games.OriginalCoverMasonryState
import com.swordfish.lemuroid.lib.library.db.dao.GameListItem

@Stable
class GameLibraryControllerState {
    var pendingFocusGameId by mutableStateOf<Int?>(null)
        internal set

    var pendingFocusToken by mutableIntStateOf(0)
        internal set

    val targetFocusRequester = FocusRequester()

    internal var activeBucketIndexHint: Int? = null
    internal var isProgrammaticJumpScrolling: Boolean = false

    fun itemFocusModifier(gameId: Int): Modifier =
        if (pendingFocusGameId == gameId) {
            Modifier.focusRequester(targetFocusRequester)
        } else {
            Modifier
        }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun rememberGameLibraryControllerNavigation(
    games: List<GameListItem>,
    sortOrder: GameSortOrder,
    isGridView: Boolean,
    useOriginalCoverGrid: Boolean,
    hasFilterRow: Boolean,
    listState: LazyListState,
    gridState: LazyGridState,
    masonryState: OriginalCoverMasonryState,
): GameLibraryControllerState {
    val controllerState = remember { GameLibraryControllerState() }
    val coordinator = LocalControllerNavigationState.current
    val inputModeManager = LocalInputModeManager.current
    val focusReturnState = LocalFocusReturnState.current

    val activeScrollTarget =
        when {
            games.isEmpty() -> null
            useOriginalCoverGrid -> masonryState.scrollableState
            isGridView -> gridState
            else -> listState
        }
    RegisterControllerScrollTarget(activeScrollTarget)

    val latestGames by rememberUpdatedState(games)
    val latestSortOrder by rememberUpdatedState(sortOrder)
    val latestIsGridView by rememberUpdatedState(isGridView)
    val latestUseOriginalCoverGrid by rememberUpdatedState(useOriginalCoverGrid)
    val latestHasFilterRow by rememberUpdatedState(hasFilterRow)

    LaunchedEffect(games, sortOrder, isGridView, useOriginalCoverGrid) {
        controllerState.activeBucketIndexHint = null
        controllerState.pendingFocusGameId = null
    }

    LaunchedEffect(activeScrollTarget) {
        if (activeScrollTarget == null) return@LaunchedEffect
        snapshotFlow { activeScrollTarget.isScrollInProgress }
            .collect { scrolling ->
                if (scrolling && !controllerState.isProgrammaticJumpScrolling) {
                    controllerState.activeBucketIndexHint = null
                }
            }
    }

    LaunchedEffect(controllerState.pendingFocusToken) {
        val targetId = controllerState.pendingFocusGameId ?: return@LaunchedEffect
        if (controllerState.pendingFocusToken == 0) return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        if (controllerState.pendingFocusGameId == targetId) {
            coordinator?.markProgrammaticFocusJump()
            focusReturnState?.forget()
            runCatching {
                inputModeManager.requestInputMode(InputMode.Keyboard)
                controllerState.targetFocusRequester.requestFocus()
            }
        }
    }

    RegisterControllerLetterJumpHandler(enabled = games.isNotEmpty()) { direction ->
        val currentGames = latestGames
        if (currentGames.isEmpty()) {
            return@RegisterControllerLetterJumpHandler LetterJumpOutcome.Unavailable
        }
        val activeSort = latestSortOrder
        if (activeSort != GameSortOrder.NAME_ASC && activeSort != GameSortOrder.NAME_DESC) {
            return@RegisterControllerLetterJumpHandler LetterJumpOutcome.RequiresNameSort
        }

        val buckets = LibraryLetterIndexer.buildBuckets(currentGames) { it.game.displayName() }
        val headerOffset = if (latestHasFilterRow) 1 else 0
        val useMasonry = latestUseOriginalCoverGrid
        val gridMode = latestIsGridView

        val currentAnchorIndex =
            when {
                useMasonry -> masonryState.firstVisibleItemIndex()
                gridMode -> (gridState.firstVisibleItemIndex - headerOffset).coerceAtLeast(0)
                else -> (listState.firstVisibleItemIndex - headerOffset).coerceAtLeast(0)
            }

        val target =
            LibraryLetterIndexer.resolveJumpTarget(
                buckets = buckets,
                currentAnchorIndex = currentAnchorIndex,
                direction = direction,
                activeBucketIndexHint = controllerState.activeBucketIndexHint,
            ) ?: return@RegisterControllerLetterJumpHandler LetterJumpOutcome.Unavailable

        controllerState.activeBucketIndexHint = target.bucketIndex

        val layoutIndex = target.firstItemIndex + headerOffset
        controllerState.isProgrammaticJumpScrolling = true
        try {
            when {
                useMasonry -> masonryState.scrollToItemIndex(target.firstItemIndex)
                gridMode -> gridState.scrollToItem(layoutIndex)
                else -> listState.scrollToItem(layoutIndex)
            }
        } finally {
            controllerState.isProgrammaticJumpScrolling = false
        }

        val targetGame = currentGames.getOrNull(target.firstItemIndex)?.game
        if (targetGame != null) {
            controllerState.pendingFocusGameId = targetGame.id
            controllerState.pendingFocusToken += 1
        }

        LetterJumpOutcome.Jumped(
            letter = target.letter,
            itemIndex = target.firstItemIndex,
            totalCount = currentGames.size,
        )
    }

    return controllerState
}
