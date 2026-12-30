package com.swordfish.lemuroid.app.shared.game

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioManager
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.SurfaceView
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.unit.Density
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.game.GameService
import com.swordfish.lemuroid.app.mobile.feature.game.overlay.RetroArchOverlayActionHandler
import com.swordfish.lemuroid.app.mobile.feature.settings.SettingsManager
import com.swordfish.lemuroid.app.shared.cheats.CheatManager
import com.swordfish.lemuroid.lib.cheats.cht.ChtDiscoveryManager
import com.swordfish.lemuroid.app.shared.game.viewmodel.GameViewModelInput
import com.swordfish.lemuroid.app.shared.game.viewmodel.GameViewModelRetroGameView
import com.swordfish.lemuroid.app.shared.game.viewmodel.GameViewModelSaves
import com.swordfish.lemuroid.app.shared.game.viewmodel.GameViewModelSideEffects
import com.swordfish.lemuroid.app.shared.game.viewmodel.GameViewModelTilt
import com.swordfish.lemuroid.app.shared.game.viewmodel.GameViewModelTouchControls
import com.swordfish.lemuroid.app.shared.game.viewmodel.PhoneKeyTranslator
import com.swordfish.lemuroid.app.shared.input.InputDeviceManager
import com.swordfish.lemuroid.app.shared.retroachievements.RetroAchievementsPreferences
import com.swordfish.lemuroid.app.shared.rumble.RumbleManager
import com.swordfish.lemuroid.app.shared.settings.ControllerConfigsManager
import com.swordfish.lemuroid.app.shared.settings.DisplayFilterCatalog
import com.swordfish.lemuroid.app.shared.settings.GameProfileConfig
import com.swordfish.lemuroid.app.shared.settings.GameSpeed
import com.swordfish.lemuroid.app.shared.settings.HDModeQuality
import com.swordfish.lemuroid.app.shared.settings.HapticFeedbackMode
import com.swordfish.lemuroid.app.shared.settings.OverscanCropConfig
import com.swordfish.lemuroid.app.shared.settings.SettingsScope
import com.swordfish.lemuroid.app.utils.android.getGLSLVersion
import com.swordfish.lemuroid.common.graphics.takeScreenshot
import com.swordfish.lemuroid.common.longAnimationDuration
import com.swordfish.lemuroid.lib.controller.ControllerConfig
import com.swordfish.lemuroid.lib.core.CoreVariablesManager
import com.swordfish.lemuroid.lib.game.GameLoader
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SaveStateSupportMode
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Cheat
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.overlay.NormalizedRect
import com.swordfish.lemuroid.lib.overlay.OverlayConfig
import com.swordfish.lemuroid.lib.overlay.OverlayKind
import com.swordfish.lemuroid.lib.overlay.OverlayPreferences
import com.swordfish.lemuroid.lib.overlay.OverlayRepository
import com.swordfish.lemuroid.lib.overlay.OverlaySettings
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.saves.SavesManager
import com.swordfish.lemuroid.lib.saves.StatesManager
import com.swordfish.lemuroid.lib.saves.StatesPreviewManager
import com.swordfish.lemuroid.lib.storage.local.ArchivedGameIcons
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.LibretroDroid
import com.swordfish.libretrodroid.RetroView
import com.swordfish.touchinput.radial.HudVisualStyle
import com.swordfish.touchinput.radial.sensors.TiltConfiguration
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import gg.padkit.ids.Id
import gg.padkit.inputevents.InputEvent
import gg.padkit.inputstate.InputState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import kotlin.math.roundToInt

class BaseGameScreenViewModel(
    private val appContext: Context,
    private val game: Game,
    private val settingsManager: SettingsManager,
    inputDeviceManager: InputDeviceManager,
    controllerConfigsManager: ControllerConfigsManager,
    private val system: GameSystem,
    private val systemCoreConfig: SystemCoreConfig,
    private val sharedPreferences: SharedPreferences,
    savesManager: SavesManager,
    statesManager: StatesManager,
    statesPreviewManager: StatesPreviewManager,
    coreVariablesManager: CoreVariablesManager,
    rumbleManager: RumbleManager,
    private val retrogradeDb: RetrogradeDatabase,
    val showLaunchCover: Boolean = false,
    val initialCoverAspectRatio: Float = GameLaunchCoverSpec.DEFAULT_ASPECT_RATIO,
) : ViewModel(), DefaultLifecycleObserver {
    val gameForLoading: Game
        get() = game

    class Factory(
        private val appContext: Context,
        private val game: Game,
        private val settingsManager: SettingsManager,
        private val inputDeviceManager: InputDeviceManager,
        private val controllerConfigsManager: ControllerConfigsManager,
        private val system: GameSystem,
        private val systemCoreConfig: SystemCoreConfig,
        private val sharedPreferences: SharedPreferences,
        private val savesManager: SavesManager,
        private val statesManager: StatesManager,
        private val statesPreviewManager: StatesPreviewManager,
        private val coreVariablesManager: CoreVariablesManager,
        private val rumbleManager: RumbleManager,
        private val retrogradeDb: RetrogradeDatabase,
        private val showLaunchCover: Boolean = false,
        private val initialCoverAspectRatio: Float = GameLaunchCoverSpec.DEFAULT_ASPECT_RATIO,
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BaseGameScreenViewModel(
                appContext,
                game,
                settingsManager,
                inputDeviceManager,
                controllerConfigsManager,
                system,
                systemCoreConfig,
                sharedPreferences,
                savesManager,
                statesManager,
                statesPreviewManager,
                coreVariablesManager,
                rumbleManager,
                retrogradeDb,
                showLaunchCover,
                initialCoverAspectRatio,
            ) as T
        }
    }

    private val sideEffects = GameViewModelSideEffects(viewModelScope)
    val retroGameView =
        GameViewModelRetroGameView(
            appContext,
            system,
            systemCoreConfig,
            settingsManager,
            coreVariablesManager,
            sideEffects,
            rumbleManager,
            viewModelScope,
        )
    private val tilt = GameViewModelTilt(appContext, settingsManager)
    private val inputs =
        GameViewModelInput(
            appContext,
            system,
            game.id,
            systemCoreConfig,
            inputDeviceManager,
            controllerConfigsManager,
            retroGameView,
            tilt,
            sideEffects,
            viewModelScope,
            settingsManager.psxLeftJoystickFlow(),
        )
    private val touchControls =
        GameViewModelTouchControls(
            settingsManager,
            TouchControllerSettingsManager(sharedPreferences),
            retroGameView,
            inputs,
            tilt,
            sideEffects,
            viewModelScope,
            isRewindToggleMode = { cachedRewindMode == "toggle" },
            psxLeftJoystickFlow = settingsManager.psxLeftJoystickFlow(),
            swapThreeDsDpadJoystickFlow = settingsManager.swapThreeDsDpadJoystickFlow(),
        )
    @Volatile
    private var currentCheats: List<Cheat> = emptyList()
    private var periodicSramFlushJob: Job? = null
    private var rewindEventsJob: Job? = null
    private val overlayPreferences = OverlayPreferences(sharedPreferences)
    private val overlayRepository = OverlayRepository(appContext, DirectoriesManager(appContext))

    private fun globalDisplayKeys(): GameProfileConfig.GlobalDisplayKeys =
        SettingsManager.globalDisplayKeys(appContext)

    private fun globalGameplayKeys(): GameProfileConfig.GlobalGameplayKeys =
        SettingsManager.globalGameplayKeys(appContext)

    private fun resolvedDisplaySync(): GameProfileConfig.DisplayProfileValues =
        GameProfileConfig.resolveDisplay(
            prefs = sharedPreferences,
            scope = SettingsScope.GAME,
            gameId = game.id,
            systemId = game.systemId,
            globalKeys = globalDisplayKeys(),
        )

    private fun resolvedGameplaySync(): GameProfileConfig.GameplayProfileValues =
        GameProfileConfig.resolveGameplay(
            prefs = sharedPreferences,
            scope = SettingsScope.GAME,
            gameId = game.id,
            systemId = game.systemId,
            globalKeys = globalGameplayKeys(),
        )

    private val avoidDisplayCutoutState =
        MutableStateFlow(resolvedDisplaySync().avoidDisplayCutout)
    private var overlaySelectedStateSlot: Int? = null
    private val activeOverlayState =
        MutableStateFlow(
            ActiveOverlayState(
                settings = overlayPreferences.getSettings(),
            ),
        )
    @Volatile
    private var isFinishRequested = false
    @Volatile
    var hasRenderedFrame: Boolean = false
        private set

    data class ActiveOverlayLayer(
        val overlayId: String,
        val config: OverlayConfig,
        val detectedCutoutsByPage: Map<Int, NormalizedRect> = emptyMap(),
    ) {
        fun cutoutForPage(pageIndex: Int): NormalizedRect? {
            return detectedCutoutsByPage[pageIndex]
        }
    }

    data class ActiveOverlayState(
        val touchLayer: ActiveOverlayLayer? = null,
        val bezelLayer: ActiveOverlayLayer? = null,
        val effectLayer: ActiveOverlayLayer? = null,
        val settings: OverlaySettings,
    ) {
        fun displayNames(): List<String> =
            listOfNotNull(
                touchLayer?.config?.displayName,
                bezelLayer?.config?.displayName,
                effectLayer?.config?.displayName,
            )
    }

    private val overlayPhoneKeys = if (system.id == SystemID.J2ME) PhoneKeyTranslator() else null

    val overlayActionHandler: RetroArchOverlayActionHandler =
        object : RetroArchOverlayActionHandler {
            override fun sendOverlayKeyEvent(
                action: Int,
                keyCode: Int,
            ) {
                val targetKeyCode = overlayPhoneKeys?.translateButton(keyCode) ?: keyCode
                retroGameView.retroGameView?.sendKeyEvent(action, targetKeyCode)
            }

            override fun sendOverlayMotionEvent(
                motionSource: Int,
                xAxis: Float,
                yAxis: Float,
            ) {
                retroGameView.retroGameView?.sendMotionEvent(motionSource, xAxis, yAxis)
            }

            override fun onOverlayMenuToggle() {
                openGameMenu()
            }

            override fun onOverlayToggleFastForward() {
                toggleFastForward()
            }

            override fun onOverlayHoldFastForward(pressed: Boolean) {
                setFastForwardActive(pressed)
            }

            override fun onOverlayRewind(pressed: Boolean) {
                onRewindInput(pressed)
            }

            override fun onOverlaySaveState() {
                val slot = overlaySelectedStateSlot
                if (slot != null) {
                    viewModelScope.launch { saveSlot(slot) }
                } else {
                    saveQuickSave()
                }
            }

            override fun onOverlayLoadState() {
                if (isHardcoreActive()) {
                    sideEffects.showToast(appContext.getString(R.string.game_menu_disabled_in_hardcore))
                    return
                }
                val slot = overlaySelectedStateSlot
                if (slot != null) {
                    viewModelScope.launch { loadSlot(slot) }
                } else {
                    loadQuickSave()
                }
            }

            override fun onOverlayStateSlotDelta(delta: Int) {
                val current = overlaySelectedStateSlot ?: 0
                val next = ((current + delta) % 4 + 4) % 4
                overlaySelectedStateSlot = next
                sideEffects.showToast(appContext.getString(R.string.game_menu_state, (next + 1).toString()))
            }

            override fun onOverlayShaderDelta(delta: Int) {
                val state = getDisplayFilterState()
                if (state.hdMode) {
                    sideEffects.showToast(appContext.getString(R.string.game_menu_display_filter_hd_disabled))
                    return
                }
                val isGles3 = appContext.getGLSLVersion() >= 3
                val options = DisplayFilterCatalog.options.filter { !it.requiresGles3 || isGles3 }
                if (options.isEmpty()) return
                val resolved = DisplayFilterCatalog.resolveOption(state.screenFilter, isGles3)
                val currentIdx = options.indexOfFirst { it.key == resolved.key }.coerceAtLeast(0)
                val nextIdx = ((currentIdx + delta) % options.size + options.size) % options.size
                val nextOption = options[nextIdx]
                val activeScope = GameProfileConfig.activeDisplayScope(sharedPreferences, game.id, game.systemId)
                GameProfileConfig.saveShader(
                    prefs = sharedPreferences,
                    scope = activeScope,
                    gameId = game.id,
                    systemId = game.systemId,
                    globalKey = appContext.getString(R.string.pref_key_shader_filter),
                    value = nextOption.key,
                )
                updateDisplayFilter(resolvedDisplaySync().shader)
                sideEffects.showToast(appContext.getString(nextOption.labelRes))
            }

            override fun onOverlayToggleAudioMute() {
                toggleAudioMute()
            }

            override fun onOverlayToggleFps() {
                val next = !isShowFpsCounterEnabled()
                val activeScope = GameProfileConfig.activeDisplayScope(sharedPreferences, game.id, game.systemId)
                GameProfileConfig.saveShowFps(
                    prefs = sharedPreferences,
                    scope = activeScope,
                    gameId = game.id,
                    systemId = game.systemId,
                    globalKey = appContext.getString(R.string.pref_key_show_fps),
                    value = next,
                )
                updateShowFpsCounter(resolvedDisplaySync().showFps)
            }

            override fun onOverlayDiskDelta(delta: Int) {
                val view = retroGameView.retroGameView ?: return
                val totalDisks = view.getAvailableDisks()
                if (totalDisks <= 1) return
                val current = view.getCurrentDisk()
                val next = ((current + delta) % totalDisks + totalDisks) % totalDisks
                view.changeDisk(next)
                sideEffects.showToast(appContext.getString(R.string.game_menu_change_disk_disk, (next + 1).toString()))
            }

            override fun onOverlayScreenshot() {
                captureScreenshot()
            }

            override fun onOverlayReset() {
                viewModelScope.launch {
                    reset()
                }
            }

            override fun onOverlayExitEmulator() {
                requestFinish()
            }

            override fun onOverlayVolumeDelta(delta: Int) {
                val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
                val direction = if (delta >= 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
            }
        }

    init {
        viewModelScope.launch {
            settingsManager.avoidDisplayCutoutFlow().collect {
                avoidDisplayCutoutState.value = resolvedDisplaySync().avoidDisplayCutout
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            OverlayPreferences.revision.collect {
                reloadActiveOverlay()
            }
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                ChtDiscoveryManager.syncDiscoveredCheats(appContext, game, retrogradeDb.cheatDao())
            }.onFailure {
                Timber.e(it, "Failed to auto-discover cheats on launch for ${game.id}")
            }
        }
        viewModelScope.launch {
            retrogradeDb.cheatDao().getCheatsForGame(game.id)
                .collect { cheats ->
                    currentCheats = cheats
                    applyCheatsIfAllowed(retroGameView.retroGameView)
                }
        }
    }

    private fun isHardcoreActive(context: Context = appContext): Boolean =
        RetroAchievementsPreferences(context).isHardcoreActiveFor(game.systemId)

    private fun applyCheatsIfAllowed(
        view: RetroView?,
        force: Boolean = false,
    ) {
        if (view == null || isHardcoreActive()) return
        CheatManager.applyCheats(
            retroGameView = view,
            systemId = game.systemId,
            cheats = currentCheats,
            force = force,
            context = appContext,
            gameId = game.id,
        )
    }

    fun reapplyCheats(force: Boolean = false) {
        applyCheatsIfAllowed(retroGameView.retroGameView, force = force)
    }

    private val saves =
        GameViewModelSaves(
            appContext,
            system,
            game,
            systemCoreConfig,
            retroGameView,
            settingsManager,
            savesManager,
            statesManager,
            statesPreviewManager,
            sideEffects,
            onSaveStateLoaded = { reapplyCheats(force = true) },
            onOtherCoreVersionState = { showOtherCoreVersionWarning() },
        )

    val loadingState = MutableStateFlow(false)
    val isWaitingForPicture =
        MutableStateFlow(
            systemCoreConfig.coreID == CoreID.DOLPHIN || systemCoreConfig.coreID == CoreID.ARMSX2,
        )
    private val _isInitialLaunchLoading = MutableStateFlow(showLaunchCover)
    val isInitialLaunchLoading: StateFlow<Boolean> = _isInitialLaunchLoading.asStateFlow()
    var isLaunchCoverReady = !showLaunchCover
        private set

    fun onLaunchCoverReady() {
        isLaunchCoverReady = true
    }

    private inline fun withLoading(block: () -> Unit) {
        loadingState.value = true
        try {
            block()
        } finally {
            loadingState.value = false
        }
    }

    fun getGameState(): Flow<GameViewModelRetroGameView.GameState> {
        return retroGameView.getGameState()
    }

    fun getSideEffects(): Flow<GameViewModelSideEffects.UiEffect> {
        return sideEffects.getUiEffects()
    }

    fun getTiltConfiguration(): Flow<TiltConfiguration> {
        return tilt.getTiltConfiguration()
    }

    fun getSimulatedTiltEvents(): Flow<InputState> {
        return tilt.getSimulatedTiltEvents()
    }

    fun getTouchControlsSettings(
        density: Density,
        insets: WindowInsets,
    ): Flow<TouchControllerSettingsManager.Settings?> {
        return touchControls.getTouchControlsSettings(density, insets)
    }

    fun getGlobalTouchHudStyleFlow(): Flow<HudVisualStyle> {
        return touchControls.getGlobalTouchHudStyleFlow()
    }

    fun updateGlobalTouchHudStyle(style: HudVisualStyle) {
        touchControls.updateGlobalTouchHudStyle(style)
    }

    fun getTouchHapticFeedbackMode(): Flow<HapticFeedbackMode> {
        return touchControls.getTouchHapticFeedbackMode()
    }

    fun getActiveComboIds(): Flow<Set<String>> {
        return touchControls.getActiveComboIds()
    }

    fun getComboPressedKeys(): Flow<Set<Id.Key>> {
        return touchControls.getComboPressedKeys()
    }

    fun getLatchedButtonKeys(): Flow<Set<Id.Key>> {
        return touchControls.getLatchedButtonKeys()
    }

    fun getLatchHoldProgress(): Flow<Map<Id.Key, Float>> {
        return touchControls.getLatchHoldProgress()
    }

    fun getAnalogLockStates(): Flow<Map<Id.ContinuousDirection, com.swordfish.touchinput.radial.AnalogLockVisualState>> {
        return touchControls.getAnalogLockStates()
    }

    fun clearVirtualInputs(preserveSpeedLongPress: Boolean = false) {
        touchControls.resetVirtualDirections(preserveSpeedLongPress = preserveSpeedLongPress)
    }

    fun createRetroView(
        context: Context,
        lifecycle: LifecycleOwner,
    ): SurfaceView {
        val (gameData, result) = retroGameView.createRetroView(context, lifecycle)
        val isHardcore = isHardcoreActive(context)
        viewModelScope.launch {
            try {
                if (!retroGameView.waitForConsoleStart()) {
                    retroGameView.requestConsoleStartFailure()
                    return@launch
                }
                try {
                    if (!isHardcore && gameData.quickSaveData != null) {
                        if (systemCoreConfig.coreID == CoreID.DOLPHIN) {
                            inputs.waitForControllers()
                        }
                        saves.restoreAutoSaveAsync(gameData.quickSaveData!!)
                        withTimeoutOrNull(500L) {
                            retroGameView.waitGLEvent<GLRetroView.GLRetroEvents.FrameRendered>()
                        }
                    } else {
                        retroGameView.waitGLEvent<GLRetroView.GLRetroEvents.FrameRendered>()
                    }
                } finally {
                    saves.markGameReadyForSaving()
                    if (isRewindProbed()) refreshRewindConfiguration()
                }
                if (isWaitingForPicture.value) {
                    try {
                        retroGameView.waitForPicture()
                    } finally {
                        isWaitingForPicture.value = false
                    }
                }
            } finally {
                _isInitialLaunchLoading.value = false
            }
        }
        viewModelScope.launch {
            try {
                retroGameView.waitGLEvent<GLRetroView.GLRetroEvents.FrameRendered>()
                hasRenderedFrame = true
                launch(Dispatchers.IO) {
                    ArchivedGameIcons.rememberVitaPackage(
                        appContext,
                        game,
                        DirectoriesManager(appContext).getSystemDirectory(),
                    )
                }
                refreshRewindConfiguration()
                if (!isHardcore) {
                    CheatManager.applyCheats(
                        retroGameView = result,
                        systemId = game.systemId,
                        cheats = currentCheats,
                        force = true,
                        context = appContext,
                        gameId = game.id,
                    )
                }
            } catch (e: Throwable) {
                Timber.e(e, "Error applying initial cheats")
            }
        }
        rewindEventsJob?.cancel()
        rewindEventsJob =
            viewModelScope.launch {
                result.getGLRetroEvents().collect { event ->
                    if (event is GLRetroView.GLRetroEvents.FrameRendered &&
                        isRewindActive.value &&
                        !result.isRewinding()
                    ) {
                        isRewindActive.value = false
                    }
                }
            }
        viewModelScope.launch {
            try {
                retroGameView.waitGLEvent<GLRetroView.GLRetroEvents.FrameRendered>()
                val firstFilePath = when (val files = gameData.gameFiles) {
                    is com.swordfish.lemuroid.lib.storage.RomFiles.Standard -> files.files.firstOrNull()?.absolutePath ?: ""
                    is com.swordfish.lemuroid.lib.storage.RomFiles.Virtual -> files.files.firstOrNull()?.filePath ?: ""
                }
                com.swordfish.lemuroid.app.shared.retroachievements.RetroAchievementsManager.onGameStart(
                    context = context,
                    systemId = game.systemId,
                    gameTitle = game.title,
                    gameFileName = game.fileName,
                    gamePath = firstFilePath,
                    gameUri = game.fileUri,
                )
            } catch (e: Throwable) {
                Timber.e(e, "Error initializing RetroAchievements")
            }
        }
        return result.surfaceView
    }

    suspend fun loadGame(
        applicationContext: Context,
        game: Game,
        systemCoreConfig: SystemCoreConfig,
        gameLoader: GameLoader,
        requestLoadSave: Boolean,
    ) {
        Timber.i("Calling load game: $game")
        retroGameView.initialize(applicationContext, game, systemCoreConfig, gameLoader, requestLoadSave)
    }

    fun showEditControls(show: Boolean) {
        if (show) {
            inputs.clearAllPressedKeys()
            clearVirtualInputs()
        }
        touchControls.showEditControls(show)
    }

    fun isEditControlShown(): Flow<Boolean> {
        return touchControls.isEditControlsShown()
    }

    fun showAdvancedHudEditor(show: Boolean) {
        if (show) {
            inputs.clearAllPressedKeys()
        }
        touchControls.showAdvancedHudEditor(show)
    }

    fun isAdvancedHudEditorShown(): Flow<Boolean> {
        return touchControls.isAdvancedHudEditorShown()
    }

    fun updateTouchControllerSettings(touchControllerSettings: TouchControllerSettingsManager.Settings) {
        touchControls.updateTouchControllerSettings(touchControllerSettings)
    }

    fun resetTouchControls() {
        touchControls.resetTouchControls()
    }

    fun onScreenOrientationChanged(orientation: TouchControllerSettingsManager.Orientation) {
        touchControls.updateScreenOrientation(orientation)
    }

    fun isTouchControllerVisible(): Flow<Boolean> {
        return touchControls.isTouchControllerVisible()
    }

    fun isTouchControllerVisibleNow(): Boolean {
        return touchControls.isTouchControllerVisibleNow()
    }

    fun getTouchControllerConfig(): Flow<ControllerConfig> {
        return touchControls.getTouchControllerConfig()
    }

    fun changeTiltConfiguration(tiltConfig: TiltConfiguration) {
        tilt.changeTiltConfiguration(tiltConfig)
    }

    fun isKeypadVisible(): Flow<Boolean> {
        return touchControls.isKeypadVisible()
    }

    fun openGameMenu() {
        setRewindActive(false)
        inputs.clearAllPressedKeys()
        clearVirtualInputs()
        sideEffects.showMenu(tilt, inputs)
    }

    fun clearAllPhysicalPressedKeys() {
        inputs.clearAllPressedKeys()
    }

    fun getRetroGameViewFlow(): StateFlow<RetroView?> = retroGameView.getRetroGameViewStateFlow()

    fun getViewportAlignmentFlow(): Flow<String> = settingsManager.viewportAlignmentFlow()

    fun getAspectRatioModeFlow(): StateFlow<String> = retroGameView.getAspectRatioModeFlow()

    fun getOverscanCropFlow(): StateFlow<OverscanCropConfig> = retroGameView.getOverscanCropFlow()

    fun isAvoidDisplayCutoutEnabled(): Boolean = avoidDisplayCutoutState.value

    fun getAvoidDisplayCutoutFlow(): StateFlow<Boolean> = avoidDisplayCutoutState

    fun getHideScreenshotButtonFlow(): Flow<Boolean> = settingsManager.hideScreenshotButtonFlow()

    fun getBeanLrButtonsFlow(): Flow<Boolean> = settingsManager.beanLrButtonsFlow()

    fun getPsxLeftJoystickFlow(): Flow<Boolean> = settingsManager.psxLeftJoystickFlow()

    fun getSwapThreeDsDpadJoystickFlow(): Flow<Boolean> = settingsManager.swapThreeDsDpadJoystickFlow()

    fun updateAvoidDisplayCutout(
        enabled: Boolean,
        scope: SettingsScope = SettingsScope.GAME,
    ) {
        GameProfileConfig.saveAvoidCutout(
            prefs = sharedPreferences,
            scope = scope,
            gameId = game.id,
            systemId = game.systemId,
            globalKey = appContext.getString(R.string.pref_key_avoid_display_cutout),
            value = enabled,
        )
        avoidDisplayCutoutState.value = resolvedDisplaySync().avoidDisplayCutout
    }

    fun getSystemTitleResId(): Int = system.shortTitleResId

    fun areSaveStatesSupported(): Boolean = saves.areSaveStatesSupported()

    fun getSaveStatesSupportedFlow(): StateFlow<Boolean> = saves.getSaveStatesSupportedFlow()

    suspend fun saveSlot(index: Int) {
        if (loadingState.value) return
        withLoading {
            saves.saveSlot(index)
        }
    }

    suspend fun loadSlot(index: Int) {
        if (loadingState.value) return
        withLoading {
            saves.loadSlot(index)
        }
    }

    fun saveQuickSave() {
        Timber.d("Saving quick save")
        if (loadingState.value) return
        loadingState.value = true
        viewModelScope.launch {
            try {
                saves.saveQuickSave()
            } finally {
                loadingState.value = false
            }
        }
    }

    fun loadQuickSave() {
        Timber.d("Loading quick save")
        if (loadingState.value) return
        loadingState.value = true
        viewModelScope.launch {
            try {
                saves.loadQuickSave()
            } finally {
                loadingState.value = false
            }
        }
    }

    val showFastForwardSpeedDialog = MutableStateFlow(false)
    val showRewindSpeedDialog = MutableStateFlow(false)
    val showVulkanRestartDialog = MutableStateFlow<Int?>(null)
    val isFastForwardEnabled = MutableStateFlow(false)
    val selectedGameSpeed = MutableStateFlow(resolvedGameplaySync().fastForwardSpeed)
    val isRewindFeatureEnabled = MutableStateFlow(false)
    val isRewindActive = MutableStateFlow(false)
    val rewindSpeedState = MutableStateFlow(1)
    private var cachedRewindMode: String = "hold"

    @OptIn(ExperimentalCoroutinesApi::class)
    private val rewindConfigDispatcher = Dispatchers.IO.limitedParallelism(1)
    private var captureScreenshotJob: Job? = null

    fun restartGameForPendingOptions() {
        val messageRes = showVulkanRestartDialog.value
        showVulkanRestartDialog.value = null
        if (leaveInProgress) return
        if (systemCoreConfig.coreID == CoreID.NANO_J2ME) {
            viewModelScope.launch { restartJavaGame() }
            return
        }
        val keepState =
            messageRes != R.string.cheat_restart_required_dialog_message &&
                messageRes != R.string.cheat_switched_off_restart_dialog_message
        reloadGame(loadSave = keepState)
    }

    private suspend fun restartJavaGame() {
        val state = if (retroGameView.canKeepJavaStateOnRestart()) saves.captureStateForRestart() else null
        Timber.i("Restarting the Java game for new settings, state kept=%b", state != null)
        resetGame()
        if (state != null) saves.restoreStateAfterRestart(state)
    }

    fun restartGame(loadSave: Boolean) {
        if (isFinishRequested) return
        if (askBeforeLeaving(LeaveRequest.Restart(loadSave))) return
        reloadGame(loadSave)
    }

    private fun reloadGame(loadSave: Boolean) {
        if (isFinishRequested) return
        isFinishRequested = true
        GameService.setOnTaskRemovedFlush(null)
        viewModelScope.launch {
            if (!loadingState.value) {
                withLoading {
                    runCatching {
                        val snapshot = withContext(Dispatchers.IO) { saves.captureSaveSnapshot(true) }
                        if (snapshot != null) {
                            saves.writeSaveSnapshot(snapshot, force = true)
                        }
                    }.onFailure {
                        Timber.e(it, "Error saving snapshot before restart")
                        sideEffects.showToast(appContext.getString(R.string.game_toast_save_state_failed))
                    }
                }
            }
            sideEffects.requestReloadGame(loadSave)
        }
    }

    fun captureScreenshot() {
        if (captureScreenshotJob?.isActive == true) return
        val gameView =
            retroGameView.retroGameView ?: run {
                sideEffects.showToast(appContext.getString(R.string.game_toast_screenshot_failed))
                return
            }
        captureScreenshotJob =
            viewModelScope.launch {
                try {
                    val cropViewport =
                        withContext(Dispatchers.Default) {
                            runCatching { gameView.getRenderedViewport(useEmulationThread = true) }.getOrNull()
                                ?: gameView.viewport
                        }
                    val bitmap =
                        gameView.takeScreenshot(
                            maxResolution = null,
                            retries = 3,
                            cropViewport = cropViewport,
                        )
                    if (bitmap == null) {
                        sideEffects.showToast(appContext.getString(R.string.game_toast_screenshot_failed))
                        return@launch
                    }
                    val savedFolder =
                        GameScreenshotSaver.saveScreenshot(
                            context = appContext,
                            gameTitle = game.title,
                            systemId = game.systemId,
                            bitmap = bitmap,
                        ).getOrThrow()
                    sideEffects.showToast(
                        appContext.getString(R.string.game_toast_screenshot_saved, savedFolder),
                    )
                } catch (t: Throwable) {
                    Timber.e(t, "Failed to capture screenshot")
                    sideEffects.showToast(appContext.getString(R.string.game_toast_screenshot_failed))
                }
            }
    }

    fun isRewindSupported(): Boolean = systemCoreConfig.rewindSupported

    fun isRewindAvailable(): Boolean = isRewindSupported() && (!isRewindProbed() || areSaveStatesSupported())

    private fun isRewindProbed(): Boolean =
        isRewindSupported() && systemCoreConfig.saveStateSupportMode == SaveStateSupportMode.RUNTIME_PROBED

    fun getRewindMode(): String = cachedRewindMode

    fun getRewindSpeed(): Int = rewindSpeedState.value

    fun getRewindSpeed(scope: SettingsScope): Int {
        return GameProfileConfig.resolveGameplay(
            prefs = sharedPreferences,
            scope = scope,
            gameId = game.id,
            systemId = game.systemId,
            globalKeys = globalGameplayKeys(),
        ).rewindSpeed
    }

    fun refreshRewindConfiguration() {
        viewModelScope.launch {
            val hardcore = isHardcoreActive()
            val resolvedGameplay = settingsManager.resolveGameplay(game.id, game.systemId)
            val prefEnabled = resolvedGameplay.rewindEnabled
            val speed = resolvedGameplay.rewindSpeed
            val bufferMb = settingsManager.rewindBufferMb()
            cachedRewindMode = resolvedGameplay.rewindMode
            rewindSpeedState.value = speed

            val effectiveEnabled = isRewindAvailable() && prefEnabled && !hardcore
            isRewindFeatureEnabled.value = effectiveEnabled
            if (!effectiveEnabled) {
                isRewindActive.value = false
            }
            val gameView = retroGameView.retroGameView ?: return@launch
            withContext(rewindConfigDispatcher) {
                gameView.configureRewind(
                    enabled = effectiveEnabled,
                    maxMemoryMB = bufferMb,
                    intervalFrames = 1,
                    maxSingleStateMB = 16,
                    useEmulationThread = true,
                )
            }
        }
    }

    fun setRewindEnabledFromMenu(
        enabled: Boolean,
        scope: SettingsScope = SettingsScope.GAME,
    ) {
        if (enabled && isHardcoreActive()) {
            sideEffects.showToast(appContext.getString(R.string.game_menu_disabled_in_hardcore))
            return
        }
        GameProfileConfig.saveRewindEnabled(
            prefs = sharedPreferences,
            scope = scope,
            gameId = game.id,
            systemId = game.systemId,
            globalKey = appContext.getString(R.string.pref_key_rewind_enabled),
            enabled = enabled,
        )
        refreshRewindConfiguration()
        val msgRes = if (enabled) R.string.game_toast_rewind_enabled else R.string.game_toast_rewind_disabled
        sideEffects.showToast(appContext.getString(msgRes))
    }

    fun setRewindSpeedFromMenu(
        speed: Int,
        scope: SettingsScope = SettingsScope.GAME,
    ) {
        val clamped = speed.coerceIn(1, 3)
        GameProfileConfig.saveRewindSpeed(
            prefs = sharedPreferences,
            scope = scope,
            gameId = game.id,
            systemId = game.systemId,
            globalKey = appContext.getString(R.string.pref_key_rewind_speed),
            speed = clamped,
        )
        val activeSpeed = resolvedGameplaySync().rewindSpeed
        rewindSpeedState.value = activeSpeed
        if (isRewindActive.value) {
            retroGameView.retroGameView?.setRewinding(true, activeSpeed)
        }
    }

    fun setRewindModeFromMenu(
        mode: String,
        scope: SettingsScope = SettingsScope.GAME,
    ) {
        GameProfileConfig.saveRewindMode(
            prefs = sharedPreferences,
            scope = scope,
            gameId = game.id,
            systemId = game.systemId,
            globalKey = appContext.getString(R.string.pref_key_rewind_mode),
            mode = mode,
        )
        cachedRewindMode = resolvedGameplaySync().rewindMode
        setRewindActive(false)
    }

    fun onRewindInput(pressed: Boolean) {
        if (loadingState.value) return
        if (!isRewindAvailable()) return
        if (isHardcoreActive()) {
            if (pressed) {
                sideEffects.showToast(appContext.getString(R.string.game_menu_disabled_in_hardcore))
            }
            return
        }
        if (!isRewindFeatureEnabled.value) {
            if (isRewindActive.value) setRewindActive(false)
            return
        }
        if (cachedRewindMode == "toggle") {
            if (pressed) {
                setRewindActive(!isRewindActive.value)
            }
        } else {
            setRewindActive(pressed)
        }
    }

    fun setRewindActive(active: Boolean) {
        val gameView = retroGameView.retroGameView
        if (!active || gameView == null) {
            gameView?.setRewinding(false, rewindSpeedState.value)
            isRewindActive.value = false
            return
        }
        if (!isRewindFeatureEnabled.value || isHardcoreActive()) {
            gameView.setRewinding(false, rewindSpeedState.value)
            isRewindActive.value = false
            return
        }
        if (!gameView.canRewind()) {
            isRewindActive.value = false
            sideEffects.showToast(appContext.getString(R.string.game_toast_rewind_empty))
            return
        }
        if (isGameSpeedActive()) {
            applyGameSpeed(false)
        }
        gameView.setRewinding(true, rewindSpeedState.value)
        isRewindActive.value = true
    }

    fun toggleFastForward() {
        val speed = getFastForwardSpeed()
        retroGameView.retroGameView?.apply {
            val isNowFf = !isGameSpeedActive()
            if (isNowFf && isGameSpeedBlocked(speed)) {
                sideEffects.showToast(appContext.getString(R.string.game_menu_disabled_in_hardcore))
                return
            }
            if (isNowFf && isRewindActive.value) {
                setRewindActive(false)
            }
            applyGameSpeed(isNowFf)
            val msg = if (isNowFf) {
                appContext.getString(R.string.game_toast_fast_forward_on, GameSpeed.label(speed))
            } else {
                appContext.getString(R.string.game_toast_fast_forward_off)
            }
            sideEffects.showToast(msg)
        }
    }

    fun isGameSpeedBlocked(speed: Int): Boolean = GameSpeed.isSlow(speed) && isHardcoreActive()

    fun isGameSpeedActive(): Boolean {
        val frameSpeed = retroGameView.retroGameView?.frameSpeed ?: return false
        return frameSpeed != GameSpeed.NORMAL_FRAME_SPEED
    }

    private fun applyGameSpeed(
        enabled: Boolean,
        speed: Int = getFastForwardSpeed(),
    ) {
        val isActive = enabled && !isGameSpeedBlocked(speed)
        retroGameView.retroGameView?.frameSpeed =
            if (isActive) GameSpeed.toFrameSpeed(speed) else GameSpeed.NORMAL_FRAME_SPEED
        isFastForwardEnabled.value = isActive
    }

    fun updateFastForwardSpeed(
        speed: Int,
        scope: SettingsScope = SettingsScope.GAME,
    ) {
        GameProfileConfig.saveFastForwardSpeed(
            prefs = sharedPreferences,
            scope = scope,
            gameId = game.id,
            systemId = game.systemId,
            globalKey = appContext.getString(R.string.pref_key_fast_forward_speed),
            speed = speed,
        )
        refreshGameSpeed()
        showFastForwardSpeedDialog.value = false
        val msg = appContext.getString(R.string.game_toast_fast_forward_speed_set, GameSpeed.label(speed))
        sideEffects.showToast(msg)
    }

    fun updateRewindSpeed(
        speed: Int,
        scope: SettingsScope = SettingsScope.GAME,
    ) {
        val clamped = speed.coerceIn(1, 3)
        GameProfileConfig.saveRewindSpeed(
            prefs = sharedPreferences,
            scope = scope,
            gameId = game.id,
            systemId = game.systemId,
            globalKey = appContext.getString(R.string.pref_key_rewind_speed),
            speed = clamped,
        )
        val activeSpeed = resolvedGameplaySync().rewindSpeed
        rewindSpeedState.value = activeSpeed
        if (isRewindActive.value) {
            retroGameView.retroGameView?.setRewinding(true, activeSpeed)
        }
        showRewindSpeedDialog.value = false
        sideEffects.showToast(appContext.getString(R.string.game_toast_rewind_speed_set, clamped))
    }

    fun reloadFromProfile() {
        avoidDisplayCutoutState.value = resolvedDisplaySync().avoidDisplayCutout
        viewModelScope.launch {
            retroGameView.reloadDisplayAndCoreFromProfile(game)
        }
        refreshRewindConfiguration()
        refreshGameSpeed()
    }

    fun getDisplayFilterState(): GameViewModelRetroGameView.DisplayFilterState {
        return retroGameView.getDisplayFilterState()
    }

    fun updateDisplayFilter(screenFilter: String) {
        retroGameView.updateDisplayFilter(screenFilter)
    }

    fun updateCasSharpening(enabled: Boolean) {
        retroGameView.updateCasSharpening(enabled)
    }

    fun updateHdMode(
        enabled: Boolean,
        quality: HDModeQuality?,
    ) {
        retroGameView.updateHdMode(enabled, quality)
    }

    fun updateMotionBlur(enabled: Boolean) {
        retroGameView.updateMotionBlur(enabled)
    }

    fun getShowFpsCounterFlow(): StateFlow<Boolean> {
        return retroGameView.getShowFpsCounterFlow()
    }

    fun isShowFpsCounterEnabled(): Boolean {
        return retroGameView.isShowFpsCounterEnabled()
    }

    fun updateShowFpsCounter(enabled: Boolean) {
        retroGameView.updateShowFpsCounter(enabled)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val currentFpsStateFlow: StateFlow<Int> =
        combine(
            retroGameView.getRetroGameViewStateFlow(),
            retroGameView.getShowFpsCounterFlow(),
        ) { view, enabled ->
            if (enabled) view else null
        }.flatMapLatest { view ->
            if (view == null) {
                flowOf(0)
            } else {
                flow {
                    var windowStartNs = 0L
                    var lastFrameNs = 0L
                    var lastUniqueFrames = 0L
                    view.getGLRetroEvents().collect { event ->
                        if (event !is GLRetroView.GLRetroEvents.FrameRendered) return@collect
                        val now = System.nanoTime()
                        if (windowStartNs == 0L || (now - lastFrameNs) > 500_000_000L) {
                            windowStartNs = now
                            lastFrameNs = now
                            lastUniqueFrames = LibretroDroid.getUniqueFrameCount()
                            return@collect
                        }
                        lastFrameNs = now
                        val elapsedNs = now - windowStartNs
                        if (elapsedNs >= 500_000_000L) {
                            val uniqueFrames = LibretroDroid.getUniqueFrameCount()
                            if (uniqueFrames < lastUniqueFrames) {
                                windowStartNs = now
                                lastUniqueFrames = uniqueFrames
                                return@collect
                            }
                            val delta = uniqueFrames - lastUniqueFrames
                            val fps = ((delta * 1_000_000_000.0) / elapsedNs).roundToInt().coerceIn(0, 999)
                            emit(fps)
                            windowStartNs = now
                            lastUniqueFrames = uniqueFrames
                        }
                    }
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), 0)

    fun getCurrentFpsFlow(): StateFlow<Int> = currentFpsStateFlow

    fun getActiveOverlayStateFlow(): StateFlow<ActiveOverlayState> = activeOverlayState

    fun getActiveOverlayDisplayName(): String? {
        val state = activeOverlayState.value
        if (!state.settings.enabled) return null
        val names = state.displayNames()
        return if (names.isEmpty()) null else names.joinToString(" + ")
    }

    fun refreshOverlayState() {
        viewModelScope.launch(Dispatchers.IO) {
            reloadActiveOverlay()
        }
    }

    fun showOverlayBackMenuHint() {
        sideEffects.showToast(appContext.getString(R.string.game_toast_overlay_back_for_menu))
    }

    private suspend fun loadOverlayLayer(
        overlayId: String?,
        detectCutouts: Boolean,
    ): ActiveOverlayLayer? {
        if (overlayId.isNullOrBlank()) return null
        val config = runCatching { overlayRepository.loadOverlay(overlayId) }.getOrNull() ?: return null
        val cutoutsByPage =
            if (detectCutouts && config.kind != OverlayKind.EFFECT) {
                buildMap {
                    config.pages.forEach { page ->
                        runCatching { overlayRepository.resolveCutout(config, page.index) }
                            .getOrNull()
                            ?.let { put(page.index, it) }
                    }
                }
            } else {
                emptyMap()
            }
        return ActiveOverlayLayer(
            overlayId = overlayId,
            config = config,
            detectedCutoutsByPage = cutoutsByPage,
        )
    }

    private suspend fun reloadActiveOverlay() {
        overlayRepository.ensureMigrated(overlayPreferences)
        val resolved = overlayPreferences.resolveStackForGame(game.id, game.systemId)
        val touchLayer = loadOverlayLayer(resolved.touchOverlayId, detectCutouts = true)
        val bezelLayer = loadOverlayLayer(resolved.bezelOverlayId, detectCutouts = true)
        val effectLayer = loadOverlayLayer(resolved.effectOverlayId, detectCutouts = false)
        activeOverlayState.value =
            ActiveOverlayState(
                touchLayer = touchLayer,
                bezelLayer = bezelLayer,
                effectLayer = effectLayer,
                settings = resolved.settings,
            )
    }

    fun setFastForwardActive(enabled: Boolean) {
        if (retroGameView.retroGameView == null) return
        if (enabled && isGameSpeedBlocked(getFastForwardSpeed())) {
            sideEffects.showToast(appContext.getString(R.string.game_menu_disabled_in_hardcore))
            return
        }
        if (enabled && isRewindActive.value) {
            setRewindActive(false)
        }
        applyGameSpeed(enabled)
    }

    fun getAspectRatioMode(): String {
        return retroGameView.getAspectRatioMode()
    }

    fun updateAspectRatioMode(mode: String) {
        touchControls.clearCustomViewportIfSet()
        retroGameView.updateAspectRatioMode(mode)
    }

    fun getOverscanCrop(): OverscanCropConfig {
        return retroGameView.getOverscanCrop()
    }

    fun updateOverscanCrop(crop: OverscanCropConfig) {
        retroGameView.updateOverscanCrop(crop)
    }

    fun resetCoreVariablesToDefaults() {
        retroGameView.resetCoreVariablesToDefaults()
    }

    fun refreshGameSpeed(speed: Int = getFastForwardSpeed()) {
        selectedGameSpeed.value = speed
        if (isGameSpeedActive()) {
            applyGameSpeed(true, speed)
        }
    }

    fun getFastForwardSpeed(): Int {
        return resolvedGameplaySync().fastForwardSpeed
    }

    fun getFastForwardSpeed(scope: SettingsScope): Int {
        return GameProfileConfig.resolveGameplay(
            prefs = sharedPreferences,
            scope = scope,
            gameId = game.id,
            systemId = game.systemId,
            globalKeys = globalGameplayKeys(),
        ).fastForwardSpeed
    }

    suspend fun reset() {
        if (loadingState.value) return
        if (askBeforeLeaving(LeaveRequest.Reset)) return
        resetGame()
    }

    @Volatile
    var lastResetTime = 0L
        private set

    @Volatile
    var isJavaGameRestarting = false
        private set

    private suspend fun resetGame() {
        if (loadingState.value) return
        isJavaGameRestarting = systemCoreConfig.coreID == CoreID.NANO_J2ME
        withLoading {
            try {
                saves.cancelPendingAutoSaveRestore()
                delay(appContext.longAnimationDuration().toLong())
                val view = retroGameView.retroGameViewFlow()
                withContext(Dispatchers.IO) { view.reset() }
                retroGameView.markJavaSettingsApplied()
                if (isJavaGameRestarting) showVulkanRestartDialog.value = null
                lastResetTime = System.currentTimeMillis()
            } catch (e: Throwable) {
                Timber.e(e, "Error in reset")
            } finally {
                isJavaGameRestarting = false
            }
        }
    }

    fun toggleAudioMute() {
        retroGameView.retroGameView?.let { view ->
            val nextEnabled = !view.audioEnabled
            view.audioEnabled = nextEnabled
            val msg =
                if (nextEnabled) {
                    appContext.getString(R.string.game_toast_audio_unmuted)
                } else {
                    appContext.getString(R.string.game_toast_audio_muted)
                }
            sideEffects.showToast(msg)
        }
    }

    sealed interface LeaveRequest {
        data class Exit(val exitApp: Boolean) : LeaveRequest

        data object Reset : LeaveRequest

        data class Restart(val loadSave: Boolean) : LeaveRequest
    }

    val leaveWarning = MutableStateFlow<LeaveRequest?>(null)

    @Volatile
    private var leaveInProgress = false

    fun isVitaLeaveWarningEnabled(): Boolean =
        systemCoreConfig.coreID == CoreID.VITA3K &&
            sharedPreferences.getBoolean(appContext.getString(R.string.pref_key_vita_exit_warning), true)

    private fun askBeforeLeaving(request: LeaveRequest): Boolean {
        if (leaveInProgress) return true
        if (!isVitaLeaveWarningEnabled()) return false
        inputs.clearAllPressedKeys()
        clearVirtualInputs()
        leaveWarning.value = request
        return true
    }

    fun confirmLeave(dontShowAgain: Boolean) {
        val request = leaveWarning.value ?: return
        leaveInProgress = true
        leaveWarning.value = null
        viewModelScope.launch {
            try {
                if (dontShowAgain) {
                    withContext(Dispatchers.IO) {
                        sharedPreferences.edit()
                            .putBoolean(appContext.getString(R.string.pref_key_vita_exit_warning), false)
                            .commit()
                    }
                }
                when (request) {
                    is LeaveRequest.Exit -> finishGame(request.exitApp)
                    is LeaveRequest.Reset -> resetGame()
                    is LeaveRequest.Restart -> reloadGame(request.loadSave)
                }
            } finally {
                leaveInProgress = false
            }
        }
    }

    fun dismissLeaveWarning() {
        leaveWarning.value = null
    }

    val otherCoreVersionWarning = MutableStateFlow(false)
    val otherCoreVersionText =
        if (systemCoreConfig.coreID == CoreID.NANO_J2ME) {
            R.string.java_state_not_loaded
        } else {
            R.string.ps2_state_other_core_version
        }

    private fun showOtherCoreVersionWarning() {
        viewModelScope.launch {
            inputs.clearAllPressedKeys()
            clearVirtualInputs()
            otherCoreVersionWarning.value = true
        }
    }

    fun dismissOtherCoreVersionWarning() {
        otherCoreVersionWarning.value = false
    }

    fun setHudTouchExclusionRects(rects: List<android.graphics.RectF>) {
        retroGameView.setHudTouchExclusionRects(rects)
    }

    fun requestFinish(exitApp: Boolean = false) {
        if (loadingState.value || isFinishRequested) return
        if (askBeforeLeaving(LeaveRequest.Exit(exitApp))) return
        finishGame(exitApp)
    }

    private fun finishGame(exitApp: Boolean) {
        if (loadingState.value) return
        isFinishRequested = true
        GameService.setOnTaskRemovedFlush(null)
        viewModelScope.launch {
            withLoading {
                val savedSuccessfully =
                    runCatching {
                        val snapshot = withContext(Dispatchers.IO) { saves.captureSaveSnapshot(true) }
                        if (snapshot != null) {
                            saves.writeSaveSnapshot(snapshot, force = true)
                        }
                    }.onFailure {
                        Timber.e(it, "Error saving snapshot on finish")
                    }.isSuccess
                if (!savedSuccessfully) {
                    sideEffects.showToast(appContext.getString(R.string.game_toast_save_state_failed))
                }
                sideEffects.requestSuccessfulFinish(exitApp)
            }
        }
    }

    suspend fun saveSramAfterVulkanFailure() {
        isFinishRequested = true
        GameService.setOnTaskRemovedFlush(null)
        withContext(Dispatchers.IO) {
            runCatching { saves.flushSramIfChanged(useEmulationThread = true) }
                .onFailure { Timber.e(it, "Error saving SRAM after a Vulkan failure") }
        }
    }

    fun requestPauseSave() {
        if (loadingState.value || isFinishRequested) return
        val capturedSnapshot = saves.captureSaveSnapshotSync(useEmulationThread = false)
        if (capturedSnapshot != null) {
            GameService.schedule {
                saves.writeSaveSnapshot(capturedSnapshot, force = false)
            }
        }
    }

    fun requestBackgroundSave() {
        if (loadingState.value || isFinishRequested) return
        val capturedSram = saves.captureSramSnapshot(false)
        GameService.schedule {
            saves.flushBackgroundSave(preCapturedSram = capturedSram, skipIfCleanPause = true)
        }
    }

    fun handleVirtualInputEvent(events: List<InputEvent>) {
        touchControls.handleVirtualInputEvent(events)
    }

    override fun onCreate(owner: LifecycleOwner) {
        super.onCreate(owner)

        owner.lifecycle.addObserver(tilt)
        owner.lifecycle.addObserver(inputs)
        owner.lifecycle.addObserver(retroGameView)
        owner.lifecycle.addObserver(touchControls)

        GameService.setOnTaskRemovedFlush {
            if (!isFinishRequested) {
                saves.flushBackgroundSave(skipIfCleanPause = true)
            }
        }
    }

    override fun onResume(owner: LifecycleOwner) {
        super.onResume(owner)
        avoidDisplayCutoutState.value = resolvedDisplaySync().avoidDisplayCutout
        saves.markGameplayActive()
        viewModelScope.launch {
            saves.refreshAutoSavePreference()
        }
        refreshRewindConfiguration()
        refreshOverlayState()
        periodicSramFlushJob?.cancel()
        periodicSramFlushJob =
            viewModelScope.launch(Dispatchers.IO) {
                while (true) {
                    delay(PERIODIC_SRAM_FLUSH_INTERVAL_MS)
                    if (!loadingState.value && !isFinishRequested) {
                        saves.flushSramIfChanged(useEmulationThread = true)
                    }
                }
            }
    }

    override fun onPause(owner: LifecycleOwner) {
        setRewindActive(false)
        periodicSramFlushJob?.cancel()
        periodicSramFlushJob = null
        super.onPause(owner)
    }

    override fun onDestroy(owner: LifecycleOwner) {
        periodicSramFlushJob?.cancel()
        periodicSramFlushJob = null
        if (isFinishRequested) {
            GameService.setOnTaskRemovedFlush(null)
        }
        CheatManager.clearCheats(retroGameView.retroGameView, game.systemId)
        super.onDestroy(owner)
        com.swordfish.lemuroid.app.shared.retroachievements.RetroAchievementsManager.shutdownSession()
    }

    companion object {
        private const val PERIODIC_SRAM_FLUSH_INTERVAL_MS = 30_000L
    }

    fun sendKeyEvent(
        keyCode: Int,
        event: KeyEvent,
    ): Boolean {
        return inputs.sendKeyEvent(keyCode, event)
    }

    fun sendMotionEvent(event: MotionEvent): Boolean {
        return inputs.sendMotionEvent(event)
    }
}
