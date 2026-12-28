package com.swordfish.lemuroid.app.mobile.shared.controller

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.swordfish.lemuroid.app.mobile.feature.main.CarouselOrientation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

@OptIn(ExperimentalFoundationApi::class)
@Stable
class CarouselControllerState(
    initialPage: Int,
) {
    var targetPage by mutableIntStateOf(initialPage)
        internal set

    var pendingFocusToken by mutableIntStateOf(0)
        internal set

    var isProgrammaticScroll by mutableStateOf(false)
        internal set

    val targetFocusRequester = FocusRequester()

    internal var activeBucketIndexHint: Int? = null
    internal var scrollJob: Job? = null
    private var programmaticScrollGeneration: Long = 0L

    internal fun beginProgrammaticScroll(): Long {
        val generation = ++programmaticScrollGeneration
        isProgrammaticScroll = true
        return generation
    }

    internal fun endProgrammaticScroll(generation: Long) {
        if (programmaticScrollGeneration == generation) {
            isProgrammaticScroll = false
        }
    }

    internal fun isCurrentProgrammaticScroll(generation: Long): Boolean =
        programmaticScrollGeneration == generation

    fun itemFocusModifier(page: Int): Modifier =
        if (page == targetPage) {
            Modifier.focusRequester(targetFocusRequester)
        } else {
            Modifier
        }

    fun onPageFocused(page: Int) {
        if (!isProgrammaticScroll) {
            targetPage = page
        }
    }

    fun stepPage(
        pagerState: PagerState,
        scope: CoroutineScope,
        itemCount: Int,
        delta: Int,
        requestCoverFocus: Boolean = true,
    ): Boolean {
        val lastIndex = itemCount - 1
        if (lastIndex < 0 || delta == 0) return false
        val nextPage = (targetPage + delta).coerceIn(0, lastIndex)
        if (nextPage == targetPage) {
            if (requestCoverFocus) {
                pendingFocusToken += 1
            }
            return false
        }
        activeBucketIndexHint = null
        targetPage = nextPage
        scrollJob?.cancel()
        val scrollGen = beginProgrammaticScroll()
        scrollJob =
            scope.launch {
                try {
                    if (abs(pagerState.currentPage - nextPage) > 2) {
                        pagerState.scrollToPage(nextPage)
                    } else {
                        pagerState.animateScrollToPage(
                            page = nextPage,
                            animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
                        )
                    }
                } finally {
                    endProgrammaticScroll(scrollGen)
                }
                if (requestCoverFocus && isCurrentProgrammaticScroll(scrollGen)) {
                    pendingFocusToken += 1
                }
            }
        return true
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
fun <T> rememberCarouselControllerNavigation(
    pagerState: PagerState,
    items: List<T>,
    titleSelector: (T) -> String,
    orientation: CarouselOrientation = CarouselOrientation.HORIZONTAL,
    canLetterJump: () -> Boolean = { true },
    requiresNameSort: () -> Boolean = { false },
): CarouselControllerState {
    val controllerState = remember(pagerState) { CarouselControllerState(pagerState.currentPage) }
    val coordinator = LocalControllerNavigationState.current
    RegisterControllerScrollTarget(
        pagerState,
        isHorizontal = orientation == CarouselOrientation.HORIZONTAL,
    )
    val inputModeManager = LocalInputModeManager.current
    val scope = rememberCoroutineScope()
    val latestItems by rememberUpdatedState(items)
    val latestTitleSelector by rememberUpdatedState(titleSelector)
    val latestCanLetterJump by rememberUpdatedState(canLetterJump)
    val latestRequiresNameSort by rememberUpdatedState(requiresNameSort)

    LaunchedEffect(items.size) {
        controllerState.activeBucketIndexHint = null
        val maxIdx = (items.size - 1).coerceAtLeast(0)
        controllerState.targetPage = pagerState.currentPage.coerceIn(0, maxIdx)
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { Triple(pagerState.isScrollInProgress, pagerState.settledPage, controllerState.isProgrammaticScroll) }
            .collect { (scrolling, settledPage, programmatic) ->
                if (scrolling && !programmatic) {
                    controllerState.activeBucketIndexHint = null
                } else if (!scrolling && !programmatic) {
                    controllerState.targetPage = settledPage
                }
            }
    }

    var wasStickScrolling by remember { mutableStateOf(false) }
    val stickVelocity = coordinator?.rightStickNormalizedY ?: 0f
    LaunchedEffect(stickVelocity, pagerState) {
        if (abs(stickVelocity) > 0f) {
            wasStickScrolling = true
            controllerState.scrollJob?.cancel()
            return@LaunchedEffect
        }
        if (wasStickScrolling) {
            wasStickScrolling = false
            withFrameNanos { }
            val targetSnapPage = pagerState.currentPage
            controllerState.targetPage = targetSnapPage
            if (!controllerState.isProgrammaticScroll &&
                !pagerState.isScrollInProgress &&
                pagerState.currentPageOffsetFraction != 0f
            ) {
                val scrollGen = controllerState.beginProgrammaticScroll()
                try {
                    pagerState.animateScrollToPage(
                        page = targetSnapPage,
                        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                    )
                } finally {
                    controllerState.endProgrammaticScroll(scrollGen)
                }
            }
            controllerState.pendingFocusToken += 1
        }
    }

    LaunchedEffect(controllerState.pendingFocusToken) {
        if (controllerState.pendingFocusToken == 0) return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        if (controllerState.isProgrammaticScroll) return@LaunchedEffect
        coordinator?.markProgrammaticFocusJump()
        runCatching {
            inputModeManager.requestInputMode(InputMode.Keyboard)
            controllerState.targetFocusRequester.requestFocus()
        }
    }

    RegisterControllerLetterJumpHandler(enabled = items.isNotEmpty()) { direction ->
        val currentItems = latestItems
        if (currentItems.isEmpty()) {
            return@RegisterControllerLetterJumpHandler LetterJumpOutcome.Unavailable
        }
        if (!latestCanLetterJump()) {
            return@RegisterControllerLetterJumpHandler if (latestRequiresNameSort()) {
                LetterJumpOutcome.RequiresNameSort
            } else {
                LetterJumpOutcome.Unavailable
            }
        }

        val buckets = LibraryLetterIndexer.buildBuckets(currentItems, latestTitleSelector)
        val currentAnchorIndex = controllerState.targetPage.coerceIn(0, currentItems.lastIndex)
        val target =
            LibraryLetterIndexer.resolveJumpTarget(
                buckets = buckets,
                currentAnchorIndex = currentAnchorIndex,
                direction = direction,
                activeBucketIndexHint = controllerState.activeBucketIndexHint,
            ) ?: return@RegisterControllerLetterJumpHandler LetterJumpOutcome.Unavailable

        controllerState.activeBucketIndexHint = target.bucketIndex
        controllerState.scrollJob?.cancel()
        controllerState.targetPage = target.firstItemIndex
        val scrollGen = controllerState.beginProgrammaticScroll()
        try {
            pagerState.scrollToPage(target.firstItemIndex)
        } finally {
            controllerState.endProgrammaticScroll(scrollGen)
        }
        controllerState.pendingFocusToken += 1

        LetterJumpOutcome.Jumped(
            letter = target.letter,
            itemIndex = target.firstItemIndex,
            totalCount = currentItems.size,
        )
    }

    return controllerState
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.carouselDirectionalNavigation(
    pagerState: PagerState,
    controllerState: CarouselControllerState,
    itemCount: Int,
    orientation: CarouselOrientation = CarouselOrientation.HORIZONTAL,
): Modifier {
    val scope: CoroutineScope = rememberCoroutineScope()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val currentItemCount by rememberUpdatedState(itemCount)
    val currentOrientation by rememberUpdatedState(orientation)
    return this.onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        val delta =
            when (currentOrientation) {
                CarouselOrientation.HORIZONTAL ->
                    when (event.key) {
                        Key.DirectionLeft -> if (isRtl) 1 else -1
                        Key.DirectionRight -> if (isRtl) -1 else 1
                        else -> 0
                    }
                CarouselOrientation.VERTICAL ->
                    when (event.key) {
                        Key.DirectionUp -> -1
                        Key.DirectionDown -> 1
                        else -> 0
                    }
            }
        if (delta == 0) return@onPreviewKeyEvent false

        val lastIndex = currentItemCount - 1
        if (lastIndex < 0) return@onPreviewKeyEvent false

        val nextPage = (controllerState.targetPage + delta).coerceIn(0, lastIndex)
        if (nextPage == controllerState.targetPage) {
            if (currentOrientation == CarouselOrientation.VERTICAL && event.nativeKeyEvent.repeatCount == 0) {
                return@onPreviewKeyEvent false
            }
            controllerState.pendingFocusToken += 1
            return@onPreviewKeyEvent true
        }

        controllerState.stepPage(
            pagerState = pagerState,
            scope = scope,
            itemCount = currentItemCount,
            delta = delta,
            requestCoverFocus = true,
        )
        true
    }
}
