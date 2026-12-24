package com.swordfish.lemuroid.app.mobile.feature.main

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.InputDevice
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.favorites.FavoritesScreen
import com.swordfish.lemuroid.app.mobile.feature.favorites.FavoritesViewModel
import com.swordfish.lemuroid.app.mobile.feature.gamedetails.DetailChipFilter
import com.swordfish.lemuroid.app.mobile.feature.gamedetails.GameDetailScreen
import com.swordfish.lemuroid.app.mobile.feature.gamedetails.GameDetailViewModel
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.cheats.GameCheatsActivity
import com.swordfish.lemuroid.app.mobile.feature.games.GameSortOrder
import com.swordfish.lemuroid.app.mobile.feature.games.GamesCoverflowScreen
import com.swordfish.lemuroid.app.mobile.feature.games.GamesScreen
import com.swordfish.lemuroid.app.mobile.feature.games.GamesViewModel
import com.swordfish.lemuroid.app.mobile.feature.home.HomeScreen
import com.swordfish.lemuroid.app.mobile.feature.home.HomeViewModel
import com.swordfish.lemuroid.app.mobile.feature.main.navigateToGameDetails
import com.swordfish.lemuroid.app.mobile.feature.search.SearchScreen
import com.swordfish.lemuroid.app.mobile.feature.search.SearchViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.SettingsManager
import com.swordfish.lemuroid.app.mobile.feature.settings.about.AboutScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.about.AppUpdateDialog
import com.swordfish.lemuroid.app.mobile.feature.settings.advanced.AdvancedSettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.advanced.AdvancedSettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.advanced.LogsConsoleScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.appearance.AppearanceSettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.backup.BackupRestoreSettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.backup.BackupRestoreViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.bios.BiosScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.bios.BiosSettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.controls.ControlsSettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.coreselection.CoresSelectionScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.coresettings.CoreSettingsDetailScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.coresettings.CoreSettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.coresettings.CoreSettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.game.overlay.OverlayManagerPanel
import com.swordfish.lemuroid.app.mobile.feature.settings.coreselection.CoresSelectionViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.display.DisplaySettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.gameplay.GameplaySettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.general.RetroAchievementsSettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.general.SettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.hub.SettingsHubScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.inputdevices.InputDevicesSettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.inputdevices.InputDevicesSettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.savesync.SaveSyncSettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.savesync.SaveSyncSettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.scraper.ScraperSettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.storage.StorageSettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.system.SystemSettingsScreen
import com.swordfish.lemuroid.app.mobile.feature.shortcuts.ShortcutsGenerator
import com.swordfish.lemuroid.app.mobile.feature.systems.MetaSystemGridItem
import com.swordfish.lemuroid.app.mobile.feature.systems.MetaSystemsScreen
import com.swordfish.lemuroid.app.mobile.feature.systems.MetaSystemsViewModel
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.AppTheme
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.GameLaunchTransitionController
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.GameLaunchTransitionOverlay
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LocalGameLaunchTransition
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LocalImmersiveUi
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LocalAmoledSystemTray
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.isSystemAnimatorScaleEnabled
import com.swordfish.lemuroid.app.mobile.shared.controller.ControllerLetterOverlay
import com.swordfish.lemuroid.app.mobile.shared.controller.ControllerNavigationCoordinator
import com.swordfish.lemuroid.app.mobile.shared.controller.ControllerScrollStickMode
import com.swordfish.lemuroid.app.mobile.shared.controller.ControllerNavigationEffects
import com.swordfish.lemuroid.app.mobile.shared.controller.LocalControllerNavigationState
import com.swordfish.lemuroid.app.mobile.shared.controller.trackControllerTextInputFocus
import com.swordfish.lemuroid.app.shared.GameInteractor
import com.swordfish.lemuroid.app.shared.game.BaseGameActivity
import com.swordfish.lemuroid.app.shared.game.GameProcessLock
import com.swordfish.lemuroid.app.shared.game.GameLauncher
import com.swordfish.lemuroid.app.shared.input.InputDeviceManager
import com.swordfish.lemuroid.app.shared.settings.UiNavigationShortcut
import com.swordfish.lemuroid.app.shared.settings.UiNavigationShortcutType
import com.swordfish.lemuroid.app.shared.main.BusyActivity
import com.swordfish.lemuroid.app.shared.main.GameLaunchTaskHandler
import com.swordfish.lemuroid.app.shared.scraper.BatchScraperScheduler
import com.swordfish.lemuroid.app.shared.settings.SettingsInteractor
import com.swordfish.lemuroid.common.coroutines.safeLaunch
import com.swordfish.lemuroid.ext.feature.review.ReviewManager
import com.swordfish.lemuroid.lib.android.RetrogradeComponentActivity
import com.swordfish.lemuroid.lib.bios.BiosManager
import com.swordfish.lemuroid.lib.core.CoreUpdater
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.injection.PerActivity
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.LemuroidLibrary
import com.swordfish.lemuroid.lib.library.MetaSystemID
import com.swordfish.lemuroid.lib.library.covers.CustomCoverManager
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.updater.AppUpdateChecker
import com.swordfish.lemuroid.lib.library.db.entity.GameCollection
import com.swordfish.lemuroid.lib.library.db.entity.GameCollectionCrossRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.swordfish.lemuroid.lib.savesync.SaveSyncManager
import com.swordfish.lemuroid.lib.storage.DataFolderMigrationManager
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import dagger.Provides
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.GlobalScope
import timber.log.Timber
import javax.inject.Inject

@OptIn(DelicateCoroutinesApi::class)
class MainActivity : RetrogradeComponentActivity(), BusyActivity {
    @Inject
    lateinit var gameLaunchTaskHandler: GameLaunchTaskHandler

    @Inject
    lateinit var saveSyncManager: SaveSyncManager

    @Inject
    lateinit var retrogradeDb: RetrogradeDatabase

    @Inject
    lateinit var gameInteractor: GameInteractor

    @Inject
    lateinit var biosManager: BiosManager

    @Inject
    lateinit var coresSelection: CoresSelection

    @Inject
    lateinit var coreUpdater: CoreUpdater

    @Inject
    lateinit var settingsInteractor: SettingsInteractor

    @Inject
    lateinit var inputDeviceManager: InputDeviceManager

    @Inject
    lateinit var settingsManager: SettingsManager

    @Inject
    lateinit var appUpdateChecker: AppUpdateChecker

    @Inject
    lateinit var backupManager: com.swordfish.lemuroid.lib.backup.BackupManager

    @Inject
    lateinit var directoriesManager: DirectoriesManager

    @Inject
    lateinit var dataFolderMigrationManager: DataFolderMigrationManager

    @Inject
    lateinit var lemuroidLibrary: LemuroidLibrary

    private val reviewManager = ReviewManager()
    private val controllerNavigation = ControllerNavigationCoordinator()
    private var isUiFullscreenEnabled: Boolean = false

    private val mainViewModel: MainViewModel by viewModels {
        MainViewModel.Factory(
            applicationContext,
            saveSyncManager,
            appUpdateChecker,
            settingsManager,
            retrogradeDb,
            coresSelection,
            coreUpdater,
            directoriesManager,
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            SystemBarStyle.dark(Color.TRANSPARENT),
            SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        GlobalScope.safeLaunch {
            reviewManager.initialize(applicationContext)
        }

        setContent {
            val navController = rememberNavController()
            MainScreen(navController)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) {
            controllerNavigation.clearTransientInput()
        } else if (isUiFullscreenEnabled) {
            applySystemBarsVisibility(true)
        }
    }

    override fun onPause() {
        controllerNavigation.clearTransientInput()
        super.onPause()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (controllerNavigation.handleKeyEvent(event)) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (controllerNavigation.handleGenericMotionEvent(event)) {
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    private fun applySystemBarsVisibility(fullscreen: Boolean) {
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
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (fullscreen) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun MainScreen(navController: NavHostController) {
        AppTheme {
            val navBackStackEntry = navController.currentBackStackEntryAsState()
            val currentDestination = navBackStackEntry.value?.destination
            val currentRoute =
                currentDestination?.route
                    ?.let { MainRoute.findByRoute(it) }
                    ?: MainRoute.HOME

            var lastDestinationChangeMs by remember { mutableStateOf(0L) }

            LaunchedEffect(navBackStackEntry.value?.id) {
                lastDestinationChangeMs = SystemClock.uptimeMillis()
            }

            LaunchedEffect(Unit) {
                mainViewModel.checkForUpdatesOnStartup()
            }

            val availableUpdate by mainViewModel.availableUpdate.collectAsState()
            val isCheckingUpdates by mainViewModel.isCheckingUpdates.collectAsState()
            val missingCoresDialogState by mainViewModel.missingCoresDialogState.collectAsState()
            val missingCoresCardCount by mainViewModel.missingCoresCardCount.collectAsState()
            val coreUpdatesCardCount by mainViewModel.coreUpdatesCardCount.collectAsState()
            val coreDownloadFailures by mainViewModel.coreDownloadFailures.collectAsState()

            val showMissingCoresDialog =
                availableUpdate == null &&
                    missingCoresDialogState.visible &&
                    missingCoresDialogState.missingCores.isNotEmpty()
            val showCoreDownloadFailuresDialog =
                availableUpdate == null &&
                    !showMissingCoresDialog &&
                    coreDownloadFailures.isNotEmpty()

            LaunchedEffect(currentRoute) {
                mainViewModel.changeRoute(currentRoute)
                if (currentRoute == MainRoute.HOME) {
                    mainViewModel.refreshCorePromptsOnResume()
                }
            }

            val selectedGameState =
                remember {
                    mutableStateOf<Game?>(null)
                }

            val onGameLongClick = { game: Game ->
                val isResumed = navController.currentBackStackEntry?.lifecycle?.currentState ==
                    androidx.lifecycle.Lifecycle.State.RESUMED
                if (isResumed && SystemClock.uptimeMillis() - lastDestinationChangeMs >= 250L) {
                    selectedGameState.value = game
                }
            }

            val directPlayOnTap = settingsManager.directPlayOnTapFlow()
                .collectAsState(initial = false)
                .value

            val gridQuickPlay = settingsManager.gridQuickPlayFlow()
                .collectAsState(initial = false)
                .value

            val uiLaunchAnimationsEnabled = settingsManager.uiLaunchAnimationsFlow()
                .collectAsState(initial = false)
                .value

            val launchContext = LocalContext.current
            val launchCoroutineScope = rememberCoroutineScope()
            val latestLaunchAnimationsEnabled = rememberUpdatedState(
                uiLaunchAnimationsEnabled && isSystemAnimatorScaleEnabled(launchContext),
            )
            val launchTransitionController = remember(launchCoroutineScope) {
                GameLaunchTransitionController(
                    scope = launchCoroutineScope,
                    isAnimationsEnabled = { latestLaunchAnimationsEnabled.value },
                )
            }
            val screenLifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(screenLifecycleOwner, launchTransitionController) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        launchTransitionController.dismiss()
                    }
                }
                screenLifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    screenLifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            val launchGamePlay: (Game) -> Unit = { game ->
                launchTransitionController.launchWithTransition(game) { minBeatMs, onRejected ->
                    gameInteractor.onGamePlay(
                        game = game,
                        minTransitionBeatMs = minBeatMs,
                        onLaunchRejected = onRejected,
                    )
                }
            }
            val launchGameRestart: (Game) -> Unit = { game ->
                launchTransitionController.launchWithTransition(game) { minBeatMs, onRejected ->
                    gameInteractor.onGameRestart(
                        game = game,
                        minTransitionBeatMs = minBeatMs,
                        onLaunchRejected = onRejected,
                    )
                }
            }
            val launchGameInstallVita: (Game) -> Unit = { game ->
                launchTransitionController.launchWithTransition(game) { minBeatMs, onRejected ->
                    gameInteractor.onGameInstallVita(
                        game = game,
                        minTransitionBeatMs = minBeatMs,
                        onLaunchRejected = onRejected,
                    )
                }
            }

            val launchChosenJavaGame: (Game) -> Unit = { game ->
                launchTransitionController.launchWithTransition(game) { minBeatMs, onRejected ->
                    gameInteractor.onChooseJavaGame(
                        game = game,
                        minTransitionBeatMs = minBeatMs,
                        onLaunchRejected = onRejected,
                    )
                }
            }

            val recentSearches by settingsManager.recentSearchesFlow()
                .collectAsState(initial = emptyList())

            val onGameQuickPlay = { game: Game ->
                val isResumed = navController.currentBackStackEntry?.lifecycle?.currentState ==
                    androidx.lifecycle.Lifecycle.State.RESUMED
                if (isResumed && SystemClock.uptimeMillis() - lastDestinationChangeMs >= 250L) {
                    launchGamePlay(game)
                }
            }

            val onGameClick = { game: Game ->
                val isResumed = navController.currentBackStackEntry?.lifecycle?.currentState ==
                    androidx.lifecycle.Lifecycle.State.RESUMED
                if (isResumed && SystemClock.uptimeMillis() - lastDestinationChangeMs >= 250L) {
                    if (directPlayOnTap) {
                        launchGamePlay(game)
                    } else {
                        launchTransitionController.clearPreparedSource()
                        navController.navigateToGameDetails(game.id)
                    }
                }
            }

            val onGameFavoriteToggle = { game: Game, isFavorite: Boolean ->
                gameInteractor.onFavoriteToggle(game, isFavorite)
            }

            var showBatchScrapeDialog by remember { mutableStateOf(false) }
            var showBatchScrapeAllDialog by remember { mutableStateOf(false) }
            var metaSystemForScrape by remember { mutableStateOf<MetaSystemID?>(null) }
            var overwriteExistingScrape by remember { mutableStateOf(false) }
            var isSystemSearchActive by remember { mutableStateOf(false) }
            var systemSearchQuery by remember { mutableStateOf("") }
            var isFavoritesSearchActive by remember { mutableStateOf(false) }
            var favoritesSearchQuery by remember { mutableStateOf("") }
            var isSettingsSearchActive by remember { mutableStateOf(false) }
            var settingsSearchQuery by remember { mutableStateOf("") }
            var selectedSystemGenres by remember { mutableStateOf<Set<String>>(emptySet()) }
            var selectedSystemFamily by remember { mutableStateOf<String?>(null) }
            var selectedSystemYear by remember { mutableStateOf<String?>(null) }
            var selectedSystemRating by remember { mutableStateOf<Float?>(null) }
            var selectedSystemTopStaff by remember { mutableStateOf(false) }
            var showSortDialog by remember { mutableStateOf(false) }
            var showGridColumnsDialog by remember { mutableStateOf(false) }
            var gameForCollectionDialog by remember { mutableStateOf<Game?>(null) }

            val sortOrderKey by settingsManager.gameSortOrderFlow()
                .collectAsState(initial = GameSortOrder.NAME_ASC.name)
            val scraperMode by settingsManager.scraperModeFlow()
                .collectAsState(initial = SettingsManager.SCRAPER_MODE_AUTOMATIC)
            val isScrapingEnabled = !scraperMode.equals(SettingsManager.SCRAPER_MODE_DISABLED, ignoreCase = true)
            val currentSortOrder = remember(sortOrderKey) {
                GameSortOrder.fromKey(sortOrderKey)
            }

            val initialGameViewMode = remember { settingsManager.currentGameViewMode() }
            val gameViewMode by settingsManager.gameViewModeFlow()
                .collectAsState(initial = initialGameViewMode)
            val isGridView = gameViewMode.equals("GRID", ignoreCase = true)

            val initialHandheldCompactMode = remember { settingsManager.currentHandheldCompactMode() }
            val handheldCompactMode by settingsManager.handheldCompactModeFlow()
                .collectAsState(initial = initialHandheldCompactMode)
            val initialFullscreenMode = remember { UiFullscreenMode.readMode(applicationContext) }
            val uiFullscreenMode by settingsManager.uiFullscreenModeFlow()
                .collectAsState(initial = initialFullscreenMode)
            val initialAvoidDisplayCutout = remember { settingsManager.isAvoidDisplayCutoutNow() }
            val avoidDisplayCutout by settingsManager.avoidDisplayCutoutFlow()
                .collectAsState(initial = initialAvoidDisplayCutout)
            val initialOriginalCoverGrid = remember { settingsManager.isOriginalCoverGridEnabled() }
            val originalCoverGrid by settingsManager.originalCoverGridFlow()
                .collectAsState(initial = initialOriginalCoverGrid)
            val initialGridColumnsPortrait = remember { settingsManager.currentGridColumnsPortrait() }
            val gridColumnsPortrait by settingsManager.gridColumnsPortraitFlow()
                .collectAsState(initial = initialGridColumnsPortrait)
            val initialGridColumnsLandscape = remember { settingsManager.currentGridColumnsLandscape() }
            val gridColumnsLandscape by settingsManager.gridColumnsLandscapeFlow()
                .collectAsState(initial = initialGridColumnsLandscape)
            val initialUseCarouselView = remember { settingsManager.isCarouselViewNow() }
            val useCarouselView by settingsManager.carouselViewFlow()
                .collectAsState(initial = initialUseCarouselView)
            val initialAmoledSystemTray = remember { settingsManager.isAmoledSystemTrayNow() }
            val amoledSystemTray by settingsManager.amoledSystemTrayFlow()
                .collectAsState(initial = initialAmoledSystemTray)
            var selectedCarouselSystemKey by rememberSaveable { mutableStateOf<String?>(null) }

            LaunchedEffect(useCarouselView) {
                if (!useCarouselView) {
                    selectedCarouselSystemKey = null
                }
            }
            val layoutConfig =
                rememberMainLayoutConfig(
                    handheldCompactMode = handheldCompactMode,
                    uiFullscreenMode = uiFullscreenMode,
                    avoidDisplayCutout = avoidDisplayCutout,
                    originalCoverGrid = originalCoverGrid,
                    gridColumnsPortrait = gridColumnsPortrait,
                    gridColumnsLandscape = gridColumnsLandscape,
                )

            LaunchedEffect(layoutConfig.isFullscreen) {
                isUiFullscreenEnabled = layoutConfig.isFullscreen
                applySystemBarsVisibility(layoutConfig.isFullscreen)
            }
            val showTopNavigationTabs = layoutConfig.useTopBarNavigation && currentRoute.showBottomNavigation
            val hideTopBarOnScroll by settingsManager.hideTopBarOnScrollFlow()
                .collectAsState(initial = true)
            val canCollapseTopBar =
                hideTopBarOnScroll &&
                    currentRoute.showBottomNavigation &&
                    currentRoute != MainRoute.SEARCH &&
                    !isSystemSearchActive &&
                    !isFavoritesSearchActive
            val topBarState = rememberTopAppBarState()
            val topBarScrollBehavior =
                if (canCollapseTopBar) {
                    TopAppBarDefaults.enterAlwaysScrollBehavior(topBarState)
                } else {
                    null
                }

            LaunchedEffect(currentRoute, canCollapseTopBar) {
                topBarState.heightOffset = 0f
            }

            LaunchedEffect(currentRoute) {
                if (currentRoute != MainRoute.SEARCH && currentRoute != MainRoute.GAME_DETAILS) {
                    mainViewModel.changeQueryString("")
                }
                val keepCarouselGamesState =
                    currentRoute == MainRoute.SYSTEMS && useCarouselView && selectedCarouselSystemKey != null
                if (currentRoute != MainRoute.SYSTEM_GAMES && !keepCarouselGamesState && currentRoute != MainRoute.GAME_DETAILS) {
                    isSystemSearchActive = false
                    systemSearchQuery = ""
                    selectedSystemGenres = emptySet()
                    selectedSystemFamily = null
                    selectedSystemYear = null
                    selectedSystemRating = null
                    selectedSystemTopStaff = false
                }
                if (currentRoute != MainRoute.FAVORITES && currentRoute != MainRoute.GAME_DETAILS) {
                    isFavoritesSearchActive = false
                    favoritesSearchQuery = ""
                }
                if (currentRoute.root != MainRoute.SETTINGS) {
                    isSettingsSearchActive = false
                    settingsSearchQuery = ""
                }
            }

            BackHandler(
                enabled =
                    (
                        currentRoute == MainRoute.SYSTEM_GAMES ||
                            (currentRoute == MainRoute.SYSTEMS && useCarouselView && selectedCarouselSystemKey != null)
                        ) && isSystemSearchActive,
            ) {
                isSystemSearchActive = false
                systemSearchQuery = ""
            }

            BackHandler(enabled = currentRoute == MainRoute.FAVORITES && isFavoritesSearchActive) {
                isFavoritesSearchActive = false
                favoritesSearchQuery = ""
            }

            BackHandler(enabled = currentRoute == MainRoute.SETTINGS && isSettingsSearchActive) {
                isSettingsSearchActive = false
                settingsSearchQuery = ""
            }

            val onScrapePlatformPressed = {
                val metaSystemIdArg =
                    if (currentRoute == MainRoute.SYSTEMS && useCarouselView && selectedCarouselSystemKey != null) {
                        if (selectedCarouselSystemKey == "ALL_SYSTEMS") GamesViewModel.ALL_SYSTEMS_ID else selectedCarouselSystemKey
                    } else {
                        navBackStackEntry.value?.arguments?.getString("metaSystemId")
                    }
                if (metaSystemIdArg == GamesViewModel.ALL_SYSTEMS_ID) {
                    showBatchScrapeAllDialog = true
                } else {
                    val meta = runCatching {
                        MetaSystemID.valueOf(metaSystemIdArg ?: "")
                    }.getOrNull()
                    if (meta != null) {
                        metaSystemForScrape = meta
                        showBatchScrapeDialog = true
                    }
                }
            }

            val onCancelScrapePlatform = {
                BatchScraperScheduler.cancelBatchScrape(applicationContext)
                Toast.makeText(
                    applicationContext,
                    getString(R.string.toast_scrape_cancelled),
                    Toast.LENGTH_SHORT,
                ).show()
            }

            val mainUIState =
                mainViewModel.state
                    .collectAsState(MainViewModel.UiState())
                    .value

            val currentSystemTitle =
                remember(currentRoute, navBackStackEntry.value, useCarouselView, selectedCarouselSystemKey) {
                    if (currentRoute == MainRoute.SYSTEM_GAMES) {
                        val metaSystemIdArg = navBackStackEntry.value?.arguments?.getString("metaSystemId")
                        if (metaSystemIdArg == GamesViewModel.ALL_SYSTEMS_ID) {
                            getString(R.string.system_all_games_title)
                        } else {
                            runCatching { MetaSystemID.valueOf(metaSystemIdArg ?: "") }
                                .getOrNull()
                                ?.titleResId
                                ?.let { getString(it) }
                        }
                    } else if (currentRoute == MainRoute.SYSTEMS && useCarouselView && selectedCarouselSystemKey != null) {
                        if (selectedCarouselSystemKey == "ALL_SYSTEMS") {
                            getString(R.string.system_all_games_title)
                        } else {
                            runCatching { MetaSystemID.valueOf(selectedCarouselSystemKey ?: "") }
                                .getOrNull()
                                ?.titleResId
                                ?.let { getString(it) }
                        }
                    } else if (currentRoute == MainRoute.SETTINGS_CORE_SETTINGS_DETAIL) {
                    val systemIdArg = navBackStackEntry.value?.arguments?.getString("systemId")
                    runCatching { GameSystem.findById(systemIdArg ?: "") }
                        .getOrNull()
                        ?.titleResId
                        ?.let { getString(it) }
                } else {
                    null
                }
            }

            val focusManager = LocalFocusManager.current
            val inputModeManager = LocalInputModeManager.current
            val softwareKeyboardController = LocalSoftwareKeyboardController.current

            var searchFocusRequestToken by remember { mutableStateOf(0) }
            val focusSearch = { searchFocusRequestToken++ }

            val uiShortcutsMap by inputDeviceManager.getUiNavigationShortcutsObservable()
                .collectAsState(initial = null)
            val allUiShortcuts = uiShortcutsMap

            var focusDestinationToken by remember { mutableIntStateOf(0) }
            var pendingFocusTargetRoute by remember { mutableStateOf<MainRoute?>(null) }
            var navHostHasFocus by remember { mutableStateOf(false) }
            var topBarHasFocus by remember { mutableStateOf(false) }
            val navHostFocusRequester = remember { FocusRequester() }

            LaunchedEffect(currentRoute.showTopBar) {
                if (!currentRoute.showTopBar) {
                    topBarHasFocus = false
                }
            }

            fun activeMainRoute(): MainRoute =
                navController.currentBackStackEntry?.destination?.route
                    ?.let { MainRoute.findByRoute(it) }
                    ?: MainRoute.HOME

            fun navigateToTopLevel(
                targetRoute: MainRoute,
                restoreTabState: Boolean = true,
                focusDestination: Boolean = false,
            ) {
                val activeRoute = activeMainRoute()
                if (activeRoute == targetRoute) {
                    return
                }
                isSystemSearchActive = false
                systemSearchQuery = ""
                isFavoritesSearchActive = false
                favoritesSearchQuery = ""
                isSettingsSearchActive = false
                settingsSearchQuery = ""
                focusManager.clearFocus(force = true)
                softwareKeyboardController?.hide()
                controllerNavigation.dismissLetterOverlay()
                navigateTopLevelDestination(
                    navController,
                    targetRoute.route,
                    restoreTabState && activeRoute.root != targetRoute,
                )
                if (focusDestination) {
                    pendingFocusTargetRoute = targetRoute
                    focusDestinationToken++
                } else {
                    pendingFocusTargetRoute = null
                }
            }

            LaunchedEffect(currentRoute) {
                if (!currentRoute.isTopLevelRoute &&
                    currentRoute != MainRoute.GAME_DETAILS &&
                    inputModeManager.inputMode != InputMode.Touch &&
                    pendingFocusTargetRoute == null
                ) {
                    pendingFocusTargetRoute = currentRoute
                    focusDestinationToken++
                }
            }

            @OptIn(ExperimentalComposeUiApi::class)
            LaunchedEffect(focusDestinationToken) {
                val targetRoute = pendingFocusTargetRoute ?: return@LaunchedEffect
                if (focusDestinationToken == 0) return@LaunchedEffect
                repeat(15) {
                    withFrameNanos { }
                    if (pendingFocusTargetRoute != targetRoute) return@LaunchedEffect
                    if (activeMainRoute() == targetRoute) {
                        runCatching {
                            inputModeManager.requestInputMode(InputMode.Keyboard)
                            navHostFocusRequester.requestFocus()
                        }
                        if (navHostHasFocus) {
                            pendingFocusTargetRoute = null
                            return@LaunchedEffect
                        }
                    }
                }
                pendingFocusTargetRoute = null
            }

            val scrollStickMode = settingsManager.controllerScrollStickFlow()
                .collectAsState(initial = ControllerScrollStickMode.RIGHT)
                .value

            LaunchedEffect(scrollStickMode) {
                controllerNavigation.scrollStickMode = scrollStickMode
            }

            fun resolveUiShortcuts(device: InputDevice): List<UiNavigationShortcut> {
                val loadedShortcuts = allUiShortcuts
                if (loadedShortcuts == null) {
                    return UiNavigationShortcutType.entries.mapNotNull { UiNavigationShortcut.getDefault(device, it) }
                }
                val descriptor = device.descriptor
                return loadedShortcuts.entries
                    .firstOrNull { it.key.descriptor == descriptor }
                    ?.value
                    .orEmpty()
            }

            val currentOnTabStep by rememberUpdatedState(
                newValue = { delta: Int ->
                    val activeRoute = activeMainRoute()
                    val currentIdx = MainRoute.topLevelRoutes.indexOf(activeRoute.root)
                    if (currentIdx < 0) {
                        false
                    } else {
                        val nextIdx = (currentIdx + delta).mod(MainRoute.topLevelRoutes.size)
                        navigateToTopLevel(
                            targetRoute = MainRoute.topLevelRoutes[nextIdx],
                            focusDestination = true,
                        )
                        true
                    }
                },
            )

            val onUiShortcut by rememberUpdatedState(
                newValue = { keyCode: Int, device: InputDevice? ->
                    if (device == null) {
                        false
                    } else {
                        val matching = resolveUiShortcuts(device).firstOrNull { keyCode in it.keys }
                        when (matching?.type) {
                            UiNavigationShortcutType.PREVIOUS_TAB -> currentOnTabStep(-1)
                            UiNavigationShortcutType.NEXT_TAB -> currentOnTabStep(+1)
                            UiNavigationShortcutType.SEARCH -> {
                                if (activeMainRoute() == MainRoute.SEARCH) {
                                    focusSearch()
                                } else {
                                    val hasQuery = mainUIState.searchQuery.isNotEmpty()
                                    navigateToTopLevel(
                                        targetRoute = MainRoute.SEARCH,
                                        focusDestination = hasQuery,
                                    )
                                    if (!hasQuery) {
                                        focusSearch()
                                    }
                                }
                                true
                            }
                            UiNavigationShortcutType.HOME,
                            UiNavigationShortcutType.FAVORITES,
                            UiNavigationShortcutType.SYSTEMS,
                            UiNavigationShortcutType.SETTINGS,
                            -> {
                                navigateToTopLevel(
                                    targetRoute = mainRouteFor(matching.type),
                                    focusDestination = true,
                                )
                                true
                            }
                            UiNavigationShortcutType.QUICK_JUMP_PREV,
                            UiNavigationShortcutType.QUICK_JUMP_NEXT,
                            null,
                            -> false
                        }
                    }
                },
            )

            val currentQuickJumpDirection by rememberUpdatedState(
                newValue = { keyCode: Int, device: InputDevice? ->
                    if (device == null) {
                        0
                    } else {
                        val matching = resolveUiShortcuts(device).firstOrNull { keyCode in it.keys }
                        when (matching?.type) {
                            UiNavigationShortcutType.QUICK_JUMP_PREV -> -1
                            UiNavigationShortcutType.QUICK_JUMP_NEXT -> +1
                            else -> 0
                        }
                    }
                },
            )

            DisposableEffect(controllerNavigation) {
                controllerNavigation.onUiShortcut = { keyCode, device ->
                    onUiShortcut(keyCode, device)
                }
                controllerNavigation.onQuickJumpDirection = { keyCode, device ->
                    currentQuickJumpDirection(keyCode, device)
                }
                onDispose {
                    controllerNavigation.onUiShortcut = null
                    controllerNavigation.onQuickJumpDirection = null
                }
            }

            val skipTopLevelFocus = currentRoute.isTopLevelRoute
            val onNavigateTopLevelFromUi: (MainRoute) -> Unit = { targetRoute ->
                navigateToTopLevel(
                    targetRoute = targetRoute,
                    restoreTabState = currentRoute.root != targetRoute,
                    focusDestination = inputModeManager.inputMode != InputMode.Touch,
                )
            }

            val anyActivityModalOpen =
                selectedGameState.value != null ||
                    showBatchScrapeDialog ||
                    showBatchScrapeAllDialog ||
                    showSortDialog ||
                    showGridColumnsDialog ||
                    gameForCollectionDialog != null ||
                    availableUpdate != null ||
                    showMissingCoresDialog ||
                    showCoreDownloadFailuresDialog

            LaunchedEffect(anyActivityModalOpen) {
                controllerNavigation.externalBlockActive = anyActivityModalOpen
                if (anyActivityModalOpen) {
                    controllerNavigation.clearTransientInput()
                }
            }

            @OptIn(ExperimentalComposeUiApi::class)
            val currentOnControllerInput by rememberUpdatedState(
                newValue = {
                    runCatching { inputModeManager.requestInputMode(InputMode.Keyboard) }
                    Unit
                },
            )

            @OptIn(ExperimentalComposeUiApi::class)
            val currentEnsureInitialContentFocus by rememberUpdatedState(
                newValue = {
                    if (!navHostHasFocus &&
                        !topBarHasFocus &&
                        !controllerNavigation.isBlocked &&
                        !controllerNavigation.isTextInputFocused
                    ) {
                        runCatching { inputModeManager.requestInputMode(InputMode.Keyboard) }
                        runCatching { navHostFocusRequester.requestFocus() }
                        navHostHasFocus
                    } else {
                        false
                    }
                },
            )

            @OptIn(ExperimentalComposeUiApi::class)
            val currentOnDirectionalKey by rememberUpdatedState(
                newValue = { dpadKeyCode: Int ->
                    runCatching { inputModeManager.requestInputMode(InputMode.Keyboard) }
                    if (!currentEnsureInitialContentFocus()) {
                        val now = SystemClock.uptimeMillis()
                        val downEvent =
                            KeyEvent(
                                now,
                                now,
                                KeyEvent.ACTION_DOWN,
                                dpadKeyCode,
                                0,
                                0,
                                -1,
                                0,
                                0,
                                InputDevice.SOURCE_DPAD,
                            )
                        val upEvent =
                            KeyEvent(
                                now,
                                now,
                                KeyEvent.ACTION_UP,
                                dpadKeyCode,
                                0,
                                0,
                                -1,
                                0,
                                0,
                                InputDevice.SOURCE_DPAD,
                            )
                        super@MainActivity.dispatchKeyEvent(downEvent)
                        super@MainActivity.dispatchKeyEvent(upEvent)
                    }
                },
            )

            DisposableEffect(controllerNavigation) {
                controllerNavigation.onTabStep = { delta -> currentOnTabStep(delta) }
                controllerNavigation.onControllerInput = { currentOnControllerInput() }
                controllerNavigation.onEnsureInitialContentFocus = { currentEnsureInitialContentFocus() }
                controllerNavigation.onDirectionalKey = { dpadKey -> currentOnDirectionalKey(dpadKey) }
                controllerNavigation.onRequireNameSortHint = {
                    Toast.makeText(
                        this@MainActivity,
                        getString(R.string.controller_letter_jump_requires_name_sort),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                onDispose {
                    controllerNavigation.onTabStep = null
                    controllerNavigation.onControllerInput = null
                    controllerNavigation.onEnsureInitialContentFocus = null
                    controllerNavigation.onDirectionalKey = null
                    controllerNavigation.onRequireNameSortHint = null
                }
            }

            ControllerNavigationEffects(controllerNavigation)

            CompositionLocalProvider(
                LocalMainLayoutConfig provides layoutConfig,
                LocalImmersiveUi provides layoutConfig.isFullscreen,
                LocalControllerNavigationState provides controllerNavigation,
                LocalGameLaunchTransition provides launchTransitionController,
                LocalAmoledSystemTray provides amoledSystemTray,
            ) {
            Box(modifier = Modifier.fillMaxSize()) {
            MainAdaptiveScaffold(
                layoutConfig = layoutConfig,
                currentRoute = currentRoute,
                topBarScrollBehavior = topBarScrollBehavior,
                topBar = {
                    if (currentRoute.showTopBar) {
                        Box(modifier = Modifier.onFocusChanged { topBarHasFocus = it.hasFocus }) {
                            MainTopBar(
                                currentRoute = currentRoute,
                                navController = navController,
                                mainUIState = mainUIState,
                                titleOverride = currentSystemTitle,
                                onUpdateQueryString = { mainViewModel.changeQueryString(it) },
                                onSearchSubmit = { settingsManager.addRecentSearch(mainUIState.searchQuery) },
                                onScrapePlatformPressed = onScrapePlatformPressed,
                                onScrapeAllPlatformsPressed = { showBatchScrapeAllDialog = true },
                                onCancelScrapePlatform = onCancelScrapePlatform,
                                isSystemSearchActive = isSystemSearchActive,
                                systemSearchQuery = systemSearchQuery,
                                onSystemSearchToggle = { active ->
                                    isSystemSearchActive = active
                                    if (!active) systemSearchQuery = ""
                                },
                                onSystemSearchQueryChange = { systemSearchQuery = it },
                                isFavoritesSearchActive = isFavoritesSearchActive,
                                favoritesSearchQuery = favoritesSearchQuery,
                                onFavoritesSearchToggle = { active ->
                                    isFavoritesSearchActive = active
                                    if (!active) favoritesSearchQuery = ""
                                },
                                onFavoritesSearchQueryChange = { favoritesSearchQuery = it },
                                isSettingsSearchActive = isSettingsSearchActive,
                                settingsSearchQuery = settingsSearchQuery,
                                onSettingsSearchToggle = { active ->
                                    isSettingsSearchActive = active
                                    if (!active) settingsSearchQuery = ""
                                },
                                onSettingsSearchQueryChange = { settingsSearchQuery = it },
                                onSortPressed = { showSortDialog = true },
                                isGridView = isGridView,
                                onToggleViewMode = {
                                    settingsManager.setGameViewMode(if (isGridView) "LIST" else "GRID")
                                },
                                onSelectCarouselView = {
                                    val metaSystemIdArg = navBackStackEntry.value?.arguments?.getString("metaSystemId")
                                    val targetCarouselKey =
                                        if (metaSystemIdArg == GamesViewModel.ALL_SYSTEMS_ID) {
                                            "ALL_SYSTEMS"
                                        } else {
                                            metaSystemIdArg
                                        }
                                    settingsManager.setCarouselView(true)
                                    selectedCarouselSystemKey = targetCarouselKey
                                    navController.popBackStack(MainRoute.SYSTEMS.route, inclusive = false)
                                },
                                onExitCarouselToViewMode = { useGrid ->
                                    val activeKey = selectedCarouselSystemKey
                                    settingsManager.setGameViewMode(if (useGrid) "GRID" else "LIST")
                                    settingsManager.setCarouselView(false)
                                    selectedCarouselSystemKey = null
                                    val routeId =
                                        if (activeKey == "ALL_SYSTEMS") {
                                            GamesViewModel.ALL_SYSTEMS_ID
                                        } else {
                                            activeKey
                                        }
                                    if (!routeId.isNullOrBlank()) {
                                        navController.navigate("systems/$routeId") {
                                            launchSingleTop = true
                                        }
                                    }
                                },
                                scrollBehavior = topBarScrollBehavior,
                                showTopNavigationTabs = showTopNavigationTabs,
                                compactMode = layoutConfig.useCompactTopBar,
                                isCompactCoverGrid = layoutConfig.compactCoverOnlyGrid,
                                onToggleCompactCoverGrid = {
                                    val nextMode =
                                        if (layoutConfig.compactCoverOnlyGrid) {
                                            HandheldCompactMode.OFF
                                        } else {
                                            HandheldCompactMode.ALWAYS
                                        }
                                    settingsManager.setHandheldCompactMode(nextMode)
                                },
                                isOriginalCoverGrid = layoutConfig.originalCoverGrid,
                                onToggleOriginalCoverGrid = {
                                    settingsManager.setOriginalCoverGrid(!layoutConfig.originalCoverGrid)
                                },
                                onGridColumnsPressed = { showGridColumnsDialog = true },
                                isScrapingEnabled = isScrapingEnabled,
                                isCarouselSystemExpanded =
                                    currentRoute == MainRoute.SYSTEMS && useCarouselView && selectedCarouselSystemKey != null,
                                onCloseCarouselSystem = {
                                    selectedCarouselSystemKey = null
                                    isSystemSearchActive = false
                                    systemSearchQuery = ""
                                },
                                onNavigateTopLevel = onNavigateTopLevelFromUi,
                                skipFocus = skipTopLevelFocus,
                                searchFocusRequestToken = searchFocusRequestToken,
                                onSearchFocusRequestHandled = { searchFocusRequestToken = 0 },
                            )
                        }
                    }
                },
                bottomBar = {
                    if (!layoutConfig.useTopBarNavigation && currentRoute.showBottomNavigation) {
                        MainNavigationBar(
                            currentRoute = currentRoute,
                            navController = navController,
                            skipFocus = skipTopLevelFocus,
                            onNavigateTopLevel = onNavigateTopLevelFromUi,
                        )
                    }
                },
            ) { padding ->
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .focusRequester(navHostFocusRequester)
                            .onFocusChanged { navHostHasFocus = it.hasFocus },
                ) {
                    NavHost(
                    modifier = Modifier.fillMaxSize(),
                    navController = navController,
                    startDestination = MainRoute.HOME.route,
                    enterTransition = { fadeIn(animationSpec = tween(180)) },
                    exitTransition = { fadeOut(animationSpec = tween(180)) },
                ) {
                    composable(MainRoute.HOME) {
                        HomeScreen(
                            modifier = Modifier.padding(padding),
                            viewModel =
                                viewModel(
                                    factory =
                                        HomeViewModel.Factory(
                                            applicationContext,
                                            retrogradeDb,
                                            coresSelection,
                                        ),
                                ),
                            showQuickPlayButton = gridQuickPlay,
                            onGameClick = onGameClick,
                            onGamePlay = onGameQuickPlay,
                            onGameLongClick = onGameLongClick,
                            onGameFavoriteToggle = onGameFavoriteToggle,
                            onOpenCoreSelection = { navController.navigateToRoute(MainRoute.SETTINGS_CORES_SELECTION) },
                            onOpenAppearanceSettings = { navController.navigateToRoute(MainRoute.SETTINGS_APPEARANCE) },
                            missingCoresCount = missingCoresCardCount,
                            onDownloadMissingCores = { mainViewModel.onDownloadMissingCoresFromCard() },
                            onDismissMissingCores = { mainViewModel.onDismissMissingCoresCard() },
                            coreUpdatesCount = coreUpdatesCardCount,
                            onOpenCoreUpdates = { navController.navigateToCoresSelection(tab = 1) },
                            onDismissCoreUpdates = { mainViewModel.onDismissCoreUpdatesCard() },
                        )
                    }
                    composable(MainRoute.FAVORITES) {
                        FavoritesScreen(
                            modifier = Modifier.padding(padding),
                            viewModel =
                                viewModel(
                                    factory = FavoritesViewModel.Factory(retrogradeDb),
                                ),
                            searchQuery = favoritesSearchQuery,
                            sortOrder = currentSortOrder,
                            isGridView = isGridView,
                            showQuickPlayButton = gridQuickPlay,
                            onGameClick = onGameClick,
                            onGameQuickPlay = onGameQuickPlay,
                            onGameLongClick = onGameLongClick,
                            onGameFavoriteToggle = onGameFavoriteToggle,
                        )
                    }
                    composable(MainRoute.SEARCH) {
                        SearchScreen(
                            modifier = Modifier.padding(padding),
                            viewModel =
                                viewModel(
                                    factory = SearchViewModel.Factory(retrogradeDb),
                                ),
                            searchQuery = mainUIState.searchQuery,
                            recentSearches = recentSearches,
                            showQuickPlayButton = gridQuickPlay,
                            onRecentSearchClick = { query ->
                                mainViewModel.changeQueryString(query)
                                settingsManager.addRecentSearch(query)
                            },
                            onRemoveRecentSearch = { query -> settingsManager.removeRecentSearch(query) },
                            onClearRecentSearches = { settingsManager.clearRecentSearches() },
                            onSaveRecentSearch = { query -> settingsManager.addRecentSearch(query) },
                            onGameClick = onGameClick,
                            onGameQuickPlay = onGameQuickPlay,
                            onGameLongClick = onGameLongClick,
                            onGameFavoriteToggle = onGameFavoriteToggle,
                        )
                    }
                    composable(MainRoute.SYSTEMS) {
                        MetaSystemsScreen(
                            modifier = if (useCarouselView) Modifier.fillMaxSize() else Modifier.padding(padding),
                            navController = navController,
                            viewModel =
                                viewModel(
                                    factory =
                                        MetaSystemsViewModel.Factory(
                                            retrogradeDb,
                                            applicationContext,
                                        ),
                                ),
                            useCarouselView = useCarouselView,
                            selectedCarouselSystemKey = selectedCarouselSystemKey,
                            isSearchActive = isSystemSearchActive,
                            onSelectCarouselSystem = { selected ->
                                val nextKey = selected?.key
                                if (selectedCarouselSystemKey != nextKey || nextKey == null) {
                                    isSystemSearchActive = false
                                    systemSearchQuery = ""
                                    selectedSystemGenres = emptySet()
                                    selectedSystemFamily = null
                                    selectedSystemYear = null
                                    selectedSystemRating = null
                                    selectedSystemTopStaff = false
                                }
                                selectedCarouselSystemKey = nextKey
                            },
                            contentPadding = if (useCarouselView) padding else PaddingValues(),
                            expandedGamesContent = { item ->
                                val metaSystem =
                                    when (item) {
                                        is MetaSystemGridItem.AllSystems -> null
                                        is MetaSystemGridItem.SingleSystem -> item.info.metaSystem
                                    }
                                val systemTitle =
                                    when (item) {
                                        is MetaSystemGridItem.AllSystems ->
                                            getString(R.string.system_all_games_title)
                                        is MetaSystemGridItem.SingleSystem ->
                                            getString(item.info.metaSystem.titleResId)
                                    }
                                val carouselGamesViewModel: GamesViewModel =
                                    viewModel(
                                        key = "carousel_games_view_model_${item.key}",
                                        factory =
                                            GamesViewModel.Factory(
                                                retrogradeDb,
                                                metaSystem,
                                            ),
                                    )
                                GamesCoverflowScreen(
                                    modifier = Modifier.fillMaxSize(),
                                    viewModel = carouselGamesViewModel,
                                    systemTitle = systemTitle,
                                    isSearchActive = isSystemSearchActive,
                                    searchQuery = if (isSystemSearchActive) systemSearchQuery else "",
                                    sortOrder = currentSortOrder,
                                    contentPadding = padding,
                                    onGameClick = onGameClick,
                                    onGameLongClick = onGameLongClick,
                                )
                            },
                        )
                    }
                    composable(MainRoute.SYSTEM_GAMES) { entry ->
                        val metaSystemIdArg = entry.arguments?.getString("metaSystemId")
                        val metaSystem =
                            if (metaSystemIdArg == GamesViewModel.ALL_SYSTEMS_ID) {
                                null
                            } else {
                                MetaSystemID.valueOf(metaSystemIdArg!!)
                            }
                        GamesScreen(
                            modifier = Modifier.padding(padding),
                            viewModel =
                                viewModel(
                                    factory =
                                        GamesViewModel.Factory(
                                            retrogradeDb,
                                            metaSystem,
                                        ),
                                ),
                            searchQuery = if (isSystemSearchActive) systemSearchQuery else "",
                            selectedGenres = selectedSystemGenres,
                            onGenresChange = { selectedSystemGenres = it },
                            selectedFamily = selectedSystemFamily,
                            onClearFamily = { selectedSystemFamily = null },
                            selectedYear = selectedSystemYear,
                            onClearYear = { selectedSystemYear = null },
                            selectedRating = selectedSystemRating,
                            onClearRating = { selectedSystemRating = null },
                            selectedTopStaff = selectedSystemTopStaff,
                            onToggleTopStaff = { selectedSystemTopStaff = !selectedSystemTopStaff },
                            onClearTopStaff = { selectedSystemTopStaff = false },
                            sortOrder = currentSortOrder,
                            isGridView = isGridView,
                            showQuickPlayButton = gridQuickPlay,
                            onGameClick = onGameClick,
                            onGameQuickPlay = onGameQuickPlay,
                            onGameLongClick = onGameLongClick,
                            onGameFavoriteToggle = onGameFavoriteToggle,
                        )
                    }
                    composable(MainRoute.SETTINGS) {
                        SettingsHubScreen(
                            modifier = Modifier.padding(padding),
                            viewModel =
                                viewModel(
                                    factory =
                                        SettingsViewModel.Factory(
                                            applicationContext,
                                            settingsInteractor,
                                            saveSyncManager,
                                            directoriesManager,
                                            dataFolderMigrationManager,
                                            lemuroidLibrary,
                                        ),
                                ),
                            navController = navController,
                            isSettingsSearchActive = isSettingsSearchActive,
                            settingsSearchQuery = settingsSearchQuery,
                            onSearchResultHandled = {
                                isSettingsSearchActive = false
                                settingsSearchQuery = ""
                            },
                            isCheckingUpdates = isCheckingUpdates,
                            onCheckForUpdatesClick = {
                                mainViewModel.checkForUpdatesManual { feedback ->
                                    val message =
                                        when (feedback) {
                                            UpdateCheckFeedback.UpToDate ->
                                                getString(R.string.updater_toast_up_to_date)
                                            UpdateCheckFeedback.NoReleasesFound ->
                                                getString(R.string.updater_toast_no_releases)
                                            is UpdateCheckFeedback.Error ->
                                                getString(R.string.updater_toast_error, feedback.detail)
                                        }
                                    Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show()
                                }
                            },
                        )
                    }
                    composable(MainRoute.SETTINGS_STORAGE) { entry ->
                        val highlightKey = rememberConsumedHighlightKey(entry)
                        StorageSettingsScreen(
                            modifier = Modifier.padding(padding),
                            viewModel =
                                viewModel(
                                    factory =
                                        SettingsViewModel.Factory(
                                            applicationContext,
                                            settingsInteractor,
                                            saveSyncManager,
                                            directoriesManager,
                                            dataFolderMigrationManager,
                                            lemuroidLibrary,
                                        ),
                                ),
                            navController = navController,
                            highlightKey = highlightKey,
                        )
                    }
                    composable(MainRoute.SETTINGS_APPEARANCE) { entry ->
                        val highlightKey = rememberConsumedHighlightKey(entry)
                        AppearanceSettingsScreen(
                            modifier = Modifier.padding(padding),
                            highlightKey = highlightKey,
                        )
                    }
                    composable(MainRoute.SETTINGS_GAMEPLAY) { entry ->
                        val highlightKey = rememberConsumedHighlightKey(entry)
                        GameplaySettingsScreen(
                            modifier = Modifier.padding(padding),
                            highlightKey = highlightKey,
                        )
                    }
                    composable(MainRoute.SETTINGS_DISPLAY) { entry ->
                        val highlightKey = rememberConsumedHighlightKey(entry)
                        DisplaySettingsScreen(
                            modifier = Modifier.padding(padding),
                            highlightKey = highlightKey,
                        )
                    }
                    composable(MainRoute.SETTINGS_CONTROLS) { entry ->
                        val highlightKey = rememberConsumedHighlightKey(entry)
                        ControlsSettingsScreen(
                            modifier = Modifier.padding(padding),
                            navController = navController,
                            highlightKey = highlightKey,
                        )
                    }
                    composable(MainRoute.SETTINGS_SCRAPER) { entry ->
                        val highlightKey = rememberConsumedHighlightKey(entry)
                        ScraperSettingsScreen(
                            modifier = Modifier.padding(padding),
                            viewModel =
                                viewModel(
                                    factory =
                                        SettingsViewModel.Factory(
                                            applicationContext,
                                            settingsInteractor,
                                            saveSyncManager,
                                            directoriesManager,
                                            dataFolderMigrationManager,
                                            lemuroidLibrary,
                                        ),
                                ),
                            highlightKey = highlightKey,
                        )
                    }
                    composable(MainRoute.SETTINGS_RETROACHIEVEMENTS) { entry ->
                        val highlightKey = rememberConsumedHighlightKey(entry)
                        RetroAchievementsSettingsScreen(
                            modifier = Modifier.padding(padding),
                            highlightKey = highlightKey,
                        )
                    }
                    composable(MainRoute.SETTINGS_SYSTEM) { entry ->
                        val highlightKey = rememberConsumedHighlightKey(entry)
                        SystemSettingsScreen(
                            modifier = Modifier.padding(padding),
                            viewModel =
                                viewModel(
                                    factory =
                                        SettingsViewModel.Factory(
                                            applicationContext,
                                            settingsInteractor,
                                            saveSyncManager,
                                            directoriesManager,
                                            dataFolderMigrationManager,
                                            lemuroidLibrary,
                                        ),
                                ),
                            navController = navController,
                            highlightKey = highlightKey,
                        )
                    }
                    composable(MainRoute.SETTINGS_ADVANCED) { entry ->
                        val highlightKey = rememberConsumedHighlightKey(entry)
                        AdvancedSettingsScreen(
                            modifier = Modifier.padding(padding),
                            viewModel =
                                viewModel(
                                    factory =
                                        AdvancedSettingsViewModel.Factory(
                                            applicationContext,
                                            settingsInteractor,
                                        ),
                                ),
                            navController = navController,
                            highlightKey = highlightKey,
                            onResetSettings = {
                                isSettingsSearchActive = false
                                settingsSearchQuery = ""
                            },
                        )
                    }
                    composable(MainRoute.SETTINGS_LOGS) {
                        LogsConsoleScreen(
                            modifier = Modifier.padding(padding),
                            viewModel =
                                viewModel(
                                    factory =
                                        AdvancedSettingsViewModel.Factory(
                                            applicationContext,
                                            settingsInteractor,
                                        ),
                                ),
                        )
                    }
                    composable(MainRoute.SETTINGS_BIOS) { entry ->
                        val highlightKey = rememberConsumedHighlightKey(entry)
                        BiosScreen(
                            modifier = Modifier.padding(padding),
                            viewModel =
                                viewModel(
                                    factory = BiosSettingsViewModel.Factory(biosManager, directoriesManager),
                                ),
                            highlightKey = highlightKey,
                        )
                    }
                    composable(MainRoute.SETTINGS_CORES_SELECTION) { entry ->
                        val initialTab = entry.arguments?.getInt("tab") ?: 0
                        CoresSelectionScreen(
                            modifier = Modifier.padding(padding),
                            viewModel =
                                viewModel(
                                    factory =
                                        CoresSelectionViewModel.Factory(
                                            applicationContext,
                                            coresSelection,
                                            coreUpdater,
                                            directoriesManager,
                                        ),
                                ),
                            initialTab = initialTab,
                        )
                    }
                    composable(MainRoute.SETTINGS_CORE_SETTINGS) { entry ->
                        val highlightKey = rememberConsumedHighlightKey(entry)
                        CoreSettingsScreen(
                            modifier = Modifier.padding(padding),
                            viewModel =
                                viewModel(
                                    factory =
                                        CoreSettingsViewModel.Factory(
                                            applicationContext,
                                            coresSelection,
                                            directoriesManager,
                                            retrogradeDb,
                                        ),
                                ),
                            navController = navController,
                            highlightKey = highlightKey,
                        )
                    }
                    composable(MainRoute.SETTINGS_CORE_SETTINGS_DETAIL) { entry ->
                        val systemId = entry.arguments?.getString("systemId") ?: return@composable
                        val coreId = entry.arguments?.getString("coreId")
                        CoreSettingsDetailScreen(
                            modifier = Modifier.padding(padding),
                            systemId = systemId,
                            initialCoreName = coreId,
                            viewModel =
                                viewModel(
                                    factory =
                                        CoreSettingsViewModel.Factory(
                                            applicationContext,
                                            coresSelection,
                                            directoriesManager,
                                            retrogradeDb,
                                        ),
                                ),
                        )
                    }
                    composable(MainRoute.SETTINGS_INPUT_DEVICES) {
                        InputDevicesSettingsScreen(
                            modifier = Modifier.padding(padding),
                            viewModel =
                                viewModel(
                                    factory =
                                        InputDevicesSettingsViewModel.Factory(
                                            applicationContext,
                                            inputDeviceManager,
                                        ),
                                ),
                        )
                    }
                    composable(MainRoute.SETTINGS_SAVE_SYNC) {
                        SaveSyncSettingsScreen(
                            modifier = Modifier.padding(padding),
                            viewModel =
                                viewModel(
                                    factory =
                                        SaveSyncSettingsViewModel.Factory(
                                            application,
                                            saveSyncManager,
                                        ),
                                 ),
                        )
                    }
                    composable(MainRoute.SETTINGS_BACKUP_RESTORE) {
                        BackupRestoreSettingsScreen(
                            modifier = Modifier.padding(padding),
                            viewModel =
                                viewModel(
                                    factory =
                                        BackupRestoreViewModel.Factory(
                                            application,
                                            backupManager,
                                        ),
                                ),
                        )
                    }
                    composable(MainRoute.SETTINGS_OVERLAYS) {
                        OverlayManagerPanel(
                            gameId = null,
                            systemId = null,
                            showTvOption = true,
                            modifier = Modifier.padding(padding),
                        )
                    }
                    composable(MainRoute.SETTINGS_ABOUT) {
                        AboutScreen(
                            modifier = Modifier.padding(padding),
                        )
                    }
                    composable(MainRoute.GAME_DETAILS) { entry ->
                        val gameId = entry.arguments?.getInt("gameId") ?: return@composable
                        GameDetailScreen(
                            modifier = Modifier.fillMaxSize(),
                            viewModel =
                                viewModel(
                                    factory =
                                        GameDetailViewModel.Factory(
                                            gameId = gameId,
                                            retrogradeDb = retrogradeDb,
                                            settingsManager = settingsManager,
                                            appContext = applicationContext,
                                        ),
                                ),
                            onBack = { navController.popBackStack() },
                            onPlayGame = launchGamePlay,
                            onOpenCheats = { startActivity(GameCheatsActivity.newIntent(this@MainActivity, it)) },
                            onSystemClick = { clickedGame ->
                                selectedSystemGenres = emptySet()
                                selectedSystemFamily = null
                                selectedSystemYear = null
                                selectedSystemRating = null
                                selectedSystemTopStaff = false
                                isSystemSearchActive = false
                                systemSearchQuery = ""
                                val targetMetaId = MetaSystemID.values().firstOrNull { m ->
                                    m.systemIDs.any { it.dbname == clickedGame.systemId }
                                }?.name
                                if (targetMetaId != null) {
                                    val prevEntry = navController.previousBackStackEntry
                                    if (prevEntry?.destination?.route == MainRoute.SYSTEM_GAMES.route &&
                                        prevEntry.arguments?.getString("metaSystemId") == targetMetaId
                                    ) {
                                        navController.popBackStack()
                                    } else {
                                        navController.navigate(
                                            MainRoute.SYSTEM_GAMES.route.replace("{metaSystemId}", targetMetaId),
                                        )
                                    }
                                }
                            },
                            onChipFilterSelected = { clickedGame, filter, allSystems ->
                                isSystemSearchActive = false
                                systemSearchQuery = ""
                                when (filter) {
                                    is DetailChipFilter.Genre -> {
                                        selectedSystemGenres = setOf(filter.genre)
                                        selectedSystemFamily = null
                                        selectedSystemYear = null
                                        selectedSystemRating = null
                                        selectedSystemTopStaff = false
                                    }
                                    is DetailChipFilter.Family -> {
                                        selectedSystemGenres = emptySet()
                                        selectedSystemFamily = filter.family
                                        selectedSystemYear = null
                                        selectedSystemRating = null
                                        selectedSystemTopStaff = false
                                    }
                                    is DetailChipFilter.Year -> {
                                        selectedSystemGenres = emptySet()
                                        selectedSystemFamily = null
                                        selectedSystemYear = filter.year
                                        selectedSystemRating = null
                                        selectedSystemTopStaff = false
                                    }
                                    is DetailChipFilter.Rating -> {
                                        selectedSystemGenres = emptySet()
                                        selectedSystemFamily = null
                                        selectedSystemYear = null
                                        selectedSystemRating = filter.rating
                                        selectedSystemTopStaff = false
                                    }
                                    is DetailChipFilter.TopStaff -> {
                                        selectedSystemGenres = emptySet()
                                        selectedSystemFamily = null
                                        selectedSystemYear = null
                                        selectedSystemRating = null
                                        selectedSystemTopStaff = true
                                    }
                                }
                                val targetMetaId = if (allSystems) {
                                    GamesViewModel.ALL_SYSTEMS_ID
                                } else {
                                    MetaSystemID.values().firstOrNull { m ->
                                        m.systemIDs.any { it.dbname == clickedGame.systemId }
                                    }?.name ?: GamesViewModel.ALL_SYSTEMS_ID
                                }
                                val prevEntry = navController.previousBackStackEntry
                                if (prevEntry?.destination?.route == MainRoute.SYSTEM_GAMES.route &&
                                    prevEntry.arguments?.getString("metaSystemId") == targetMetaId
                                ) {
                                    navController.popBackStack()
                                } else {
                                    navController.navigate(
                                        MainRoute.SYSTEM_GAMES.route.replace("{metaSystemId}", targetMetaId),
                                    )
                                }
                            },
                        )
                    }
                }

                    ControllerLetterOverlay(
                        overlayState = controllerNavigation.activeLetterOverlay,
                    )
                }
            }

            MainGameContextActions(
                selectedGameState = selectedGameState,
                shortcutSupported = gameInteractor.supportShortcuts(),
                onGamePlay = launchGamePlay,
                onGameRestart = launchGameRestart,
                onGameInfo = { navController.navigateToGameDetails(it.id) },
                onManageCheats = { game ->
                    startActivity(GameCheatsActivity.newIntent(this@MainActivity, game))
                },
                onFavoriteToggle = { game: Game, isFavorite: Boolean ->
                    gameInteractor.onFavoriteToggle(game, isFavorite)
                },
                onRemoveFromRecents = { game -> gameInteractor.onRemoveFromRecents(game) },
                onAddToCollection = { game -> gameForCollectionDialog = game },
                onCreateShortcut = { gameInteractor.onCreateShortcut(it) },
                onSetCustomName = { game, name -> gameInteractor.onSetCustomName(game, name) },
                onClearCustomName = { game -> gameInteractor.onClearCustomName(game) },
                onSetCustomCoverUri = { game, uri -> gameInteractor.onSetCustomCoverUri(game, uri) },
                onClearCustomCoverUri = { game -> gameInteractor.onClearCustomCoverUri(game) },
                onDeleteGame = { game -> gameInteractor.onDeleteGame(game) },
                vitaFreedBytes = { game -> gameInteractor.vitaFreedBytes(game) },
                vitaInstallInfo = { game -> gameInteractor.vitaInstallInfo(game) },
                onInstallVitaGame = launchGameInstallVita,
                onUninstallVitaData = { game -> gameInteractor.onUninstallVitaData(game) },
                canChooseJavaGame = { game -> gameInteractor.canChooseJavaGame(game) },
                onChooseJavaGame = launchChosenJavaGame,
            )

            if (showBatchScrapeDialog && metaSystemForScrape != null) {
                val meta = metaSystemForScrape!!
                val systemTitle = stringResource(id = meta.titleResId)
                LemuroidAlertDialog(
                    onDismissRequest = { showBatchScrapeDialog = false },
                    title = {
                        Text(text = stringResource(R.string.dialog_scrape_platform_title, systemTitle))
                    },
                    text = {
                        Column {
                            Text(
                                text = stringResource(R.string.dialog_scrape_platform_message, systemTitle),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .toggleable(
                                        role = Role.Checkbox,
                                        value = overwriteExistingScrape,
                                        onValueChange = { overwriteExistingScrape = it },
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = overwriteExistingScrape,
                                    onCheckedChange = null,
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.dialog_scrape_platform_overwrite),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                showBatchScrapeDialog = false
                                if (!isScrapingEnabled) {
                                    Toast.makeText(
                                        applicationContext,
                                        getString(R.string.toast_scraper_disabled),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                    return@TextButton
                                }
                                BatchScraperScheduler.scheduleBatchScrape(
                                    applicationContext = applicationContext,
                                    metaSystemID = meta,
                                    overwrite = overwriteExistingScrape,
                                )
                                Toast.makeText(
                                    applicationContext,
                                    getString(R.string.toast_scrape_started, systemTitle),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            },
                        ) {
                            Text(stringResource(R.string.dialog_scrape_platform_start))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showBatchScrapeDialog = false }) {
                            Text(stringResource(android.R.string.cancel))
                        }
                    },
                )
            }

            if (showBatchScrapeAllDialog) {
                LemuroidAlertDialog(
                    onDismissRequest = { showBatchScrapeAllDialog = false },
                    title = {
                        Text(text = stringResource(R.string.scrape_all_platforms))
                    },
                    text = {
                        Column {
                            Text(
                                text = stringResource(R.string.dialog_scrape_all_message),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .toggleable(
                                        role = Role.Checkbox,
                                        value = overwriteExistingScrape,
                                        onValueChange = { overwriteExistingScrape = it },
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = overwriteExistingScrape,
                                    onCheckedChange = null,
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.dialog_scrape_platform_overwrite),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                showBatchScrapeAllDialog = false
                                if (!isScrapingEnabled) {
                                    Toast.makeText(
                                        applicationContext,
                                        getString(R.string.toast_scraper_disabled),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                    return@TextButton
                                }
                                BatchScraperScheduler.scheduleBatchScrapeAll(
                                    applicationContext = applicationContext,
                                    overwrite = overwriteExistingScrape,
                                )
                                Toast.makeText(
                                    applicationContext,
                                    getString(R.string.toast_scrape_all_started),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            },
                        ) {
                            Text(stringResource(R.string.dialog_scrape_platform_start))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showBatchScrapeAllDialog = false }) {
                            Text(stringResource(android.R.string.cancel))
                        }
                    },
                )
            }

            if (showGridColumnsDialog) {
                val configuration = LocalConfiguration.current
                val isLandscape = layoutConfig.isLandscape
                val availableOptions =
                    if (isLandscape) {
                        GridColumnsHelper.availableLandscapeOptions(
                            configuration.screenWidthDp,
                            configuration.screenHeightDp,
                        )
                    } else {
                        GridColumnsHelper.availablePortraitOptions(
                            configuration.screenWidthDp,
                            configuration.screenHeightDp,
                        )
                    }
                val currentRawSelection = if (isLandscape) gridColumnsLandscape else gridColumnsPortrait
                val effectiveSelected =
                    if (currentRawSelection <= GridColumnsHelper.AUTO) {
                        GridColumnsHelper.AUTO
                    } else {
                        layoutConfig.fixedGridColumns ?: GridColumnsHelper.AUTO
                    }
                val optionMinHeight = if (layoutConfig.isCompactHeight) 36.dp else 42.dp
                LemuroidAlertDialog(
                    onDismissRequest = { showGridColumnsDialog = false },
                    title = {
                        Text(
                            text =
                                stringResource(
                                    if (isLandscape) {
                                        R.string.settings_title_grid_columns_landscape
                                    } else {
                                        R.string.settings_title_grid_columns_portrait
                                    },
                                ),
                        )
                    },
                    text = {
                        Column(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState()),
                        ) {
                            availableOptions.forEach { count ->
                                val selected = count == effectiveSelected
                                val label =
                                    if (count == GridColumnsHelper.AUTO) {
                                        stringResource(R.string.grid_columns_auto)
                                    } else {
                                        stringResource(R.string.grid_columns_count, count)
                                    }
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = optionMinHeight)
                                            .selectable(
                                                selected = selected,
                                                role = Role.RadioButton,
                                                onClick = {
                                                    if (isLandscape) {
                                                        settingsManager.setGridColumnsLandscape(count)
                                                    } else {
                                                        settingsManager.setGridColumnsPortrait(count)
                                                    }
                                                    showGridColumnsDialog = false
                                                },
                                            )
                                            .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RadioButton(
                                        selected = selected,
                                        onClick = null,
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showGridColumnsDialog = false }) {
                            Text(stringResource(android.R.string.cancel))
                        }
                    },
                )
            }

            if (showSortDialog) {
                val optionMinHeight = if (layoutConfig.isCompactHeight) 36.dp else 42.dp
                LemuroidAlertDialog(
                    onDismissRequest = { showSortDialog = false },
                    title = { Text(text = stringResource(R.string.menu_sort_by)) },
                    text = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                        ) {
                            GameSortOrder.values().forEach { option ->
                                val selected = option == currentSortOrder
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = optionMinHeight)
                                        .selectable(
                                            selected = selected,
                                            role = Role.RadioButton,
                                            onClick = {
                                                settingsManager.setGameSortOrder(option.name)
                                                showSortDialog = false
                                            },
                                        )
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RadioButton(
                                        selected = selected,
                                        onClick = null,
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = stringResource(id = option.labelResId),
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showSortDialog = false }) {
                            Text(stringResource(android.R.string.cancel))
                        }
                    },
                )
            }

            gameForCollectionDialog?.let { targetGame ->
                val allCollections by retrogradeDb.collectionDao()
                    .getAllCollections()
                    .collectAsState(initial = emptyList())
                val gameCollectionIds by retrogradeDb.collectionDao()
                    .getCollectionIdsForGame(targetGame.id)
                    .collectAsState(initial = emptyList())
                var showInlineCreate by remember { mutableStateOf(false) }
                var newCollectionName by remember { mutableStateOf("") }

                val collectionRowMinHeight = if (layoutConfig.isCompactHeight) 36.dp else 42.dp
                LemuroidAlertDialog(
                    onDismissRequest = { gameForCollectionDialog = null },
                    title = {
                        Text(text = stringResource(R.string.game_context_menu_add_to_collection))
                    },
                    text = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                        ) {
                            if (allCollections.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.dialog_add_to_collection_empty),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                allCollections.forEach { collection ->
                                    val isInCollection = gameCollectionIds.contains(collection.id)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = collectionRowMinHeight)
                                            .toggleable(
                                                value = isInCollection,
                                                role = Role.Checkbox,
                                                onValueChange = { checked ->
                                                    lifecycleScope.launch(Dispatchers.IO) {
                                                        if (checked) {
                                                            retrogradeDb.collectionDao().addGameToCollection(
                                                                GameCollectionCrossRef(
                                                                    collectionId = collection.id,
                                                                    gameId = targetGame.id,
                                                                ),
                                                            )
                                                        } else {
                                                            retrogradeDb.collectionDao().removeGameFromCollection(
                                                                collectionId = collection.id,
                                                                gameId = targetGame.id,
                                                            )
                                                        }
                                                    }
                                                },
                                            )
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Checkbox(
                                            checked = isInCollection,
                                            onCheckedChange = null,
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = collection.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                    }
                                }
                            }

                            if (showInlineCreate) {
                                Spacer(modifier = Modifier.height(12.dp))
                                OutlinedTextField(
                                    value = newCollectionName,
                                    onValueChange = { newCollectionName = it },
                                    singleLine = true,
                                    label = { Text(stringResource(R.string.collection_name_hint)) },
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .trackControllerTextInputFocus(),
                                )
                            }
                        }
                    },
                    confirmButton = {
                        if (showInlineCreate) {
                            TextButton(
                                enabled = newCollectionName.trim().isNotEmpty(),
                                onClick = {
                                    val trimmed = newCollectionName.trim()
                                    if (trimmed.isNotEmpty()) {
                                        lifecycleScope.launch(Dispatchers.IO) {
                                            val newId = retrogradeDb.collectionDao()
                                                .insertCollection(GameCollection(name = trimmed))
                                                .toInt()
                                            retrogradeDb.collectionDao().addGameToCollection(
                                                GameCollectionCrossRef(
                                                    collectionId = newId,
                                                    gameId = targetGame.id,
                                                ),
                                            )
                                        }
                                        newCollectionName = ""
                                        showInlineCreate = false
                                    }
                                },
                            ) {
                                Text(stringResource(R.string.collection_create_action))
                            }
                        } else {
                            TextButton(onClick = { gameForCollectionDialog = null }) {
                                Text(stringResource(android.R.string.ok))
                            }
                        }
                    },
                    dismissButton = {
                        if (showInlineCreate) {
                            TextButton(onClick = {
                                showInlineCreate = false
                                newCollectionName = ""
                            }) {
                                Text(stringResource(android.R.string.cancel))
                            }
                        } else {
                            TextButton(onClick = { showInlineCreate = true }) {
                                Text(stringResource(R.string.collection_create_title))
                            }
                        }
                    },
                )
            }

            availableUpdate?.let { update ->
                AppUpdateDialog(
                    update = update,
                    onDismiss = { mainViewModel.dismissAvailableUpdate() },
                    onUpdateClick = { mainViewModel.dismissAvailableUpdate() },
                    onSkipClick = { mainViewModel.skipAvailableUpdate() },
                )
            }
            if (showMissingCoresDialog) {
                MissingCoresDialog(
                    missingCores = missingCoresDialogState.missingCores,
                    manifestError = missingCoresDialogState.manifestError,
                    onDownload = { selected, unselected ->
                        mainViewModel.onMissingCoresDownload(selected, unselected)
                    },
                    onLater = { mainViewModel.onMissingCoresLater() },
                    onRetryManifest = { mainViewModel.retryMissingCoresManifest() },
                )
            }
            if (showCoreDownloadFailuresDialog) {
                CoreDownloadFailuresDialog(
                    failures = coreDownloadFailures,
                    onRetry = { failed -> mainViewModel.onRetryFailedCoreDownloads(failed) },
                    onDismiss = { mainViewModel.onDismissCoreDownloadFailures() },
                )
            }
            GameLaunchTransitionOverlay(
                request = launchTransitionController.activeRequest,
            )
            }
            }
        }
    }

    override fun activity(): Activity = this

    override fun isBusy(): Boolean = mainViewModel.state.value.gameBlockingOperationInProgress

    private fun mainRouteFor(type: UiNavigationShortcutType): MainRoute =
        when (type) {
            UiNavigationShortcutType.HOME -> MainRoute.HOME
            UiNavigationShortcutType.SEARCH -> MainRoute.SEARCH
            UiNavigationShortcutType.FAVORITES -> MainRoute.FAVORITES
            UiNavigationShortcutType.SYSTEMS -> MainRoute.SYSTEMS
            UiNavigationShortcutType.SETTINGS -> MainRoute.SETTINGS
            UiNavigationShortcutType.PREVIOUS_TAB,
            UiNavigationShortcutType.NEXT_TAB,
            UiNavigationShortcutType.QUICK_JUMP_PREV,
            UiNavigationShortcutType.QUICK_JUMP_NEXT,
            -> MainRoute.HOME
        }

    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        when (requestCode) {
            BaseGameActivity.REQUEST_PLAY_GAME -> {
                val isRestart = data?.extras?.getBoolean(BaseGameActivity.PLAY_GAME_RESULT_RESTART) == true
                val exitApp = data?.extras?.getBoolean(BaseGameActivity.PLAY_GAME_RESULT_EXIT_APP) == true
                GlobalScope.safeLaunch {
                    runCatching {
                        gameLaunchTaskHandler.handleGameFinish(
                            !isRestart && !exitApp,
                            this@MainActivity,
                            resultCode,
                            data,
                        )
                    }.onFailure { Timber.e(it, "Failed to handle game finish") }
                    if (exitApp) {
                        withContext(Dispatchers.Main) {
                            finishAndRemoveTask()
                        }
                    } else if (isRestart) {
                        val game = data?.extras?.getSerializable(BaseGameActivity.PLAY_GAME_RESULT_GAME) as? Game
                        val loadSave = data?.extras?.getBoolean(BaseGameActivity.PLAY_GAME_RESULT_LOAD_SAVE) == true
                        if (game != null) {
                            GameProcessLock.waitForProcessExit(applicationContext)
                            withContext(Dispatchers.Main) {
                                if (loadSave) {
                                    gameInteractor.onGamePlay(game)
                                } else {
                                    gameInteractor.onGameRestart(game)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @dagger.Module
    abstract class Module {
        @dagger.Module
        companion object {
            @Provides
            @PerActivity
            @JvmStatic
            fun settingsInteractor(
                activity: MainActivity,
                directoriesManager: DirectoriesManager,
            ) = SettingsInteractor(activity, directoriesManager)

            @Provides
            @PerActivity
            @JvmStatic
            fun gameInteractor(
                activity: MainActivity,
                retrogradeDb: RetrogradeDatabase,
                shortcutsGenerator: ShortcutsGenerator,
                gameLauncher: GameLauncher,
                customCoverManager: CustomCoverManager,
            ) = GameInteractor(activity, retrogradeDb, false, shortcutsGenerator, gameLauncher, customCoverManager)
        }
    }
}

@Composable
private fun rememberConsumedHighlightKey(entry: NavBackStackEntry): String? {
    val rawKey = entry.arguments?.getString("highlight")?.takeIf { it.isNotBlank() } ?: return null
    var pending by rememberSaveable(entry.id, rawKey) { mutableStateOf(true) }
    LaunchedEffect(entry.id, rawKey) {
        if (pending) {
            kotlinx.coroutines.delay(2200)
            pending = false
        }
    }
    return if (pending) rawKey else null
}
