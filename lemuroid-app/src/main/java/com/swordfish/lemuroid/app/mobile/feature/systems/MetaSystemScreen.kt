package com.swordfish.lemuroid.app.mobile.feature.systems

import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavController
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.games.GamesViewModel
import com.swordfish.lemuroid.app.mobile.feature.main.CarouselOrientation
import com.swordfish.lemuroid.app.mobile.feature.main.LocalMainLayoutConfig
import com.swordfish.lemuroid.app.mobile.feature.main.PlatformLayoutMode
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAllSystemsCard
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAllSystemsImage
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidEmptyView
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidSystemCard
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidSystemImage
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LocalAmoledSystemTray
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.centerFocusedItemInGrid
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.lemuroidFocusPopOut
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.lemuroidPressBounce
import com.swordfish.lemuroid.app.mobile.shared.controller.RegisterControllerScrollTarget
import com.swordfish.lemuroid.app.mobile.shared.controller.carouselDirectionalNavigation
import com.swordfish.lemuroid.app.mobile.shared.controller.rememberCarouselControllerNavigation
import com.swordfish.lemuroid.lib.R as LibR
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

@Composable
fun MetaSystemsScreen(
    modifier: Modifier = Modifier,
    navController: NavController,
    viewModel: MetaSystemsViewModel,
    layoutMode: PlatformLayoutMode = PlatformLayoutMode.GRID,
    contentPadding: PaddingValues = PaddingValues(),
) {
    val metaSystems = viewModel.availableMetaSystems.collectAsState(emptyList())
    MetaSystemsScreen(
        modifier = modifier,
        metaSystems = metaSystems.value,
        layoutMode = layoutMode,
        initialCenteredKey = viewModel.lastCenteredKey,
        onCenteredKeyChanged = { viewModel.lastCenteredKey = it },
        contentPadding = contentPadding,
        onItemClicked = { item ->
            viewModel.lastCenteredKey = item.key
            if (navController.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) {
                val routeId =
                    when (item) {
                        is MetaSystemGridItem.AllSystems -> GamesViewModel.ALL_SYSTEMS_ID
                        is MetaSystemGridItem.SingleSystem -> item.info.metaSystem.name
                    }
                navController.navigate("systems/$routeId") {
                    launchSingleTop = true
                }
            }
        },
    )
}

@Composable
private fun MetaSystemsScreen(
    modifier: Modifier = Modifier,
    metaSystems: List<MetaSystemGridItem>,
    layoutMode: PlatformLayoutMode,
    initialCenteredKey: String?,
    onCenteredKeyChanged: (String) -> Unit,
    contentPadding: PaddingValues,
    onItemClicked: (MetaSystemGridItem) -> Unit,
) {
    if (metaSystems.isEmpty()) {
        LemuroidEmptyView(modifier = modifier.padding(contentPadding))
        return
    }

    val orientation = layoutMode.carouselOrientation
    if (orientation != null) {
        key(orientation) {
            SystemsCarouselShowcase(
                modifier = modifier,
                orientation = orientation,
                metaSystems = metaSystems,
                initialKey = initialCenteredKey,
                contentPadding = contentPadding,
                onCenteredKeyChanged = onCenteredKeyChanged,
                onItemClicked = onItemClicked,
            )
        }
        return
    }

    val layoutConfig = LocalMainLayoutConfig.current
    val gridPad = if (layoutConfig.compactSpacing) 10.dp else 16.dp
    val minCellSize = if (layoutConfig.compactSpacing) 132.dp else 144.dp

    val gridState = rememberLazyGridState()
    RegisterControllerScrollTarget(gridState)
    LazyVerticalGrid(
        state = gridState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(gridPad),
        columns = GridCells.Adaptive(minCellSize),
        horizontalArrangement = Arrangement.spacedBy(gridPad),
        verticalArrangement = Arrangement.spacedBy(gridPad),
    ) {
        items(metaSystems, key = { it.key }) { item ->
            when (item) {
                is MetaSystemGridItem.AllSystems ->
                    LemuroidAllSystemsCard(
                        modifier = Modifier.animateItem().centerFocusedItemInGrid(gridState, item.key),
                        totalCount = item.totalCount,
                        onClick = { onItemClicked(item) },
                    )

                is MetaSystemGridItem.SingleSystem ->
                    LemuroidSystemCard(
                        modifier = Modifier.animateItem().centerFocusedItemInGrid(gridState, item.key),
                        system = item.info,
                        onClick = { onItemClicked(item) },
                    )
            }
        }
    }
}

@Composable
private fun SystemsCarouselShowcase(
    modifier: Modifier = Modifier,
    orientation: CarouselOrientation,
    metaSystems: List<MetaSystemGridItem>,
    initialKey: String?,
    contentPadding: PaddingValues,
    onCenteredKeyChanged: (String) -> Unit,
    onItemClicked: (MetaSystemGridItem) -> Unit,
) {
    val context = LocalContext.current
    val layoutConfig = LocalMainLayoutConfig.current
    val amoledSystemTray = LocalAmoledSystemTray.current
    val scope = rememberCoroutineScope()

    var hasEntered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        hasEntered = true
    }
    val entranceProgress by animateFloatAsState(
        targetValue = if (hasEntered) 1f else 0f,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "systems_carousel_entrance",
    )

    val idleTransition = rememberInfiniteTransition(label = "systems_carousel_idle")
    val idleFloatOffset by idleTransition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec =
            infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = EaseInOutSine),
                repeatMode = RepeatMode.Reverse,
            ),
        label = "systems_carousel_float",
    )
    val idleBreathScale by idleTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.03f,
        animationSpec =
            infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = EaseInOutSine),
                repeatMode = RepeatMode.Reverse,
            ),
        label = "systems_carousel_breath",
    )

    val initialPage =
        remember(metaSystems, initialKey) {
            val matchedIndex = initialKey?.let { key -> metaSystems.indexOfFirst { it.key == key } } ?: -1
            if (matchedIndex >= 0) matchedIndex else 0
        }
    val pagerState =
        rememberPagerState(
            initialPage = initialPage,
            pageCount = { metaSystems.size },
        )
    val carouselController =
        rememberCarouselControllerNavigation(
            pagerState = pagerState,
            items = metaSystems,
            orientation = orientation,
            titleSelector = { item ->
                when (item) {
                    is MetaSystemGridItem.AllSystems -> context.getString(R.string.system_all_title)
                    is MetaSystemGridItem.SingleSystem -> item.info.getName(context)
                }
            },
        )
    var centerItemReady by remember { mutableStateOf(false) }

    LaunchedEffect(metaSystems.size) {
        if (metaSystems.isNotEmpty() && pagerState.currentPage >= metaSystems.size) {
            pagerState.scrollToPage(metaSystems.lastIndex)
        }
    }

    LaunchedEffect(pagerState.settledPage, metaSystems) {
        metaSystems.getOrNull(pagerState.settledPage)?.key?.let(onCenteredKeyChanged)
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize().padding(contentPadding),
        contentAlignment = Alignment.Center,
    ) {
        val isWideViewport = maxWidth >= 520.dp
        val isLandscapeViewport = maxWidth > maxHeight
        val isCrampedHeight = maxHeight < 260.dp
        val shortEdge = minOf(maxWidth, maxHeight)

        if (orientation == CarouselOrientation.HORIZONTAL) {
            val pageWidth =
                if (isWideViewport) {
                    (maxWidth / 3f).coerceIn(176.dp, 380.dp)
                } else {
                    (maxWidth * 0.54f).coerceIn(156.dp, 240.dp)
                }
            val sidePadding = ((maxWidth - pageWidth) / 2f).coerceAtLeast(0.dp)
            val iconSize = (shortEdge * 0.42f).coerceIn(76.dp, 188.dp)
            val watermarkSize = (shortEdge * 0.72f).coerceIn(136.dp, 320.dp)

            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = entranceProgress
                            val entranceScale = lerp(0.94f, 1.0f, entranceProgress)
                            scaleX = entranceScale
                            scaleY = entranceScale
                        },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                @OptIn(ExperimentalComposeUiApi::class)
                HorizontalPager(
                    state = pagerState,
                    pageSize = PageSize.Fixed(pageWidth),
                    contentPadding = PaddingValues(horizontal = sidePadding),
                    beyondViewportPageCount = 2,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .carouselDirectionalNavigation(
                                pagerState = pagerState,
                                controllerState = carouselController,
                                itemCount = metaSystems.size,
                                orientation = CarouselOrientation.HORIZONTAL,
                            )
                            .focusProperties {
                                enter = {
                                    if (centerItemReady) carouselController.targetFocusRequester else FocusRequester.Default
                                }
                            }.focusGroup(),
                ) { page ->
                    val item = metaSystems[page]
                    if (page == carouselController.targetPage) {
                        DisposableEffect(page) {
                            centerItemReady = true
                            onDispose { centerItemReady = false }
                        }
                    }
                    val signedOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                    val pageOffset = signedOffset.absoluteValue
                    val centerFactor = (1f - pageOffset).coerceIn(0f, 1f)
                    val easedCenter = FastOutSlowInEasing.transform(centerFactor)
                    val edgeFade = 1f - ((pageOffset - 1f) / 0.35f).coerceIn(0f, 1f)
                    val scale = lerp(0.68f, 1.0f, easedCenter)
                    val contentAlpha = lerp(0.32f, 1.0f, easedCenter) * edgeFade
                    val foregroundIconScale =
                        lerp(0.82f, 1.12f, easedCenter) * lerp(1.0f, idleBreathScale, easedCenter * easedCenter)
                    val foregroundFloatDp = idleFloatOffset * 2.5f * easedCenter * easedCenter
                    val foregroundParallaxDp = signedOffset * 10f
                    val interactionSource = remember { MutableInteractionSource() }
                    val title =
                        when (item) {
                            is MetaSystemGridItem.AllSystems -> stringResource(R.string.system_all_title)
                            is MetaSystemGridItem.SingleSystem -> item.info.getName(context)
                        }
                    val count =
                        when (item) {
                            is MetaSystemGridItem.AllSystems -> item.totalCount
                            is MetaSystemGridItem.SingleSystem -> item.info.count
                        }
                    val watermarkResId =
                        when (item) {
                            is MetaSystemGridItem.AllSystems -> LibR.drawable.game_system_all
                            is MetaSystemGridItem.SingleSystem -> item.info.metaSystem.imageResId
                        }
                    val watermarkTint =
                        if (amoledSystemTray) {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.055f * centerFactor)
                        } else {
                            when (item) {
                                is MetaSystemGridItem.AllSystems ->
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.11f * centerFactor)
                                is MetaSystemGridItem.SingleSystem ->
                                    Color(item.info.metaSystem.color()).copy(alpha = 0.14f * centerFactor)
                            }
                        }
                    val cardShape = RoundedCornerShape(22.dp)

                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .then(carouselController.itemFocusModifier(page))
                                .onFocusChanged { focusState ->
                                    if (focusState.isFocused) {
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
                                    alpha = contentAlpha
                                    cameraDistance = 12f * density
                                    rotationY = (signedOffset * -9f).coerceIn(-14f, 14f)
                                    translationY = (pageOffset * 8.dp.toPx()).coerceAtMost(16.dp.toPx())
                                }
                                .lemuroidFocusPopOut(
                                    focusedScale = 1.04f,
                                    focusedElevation = 0.dp,
                                    borderWidth = 0.dp,
                                    shape = cardShape,
                                    useHasFocus = true,
                                )
                                .lemuroidPressBounce(interactionSource)
                                .clip(cardShape)
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    onClick = {
                                        if (pagerState.currentPage == page) {
                                            onItemClicked(item)
                                        } else {
                                            scope.launch {
                                                pagerState.animateScrollToPage(page)
                                            }
                                        }
                                    },
                                )
                                .padding(horizontal = 12.dp, vertical = if (isCrampedHeight) 8.dp else 18.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (centerFactor > 0.05f) {
                            val watermarkScale = lerp(0.84f, 1.06f, easedCenter)
                            Image(
                                painter = painterResource(id = watermarkResId),
                                contentDescription = null,
                                colorFilter = ColorFilter.tint(watermarkTint),
                                contentScale = ContentScale.Fit,
                                modifier =
                                    Modifier
                                        .size(watermarkSize)
                                        .graphicsLayer {
                                            scaleX = watermarkScale
                                            scaleY = watermarkScale
                                            rotationZ = (signedOffset * -4f).coerceIn(-6f, 6f)
                                            translationX = signedOffset * -34.dp.toPx()
                                        },
                            )
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .size(iconSize)
                                        .graphicsLayer {
                                            scaleX = foregroundIconScale
                                            scaleY = foregroundIconScale
                                            translationX = foregroundParallaxDp.dp.toPx()
                                            translationY = foregroundFloatDp.dp.toPx()
                                        }
                                        .clip(RoundedCornerShape(22.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                when (item) {
                                    is MetaSystemGridItem.AllSystems ->
                                        LemuroidAllSystemsImage(amoledTrayStyle = amoledSystemTray)
                                    is MetaSystemGridItem.SingleSystem ->
                                        LemuroidSystemImage(item.info, amoledTrayStyle = amoledSystemTray)
                                }
                            }
                            Spacer(
                                modifier =
                                    Modifier.height(
                                        when {
                                            isCrampedHeight -> 6.dp
                                            layoutConfig.isCompactHeight -> 12.dp
                                            else -> 16.dp
                                        },
                                    ),
                            )
                            Column(
                                modifier =
                                    Modifier.graphicsLayer {
                                        alpha = lerp(0.32f, 1.0f, easedCenter)
                                        translationY = (1f - easedCenter) * 8.dp.toPx()
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = title,
                                    style =
                                        when {
                                            isCrampedHeight -> MaterialTheme.typography.titleMedium
                                            layoutConfig.isCompactHeight -> MaterialTheme.typography.titleLarge
                                            else -> MaterialTheme.typography.headlineSmall
                                        },
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.system_grid_details, count.toString()),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color =
                                        MaterialTheme.colorScheme.onSurface.copy(
                                            alpha = lerp(0.55f, 0.78f, easedCenter),
                                        ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }

                if (metaSystems.size > 1) {
                    Spacer(
                        modifier =
                            Modifier.height(
                                when {
                                    isCrampedHeight -> 6.dp
                                    layoutConfig.isCompactHeight -> 10.dp
                                    else -> 18.dp
                                },
                            ),
                    )
                    CarouselPageIndicator(
                        pageCount = metaSystems.size,
                        currentPage = pagerState.currentPage,
                    )
                }
            }
        } else {
            val pageHeight =
                if (isLandscapeViewport) {
                    (maxHeight / 2.5f).coerceIn(112.dp, 200.dp)
                } else {
                    (maxHeight / 3.1f).coerceIn(132.dp, 230.dp)
                }
            val verticalSidePadding = ((maxHeight - pageHeight) / 2f).coerceAtLeast(0.dp)
            val iconSize =
                if (isLandscapeViewport) {
                    (pageHeight * 0.66f).coerceIn(68.dp, 124.dp)
                } else {
                    (pageHeight * 0.50f).coerceIn(72.dp, 128.dp)
                }
            val watermarkSize = (shortEdge * 0.62f).coerceIn(124.dp, 260.dp)

            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = entranceProgress
                            val entranceScale = lerp(0.94f, 1.0f, entranceProgress)
                            scaleX = entranceScale
                            scaleY = entranceScale
                        },
            ) {
                @OptIn(ExperimentalComposeUiApi::class)
                VerticalPager(
                    state = pagerState,
                    pageSize = PageSize.Fixed(pageHeight),
                    contentPadding = PaddingValues(vertical = verticalSidePadding),
                    beyondViewportPageCount = 2,
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .carouselDirectionalNavigation(
                                pagerState = pagerState,
                                controllerState = carouselController,
                                itemCount = metaSystems.size,
                                orientation = CarouselOrientation.VERTICAL,
                            )
                            .focusProperties {
                                enter = {
                                    if (centerItemReady) carouselController.targetFocusRequester else FocusRequester.Default
                                }
                            }.focusGroup(),
                ) { page ->
                    val item = metaSystems[page]
                    if (page == carouselController.targetPage) {
                        DisposableEffect(page) {
                            centerItemReady = true
                            onDispose { centerItemReady = false }
                        }
                    }
                    val signedOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                    val pageOffset = signedOffset.absoluteValue
                    val centerFactor = (1f - pageOffset).coerceIn(0f, 1f)
                    val easedCenter = FastOutSlowInEasing.transform(centerFactor)
                    val edgeFade = 1f - ((pageOffset - 1f) / 0.45f).coerceIn(0f, 1f)
                    val scale = lerp(0.72f, 1.0f, easedCenter)
                    val contentAlpha = lerp(0.32f, 1.0f, easedCenter) * edgeFade
                    val foregroundIconScale =
                        lerp(0.86f, 1.08f, easedCenter) * lerp(1.0f, idleBreathScale, easedCenter * easedCenter)
                    val foregroundFloatDp = idleFloatOffset * 2.0f * easedCenter * easedCenter
                    val interactionSource = remember { MutableInteractionSource() }
                    val title =
                        when (item) {
                            is MetaSystemGridItem.AllSystems -> stringResource(R.string.system_all_title)
                            is MetaSystemGridItem.SingleSystem -> item.info.getName(context)
                        }
                    val count =
                        when (item) {
                            is MetaSystemGridItem.AllSystems -> item.totalCount
                            is MetaSystemGridItem.SingleSystem -> item.info.count
                        }
                    val watermarkResId =
                        when (item) {
                            is MetaSystemGridItem.AllSystems -> LibR.drawable.game_system_all
                            is MetaSystemGridItem.SingleSystem -> item.info.metaSystem.imageResId
                        }
                    val watermarkTint =
                        if (amoledSystemTray) {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.055f * centerFactor)
                        } else {
                            when (item) {
                                is MetaSystemGridItem.AllSystems ->
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.11f * centerFactor)
                                is MetaSystemGridItem.SingleSystem ->
                                    Color(item.info.metaSystem.color()).copy(alpha = 0.14f * centerFactor)
                            }
                        }
                    val cardShape = RoundedCornerShape(22.dp)

                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .padding(horizontal = if (isLandscapeViewport) 44.dp else 28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .widthIn(max = if (isLandscapeViewport) 460.dp else 360.dp)
                                    .fillMaxWidth()
                                    .then(carouselController.itemFocusModifier(page))
                                    .onFocusChanged { focusState ->
                                        if (focusState.isFocused) {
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
                                        alpha = contentAlpha
                                        cameraDistance = 12f * density
                                        rotationX = (signedOffset * 9f).coerceIn(-14f, 14f)
                                    }
                                    .lemuroidFocusPopOut(
                                        focusedScale = 1.04f,
                                        focusedElevation = 0.dp,
                                        borderWidth = 0.dp,
                                        shape = cardShape,
                                        useHasFocus = true,
                                    )
                                    .lemuroidPressBounce(interactionSource)
                                    .clip(cardShape)
                                    .clickable(
                                        interactionSource = interactionSource,
                                        indication = null,
                                        onClick = {
                                            if (pagerState.currentPage == page) {
                                                onItemClicked(item)
                                            } else {
                                                scope.launch {
                                                    pagerState.animateScrollToPage(page)
                                                }
                                            }
                                        },
                                    )
                                    .padding(horizontal = 18.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (centerFactor > 0.05f) {
                                val watermarkScale = lerp(0.86f, 1.06f, easedCenter)
                                Image(
                                    painter = painterResource(id = watermarkResId),
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(watermarkTint),
                                    contentScale = ContentScale.Fit,
                                    modifier =
                                        Modifier
                                            .size(watermarkSize)
                                            .graphicsLayer {
                                                scaleX = watermarkScale
                                                scaleY = watermarkScale
                                                translationY = signedOffset * -28.dp.toPx()
                                            },
                                )
                            }

                            if (isLandscapeViewport) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                                ) {
                                    Box(
                                        modifier =
                                            Modifier
                                                .size(iconSize)
                                                .graphicsLayer {
                                                    scaleX = foregroundIconScale
                                                    scaleY = foregroundIconScale
                                                    translationY = foregroundFloatDp.dp.toPx()
                                                }
                                                .clip(RoundedCornerShape(20.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        when (item) {
                                            is MetaSystemGridItem.AllSystems ->
                                                LemuroidAllSystemsImage(amoledTrayStyle = amoledSystemTray)
                                            is MetaSystemGridItem.SingleSystem ->
                                                LemuroidSystemImage(item.info, amoledTrayStyle = amoledSystemTray)
                                        }
                                    }
                                    Column(
                                        modifier =
                                            Modifier
                                                .weight(1f, fill = false)
                                                .graphicsLayer {
                                                    alpha = lerp(0.36f, 1.0f, easedCenter)
                                                },
                                    ) {
                                        Text(
                                            text = title,
                                            style =
                                                if (isCrampedHeight) {
                                                    MaterialTheme.typography.titleLarge
                                                } else {
                                                    MaterialTheme.typography.headlineSmall
                                                },
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = stringResource(R.string.system_grid_details, count.toString()),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color =
                                                MaterialTheme.colorScheme.onSurface.copy(
                                                    alpha = lerp(0.55f, 0.80f, easedCenter),
                                                ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            } else {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Box(
                                        modifier =
                                            Modifier
                                                .size(iconSize)
                                                .graphicsLayer {
                                                    scaleX = foregroundIconScale
                                                    scaleY = foregroundIconScale
                                                    translationY = foregroundFloatDp.dp.toPx()
                                                }
                                                .clip(RoundedCornerShape(20.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        when (item) {
                                            is MetaSystemGridItem.AllSystems ->
                                                LemuroidAllSystemsImage(amoledTrayStyle = amoledSystemTray)
                                            is MetaSystemGridItem.SingleSystem ->
                                                LemuroidSystemImage(item.info, amoledTrayStyle = amoledSystemTray)
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = stringResource(R.string.system_grid_details, count.toString()),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color =
                                            MaterialTheme.colorScheme.onSurface.copy(
                                                alpha = lerp(0.55f, 0.80f, easedCenter),
                                            ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                }

                if (metaSystems.size > 1) {
                    VerticalCarouselPageIndicator(
                        pageCount = metaSystems.size,
                        currentPage = pagerState.currentPage,
                        modifier =
                            Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CarouselPageIndicator(
    pageCount: Int,
    currentPage: Int,
) {
    if (pageCount <= 12) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(pageCount) { index ->
                val isActive = index == currentPage
                val dotWidth by animateDpAsState(
                    targetValue = if (isActive) 18.dp else 4.dp,
                    animationSpec = tween(durationMillis = 180),
                    label = "carousel_dot_width",
                )
                val dotAlpha by animateFloatAsState(
                    targetValue = if (isActive) 0.9f else 0.25f,
                    animationSpec = tween(durationMillis = 180),
                    label = "carousel_dot_alpha",
                )
                Box(
                    modifier =
                        Modifier
                            .height(4.dp)
                            .width(dotWidth)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = dotAlpha)),
                )
            }
        }
    } else {
        Text(
            text = "${currentPage + 1} / $pageCount",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
        )
    }
}

@Composable
private fun VerticalCarouselPageIndicator(
    pageCount: Int,
    currentPage: Int,
    modifier: Modifier = Modifier,
) {
    if (pageCount <= 12) {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            repeat(pageCount) { index ->
                val isActive = index == currentPage
                val dotHeight by animateDpAsState(
                    targetValue = if (isActive) 18.dp else 4.dp,
                    animationSpec = tween(durationMillis = 180),
                    label = "vertical_carousel_dot_height",
                )
                val dotAlpha by animateFloatAsState(
                    targetValue = if (isActive) 0.9f else 0.25f,
                    animationSpec = tween(durationMillis = 180),
                    label = "vertical_carousel_dot_alpha",
                )
                Box(
                    modifier =
                        Modifier
                            .width(4.dp)
                            .height(dotHeight)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = dotAlpha)),
                )
            }
        }
    } else {
        Text(
            text = "${currentPage + 1} / $pageCount",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
            modifier = modifier,
        )
    }
}
