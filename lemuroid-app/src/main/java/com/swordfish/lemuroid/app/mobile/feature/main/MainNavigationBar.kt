package com.swordfish.lemuroid.app.mobile.feature.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.lemuroidFocusPopOut
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.skipControllerFocus

@Composable
fun MainNavigationBar(
    currentRoute: MainRoute?,
    navController: NavHostController,
    skipFocus: Boolean = false,
    onNavigateTopLevel: ((MainRoute) -> Unit)? = null,
) {
    AnimatedVisibility(
        visible = currentRoute?.showBottomNavigation != false,
        enter = expandVertically(),
        exit = shrinkVertically(),
    ) {
        LemuroidNavigationBar(currentRoute, navController, skipFocus, onNavigateTopLevel)
    }
}

internal fun navigateTopLevelDestination(
    navController: NavController,
    route: String,
    restoreTabState: Boolean = true,
) {
    navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = restoreTabState
    }
}

@Composable
private fun LemuroidNavigationBar(
    currentRoute: MainRoute?,
    navController: NavHostController,
    skipFocus: Boolean,
    onNavigateTopLevel: ((MainRoute) -> Unit)?,
) {
    val layoutConfig = LocalMainLayoutConfig.current
    NavigationBar(
        modifier = Modifier.fillMaxWidth(),
        windowInsets =
            when {
                layoutConfig.isFullscreen && layoutConfig.avoidDisplayCutout ->
                    WindowInsets.displayCutout.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                layoutConfig.isFullscreen ->
                    WindowInsets(0, 0, 0, 0)
                else ->
                    NavigationBarDefaults.windowInsets
            },
    ) {
        MainNavigationRoutes.values().forEach { destination ->
            val isSelected = currentRoute?.root == destination.route
            val iconDrawable = if (isSelected) destination.selectedIcon else destination.unselectedIcon

            NavigationBarItem(
                modifier = Modifier.skipControllerFocus(skipFocus),
                icon = {
                    Icon(
                        imageVector = iconDrawable,
                        contentDescription = stringResource(destination.titleId),
                    )
                },
                label = { Text(stringResource(destination.titleId)) },
                selected = isSelected,
                onClick = {
                    if (onNavigateTopLevel != null) {
                        onNavigateTopLevel(destination.route)
                    } else {
                        navigateTopLevelDestination(
                            navController = navController,
                            route = destination.route.route,
                            restoreTabState = !isSelected,
                        )
                    }
                },
            )
        }
    }
}

@Composable
fun LandscapeTopNavigationTabs(
    currentRoute: MainRoute?,
    navController: NavController,
    showActiveLabel: Boolean = true,
    skipFocus: Boolean = false,
    onNavigateTopLevel: ((MainRoute) -> Unit)? = null,
) {
    val tabs = MainNavigationRoutes.entries.filter { it != MainNavigationRoutes.SEARCH }
    val pillShape = RoundedCornerShape(17.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        tabs.forEach { destination ->
            val isSelected = currentRoute?.root == destination.route
            val iconDrawable = if (isSelected) destination.selectedIcon else destination.unselectedIcon
            val title = stringResource(destination.titleId)
            val animatedBgColor by animateColorAsState(
                targetValue =
                    if (isSelected) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        Color.Transparent
                    },
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                label = "landscapeTabBg_${destination.name}",
            )
            val animatedTint by animateColorAsState(
                targetValue =
                    if (isSelected) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                label = "landscapeTabTint_${destination.name}",
            )

            Surface(
                shape = pillShape,
                color = animatedBgColor,
                modifier =
                    Modifier
                        .height(34.dp)
                        .lemuroidFocusPopOut(
                            focusedScale = 1.07f,
                            focusedElevation = if (isSelected) 4.dp else 0.dp,
                            borderWidth = 1.5.dp,
                            shape = pillShape,
                            useHasFocus = false,
                        )
                        .skipControllerFocus(skipFocus)
                        .clip(pillShape)
                        .clickable {
                            if (onNavigateTopLevel != null) {
                                onNavigateTopLevel(destination.route)
                            } else {
                                navigateTopLevelDestination(
                                    navController = navController,
                                    route = destination.route.route,
                                    restoreTabState = !isSelected,
                                )
                            }
                        },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier.size(width = 36.dp, height = 34.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = iconDrawable,
                            contentDescription = title,
                            tint = animatedTint,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    AnimatedVisibility(
                        visible = isSelected && showActiveLabel,
                        enter =
                            expandHorizontally(
                                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                                expandFrom = Alignment.Start,
                            ) + fadeIn(animationSpec = tween(durationMillis = 140)),
                        exit =
                            shrinkHorizontally(
                                animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                                shrinkTowards = Alignment.Start,
                            ) + fadeOut(animationSpec = tween(durationMillis = 100)),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = animatedTint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(end = 12.dp),
                        )
                    }
                }
            }
        }
    }
}
