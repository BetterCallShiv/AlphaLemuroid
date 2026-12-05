package com.swordfish.lemuroid.app.mobile.feature.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController

@Composable
fun MainNavigationBar(
    currentRoute: MainRoute?,
    navController: NavHostController,
) {
    AnimatedVisibility(
        visible = currentRoute?.showBottomNavigation != false,
        enter = expandVertically(),
        exit = shrinkVertically(),
    ) {
        LemuroidNavigationBar(currentRoute, navController)
    }
}

internal fun navigateTopLevelDestination(
    navController: NavController,
    route: String,
) {
    navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) {
            saveState = false
        }
        launchSingleTop = true
        restoreState = false
    }
}

@Composable
private fun LemuroidNavigationBar(
    currentRoute: MainRoute?,
    navController: NavHostController,
) {
    val isFullscreen = LocalMainLayoutConfig.current.isFullscreen
    NavigationBar(
        modifier = Modifier.fillMaxWidth(),
        windowInsets =
            if (isFullscreen) {
                WindowInsets.displayCutout.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
            } else {
                NavigationBarDefaults.windowInsets
            },
    ) {
        MainNavigationRoutes.values().forEach { destination ->
            val isSelected = currentRoute?.root == destination.route
            val iconDrawable = if (isSelected) destination.selectedIcon else destination.unselectedIcon

            NavigationBarItem(
                icon = {
                    Icon(
                        imageVector = iconDrawable,
                        contentDescription = stringResource(destination.titleId),
                    )
                },
                label = { Text(stringResource(destination.titleId)) },
                selected = isSelected,
                onClick = {
                    navigateTopLevelDestination(navController, destination.route.route)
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
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        MainNavigationRoutes.values().forEach { destination ->
            val isSelected = currentRoute?.root == destination.route
            val iconDrawable = if (isSelected) destination.selectedIcon else destination.unselectedIcon
            val title = stringResource(destination.titleId)
            var isFocused by remember { mutableStateOf(false) }

            if (isSelected && showActiveLabel) {
                val pillShape = RoundedCornerShape(18.dp)
                Surface(
                    shape = pillShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier =
                        Modifier
                            .height(34.dp)
                            .clip(pillShape)
                            .onFocusChanged { isFocused = it.isFocused }
                            .let { base ->
                                if (isFocused) {
                                    base.border(1.5.dp, MaterialTheme.colorScheme.primary, pillShape)
                                } else {
                                    base
                                }
                            }
                            .clickable {
                                navigateTopLevelDestination(navController, destination.route.route)
                            },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = iconDrawable,
                            contentDescription = title,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else {
                val itemShape = if (isSelected) RoundedCornerShape(16.dp) else CircleShape
                val bgColor =
                    if (isSelected) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        Color.Transparent
                    }
                val iconTint =
                    if (isSelected) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }

                Box(
                    modifier =
                        Modifier
                            .height(34.dp)
                            .width(if (isSelected) 42.dp else 36.dp)
                            .clip(itemShape)
                            .onFocusChanged { isFocused = it.isFocused }
                            .let { base ->
                                if (isFocused) {
                                    base.border(1.5.dp, MaterialTheme.colorScheme.primary, itemShape)
                                } else {
                                    base
                                }
                            }
                            .clickable {
                                navigateTopLevelDestination(navController, destination.route.route)
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        color = bgColor,
                        shape = itemShape,
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .height(34.dp)
                                    .width(if (isSelected) 42.dp else 36.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = iconDrawable,
                                contentDescription = title,
                                tint = iconTint,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
