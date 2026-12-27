package com.swordfish.lemuroid.app.mobile.feature.games

import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.layout.LazyLayout
import androidx.compose.foundation.lazy.layout.LazyLayoutItemProvider
import androidx.compose.foundation.overscroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.swordfish.lemuroid.app.mobile.shared.controller.LocalControllerNavigationState
import com.swordfish.lemuroid.app.shared.covers.GameIcons
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Stable
class OriginalCoverMasonryState(
    initialScrollOffset: Int = 0,
) {
    var scrollOffset by mutableIntStateOf(initialScrollOffset.coerceAtLeast(0))
        internal set
    private var maxScrollOffset: Int = 0
    private var fractionalRemainder = 0f
    private var itemTopsPx: IntArray = IntArray(0)
    private var itemHeightsPx: IntArray = IntArray(0)
    private var topPaddingPx: Int = 0

    val scrollableState =
        ScrollableState { delta ->
            val target = scrollOffset + delta + fractionalRemainder
            val clamped = target.coerceIn(0f, maxScrollOffset.toFloat())
            val rounded = clamped.roundToInt()
            val consumed =
                if (target != clamped) {
                    clamped - (scrollOffset + fractionalRemainder)
                } else {
                    delta
                }
            scrollOffset = rounded
            fractionalRemainder = clamped - rounded
            consumed
        }

    suspend fun scrollToTop() {
        scrollableState.scroll(MutatePriority.PreventUserInput) {
            scrollOffset = 0
            fractionalRemainder = 0f
        }
    }

    fun firstVisibleItemIndex(): Int {
        val tops = itemTopsPx
        val heights = itemHeightsPx
        if (tops.isEmpty() || heights.size != tops.size) return 0
        val threshold = scrollOffset + topPaddingPx
        for (i in tops.indices) {
            if (tops[i] + heights[i] > threshold) {
                return i
            }
        }
        return tops.lastIndex
    }

    suspend fun scrollToItemIndex(index: Int) {
        val tops = itemTopsPx
        if (index !in tops.indices) return
        val target = (tops[index] - topPaddingPx).coerceIn(0, maxScrollOffset)
        scrollableState.scroll(MutatePriority.PreventUserInput) {
            scrollOffset = target
            fractionalRemainder = 0f
        }
    }

    internal fun updateLayoutMetrics(
        itemTops: IntArray,
        itemHeights: IntArray,
        topPadding: Int,
    ) {
        itemTopsPx = itemTops
        itemHeightsPx = itemHeights
        topPaddingPx = topPadding
    }

    suspend fun animateScrollToOffset(targetOffset: Int) {
        val clamped = targetOffset.coerceIn(0, maxScrollOffset)
        val delta = (clamped - scrollOffset).toFloat()
        if (abs(delta) < 4f) return
        scrollableState.animateScrollBy(
            value = delta,
            animationSpec = tween(durationMillis = 180),
        )
    }

    internal fun updateMaxScrollOffset(newMaxScroll: Int) {
        val clampedMax = newMaxScroll.coerceAtLeast(0)
        if (maxScrollOffset != clampedMax) {
            maxScrollOffset = clampedMax
        }
        if (scrollOffset > clampedMax) {
            scrollOffset = clampedMax
            fractionalRemainder = 0f
        }
    }

    companion object {
        val Saver: Saver<OriginalCoverMasonryState, Int> =
            Saver(
                save = { it.scrollOffset },
                restore = { OriginalCoverMasonryState(it) },
            )
    }
}

@Composable
fun rememberOriginalCoverMasonryState(
    initialScrollOffset: Int = 0,
): OriginalCoverMasonryState =
    rememberSaveable(saver = OriginalCoverMasonryState.Saver) {
        OriginalCoverMasonryState(initialScrollOffset)
    }

private class MasonryLayoutPlan(
    val columns: Int,
    val columnWidthPx: Int,
    val headerHeightPx: Int,
    val itemColumns: IntArray,
    val itemTops: IntArray,
    val itemHeights: IntArray,
    val totalHeightPx: Int,
)

private fun computeMasonryPlan(
    aspectRatios: FloatArray,
    columns: Int,
    columnWidthPx: Int,
    verticalSpacingPx: Int,
    topPaddingPx: Int,
    bottomPaddingPx: Int,
    headerHeightPx: Int,
    titleHeightPx: Int,
): MasonryLayoutPlan {
    val itemCount = aspectRatios.size
    val gridStartY = topPaddingPx + if (headerHeightPx > 0) headerHeightPx + verticalSpacingPx else 0
    val itemColumns = IntArray(itemCount)
    val itemTops = IntArray(itemCount)
    val itemHeights = IntArray(itemCount)

    var heightSum = 0L
    for (i in 0 until itemCount) {
        val ratio = aspectRatios[i].coerceIn(CoverAspectRatioCache.MIN_RATIO, CoverAspectRatioCache.MAX_RATIO)
        val coverHeight = (columnWidthPx / ratio).roundToInt().coerceAtLeast(1)
        val cardHeight = coverHeight + titleHeightPx
        itemHeights[i] = cardHeight
        heightSum += cardHeight
    }

    val avgCardHeight =
        if (itemCount > 0) {
            (heightSum / itemCount).toInt().coerceAtLeast(1)
        } else {
            columnWidthPx
        }
    val colHeights = IntArray(columns)
    val bodyTolerancePx = (columnWidthPx * 0.22f).roundToInt()
    val tailStartIndex = (itemCount - columns).coerceAtLeast(0)
    val maxShiftTail = if (columns > 1) minOf(columns - 1, itemCount) else 0
    val shiftStartBase = itemCount - maxShiftTail
    val savedBeforeTail = Array(maxShiftTail) { IntArray(columns) }

    for (i in 0 until itemCount) {
        if (maxShiftTail > 0 && i >= shiftStartBase) {
            colHeights.copyInto(savedBeforeTail[i - shiftStartBase])
        }
        val h = itemHeights[i]
        val chosenCol =
            when {
                columns <= 1 -> 0
                i < columns -> i
                i < tailStartIndex -> {
                    var minH = colHeights[0]
                    for (c in 1 until columns) {
                        if (colHeights[c] < minH) {
                            minH = colHeights[c]
                        }
                    }
                    var selected = 0
                    for (c in 0 until columns) {
                        if (colHeights[c] <= minH + bodyTolerancePx) {
                            selected = c
                            break
                        }
                    }
                    selected
                }
                else -> {
                    var minH = colHeights[0]
                    for (c in 1 until columns) {
                        if (colHeights[c] < minH) {
                            minH = colHeights[c]
                        }
                    }
                    val tailTolerancePx = (0.55f * minOf(avgCardHeight, h)).roundToInt()
                    var selected = 0
                    for (c in 0 until columns) {
                        if (colHeights[c] <= minH + tailTolerancePx) {
                            selected = c
                            break
                        }
                    }
                    selected
                }
            }

        val colY =
            if (colHeights[chosenCol] == 0) {
                gridStartY
            } else {
                gridStartY + colHeights[chosenCol] + verticalSpacingPx
            }
        itemColumns[i] = chosenCol
        itemTops[i] = colY
        colHeights[chosenCol] = (colY - gridStartY) + h
    }

    if (maxShiftTail > 0) {
        fun leftHolePenalty(heights: IntArray): Long {
            var penalty = 0L
            for (left in 0 until columns) {
                for (right in left + 1 until columns) {
                    val diff = heights[right] - heights[left]
                    if (diff > 0) {
                        penalty += diff
                    }
                }
            }
            return penalty
        }

        fun maxHeightOf(heights: IntArray): Int {
            var m = heights[0]
            for (c in 1 until columns) {
                if (heights[c] > m) {
                    m = heights[c]
                }
            }
            return m
        }

        val baseMaxH = maxHeightOf(colHeights)
        val maxAllowedH = baseMaxH + (0.12f * avgCardHeight).roundToInt()
        var bestM = 0
        var bestScore = leftHolePenalty(colHeights)
        var bestHeights: IntArray? = null

        for (m in 1..maxShiftTail) {
            val candHeights = savedBeforeTail[maxShiftTail - m].copyOf()
            val startIdx = itemCount - m
            for (k in 0 until m) {
                val h = itemHeights[startIdx + k]
                val prev = candHeights[k]
                candHeights[k] = if (prev == 0) h else prev + verticalSpacingPx + h
            }
            val candMaxH = maxHeightOf(candHeights)
            if (candMaxH <= maxAllowedH) {
                val candScore = leftHolePenalty(candHeights) + (candMaxH - baseMaxH).toLong() * columns
                if (candScore < bestScore) {
                    bestScore = candScore
                    bestM = m
                    bestHeights = candHeights
                }
            }
        }

        if (bestM > 0 && bestHeights != null) {
            val startIdx = itemCount - bestM
            val workingHeights = savedBeforeTail[maxShiftTail - bestM].copyOf()
            for (k in 0 until bestM) {
                val idx = startIdx + k
                val colY =
                    if (workingHeights[k] == 0) {
                        gridStartY
                    } else {
                        gridStartY + workingHeights[k] + verticalSpacingPx
                    }
                itemColumns[idx] = k
                itemTops[idx] = colY
                workingHeights[k] = (colY - gridStartY) + itemHeights[idx]
            }
            bestHeights.copyInto(colHeights)
        }
    }

    var maxColHeight = 0
    for (c in 0 until columns) {
        if (colHeights[c] > maxColHeight) {
            maxColHeight = colHeights[c]
        }
    }
    val totalHeightPx = gridStartY + maxColHeight + bottomPaddingPx

    return MasonryLayoutPlan(
        columns = columns,
        columnWidthPx = columnWidthPx,
        headerHeightPx = headerHeightPx,
        itemColumns = itemColumns,
        itemTops = itemTops,
        itemHeights = itemHeights,
        totalHeightPx = totalHeightPx,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun <T> OriginalCoverMasonryGrid(
    items: List<T>,
    itemKey: (T) -> Any,
    itemAspectRatio: (T) -> Float,
    minCellSize: Dp,
    horizontalSpacing: Dp,
    verticalSpacing: Dp,
    contentPadding: PaddingValues,
    showTitle: Boolean,
    state: OriginalCoverMasonryState,
    modifier: Modifier = Modifier,
    fixedColumns: Int? = null,
    headerKey: Any? = null,
    headerContent: (@Composable () -> Unit)? = null,
    itemContent: @Composable (T) -> Unit,
) {
    val context = LocalContext.current
    LaunchedEffect(context) {
        withContext(Dispatchers.IO) {
            CoverAspectRatioCache.ensureLoaded(context)
        }
    }

    val cacheVersion = CoverAspectRatioCache.version
    val layoutDirection = LocalLayoutDirection.current
    val density = LocalDensity.current
    val overscrollEffect = ScrollableDefaults.overscrollEffect()
    val reverseDirection = ScrollableDefaults.reverseDirection(layoutDirection, Orientation.Vertical, false)

    val titleStyle = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium)
    val textMeasurer = rememberTextMeasurer()
    val titleHeightPx =
        remember(showTitle, titleStyle, density) {
            if (showTitle) {
                val measured = textMeasurer.measure(text = "Ag\nAg", style = titleStyle, maxLines = 2)
                measured.size.height + with(density) { 12.dp.roundToPx() }
            } else {
                0
            }
        }

    val hasHeader = headerContent != null
    val headerOffset = if (hasHeader) 1 else 0
    val latestItems by rememberUpdatedState(items)
    val latestItemKey by rememberUpdatedState(itemKey)
    val latestHeaderContent by rememberUpdatedState(headerContent)
    val latestItemContent by rememberUpdatedState(itemContent)
    val coroutineScope = rememberCoroutineScope()
    val inputModeManager = LocalInputModeManager.current
    val controllerCoordinator = LocalControllerNavigationState.current
    val focusScrollJobHolder = remember { arrayOfNulls<Job>(1) }
    val viewportMetricsHolder = remember { IntArray(3) }

    val planHolder = remember { arrayOfNulls<MasonryLayoutPlan>(1) }
    val planSignatureHolder = remember { arrayOfNulls<Any>(1) }
    val headerHeightHolder = remember { IntArray(1) }

    val itemProvider =
        remember(hasHeader, headerKey) {
            object : LazyLayoutItemProvider {
                override val itemCount: Int
                    get() = latestItems.size + headerOffset

                override fun getKey(index: Int): Any =
                    if (hasHeader && index == 0) {
                        headerKey ?: "masonry_header"
                    } else {
                        latestItemKey(latestItems[index - headerOffset])
                    }

                override fun getContentType(index: Int): Any =
                    if (hasHeader && index == 0) {
                        "masonry_header"
                    } else {
                        "masonry_game_card"
                    }

                override fun getIndex(key: Any): Int {
                    if (hasHeader && key == (headerKey ?: "masonry_header")) {
                        return 0
                    }
                    val list = latestItems
                    for (i in list.indices) {
                        if (latestItemKey(list[i]) == key) {
                            return i + headerOffset
                        }
                    }
                    return -1
                }

                @Composable
                override fun Item(index: Int, key: Any) {
                    if (hasHeader && index == 0) {
                        var wasFocused by remember(key) { mutableStateOf(false) }
                        Box(
                            modifier =
                                Modifier.onFocusChanged { focusState ->
                                    val isFocusedNow = focusState.hasFocus
                                    if (isFocusedNow && !wasFocused && inputModeManager.inputMode != InputMode.Touch) {
                                        focusScrollJobHolder[0]?.cancel()
                                        focusScrollJobHolder[0] =
                                            coroutineScope.launch {
                                                withFrameNanos { }
                                                withFrameNanos { }
                                                state.animateScrollToOffset(0)
                                            }
                                    }
                                    wasFocused = isFocusedNow
                                },
                        ) {
                            latestHeaderContent?.invoke()
                        }
                    } else {
                        val itemIndex = index - headerOffset
                        if (itemIndex in latestItems.indices) {
                            var wasFocused by remember(key) { mutableStateOf(false) }
                            val isActiveFocus = wasFocused && inputModeManager.inputMode != InputMode.Touch
                            Box(
                                modifier =
                                    Modifier
                                        .zIndex(if (isActiveFocus) 1f else 0f)
                                        .onFocusChanged { focusState ->
                                        val isFocusedNow = focusState.hasFocus
                                        if (isFocusedNow &&
                                            !wasFocused &&
                                            inputModeManager.inputMode != InputMode.Touch &&
                                            controllerCoordinator?.shouldSuppressFocusCentering() != true
                                        ) {
                                            focusScrollJobHolder[0]?.cancel()
                                            focusScrollJobHolder[0] =
                                                coroutineScope.launch {
                                                    withFrameNanos { }
                                                    withFrameNanos { }
                                                    val plan = planHolder[0]
                                                    val viewportHeight = viewportMetricsHolder[0]
                                                    val topPad = viewportMetricsHolder[1]
                                                    val bottomPad = viewportMetricsHolder[2]
                                                    if (plan != null &&
                                                        viewportHeight > 0 &&
                                                        itemIndex in plan.itemTops.indices
                                                    ) {
                                                        val itemTop = plan.itemTops[itemIndex]
                                                        val itemHeight = plan.itemHeights[itemIndex]
                                                        val usableHeight = (viewportHeight - topPad - bottomPad).coerceAtLeast(1)
                                                        val targetScroll =
                                                            if (itemHeight >= usableHeight) {
                                                                itemTop - topPad
                                                            } else {
                                                                itemTop + itemHeight / 2 - (topPad + usableHeight / 2)
                                                            }
                                                        state.animateScrollToOffset(targetScroll)
                                                    }
                                                }
                                        }
                                        wasFocused = isFocusedNow
                                    },
                            ) {
                                latestItemContent(latestItems[itemIndex])
                            }
                        }
                    }
                }
            }
        }

    val aspectRatios =
        remember(items, cacheVersion, GameIcons.missingIconVersion) {
            FloatArray(items.size) { index ->
                itemAspectRatio(items[index])
            }
        }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .clipToBounds()
                .overscroll(overscrollEffect)
                .scrollable(
                    state = state.scrollableState,
                    orientation = Orientation.Vertical,
                    reverseDirection = reverseDirection,
                    flingBehavior = ScrollableDefaults.flingBehavior(),
                    overscrollEffect = overscrollEffect,
                ),
    ) {
        LazyLayout(
            itemProvider = { itemProvider },
            modifier = Modifier.fillMaxSize(),
        ) { constraints ->
            val widthPx = constraints.maxWidth.coerceAtLeast(1)
            val heightPx = constraints.maxHeight.coerceAtLeast(1)
            val startPadPx = contentPadding.calculateStartPadding(layoutDirection).roundToPx()
            val endPadPx = contentPadding.calculateEndPadding(layoutDirection).roundToPx()
            val topPadPx = contentPadding.calculateTopPadding().roundToPx()
            val bottomPadPx = contentPadding.calculateBottomPadding().roundToPx()
            viewportMetricsHolder[0] = heightPx
            viewportMetricsHolder[1] = topPadPx
            viewportMetricsHolder[2] = bottomPadPx
            val hSpacingPx = horizontalSpacing.roundToPx()
            val vSpacingPx = verticalSpacing.roundToPx()
            val minCellPx = minCellSize.roundToPx().coerceAtLeast(1)

            val contentWidthPx = (widthPx - startPadPx - endPadPx).coerceAtLeast(1)
            val columns =
                fixedColumns?.coerceAtLeast(1)
                    ?: maxOf((contentWidthPx + hSpacingPx) / (minCellPx + hSpacingPx), 1)
            val totalSpacingPx = hSpacingPx * (columns - 1)
            val columnWidthPx = ((contentWidthPx - totalSpacingPx) / columns).coerceAtLeast(1)

            val previousHeaderHeight = headerHeightHolder[0]
            val estimatedScroll = state.scrollOffset
            val viewportBuffer = heightPx / 4
            val needsHeaderMeasure =
                hasHeader &&
                    (previousHeaderHeight == 0 || (topPadPx + previousHeaderHeight) >= (estimatedScroll - viewportBuffer))
            val headerPlaceables =
                if (needsHeaderMeasure) {
                    measure(
                        index = 0,
                        constraints = Constraints(minWidth = contentWidthPx, maxWidth = contentWidthPx),
                    )
                } else {
                    emptyList()
                }
            val headerHeightPx =
                if (!hasHeader) {
                    headerHeightHolder[0] = 0
                    0
                } else if (needsHeaderMeasure) {
                    val measured = headerPlaceables.maxOfOrNull { it.height } ?: 0
                    headerHeightHolder[0] = measured
                    measured
                } else {
                    previousHeaderHeight
                }

            val signature =
                listOf(
                    aspectRatios,
                    columns,
                    columnWidthPx,
                    vSpacingPx,
                    topPadPx,
                    bottomPadPx,
                    headerHeightPx,
                    titleHeightPx,
                )
            val plan =
                if (planSignatureHolder[0] == signature && planHolder[0] != null) {
                    planHolder[0]!!
                } else {
                    val computed =
                        computeMasonryPlan(
                            aspectRatios = aspectRatios,
                            columns = columns,
                            columnWidthPx = columnWidthPx,
                            verticalSpacingPx = vSpacingPx,
                            topPaddingPx = topPadPx,
                            bottomPaddingPx = bottomPadPx,
                            headerHeightPx = headerHeightPx,
                            titleHeightPx = titleHeightPx,
                        )
                    planSignatureHolder[0] = signature
                    planHolder[0] = computed
                    computed
                }

            val maxScroll = (plan.totalHeightPx - heightPx).coerceAtLeast(0)
            state.updateLayoutMetrics(plan.itemTops, plan.itemHeights, topPadPx)
            state.updateMaxScrollOffset(maxScroll)
            val currentScroll = state.scrollOffset.coerceIn(0, maxScroll)

            val viewportTop = currentScroll - viewportBuffer
            val viewportBottom = currentScroll + heightPx + viewportBuffer

            val measuredCards = ArrayList<Triple<Int, Int, androidx.compose.ui.layout.Placeable>>(32)
            val itemCount = plan.itemTops.size
            for (i in 0 until itemCount) {
                val top = plan.itemTops[i]
                val bottom = top + plan.itemHeights[i]
                if (bottom >= viewportTop && top <= viewportBottom) {
                    val col = plan.itemColumns[i]
                    val x = startPadPx + col * (columnWidthPx + hSpacingPx)
                    val y = top - currentScroll
                    val placeables =
                        measure(
                            index = i + headerOffset,
                            constraints = Constraints.fixedWidth(columnWidthPx),
                        )
                    for (placeable in placeables) {
                        measuredCards.add(Triple(x, y, placeable))
                    }
                }
            }

            val showHeader =
                hasHeader &&
                    headerPlaceables.isNotEmpty() &&
                    (topPadPx + headerHeightPx) >= viewportTop &&
                    topPadPx <= viewportBottom

            layout(widthPx, heightPx) {
                if (showHeader) {
                    val headerY = topPadPx - currentScroll
                    for (placeable in headerPlaceables) {
                        placeable.placeRelative(startPadPx, headerY)
                    }
                }
                for (entry in measuredCards) {
                    entry.third.placeRelative(entry.first, entry.second)
                }
            }
        }
    }
}
