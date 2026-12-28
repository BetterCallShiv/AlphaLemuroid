@file:Suppress("UNUSED", "INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")

package com.swordfish.lemuroid.app.mobile.feature.gamemenu

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.game.overlay.OverlayManagerPanel
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.cheats.CheatsOverflowMenu
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.cheats.GameMenuCheatsScreen
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.cheats.GameMenuCheatsViewModel
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.cheats.GameMenuEditCheatScreen
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.coreoptions.GameMenuCoreOptionsScreen
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.coreoptions.GameMenuCoreOptionsViewModel
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.states.GameMenuStatesScreen
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.states.GameMenuStatesViewModel
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.AppTheme
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LocalImmersiveUi
import com.swordfish.lemuroid.app.mobile.shared.controller.MenuButtonSwap
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.amoledOverlayBorder
import com.swordfish.lemuroid.app.shared.GameMenuContract
import com.swordfish.lemuroid.app.shared.settings.OverscanCropConfig
import com.swordfish.lemuroid.app.shared.coreoptions.CoreOption
import com.swordfish.lemuroid.app.shared.coreoptions.LemuroidCoreOption
import com.swordfish.lemuroid.app.shared.input.InputDeviceManager
import com.swordfish.lemuroid.common.kotlin.serializable
import com.swordfish.lemuroid.lib.android.RetrogradeComponentActivity
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.saves.StatesManager
import com.swordfish.lemuroid.lib.saves.StatesPreviewManager
import com.swordfish.touchinput.radial.sensors.TiltConfiguration
import java.security.InvalidParameterException
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

class GameMenuActivity : RetrogradeComponentActivity() {
    @Inject
    lateinit var inputDeviceManager: InputDeviceManager

    @Inject
    lateinit var statesManager: StatesManager

    @Inject
    lateinit var statesPreviewManager: StatesPreviewManager

    @Inject
    lateinit var retrogradeDb: RetrogradeDatabase

    data class GameMenuRequest(
        val coreOptions: List<LemuroidCoreOption>,
        val advancedCoreOptions: List<LemuroidCoreOption>,
        val allCoreOptions: List<CoreOption>,
        val game: Game,
        val coreConfig: SystemCoreConfig,
        val statesSupported: Boolean,
        val audioEnabled: Boolean,
        val fastForwardSupported: Boolean,
        val fastForwardEnabled: Boolean,
        val fastForwardSpeed: Int,
        val rewindSupported: Boolean,
        val rewindEnabled: Boolean,
        val rewindSpeed: Int,
        val rewindMode: String,
        val numDisks: Int,
        val currentDisk: Int,
        val currentTiltConfiguration: TiltConfiguration,
        val allTiltConfigurations: List<TiltConfiguration>,
        val hdMode: Boolean,
        val screenFilter: String,
        val casSharpening: Boolean,
        val showFps: Boolean,
        val aspectRatioMode: String,
        val overscanCrop: OverscanCropConfig,
        val avoidDisplayCutout: Boolean,
        val vulkanSession: Boolean,
        val activeGpuDriverName: String? = null,
        val activeGpuDriverKey: String = com.swordfish.lemuroid.app.shared.vulkan.VulkanDeviceState.SYSTEM_DRIVER_KEY,
    )

    private var pendingProfileChanged = false
    private var pendingCheatsRestartRequired = false
    private var openedAtMs = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingProfileChanged = savedInstanceState?.getBoolean(KEY_PENDING_PROFILE_CHANGED, false) ?: false
        pendingCheatsRestartRequired =
            savedInstanceState?.getBoolean(KEY_PENDING_CHEATS_RESTART_REQUIRED, false) ?: false
        updatePendingActivityResult()

        enableEdgeToEdge(
            SystemBarStyle.dark(Color.TRANSPARENT),
            SystemBarStyle.dark(Color.TRANSPARENT),
        )
        hideSystemUI()

        val extras = intent.extras

        val coreConfig =
            intent.serializable<SystemCoreConfig>(GameMenuContract.EXTRA_SYSTEM_CORE_CONFIG)
                ?: throw InvalidParameterException("Missing EXTRA_SYSTEM_CORE_CONFIG")
        val gameMenuRequest =
            GameMenuRequest(
                coreOptions =
                    intent.serializable<Array<LemuroidCoreOption>>(GameMenuContract.EXTRA_CORE_OPTIONS)
                        ?.toList()
                        ?: throw InvalidParameterException("Missing EXTRA_CORE_OPTIONS"),
                advancedCoreOptions =
                    intent.serializable<Array<LemuroidCoreOption>>(GameMenuContract.EXTRA_ADVANCED_CORE_OPTIONS)
                        ?.toList()
                        ?: throw InvalidParameterException("Missing EXTRA_ADVANCED_CORE_OPTIONS"),
                allCoreOptions =
                    intent.serializable<Array<CoreOption>>(GameMenuContract.EXTRA_ALL_CORE_OPTIONS)
                        ?.toList()
                        ?: emptyList(),
                game =
                    intent.serializable<Game>(GameMenuContract.EXTRA_GAME)
                        ?: throw InvalidParameterException("Missing EXTRA_GAME"),
                coreConfig = coreConfig,
                statesSupported =
                    extras?.getBoolean(
                        GameMenuContract.EXTRA_STATES_SUPPORTED,
                        coreConfig.statesSupported,
                    ) ?: coreConfig.statesSupported,
                audioEnabled =
                    extras?.getBoolean(GameMenuContract.EXTRA_AUDIO_ENABLED, false) ?: false,
                fastForwardSupported =
                    extras?.getBoolean(GameMenuContract.EXTRA_FAST_FORWARD_SUPPORTED, false) ?: false,
                fastForwardEnabled =
                    extras?.getBoolean(GameMenuContract.EXTRA_FAST_FORWARD, false) ?: false,
                fastForwardSpeed =
                    extras?.getInt(GameMenuContract.EXTRA_FAST_FORWARD_SPEED, 2) ?: 2,
                rewindSupported =
                    extras?.getBoolean(GameMenuContract.EXTRA_REWIND_SUPPORTED, false) ?: false,
                rewindEnabled =
                    extras?.getBoolean(GameMenuContract.EXTRA_REWIND_ENABLED, false) ?: false,
                rewindSpeed =
                    extras?.getInt(GameMenuContract.EXTRA_REWIND_SPEED, 1) ?: 1,
                rewindMode =
                    extras?.getString(GameMenuContract.EXTRA_REWIND_MODE) ?: "hold",
                numDisks =
                    extras?.getInt(GameMenuContract.EXTRA_DISKS, 0) ?: 0,
                currentDisk =
                    extras?.getInt(GameMenuContract.EXTRA_CURRENT_DISK, 0) ?: 0,
                currentTiltConfiguration =
                    intent.serializable<TiltConfiguration>(GameMenuContract.EXTRA_CURRENT_TILT_CONFIG)
                        ?: TiltConfiguration.Disabled,
                allTiltConfigurations =
                    intent.serializable<Array<TiltConfiguration>>(GameMenuContract.EXTRA_TILT_ALL_CONFIGS)
                        ?.toList()
                        ?: emptyList(),
                hdMode = extras?.getBoolean(GameMenuContract.EXTRA_HD_MODE, false) ?: false,
                screenFilter = extras?.getString(GameMenuContract.EXTRA_SCREEN_FILTER) ?: "auto",
                casSharpening = extras?.getBoolean(GameMenuContract.EXTRA_CAS_SHARPENING, false) ?: false,
                showFps = extras?.getBoolean(GameMenuContract.EXTRA_SHOW_FPS, false) ?: false,
                aspectRatioMode = extras?.getString(GameMenuContract.EXTRA_ASPECT_RATIO_MODE) ?: "original",
                overscanCrop =
                    OverscanCropConfig.parse(
                        extras?.getString(GameMenuContract.EXTRA_OVERSCAN_CROP),
                    ),
                avoidDisplayCutout = extras?.getBoolean(GameMenuContract.EXTRA_AVOID_DISPLAY_CUTOUT, true) ?: true,
                vulkanSession = extras?.getBoolean(GameMenuContract.EXTRA_VULKAN_SESSION, false) ?: false,
                activeGpuDriverName = extras?.getString(GameMenuContract.EXTRA_ACTIVE_GPU_DRIVER_NAME),
                activeGpuDriverKey =
                    extras?.getString(GameMenuContract.EXTRA_ACTIVE_GPU_DRIVER_KEY)
                        ?.takeIf { it.isNotBlank() }
                        ?: com.swordfish.lemuroid.app.shared.vulkan.VulkanDeviceState.SYSTEM_DRIVER_KEY,
            )

        setContent {
            GameMenuScreen(gameMenuRequest)
        }
    }

    override fun onResume() {
        super.onResume()
        if (openedAtMs == 0L) openedAtMs = SystemClock.uptimeMillis()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        super.dispatchKeyEvent(event) ||
            MenuButtonSwap.handle(window.decorView, event) { super.dispatchKeyEvent(it) }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean =
        event.downTime < openedAtMs + OPENING_TOUCH_GUARD_MS || super.dispatchTouchEvent(event)

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemUI()
        }
    }

    private fun hideSystemUI() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes =
                window.attributes.apply {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
        }
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun GameMenuScreen(gameMenuRequest: GameMenuRequest) {
        AppTheme {
            CompositionLocalProvider(LocalImmersiveUi provides true) {
            val navController = rememberNavController()
            val navBackStackEntry = navController.currentBackStackEntryAsState()
            val currentDestination = navBackStackEntry.value?.destination

            val currentRoute =
                currentDestination?.route
                    ?.let { GameMenuRoute.findByRoute(it) }
                    ?: GameMenuRoute.HOME

            val cheatsViewModel: GameMenuCheatsViewModel =
                viewModel(
                    viewModelStoreOwner = this@GameMenuActivity,
                    factory =
                        GameMenuCheatsViewModel.Factory(
                            applicationContext,
                            gameMenuRequest,
                            retrogradeDb.cheatDao(),
                            retrogradeDb.dataFileDao(),
                        ),
                )

            val cheatsRestartRequired by cheatsViewModel.restartRequiredForCheats.collectAsState()
            LaunchedEffect(cheatsRestartRequired) {
                setCheatsRestartRequired(cheatsRestartRequired)
            }

            SideMenu(onDismiss = { onResult { } }) { isCompactHeight, isLandscape ->
                val navIcon: @Composable () -> Unit = {
                    AnimatedContent(targetState = currentRoute.canGoBack(), label = "Back") { canGoBack ->
                        if (canGoBack) {
                            IconButton(onClick = { navController.popBackStack() }) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    stringResource(R.string.back),
                                )
                            }
                        } else {
                            IconButton(onClick = { onResult { } }) {
                                Icon(
                                    Icons.Filled.Close,
                                    stringResource(R.string.close),
                                )
                            }
                        }
                    }
                }
                val actionContent: @Composable () -> Unit = {
                    if (currentRoute == GameMenuRoute.HOME && isLandscape) {
                        IconButton(onClick = { onResult { putExtra(GameMenuContract.RESULT_QUIT, true) } }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                                contentDescription = stringResource(R.string.game_menu_quit),
                            )
                        }
                    } else if (currentRoute == GameMenuRoute.CHEATS) {
                        CheatsOverflowMenu(viewModel = cheatsViewModel)
                    }
                }

                if (isCompactHeight) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        navIcon()
                        Text(
                            text = stringResource(currentRoute.titleId),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        actionContent()
                    }
                } else {
                    TopAppBar(
                        title = { Text(stringResource(currentRoute.titleId)) },
                        windowInsets = WindowInsets(0.dp),
                        navigationIcon = navIcon,
                        actions = { actionContent() },
                    )
                }
                Divider(modifier = Modifier.fillMaxWidth())

                val inputModeManager = LocalInputModeManager.current
                val contentFocusRequester = remember { FocusRequester() }
                var contentHasFocus by remember { mutableStateOf(false) }
                LaunchedEffect(navBackStackEntry.value) {
                    val entry = navBackStackEntry.value ?: return@LaunchedEffect
                    snapshotFlow { inputModeManager.inputMode }.first { it == InputMode.Keyboard }
                    withTimeoutOrNull(CONTENT_FOCUS_TIMEOUT_MS) {
                        while (true) {
                            withFrameNanos { }
                            if (entry.lifecycle.currentState != Lifecycle.State.RESUMED) continue
                            withFrameNanos { }
                            if (contentHasFocus) break
                            runCatching { contentFocusRequester.requestFocus() }
                        }
                    }
                }

                NavHost(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .focusRequester(contentFocusRequester)
                            .onFocusChanged { contentHasFocus = it.hasFocus },
                    navController = navController,
                    startDestination = GameMenuRoute.HOME.route,
                    enterTransition = { fadeIn() },
                    exitTransition = { fadeOut() },
                ) {
                    composable(GameMenuRoute.HOME) {
                        GameMenuHomeScreen(
                            navController = navController,
                            gameMenuRequest = gameMenuRequest,
                            onResult = ::onResult,
                            onProfileChanged = ::markProfileChanged,
                            showBottomQuit = !isLandscape,
                        )
                    }
                    composable(GameMenuRoute.SAVE) {
                        GameMenuStatesScreen(
                            viewModel(
                                factory =
                                    GameMenuStatesViewModel.Factory(
                                        application,
                                        gameMenuRequest,
                                        statesManager,
                                        false,
                                        statesPreviewManager,
                                    ),
                            ),
                            onStateClicked = {
                                onResult { putExtra(GameMenuContract.RESULT_SAVE, it) }
                            },
                        )
                    }
                    composable(GameMenuRoute.LOAD) {
                        GameMenuStatesScreen(
                            viewModel(
                                factory =
                                    GameMenuStatesViewModel.Factory(
                                        application,
                                        gameMenuRequest,
                                        statesManager,
                                        true,
                                        statesPreviewManager,
                                    ),
                            ),
                            onStateClicked = {
                                onResult { putExtra(GameMenuContract.RESULT_LOAD, it) }
                            },
                        )
                    }
                    composable(GameMenuRoute.DISPLAY) {
                        GameMenuDisplayScreen(navController, gameMenuRequest, ::onResult, ::markProfileChanged)
                    }
                    composable(GameMenuRoute.OVERLAY) {
                        OverlayManagerPanel(
                            gameId = gameMenuRequest.game.id,
                            systemId = gameMenuRequest.game.systemId,
                            showTvOption = false,
                        )
                    }
                    composable(GameMenuRoute.OPTIONS) {
                        GameMenuCoreOptionsScreen(
                            viewModel(
                                factory = GameMenuCoreOptionsViewModel.Factory(application, inputDeviceManager),
                            ),
                            gameMenuRequest,
                            ::onResult,
                            ::markProfileChanged,
                        )
                    }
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
                            systemId = gameMenuRequest.game.systemId,
                            onSaved = { navController.popBackStack() },
                        )
                    }
                    composable(GameMenuRoute.EDIT_CHEAT) {
                        GameMenuEditCheatScreen(
                            viewModel = cheatsViewModel,
                            systemId = gameMenuRequest.game.systemId,
                            onSaved = { navController.popBackStack() },
                        )
                    }
                }
            }
            }
        }
    }

    @Composable
    private fun SideMenu(
        onDismiss: () -> Unit,
        content: @Composable (isCompactHeight: Boolean, isLandscape: Boolean) -> Unit,
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.CenterEnd,
        ) {
            val isCompactHeight = maxHeight < 500.dp
            val isLandscape = maxWidth > maxHeight
            val panelWidth =
                remember(maxWidth, isLandscape) {
                    minOf(maxWidth * 0.85f, if (isLandscape) 380.dp else 400.dp)
                }
            val drawerShape =
                RoundedCornerShape(
                    topStart = 20.dp,
                    bottomStart = 20.dp,
                    topEnd = 0.dp,
                    bottomEnd = 0.dp,
                )

            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismiss,
                        ),
            )

            Surface(
                modifier =
                    Modifier
                        .fillMaxHeight()
                        .width(panelWidth)
                        .clip(drawerShape),
                shape = drawerShape,
                border = amoledOverlayBorder(),
            ) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(
                                WindowInsets.displayCutout.only(
                                    WindowInsetsSides.End + WindowInsetsSides.Vertical,
                                ),
                            ),
                ) {
                    content(isCompactHeight, isLandscape)
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_PENDING_PROFILE_CHANGED, pendingProfileChanged)
        outState.putBoolean(KEY_PENDING_CHEATS_RESTART_REQUIRED, pendingCheatsRestartRequired)
    }

    private fun updatePendingActivityResult() {
        if (!pendingProfileChanged && !pendingCheatsRestartRequired) {
            setResult(RESULT_CANCELED)
            return
        }
        val intent = Intent()
        if (pendingProfileChanged) {
            intent.putExtra(GameMenuContract.RESULT_GAME_PROFILE_CHANGED, true)
        }
        if (pendingCheatsRestartRequired) {
            intent.putExtra(GameMenuContract.RESULT_CHEATS_RESTART_REQUIRED, true)
        }
        setResult(RESULT_OK, intent)
    }

    private fun markProfileChanged() {
        pendingProfileChanged = true
        updatePendingActivityResult()
    }

    private fun setCheatsRestartRequired(required: Boolean) {
        if (pendingCheatsRestartRequired == required) return
        pendingCheatsRestartRequired = required
        updatePendingActivityResult()
    }

    private fun onResult(block: Intent.() -> Unit) {
        val resultIntent = Intent()
        if (pendingProfileChanged) {
            resultIntent.putExtra(GameMenuContract.RESULT_GAME_PROFILE_CHANGED, true)
        }
        if (pendingCheatsRestartRequired) {
            resultIntent.putExtra(GameMenuContract.RESULT_CHEATS_RESTART_REQUIRED, true)
        }
        resultIntent.block()
        setResult(RESULT_OK, resultIntent)
        finish()
    }

    companion object {
        private const val OPENING_TOUCH_GUARD_MS = 400L
        private const val CONTENT_FOCUS_TIMEOUT_MS = 1500L
        private const val KEY_PENDING_PROFILE_CHANGED = "pending_profile_changed"
        private const val KEY_PENDING_CHEATS_RESTART_REQUIRED = "pending_cheats_restart_required"
    }

    @dagger.Module
    abstract class Module
}
