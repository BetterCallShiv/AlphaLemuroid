package com.swordfish.lemuroid.app.shared.game

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.os.Process
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewTreeObserver
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import coil.imageLoader
import coil.request.ImageRequest
import com.swordfish.lemuroid.BuildConfig
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.game.GameActivity
import com.swordfish.lemuroid.app.mobile.feature.game.GameService
import com.swordfish.lemuroid.app.mobile.feature.settings.SettingsManager
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.AppTheme
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LocalImmersiveUi
import com.swordfish.lemuroid.app.shared.GameMenuContract
import com.swordfish.lemuroid.app.shared.ImmersiveActivity
import com.swordfish.lemuroid.app.shared.coreoptions.CoreOption
import com.swordfish.lemuroid.app.shared.coreoptions.LemuroidCoreOption
import com.swordfish.lemuroid.app.shared.covers.GameIcons
import com.swordfish.lemuroid.app.shared.game.viewmodel.GameViewModelSideEffects
import com.swordfish.lemuroid.app.shared.input.InputDeviceManager
import com.swordfish.lemuroid.app.shared.rumble.RumbleManager
import com.swordfish.lemuroid.app.shared.settings.ControllerConfigsManager
import com.swordfish.lemuroid.app.shared.settings.GameSpeed
import com.swordfish.lemuroid.app.shared.settings.HDModeQuality
import com.swordfish.lemuroid.app.shared.vulkan.VulkanDeviceState
import com.swordfish.lemuroid.app.tv.game.TVGameActivity
import com.swordfish.lemuroid.common.animationDuration
import com.swordfish.lemuroid.common.coroutines.launchOnState
import com.swordfish.lemuroid.common.displayToast
import com.swordfish.lemuroid.common.dump
import com.swordfish.lemuroid.common.kotlin.serializable
import com.swordfish.lemuroid.lib.cheats.CheatSupport
import com.swordfish.lemuroid.lib.core.CoreOptionCatalog
import com.swordfish.lemuroid.lib.core.CoreVariablesManager
import com.swordfish.lemuroid.lib.game.GameLoader
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.ExposedSetting
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.logging.AppLoggingManager
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.saves.SavesManager
import com.swordfish.lemuroid.lib.saves.StatesManager
import com.swordfish.lemuroid.lib.saves.StatesPreviewManager
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.touchinput.radial.sensors.TiltConfiguration
import dagger.Lazy
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import javax.inject.Inject

@OptIn(DelicateCoroutinesApi::class)
abstract class BaseGameActivity : ImmersiveActivity() {
    protected lateinit var game: Game
    private lateinit var system: GameSystem
    protected lateinit var systemCoreConfig: SystemCoreConfig

    @Inject
    lateinit var settingsManager: SettingsManager

    @Inject
    lateinit var statesManager: StatesManager

    @Inject
    lateinit var savesManager: SavesManager

    @Inject
    lateinit var statesPreviewManager: StatesPreviewManager

    @Inject
    lateinit var coreVariablesManager: CoreVariablesManager

    @Inject
    lateinit var inputDeviceManager: InputDeviceManager

    @Inject
    lateinit var gameLoader: GameLoader

    @Inject
    lateinit var controllerConfigsManager: ControllerConfigsManager

    @Inject
    lateinit var rumbleManager: RumbleManager

    @Inject
    lateinit var sharedPreferences: Lazy<SharedPreferences>

    @Inject
    lateinit var retrogradeDb: RetrogradeDatabase

    private lateinit var baseGameScreenViewModel: BaseGameScreenViewModel

    private val startGameTime = System.currentTimeMillis()
    private var accumulatedPlayTimeMs: Long = 0L
    private var foregroundResumeElapsedMs: Long = 0L
    private var sessionId: Long = 0L
    private var finishTriggered = false
    private var isRestoredSession = false
    private var autoSaveValidFrom = 0L
    private var waitingForMicPermission = false
    private var pendingLoadSave = false
    private var gameLoadStarted = false
    private var launchedWithLoadSave = false

    @Volatile
    private var destroyStarted = false
    private var isGameMenuOpen = false
    private var debugFilterReceiver: BroadcastReceiver? = null

    private val micPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            waitingForMicPermission = false
            if (!granted) {
                displayToast(R.string.game_microphone_permission_denied)
            }
            startGameLoading(pendingLoadSave)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.decorView.isForceDarkAllowed = false
        }
        setUpExceptionsHandler()
        sessionId = GameService.registerSession()
        registerDebugFilterReceiver()
        GameService.startService(applicationContext, intent)
        game = intent.getSerializableExtra(EXTRA_GAME) as Game
        systemCoreConfig = intent.getSerializableExtra(EXTRA_SYSTEM_CORE_CONFIG) as SystemCoreConfig
        system = GameSystem.findById(game.systemId)
        val showLaunchCover =
            savedInstanceState == null &&
                intent.getBooleanExtra(EXTRA_SHOW_LAUNCH_COVER, false)
        val initialCoverAspectRatio =
            GameLaunchCoverSpec.clampAspectRatio(
                intent.getFloatExtra(EXTRA_LAUNCH_COVER_ASPECT, GameLaunchCoverSpec.DEFAULT_ASPECT_RATIO),
            )
        if (showLaunchCover) {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            WindowCompat.getInsetsController(window, window.decorView).apply {
                systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
            game.displayCoverUrl()?.let { coverUrl ->
                applicationContext.imageLoader.enqueue(
                    ImageRequest.Builder(applicationContext)
                        .data(coverUrl)
                        .build(),
                )
            }
            if (GameIcons.isSupported(game)) {
                lifecycleScope.launch(Dispatchers.IO) { GameIcons.load(applicationContext, game) }
            }
        }
        waitingForMicPermission = savedInstanceState?.getBoolean(STATE_WAITING_MIC_PERMISSION, false) == true
        pendingLoadSave = savedInstanceState?.getBoolean(STATE_PENDING_LOAD_SAVE, false) == true
        accumulatedPlayTimeMs = savedInstanceState?.getLong(STATE_ACCUMULATED_PLAY_TIME_MS, 0L) ?: 0L
        val requestLoadSave = intent.getBooleanExtra(EXTRA_LOAD_SAVE, false)
        val defaultAutoSaveValidFrom = if (requestLoadSave) 0L else startGameTime
        isRestoredSession = savedInstanceState != null
        autoSaveValidFrom =
            savedInstanceState?.getLong(STATE_AUTO_SAVE_VALID_FROM, defaultAutoSaveValidFrom)
                ?: defaultAutoSaveValidFrom

        val viewModel by viewModels<BaseGameScreenViewModel> {
            BaseGameScreenViewModel.Factory(
                applicationContext,
                game,
                settingsManager,
                inputDeviceManager,
                controllerConfigsManager,
                system,
                systemCoreConfig,
                sharedPreferences.get(),
                savesManager,
                statesManager,
                statesPreviewManager,
                coreVariablesManager,
                rumbleManager,
                retrogradeDb,
                showLaunchCover,
                initialCoverAspectRatio,
            )
        }

        baseGameScreenViewModel = viewModel

        lifecycle.addObserver(baseGameScreenViewModel)

        setContent {
            AppTheme {
                CompositionLocalProvider(LocalImmersiveUi provides true) {
                    BaseGameScreen(viewModel = baseGameScreenViewModel) {
                        GameScreen(viewModel)
                    }
                }
            }
        }
        if (showLaunchCover) {
            holdFirstFrameForLaunchCover()
        }

        initialiseFlows()

        maybeRequestMicPermissionAndLoad(requestLoadSave)

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    val backOpensMenu =
                        sharedPreferences.get().getBoolean(
                            getString(R.string.pref_key_back_opens_menu),
                            true,
                        )
                    if (backOpensMenu &&
                        !baseGameScreenViewModel.loadingState.value &&
                        !baseGameScreenViewModel.isInitialLaunchLoading.value
                    ) {
                        baseGameScreenViewModel.openGameMenu()
                    } else {
                        baseGameScreenViewModel.requestFinish()
                    }
                }
            },
        )
    }

    private fun holdFirstFrameForLaunchCover() {
        val content = findViewById<View>(android.R.id.content)
        val deadline = SystemClock.uptimeMillis() + LAUNCH_COVER_MAX_WAIT_MS
        content.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    val isReady =
                        baseGameScreenViewModel.isLaunchCoverReady || SystemClock.uptimeMillis() >= deadline
                    if (isReady) {
                        content.viewTreeObserver.removeOnPreDrawListener(this)
                    }
                    return isReady
                }
            },
        )
    }

    private fun maybeRequestMicPermissionAndLoad(requestLoadSave: Boolean) {
        if (waitingForMicPermission) {
            return
        }
        val needsMicPermission =
            systemCoreConfig.supportsMicrophone &&
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.RECORD_AUDIO,
                ) != PackageManager.PERMISSION_GRANTED &&
                !sharedPreferences.get().getBoolean(PREF_MIC_PERMISSION_PROMPTED, false)

        if (needsMicPermission) {
            waitingForMicPermission = true
            pendingLoadSave = requestLoadSave
            sharedPreferences.get().edit().putBoolean(PREF_MIC_PERMISSION_PROMPTED, true).apply()
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            startGameLoading(requestLoadSave)
        }
    }

    private fun startGameLoading(requestLoadSave: Boolean) {
        if (gameLoadStarted) return
        gameLoadStarted = true
        lifecycleScope.launch {
            launchedWithLoadSave = if (isRestoredSession) hasValidAutoSave() else requestLoadSave
            baseGameScreenViewModel.loadGame(
                applicationContext,
                game,
                systemCoreConfig,
                gameLoader,
                launchedWithLoadSave,
            )
        }
    }

    private suspend fun hasValidAutoSave(): Boolean {
        val autoSave = statesManager.getAutoSaveInfo(game, systemCoreConfig.coreID)
        return autoSave.exists && autoSave.date >= autoSaveValidFrom
    }

    @Composable
    abstract fun GameScreen(viewModel: BaseGameScreenViewModel)

    private fun initialiseFlows() {
        launchOnState(Lifecycle.State.CREATED) {
            initializeViewModelsEffectsFlow()
        }
    }

    private fun setUpExceptionsHandler() {
        Thread.setDefaultUncaughtExceptionHandler { thread, exception ->
            AppLoggingManager.recordExternalUncaughtCrash(thread, exception)
            performUnexpectedErrorFinish(exception)
        }
    }

    private fun transformExposedSetting(
        exposedSetting: ExposedSetting,
        coreOptions: List<CoreOption>,
    ): LemuroidCoreOption? {
        return coreOptions
            .firstOrNull { it.variable.key == exposedSetting.key }
            ?.let { LemuroidCoreOption(exposedSetting, it) }
    }

    private suspend fun queryDiskInfoNonBlocking(): Pair<Int, Int> {
        val retroView = baseGameScreenViewModel.retroGameView.retroGameView ?: return 0 to 0
        val deferred = CompletableDeferred<Pair<Int, Int>>()
        lifecycleScope.launch(Dispatchers.IO) {
            val result =
                runCatching {
                    val current = retroView.getCurrentDisk()
                    val total = retroView.getAvailableDisks()
                    current to total
                }.getOrDefault(0 to 0)
            deferred.complete(result)
        }
        return withTimeoutOrNull(DISK_QUERY_TIMEOUT_MS) { deferred.await() } ?: (0 to 0)
    }

    private suspend fun displayOptionsDialog(
        currentTiltConfiguration: TiltConfiguration,
        tiltConfigurations: List<TiltConfiguration>,
    ) {
        if (baseGameScreenViewModel.loadingState.value || isGameMenuOpen) {
            return
        }

        baseGameScreenViewModel.setRewindActive(false)
        val coreOptions = getCoreOptions()
        val (currentDisk, totalDisks) =
            if (system.hasMultiDiskSupport) {
                queryDiskInfoNonBlocking()
            } else {
                0 to 0
            }
        if (isFinishing || isDestroyed) {
            return
        }

        val options =
            systemCoreConfig.exposedSettings
                .mapNotNull { transformExposedSetting(it, coreOptions) }

        val advancedOptions =
            systemCoreConfig.exposedAdvancedSettings
                .mapNotNull { transformExposedSetting(it, coreOptions) }

        val extraCoreOptions =
            coreOptions.filter { option ->
                option.optionValues.size >= 2 && !systemCoreConfig.isOptionHidden(option.variable.key)
            }

        val intent =
            Intent(this, getDialogClass()).apply {
                this.putExtra(GameMenuContract.EXTRA_CORE_OPTIONS, options.toTypedArray())
                this.putExtra(GameMenuContract.EXTRA_ADVANCED_CORE_OPTIONS, advancedOptions.toTypedArray())
                this.putExtra(GameMenuContract.EXTRA_ALL_CORE_OPTIONS, extraCoreOptions.toTypedArray())
                this.putExtra(GameMenuContract.EXTRA_CURRENT_DISK, currentDisk)
                this.putExtra(GameMenuContract.EXTRA_DISKS, totalDisks)
                this.putExtra(GameMenuContract.EXTRA_GAME, game)
                this.putExtra(GameMenuContract.EXTRA_SYSTEM_CORE_CONFIG, systemCoreConfig)
                this.putExtra(
                    GameMenuContract.EXTRA_STATES_SUPPORTED,
                    baseGameScreenViewModel.areSaveStatesSupported(),
                )
                this.putExtra(
                    GameMenuContract.EXTRA_AUDIO_ENABLED,
                    baseGameScreenViewModel.retroGameView.retroGameView?.audioEnabled,
                )
                this.putExtra(GameMenuContract.EXTRA_FAST_FORWARD_SUPPORTED, system.fastForwardSupport)
                this.putExtra(
                    GameMenuContract.EXTRA_FAST_FORWARD,
                    baseGameScreenViewModel.isGameSpeedActive(),
                )
                this.putExtra(
                    GameMenuContract.EXTRA_FAST_FORWARD_SPEED,
                    baseGameScreenViewModel.getFastForwardSpeed(),
                )
                this.putExtra(
                    GameMenuContract.EXTRA_REWIND_SUPPORTED,
                    baseGameScreenViewModel.isRewindAvailable(),
                )
                this.putExtra(
                    GameMenuContract.EXTRA_REWIND_ENABLED,
                    baseGameScreenViewModel.isRewindFeatureEnabled.value,
                )
                this.putExtra(
                    GameMenuContract.EXTRA_REWIND_SPEED,
                    baseGameScreenViewModel.getRewindSpeed(),
                )
                this.putExtra(
                    GameMenuContract.EXTRA_REWIND_MODE,
                    baseGameScreenViewModel.getRewindMode(),
                )
                this.putExtra(GameMenuContract.EXTRA_CURRENT_TILT_CONFIG, currentTiltConfiguration)
                // TODO PADS... Make sure to avoid passing this if a physical pad is connected.
                this.putExtra(GameMenuContract.EXTRA_TILT_ALL_CONFIGS, tiltConfigurations.toTypedArray())
                val displayFilterState = baseGameScreenViewModel.getDisplayFilterState()
                this.putExtra(GameMenuContract.EXTRA_HD_MODE, displayFilterState.hdMode)
                this.putExtra(GameMenuContract.EXTRA_SCREEN_FILTER, displayFilterState.screenFilter)
                this.putExtra(GameMenuContract.EXTRA_CAS_SHARPENING, displayFilterState.casSharpening)
                this.putExtra(GameMenuContract.EXTRA_SHOW_FPS, baseGameScreenViewModel.isShowFpsCounterEnabled())
                this.putExtra(GameMenuContract.EXTRA_ASPECT_RATIO_MODE, baseGameScreenViewModel.getAspectRatioMode())
                this.putExtra(
                    GameMenuContract.EXTRA_OVERSCAN_CROP,
                    baseGameScreenViewModel.getOverscanCrop().serialize(),
                )
                this.putExtra(
                    GameMenuContract.EXTRA_AVOID_DISPLAY_CUTOUT,
                    baseGameScreenViewModel.isAvoidDisplayCutoutEnabled(),
                )
                this.putExtra(
                    GameMenuContract.EXTRA_VULKAN_SESSION,
                    baseGameScreenViewModel.retroGameView.isVulkanSession(),
                )
                this.putExtra(
                    GameMenuContract.EXTRA_ACTIVE_GPU_DRIVER_NAME,
                    baseGameScreenViewModel.retroGameView.activeGpuDriverName(),
                )
                this.putExtra(
                    GameMenuContract.EXTRA_ACTIVE_GPU_DRIVER_KEY,
                    baseGameScreenViewModel.retroGameView.activeGpuDriverKey(),
                )
            }
        isGameMenuOpen = true
        startActivityForResult(intent, DIALOG_REQUEST)
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }

    protected abstract fun getDialogClass(): Class<out Activity>

    private fun getCoreOptions(): List<CoreOption> {
        val variables = baseGameScreenViewModel.retroGameView.retroGameView?.getVariables()
        if (variables != null) {
            val coreId = systemCoreConfig.coreID
            lifecycleScope.launch(Dispatchers.IO) {
                CoreOptionCatalog.saveVariables(
                    applicationContext,
                    coreId,
                    variables,
                    fromLiveSession = true,
                )
            }
        }
        return variables
            ?.mapNotNull {
                val coreOptionResult =
                    runCatching {
                        CoreOption.fromLibretroDroidVariable(it)
                    }
                coreOptionResult.getOrNull()
            } ?: listOf()
    }

    private suspend fun initializeViewModelsEffectsFlow() {
        baseGameScreenViewModel.getSideEffects()
            .collect {
                when (it) {
                    is GameViewModelSideEffects.UiEffect.ShowMenu ->
                        displayOptionsDialog(
                            it.currentTiltConfiguration,
                            it.tiltConfigurations,
                        )
                    is GameViewModelSideEffects.UiEffect.ShowToast -> displayToast(it.message, it.length)
                    is GameViewModelSideEffects.UiEffect.SuccessfulFinish ->
                        performSuccessfulActivityFinish(it.exitApp)
                    is GameViewModelSideEffects.UiEffect.RequestQuit ->
                        baseGameScreenViewModel.requestFinish(exitApp = it.exitApp)
                    is GameViewModelSideEffects.UiEffect.ResetGame ->
                        lifecycleScope.launch { baseGameScreenViewModel.reset() }
                    is GameViewModelSideEffects.UiEffect.ToggleAudioMute ->
                        baseGameScreenViewModel.toggleAudioMute()
                    is GameViewModelSideEffects.UiEffect.FailureFinish -> {
                        performErrorFinish(
                            it.message,
                            it.isMissingBios,
                            it.vulkanBlockedCore,
                            it.customGpuDriverId,
                            it.customGpuDriverName,
                        )
                        if (it.killProcess) {
                            Timber.w("Killing the game process because the custom GPU driver hangs")
                            Process.killProcess(Process.myPid())
                        }
                    }
                    is GameViewModelSideEffects.UiEffect.VulkanFallbackRestart -> performVulkanFallbackRestart()
                    is GameViewModelSideEffects.UiEffect.VulkanRestartPrompt ->
                        if (!baseGameScreenViewModel.isJavaGameRestarting) showVulkanRestartPrompt(it.messageRes)
                    is GameViewModelSideEffects.UiEffect.ReloadGame -> performReloadGame(it.loadSave)
                    is GameViewModelSideEffects.UiEffect.VulkanFailureFinish ->
                        performVulkanFailureFinish(
                            it.message,
                            it.killProcess,
                            it.vulkanBlockedCore,
                            it.customGpuDriverId,
                            it.customGpuDriverName,
                        )
                    is GameViewModelSideEffects.UiEffect.SaveQuickSave -> performSaveQuickSave()
                    is GameViewModelSideEffects.UiEffect.LoadQuickSave -> performLoadQuickSave()
                    is GameViewModelSideEffects.UiEffect.ToggleFastForward -> performToggleFastForward()
                    is GameViewModelSideEffects.UiEffect.ShowFastForwardSpeedDialog -> {
                        baseGameScreenViewModel.clearAllPhysicalPressedKeys()
                        baseGameScreenViewModel.clearVirtualInputs(preserveSpeedLongPress = true)
                        baseGameScreenViewModel.showFastForwardSpeedDialog.value = true
                    }
                    is GameViewModelSideEffects.UiEffect.ShowRewindSpeedDialog -> {
                        baseGameScreenViewModel.clearAllPhysicalPressedKeys()
                        baseGameScreenViewModel.clearVirtualInputs(preserveSpeedLongPress = true)
                        baseGameScreenViewModel.showRewindSpeedDialog.value = true
                    }
                    is GameViewModelSideEffects.UiEffect.RewindInput -> {
                        baseGameScreenViewModel.onRewindInput(it.pressed)
                    }
                    is GameViewModelSideEffects.UiEffect.CaptureScreenshot -> {
                        baseGameScreenViewModel.captureScreenshot()
                    }
                }
            }
    }

    private fun registerDebugFilterReceiver() {
        if (!BuildConfig.DEBUG) return
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(
                    context: Context,
                    intent: Intent,
                ) {
                    if (!::baseGameScreenViewModel.isInitialized) return
                    intent.getStringExtra(DEBUG_EXTRA_CAS)?.let {
                        Timber.i("Debug CAS sharpening: $it")
                        baseGameScreenViewModel.updateCasSharpening(it == "1")
                    }
                    intent.getStringExtra(DEBUG_EXTRA_BLUR)?.let {
                        Timber.i("Debug motion blur: $it")
                        baseGameScreenViewModel.updateMotionBlur(it == "1")
                    }
                    intent.getStringExtra(DEBUG_EXTRA_HD)?.let { value ->
                        Timber.i("Debug HD mode: $value")
                        val quality = HDModeQuality.entries.firstOrNull { it.name == value }
                        baseGameScreenViewModel.updateHdMode(quality != null, quality)
                    }
                    intent.getStringExtra(DEBUG_EXTRA_FILTER)?.let {
                        Timber.i("Debug display filter: $it")
                        baseGameScreenViewModel.updateDisplayFilter(it)
                    }
                }
            }
        ContextCompat.registerReceiver(
            this,
            receiver,
            IntentFilter(packageName + DEBUG_ACTION_SET_FILTER),
            ContextCompat.RECEIVER_EXPORTED,
        )
        debugFilterReceiver = receiver
    }

    protected open fun showVulkanRestartPrompt(
        @StringRes messageRes: Int,
    ) {
        baseGameScreenViewModel.clearAllPhysicalPressedKeys()
        baseGameScreenViewModel.clearVirtualInputs()
        baseGameScreenViewModel.showVulkanRestartDialog.value = messageRes
    }

    private fun performSaveQuickSave() {
        baseGameScreenViewModel.saveQuickSave()
    }

    private fun performLoadQuickSave() {
        baseGameScreenViewModel.loadQuickSave()
    }

    private fun performToggleFastForward() {
        baseGameScreenViewModel.toggleFastForward()
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        val handled = baseGameScreenViewModel.sendMotionEvent(event)
        if (handled) {
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    override fun onKeyDown(
        keyCode: Int,
        event: KeyEvent,
    ): Boolean {
        val handled = baseGameScreenViewModel.sendKeyEvent(keyCode, event)
        if (handled) {
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(
        keyCode: Int,
        event: KeyEvent,
    ): Boolean {
        val handled = baseGameScreenViewModel.sendKeyEvent(keyCode, event)
        if (handled) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    private fun performSuccessfulActivityFinish(exitApp: Boolean = false) {
        val resultIntent =
            Intent().apply {
                putExtra(PLAY_GAME_RESULT_SESSION_DURATION, currentSessionDurationMs())
                putExtra(PLAY_GAME_RESULT_GAME, intent.getSerializableExtra(EXTRA_GAME))
                putExtra(PLAY_GAME_RESULT_LEANBACK, intent.getBooleanExtra(EXTRA_LEANBACK, false))
                putExtra(PLAY_GAME_RESULT_EXIT_APP, exitApp)
            }

        setResult(RESULT_OK, resultIntent)
        finishAndExitProcess()
    }

    private fun performUnexpectedErrorFinish(exception: Throwable) {
        Timber.e(exception, "Handling java exception in BaseGameActivity")
        val hasRenderedFrame =
            ::baseGameScreenViewModel.isInitialized && baseGameScreenViewModel.hasRenderedFrame
        val resultIntent =
            Intent().apply {
                putExtra(PLAY_GAME_RESULT_ERROR, exception.message)
                putExtra(PLAY_GAME_RESULT_SESSION_DURATION, currentSessionDurationMs())
                putExtra(PLAY_GAME_RESULT_GAME, intent.getSerializableExtra(EXTRA_GAME))
                putExtra(PLAY_GAME_RESULT_LEANBACK, intent.getBooleanExtra(EXTRA_LEANBACK, false))
                putExtra(PLAY_GAME_RESULT_SESSION_STARTED, hasRenderedFrame)
            }

        setResult(RESULT_UNEXPECTED_ERROR, resultIntent)
        finishAndExitProcess()
    }

    private fun performErrorFinish(
        message: String,
        isMissingBios: Boolean = false,
        vulkanBlockedCore: CoreID? = null,
        customGpuDriverId: String? = null,
        customGpuDriverName: String? = null,
    ) {
        if (finishTriggered) return
        val hasRenderedFrame =
            ::baseGameScreenViewModel.isInitialized && baseGameScreenViewModel.hasRenderedFrame
        val resultIntent =
            Intent().apply {
                putExtra(PLAY_GAME_RESULT_ERROR, message)
                putExtra(PLAY_GAME_RESULT_MISSING_BIOS, isMissingBios)
                putExtra(PLAY_GAME_RESULT_VULKAN_BLOCKED_CORE, vulkanBlockedCore?.name)
                putExtra(PLAY_GAME_RESULT_CUSTOM_GPU_DRIVER_ID, customGpuDriverId)
                putExtra(PLAY_GAME_RESULT_CUSTOM_GPU_DRIVER_NAME, customGpuDriverName)
                if (::game.isInitialized) {
                    putExtra(PLAY_GAME_RESULT_SYSTEM_ID, game.systemId)
                    putExtra(PLAY_GAME_RESULT_GAME_ID, game.id)
                }
                putExtra(PLAY_GAME_RESULT_SESSION_DURATION, currentSessionDurationMs())
                putExtra(PLAY_GAME_RESULT_GAME, intent.getSerializableExtra(EXTRA_GAME))
                putExtra(PLAY_GAME_RESULT_LEANBACK, intent.getBooleanExtra(EXTRA_LEANBACK, false))
                putExtra(PLAY_GAME_RESULT_SESSION_STARTED, hasRenderedFrame)
            }

        setResult(RESULT_ERROR, resultIntent)
        finishAndExitProcess()
    }

    private fun finishAndExitProcess() {
        onFinishTriggered()
        val fallbackDelayMs =
            maxOf(
                animationDuration().toLong() + FALLBACK_TERMINATION_GRACE_MS,
                FALLBACK_TERMINATION_MIN_MS,
            )
        GlobalScope.launch {
            delay(fallbackDelayMs)
            if (!isDestroyed && !destroyStarted) {
                requestProcessTermination()
            }
        }
        finish()
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }

    private fun requestProcessTermination() {
        if (::systemCoreConfig.isInitialized &&
            (systemCoreConfig.coreID == CoreID.VITA3K || systemCoreConfig.coreID == CoreID.ARMSX2)
        ) {
            GameService.schedule { awaitCoreClose() }
        }
        if (::baseGameScreenViewModel.isInitialized && baseGameScreenViewModel.retroGameView.isCoreLeftOpen) {
            GameService.killProcessOnExit()
        }
        GameService.requestTermination(sessionId)
    }

    private suspend fun awaitCoreClose() =
        withContext(Dispatchers.IO) {
            val start = SystemClock.elapsedRealtime()
            val toastAt = start + CORE_CLOSE_TOAST_DELAY_MS
            val deadline = start + CORE_CLOSE_TIMEOUT_MS
            val coreThreads =
                Thread.getAllStackTraces().keys
                    .filter { it.name == CORE_RENDER_THREAD_NAME && it.isAlive && it !== Thread.currentThread() }
            coreThreads.forEach { thread ->
                val remaining = toastAt - SystemClock.elapsedRealtime()
                if (remaining > 0) {
                    thread.join(remaining)
                }
            }
            if (coreThreads.any { it.isAlive }) {
                val appContext = applicationContext
                withContext(Dispatchers.Main) {
                    Toast.makeText(appContext, R.string.core_closing_slow, Toast.LENGTH_LONG).show()
                }
            }
            coreThreads.forEach { thread ->
                val remaining = deadline - SystemClock.elapsedRealtime()
                if (remaining > 0) {
                    thread.join(remaining)
                }
                if (thread.isAlive) {
                    Timber.w("Core did not close within %d ms", CORE_CLOSE_TIMEOUT_MS)
                }
            }
        }

    private fun performReloadGame(loadSave: Boolean) {
        val resultIntent =
            Intent().apply {
                putExtra(PLAY_GAME_RESULT_SESSION_DURATION, currentSessionDurationMs())
                putExtra(PLAY_GAME_RESULT_GAME, intent.getSerializableExtra(EXTRA_GAME))
                putExtra(PLAY_GAME_RESULT_LEANBACK, intent.getBooleanExtra(EXTRA_LEANBACK, false))
                putExtra(PLAY_GAME_RESULT_RESTART, true)
                putExtra(PLAY_GAME_RESULT_LOAD_SAVE, loadSave)
            }

        setResult(RESULT_OK, resultIntent)
        baseGameScreenViewModel.requestBackgroundSave()
        finishAndExitProcess()
    }

    private fun performVulkanFallbackRestart() {
        if (finishTriggered) return
        val resultIntent =
            Intent().apply {
                putExtra(PLAY_GAME_RESULT_SESSION_DURATION, currentSessionDurationMs())
                putExtra(PLAY_GAME_RESULT_GAME, intent.getSerializableExtra(EXTRA_GAME))
                putExtra(PLAY_GAME_RESULT_LEANBACK, intent.getBooleanExtra(EXTRA_LEANBACK, false))
                putExtra(PLAY_GAME_RESULT_RESTART, true)
                putExtra(PLAY_GAME_RESULT_LOAD_SAVE, launchedWithLoadSave)
            }

        setResult(RESULT_OK, resultIntent)
        onFinishTriggered()
        finish()
        Timber.w("Killing the game process to relaunch the game on OpenGL")
        Process.killProcess(Process.myPid())
    }

    private fun performVulkanFailureFinish(
        message: String,
        killProcess: Boolean,
        vulkanBlockedCore: CoreID? = null,
        customGpuDriverId: String? = null,
        customGpuDriverName: String? = null,
    ) {
        if (finishTriggered) return
        lifecycleScope.launch {
            baseGameScreenViewModel.saveSramAfterVulkanFailure()
            if (killProcess) {
                GameService.killProcessOnExit()
            }
            performErrorFinish(
                message = message,
                vulkanBlockedCore = vulkanBlockedCore,
                customGpuDriverId = customGpuDriverId,
                customGpuDriverName = customGpuDriverName,
            )
        }
    }

    protected suspend fun awaitFirstFrame(): Boolean {
        if (!::baseGameScreenViewModel.isInitialized) return false
        baseGameScreenViewModel.retroGameView.waitGLEvent<GLRetroView.GLRetroEvents.FrameRendered>()
        return true
    }

    open fun onFinishTriggered() {
        finishTriggered = true
        GameService.setOnTaskRemovedFlush(null)
        if (::baseGameScreenViewModel.isInitialized && baseGameScreenViewModel.retroGameView.isVulkanSession()) {
            val coreId = systemCoreConfig.coreID
            val driverKey = baseGameScreenViewModel.retroGameView.activeGpuDriverKey()
            GameService.schedule { VulkanDeviceState.clearLaunchMarkers(applicationContext, coreId, driverKey) }
        }
    }

    override fun onResume() {
        super.onResume()
        if (foregroundResumeElapsedMs == 0L) {
            foregroundResumeElapsedMs = SystemClock.elapsedRealtime()
        }
    }

    override fun onPause() {
        pausePlayTimeTracking()
        if (!finishTriggered && !isFinishing && !isChangingConfigurations) {
            baseGameScreenViewModel.requestPauseSave()
        }
        super.onPause()
    }

    private fun pausePlayTimeTracking() {
        if (foregroundResumeElapsedMs > 0L) {
            accumulatedPlayTimeMs += (SystemClock.elapsedRealtime() - foregroundResumeElapsedMs).coerceAtLeast(0L)
            foregroundResumeElapsedMs = 0L
        }
    }

    private fun currentSessionDurationMs(): Long {
        val activeSegment =
            if (foregroundResumeElapsedMs > 0L) {
                (SystemClock.elapsedRealtime() - foregroundResumeElapsedMs).coerceAtLeast(0L)
            } else {
                0L
            }
        return (accumulatedPlayTimeMs + activeSegment).coerceAtLeast(0L)
    }

    override fun onStop() {
        if (!finishTriggered && !isFinishing && !isChangingConfigurations) {
            baseGameScreenViewModel.requestBackgroundSave()
        }
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(
            STATE_AUTO_SAVE_VALID_FROM,
            maxOf(autoSaveValidFrom, baseGameScreenViewModel.lastResetTime),
        )
        outState.putBoolean(STATE_WAITING_MIC_PERMISSION, waitingForMicPermission)
        outState.putBoolean(STATE_PENDING_LOAD_SAVE, pendingLoadSave)
        outState.putLong(STATE_ACCUMULATED_PLAY_TIME_MS, currentSessionDurationMs())
    }

    override fun onDestroy() {
        destroyStarted = true
        debugFilterReceiver?.let { unregisterReceiver(it) }
        debugFilterReceiver = null
        AppLoggingManager.flushAll()
        super.onDestroy()
        if (!isChangingConfigurations) {
            requestProcessTermination()
        } else {
            GameService.unregisterSession(sessionId)
        }
    }

    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
    ) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == DIALOG_REQUEST) {
            isGameMenuOpen = false
            Timber.i("Game menu dialog response: ${data?.extras.dump()}")
            baseGameScreenViewModel.reapplyCheats()
            if (data?.getBooleanExtra(GameMenuContract.RESULT_RELOAD_GAME, false) == true) {
                baseGameScreenViewModel.restartGame(loadSave = false)
                return
            }
            if (data?.getBooleanExtra(GameMenuContract.RESULT_RESET, false) == true) {
                GlobalScope.launch {
                    baseGameScreenViewModel.reset()
                }
            }
            if (data?.hasExtra(GameMenuContract.RESULT_SAVE) == true) {
                GlobalScope.launch {
                    baseGameScreenViewModel.saveSlot(data.getIntExtra(GameMenuContract.RESULT_SAVE, 0))
                }
            }
            if (data?.hasExtra(GameMenuContract.RESULT_LOAD) == true) {
                GlobalScope.launch {
                    baseGameScreenViewModel.loadSlot(data.getIntExtra(GameMenuContract.RESULT_LOAD, 0))
                }
            }
            if (data?.getBooleanExtra(GameMenuContract.RESULT_QUIT, false) == true) {
                baseGameScreenViewModel.requestFinish()
            }
            if (system.hasMultiDiskSupport && data?.hasExtra(GameMenuContract.RESULT_CHANGE_DISK) == true) {
                val index = data.getIntExtra(GameMenuContract.RESULT_CHANGE_DISK, 0)
                baseGameScreenViewModel.retroGameView.retroGameView?.changeDisk(index)
            }
            if (data?.hasExtra(GameMenuContract.RESULT_ENABLE_AUDIO) == true) {
                baseGameScreenViewModel.retroGameView.retroGameView?.apply {
                    this.audioEnabled =
                        data.getBooleanExtra(
                            GameMenuContract.RESULT_ENABLE_AUDIO,
                            true,
                        )
                }
            }
            if (data?.hasExtra(GameMenuContract.RESULT_CHANGE_FAST_FORWARD_SPEED) == true) {
                val newSpeed = data.getIntExtra(GameMenuContract.RESULT_CHANGE_FAST_FORWARD_SPEED, GameSpeed.DEFAULT)
                baseGameScreenViewModel.refreshGameSpeed(newSpeed)
            }
            if (data?.hasExtra(GameMenuContract.RESULT_ENABLE_FAST_FORWARD) == true) {
                val fastForwardEnabled =
                    data.getBooleanExtra(
                        GameMenuContract.RESULT_ENABLE_FAST_FORWARD,
                        false,
                    )
                baseGameScreenViewModel.setFastForwardActive(fastForwardEnabled)
            }
            if (data?.hasExtra(GameMenuContract.RESULT_CHANGE_REWIND_SPEED) == true) {
                val newRewindSpeed = data.getIntExtra(GameMenuContract.RESULT_CHANGE_REWIND_SPEED, 1)
                baseGameScreenViewModel.setRewindSpeedFromMenu(newRewindSpeed)
            }
            if (data?.hasExtra(GameMenuContract.RESULT_CHANGE_REWIND_MODE) == true) {
                val newRewindMode = data.getStringExtra(GameMenuContract.RESULT_CHANGE_REWIND_MODE) ?: "hold"
                baseGameScreenViewModel.setRewindModeFromMenu(newRewindMode)
            }
            if (data?.hasExtra(GameMenuContract.RESULT_ENABLE_REWIND) == true) {
                val rewindEnabled =
                    data.getBooleanExtra(
                        GameMenuContract.RESULT_ENABLE_REWIND,
                        false,
                    )
                baseGameScreenViewModel.setRewindEnabledFromMenu(rewindEnabled)
            }
            if (data?.getBooleanExtra(GameMenuContract.RESULT_EDIT_TOUCH_CONTROLS, false) == true) {
                baseGameScreenViewModel.showEditControls(true)
            }
            if (data?.hasExtra(GameMenuContract.RESULT_CHANGE_TILT_CONFIG) == true) {
                val tiltConfig = data.serializable<TiltConfiguration>(GameMenuContract.RESULT_CHANGE_TILT_CONFIG)
                baseGameScreenViewModel.changeTiltConfiguration(tiltConfig!!)
            }
            if (data?.hasExtra(GameMenuContract.RESULT_CHANGE_SCREEN_FILTER) == true) {
                val newFilter = data.getStringExtra(GameMenuContract.RESULT_CHANGE_SCREEN_FILTER)
                if (newFilter != null) {
                    baseGameScreenViewModel.updateDisplayFilter(screenFilter = newFilter)
                }
            }
            if (data?.hasExtra(GameMenuContract.RESULT_ENABLE_CAS_SHARPENING) == true) {
                baseGameScreenViewModel.updateCasSharpening(
                    data.getBooleanExtra(GameMenuContract.RESULT_ENABLE_CAS_SHARPENING, false),
                )
            }
            if (data?.hasExtra(GameMenuContract.RESULT_ENABLE_FPS_COUNTER) == true) {
                baseGameScreenViewModel.updateShowFpsCounter(
                    data.getBooleanExtra(GameMenuContract.RESULT_ENABLE_FPS_COUNTER, false),
                )
            }
            if (data?.hasExtra(GameMenuContract.RESULT_CHANGE_ASPECT_RATIO_MODE) == true) {
                val newMode = data.getStringExtra(GameMenuContract.RESULT_CHANGE_ASPECT_RATIO_MODE)
                if (newMode != null) {
                    baseGameScreenViewModel.updateAspectRatioMode(newMode)
                }
            }
            if (data?.hasExtra(GameMenuContract.RESULT_CHANGE_OVERSCAN_CROP) == true) {
                val rawCrop = data.getStringExtra(GameMenuContract.RESULT_CHANGE_OVERSCAN_CROP)
                if (rawCrop != null) {
                    baseGameScreenViewModel.updateOverscanCrop(
                        com.swordfish.lemuroid.app.shared.settings.OverscanCropConfig.parse(rawCrop),
                    )
                }
            }
            if (data?.hasExtra(GameMenuContract.RESULT_AVOID_DISPLAY_CUTOUT) == true) {
                baseGameScreenViewModel.updateAvoidDisplayCutout(
                    data.getBooleanExtra(GameMenuContract.RESULT_AVOID_DISPLAY_CUTOUT, true),
                )
            }
            if (data?.getBooleanExtra(GameMenuContract.RESULT_GAME_PROFILE_CHANGED, false) == true) {
                baseGameScreenViewModel.reloadFromProfile()
            }
            if (data?.getBooleanExtra(GameMenuContract.RESULT_VULKAN_RETRY, false) == true) {
                baseGameScreenViewModel.retroGameView.promptRestartForVulkanRetry(game)
            }
            if (data?.getBooleanExtra(GameMenuContract.RESULT_RESET_CORE_OPTIONS, false) == true) {
                baseGameScreenViewModel.resetCoreVariablesToDefaults()
            }
            if (data?.getBooleanExtra(GameMenuContract.RESULT_CHEATS_RESTART_REQUIRED, false) == true) {
                if (CheatSupport.requiresRestartToApply(game.systemId)) {
                    showVulkanRestartPrompt(R.string.cheat_restart_required_dialog_message)
                } else if (!data.getBooleanExtra(GameMenuContract.RESULT_RESET, false)) {
                    showVulkanRestartPrompt(R.string.cheat_switched_off_restart_dialog_message)
                }
            }
        }
    }

    companion object {
        const val DIALOG_REQUEST = 100
        private const val DEBUG_ACTION_SET_FILTER = ".DEBUG_SET_FILTER"
        private const val DEBUG_EXTRA_FILTER = "filter"
        private const val DEBUG_EXTRA_CAS = "cas"
        private const val DEBUG_EXTRA_HD = "hd"
        private const val DEBUG_EXTRA_BLUR = "blur"
        private const val FALLBACK_TERMINATION_GRACE_MS = 1000L
        private const val FALLBACK_TERMINATION_MIN_MS = 4000L
        private const val LAUNCH_COVER_MAX_WAIT_MS = 600L
        const val CORE_CLOSE_TIMEOUT_MS = 20_000L
        private const val CORE_CLOSE_TOAST_DELAY_MS = 600L
        private const val DISK_QUERY_TIMEOUT_MS = 350L
        private const val CORE_RENDER_THREAD_NAME = "RetroVkThread"

        private const val EXTRA_GAME = "GAME"
        private const val EXTRA_LOAD_SAVE = "LOAD_SAVE"
        private const val STATE_AUTO_SAVE_VALID_FROM = "STATE_AUTO_SAVE_VALID_FROM"
        private const val STATE_WAITING_MIC_PERMISSION = "STATE_WAITING_MIC_PERMISSION"
        private const val STATE_PENDING_LOAD_SAVE = "STATE_PENDING_LOAD_SAVE"
        private const val STATE_ACCUMULATED_PLAY_TIME_MS = "STATE_ACCUMULATED_PLAY_TIME_MS"
        private const val PREF_MIC_PERMISSION_PROMPTED = "pref_key_nds_mic_permission_prompted"
        private const val EXTRA_LEANBACK = "LEANBACK"
        private const val EXTRA_SYSTEM_CORE_CONFIG = "EXTRA_SYSTEM_CORE_CONFIG"
        private const val EXTRA_AVOID_DISPLAY_CUTOUT = "EXTRA_AVOID_DISPLAY_CUTOUT"
        private const val EXTRA_SHOW_LAUNCH_COVER = "EXTRA_SHOW_LAUNCH_COVER"
        private const val EXTRA_LAUNCH_COVER_ASPECT = "EXTRA_LAUNCH_COVER_ASPECT"

        const val REQUEST_PLAY_GAME = 1001
        const val PLAY_GAME_RESULT_SESSION_DURATION = "PLAY_GAME_RESULT_SESSION_DURATION"
        const val PLAY_GAME_RESULT_GAME = "PLAY_GAME_RESULT_GAME"
        const val PLAY_GAME_RESULT_LEANBACK = "PLAY_GAME_RESULT_LEANBACK"
        const val PLAY_GAME_RESULT_RESTART = "PLAY_GAME_RESULT_RESTART"
        const val PLAY_GAME_RESULT_LOAD_SAVE = "PLAY_GAME_RESULT_LOAD_SAVE"
        const val PLAY_GAME_RESULT_EXIT_APP = "PLAY_GAME_RESULT_EXIT_APP"
        const val PLAY_GAME_RESULT_SESSION_STARTED = "PLAY_GAME_RESULT_SESSION_STARTED"
        const val PLAY_GAME_RESULT_ERROR = "PLAY_GAME_RESULT_ERROR"
        const val PLAY_GAME_RESULT_MISSING_BIOS = "PLAY_GAME_RESULT_MISSING_BIOS"
        const val PLAY_GAME_RESULT_VULKAN_BLOCKED_CORE = "PLAY_GAME_RESULT_VULKAN_BLOCKED_CORE"
        const val PLAY_GAME_RESULT_CUSTOM_GPU_DRIVER_ID = "PLAY_GAME_RESULT_CUSTOM_GPU_DRIVER_ID"
        const val PLAY_GAME_RESULT_CUSTOM_GPU_DRIVER_NAME = "PLAY_GAME_RESULT_CUSTOM_GPU_DRIVER_NAME"
        const val PLAY_GAME_RESULT_SYSTEM_ID = "PLAY_GAME_RESULT_SYSTEM_ID"
        const val PLAY_GAME_RESULT_GAME_ID = "PLAY_GAME_RESULT_GAME_ID"

        const val RESULT_ERROR = Activity.RESULT_FIRST_USER + 2
        const val RESULT_UNEXPECTED_ERROR = Activity.RESULT_FIRST_USER + 3

        fun launchGame(
            activity: Activity,
            systemCoreConfig: SystemCoreConfig,
            game: Game,
            loadSave: Boolean,
            useLeanback: Boolean,
            showLaunchCover: Boolean = false,
            launchCoverAspectRatio: Float = GameLaunchCoverSpec.DEFAULT_ASPECT_RATIO,
        ) {
            val gameActivity =
                if (useLeanback) {
                    TVGameActivity::class.java
                } else {
                    GameActivity::class.java
                }
            val avoidCutout =
                SharedPreferencesHelper.getSharedPreferences(activity).getBoolean(
                    activity.getString(R.string.pref_key_avoid_display_cutout),
                    true,
                )
            val enableLaunchCover = showLaunchCover && !useLeanback
            activity.startActivityForResult(
                Intent(activity, gameActivity).apply {
                    putExtra(EXTRA_GAME, game)
                    putExtra(EXTRA_LOAD_SAVE, loadSave)
                    putExtra(EXTRA_LEANBACK, useLeanback)
                    putExtra(EXTRA_SYSTEM_CORE_CONFIG, systemCoreConfig)
                    putExtra(EXTRA_AVOID_DISPLAY_CUTOUT, avoidCutout)
                    putExtra(EXTRA_SHOW_LAUNCH_COVER, enableLaunchCover)
                    putExtra(
                        EXTRA_LAUNCH_COVER_ASPECT,
                        GameLaunchCoverSpec.clampAspectRatio(launchCoverAspectRatio),
                    )
                },
                REQUEST_PLAY_GAME,
            )
            if (enableLaunchCover) {
                activity.overridePendingTransition(0, 0)
            } else {
                activity.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
            }
        }
    }
}
