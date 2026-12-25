package com.swordfish.lemuroid.app.mobile.feature.main

internal enum class SystemGamesTransitionAxis {
    VERTICAL,
    HORIZONTAL,
}

internal object TabTransitionSpec {
    val tabOrder: List<MainRoute> = MainRoute.tabRoutes

    fun tabIndexOf(route: String?): Int {
        if (route == null) return -1
        val mainRoute = MainRoute.findByRoute(route)
        return tabOrder.indexOf(mainRoute.root)
    }

    fun horizontalSlideDirection(
        fromRoute: String?,
        toRoute: String?,
    ): Int {
        val fromIdx = tabIndexOf(fromRoute)
        val toIdx = tabIndexOf(toRoute)
        if (fromIdx < 0 || toIdx < 0 || fromIdx == toIdx) return 0
        return if (toIdx > fromIdx) 1 else -1
    }

    fun isSettingsRoute(route: String?): Boolean {
        if (route == null) return false
        return MainRoute.findByRoute(route).root == MainRoute.SETTINGS
    }

    fun isSystemsToGamesTransition(
        fromRoute: String?,
        toRoute: String?,
    ): Boolean {
        if (fromRoute == null || toRoute == null) return false
        return MainRoute.findByRoute(fromRoute) == MainRoute.SYSTEMS &&
            MainRoute.findByRoute(toRoute) == MainRoute.SYSTEM_GAMES
    }

    fun isGamesToSystemsTransition(
        fromRoute: String?,
        toRoute: String?,
    ): Boolean {
        if (fromRoute == null || toRoute == null) return false
        return MainRoute.findByRoute(fromRoute) == MainRoute.SYSTEM_GAMES &&
            MainRoute.findByRoute(toRoute) == MainRoute.SYSTEMS
    }

    fun systemGamesTransitionAxis(
        platformLayoutMode: PlatformLayoutMode,
        platformGamesLayoutMode: PlatformGamesLayoutMode,
    ): SystemGamesTransitionAxis {
        return when {
            platformGamesLayoutMode == PlatformGamesLayoutMode.VERTICAL_CAROUSEL ->
                SystemGamesTransitionAxis.VERTICAL
            platformLayoutMode == PlatformLayoutMode.VERTICAL_CAROUSEL ->
                SystemGamesTransitionAxis.HORIZONTAL
            else -> SystemGamesTransitionAxis.HORIZONTAL
        }
    }
}
