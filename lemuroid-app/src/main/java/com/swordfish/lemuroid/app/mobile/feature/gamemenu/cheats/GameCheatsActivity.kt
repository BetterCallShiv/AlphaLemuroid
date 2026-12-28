package com.swordfish.lemuroid.app.mobile.feature.gamemenu.cheats

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.GameMenuRoute
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.composable
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.navigateToRoute
import com.swordfish.lemuroid.app.mobile.feature.main.UiFullscreenMode
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.AppTheme
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LocalImmersiveUi
import com.swordfish.lemuroid.app.mobile.shared.controller.MenuButtonSwap
import com.swordfish.lemuroid.app.shared.settings.ScreenRotation
import com.swordfish.lemuroid.common.kotlin.serializable
import com.swordfish.lemuroid.lib.android.RetrogradeComponentActivity
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game
import java.security.InvalidParameterException
import javax.inject.Inject

class GameCheatsActivity : RetrogradeComponentActivity() {
    @Inject
    lateinit var retrogradeDb: RetrogradeDatabase

    companion object {
        private const val EXTRA_GAME = "com.swordfish.lemuroid.app.mobile.feature.gamemenu.cheats.EXTRA_GAME"

        fun newIntent(
            context: Context,
            game: Game,
        ): Intent {
            return Intent(context, GameCheatsActivity::class.java).apply {
                putExtra(EXTRA_GAME, game)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ScreenRotation.apply(this)

        enableEdgeToEdge(
            SystemBarStyle.dark(Color.TRANSPARENT),
            SystemBarStyle.dark(Color.TRANSPARENT),
        )

        val game =
            intent.serializable<Game>(EXTRA_GAME)
                ?: throw InvalidParameterException("Missing EXTRA_GAME")

        setContent {
            GameCheatsContent(game)
        }
    }

    private var isFullscreenActive: Boolean = false

    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        super.dispatchKeyEvent(event) ||
            MenuButtonSwap.handle(window.decorView, event) { super.dispatchKeyEvent(it) }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && isFullscreenActive) {
            applySystemBarsVisibility(true)
        }
    }

    private fun applySystemBarsVisibility(fullscreen: Boolean) {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes =
                window.attributes.apply {
                    layoutInDisplayCutoutMode =
                        if (fullscreen) {
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                        } else {
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
                        }
                }
        }
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (fullscreen) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun GameCheatsContent(game: Game) {
        val configuration = LocalConfiguration.current
        val isLandscape =
            configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
                configuration.screenWidthDp > configuration.screenHeightDp
        val isFullscreen = UiFullscreenMode.isActiveForContext(applicationContext, isLandscape)

        LaunchedEffect(isFullscreen) {
            isFullscreenActive = isFullscreen
            applySystemBarsVisibility(isFullscreen)
        }

        AppTheme {
            CompositionLocalProvider(LocalImmersiveUi provides isFullscreen) {
            val navController = rememberNavController()
            val navBackStackEntry = navController.currentBackStackEntryAsState()
            val currentDestination = navBackStackEntry.value?.destination

            val currentRoute =
                currentDestination?.route
                    ?.let { GameMenuRoute.findByRoute(it) }
                    ?: GameMenuRoute.CHEATS

            val cheatsViewModel: GameMenuCheatsViewModel =
                viewModel(
                    viewModelStoreOwner = this@GameCheatsActivity,
                    factory =
                        GameMenuCheatsViewModel.Factory(
                            context = applicationContext,
                            game = game,
                            cheatDao = retrogradeDb.cheatDao(),
                            isInGameSession = false,
                            dataFileDao = retrogradeDb.dataFileDao(),
                        ),
                )

            val canGoBack = navController.previousBackStackEntry != null

            Scaffold(
                contentWindowInsets =
                    if (isFullscreen) {
                        WindowInsets.displayCutout
                    } else {
                        ScaffoldDefaults.contentWindowInsets
                    },
                topBar = {
                    TopAppBar(
                        windowInsets =
                            if (isFullscreen) {
                                WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
                            } else {
                                TopAppBarDefaults.windowInsets
                            },
                        title = {
                            Column {
                                Text(
                                    text = stringResource(currentRoute.titleId),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                if (currentRoute == GameMenuRoute.CHEATS) {
                                    Text(
                                        text = game.customName ?: game.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        },
                        navigationIcon = {
                            IconButton(onClick = {
                                if (canGoBack) {
                                    navController.popBackStack()
                                } else {
                                    finish()
                                }
                            }) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.back),
                                )
                            }
                        },
                        actions = {
                            if (currentRoute == GameMenuRoute.CHEATS) {
                                CheatsOverflowMenu(viewModel = cheatsViewModel)
                            }
                        },
                    )
                },
            ) { paddingValues ->
                NavHost(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(paddingValues),
                    navController = navController,
                    startDestination = GameMenuRoute.CHEATS.route,
                    enterTransition = { fadeIn() },
                    exitTransition = { fadeOut() },
                ) {
                    composable(GameMenuRoute.CHEATS) {
                        GameMenuCheatsScreen(
                            viewModel = cheatsViewModel,
                            onAddCheatClicked = {
                                cheatsViewModel.prepareAddCheat()
                                navController.navigateToRoute(GameMenuRoute.ADD_CHEAT)
                            },
                            onEditCheatClicked = { cheat ->
                                cheatsViewModel.prepareEditCheat(cheat)
                                navController.navigateToRoute(GameMenuRoute.EDIT_CHEAT)
                            },
                        )
                    }
                    composable(GameMenuRoute.ADD_CHEAT) {
                        GameMenuEditCheatScreen(
                            viewModel = cheatsViewModel,
                            systemId = game.systemId,
                            onSaved = { navController.popBackStack() },
                        )
                    }
                    composable(GameMenuRoute.EDIT_CHEAT) {
                        GameMenuEditCheatScreen(
                            viewModel = cheatsViewModel,
                            systemId = game.systemId,
                            onSaved = { navController.popBackStack() },
                        )
                    }
                }
            }
            }
        }
    }
}
