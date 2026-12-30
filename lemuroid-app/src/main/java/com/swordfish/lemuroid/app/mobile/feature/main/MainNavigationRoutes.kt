package com.swordfish.lemuroid.app.mobile.feature.main

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideogameAsset
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VideogameAsset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.controller.LocalFocusReturnState
import com.swordfish.lemuroid.app.mobile.shared.controller.rememberFocusReturnState

fun NavGraphBuilder.composable(
    route: MainRoute,
    enterTransition: (@JvmSuppressWildcards AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition?)? = null,
    exitTransition: (@JvmSuppressWildcards AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition?)? = null,
    popEnterTransition: (@JvmSuppressWildcards AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition?)? = enterTransition,
    popExitTransition: (@JvmSuppressWildcards AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition?)? = exitTransition,
    content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit,
) {
    this.composable(
        route = route.route,
        arguments = route.arguments,
        enterTransition = enterTransition,
        exitTransition = exitTransition,
        popEnterTransition = popEnterTransition,
        popExitTransition = popExitTransition,
    ) { entry ->
        val isVisibleTarget = transition.targetState == EnterExitState.Visible
        @OptIn(ExperimentalComposeUiApi::class)
        val routeModifier =
            if (isVisibleTarget) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .fillMaxSize()
                    .focusProperties {
                        enter = { FocusRequester.Cancel }
                    }.focusGroup()
            }
        CompositionLocalProvider(LocalFocusReturnState provides rememberFocusReturnState()) {
            Box(modifier = routeModifier) {
                content(entry)
            }
        }
    }
}

fun NavController.navigateToRoute(route: MainRoute) {
    this.navigateToSettingsRoute(route)
}

fun NavController.navigateToCoresSelection(tab: Int = 0) {
    this.navigate("settings/cores?tab=$tab") {
        launchSingleTop = true
    }
}

fun NavController.navigateToSettingsRoute(
    route: MainRoute,
    highlightId: String? = null,
) {
    val destination =
        when {
            route.route.contains("{highlight}") ->
                route.route.replace("{highlight}", Uri.encode(highlightId.orEmpty()))
            route.route.contains("{tab}") ->
                route.route.replace("{tab}", "0")
            else -> route.route
        }
    this.navigate(destination) {
        launchSingleTop = true
    }
}

private val highlightRouteArguments =
    listOf(
        navArgument("highlight") {
            type = NavType.StringType
            nullable = true
            defaultValue = null
        },
    )

fun NavController.navigateToGameDetails(gameId: Int) {
    this.navigate("games/$gameId")
}

enum class MainRoute(
    val route: String,
    @StringRes val titleId: Int,
    val parent: MainRoute? = null,
    val arguments: List<NamedNavArgument> = emptyList(),
    val showBottomNavigation: Boolean = true,
    val showTopBar: Boolean = true,
) {
    MAIN_SHELL(
        route = "main_shell",
        titleId = R.string.title_home,
        showBottomNavigation = false,
        showTopBar = false,
    ),
    HOME(
        route = "home",
        titleId = R.string.title_home,
    ),
    PLAY_ACTIVITY(
        route = "home/play-activity",
        titleId = R.string.home_play_activity,
        parent = HOME,
        showBottomNavigation = false,
        showTopBar = false,
    ),
    FAVORITES(
        route = "favorites",
        titleId = R.string.favorites,
    ),
    SEARCH(
        route = "search",
        titleId = R.string.title_search,
    ),
    SYSTEMS(
        route = "systems/home",
        titleId = R.string.title_systems,
    ),
    SYSTEM_GAMES(
        route = "systems/{metaSystemId}",
        titleId = R.string.title_games,
        parent = SYSTEMS,
        listOf(navArgument("metaSystemId") { type = NavType.StringType }),
    ),
    SETTINGS(
        route = "settings/home",
        titleId = R.string.title_settings,
        showBottomNavigation = false,
    ),
    SETTINGS_STORAGE(
        route = "settings/storage?highlight={highlight}",
        titleId = R.string.settings_category_library_storage,
        parent = SETTINGS,
        arguments = highlightRouteArguments,
        showBottomNavigation = false,
    ),
    SETTINGS_APPEARANCE(
        route = "settings/appearance?highlight={highlight}",
        titleId = R.string.settings_category_appearance,
        parent = SETTINGS,
        arguments = highlightRouteArguments,
        showBottomNavigation = false,
    ),
    SETTINGS_GAMEPLAY(
        route = "settings/gameplay?highlight={highlight}",
        titleId = R.string.settings_category_gameplay,
        parent = SETTINGS,
        arguments = highlightRouteArguments,
        showBottomNavigation = false,
    ),
    SETTINGS_DISPLAY(
        route = "settings/display?highlight={highlight}",
        titleId = R.string.settings_category_display,
        parent = SETTINGS,
        arguments = highlightRouteArguments,
        showBottomNavigation = false,
    ),
    SETTINGS_GPU_DRIVERS(
        route = "settings/gpu-drivers?highlight={highlight}",
        titleId = R.string.settings_title_gpu_drivers,
        parent = SETTINGS_DISPLAY,
        arguments = highlightRouteArguments,
        showBottomNavigation = false,
    ),
    SETTINGS_CONTROLS(
        route = "settings/controls?highlight={highlight}",
        titleId = R.string.settings_category_controls,
        parent = SETTINGS,
        arguments = highlightRouteArguments,
        showBottomNavigation = false,
    ),
    SETTINGS_SCRAPER(
        route = "settings/scraper?highlight={highlight}",
        titleId = R.string.settings_category_scraper,
        parent = SETTINGS,
        arguments = highlightRouteArguments,
        showBottomNavigation = false,
    ),
    SETTINGS_RETROACHIEVEMENTS(
        route = "settings/retroachievements?highlight={highlight}",
        titleId = R.string.settings_category_retroachievements,
        parent = SETTINGS,
        arguments = highlightRouteArguments,
        showBottomNavigation = false,
    ),
    SETTINGS_SYSTEM(
        route = "settings/system?highlight={highlight}",
        titleId = R.string.settings_category_system,
        parent = SETTINGS,
        arguments = highlightRouteArguments,
        showBottomNavigation = false,
    ),
    SETTINGS_ADVANCED(
        route = "settings/advanced?highlight={highlight}",
        titleId = R.string.settings_title_advanced_settings,
        parent = SETTINGS_SYSTEM,
        arguments = highlightRouteArguments,
        showBottomNavigation = false,
    ),
    SETTINGS_LOGS(
        route = "settings/logs",
        titleId = R.string.settings_title_live_logs,
        parent = SETTINGS_ADVANCED,
        showBottomNavigation = false,
    ),
    SETTINGS_BIOS(
        route = "settings/bios?highlight={highlight}",
        titleId = R.string.settings_title_display_bios_info,
        parent = SETTINGS_SYSTEM,
        arguments = highlightRouteArguments,
        showBottomNavigation = false,
    ),
    SETTINGS_CORES_SELECTION(
        route = "settings/cores?tab={tab}",
        titleId = R.string.settings_title_core_manager,
        parent = SETTINGS_SYSTEM,
        arguments =
            listOf(
                navArgument("tab") {
                    type = NavType.IntType
                    defaultValue = 0
                },
            ),
        showBottomNavigation = false,
    ),
    SETTINGS_CORE_SETTINGS(
        route = "settings/core-settings?highlight={highlight}",
        titleId = R.string.settings_title_core_settings,
        parent = SETTINGS_SYSTEM,
        arguments = highlightRouteArguments,
        showBottomNavigation = false,
    ),
    SETTINGS_CORE_SETTINGS_DETAIL(
        route = "settings/core-settings/{systemId}?coreId={coreId}",
        titleId = R.string.settings_title_core_settings,
        parent = SETTINGS_CORE_SETTINGS,
        arguments =
            listOf(
                navArgument("systemId") { type = NavType.StringType },
                navArgument("coreId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        showBottomNavigation = false,
    ),
    SETTINGS_INPUT_DEVICES(
        route = "settings/inputdevices?highlight={highlight}",
        titleId = R.string.settings_title_gamepad_settings,
        parent = SETTINGS_CONTROLS,
        arguments = highlightRouteArguments,
        showBottomNavigation = false,
    ),
    SETTINGS_SAVE_SYNC(
        route = "settings/savesync",
        titleId = R.string.settings_title_save_sync,
        parent = SETTINGS_STORAGE,
        showBottomNavigation = false,
    ),
    SETTINGS_BACKUP_RESTORE(
        route = "settings/backup_restore",
        titleId = R.string.settings_title_backup_restore,
        parent = SETTINGS_STORAGE,
        showBottomNavigation = false,
    ),
    SETTINGS_OVERLAYS(
        route = "settings/overlays",
        titleId = R.string.settings_title_overlays,
        parent = SETTINGS_CONTROLS,
        showBottomNavigation = false,
    ),
    SETTINGS_ABOUT(
        route = "settings/about",
        titleId = R.string.settings_category_about,
        parent = SETTINGS,
        showBottomNavigation = false,
    ),
    GAME_DETAILS(
        route = "games/{gameId}",
        titleId = R.string.title_games,
        arguments = listOf(navArgument("gameId") { type = NavType.IntType }),
        showBottomNavigation = false,
        showTopBar = false,
    ),
    ;

    val root = root()

    val isTopLevelRoute: Boolean
        get() = this in topLevelRoutes

    private fun root(): MainRoute {
        return parent?.root() ?: this
    }

    companion object {
        val tabRoutes: List<MainRoute> =
            listOf(HOME, FAVORITES, SYSTEMS, SEARCH)

        val topLevelRoutes: List<MainRoute> =
            listOf(HOME, FAVORITES, SYSTEMS, SEARCH, SETTINGS)

        fun findByRoute(route: String?): MainRoute {
            if (route == null) return HOME
            return values().firstOrNull { 
                it.route == route || (it.route.contains("{") && route.startsWith(it.route.substringBefore("{")))
            } ?: HOME
        }
    }
}

enum class MainNavigationRoutes(
    val route: MainRoute,
    @StringRes val titleId: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOME(MainRoute.HOME, R.string.title_home, Icons.Filled.Home, Icons.Outlined.Home),
    FAVORITES(MainRoute.FAVORITES, R.string.favorites, Icons.Filled.Favorite, Icons.Filled.FavoriteBorder),
    SYSTEMS(MainRoute.SYSTEMS, R.string.title_systems, Icons.Filled.VideogameAsset, Icons.Outlined.VideogameAsset),
    SEARCH(MainRoute.SEARCH, R.string.title_search, Icons.Filled.Search, Icons.Outlined.Search),
}
