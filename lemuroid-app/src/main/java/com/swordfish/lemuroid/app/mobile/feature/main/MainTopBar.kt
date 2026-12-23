package com.swordfish.lemuroid.app.mobile.feature.main

import android.content.Context
import android.view.inputmethod.EditorInfo
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material.icons.outlined.ViewColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidDropdownMenu
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.lemuroidFocusPopOut
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.skipControllerFocus
import com.swordfish.lemuroid.app.mobile.shared.controller.trackControllerTextInputFocus
import com.swordfish.lemuroid.app.shared.library.PendingOperationsMonitor
import com.swordfish.lemuroid.app.shared.savesync.SaveSyncWork
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainTopBar(
    currentRoute: MainRoute,
    navController: NavHostController,
    onUpdateQueryString: (String) -> Unit,
    mainUIState: MainViewModel.UiState,
    titleOverride: String? = null,
    onSearchSubmit: (() -> Unit)? = null,
    onScrapePlatformPressed: (() -> Unit)? = null,
    onScrapeAllPlatformsPressed: (() -> Unit)? = null,
    onCancelScrapePlatform: (() -> Unit)? = null,
    isSystemSearchActive: Boolean = false,
    systemSearchQuery: String = "",
    onSystemSearchToggle: ((Boolean) -> Unit)? = null,
    onSystemSearchQueryChange: ((String) -> Unit)? = null,
    isFavoritesSearchActive: Boolean = false,
    favoritesSearchQuery: String = "",
    onFavoritesSearchToggle: ((Boolean) -> Unit)? = null,
    onFavoritesSearchQueryChange: ((String) -> Unit)? = null,
    isSettingsSearchActive: Boolean = false,
    settingsSearchQuery: String = "",
    onSettingsSearchToggle: ((Boolean) -> Unit)? = null,
    onSettingsSearchQueryChange: ((String) -> Unit)? = null,
    onSortPressed: (() -> Unit)? = null,
    isGridView: Boolean = false,
    onToggleViewMode: (() -> Unit)? = null,
    onSelectCarouselView: (() -> Unit)? = null,
    onExitCarouselToViewMode: ((Boolean) -> Unit)? = null,
    scrollBehavior: TopAppBarScrollBehavior? = null,
    showTopNavigationTabs: Boolean = false,
    compactMode: Boolean = false,
    isCompactCoverGrid: Boolean = false,
    onToggleCompactCoverGrid: (() -> Unit)? = null,
    isOriginalCoverGrid: Boolean = false,
    onToggleOriginalCoverGrid: (() -> Unit)? = null,
    onGridColumnsPressed: (() -> Unit)? = null,
    isScrapingEnabled: Boolean = true,
    onNavigateTopLevel: ((MainRoute) -> Unit)? = null,
    isCarouselSystemExpanded: Boolean = false,
    onCloseCarouselSystem: (() -> Unit)? = null,
    searchFocusRequestToken: Int = 0,
    onSearchFocusRequestHandled: () -> Unit = {},
    skipFocus: Boolean = false,
) {
    Column {
        LemuroidTopAppBar(
            route = currentRoute,
            navController = navController,
            mainUIState = mainUIState,
            titleOverride = titleOverride,
            onUpdateQueryString = onUpdateQueryString,
            onSearchSubmit = onSearchSubmit,
            onScrapePlatformPressed = onScrapePlatformPressed,
            onScrapeAllPlatformsPressed = onScrapeAllPlatformsPressed,
            onCancelScrapePlatform = onCancelScrapePlatform,
            isSystemSearchActive = isSystemSearchActive,
            systemSearchQuery = systemSearchQuery,
            onSystemSearchToggle = onSystemSearchToggle,
            onSystemSearchQueryChange = onSystemSearchQueryChange,
            isFavoritesSearchActive = isFavoritesSearchActive,
            favoritesSearchQuery = favoritesSearchQuery,
            onFavoritesSearchToggle = onFavoritesSearchToggle,
            onFavoritesSearchQueryChange = onFavoritesSearchQueryChange,
            isSettingsSearchActive = isSettingsSearchActive,
            settingsSearchQuery = settingsSearchQuery,
            onSettingsSearchToggle = onSettingsSearchToggle,
            onSettingsSearchQueryChange = onSettingsSearchQueryChange,
            onSortPressed = onSortPressed,
            isGridView = isGridView,
            onToggleViewMode = onToggleViewMode,
            onSelectCarouselView = onSelectCarouselView,
            onExitCarouselToViewMode = onExitCarouselToViewMode,
            scrollBehavior = scrollBehavior,
            showTopNavigationTabs = showTopNavigationTabs,
            compactMode = compactMode,
            isCompactCoverGrid = isCompactCoverGrid,
            onToggleCompactCoverGrid = onToggleCompactCoverGrid,
            isOriginalCoverGrid = isOriginalCoverGrid,
            onToggleOriginalCoverGrid = onToggleOriginalCoverGrid,
            onGridColumnsPressed = onGridColumnsPressed,
            isScrapingEnabled = isScrapingEnabled,
            onNavigateTopLevel = onNavigateTopLevel,
            isCarouselSystemExpanded = isCarouselSystemExpanded,
            onCloseCarouselSystem = onCloseCarouselSystem,
            searchFocusRequestToken = searchFocusRequestToken,
            onSearchFocusRequestHandled = onSearchFocusRequestHandled,
            skipFocus = skipFocus,
        )

        AnimatedVisibility(mainUIState.operationInProgress) {
            Column {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                mainUIState.libraryStep?.let { LibraryStepText(it) }
            }
        }
    }
}

@Composable
private fun LibraryStepText(step: PendingOperationsMonitor.LibraryStep) {
    val text =
        when (step) {
            is PendingOperationsMonitor.LibraryStep.ScanningRoms ->
                stringResource(R.string.library_index_notification_title)
            is PendingOperationsMonitor.LibraryStep.DownloadingCore ->
                stringResource(
                    R.string.core_download_progress,
                    step.download.coreName,
                    step.download.position,
                    step.download.total,
                )
        }
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier =
            Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LemuroidTopAppBar(
    route: MainRoute,
    navController: NavController,
    mainUIState: MainViewModel.UiState,
    titleOverride: String? = null,
    onUpdateQueryString: (String) -> Unit,
    onSearchSubmit: (() -> Unit)? = null,
    onScrapePlatformPressed: (() -> Unit)? = null,
    onScrapeAllPlatformsPressed: (() -> Unit)? = null,
    onCancelScrapePlatform: (() -> Unit)? = null,
    isSystemSearchActive: Boolean = false,
    systemSearchQuery: String = "",
    onSystemSearchToggle: ((Boolean) -> Unit)? = null,
    onSystemSearchQueryChange: ((String) -> Unit)? = null,
    isFavoritesSearchActive: Boolean = false,
    favoritesSearchQuery: String = "",
    onFavoritesSearchToggle: ((Boolean) -> Unit)? = null,
    onFavoritesSearchQueryChange: ((String) -> Unit)? = null,
    isSettingsSearchActive: Boolean = false,
    settingsSearchQuery: String = "",
    onSettingsSearchToggle: ((Boolean) -> Unit)? = null,
    onSettingsSearchQueryChange: ((String) -> Unit)? = null,
    onSortPressed: (() -> Unit)? = null,
    isGridView: Boolean = false,
    onToggleViewMode: (() -> Unit)? = null,
    onSelectCarouselView: (() -> Unit)? = null,
    onExitCarouselToViewMode: ((Boolean) -> Unit)? = null,
    scrollBehavior: TopAppBarScrollBehavior? = null,
    showTopNavigationTabs: Boolean = false,
    compactMode: Boolean = false,
    isCompactCoverGrid: Boolean = false,
    onToggleCompactCoverGrid: (() -> Unit)? = null,
    isOriginalCoverGrid: Boolean = false,
    onToggleOriginalCoverGrid: (() -> Unit)? = null,
    onGridColumnsPressed: (() -> Unit)? = null,
    isScrapingEnabled: Boolean = true,
    onNavigateTopLevel: ((MainRoute) -> Unit)? = null,
    isCarouselSystemExpanded: Boolean = false,
    onCloseCarouselSystem: (() -> Unit)? = null,
    searchFocusRequestToken: Int = 0,
    onSearchFocusRequestHandled: () -> Unit = {},
    skipFocus: Boolean = false,
) {
    val context = LocalContext.current
    val useInlineNavTabs = showTopNavigationTabs && route.showBottomNavigation
    val isInSystemGames =
        route == MainRoute.SYSTEM_GAMES ||
            (route == MainRoute.SYSTEMS && isCarouselSystemExpanded)

    val showBackButton =
        (route.parent != null && !(useInlineNavTabs && route == MainRoute.SYSTEM_GAMES)) ||
            (route == MainRoute.SYSTEMS && isCarouselSystemExpanded && !useInlineNavTabs) ||
            !route.showBottomNavigation ||
            (route == MainRoute.FAVORITES && isFavoritesSearchActive && !useInlineNavTabs) ||
            (route == MainRoute.SEARCH && !useInlineNavTabs)

    val isInlineSearchActive =
        isSystemSearchActive || isFavoritesSearchActive || isSettingsSearchActive
    val inlineSkipFocus = skipFocus && !isInlineSearchActive

    val navigationIconContent: @Composable () -> Unit = {
        AnimatedVisibility(
            visible = showBackButton,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            IconButton(
                modifier = Modifier.skipControllerFocus(inlineSkipFocus),
                onClick = {
                    if (isInSystemGames && isSystemSearchActive) {
                        onSystemSearchQueryChange?.invoke("")
                        onSystemSearchToggle?.invoke(false)
                    } else if (route == MainRoute.SYSTEMS && isCarouselSystemExpanded) {
                        onCloseCarouselSystem?.invoke()
                    } else if (route == MainRoute.FAVORITES && isFavoritesSearchActive) {
                        onFavoritesSearchQueryChange?.invoke("")
                        onFavoritesSearchToggle?.invoke(false)
                    } else if (route == MainRoute.SETTINGS && isSettingsSearchActive) {
                        onSettingsSearchQueryChange?.invoke("")
                        onSettingsSearchToggle?.invoke(false)
                    } else {
                        navController.popBackStack()
                    }
                },
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    stringResource(id = R.string.back),
                )
            }
        }
    }

    val titleContent: @Composable () -> Unit = {
        if (route == MainRoute.SEARCH) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (useInlineNavTabs) {
                    LandscapeTopNavigationTabs(
                        currentRoute = route,
                        navController = navController,
                        showActiveLabel = false,
                        skipFocus = skipFocus,
                        onNavigateTopLevel = onNavigateTopLevel,
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    LemuroidSearchView(
                        query = mainUIState.searchQuery,
                        placeholder = stringResource(R.string.search_hint_games),
                        onUpdateQueryString = onUpdateQueryString,
                        onSubmit = onSearchSubmit,
                        compactMode = compactMode,
                        focusRequestToken = searchFocusRequestToken,
                        onFocusRequestHandled = onSearchFocusRequestHandled,
                        skipFocus = skipFocus,
                        autoFocusWhenEmpty = false,
                        onClose = {
                            if (mainUIState.searchQuery.isNotEmpty()) {
                                onUpdateQueryString("")
                            } else {
                                navController.popBackStack()
                            }
                        },
                    )
                }
            }
        } else if (isInSystemGames && isSystemSearchActive) {
            if (useInlineNavTabs) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LandscapeTopNavigationTabs(
                        currentRoute = route,
                        navController = navController,
                        showActiveLabel = false,
                        skipFocus = true,
                        onNavigateTopLevel = onNavigateTopLevel,
                    )
                    Box(
                        modifier =
                            Modifier
                                .width(1.dp)
                                .height(18.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant),
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        LemuroidSearchView(
                            query = systemSearchQuery,
                            placeholder = stringResource(R.string.search_hint_game_or_genre),
                            onUpdateQueryString = { onSystemSearchQueryChange?.invoke(it) },
                            compactMode = compactMode,
                            skipFocus = inlineSkipFocus,
                            onClose = {
                                if (systemSearchQuery.isNotEmpty()) {
                                    onSystemSearchQueryChange?.invoke("")
                                } else {
                                    onSystemSearchToggle?.invoke(false)
                                }
                            },
                        )
                    }
                }
            } else {
                LemuroidSearchView(
                    query = systemSearchQuery,
                    placeholder = stringResource(R.string.search_hint_game_or_genre),
                    onUpdateQueryString = { onSystemSearchQueryChange?.invoke(it) },
                    compactMode = compactMode,
                    skipFocus = inlineSkipFocus,
                    onClose = {
                        if (systemSearchQuery.isNotEmpty()) {
                            onSystemSearchQueryChange?.invoke("")
                        } else {
                            onSystemSearchToggle?.invoke(false)
                        }
                    },
                )
            }
        } else if (route == MainRoute.FAVORITES && isFavoritesSearchActive) {
            if (useInlineNavTabs) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LandscapeTopNavigationTabs(
                        currentRoute = route,
                        navController = navController,
                        showActiveLabel = false,
                        skipFocus = true,
                        onNavigateTopLevel = onNavigateTopLevel,
                    )
                    Box(
                        modifier =
                            Modifier
                                .width(1.dp)
                                .height(18.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant),
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        LemuroidSearchView(
                            query = favoritesSearchQuery,
                            placeholder = stringResource(R.string.search_hint_game_or_genre),
                            onUpdateQueryString = { onFavoritesSearchQueryChange?.invoke(it) },
                            compactMode = compactMode,
                            skipFocus = inlineSkipFocus,
                            onClose = {
                                if (favoritesSearchQuery.isNotEmpty()) {
                                    onFavoritesSearchQueryChange?.invoke("")
                                } else {
                                    onFavoritesSearchToggle?.invoke(false)
                                }
                            },
                        )
                    }
                }
            } else {
                LemuroidSearchView(
                    query = favoritesSearchQuery,
                    placeholder = stringResource(R.string.search_hint_game_or_genre),
                    onUpdateQueryString = { onFavoritesSearchQueryChange?.invoke(it) },
                    compactMode = compactMode,
                    skipFocus = inlineSkipFocus,
                    onClose = {
                        if (favoritesSearchQuery.isNotEmpty()) {
                            onFavoritesSearchQueryChange?.invoke("")
                        } else {
                            onFavoritesSearchToggle?.invoke(false)
                        }
                    },
                )
            }
        } else if (route == MainRoute.SETTINGS && isSettingsSearchActive) {
            LemuroidSearchView(
                query = settingsSearchQuery,
                placeholder = stringResource(R.string.search_hint_settings),
                onUpdateQueryString = { onSettingsSearchQueryChange?.invoke(it) },
                compactMode = compactMode,
                skipFocus = inlineSkipFocus,
                onClose = {
                    if (settingsSearchQuery.isNotEmpty()) {
                        onSettingsSearchQueryChange?.invoke("")
                    } else {
                        onSettingsSearchToggle?.invoke(false)
                    }
                },
            )
        } else if (useInlineNavTabs && isInSystemGames) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LandscapeTopNavigationTabs(
                    currentRoute = route,
                    navController = navController,
                    showActiveLabel = false,
                    skipFocus = true,
                    onNavigateTopLevel = onNavigateTopLevel,
                )
                Box(
                    modifier =
                        Modifier
                            .width(1.dp)
                            .height(18.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant),
                )
                IconButton(
                    modifier = Modifier.skipControllerFocus(inlineSkipFocus).size(34.dp),
                    onClick = {
                        if (route == MainRoute.SYSTEMS && isCarouselSystemExpanded) {
                            onCloseCarouselSystem?.invoke()
                        } else {
                            navController.popBackStack()
                        }
                    },
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        stringResource(id = R.string.back),
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    text = titleOverride ?: stringResource(route.titleId),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        } else if (useInlineNavTabs && route.parent == null) {
            LandscapeTopNavigationTabs(
                currentRoute = route,
                navController = navController,
                showActiveLabel = true,
                skipFocus = skipFocus,
                onNavigateTopLevel = onNavigateTopLevel,
            )
        } else {
            Text(
                text = titleOverride ?: stringResource(route.titleId),
                style =
                    if (compactMode || useInlineNavTabs) {
                        MaterialTheme.typography.titleMedium
                    } else {
                        MaterialTheme.typography.titleLarge
                    },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    val actionsContent: @Composable () -> Unit = {
        LemuroidTopBarActions(
            route = route,
            navController = navController,
            context = context,
            saveSyncEnabled = mainUIState.saveSyncEnabled,
            operationsInProgress = mainUIState.operationInProgress,
            onScrapePlatformPressed = onScrapePlatformPressed,
            onScrapeAllPlatformsPressed = onScrapeAllPlatformsPressed,
            onCancelScrapePlatform = onCancelScrapePlatform,
            isSystemSearchActive = isSystemSearchActive,
            onSystemSearchToggle = onSystemSearchToggle,
            isFavoritesSearchActive = isFavoritesSearchActive,
            onFavoritesSearchToggle = onFavoritesSearchToggle,
            isSettingsSearchActive = isSettingsSearchActive,
            onSettingsSearchToggle = onSettingsSearchToggle,
            onSortPressed = onSortPressed,
            isGridView = isGridView,
            onToggleViewMode = onToggleViewMode,
            onSelectCarouselView = onSelectCarouselView,
            onExitCarouselToViewMode = onExitCarouselToViewMode,
            showTopNavigationTabs = useInlineNavTabs,
            isCompactCoverGrid = isCompactCoverGrid,
            onToggleCompactCoverGrid = onToggleCompactCoverGrid,
            isOriginalCoverGrid = isOriginalCoverGrid,
            onToggleOriginalCoverGrid = onToggleOriginalCoverGrid,
            onGridColumnsPressed = onGridColumnsPressed,
            isScrapingEnabled = isScrapingEnabled,
            onNavigateTopLevel = onNavigateTopLevel,
            isCarouselSystemExpanded = isCarouselSystemExpanded,
            skipFocus = skipFocus,
        )
    }

    val resolvedTitleText = titleOverride ?: stringResource(route.titleId)
    val avoidTopCutoutInPortraitFullscreen =
        route == MainRoute.SEARCH ||
            (isInSystemGames && isSystemSearchActive) ||
            (route == MainRoute.FAVORITES && isFavoritesSearchActive) ||
            (route == MainRoute.SETTINGS && isSettingsSearchActive) ||
            (showBackButton && resolvedTitleText.length > 10)

    val isTranslucentOverlayBar =
        route == MainRoute.SYSTEMS && isCarouselSystemExpanded && !isSystemSearchActive
    CompactCollapsibleTopBar(
        scrollBehavior = scrollBehavior,
        barHeight = if (compactMode || useInlineNavTabs) 46.dp else 48.dp,
        hasLeadingIcon = showBackButton,
        avoidTopCutoutInPortraitFullscreen = avoidTopCutoutInPortraitFullscreen,
        containerColor =
            if (isTranslucentOverlayBar) {
                Color.Transparent
            } else {
                MaterialTheme.colorScheme.surface
            },
        scrolledStatusBarColor =
            if (isTranslucentOverlayBar) {
                Color.Transparent
            } else {
                MaterialTheme.colorScheme.background
            },
        navigationIcon = navigationIconContent,
        title = titleContent,
        actions = actionsContent,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CompactCollapsibleTopBar(
    scrollBehavior: TopAppBarScrollBehavior?,
    barHeight: androidx.compose.ui.unit.Dp,
    hasLeadingIcon: Boolean,
    avoidTopCutoutInPortraitFullscreen: Boolean,
    containerColor: Color,
    scrolledStatusBarColor: Color,
    navigationIcon: @Composable () -> Unit,
    title: @Composable () -> Unit,
    actions: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val barHeightPx = with(density) { barHeight.roundToPx().toFloat() }

    SideEffect {
        if (scrollBehavior != null && scrollBehavior.state.heightOffsetLimit != -barHeightPx) {
            scrollBehavior.state.heightOffsetLimit = -barHeightPx
        }
    }

    val heightOffset = scrollBehavior?.state?.heightOffset ?: 0f
    val collapsedFraction = scrollBehavior?.state?.collapsedFraction ?: 0f
    val bgColor = lerp(containerColor, scrolledStatusBarColor, collapsedFraction)

    val layoutConfig = LocalMainLayoutConfig.current
    val isFullscreen = layoutConfig.isFullscreen
    val barInsets =
        when {
            isFullscreen && layoutConfig.isLandscape && layoutConfig.avoidDisplayCutout ->
                WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
            isFullscreen && layoutConfig.isLandscape ->
                WindowInsets(0, 0, 0, 0)
            isFullscreen && avoidTopCutoutInPortraitFullscreen && layoutConfig.avoidDisplayCutout ->
                WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
            isFullscreen ->
                WindowInsets(top = 4.dp)
            else ->
                WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
        }

    Surface(color = bgColor) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(barInsets),
        ) {
            Layout(
                modifier = Modifier.clipToBounds(),
                content = {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(barHeight)
                                .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        navigationIcon()
                        Box(
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .padding(
                                        start = if (hasLeadingIcon) 4.dp else 10.dp,
                                        end = 4.dp,
                                    ),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            title()
                        }
                        actions()
                    }
                },
            ) { measurables, constraints ->
                val placeable = measurables.first().measure(constraints)
                val offsetPx = heightOffset.roundToInt()
                val visibleHeight = (placeable.height + offsetPx).coerceAtLeast(0)
                layout(placeable.width, visibleHeight) {
                    placeable.placeRelative(0, offsetPx)
                }
            }
        }
    }
}

@Composable
fun LemuroidTopBarActions(
    route: MainRoute,
    navController: NavController,
    context: Context,
    saveSyncEnabled: Boolean,
    operationsInProgress: Boolean,
    onScrapePlatformPressed: (() -> Unit)? = null,
    onScrapeAllPlatformsPressed: (() -> Unit)? = null,
    onCancelScrapePlatform: (() -> Unit)? = null,
    isSystemSearchActive: Boolean = false,
    onSystemSearchToggle: ((Boolean) -> Unit)? = null,
    isFavoritesSearchActive: Boolean = false,
    onFavoritesSearchToggle: ((Boolean) -> Unit)? = null,
    isSettingsSearchActive: Boolean = false,
    onSettingsSearchToggle: ((Boolean) -> Unit)? = null,
    onSortPressed: (() -> Unit)? = null,
    isGridView: Boolean = false,
    onToggleViewMode: (() -> Unit)? = null,
    onSelectCarouselView: (() -> Unit)? = null,
    onExitCarouselToViewMode: ((Boolean) -> Unit)? = null,
    showTopNavigationTabs: Boolean = false,
    isCompactCoverGrid: Boolean = false,
    onToggleCompactCoverGrid: (() -> Unit)? = null,
    isOriginalCoverGrid: Boolean = false,
    onToggleOriginalCoverGrid: (() -> Unit)? = null,
    onGridColumnsPressed: (() -> Unit)? = null,
    isScrapingEnabled: Boolean = true,
    onNavigateTopLevel: ((MainRoute) -> Unit)? = null,
    isCarouselSystemExpanded: Boolean = false,
    skipFocus: Boolean = false,
) {
    val actionFocusModifier =
        Modifier
            .lemuroidFocusPopOut(
                focusedScale = 1.12f,
                focusedElevation = 0.dp,
                borderWidth = 0.dp,
                useHasFocus = false,
            )
            .skipControllerFocus(skipFocus)
    val isInSystemGames =
        route == MainRoute.SYSTEM_GAMES ||
            (route == MainRoute.SYSTEMS && isCarouselSystemExpanded)
    val showLayoutMenuItems = route == MainRoute.SYSTEM_GAMES || route == MainRoute.FAVORITES
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (isInSystemGames) {
            if (!isSystemSearchActive) {
                IconButton(
                    modifier = actionFocusModifier,
                    onClick = { onSystemSearchToggle?.invoke(true) },
                ) {
                    Icon(
                        Icons.Filled.Search,
                        stringResource(R.string.title_search),
                    )
                }
            }
            if (isScrapingEnabled || operationsInProgress) {
                IconButton(
                    modifier = actionFocusModifier,
                    onClick = {
                        if (operationsInProgress) {
                            onCancelScrapePlatform?.invoke()
                        } else {
                            onScrapePlatformPressed?.invoke()
                        }
                    },
                ) {
                    if (operationsInProgress) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(24.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 2.dp,
                            )
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.cancel),
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    } else {
                        Icon(
                            Icons.Filled.Refresh,
                            stringResource(R.string.scrape_platform_games),
                        )
                    }
                }
            }
        } else if (route == MainRoute.HOME) {
            IconButton(
                modifier = actionFocusModifier,
                onClick = {
                    if (onNavigateTopLevel != null) {
                        onNavigateTopLevel(MainRoute.SEARCH)
                    } else {
                        navController.navigate(MainRoute.SEARCH.route) {
                            popUpTo(MainRoute.HOME.route) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                },
            ) {
                Icon(
                    Icons.Filled.Search,
                    stringResource(R.string.title_search),
                )
            }
        } else if (route == MainRoute.SYSTEMS) {
            IconButton(
                modifier = actionFocusModifier,
                onClick = {
                    if (onNavigateTopLevel != null) {
                        onNavigateTopLevel(MainRoute.SEARCH)
                    } else {
                        navController.navigate(MainRoute.SEARCH.route) {
                            popUpTo(MainRoute.HOME.route) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                },
            ) {
                Icon(
                    Icons.Filled.Search,
                    stringResource(R.string.title_search),
                )
            }
            if (isScrapingEnabled || operationsInProgress) {
                IconButton(
                    modifier = actionFocusModifier,
                    onClick = {
                        if (operationsInProgress) {
                            onCancelScrapePlatform?.invoke()
                        } else {
                            onScrapeAllPlatformsPressed?.invoke()
                        }
                    },
                ) {
                    if (operationsInProgress) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(24.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 2.dp,
                            )
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.cancel),
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    } else {
                        Icon(
                            Icons.Filled.Refresh,
                            stringResource(R.string.scrape_all_platforms),
                        )
                    }
                }
            }
        } else if (route == MainRoute.FAVORITES) {
            if (!isFavoritesSearchActive) {
                IconButton(
                    modifier = actionFocusModifier,
                    onClick = { onFavoritesSearchToggle?.invoke(true) },
                ) {
                    Icon(
                        Icons.Filled.Search,
                        stringResource(R.string.title_search),
                    )
                }
            }
        } else if (route == MainRoute.SETTINGS) {
            if (!isSettingsSearchActive) {
                IconButton(
                    modifier = actionFocusModifier,
                    onClick = { onSettingsSearchToggle?.invoke(true) },
                ) {
                    Icon(
                        Icons.Filled.Search,
                        stringResource(R.string.search_hint_settings),
                    )
                }
            }
        }

        if (saveSyncEnabled) {
            IconButton(
                modifier = actionFocusModifier,
                onClick = { SaveSyncWork.enqueueManualWork(context.applicationContext) },
                enabled = !operationsInProgress,
            ) {
                Icon(
                    Icons.Outlined.CloudSync,
                    stringResource(R.string.save_sync),
                )
            }
        }

        if (route == MainRoute.SYSTEM_GAMES ||
            route == MainRoute.FAVORITES ||
            (route == MainRoute.SYSTEMS && isCarouselSystemExpanded)
        ) {
            var showOverflowMenu by remember { mutableStateOf(false) }

            Box {
                IconButton(
                    modifier = actionFocusModifier,
                    onClick = { showOverflowMenu = true },
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.settings),
                    )
                }
                LemuroidDropdownMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { showOverflowMenu = false },
                ) {
                    if (showLayoutMenuItems) {
                        DropdownMenuItem(
                            text = {
                                val modeRes =
                                    if (isGridView) {
                                        R.string.menu_list_view
                                    } else {
                                        R.string.menu_grid_view
                                    }
                                Text(stringResource(modeRes))
                            },
                            leadingIcon = {
                                val modeIcon =
                                    if (isGridView) {
                                        Icons.AutoMirrored.Outlined.ViewList
                                    } else {
                                        Icons.Outlined.GridView
                                    }
                                Icon(
                                    imageVector = modeIcon,
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                onToggleViewMode?.invoke()
                            },
                        )
                        if (route == MainRoute.SYSTEM_GAMES && onSelectCarouselView != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.settings_title_carousel_view)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.ViewCarousel,
                                        contentDescription = null,
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    onSelectCarouselView()
                                },
                            )
                        }
                        if (isGridView && onToggleCompactCoverGrid != null) {
                            DropdownMenuItem(
                                text = {
                                    val menuLabelRes =
                                        if (isCompactCoverGrid) {
                                            R.string.menu_standard_grid
                                        } else {
                                            R.string.menu_compact_grid
                                        }
                                    Text(stringResource(menuLabelRes))
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.GridView,
                                        contentDescription = null,
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    onToggleCompactCoverGrid()
                                },
                            )
                        }
                        if (isGridView && onToggleOriginalCoverGrid != null) {
                            DropdownMenuItem(
                                text = {
                                    val menuLabelRes =
                                        if (isOriginalCoverGrid) {
                                            R.string.menu_uniform_cover_grid
                                        } else {
                                            R.string.menu_original_cover_grid
                                        }
                                    Text(stringResource(menuLabelRes))
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Dashboard,
                                        contentDescription = null,
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    onToggleOriginalCoverGrid()
                                },
                            )
                        }
                        if (isGridView && onGridColumnsPressed != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_grid_columns)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.ViewColumn,
                                        contentDescription = null,
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    onGridColumnsPressed()
                                },
                            )
                        }
                    } else if (route == MainRoute.SYSTEMS && isCarouselSystemExpanded && onExitCarouselToViewMode != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_grid_view)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.GridView,
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                onExitCarouselToViewMode(true)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_list_view)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ViewList,
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                onExitCarouselToViewMode(false)
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_sort_by)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            showOverflowMenu = false
                            onSortPressed?.invoke()
                        },
                    )
                    if (!showTopNavigationTabs) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.settings)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Settings,
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                if (onNavigateTopLevel != null) {
                                    onNavigateTopLevel(MainRoute.SETTINGS)
                                } else {
                                    navController.navigate(MainRoute.SETTINGS.route) {
                                        launchSingleTop = true
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }

        val showSettingsAction =
            route.showBottomNavigation &&
                (
                    showTopNavigationTabs ||
                        (
                            route != MainRoute.SYSTEM_GAMES &&
                                route != MainRoute.FAVORITES &&
                                !(route == MainRoute.SYSTEMS && isCarouselSystemExpanded)
                            )
                    )
        if (showSettingsAction) {
            IconButton(
                modifier = actionFocusModifier,
                onClick = {
                    if (onNavigateTopLevel != null) {
                        onNavigateTopLevel(MainRoute.SETTINGS)
                    } else {
                        navController.navigate(MainRoute.SETTINGS.route) {
                            launchSingleTop = true
                        }
                    }
                },
            ) {
                Icon(
                    Icons.Outlined.Settings,
                    stringResource(R.string.settings),
                )
            }
        }
    }
}

@Composable
private fun LemuroidSearchView(
    query: String,
    placeholder: String,
    onUpdateQueryString: (String) -> Unit,
    onSubmit: (() -> Unit)? = null,
    compactMode: Boolean = false,
    focusRequestToken: Int = 0,
    onFocusRequestHandled: () -> Unit = {},
    autoFocusWhenEmpty: Boolean = true,
    skipFocus: Boolean = false,
    onClose: (() -> Unit)? = null,
) {
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(Unit) {
        if (autoFocusWhenEmpty && query.isEmpty()) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    LaunchedEffect(focusRequestToken) {
        if (focusRequestToken > 0) {
            withFrameNanos { }
            runCatching { focusRequester.requestFocus() }
            onFocusRequestHandled()
        }
    }

    val pillHeight = if (compactMode) 36.dp else 40.dp
    val boxHeight = if (compactMode) 40.dp else 48.dp

    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(boxHeight),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(pillHeight)
                    .padding(end = 4.dp),
            shape = RoundedCornerShape(100),
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(start = 16.dp, end = if (onClose != null) 4.dp else 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    @OptIn(ExperimentalComposeUiApi::class)
                    InterceptPlatformTextInput(
                        interceptor = { request, nextHandler ->
                            val wrappedRequest =
                                PlatformTextInputMethodRequest { outAttrs ->
                                    request.createInputConnection(outAttrs).also {
                                        outAttrs.imeOptions =
                                            outAttrs.imeOptions or
                                                EditorInfo.IME_FLAG_NO_EXTRACT_UI or
                                                EditorInfo.IME_FLAG_NO_FULLSCREEN
                                    }
                                }
                            nextHandler.startInputMethod(wrappedRequest)
                        },
                    ) {
                        BasicTextField(
                            value = query,
                            onValueChange = { onUpdateQueryString(it) },
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .trackControllerTextInputFocus()
                                    .focusRequester(focusRequester),
                        singleLine = true,
                        textStyle =
                            MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions =
                            KeyboardActions(
                                onDone = {
                                    focusManager.clearFocus(true)
                                    onSubmit?.invoke()
                                },
                                onSearch = {
                                    focusManager.clearFocus(true)
                                    onSubmit?.invoke()
                                },
                            ),
                            decorationBox = { innerTextField ->
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    if (query.isEmpty()) {
                                        Text(
                                            text = placeholder,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    innerTextField()
                                }
                            },
                        )
                    }
                }

                if (onClose != null) {
                    IconButton(
                        onClick = onClose,
                        modifier =
                            Modifier
                                .skipControllerFocus(skipFocus)
                                .size(32.dp),
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cancel),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}
