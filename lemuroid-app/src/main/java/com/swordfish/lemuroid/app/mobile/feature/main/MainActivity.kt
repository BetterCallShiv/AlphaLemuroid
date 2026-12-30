package com.swordfish.lemuroid.app.mobile.feature.main

import android.app.Activity
import android.content.Intent
import android.content.res.Resources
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
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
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
import com.swordfish.lemuroid.app.mobile.feature.playactivity.PlayActivityScreen
import com.swordfish.lemuroid.app.mobile.feature.playactivity.PlayActivityViewModel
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
import com.swordfish.lemuroid.app.mobile.feature.settings.gpudrivers.GpuDriversScreen
import com.swordfish.lemuroid.app.mobile.feature.settings.gpudrivers.GpuDriversViewModel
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
import com.swordfish.lemuroid.app.mobile.shared.controller.MenuButtonSwap
import com.swordfish.lemuroid.app.mobile.shared.controller.trackControllerTextInputFocus
import com.swordfish.lemuroid.app.shared.GameInteractor
import com.swordfish.lemuroid.app.shared.covers.GameIcons
import com.swordfish.lemuroid.app.shared.covers.LocalPreferredIconSystems
import com.swordfish.lemuroid.app.shared.game.BaseGameActivity
import com.swordfish.lemuroid.app.shared.game.GameProcessLock
import com.swordfish.lemuroid.app.shared.game.GameLauncher
import com.swordfish.lemuroid.app.shared.input.InputDeviceManager
import com.swordfish.lemuroid.app.shared.library.LibraryIndexScheduler
import com.swordfish.lemuroid.app.shared.library.PendingOperationsMonitor
import com.swordfish.lemuroid.app.shared.settings.UiNavigationShortcut
import com.swordfish.lemuroid.app.shared.settings.UiNavigationShortcutType
import com.swordfish.lemuroid.app.shared.main.BusyActivity
import com.swordfish.lemuroid.app.shared.main.GameLaunchTaskHandler
import com.swordfish.lemuroid.app.shared.retroachievements.RetroAchievementsManager
import com.swordfish.lemuroid.app.shared.scraper.BatchScraperScheduler
import com.swordfish.lemuroid.app.shared.settings.ScreenRotation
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import com.swordfish.lemuroid.lib.savesync.SaveSyncManager
import com.swordfish.lemuroid.lib.storage.DataFolderMigrationManager
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import dagger.Provides
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.GlobalScope
import timber.log.Timber
import javax.inject.Inject
import kotlin.math.roundToInt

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

    override fun onResume() {
        super.onResume()
        RetroAchievementsManager.sendWaitingUnlocks(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            SystemBarStyle.dark(Color.TRANSPARENT),
            SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        ScreenRotation.apply(this)

        lifecycleScope.launch {
            settingsManager.screenRotationFlow().collect { ScreenRotation.apply(this@MainActivity) }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            lifecycleScope.launch {
                settingsManager.amoledBlackFlow().collect { isAmoledBlack ->
                    splashScreen.setSplashScreenTheme(
                        if (isAmoledBlack) R.style.LemuroidMaterialTheme_AmoledSplash else Resources.ID_NULL,
                    )
                }
            }
        }

        GlobalScope.safeLaunch {
            reviewManager.initialize(applicationContext)
        }

        setContent {
            val rootNavController = rememberNavController()
            val tabNavController = rememberNavController()
            MainScreen(rootNavController, tabNavController)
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
        return super.dispatchKeyEvent(event) ||
            MenuButtonSwap.handle(window.decorView, event) { super.dispatchKeyEvent(it) }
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
    private fun MainScreen(
        rootNavController: NavHostController,
        tabNavController: NavHostController,
    ) {
        AppTheme {
            val rootBackStackEntry = rootNavController.currentBackStackEntryAsState()
            val tabBackStackEntry = tabNavController.currentBackStackEntryAsState()
            val rootRoute =
                rootBackStackEntry.value?.destination?.route
                    ?.let { MainRoute.findByRoute(it) }
                    ?: MainRoute.MAIN_SHELL
            val tabRoute =
                tabBackStackEntry.value?.destination?.route
                    ?.let { MainRoute.findByRoute(it) }
                    ?: MainRoute.HOME
            val isMainShellActive = rootRoute == MainRoute.MAIN_SHELL
            val currentRoute = if (isMainShellActive) tabRoute else rootRoute
            val isCurrentRouteReady =
                rootBackStackEntry.value != null && (!isMainShellActive || tabBackStackEntry.value != null)

            var lastDestinationChangeMs by remember { mutableStateOf(0L) }

            LaunchedEffect(rootBackStackEntry.value?.id, tabBackStackEntry.value?.id) {
                lastDestinationChangeMs = SystemClock.uptimeMillis()
            }

            fun isCurrentDestinationResumed(): Boolean {
                val rootResumed =
                    rootNavController.currentBackStackEntry?.lifecycle?.currentState ==
                        Lifecycle.State.RESUMED
                if (!rootResumed) return false
                val activeRootRoute =
                    rootNavController.currentBackStackEntry?.destination?.route
                        ?.let { MainRoute.findByRoute(it) }
                        ?: MainRoute.MAIN_SHELL
                return if (activeRootRoute == MainRoute.MAIN_SHELL) {
                    tabNavController.currentBackStackEntry?.lifecycle?.currentState ==
                        Lifecycle.State.RESUMED
                } else {
                    true
                }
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
                if (isCurrentDestinationResumed() && SystemClock.uptimeMillis() - lastDestinationChangeMs >= 250L) {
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
                val showLaunchCover = latestLaunchAnimationsEnabled.value
                launchTransitionController.launchWithTransition(game) { minBeatMs, onRejected ->
                    gameInteractor.onGamePlay(
                        game = game,
                        minTransitionBeatMs = minBeatMs,
                        onLaunchRejected = onRejected,
                        showLaunchCover = showLaunchCover,
                        launchCoverAspectRatioProvider = { launchTransitionController.lastResolvedAspectRatio },
                    )
                }
            }
            val launchGameRestart: (Game) -> Unit = { game ->
                val showLaunchCover = latestLaunchAnimationsEnabled.value
                launchTransitionController.launchWithTransition(game) { minBeatMs, onRejected ->
                    gameInteractor.onGameRestart(
                        game = game,
                        minTransitionBeatMs = minBeatMs,
                        onLaunchRejected = onRejected,
                        showLaunchCover = showLaunchCover,
                        launchCoverAspectRatioProvider = { launchTransitionController.lastResolvedAspectRatio },
                    )
                }
            }
            val launchGameInstallVita: (Game) -> Unit = { game ->
                val showLaunchCover = latestLaunchAnimationsEnabled.value
                launchTransitionController.launchWithTransition(game) { minBeatMs, onRejected ->
                    gameInteractor.onGameInstallVita(
                        game = game,
                        minTransitionBeatMs = minBeatMs,
                        onLaunchRejected = onRejected,
                        showLaunchCover = showLaunchCover,
                        launchCoverAspectRatioProvider = { launchTransitionController.lastResolvedAspectRatio },
                    )
                }
            }

            val launchChosenJavaGame: (Game) -> Unit = { game ->
                val showLaunchCover = latestLaunchAnimationsEnabled.value
                launchTransitionController.launchWithTransition(game) { minBeatMs, onRejected ->
                    gameInteractor.onChooseJavaGame(
                        game = game,
                        minTransitionBeatMs = minBeatMs,
                        onLaunchRejected = onRejected,
                        showLaunchCover = showLaunchCover,
                        launchCoverAspectRatioProvider = { launchTransitionController.lastResolvedAspectRatio },
                    )
                }
            }

            val recentSearches by settingsManager.recentSearchesFlow()
                .collectAsState(initial = emptyList())

            val onGameQuickPlay = { game: Game ->
                if (isCurrentDestinationResumed() && SystemClock.uptimeMillis() - lastDestinationChangeMs >= 250L) {
                    launchGamePlay(game)
                }
            }

            val onGameClick = { game: Game ->
                if (isCurrentDestinationResumed() && SystemClock.uptimeMillis() - lastDestinationChangeMs >= 250L) {
                    if (directPlayOnTap) {
                        launchGamePlay(game)
                    } else {
                        launchTransitionController.clearPreparedSource()
                        rootNavController.navigateToGameDetails(game.id)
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
            var isSystemSearchActive by rememberSaveable { mutableStateOf(false) }
            var systemSearchQuery by rememberSaveable { mutableStateOf("") }
            var isFavoritesSearchActive by rememberSaveable { mutableStateOf(false) }
            var favoritesSearchQuery by rememberSaveable { mutableStateOf("") }
            var isSettingsSearchActive by rememberSaveable { mutableStateOf(false) }
            var settingsSearchQuery by rememberSaveable { mutableStateOf("") }
            var selectedSystemGenres by rememberSaveable { mutableStateOf<Set<String>>(emptySet()) }
            var selectedSystemFamily by rememberSaveable { mutableStateOf<String?>(null) }
            var selectedSystemYear by rememberSaveable { mutableStateOf<String?>(null) }
            var selectedSystemRating by rememberSaveable { mutableStateOf<Float?>(null) }
            var selectedSystemTopStaff by rememberSaveable { mutableStateOf(false) }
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
            val initialPlatformLayoutMode = remember { settingsManager.platformLayoutModeNow() }
            val platformLayoutMode by settingsManager.platformLayoutModeFlow()
                .collectAsState(initial = initialPlatformLayoutMode)
            val initialPlatformGamesLayouts = remember { settingsManager.platformGamesLayoutsNow() }
            val platformGamesLayouts by remember { settingsManager.platformGamesLayoutsFlow() }
                .collectAsState(initial = initialPlatformGamesLayouts)
            val openPlatformId = tabBackStackEntry.value?.arguments?.getString("metaSystemId")
            val openPlatformLayoutMode = platformGamesLayouts.modeOf(openPlatformId)
            val initialCarouselCoverSize = remember { settingsManager.carouselCoverSizeNow() }
            val carouselCoverSize by remember { settingsManager.carouselCoverSizeFlow() }
                .collectAsState(initial = initialCarouselCoverSize)
            val initialAmoledSystemTray = remember { settingsManager.isAmoledSystemTrayNow() }
            val amoledSystemTray by settingsManager.amoledSystemTrayFlow()
                .collectAsState(initial = initialAmoledSystemTray)
            val initialIconSystems = remember { GameIcons.getPreferredSystems(applicationContext) }
            val preferredIconSystems by remember { settingsManager.preferredIconSystemsFlow() }
                .collectAsState(initial = initialIconSystems)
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
            val showTopNavigationTabs = layoutConfig.useTopBarNavigation && tabRoute.showBottomNavigation
            val hideTopBarOnScroll by settingsManager.hideTopBarOnScrollFlow()
                .collectAsState(initial = true)
            val isCarouselActiveInShell =
                (tabRoute == MainRoute.SYSTEMS && platformLayoutMode.isCarousel) ||
                    (tabRoute == MainRoute.SYSTEM_GAMES && openPlatformLayoutMode.isCarousel)
            val canCollapseTopBar =
                hideTopBarOnScroll &&
                    tabRoute.showBottomNavigation &&
                    tabRoute != MainRoute.SEARCH &&
                    !isCarouselActiveInShell &&
                    !isSystemSearchActive &&
                    !isFavoritesSearchActive
            val topBarState = rememberTopAppBarState()
            val topBarScrollBehavior =
                if (canCollapseTopBar) {
                    TopAppBarDefaults.enterAlwaysScrollBehavior(topBarState)
                } else {
                    null
                }

            LaunchedEffect(tabRoute, canCollapseTopBar) {
                topBarState.heightOffset = 0f
            }

            LaunchedEffect(currentRoute, isCurrentRouteReady) {
                if (!isCurrentRouteReady) return@LaunchedEffect
                val preserveShellState =
                    currentRoute == MainRoute.GAME_DETAILS ||
                        currentRoute == MainRoute.PLAY_ACTIVITY ||
                        currentRoute.root == MainRoute.SETTINGS
                if (currentRoute != MainRoute.SEARCH && !preserveShellState) {
                    mainViewModel.changeQueryString("")
                }
                if (tabRoute != MainRoute.SYSTEM_GAMES && !preserveShellState) {
                    isSystemSearchActive = false
                    systemSearchQuery = ""
                    selectedSystemGenres = emptySet()
                    selectedSystemFamily = null
                    selectedSystemYear = null
                    selectedSystemRating = null
                    selectedSystemTopStaff = false
                }
                if (tabRoute != MainRoute.FAVORITES && !preserveShellState) {
                    isFavoritesSearchActive = false
                    favoritesSearchQuery = ""
                }
                if (currentRoute.root != MainRoute.SETTINGS) {
                    isSettingsSearchActive = false
                    settingsSearchQuery = ""
                }
            }

            val onScrapePlatformPressed = {
                val metaSystemIdArg = tabBackStackEntry.value?.arguments?.getString("metaSystemId")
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

            val mainUIState =
                mainViewModel.state
                    .collectAsState(MainViewModel.UiState())
                    .value

            val onRescanLibraryPressed = {
                LibraryIndexScheduler.scheduleLibrarySync(applicationContext)
            }

            val onCancelScrapePlatform = {
                if (mainUIState.libraryStep is PendingOperationsMonitor.LibraryStep.ScanningRoms) {
                    LibraryIndexScheduler.cancelLibrarySync(applicationContext)
                } else {
                    BatchScraperScheduler.cancelBatchScrape(applicationContext)
                    Toast.makeText(
                        applicationContext,
                        getString(R.string.toast_scrape_cancelled),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }

            val mainShellSystemTitle =
                remember(tabRoute, tabBackStackEntry.value) {
                    if (tabRoute == MainRoute.SYSTEM_GAMES) {
                        val metaSystemIdArg = tabBackStackEntry.value?.arguments?.getString("metaSystemId")
                        if (metaSystemIdArg == GamesViewModel.ALL_SYSTEMS_ID) {
                            getString(R.string.system_all_games_title)
                        } else {
                            runCatching { MetaSystemID.valueOf(metaSystemIdArg ?: "") }
                                .getOrNull()
                                ?.titleResId
                                ?.let { getString(it) }
                        }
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
            var tabContentHasFocus by remember { mutableStateOf(false) }
            var overlayContentHasFocus by remember { mutableStateOf(false) }
            var topBarHasFocus by remember { mutableStateOf(false) }
            val tabContentFocusRequester = remember { FocusRequester() }
            val overlayContentFocusRequester = remember { FocusRequester() }
            val topBarSearchFocusRequester = remember { FocusRequester() }
            var verticalCarouselCoverFocusRequester by remember { mutableStateOf<FocusRequester?>(null) }

            LaunchedEffect(currentRoute.showTopBar) {
                if (!currentRoute.showTopBar) {
                    topBarHasFocus = false
                }
            }

            fun activeRootRoute(): MainRoute =
                rootNavController.currentBackStackEntry?.destination?.route
                    ?.let { MainRoute.findByRoute(it) }
                    ?: MainRoute.MAIN_SHELL

            fun activeTabRoute(): MainRoute =
                tabNavController.currentBackStackEntry?.destination?.route
                    ?.let { MainRoute.findByRoute(it) }
                    ?: MainRoute.HOME

            fun activeMainRoute(): MainRoute {
                val activeRoot = activeRootRoute()
                return if (activeRoot == MainRoute.MAIN_SHELL) activeTabRoute() else activeRoot
            }

            fun isActiveDestinationSettled(): Boolean {
                val navController =
                    if (activeRootRoute() == MainRoute.MAIN_SHELL) tabNavController else rootNavController
                return navController.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED
            }

            fun activeContentHasFocus(): Boolean =
                if (activeRootRoute() == MainRoute.MAIN_SHELL) {
                    tabContentHasFocus
                } else {
                    overlayContentHasFocus
                }

            fun activeContentFocusRequester(): FocusRequester =
                if (activeRootRoute() == MainRoute.MAIN_SHELL) {
                    tabContentFocusRequester
                } else {
                    overlayContentFocusRequester
                }

            fun navigateToTopLevel(
                targetRoute: MainRoute,
                restoreTabState: Boolean = true,
                focusDestination: Boolean = false,
                hideKeyboard: Boolean = true,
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
                if (hideKeyboard) {
                    softwareKeyboardController?.hide()
                }
                controllerNavigation.dismissLetterOverlay()

                val activeRoot = activeRootRoute()
                if (targetRoute == MainRoute.SETTINGS) {
                    if (activeRoot == MainRoute.MAIN_SHELL) {
                        rootNavController.navigate(MainRoute.SETTINGS.route) {
                            launchSingleTop = true
                        }
                    } else if (activeRoot.root == MainRoute.SETTINGS) {
                        val poppedToSettings =
                            rootNavController.popBackStack(MainRoute.SETTINGS.route, inclusive = false)
                        if (!poppedToSettings) {
                            rootNavController.navigate(MainRoute.SETTINGS.route) {
                                popUpTo(MainRoute.MAIN_SHELL.route) { inclusive = false }
                                launchSingleTop = true
                            }
                        }
                    } else {
                        rootNavController.navigate(MainRoute.SETTINGS.route) {
                            popUpTo(MainRoute.MAIN_SHELL.route) { inclusive = false }
                            launchSingleTop = true
                        }
                    }
                } else {
                    val activeTab = activeTabRoute()
                    if (activeTab != targetRoute) {
                        if (activeTab.root == targetRoute && !restoreTabState) {
                            val popped = tabNavController.popBackStack(targetRoute.route, inclusive = false)
                            if (!popped) {
                                navigateTopLevelDestination(
                                    navController = tabNavController,
                                    route = targetRoute.route,
                                    restoreTabState = false,
                                )
                            }
                        } else {
                            navigateTopLevelDestination(
                                navController = tabNavController,
                                route = targetRoute.route,
                                restoreTabState = restoreTabState && activeTab.root != targetRoute,
                            )
                        }
                    }
                    if (activeRoot != MainRoute.MAIN_SHELL) {
                        rootNavController.popBackStack(MainRoute.MAIN_SHELL.route, inclusive = false)
                    }
                }

                if (focusDestination) {
                    pendingFocusTargetRoute = targetRoute
                    focusDestinationToken++
                } else {
                    pendingFocusTargetRoute = null
                }
            }

            fun focusContentAfterSearch() {
                if (inputModeManager.inputMode != InputMode.Touch) {
                    pendingFocusTargetRoute = activeMainRoute()
                    focusDestinationToken++
                }
            }

            var previousRoute by remember { mutableStateOf(currentRoute) }
            LaunchedEffect(currentRoute) {
                val isReturnToTopLevel =
                    currentRoute.isTopLevelRoute &&
                        previousRoute != currentRoute &&
                        (currentRoute != MainRoute.SEARCH || mainUIState.searchQuery.isNotEmpty())
                previousRoute = currentRoute
                if ((!currentRoute.isTopLevelRoute || isReturnToTopLevel) &&
                    currentRoute != MainRoute.GAME_DETAILS &&
                    inputModeManager.inputMode != InputMode.Touch &&
                    (pendingFocusTargetRoute == null || pendingFocusTargetRoute != activeMainRoute())
                ) {
                    pendingFocusTargetRoute = currentRoute
                    focusDestinationToken++
                }
            }

            @OptIn(ExperimentalComposeUiApi::class)
            LaunchedEffect(focusDestinationToken) {
                val targetRoute = pendingFocusTargetRoute ?: return@LaunchedEffect
                if (focusDestinationToken == 0) return@LaunchedEffect
                withTimeoutOrNull(FOCUS_DESTINATION_TIMEOUT_MS) {
                    while (pendingFocusTargetRoute == targetRoute) {
                        withFrameNanos { }
                        if (activeMainRoute() != targetRoute) break
                        if (!isActiveDestinationSettled()) continue
                        withFrameNanos { }
                        if (!activeContentHasFocus()) {
                            runCatching {
                                inputModeManager.requestInputMode(InputMode.Keyboard)
                                activeContentFocusRequester().requestFocus()
                            }
                        }
                        if (activeContentHasFocus()) break
                    }
                }
                if (pendingFocusTargetRoute == targetRoute) {
                    pendingFocusTargetRoute = null
                }
            }

            val scrollStickMode = settingsManager.controllerScrollStickFlow()
                .collectAsState(initial = ControllerScrollStickMode.RIGHT)
                .value

            LaunchedEffect(scrollStickMode) {
                controllerNavigation.scrollStickMode = scrollStickMode
            }

            fun resolveVirtualGamepadShortcut(keyCode: Int): UiNavigationShortcutType? =
                when (keyCode) {
                    KeyEvent.KEYCODE_BUTTON_L1 -> UiNavigationShortcutType.PREVIOUS_TAB
                    KeyEvent.KEYCODE_BUTTON_R1 -> UiNavigationShortcutType.NEXT_TAB
                    KeyEvent.KEYCODE_BUTTON_L2 -> UiNavigationShortcutType.QUICK_JUMP_PREV
                    KeyEvent.KEYCODE_BUTTON_R2 -> UiNavigationShortcutType.QUICK_JUMP_NEXT
                    KeyEvent.KEYCODE_BUTTON_START -> UiNavigationShortcutType.SEARCH
                    KeyEvent.KEYCODE_BUTTON_SELECT -> UiNavigationShortcutType.HOME
                    KeyEvent.KEYCODE_BUTTON_X -> UiNavigationShortcutType.GAME_DETAILS
                    else -> null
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

            LaunchedEffect(allUiShortcuts) {
                controllerNavigation.gameDetailsKeyName =
                    allUiShortcuts
                        ?.values
                        ?.firstNotNullOfOrNull { shortcuts ->
                            shortcuts.firstOrNull { shortcut ->
                                shortcut.type == UiNavigationShortcutType.GAME_DETAILS &&
                                    shortcut.keys.isNotEmpty() &&
                                    shortcuts.none { it !== shortcut && it.keys.any(shortcut.keys::contains) }
                            }
                        }
                        ?.name
            }

            val openGameDetails: (Game) -> Unit = { game ->
                if (isCurrentDestinationResumed() &&
                    SystemClock.uptimeMillis() - lastDestinationChangeMs >= 250L
                ) {
                    launchTransitionController.clearPreparedSource()
                    rootNavController.navigateToGameDetails(game.id)
                }
            }

            val onUiShortcut by rememberUpdatedState(
                newValue = { keyCode: Int, device: InputDevice? ->
                    val shortcutType =
                        if (device == null || device.id <= 0) {
                            resolveVirtualGamepadShortcut(keyCode)
                        } else {
                            resolveUiShortcuts(device).firstOrNull { keyCode in it.keys }?.type
                        }
                    when (shortcutType) {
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
                                    hideKeyboard = hasQuery,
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
                                targetRoute = mainRouteFor(shortcutType),
                                focusDestination = true,
                            )
                            true
                        }
                        UiNavigationShortcutType.GAME_DETAILS -> {
                            val game = controllerNavigation.selectedGame
                            game?.let(openGameDetails)
                            game != null
                        }
                        UiNavigationShortcutType.QUICK_JUMP_PREV,
                        UiNavigationShortcutType.QUICK_JUMP_NEXT,
                        null,
                        -> false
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

            val onNavigateTopLevelFromUi: (MainRoute) -> Unit = { targetRoute ->
                val isTouchTap = inputModeManager.inputMode == InputMode.Touch
                val activeRoute = activeMainRoute()
                val shouldFocusSearch =
                    targetRoute == MainRoute.SEARCH &&
                        isTouchTap &&
                        (activeRoute == MainRoute.SEARCH || mainUIState.searchQuery.isEmpty())
                navigateToTopLevel(
                    targetRoute = targetRoute,
                    restoreTabState = activeRoute.root != targetRoute,
                    focusDestination = !isTouchTap,
                    hideKeyboard = !shouldFocusSearch,
                )
                if (shouldFocusSearch) {
                    focusSearch()
                }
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

            val windowInfo = LocalWindowInfo.current
            var gameMenuRoute by remember { mutableStateOf<MainRoute?>(null) }

            LaunchedEffect(anyActivityModalOpen) {
                controllerNavigation.externalBlockActive = anyActivityModalOpen
                if (anyActivityModalOpen) {
                    controllerNavigation.clearTransientInput()
                    gameMenuRoute = if (selectedGameState.value != null) activeMainRoute() else null
                    return@LaunchedEffect
                }
                val menuRoute = gameMenuRoute ?: return@LaunchedEffect
                gameMenuRoute = null
                withTimeoutOrNull(FOCUS_DESTINATION_TIMEOUT_MS) {
                    snapshotFlow { windowInfo.isWindowFocused }.first { it }
                    if (menuRoute == MainRoute.HOME) {
                        delay(HOME_UPDATE_DELAY_MS)
                    } else {
                        withFrameNanos { }
                    }
                    if (inputModeManager.inputMode != InputMode.Touch && activeMainRoute() == menuRoute) {
                        focusManager.clearFocus(force = true)
                        pendingFocusTargetRoute = menuRoute
                        focusDestinationToken++
                    }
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
                    if (!activeContentHasFocus() &&
                        !topBarHasFocus &&
                        !controllerNavigation.isBlocked &&
                        !controllerNavigation.isTextInputFocused
                    ) {
                        runCatching { inputModeManager.requestInputMode(InputMode.Keyboard) }
                        runCatching { activeContentFocusRequester().requestFocus() }
                        activeContentHasFocus()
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
                LocalPreferredIconSystems provides preferredIconSystems,
            ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
            ) {
            @Composable
            fun SettingsWindow(
                route: MainRoute,
                isActiveTarget: Boolean,
                titleOverride: String? = null,
                content: @Composable (PaddingValues) -> Unit,
            ) {
                if (isActiveTarget) {
                    BackHandler {
                        if (route == MainRoute.SETTINGS && isSettingsSearchActive) {
                            isSettingsSearchActive = false
                            settingsSearchQuery = ""
                        } else {
                            rootNavController.popBackStack()
                        }
                    }
                }
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.background,
                    topBar = {
                        Box(modifier = Modifier.onFocusChanged { topBarHasFocus = it.hasFocus }) {
                            SettingsTopBar(
                                route = route,
                                mainUIState = mainUIState,
                                titleOverride = titleOverride,
                                isSettingsSearchActive = isSettingsSearchActive,
                                settingsSearchQuery = settingsSearchQuery,
                                onSettingsSearchToggle = { active ->
                                    isSettingsSearchActive = active
                                    if (!active) settingsSearchQuery = ""
                                },
                                onSettingsSearchQueryChange = { settingsSearchQuery = it },
                                compactMode = layoutConfig.useCompactTopBar,
                                skipFocus = route.isTopLevelRoute,
                                onBack = { rootNavController.popBackStack() },
                            )
                        }
                    },
                    contentWindowInsets =
                        when {
                            layoutConfig.isFullscreen && layoutConfig.avoidDisplayCutout ->
                                WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
                            layoutConfig.isFullscreen ->
                                WindowInsets(0, 0, 0, 0)
                            else ->
                                ScaffoldDefaults.contentWindowInsets
                        },
                ) { settingsPadding ->
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .then(
                                    if (isActiveTarget) {
                                        Modifier
                                            .focusRequester(overlayContentFocusRequester)
                                            .onFocusChanged { overlayContentHasFocus = it.hasFocus }
                                    } else {
                                        Modifier
                                    },
                                ),
                    ) {
                        content(settingsPadding)
                    }
                }
            }

            NavHost(
                modifier = Modifier.fillMaxSize(),
                navController = rootNavController,
                startDestination = MainRoute.MAIN_SHELL.route,
                enterTransition = {
                    val targetIsSettings = TabTransitionSpec.isSettingsRoute(targetState.destination.route)
                    val initialIsSettings = TabTransitionSpec.isSettingsRoute(initialState.destination.route)
                    val targetIsPlayActivity = targetState.destination.route == MainRoute.PLAY_ACTIVITY.route
                    val initialIsShell = initialState.destination.route == MainRoute.MAIN_SHELL.route
                    when {
                        (targetIsSettings && !initialIsSettings) || (initialIsShell && targetIsPlayActivity) ->
                            slideInHorizontally(
                                animationSpec = tween(260, easing = FastOutSlowInEasing),
                            ) { it }
                        targetIsSettings && initialIsSettings ->
                            slideInHorizontally(
                                animationSpec = tween(220, easing = FastOutSlowInEasing),
                            ) { (it * 0.25f).roundToInt() } + fadeIn(animationSpec = tween(180))
                        else -> fadeIn(animationSpec = tween(180))
                    }
                },
                exitTransition = {
                    val initialIsShell = initialState.destination.route == MainRoute.MAIN_SHELL.route
                    val targetIsSettings = TabTransitionSpec.isSettingsRoute(targetState.destination.route)
                    val initialIsSettings = TabTransitionSpec.isSettingsRoute(initialState.destination.route)
                    val targetIsPlayActivity = targetState.destination.route == MainRoute.PLAY_ACTIVITY.route
                    when {
                        initialIsShell && (targetIsSettings || targetIsPlayActivity) ->
                            slideOutHorizontally(
                                animationSpec = tween(260, easing = FastOutSlowInEasing),
                            ) { -(it * 0.12f).roundToInt() } +
                                fadeOut(animationSpec = tween(260), targetAlpha = 0.72f)
                        initialIsSettings && targetIsSettings ->
                            slideOutHorizontally(
                                animationSpec = tween(220, easing = FastOutSlowInEasing),
                            ) { -(it * 0.12f).roundToInt() } + fadeOut(animationSpec = tween(180))
                        else -> fadeOut(animationSpec = tween(180))
                    }
                },
                popEnterTransition = {
                    val targetIsShell = targetState.destination.route == MainRoute.MAIN_SHELL.route
                    val initialIsSettings = TabTransitionSpec.isSettingsRoute(initialState.destination.route)
                    val targetIsSettings = TabTransitionSpec.isSettingsRoute(targetState.destination.route)
                    val initialIsPlayActivity = initialState.destination.route == MainRoute.PLAY_ACTIVITY.route
                    when {
                        targetIsShell && (initialIsSettings || initialIsPlayActivity) ->
                            slideInHorizontally(
                                animationSpec = tween(240, easing = FastOutSlowInEasing),
                            ) { -(it * 0.12f).roundToInt() } +
                                fadeIn(animationSpec = tween(220), initialAlpha = 0.72f)
                        targetIsSettings && initialIsSettings ->
                            slideInHorizontally(
                                animationSpec = tween(220, easing = FastOutSlowInEasing),
                            ) { -(it * 0.12f).roundToInt() } + fadeIn(animationSpec = tween(180))
                        else -> fadeIn(animationSpec = tween(180))
                    }
                },
                popExitTransition = {
                    val initialIsSettings = TabTransitionSpec.isSettingsRoute(initialState.destination.route)
                    val targetIsShell = targetState.destination.route == MainRoute.MAIN_SHELL.route
                    val targetIsSettings = TabTransitionSpec.isSettingsRoute(targetState.destination.route)
                    val initialIsPlayActivity = initialState.destination.route == MainRoute.PLAY_ACTIVITY.route
                    when {
                        (initialIsSettings || initialIsPlayActivity) && targetIsShell ->
                            slideOutHorizontally(
                                animationSpec = tween(240, easing = FastOutSlowInEasing),
                            ) { it }
                        initialIsSettings && targetIsSettings ->
                            slideOutHorizontally(
                                animationSpec = tween(220, easing = FastOutSlowInEasing),
                            ) { (it * 0.25f).roundToInt() } + fadeOut(animationSpec = tween(180))
                        else -> fadeOut(animationSpec = tween(180))
                    }
                },
            ) {
                composable(MainRoute.MAIN_SHELL) {
                    val skipShellTopLevelFocus = tabRoute.isTopLevelRoute
                    MainAdaptiveScaffold(
                        layoutConfig = layoutConfig,
                        currentRoute = tabRoute,
                        topBarScrollBehavior = topBarScrollBehavior,
                        topBar = {
                            if (tabRoute.showTopBar) {
                                Box(
                                    modifier =
                                        Modifier
                                            .onFocusChanged { topBarHasFocus = it.hasFocus }
                                            .onPreviewKeyEvent { event ->
                                                if (event.type == KeyEventType.KeyDown &&
                                                    event.key == Key.DirectionDown &&
                                                    topBarHasFocus &&
                                                    tabRoute == MainRoute.SYSTEM_GAMES &&
                                                    openPlatformLayoutMode == PlatformGamesLayoutMode.VERTICAL_CAROUSEL
                                                ) {
                                                    verticalCarouselCoverFocusRequester?.let { requester ->
                                                        runCatching { requester.requestFocus() }.isSuccess
                                                    } ?: false
                                                } else {
                                                    false
                                                }
                                            },
                                ) {
                                    MainTopBar(
                                        currentRoute = tabRoute,
                                        navController = tabNavController,
                                        mainUIState = mainUIState,
                                        titleOverride = mainShellSystemTitle,
                                        onUpdateQueryString = { mainViewModel.changeQueryString(it) },
                                        onSearchSubmit = { settingsManager.addRecentSearch(mainUIState.searchQuery) },
                                        onRescanLibraryPressed = onRescanLibraryPressed,
                                        onScrapePlatformPressed = onScrapePlatformPressed,
                                        onScrapeAllPlatformsPressed = { showBatchScrapeAllDialog = true },
                                        onCancelScrapePlatform = onCancelScrapePlatform,
                                        isSystemSearchActive = isSystemSearchActive,
                                        systemSearchQuery = systemSearchQuery,
                                        onSystemSearchToggle = { active ->
                                            isSystemSearchActive = active
                                            if (!active) {
                                                systemSearchQuery = ""
                                                focusContentAfterSearch()
                                            }
                                        },
                                        onSystemSearchQueryChange = { systemSearchQuery = it },
                                        isFavoritesSearchActive = isFavoritesSearchActive,
                                        favoritesSearchQuery = favoritesSearchQuery,
                                        onFavoritesSearchToggle = { active ->
                                            isFavoritesSearchActive = active
                                            if (!active) {
                                                favoritesSearchQuery = ""
                                                focusContentAfterSearch()
                                            }
                                        },
                                        onFavoritesSearchQueryChange = { favoritesSearchQuery = it },
                                        onSortPressed = { showSortDialog = true },
                                        isGridView = isGridView,
                                        onToggleViewMode = {
                                            settingsManager.setGameViewMode(if (isGridView) "LIST" else "GRID")
                                        },
                                        platformLayoutMode = platformLayoutMode,
                                        onSelectPlatformLayoutMode = { mode ->
                                            settingsManager.setPlatformLayoutMode(mode)
                                        },
                                        platformGamesLayoutMode = openPlatformLayoutMode,
                                        onSelectPlatformGamesLayoutMode = { mode ->
                                            openPlatformId?.let { settingsManager.setPlatformGamesLayoutMode(it, mode) }
                                        },
                                        onUseDefaultPlatformGamesLayoutMode =
                                            openPlatformId?.takeIf { platformGamesLayouts.hasOwnMode(it) }?.let { platformId ->
                                                { settingsManager.setPlatformGamesLayoutMode(platformId, null) }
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
                                        onNavigateTopLevel = onNavigateTopLevelFromUi,
                                        skipFocus = skipShellTopLevelFocus,
                                        searchFocusRequestToken = searchFocusRequestToken,
                                        onSearchFocusRequestHandled = { searchFocusRequestToken = 0 },
                                        searchActionFocusRequester =
                                            if (tabRoute == MainRoute.SYSTEM_GAMES &&
                                                openPlatformLayoutMode == PlatformGamesLayoutMode.VERTICAL_CAROUSEL
                                            ) {
                                                topBarSearchFocusRequester
                                            } else {
                                                null
                                            },
                                    )
                                }
                            }
                        },
                        bottomBar = {
                            if (!layoutConfig.useTopBarNavigation && tabRoute.showBottomNavigation) {
                                MainNavigationBar(
                                    currentRoute = tabRoute,
                                    navController = tabNavController,
                                    skipFocus = skipShellTopLevelFocus,
                                    onNavigateTopLevel = onNavigateTopLevelFromUi,
                                )
                            }
                        },
                    ) { padding ->
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .focusRequester(tabContentFocusRequester)
                                    .onFocusChanged { tabContentHasFocus = it.hasFocus },
                        ) {
                            NavHost(
                                modifier = Modifier.fillMaxSize(),
                                navController = tabNavController,
                                startDestination = MainRoute.HOME.route,
                                enterTransition = {
                                    val from = initialState.destination.route
                                    val to = targetState.destination.route
                                    val dir = TabTransitionSpec.horizontalSlideDirection(from, to)
                                    when {
                                        dir != 0 ->
                                            slideInHorizontally(
                                                animationSpec = tween(240, easing = FastOutSlowInEasing),
                                            ) { fullWidth -> dir * fullWidth } + fadeIn(animationSpec = tween(180))
                                        TabTransitionSpec.isSystemsToGamesTransition(from, to) -> {
                                            val axis =
                                                TabTransitionSpec.systemGamesTransitionAxis(
                                                    platformLayoutMode,
                                                    platformGamesLayouts.modeOf(targetState.arguments?.getString("metaSystemId")),
                                                )
                                            if (axis == SystemGamesTransitionAxis.VERTICAL) {
                                                slideInVertically(
                                                    animationSpec = tween(260, easing = FastOutSlowInEasing),
                                                ) { (it * 0.45f).roundToInt() } + fadeIn(animationSpec = tween(200))
                                            } else {
                                                slideInHorizontally(
                                                    animationSpec = tween(260, easing = FastOutSlowInEasing),
                                                ) { (it * 0.45f).roundToInt() } + fadeIn(animationSpec = tween(200))
                                            }
                                        }
                                        else -> fadeIn(animationSpec = tween(180))
                                    }
                                },
                                exitTransition = {
                                    val from = initialState.destination.route
                                    val to = targetState.destination.route
                                    val dir = TabTransitionSpec.horizontalSlideDirection(from, to)
                                    when {
                                        dir != 0 ->
                                            slideOutHorizontally(
                                                animationSpec = tween(240, easing = FastOutSlowInEasing),
                                            ) { fullWidth -> -dir * fullWidth } + fadeOut(animationSpec = tween(180))
                                        TabTransitionSpec.isSystemsToGamesTransition(from, to) -> {
                                            val axis =
                                                TabTransitionSpec.systemGamesTransitionAxis(
                                                    platformLayoutMode,
                                                    platformGamesLayouts.modeOf(targetState.arguments?.getString("metaSystemId")),
                                                )
                                            if (axis == SystemGamesTransitionAxis.VERTICAL) {
                                                slideOutVertically(
                                                    animationSpec = tween(240, easing = FastOutSlowInEasing),
                                                ) { -(it * 0.30f).roundToInt() } + fadeOut(animationSpec = tween(180))
                                            } else {
                                                slideOutHorizontally(
                                                    animationSpec = tween(240, easing = FastOutSlowInEasing),
                                                ) { -(it * 0.30f).roundToInt() } + fadeOut(animationSpec = tween(180))
                                            }
                                        }
                                        else -> fadeOut(animationSpec = tween(180))
                                    }
                                },
                                popEnterTransition = {
                                    val from = initialState.destination.route
                                    val to = targetState.destination.route
                                    val dir = TabTransitionSpec.horizontalSlideDirection(from, to)
                                    when {
                                        dir != 0 ->
                                            slideInHorizontally(
                                                animationSpec = tween(240, easing = FastOutSlowInEasing),
                                            ) { fullWidth -> dir * fullWidth } + fadeIn(animationSpec = tween(180))
                                        TabTransitionSpec.isGamesToSystemsTransition(from, to) -> {
                                            val axis =
                                                TabTransitionSpec.systemGamesTransitionAxis(
                                                    platformLayoutMode,
                                                    platformGamesLayouts.modeOf(initialState.arguments?.getString("metaSystemId")),
                                                )
                                            if (axis == SystemGamesTransitionAxis.VERTICAL) {
                                                slideInVertically(
                                                    animationSpec = tween(240, easing = FastOutSlowInEasing),
                                                ) { -(it * 0.30f).roundToInt() } + fadeIn(animationSpec = tween(200))
                                            } else {
                                                slideInHorizontally(
                                                    animationSpec = tween(240, easing = FastOutSlowInEasing),
                                                ) { -(it * 0.30f).roundToInt() } + fadeIn(animationSpec = tween(200))
                                            }
                                        }
                                        else -> fadeIn(animationSpec = tween(180))
                                    }
                                },
                                popExitTransition = {
                                    val from = initialState.destination.route
                                    val to = targetState.destination.route
                                    val dir = TabTransitionSpec.horizontalSlideDirection(from, to)
                                    when {
                                        dir != 0 ->
                                            slideOutHorizontally(
                                                animationSpec = tween(240, easing = FastOutSlowInEasing),
                                            ) { fullWidth -> -dir * fullWidth } + fadeOut(animationSpec = tween(180))
                                        TabTransitionSpec.isGamesToSystemsTransition(from, to) -> {
                                            val axis =
                                                TabTransitionSpec.systemGamesTransitionAxis(
                                                    platformLayoutMode,
                                                    platformGamesLayouts.modeOf(initialState.arguments?.getString("metaSystemId")),
                                                )
                                            if (axis == SystemGamesTransitionAxis.VERTICAL) {
                                                slideOutVertically(
                                                    animationSpec = tween(260, easing = FastOutSlowInEasing),
                                                ) { (it * 0.45f).roundToInt() } + fadeOut(animationSpec = tween(180))
                                            } else {
                                                slideOutHorizontally(
                                                    animationSpec = tween(260, easing = FastOutSlowInEasing),
                                                ) { (it * 0.45f).roundToInt() } + fadeOut(animationSpec = tween(180))
                                            }
                                        }
                                        else -> fadeOut(animationSpec = tween(180))
                                    }
                                },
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
                                        onGameDetails = openGameDetails,
                                        onGamePlay = onGameQuickPlay,
                                        onGameLongClick = onGameLongClick,
                                        onGameFavoriteToggle = onGameFavoriteToggle,
                                        onOpenCoreSelection = { rootNavController.navigateToRoute(MainRoute.SETTINGS_CORES_SELECTION) },
                                        onOpenAppearanceSettings = { rootNavController.navigateToRoute(MainRoute.SETTINGS_APPEARANCE) },
                                        onOpenPlayActivity = { rootNavController.navigateToRoute(MainRoute.PLAY_ACTIVITY) },
                                        missingCoresCount = missingCoresCardCount,
                                        onDownloadMissingCores = { mainViewModel.onDownloadMissingCoresFromCard() },
                                        onDismissMissingCores = { mainViewModel.onDismissMissingCoresCard() },
                                        coreUpdatesCount = coreUpdatesCardCount,
                                        onOpenCoreUpdates = { rootNavController.navigateToCoresSelection(tab = 1) },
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
                                        modifier = if (platformLayoutMode.isCarousel) Modifier.fillMaxSize() else Modifier.padding(padding),
                                        navController = tabNavController,
                                        viewModel =
                                            viewModel(
                                                factory =
                                                    MetaSystemsViewModel.Factory(
                                                        retrogradeDb,
                                                        applicationContext,
                                                    ),
                                            ),
                                        layoutMode = platformLayoutMode,
                                        contentPadding = if (platformLayoutMode.isCarousel) padding else PaddingValues(),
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
                                    val gamesViewModel: GamesViewModel =
                                        viewModel(
                                            factory =
                                                GamesViewModel.Factory(
                                                    retrogradeDb,
                                                    metaSystem,
                                                ),
                                        )
                                    val gamesLayoutMode = platformGamesLayouts.modeOf(metaSystemIdArg)
                                    val carouselOrientation = gamesLayoutMode.carouselOrientation
                                    if (carouselOrientation != null) {
                                        val systemTitle =
                                            if (metaSystem == null) {
                                                getString(R.string.system_all_games_title)
                                            } else {
                                                getString(metaSystem.titleResId)
                                            }
                                        GamesCoverflowScreen(
                                            modifier = Modifier.fillMaxSize(),
                                            viewModel = gamesViewModel,
                                            systemTitle = systemTitle,
                                            orientation = carouselOrientation,
                                            coverSize = carouselCoverSize,
                                            isSearchActive = isSystemSearchActive,
                                            searchQuery = if (isSystemSearchActive) systemSearchQuery else "",
                                            sortOrder = currentSortOrder,
                                            contentPadding = padding,
                                            topBarSearchFocusRequester =
                                                if (carouselOrientation == CarouselOrientation.VERTICAL) {
                                                    topBarSearchFocusRequester
                                                } else {
                                                    null
                                                },
                                            onVerticalCoverFocusRequesterChange =
                                                if (carouselOrientation == CarouselOrientation.VERTICAL) {
                                                    { verticalCarouselCoverFocusRequester = it }
                                                } else {
                                                    null
                                                },
                                            directPlayOnTap = directPlayOnTap,
                                            onGameClick = onGameClick,
                                            onGameQuickPlay = onGameQuickPlay,
                                            onGameDetails = openGameDetails,
                                            onGameLongClick = onGameLongClick,
                                        )
                                    } else {
                                        GamesScreen(
                                            modifier = Modifier.padding(padding),
                                            viewModel = gamesViewModel,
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
                                            isGridView = gamesLayoutMode == PlatformGamesLayoutMode.GRID,
                                            showQuickPlayButton = gridQuickPlay,
                                            onGameClick = onGameClick,
                                            onGameQuickPlay = onGameQuickPlay,
                                            onGameLongClick = onGameLongClick,
                                            onGameFavoriteToggle = onGameFavoriteToggle,
                                        )
                                    }
                                }
                            }

                            BackHandler(enabled = tabRoute == MainRoute.SYSTEM_GAMES && isSystemSearchActive) {
                                isSystemSearchActive = false
                                systemSearchQuery = ""
                                focusContentAfterSearch()
                            }

                            BackHandler(enabled = tabRoute == MainRoute.FAVORITES && isFavoritesSearchActive) {
                                isFavoritesSearchActive = false
                                favoritesSearchQuery = ""
                                focusContentAfterSearch()
                            }

                            ControllerLetterOverlay(
                                overlayState = controllerNavigation.activeLetterOverlay,
                            )
                        }
                    }
                }

                composable(MainRoute.SETTINGS) {
                    SettingsWindow(
                        route = MainRoute.SETTINGS,
                        isActiveTarget = transition.targetState == EnterExitState.Visible,
                    ) { settingsPadding ->
                        SettingsHubScreen(
                            modifier = Modifier.padding(settingsPadding),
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
                            navController = rootNavController,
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
                }
                composable(MainRoute.SETTINGS_STORAGE) { entry ->
                    val highlightKey = rememberConsumedHighlightKey(entry)
                    SettingsWindow(
                        route = MainRoute.SETTINGS_STORAGE,
                        isActiveTarget = transition.targetState == EnterExitState.Visible,
                    ) { settingsPadding ->
                        StorageSettingsScreen(
                            modifier = Modifier.padding(settingsPadding),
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
                            navController = rootNavController,
                            highlightKey = highlightKey,
                        )
                    }
                }
                composable(MainRoute.SETTINGS_APPEARANCE) { entry ->
                    val highlightKey = rememberConsumedHighlightKey(entry)
                    SettingsWindow(
                        route = MainRoute.SETTINGS_APPEARANCE,
                        isActiveTarget = transition.targetState == EnterExitState.Visible,
                    ) { settingsPadding ->
                        AppearanceSettingsScreen(
                            modifier = Modifier.padding(settingsPadding),
                            highlightKey = highlightKey,
                        )
                    }
                }
                composable(MainRoute.SETTINGS_GAMEPLAY) { entry ->
                    val highlightKey = rememberConsumedHighlightKey(entry)
                    SettingsWindow(
                        route = MainRoute.SETTINGS_GAMEPLAY,
                        isActiveTarget = transition.targetState == EnterExitState.Visible,
                    ) { settingsPadding ->
                        GameplaySettingsScreen(
                            modifier = Modifier.padding(settingsPadding),
                            highlightKey = highlightKey,
                        )
                    }
                }
                composable(MainRoute.SETTINGS_DISPLAY) { entry ->
                    val highlightKey = rememberConsumedHighlightKey(entry)
                    SettingsWindow(
                        route = MainRoute.SETTINGS_DISPLAY,
                        isActiveTarget = transition.targetState == EnterExitState.Visible,
                    ) { settingsPadding ->
                        DisplaySettingsScreen(
                            modifier = Modifier.padding(settingsPadding),
                            navController = rootNavController,
                            highlightKey = highlightKey,
                        )
                    }
                }
                composable(MainRoute.SETTINGS_GPU_DRIVERS) {
                    SettingsWindow(
                        route = MainRoute.SETTINGS_GPU_DRIVERS,
                        isActiveTarget = transition.targetState == EnterExitState.Visible,
                    ) { settingsPadding ->
                        GpuDriversScreen(
                            modifier = Modifier.padding(settingsPadding),
                            viewModel =
                                viewModel(
                                    factory = GpuDriversViewModel.Factory(application),
                                ),
                        )
                    }
                }
                composable(MainRoute.SETTINGS_CONTROLS) { entry ->
                    val highlightKey = rememberConsumedHighlightKey(entry)
                    SettingsWindow(
                        route = MainRoute.SETTINGS_CONTROLS,
                        isActiveTarget = transition.targetState == EnterExitState.Visible,
                    ) { settingsPadding ->
                        ControlsSettingsScreen(
                            modifier = Modifier.padding(settingsPadding),
                            navController = rootNavController,
                            highlightKey = highlightKey,
                        )
                    }
                }
                composable(MainRoute.SETTINGS_SCRAPER) { entry ->
                    val highlightKey = rememberConsumedHighlightKey(entry)
                    SettingsWindow(
                        route = MainRoute.SETTINGS_SCRAPER,
                        isActiveTarget = transition.targetState == EnterExitState.Visible,
                    ) { settingsPadding ->
                        ScraperSettingsScreen(
                            modifier = Modifier.padding(settingsPadding),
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
                }
                composable(MainRoute.SETTINGS_RETROACHIEVEMENTS) { entry ->
                    val highlightKey = rememberConsumedHighlightKey(entry)
                    SettingsWindow(
                        route = MainRoute.SETTINGS_RETROACHIEVEMENTS,
                        isActiveTarget = transition.targetState == EnterExitState.Visible,
                    ) { settingsPadding ->
                        RetroAchievementsSettingsScreen(
                            modifier = Modifier.padding(settingsPadding),
                            highlightKey = highlightKey,
                        )
                    }
                }
                composable(MainRoute.SETTINGS_SYSTEM) { entry ->
                    val highlightKey = rememberConsumedHighlightKey(entry)
                    SettingsWindow(
                        route = MainRoute.SETTINGS_SYSTEM,
                        isActiveTarget = transition.targetState == EnterExitState.Visible,
                    ) { settingsPadding ->
                        SystemSettingsScreen(
                            modifier = Modifier.padding(settingsPadding),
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
                            navController = rootNavController,
                            highlightKey = highlightKey,
                        )
                    }
                }
                composable(MainRoute.SETTINGS_ADVANCED) { entry ->
                    val highlightKey = rememberConsumedHighlightKey(entry)
                    SettingsWindow(
                        route = MainRoute.SETTINGS_ADVANCED,
                        isActiveTarget = transition.targetState == EnterExitState.Visible,
                    ) { settingsPadding ->
                        AdvancedSettingsScreen(
                            modifier = Modifier.padding(settingsPadding),
                            viewModel =
                                viewModel(
                                    factory =
                                        AdvancedSettingsViewModel.Factory(
                                            applicationContext,
                                            settingsInteractor,
                                        ),
                                ),
                            navController = rootNavController,
                            highlightKey = highlightKey,
                            onResetSettings = {
                                isSettingsSearchActive = false
                                settingsSearchQuery = ""
                            },
                        )
                    }
                }
                composable(MainRoute.SETTINGS_LOGS) {
                    SettingsWindow(
                        route = MainRoute.SETTINGS_LOGS,
                        isActiveTarget = transition.targetState == EnterExitState.Visible,
                    ) { settingsPadding ->
                        LogsConsoleScreen(
                            modifier = Modifier.padding(settingsPadding),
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
                }
                composable(MainRoute.SETTINGS_BIOS) { entry ->
                    val highlightKey = rememberConsumedHighlightKey(entry)
                    SettingsWindow(
                        route = MainRoute.SETTINGS_BIOS,
                        isActiveTarget = transition.targetState == EnterExitState.Visible,
                    ) { settingsPadding ->
                        BiosScreen(
                            modifier = Modifier.padding(settingsPadding),
                            viewModel =
                                viewModel(
                                    factory = BiosSettingsViewModel.Factory(biosManager, directoriesManager),
                                ),
                            highlightKey = highlightKey,
                        )
                    }
                }
                composable(MainRoute.SETTINGS_CORES_SELECTION) { entry ->
                    val initialTab = entry.arguments?.getInt("tab") ?: 0
                    SettingsWindow(
                        route = MainRoute.SETTINGS_CORES_SELECTION,
                        isActiveTarget = transition.targetState == EnterExitState.Visible,
                    ) { settingsPadding ->
                        CoresSelectionScreen(
                            modifier = Modifier.padding(settingsPadding),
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
                }
                composable(MainRoute.SETTINGS_CORE_SETTINGS) { entry ->
                    val highlightKey = rememberConsumedHighlightKey(entry)
                    SettingsWindow(
                        route = MainRoute.SETTINGS_CORE_SETTINGS,
                        isActiveTarget = transition.targetState == EnterExitState.Visible,
                    ) { settingsPadding ->
                        CoreSettingsScreen(
                            modifier = Modifier.padding(settingsPadding),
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
                            navController = rootNavController,
                            highlightKey = highlightKey,
                        )
                    }
                }
                composable(MainRoute.SETTINGS_CORE_SETTINGS_DETAIL) { entry ->
                    val systemId = entry.arguments?.getString("systemId") ?: return@composable
                    val coreId = entry.arguments?.getString("coreId")
                    val coreDetailTitle =
                        remember(systemId) {
                            runCatching { GameSystem.findById(systemId) }
                                .getOrNull()
                                ?.titleResId
                                ?.let { getString(it) }
                        }
                    SettingsWindow(
                        route = MainRoute.SETTINGS_CORE_SETTINGS_DETAIL,
                        isActiveTarget = transition.targetState == EnterExitState.Visible,
                        titleOverride = coreDetailTitle,
                    ) { settingsPadding ->
                        CoreSettingsDetailScreen(
                            modifier = Modifier.padding(settingsPadding),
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
                            navController = rootNavController,
                        )
                    }
                }
                composable(MainRoute.SETTINGS_INPUT_DEVICES) { entry ->
                    val highlightKey = rememberConsumedHighlightKey(entry)
                    SettingsWindow(
                        route = MainRoute.SETTINGS_INPUT_DEVICES,
                        isActiveTarget = transition.targetState == EnterExitState.Visible,
                    ) { settingsPadding ->
                        InputDevicesSettingsScreen(
                            modifier = Modifier.padding(settingsPadding),
                            viewModel =
                                viewModel(
                                    factory =
                                        InputDevicesSettingsViewModel.Factory(
                                            applicationContext,
                                            inputDeviceManager,
                                        ),
                                ),
                            highlightKey = highlightKey,
                        )
                    }
                }
                composable(MainRoute.SETTINGS_SAVE_SYNC) {
                    SettingsWindow(
                        route = MainRoute.SETTINGS_SAVE_SYNC,
                        isActiveTarget = transition.targetState == EnterExitState.Visible,
                    ) { settingsPadding ->
                        SaveSyncSettingsScreen(
                            modifier = Modifier.padding(settingsPadding),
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
                }
                composable(MainRoute.SETTINGS_BACKUP_RESTORE) {
                    SettingsWindow(
                        route = MainRoute.SETTINGS_BACKUP_RESTORE,
                        isActiveTarget = transition.targetState == EnterExitState.Visible,
                    ) { settingsPadding ->
                        BackupRestoreSettingsScreen(
                            modifier = Modifier.padding(settingsPadding),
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
                }
                composable(MainRoute.SETTINGS_OVERLAYS) {
                    SettingsWindow(
                        route = MainRoute.SETTINGS_OVERLAYS,
                        isActiveTarget = transition.targetState == EnterExitState.Visible,
                    ) { settingsPadding ->
                        OverlayManagerPanel(
                            gameId = null,
                            systemId = null,
                            showTvOption = true,
                            modifier = Modifier.padding(settingsPadding),
                        )
                    }
                }
                composable(MainRoute.SETTINGS_ABOUT) {
                    SettingsWindow(
                        route = MainRoute.SETTINGS_ABOUT,
                        isActiveTarget = transition.targetState == EnterExitState.Visible,
                    ) { settingsPadding ->
                        AboutScreen(
                            modifier = Modifier.padding(settingsPadding),
                        )
                    }
                }
                composable(MainRoute.PLAY_ACTIVITY) {
                    val isActiveTarget = transition.targetState == EnterExitState.Visible
                    if (isActiveTarget) {
                        BackHandler {
                            rootNavController.popBackStack()
                        }
                    }
                    PlayActivityScreen(
                        viewModel =
                            viewModel(
                                factory = PlayActivityViewModel.Factory(applicationContext, retrogradeDb),
                            ),
                        onBack = { rootNavController.popBackStack() },
                        onGameDetails = openGameDetails,
                        contentFocusRequester = if (isActiveTarget) overlayContentFocusRequester else null,
                        onContentFocusChanged =
                            if (isActiveTarget) {
                                { overlayContentHasFocus = it }
                            } else {
                                null
                            },
                        onTopBarFocusChanged =
                            if (isActiveTarget) {
                                { topBarHasFocus = it }
                            } else {
                                null
                            },
                    )
                }
                composable(MainRoute.GAME_DETAILS) { entry ->
                    val gameId = entry.arguments?.getInt("gameId") ?: return@composable
                    val isActiveTarget = transition.targetState == EnterExitState.Visible
                    if (isActiveTarget) {
                        BackHandler {
                            rootNavController.popBackStack()
                        }
                    }
                    Surface(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .then(
                                    if (isActiveTarget) {
                                        Modifier
                                            .focusRequester(overlayContentFocusRequester)
                                            .onFocusChanged { overlayContentHasFocus = it.hasFocus }
                                    } else {
                                        Modifier
                                    },
                                ),
                        color = MaterialTheme.colorScheme.background,
                        contentColor = MaterialTheme.colorScheme.onBackground,
                    ) {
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
                            onBack = { rootNavController.popBackStack() },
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
                                    val currentTabEntry = tabNavController.currentBackStackEntry
                                    val alreadyAtTargetSystem =
                                        currentTabEntry?.destination?.route == MainRoute.SYSTEM_GAMES.route &&
                                            currentTabEntry.arguments?.getString("metaSystemId") == targetMetaId
                                    if (!alreadyAtTargetSystem) {
                                        tabNavController.navigate(
                                            MainRoute.SYSTEM_GAMES.route.replace("{metaSystemId}", targetMetaId),
                                        ) {
                                            launchSingleTop = true
                                        }
                                    }
                                    rootNavController.popBackStack(MainRoute.MAIN_SHELL.route, inclusive = false)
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
                                val currentTabEntry = tabNavController.currentBackStackEntry
                                val alreadyAtTargetSystem =
                                    currentTabEntry?.destination?.route == MainRoute.SYSTEM_GAMES.route &&
                                        currentTabEntry.arguments?.getString("metaSystemId") == targetMetaId
                                if (!alreadyAtTargetSystem) {
                                    tabNavController.navigate(
                                        MainRoute.SYSTEM_GAMES.route.replace("{metaSystemId}", targetMetaId),
                                    ) {
                                        launchSingleTop = true
                                    }
                                }
                                rootNavController.popBackStack(MainRoute.MAIN_SHELL.route, inclusive = false)
                            },
                        )
                    }
                }
            }

            MainGameContextActions(
                selectedGameState = selectedGameState,
                shortcutSupported = gameInteractor.supportShortcuts(),
                onGamePlay = launchGamePlay,
                onGameRestart = launchGameRestart,
                onGameInfo = { rootNavController.navigateToGameDetails(it.id) },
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
                onAspectRatioResolved = { requestId, aspectRatio ->
                    launchTransitionController.updateResolvedAspectRatio(requestId, aspectRatio)
                },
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
            UiNavigationShortcutType.GAME_DETAILS,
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

private const val FOCUS_DESTINATION_TIMEOUT_MS = 1500L
private const val HOME_UPDATE_DELAY_MS = 400L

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
