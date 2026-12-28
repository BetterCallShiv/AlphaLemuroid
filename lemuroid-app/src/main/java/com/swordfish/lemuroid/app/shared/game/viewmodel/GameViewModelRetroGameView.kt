package com.swordfish.lemuroid.app.shared.game.viewmodel

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.RectF
import android.os.Build
import android.os.SystemClock
import android.text.format.Formatter
import android.view.MotionEvent
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.swordfish.lemuroid.BuildConfig
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.coreoptions.HardcoreOptions
import com.swordfish.lemuroid.app.shared.settings.GameProfileConfig
import com.swordfish.lemuroid.app.mobile.feature.settings.SettingsManager
import com.swordfish.lemuroid.app.shared.game.ShaderChooser
import com.swordfish.lemuroid.app.shared.rumble.RumbleManager
import com.swordfish.lemuroid.app.shared.settings.GameSpeed
import com.swordfish.lemuroid.app.shared.settings.HDModeQuality
import com.swordfish.lemuroid.app.shared.settings.OverscanCropConfig
import com.swordfish.lemuroid.app.shared.settings.SettingsScope
import com.swordfish.lemuroid.app.shared.vulkan.GpuDriverSupport
import com.swordfish.lemuroid.app.shared.vulkan.VulkanApiResolver
import com.swordfish.lemuroid.app.shared.vulkan.VulkanCoreRegistry
import com.swordfish.lemuroid.app.shared.vulkan.VulkanDeviceState
import com.swordfish.lemuroid.app.shared.vulkan.VulkanShaderCacheCleaner
import com.swordfish.lemuroid.common.coroutines.MutableStateProperty
import com.swordfish.lemuroid.common.coroutines.launchOnState
import com.swordfish.lemuroid.common.graphics.takeScreenshot
import com.swordfish.lemuroid.common.view.disableTouchEvents
import com.swordfish.lemuroid.lib.core.CoreOptionCatalog
import com.swordfish.lemuroid.lib.core.CoreVariable
import com.swordfish.lemuroid.lib.bios.Ps2Bios
import com.swordfish.lemuroid.lib.bios.VitaFirmware
import com.swordfish.lemuroid.lib.cheats.sync.NativeCheatSyncManager
import com.swordfish.lemuroid.lib.core.CoreVariablesManager
import com.swordfish.lemuroid.lib.core.assetsmanager.Armsx2AssetsManager
import com.swordfish.lemuroid.lib.core.assetsmanager.DolphinAssetsManager
import com.swordfish.lemuroid.lib.game.GameLoader
import com.swordfish.lemuroid.lib.game.GameLoaderError
import com.swordfish.lemuroid.lib.game.GameLoaderException
import com.swordfish.lemuroid.lib.game.JavaGameFiles
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.logging.AppLoggingManager
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.storage.RomFiles
import com.swordfish.libretrodroid.AspectRatioMode
import com.swordfish.libretrodroid.CoreEvent
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.GLRetroViewData
import com.swordfish.libretrodroid.ImmersiveMode
import com.swordfish.libretrodroid.LibretroDroid
import com.swordfish.libretrodroid.RetroView
import com.swordfish.libretrodroid.Variable
import com.swordfish.libretrodroid.ViewportAlignment
import com.swordfish.libretrodroid.VirtualFile
import com.swordfish.libretrodroid.VulkanRetroView
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import kotlin.time.Duration.Companion.seconds

@OptIn(FlowPreview::class)
class GameViewModelRetroGameView(
    private val appContext: Context,
    private val system: GameSystem,
    private val systemCoreConfig: SystemCoreConfig,
    private val settingsManager: SettingsManager,
    private val coreVariablesManager: CoreVariablesManager,
    private val sideEffects: GameViewModelSideEffects,
    private val rumbleManager: RumbleManager,
    private val scope: CoroutineScope,
) : DefaultLifecycleObserver {
    sealed interface GameState {
        data object Uninitialized : GameState

        data class Loading(val message: String) : GameState

        data class Loaded(
            val gameData: GameLoader.GameData,
            val retroViewData: GLRetroViewData,
            val useVulkan: Boolean,
        ) : GameState

        data object Ready : GameState
    }

    private val gameState: MutableStateFlow<GameState> = MutableStateFlow(GameState.Uninitialized)

    private val vulkanSessionValues = mutableMapOf<String, String>()
    private var vulkanPendingValues: Map<String, String> = emptyMap()

    private val retroGameViewFlow = MutableStateFlow<RetroView?>(null)
    var retroGameView: RetroView? by MutableStateProperty(retroGameViewFlow)

    data class DisplayFilterState(
        val hdMode: Boolean = false,
        val screenFilter: String = "auto",
        val casSharpening: Boolean = false,
    )

    private var activeHdMode: Boolean = false
    private var activeHdModeQuality: HDModeQuality = HDModeQuality.HIGH
    private var activeScreenFilter: String = "auto"
    private var activeMotionBlur: Boolean = false
    private var activeCasSharpening: Boolean = false

    @Volatile
    private var vulkanErrorHandled: Boolean = false
    private var vulkanLaunchFinished: Boolean = false

    @Volatile
    private var isResumed: Boolean = false

    var isCoreLeftOpen: Boolean = false
        private set

    private var coreLibraryPath: String? = null
    private var sessionGraphicsApi: String? = null
    private var sessionGpuDriverId: String = GameProfileConfig.GPU_DRIVER_SYSTEM
    private var promptedGpuDriverId: String = GameProfileConfig.GPU_DRIVER_SYSTEM
    private var sessionDriverKey: String = VulkanDeviceState.SYSTEM_DRIVER_KEY
    private var sessionGpuDriverName: String? = null
    private var currentGameId: Int? = null
    private var javaScreenSize: String? = null
    private var javaGameNumber = 0
    private var javaAppliedValues: Map<String, String> = emptyMap()
    private var javaChosenValues: Map<String, String> = emptyMap()
    private var sessionNativeCheatVariables: Map<String, String> = emptyMap()
    private var closedTextRequestId = 0
    private val textRequestFlow = MutableStateFlow<CoreEvent.TextRequest?>(null)
    val textRequest: StateFlow<CoreEvent.TextRequest?> = textRequestFlow.asStateFlow()
    private var lastCoreMessage: String? = null
    private var lastCoreMessageAtMs = 0L
    private var gameStartedAtMs = 0L
    private var javaGameClosedItself = false
    private val pendingCoreMessageJobs = mutableListOf<Job>()
    private val aspectRatioModeFlow = MutableStateFlow("original")
    private val overscanCropFlow = MutableStateFlow(OverscanCropConfig())
    private val showFpsCounterFlow = MutableStateFlow(false)

    @Volatile
    private var hudTouchExclusionRects: List<RectF> = emptyList()

    fun setHudTouchExclusionRects(rects: List<RectF>) {
        hudTouchExclusionRects = rects
    }

    private fun isInsideHudControl(
        x: Float,
        y: Float,
    ): Boolean {
        val rects = hudTouchExclusionRects
        for (i in rects.indices) {
            if (rects[i].contains(x, y)) return true
        }
        return false
    }

    fun getShowFpsCounterFlow(): StateFlow<Boolean> = showFpsCounterFlow.asStateFlow()

    fun isShowFpsCounterEnabled(): Boolean = showFpsCounterFlow.value

    fun updateShowFpsCounter(enabled: Boolean) {
        showFpsCounterFlow.value = enabled
    }

    fun getDisplayFilterState(): DisplayFilterState =
        DisplayFilterState(
            hdMode = activeHdMode,
            screenFilter = activeScreenFilter,
            casSharpening = activeCasSharpening,
        )

    fun getAspectRatioModeFlow(): StateFlow<String> = aspectRatioModeFlow.asStateFlow()

    fun getAspectRatioMode(): String = aspectRatioModeFlow.value

    fun scaleToGameTime(millis: Long): Long {
        val speed = retroGameView?.frameSpeed ?: return millis
        return if (speed < GameSpeed.NORMAL_FRAME_SPEED) (millis / speed).toLong() else millis
    }

    fun updateAspectRatioMode(mode: String) {
        aspectRatioModeFlow.value = mode
        retroGameView?.aspectRatioMode = parseAspectRatioMode(mode)
    }

    fun getOverscanCropFlow(): StateFlow<OverscanCropConfig> = overscanCropFlow.asStateFlow()

    fun getOverscanCrop(): OverscanCropConfig = overscanCropFlow.value

    fun updateOverscanCrop(crop: OverscanCropConfig) {
        val clamped = crop.clamped()
        overscanCropFlow.value = clamped
        retroGameView?.overscanCrop = clamped.toNormalizedRectF()
    }

    private fun parseAspectRatioMode(raw: String): AspectRatioMode =
        when (raw) {
            "stretch" -> AspectRatioMode.STRETCH
            "4_3" -> AspectRatioMode.RATIO_4_3
            "16_9" -> AspectRatioMode.RATIO_16_9
            else -> AspectRatioMode.ORIGINAL
        }

    fun updateDisplayFilter(screenFilter: String) {
        activeScreenFilter = screenFilter
        applyActiveShader()
    }

    fun updateCasSharpening(enabled: Boolean) {
        activeCasSharpening = enabled
        applyActiveShader()
    }

    fun updateMotionBlur(enabled: Boolean) {
        activeMotionBlur = enabled
        applyActiveShader()
    }

    fun updateHdMode(
        enabled: Boolean,
        quality: HDModeQuality?,
    ) {
        activeHdMode = enabled
        if (quality != null) {
            activeHdModeQuality = quality
        }
        applyActiveShader()
    }

    private fun applyActiveShader() {
        retroGameView?.shader =
            ShaderChooser.getShaderForSystem(
                appContext,
                activeHdMode,
                activeHdModeQuality,
                activeScreenFilter,
                system,
                activeMotionBlur,
                activeCasSharpening,
                isVulkanSession(),
            )
    }

    fun getRetroGameViewStateFlow(): StateFlow<RetroView?> = retroGameViewFlow.asStateFlow()

    fun getGameState(): Flow<GameState> {
        return gameState.debounce(200)
    }

    suspend fun initialize(
        applicationContext: Context,
        game: Game,
        systemCoreConfig: SystemCoreConfig,
        gameLoader: GameLoader,
        requestLoadSave: Boolean,
    ) {
        val currentState = gameState.value
        if (currentState != GameState.Uninitialized) return
        currentGameId = game.id
        javaGameNumber = game.javaGameNumber

        val autoSaveEnabled = settingsManager.autoSave()
        val resolvedDisplay = resolveDisplay(game, selectedDriverKey(game))
        val filter = resolvedDisplay.shader
        val motionBlur = settingsManager.motionBlurMixFrames()
        val casSharpening = resolvedDisplay.casSharpening
        val showFps = resolvedDisplay.showFps
        val hdMode = resolvedDisplay.hdMode
        val hdModeQuality = settingsManager.hdModeQuality()
        activeHdMode = hdMode
        activeHdModeQuality = hdModeQuality
        activeScreenFilter = filter
        activeMotionBlur = motionBlur
        activeCasSharpening = casSharpening
        showFpsCounterFlow.value = showFps
        val alignment = settingsManager.viewportAlignment()
        val aspectRatioMode = resolvedDisplay.aspectRatioMode
        aspectRatioModeFlow.value = aspectRatioMode
        val overscanCrop = settingsManager.overscanCrop(game.id, game.systemId)
        overscanCropFlow.value = overscanCrop
        val lowLatencyAudio = settingsManager.lowLatencyAudio()
        val lowLatencyVideo = settingsManager.lowLatencyVideo()
        val enableRumble = settingsManager.enableRumble()
        val directLoad = settingsManager.allowDirectGameLoad()
        val enableImmersiveMode = settingsManager.enableImmersiveMode()

        val hasMicrophonePermission =
            ContextCompat.checkSelfPermission(
                applicationContext,
                android.Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED

        val enableMicrophone = systemCoreConfig.supportsMicrophone && hasMicrophonePermission

        val loadingStatesFlow =
            gameLoader.load(
                applicationContext,
                game,
                requestLoadSave && autoSaveEnabled,
                systemCoreConfig,
                directLoad,
            )

        loadingStatesFlow
            .flowOn(Dispatchers.IO)
            .catch {
                val loaderException = it as? GameLoaderException
                val message =
                    if (loaderException != null) {
                        getErrorMessage(loaderException.error)
                    } else {
                        ""
                    }
                val isMissingBios = loaderException?.error is GameLoaderError.MissingBiosFiles
                sideEffects.requestFailureFinish(message, isMissingBios)
            }
            .debounce(200)
            .collect { loadingState ->
                gameState.value =
                    if (loadingState is GameLoader.LoadingState.Ready) {
                        Timber.i("Setting state to loaded")
                        coreLibraryPath = loadingState.gameData.coreLibrary
                        val graphicsApi = sessionGraphicsApiFor(resolvedDisplay.graphicsApi)
                        val resolution =
                            VulkanApiResolver.shouldUseVulkan(
                                applicationContext,
                                systemCoreConfig.coreID,
                                graphicsApi,
                                loadingState.gameData.coreLibrary,
                                resolvedDisplay.gpuDriverId,
                            )
                        val useVulkan = resolution.useVulkan
                        sessionGpuDriverId = resolvedDisplay.gpuDriverId
                        promptedGpuDriverId = resolvedDisplay.gpuDriverId
                        sessionDriverKey = resolution.activeDriverKey
                        sessionGpuDriverName = resolution.activeDriverDisplayName
                        if (resolution.customDriverFailedReason != null) {
                            val failedName =
                                resolution.activeDriverDisplayName
                                    ?: appContext.getString(R.string.settings_title_gpu_drivers)
                            val errorMessage =
                                if (resolution.customDriverFailedReason == "previous-launch-crashed" ||
                                    resolution.customDriverFailedReason == "probe-crashed"
                                ) {
                                    appContext.getString(R.string.game_crash_custom_gpu_driver_crashed, failedName)
                                } else {
                                    appContext.getString(
                                        R.string.game_crash_custom_gpu_driver_failed,
                                        failedName,
                                        resolution.customDriverFailedReason,
                                    )
                                }
                            sideEffects.requestFailureFinish(
                                message = errorMessage,
                                vulkanBlockedCore = systemCoreConfig.coreID,
                                customGpuDriverId = resolution.customDriverId ?: resolvedDisplay.gpuDriverId,
                                customGpuDriverName = failedName,
                                killProcess =
                                    resolution.customDriverFailedReason == VulkanDeviceState.PROBE_TIMED_OUT_REASON,
                            )
                            return@collect
                        }
                        if (!useVulkan && VulkanCoreRegistry.isVulkanOnly(systemCoreConfig.coreID)) {
                            requestVulkanOnlyFailure()
                            return@collect
                        }
                        if (!useVulkan) {
                            showOpenGlAfterVulkanCrash(graphicsApi)
                        }
                        if (systemCoreConfig.coreID == CoreID.DOLPHIN) {
                            val disablePerfQueries =
                                useVulkan &&
                                    VulkanDeviceState.isProprietaryAdreno(applicationContext, sessionDriverKey)
                            withContext(Dispatchers.IO) {
                                DolphinAssetsManager.syncPerfQueriesWorkaround(
                                    loadingState.gameData.savesDirectory,
                                    disablePerfQueries,
                                )
                            }
                        }
                        if (useVulkan) {
                            val coreId = systemCoreConfig.coreID
                            val previousDriverKey =
                                withContext(Dispatchers.IO) {
                                    VulkanDeviceState.lastVulkanDriverKey(applicationContext, coreId)
                                }
                            val driverChanged = previousDriverKey != sessionDriverKey
                            if (driverChanged) {
                                withContext(Dispatchers.IO) {
                                    VulkanShaderCacheCleaner.clearForCore(
                                        coreId,
                                        loadingState.gameData.systemDirectory,
                                        loadingState.gameData.savesDirectory,
                                    )
                                    VulkanDeviceState.recordVulkanDriverKey(applicationContext, coreId, sessionDriverKey)
                                }
                            } else if (coreId == CoreID.ARMSX2 &&
                                VulkanDeviceState.isOlderProprietaryAdreno(applicationContext, sessionDriverKey)
                            ) {
                                withContext(Dispatchers.IO) {
                                    Armsx2AssetsManager.clearPipelineCache(loadingState.gameData.systemDirectory)
                                }
                            }
                        }
                        sessionGraphicsApi = graphicsApi
                        sessionNativeCheatVariables =
                            loadingState.gameData.coreVariables
                                .filter { it.key in NativeCheatSyncManager.MANAGED_CORE_OPTION_KEYS }
                                .associate { it.key to it.value }
                        val retroViewData =
                            buildRetroViewData(
                                applicationContext,
                                systemCoreConfig,
                                loadingState.gameData,
                                hdMode,
                                hdModeQuality,
                                filter,
                                motionBlur,
                                casSharpening,
                                alignment,
                                aspectRatioMode,
                                overscanCrop,
                                lowLatencyAudio,
                                lowLatencyVideo,
                                enableRumble,
                                enableMicrophone,
                                enableImmersiveMode,
                                useVulkan,
                            )
                        recordVulkanSessionValues(retroViewData.variables, useVulkan)
                        javaChosenValues = javaSettingValues(retroViewData.variables)
                        markJavaSettingsApplied()
                        GameState.Loaded(
                            gameData = loadingState.gameData,
                            retroViewData = retroViewData,
                            useVulkan = useVulkan,
                        )
                    } else {
                        GameState.Loading(getLoadingMessage(loadingState))
                    }
            }
    }

    fun createRetroView(
        context: Context,
        lifecycle: LifecycleOwner,
    ): Pair<GameLoader.GameData, RetroView> {
        val currentState = gameState.value
        if (currentState !is GameState.Loaded) throw IllegalStateException("Game is not loaded.")

        AppLoggingManager.ensureNativeLoggingConfigured(context)

        val result: RetroView =
            if (currentState.useVulkan) {
                VulkanRetroView(context, currentState.retroViewData)
            } else {
                GLRetroView(context, currentState.retroViewData)
            }
        result.surfaceView.apply {
            isFocusable = false
            isFocusableInTouchMode = false
        }

        if (system.hasTouchScreen && systemCoreConfig.multiTouchSupported) {
            installMultiTouchHandler(result)
        } else if (system.hasTouchScreen) {
            installStylusTouchHandler(result)
        } else {
            result.surfaceView.disableTouchEvents()
        }

        lifecycle.lifecycle.addObserver(result)
        if (result is GLRetroView && systemCoreConfig.coreID == CoreID.ARMSX2) {
            lifecycle.lifecycle.removeObserver(result)
            isCoreLeftOpen = true
        }

        runCatching {
            printRetroVariables(result)
        }

        retroGameViewFlow.value = result
        gameState.value = GameState.Ready
        if (result is VulkanRetroView) {
            watchVulkanLaunch(result)
        }

        return currentState.gameData to result
    }

    private fun watchVulkanLaunch(view: VulkanRetroView) {
        val coreId = systemCoreConfig.coreID
        val driverKey = sessionDriverKey
        scope.launch {
            view.getGLRetroEvents()
                .filterIsInstance<GLRetroView.GLRetroEvents.FrameRendered>()
                .take(VULKAN_LAUNCH_FRAMES)
                .collect { }
            if (vulkanErrorHandled) return@launch
            withContext(Dispatchers.IO) { VulkanDeviceState.markLaunchFinished(appContext, coreId, driverKey) }
            vulkanLaunchFinished = true
        }
    }

    override fun onResume(owner: LifecycleOwner) {
        super.onResume(owner)
        isResumed = true
    }

    override fun onPause(owner: LifecycleOwner) {
        isResumed = false
        super.onPause(owner)
    }

    override fun onStart(owner: LifecycleOwner) {
        super.onStart(owner)
        if (!vulkanLaunchFinished || vulkanErrorHandled || !isVulkanSession()) return
        val coreId = systemCoreConfig.coreID
        val driverKey = sessionDriverKey
        scope.launch(Dispatchers.IO) { VulkanDeviceState.markSessionStarted(appContext, coreId, driverKey) }
    }

    override fun onStop(owner: LifecycleOwner) {
        super.onStop(owner)
        if (!vulkanLaunchFinished || !isVulkanSession()) return
        val coreId = systemCoreConfig.coreID
        val driverKey = sessionDriverKey
        scope.launch(Dispatchers.IO) { VulkanDeviceState.clearSessionMarker(appContext, coreId, driverKey) }
    }

    private fun installStylusTouchHandler(retroView: RetroView) {
        val view = retroView.surfaceView
        var activePointerId = MotionEvent.INVALID_POINTER_ID

        fun isInsideViewport(
            x: Float,
            y: Float,
        ): Boolean {
            if (view.width <= 0 || view.height <= 0) return false
            val nx = x / view.width
            val ny = y / view.height
            val vp = retroView.viewport
            return nx in vp.left..vp.right && ny in vp.top..vp.bottom
        }

        fun sendOutsideTouch() {
            LibretroDroid.onTouchEvent(TOUCH_EVENT_OUTSIDE_X, TOUCH_EVENT_OUTSIDE_Y)
        }

        fun sendNormalizedTouch(
            x: Float,
            y: Float,
        ) {
            val nx = (2f * x / view.width - 1f).coerceIn(-1f, 1f)
            val ny = (2f * y / view.height - 1f).coerceIn(-1f, 1f)
            LibretroDroid.onTouchEvent(nx, ny)
        }

        view.setOnTouchListener { _, event ->
            if (view.width <= 0 || view.height <= 0) return@setOnTouchListener true

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    val x = event.getX(0)
                    val y = event.getY(0)
                    if (isInsideViewport(x, y) && !isInsideHudControl(x, y)) {
                        activePointerId = event.getPointerId(0)
                        sendNormalizedTouch(x, y)
                    } else {
                        activePointerId = MotionEvent.INVALID_POINTER_ID
                    }
                }

                MotionEvent.ACTION_POINTER_DOWN -> {
                    if (activePointerId == MotionEvent.INVALID_POINTER_ID) {
                        val index = event.actionIndex
                        val x = event.getX(index)
                        val y = event.getY(index)
                        if (isInsideViewport(x, y) && !isInsideHudControl(x, y)) {
                            activePointerId = event.getPointerId(index)
                            sendNormalizedTouch(x, y)
                        }
                    }
                }

                MotionEvent.ACTION_MOVE -> {
                    if (activePointerId != MotionEvent.INVALID_POINTER_ID) {
                        val index = event.findPointerIndex(activePointerId)
                        if (index != -1) {
                            sendNormalizedTouch(event.getX(index), event.getY(index))
                        } else {
                            activePointerId = MotionEvent.INVALID_POINTER_ID
                            sendOutsideTouch()
                        }
                    }
                }

                MotionEvent.ACTION_POINTER_UP -> {
                    val liftedIndex = event.actionIndex
                    if (event.getPointerId(liftedIndex) == activePointerId) {
                        val nextIndex =
                            (0 until event.pointerCount).firstOrNull { index ->
                                index != liftedIndex &&
                                    isInsideViewport(event.getX(index), event.getY(index)) &&
                                    !isInsideHudControl(event.getX(index), event.getY(index))
                            }
                        if (nextIndex != null) {
                            activePointerId = event.getPointerId(nextIndex)
                            sendNormalizedTouch(event.getX(nextIndex), event.getY(nextIndex))
                        } else {
                            activePointerId = MotionEvent.INVALID_POINTER_ID
                            sendOutsideTouch()
                        }
                    }
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (activePointerId != MotionEvent.INVALID_POINTER_ID) {
                        activePointerId = MotionEvent.INVALID_POINTER_ID
                        sendOutsideTouch()
                    }
                }
            }
            true
        }
    }

    private fun installMultiTouchHandler(retroView: RetroView) {
        val view = retroView.surfaceView
        val trackedPointerIds = LinkedHashSet<Int>()
        var sentPoints = 0

        fun isInsideViewport(
            x: Float,
            y: Float,
        ): Boolean {
            val nx = x / view.width
            val ny = y / view.height
            val vp = retroView.viewport
            return nx in vp.left..vp.right && ny in vp.top..vp.bottom
        }

        view.setOnTouchListener { _, event ->
            if (view.width <= 0 || view.height <= 0) return@setOnTouchListener true

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                    if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                        trackedPointerIds.clear()
                    }
                    val index = event.actionIndex
                    val x = event.getX(index)
                    val y = event.getY(index)
                    if (trackedPointerIds.size < MAX_TOUCH_POINTS && isInsideViewport(x, y) && !isInsideHudControl(x, y)) {
                        trackedPointerIds.add(event.getPointerId(index))
                    }
                }

                MotionEvent.ACTION_POINTER_UP -> {
                    trackedPointerIds.remove(event.getPointerId(event.actionIndex))
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    trackedPointerIds.clear()
                }
            }

            val coordinates = FloatArray(trackedPointerIds.size * 2)
            var count = 0
            val iterator = trackedPointerIds.iterator()
            while (iterator.hasNext()) {
                val index = event.findPointerIndex(iterator.next())
                if (index == -1) {
                    iterator.remove()
                    continue
                }
                coordinates[count * 2] = (2f * event.getX(index) / view.width - 1f).coerceIn(-1f, 1f)
                coordinates[count * 2 + 1] = (2f * event.getY(index) / view.height - 1f).coerceIn(-1f, 1f)
                count++
            }

            if (count > 0 || sentPoints > 0) {
                LibretroDroid.onTouchPoints(coordinates.copyOf(count * 2))
                sentPoints = count
            }
            true
        }
    }

    suspend fun retroGameViewFlow() =
        retroGameViewFlow
            .filterNotNull()
            .first()

    suspend fun waitRetroGameViewInitialized() {
        retroGameViewFlow()
    }

    suspend inline fun <reified T> waitGLEvents(count: Int) {
        if (count <= 0) return
        val retroView = retroGameViewFlow()
        retroView.getGLRetroEvents()
            .filterIsInstance<T>()
            .take(count)
            .collect { }
    }

    suspend inline fun <reified T> waitGLEvent() {
        waitGLEvents<T>(1)
    }

    suspend fun waitForConsoleStart(): Boolean {
        if (systemCoreConfig.coreID != CoreID.ARMSX2) return true
        val view = retroGameViewFlow()
        waitForGameLoaded(view)
        var waitedMs = 0L
        while (!isConsoleRunning(view)) {
            if (waitedMs >= CONSOLE_START_TIMEOUT_MS) return false
            val wasResumed = isResumed
            val pollStart = SystemClock.elapsedRealtime()
            delay(CONSOLE_START_POLL_INTERVAL_MS)
            if (wasResumed && isResumed) {
                waitedMs += SystemClock.elapsedRealtime() - pollStart
            }
        }
        return true
    }

    private suspend fun waitForGameLoaded(view: RetroView) {
        if (view !is VulkanRetroView) {
            view.getGLRetroEvents().first()
            return
        }
        val gameLoaded = CompletableDeferred<Unit>()
        if (runCatching { view.queueRenderEvent { gameLoaded.complete(Unit) } }.isFailure) {
            awaitCancellation()
        }
        gameLoaded.await()
    }

    private suspend fun isConsoleRunning(view: RetroView): Boolean =
        withContext(Dispatchers.IO) {
            runCatching { view.canSerializeState(useEmulationThread = true) }.getOrDefault(false)
        }

    fun requestConsoleStartFailure() {
        if (vulkanErrorHandled) return
        Timber.w("The console did not start within $CONSOLE_START_TIMEOUT_MS ms, closing the game")
        sideEffects.requestFailureFinish(appContext.getString(R.string.ps2_error_not_started), isMissingBios = true)
    }

    suspend fun waitForPicture() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return
        withTimeoutOrNull(PICTURE_TIMEOUT_MS) {
            waitGLEvents<GLRetroView.GLRetroEvents.FrameRendered>(PICTURE_SETTLE_FRAMES)
            while (!isShowingPicture()) {
                delay(PICTURE_POLL_INTERVAL_MS)
            }
        }
    }

    private suspend fun isShowingPicture(): Boolean {
        val sample = retroGameViewFlow().takeScreenshot(PICTURE_SAMPLE_SIZE) ?: return false
        val pixels = IntArray(sample.width * sample.height)
        sample.getPixels(pixels, 0, sample.width, 0, 0, sample.width, sample.height)
        sample.recycle()
        return pixels.any { !isEmptyPicturePixel(it) }
    }

    private fun isEmptyPicturePixel(pixel: Int): Boolean {
        val red = Color.red(pixel)
        val green = Color.green(pixel)
        val blue = Color.blue(pixel)
        val isBlack = maxOf(red, green, blue) <= EMPTY_PICTURE_BLACK_LEVEL
        val isFuchsia = blue >= red && green <= EMPTY_PICTURE_BLACK_LEVEL && red >= blue / 2
        return isBlack || isFuchsia
    }

    private fun buildRetroViewData(
        appContext: Context,
        systemCoreConfig: SystemCoreConfig,
        gameData: GameLoader.GameData,
        hdMode: Boolean,
        hdModeQuality: HDModeQuality,
        screenFilter: String,
        motionBlur: Boolean,
        casSharpening: Boolean,
        alignment: String,
        aspectRatioModeValue: String,
        overscanCropConfig: OverscanCropConfig,
        lowLatencyAudio: Boolean,
        lowLatencyVideo: Boolean,
        requestRumble: Boolean,
        requestMicrophone: Boolean,
        enableImmersiveMode: Boolean,
        useVulkan: Boolean,
    ): GLRetroViewData {
        return GLRetroViewData(appContext).apply {
            coreFilePath = gameData.coreLibrary
            javaScreenSize = gameData.javaScreenSize

            when (val gameFiles = gameData.gameFiles) {
                is RomFiles.Standard -> {
                    gameFilePath = gameFiles.files.first().absolutePath
                }

                is RomFiles.Virtual -> {
                    gameVirtualFiles = gameFiles.files.map { VirtualFile(it.filePath, it.fd) }
                }
            }

            systemDirectory = gameData.systemDirectory.absolutePath
            savesDirectory = gameData.savesDirectory.absolutePath
            variables =
                withGraphicsApiOverrides(gameData.coreVariables.map { Variable(it.key, it.value) }, useVulkan)
                    .let { withHardcoreRules(it) }
                    .toTypedArray()
            saveRAMState = gameData.saveRAMData
            rtcState = gameData.rtcData
            shader =
                ShaderChooser.getShaderForSystem(
                    appContext,
                    hdMode,
                    hdModeQuality,
                    screenFilter,
                    GameSystem.findById(gameData.game.systemId),
                    motionBlur,
                    casSharpening,
                    useVulkan,
                )
            viewportAlignment =
                when (alignment) {
                    "top" -> ViewportAlignment.TOP
                    "bottom" -> ViewportAlignment.BOTTOM
                    else -> ViewportAlignment.CENTER
                }
            aspectRatioMode = parseAspectRatioMode(aspectRatioModeValue)
            overscanCrop = overscanCropConfig.toNormalizedRectF()
            preferLowLatencyAudio = lowLatencyAudio
            this.lowLatencyVideo = lowLatencyVideo
            rumbleEventsEnabled = requestRumble
            skipDuplicateFrames = systemCoreConfig.skipDuplicateFrames
            enableMicrophone = requestMicrophone
            enableCoreMessages = systemCoreConfig.coreMessagesSupported
            enableSensors = systemCoreConfig.motionSensorsSupported
            immersiveMode = buildImmersiveModeConfiguration(enableImmersiveMode)
        }
    }

    private fun buildImmersiveModeConfiguration(enableImmersiveMode: Boolean): ImmersiveMode? {
        return if (enableImmersiveMode) {
            ImmersiveMode(blendFactor = 0.05f)
        } else {
            null
        }
    }

    private fun getLoadingMessage(loadingState: GameLoader.LoadingState): String {
        return when (loadingState) {
            is GameLoader.LoadingState.LoadingCore -> {
                appContext.getString(com.swordfish.lemuroid.ext.R.string.game_loading_download_core)
            }

            is GameLoader.LoadingState.LoadingGame -> {
                appContext.getString(R.string.game_loading_preparing_game)
            }

            else -> ""
        }
    }

    private fun printRetroVariables(retroGameView: RetroView) {
        scope.launch {
            val libFile = coreLibraryPath?.let { java.io.File(it) }
            val initialVars = retroGameView.getVariables()
            withContext(Dispatchers.IO) {
                CoreOptionCatalog.saveVariables(
                    appContext,
                    systemCoreConfig.coreID,
                    initialVars,
                    libFile,
                    fromLiveSession = true,
                )
            }
            // Some cores do not immediately call SET_VARIABLES so we might need to wait a little bit
            delay(1.seconds)
            val vars = retroGameView.getVariables()
            withContext(Dispatchers.IO) {
                CoreOptionCatalog.saveVariables(
                    appContext,
                    systemCoreConfig.coreID,
                    vars,
                    libFile,
                    fromLiveSession = true,
                )
            }
            if (BuildConfig.DEBUG) {
                vars.forEach {
                    Timber.i("Libretro variable: $it")
                }
            }
        }
    }

    override fun onCreate(owner: LifecycleOwner) {
        super.onCreate(owner)

        owner.launchOnState(Lifecycle.State.STARTED) {
            initializeRetroGameViewErrorsFlow()
        }

        owner.launchOnState(Lifecycle.State.STARTED) {
            initializeCoreEventsFlow()
        }

        owner.launchOnState(Lifecycle.State.RESUMED) {
            initializeCoreVariablesFlow()
        }

        owner.launchOnState(Lifecycle.State.RESUMED) {
            initializeRumbleFlow()
        }
    }

    private suspend fun initializeCoreVariablesFlow() {
        try {
            waitRetroGameViewInitialized()
            val options = coreVariablesManager.getOptionsForCore(system.id, systemCoreConfig, currentGameId)
            updateCoreVariables(options)
        } catch (e: Exception) {
            Timber.e(e)
        }
    }

    private suspend fun selectedDriverKey(game: Game): String =
        withContext(Dispatchers.IO) {
            GpuDriverSupport.driverKeyForScope(
                appContext,
                SharedPreferencesHelper.getSharedPreferences(appContext),
                SettingsScope.GAME,
                game.id,
                game.systemId,
            )
        }

    private suspend fun resolveDisplay(
        game: Game,
        driverKey: String,
    ): GameProfileConfig.DisplayProfileValues =
        settingsManager.resolveDisplay(
            game.id,
            game.systemId,
            VulkanCoreRegistry.defaultGraphicsApi(appContext, systemCoreConfig.coreID, driverKey),
        )

    suspend fun reloadDisplayAndCoreFromProfile(game: Game) {
        currentGameId = game.id
        val driverKey = selectedDriverKey(game)
        val resolvedDisplay = resolveDisplay(game, driverKey)
        activeHdMode = resolvedDisplay.hdMode
        activeScreenFilter = resolvedDisplay.shader
        activeCasSharpening = resolvedDisplay.casSharpening
        applyActiveShader()
        updateAspectRatioMode(resolvedDisplay.aspectRatioMode)
        updateShowFpsCounter(resolvedDisplay.showFps)
        initializeCoreVariablesFlow()
        val graphicsApi = sessionGraphicsApiFor(resolvedDisplay.graphicsApi)
        val rendererChanged = promptRestartIfRendererChanged(graphicsApi, driverKey)
        if (!rendererChanged) {
            promptRestartIfGpuDriverChanged(resolvedDisplay.gpuDriverId)
        }
    }

    private fun sessionGraphicsApiFor(graphicsApi: String): String =
        if (VulkanCoreRegistry.isVulkanOnly(systemCoreConfig.coreID)) {
            GameProfileConfig.GRAPHICS_API_VULKAN
        } else {
            graphicsApi
        }

    private suspend fun showOpenGlAfterVulkanCrash(graphicsApi: String) {
        val coreId = systemCoreConfig.coreID
        if (coreId != CoreID.ARMSX2 || graphicsApi != GameProfileConfig.GRAPHICS_API_VULKAN) return
        val driverKey = sessionDriverKey
        val stopped =
            withContext(Dispatchers.IO) {
                VulkanDeviceState.isBlocked(appContext, coreId, driverKey) ||
                    (driverKey == VulkanDeviceState.SYSTEM_DRIVER_KEY && VulkanDeviceState.isVulkanDisabled(appContext)) ||
                    VulkanDeviceState.hasProbeCrashed(appContext, driverKey)
            }
        if (stopped) {
            sideEffects.showToast(appContext.getString(R.string.ps2_opengl_after_vulkan_crash), Toast.LENGTH_LONG)
        }
    }

    private suspend fun requestVulkanOnlyFailure() {
        val coreId = systemCoreConfig.coreID
        val blocked = withContext(Dispatchers.IO) { VulkanDeviceState.isBlocked(appContext, coreId, sessionDriverKey) }
        Timber.w("Vulkan is not available for $coreId (blocked=$blocked) and the core has no OpenGL fallback")
        if (blocked) {
            sideEffects.requestFailureFinish(
                appContext.getString(R.string.vulkan_only_blocked_error, coreId.coreDisplayName),
                vulkanBlockedCore = coreId,
            )
        } else {
            sideEffects.requestFailureFinish(appContext.getString(R.string.game_loader_error_unsupported_architecture))
        }
    }

    private fun promptRestartIfRendererChanged(
        graphicsApi: String,
        driverKey: String,
    ): Boolean {
        val previous = sessionGraphicsApi ?: return false
        if (graphicsApi == previous) return false
        sessionGraphicsApi = graphicsApi
        val wantsVulkan =
            graphicsApi == GameProfileConfig.GRAPHICS_API_VULKAN &&
                VulkanCoreRegistry.isSettingVisible(appContext, systemCoreConfig.coreID, driverKey)
        if (wantsVulkan != isVulkanSession()) {
            sideEffects.requestVulkanRestartPrompt(R.string.vulkan_restart_required_renderer_message)
            return true
        }
        return false
    }

    private fun promptRestartIfGpuDriverChanged(gpuDriverId: String) {
        if (gpuDriverId == promptedGpuDriverId) return
        promptedGpuDriverId = gpuDriverId
        if (isVulkanSession() || sessionGraphicsApi == GameProfileConfig.GRAPHICS_API_VULKAN) {
            sideEffects.requestVulkanRestartPrompt(R.string.restart_required_gpu_driver_message)
        }
    }

    fun promptRestartForVulkanRetry(game: Game) {
        if (isVulkanSession()) return
        scope.launch {
            val resolvedDisplay = resolveDisplay(game, selectedDriverKey(game))
            if (sessionGraphicsApiFor(resolvedDisplay.graphicsApi) == GameProfileConfig.GRAPHICS_API_VULKAN) {
                sideEffects.requestVulkanRestartPrompt(R.string.vulkan_restart_required_renderer_message)
            }
        }
    }

    private suspend fun initializeRumbleFlow() {
        val retroGameView = retroGameViewFlow()
        val rumbleEvents = retroGameView.getRumbleEvents()
        rumbleManager.collectAndProcessRumbleEvents(systemCoreConfig, rumbleEvents)
    }

    private suspend fun initializeRetroGameViewErrorsFlow() {
        retroGameViewFlow().getGLRetroErrors()
            .catch { Timber.e(it, "Exception in GLRetroErrors. Ironic.") }
            .collect { handleRetroViewError(it) }
    }

    private suspend fun initializeCoreEventsFlow() {
        if (!systemCoreConfig.coreMessagesSupported) return
        val view = retroGameViewFlow()
        gameStartedAtMs = SystemClock.elapsedRealtime()
        javaGameClosedItself = false
        view.getCoreEvents()
            .catch { Timber.e(it, "Exception in core events") }
            .collect { handleCoreEvent(it) }
    }

    private fun handleCoreEvent(event: CoreEvent) {
        when (event) {
            is CoreEvent.Message -> {
                val coreText = event.text.trim()
                Timber.i("Core message (level ${event.level}, type ${event.type}): $coreText")
                if (systemCoreConfig.coreID == CoreID.NANO_J2ME && coreText == JAVA_GAME_CLOSED_MESSAGE) {
                    javaGameClosedItself = true
                    return
                }
                if (!isCoreMessageShown(event, coreText)) return
                val text =
                    when {
                        coreText.contains(PKG_LICENCE_INVALID_MARKER, ignoreCase = true) ->
                            appContext.getString(R.string.vita_pkg_licence_invalid)
                        coreText.contains(PKG_LICENCE_MESSAGE_MARKER, ignoreCase = true) ->
                            appContext.getString(R.string.vita_pkg_licence_missing)
                        else -> coreText
                    }
                lastCoreMessage = text
                lastCoreMessageAtMs = SystemClock.elapsedRealtime()
                val job =
                    scope.launch {
                        delay(CORE_MESSAGE_DELAY_MS)
                        sideEffects.showToast(text)
                    }
                pendingCoreMessageJobs.removeAll { !it.isActive }
                pendingCoreMessageJobs.add(job)
            }

            is CoreEvent.TextRequest -> {
                if (event.id != closedTextRequestId && textRequestFlow.value?.id != event.id) {
                    Timber.i("Java text field %d: constraints=%d, max=%d", event.id, event.constraints, event.maxLength)
                }
                if (event.id != closedTextRequestId) textRequestFlow.value = event
            }

            is CoreEvent.TextRequestEnded -> textRequestFlow.value = null

            is CoreEvent.Shutdown -> {
                Timber.w("Core asked to close the game")
                val playedMs = SystemClock.elapsedRealtime() - gameStartedAtMs
                if (systemCoreConfig.coreID == CoreID.NANO_J2ME && playedMs > JAVA_GAME_START_WINDOW_MS) {
                    Timber.i("Java game closed itself after %d ms", playedMs)
                    sideEffects.requestSuccessfulFinish()
                    return
                }
                pendingCoreMessageJobs.forEach { it.cancel() }
                pendingCoreMessageJobs.clear()
                val recentMessage =
                    lastCoreMessage?.takeIf {
                        SystemClock.elapsedRealtime() - lastCoreMessageAtMs <= CORE_MESSAGE_SHUTDOWN_WINDOW_MS
                    }
                lastCoreMessage = null
                val message =
                    when {
                        javaGameClosedItself -> appContext.getString(R.string.java_game_closed_itself)
                        recentMessage != null -> recentMessage
                        else -> appContext.getString(R.string.game_loader_error_load_game)
                    }
                sideEffects.requestFailureFinish(message)
            }
        }
    }

    fun closeTextRequest(
        requestId: Int,
        text: String?,
    ) {
        Timber.i("Java text field %d closed, confirmed=%b", requestId, text != null)
        closedTextRequestId = requestId
        if (textRequestFlow.value?.id == requestId) textRequestFlow.value = null
        if (text != null) retroGameView?.sendCoreText(requestId, text)
    }

    private fun isCoreMessageShown(
        event: CoreEvent.Message,
        text: String,
    ): Boolean {
        if (text.isEmpty() || event.type == CoreEvent.TYPE_PROGRESS) return false
        return HIDDEN_CORE_MESSAGE_MARKERS.none { text.contains(it, ignoreCase = true) }
    }

    private fun updateCoreVariables(options: List<CoreVariable>) {
        val mergedOptions =
            if (sessionNativeCheatVariables.isEmpty()) {
                options
            } else {
                val map = LinkedHashMap<String, String>(options.size + sessionNativeCheatVariables.size)
                options.forEach { map[it.key] = it.value }
                sessionNativeCheatVariables.forEach { (k, v) -> map[k] = v }
                map.entries.map { CoreVariable(it.key, it.value) }
            }
        val updatedVariables =
            withGraphicsApiOverrides(
                JavaGameFiles.withSessionValues(mergedOptions, javaScreenSize, javaGameNumber).map { Variable(it.key, it.value) },
                isVulkanSession(),
            )
                .let { withHardcoreRules(it) }
                .let { holdRestartOnlyValues(it) }
                .toTypedArray()

        updatedVariables.forEach {
            Timber.i("Updating core variable: ${it.key} ${it.value}")
        }

        retroGameView?.updateVariables(*updatedVariables)
        promptRestartIfJavaSettingsChanged(updatedVariables)
    }

    private fun javaSettingValues(variables: Array<Variable>): Map<String, String> {
        if (systemCoreConfig.coreID != CoreID.NANO_J2ME) return emptyMap()
        val values = variables.associate { it.key to it.value }
        return (systemCoreConfig.exposedSettings + systemCoreConfig.exposedAdvancedSettings)
            .associate { it.key to (values[it.key] ?: it.values.firstOrNull()?.key.orEmpty()) }
    }

    private fun changedJavaSettings(): Set<String> =
        javaChosenValues.filter { (key, value) -> javaAppliedValues[key] != value }.keys

    private fun promptRestartIfJavaSettingsChanged(variables: Array<Variable>) {
        val values = javaSettingValues(variables)
        if (values == javaChosenValues) return
        javaChosenValues = values
        if (changedJavaSettings().isEmpty()) return
        Timber.i("Java settings wait for a restart: %s, keeps place=%b", changedJavaSettings(), canKeepJavaStateOnRestart())
        sideEffects.requestVulkanRestartPrompt(
            if (canKeepJavaStateOnRestart()) {
                R.string.java_restart_required_message
            } else {
                R.string.java_restart_required_progress_message
            },
        )
    }

    fun canKeepJavaStateOnRestart(): Boolean = JAVA_STATE_SAFE_SETTINGS.containsAll(changedJavaSettings())

    fun markJavaSettingsApplied() {
        javaAppliedValues = javaChosenValues
    }

    fun resetCoreVariablesToDefaults() {
        val gameView = retroGameView ?: return
        val systemDefaults =
            (systemCoreConfig.defaultSettings + systemCoreConfig.fixedSettings).associate { it.key to it.value }
        val resetVariables =
            gameView.getVariables().mapNotNull { variable ->
                val key = variable.key ?: return@mapNotNull null
                val defaultValue =
                    systemDefaults[key]
                        ?: variable.description
                            ?.substringAfter(';', "")
                            ?.trim()
                            ?.substringBefore('|')
                            ?.trim()
                            ?.takeIf { it.isNotEmpty() }
                        ?: return@mapNotNull null
                Variable(key, defaultValue)
            }.let { withGraphicsApiOverrides(it, gameView is VulkanRetroView) }
                .let { holdRestartOnlyValues(it) }
                .toTypedArray()
        if (resetVariables.isNotEmpty()) {
            gameView.updateVariables(*resetVariables)
        }
        scope.launch {
            initializeCoreVariablesFlow()
        }
    }

    fun isVulkanSession(): Boolean = retroGameView is VulkanRetroView

    fun activeGpuDriverName(): String? = if (isVulkanSession()) sessionGpuDriverName else null

    fun activeGpuDriverKey(): String =
        if (isVulkanSession()) sessionDriverKey else VulkanDeviceState.SYSTEM_DRIVER_KEY

    fun isVulkanDeviceLost(): Boolean =
        vulkanErrorHandled || (retroGameView as? VulkanRetroView)?.deviceLostReason != null

    private fun recordVulkanSessionValues(
        variables: Array<Variable>,
        useVulkan: Boolean,
    ) {
        vulkanSessionValues.clear()
        vulkanPendingValues = emptyMap()
        val alwaysRestartKeys = VulkanCoreRegistry.alwaysRestartOnlyKeys(systemCoreConfig.coreID)
        val keys =
            if (useVulkan) {
                VulkanCoreRegistry.restartOnlyKeys(systemCoreConfig.coreID) + alwaysRestartKeys
            } else {
                alwaysRestartKeys
            }
        if (keys.isEmpty()) return
        variables.forEach { variable ->
            val key = variable.key ?: return@forEach
            val value = variable.value ?: return@forEach
            if (key in keys) {
                vulkanSessionValues[key] = value
            }
        }
    }

    private fun holdRestartOnlyValues(variables: List<Variable>): List<Variable> {
        val sessionKeys = VulkanCoreRegistry.sessionLockedKeys(systemCoreConfig.coreID)
        val alwaysRestartKeys = VulkanCoreRegistry.alwaysRestartOnlyKeys(systemCoreConfig.coreID)
        val keys =
            if (isVulkanSession()) {
                VulkanCoreRegistry.restartOnlyKeys(systemCoreConfig.coreID) + alwaysRestartKeys + sessionKeys
            } else {
                alwaysRestartKeys + sessionKeys
            }
        if (variables.none { it.key in keys }) return variables
        val pending = mutableMapOf<String, String>()
        val held =
            variables.map { variable ->
                val key = variable.key
                val value = variable.value
                if (key == null || value == null || key !in keys) return@map variable
                val sessionValue = vulkanSessionValues.getOrPut(key) { currentCoreValue(key) ?: value }
                if (value == sessionValue) {
                    variable
                } else {
                    pending[key] = value
                    variable.copy(value = sessionValue)
                }
            }
        if (pending != vulkanPendingValues) {
            vulkanPendingValues = pending
            if (pending.isNotEmpty()) {
                val message =
                    if (pending.keys.any { it in sessionKeys }) {
                        R.string.vulkan_restart_required_renderer_message
                    } else {
                        R.string.vulkan_restart_required_message
                    }
                sideEffects.requestVulkanRestartPrompt(message)
            }
        }
        return held
    }

    private fun currentCoreValue(key: String): String? {
        return retroGameView?.getVariables()?.firstOrNull { it.key == key }?.value
    }

    private fun withHardcoreRules(variables: List<Variable>): List<Variable> {
        val lockedKeys = HardcoreOptions.lockedKeys(appContext, systemCoreConfig.coreID)
        if (lockedKeys.isEmpty()) return variables
        return variables.map { variable ->
            val key = variable.key
            val value = variable.value
            if (key == null || value == null || key !in lockedKeys) {
                variable
            } else {
                variable.copy(value = HardcoreOptions.allowedValue(key, value))
            }
        }
    }

    private fun withGraphicsApiOverrides(
        variables: List<Variable>,
        useVulkan: Boolean,
    ): List<Variable> {
        val values = variables.mapNotNull { variable -> variable.key?.let { it to (variable.value ?: "") } }.toMap()
        val overridden =
            VulkanCoreRegistry.applyOptionOverrides(
                appContext,
                systemCoreConfig.coreID,
                useVulkan,
                values,
                sessionDriverKey,
            )
        if (overridden === values) return variables
        return overridden.map { Variable(it.key, it.value) }
    }

    private fun handleRetroViewError(errorCode: Int) {
        Timber.e("Error in GLRetroView $errorCode")
        val gameLoaderError =
            when (errorCode) {
                RetroView.ERROR_GL_NOT_COMPATIBLE -> GameLoaderError.GLIncompatible
                RetroView.ERROR_LOAD_GAME -> GameLoaderError.LoadGame
                RetroView.ERROR_LOAD_LIBRARY -> GameLoaderError.LoadCore
                RetroView.ERROR_SERIALIZATION -> GameLoaderError.Saves
                else -> GameLoaderError.Generic
            }

        val vulkanView = retroGameView as? VulkanRetroView
        if (vulkanView != null) {
            handleVulkanSessionError(vulkanView, errorCode, gameLoaderError)
            return
        }

        sideEffects.requestFailureFinish(getErrorMessage(gameLoaderError))
    }

    private fun handleVulkanSessionError(
        view: VulkanRetroView,
        errorCode: Int,
        gameLoaderError: GameLoaderError,
    ) {
        if (vulkanErrorHandled) return
        vulkanErrorHandled = true
        val coreId = systemCoreConfig.coreID
        val activeCustomDriverId =
            sessionGpuDriverId.takeIf { it != GameProfileConfig.GPU_DRIVER_SYSTEM && sessionDriverKey != VulkanDeviceState.SYSTEM_DRIVER_KEY }
        val activeCustomDriverName = sessionGpuDriverName
        when (errorCode) {
            RetroView.ERROR_GRAPHICS_API_MISMATCH, RetroView.ERROR_VULKAN_INIT -> {
                val reason =
                    if (errorCode == RetroView.ERROR_VULKAN_INIT) {
                        VulkanDeviceState.BLOCK_REASON_INIT
                    } else {
                        VulkanDeviceState.BLOCK_REASON_MISMATCH
                    }
                scope.launch {
                    blockVulkan(coreId, reason)
                    if (activeCustomDriverId != null) {
                        val driverLabel =
                            activeCustomDriverName ?: appContext.getString(R.string.settings_title_gpu_drivers)
                        Timber.w("Custom GPU driver $driverLabel failed for $coreId ($reason), closing the game")
                        sideEffects.requestVulkanFailureFinish(
                            appContext.getString(R.string.game_crash_custom_gpu_driver_failed, driverLabel, reason),
                            killProcess = true,
                            vulkanBlockedCore = coreId,
                            customGpuDriverId = activeCustomDriverId,
                            customGpuDriverName = driverLabel,
                        )
                    } else if (VulkanCoreRegistry.isVulkanOnly(coreId)) {
                        Timber.w("Vulkan failed for $coreId before the first frame ($reason), closing the game")
                        sideEffects.requestVulkanFailureFinish(
                            appContext.getString(R.string.vulkan_only_blocked_error, coreId.coreDisplayName),
                            killProcess = true,
                            vulkanBlockedCore = coreId,
                        )
                    } else {
                        Timber.w("Vulkan failed for $coreId before the first frame ($reason), restarting on OpenGL")
                        sideEffects.requestVulkanFallbackRestart()
                    }
                }
            }
            RetroView.ERROR_VULKAN_DEVICE_LOST -> {
                val reason = view.deviceLostReason ?: VulkanRetroView.DEVICE_LOST_REASON_LOST
                scope.launch {
                    blockVulkan(coreId, reason)
                    Timber.w("Vulkan stopped for $coreId ($reason), closing the game")
                    if (activeCustomDriverId != null) {
                        val driverLabel =
                            activeCustomDriverName ?: appContext.getString(R.string.settings_title_gpu_drivers)
                        sideEffects.requestVulkanFailureFinish(
                            appContext.getString(R.string.game_crash_custom_gpu_driver_crashed, driverLabel),
                            killProcess = false,
                            vulkanBlockedCore = coreId,
                            customGpuDriverId = activeCustomDriverId,
                            customGpuDriverName = driverLabel,
                        )
                    } else if (VulkanCoreRegistry.isVulkanOnly(coreId)) {
                        sideEffects.requestVulkanFailureFinish(
                            appContext.getString(R.string.vulkan_only_device_lost_error),
                            killProcess = false,
                            vulkanBlockedCore = coreId,
                        )
                    } else {
                        sideEffects.requestVulkanFailureFinish(
                            appContext.getString(
                                if (coreId == CoreID.ARMSX2) {
                                    R.string.ps2_vulkan_device_lost_error
                                } else {
                                    R.string.vulkan_device_lost_error
                                },
                            ),
                            killProcess = false,
                            vulkanBlockedCore = coreId.takeIf { VulkanCoreRegistry.offersVulkanRetry(it) },
                        )
                    }
                }
            }
            else -> {
                Timber.w("Vulkan session for $coreId ended with error $errorCode, closing the game process")
                sideEffects.requestVulkanFailureFinish(
                    getErrorMessage(gameLoaderError),
                    killProcess = true,
                    customGpuDriverId = activeCustomDriverId,
                    customGpuDriverName = activeCustomDriverName,
                )
            }
        }
    }

    private suspend fun blockVulkan(
        coreId: CoreID,
        reason: String,
    ) {
        withContext(Dispatchers.IO) {
            val driverKey = sessionDriverKey
            val driverVersion =
                runCatching { LibretroDroid.queryVulkanSupport().driverVersion }
                    .getOrDefault(0L)
                    .takeIf { it > 0L }
                    ?: VulkanDeviceState.cachedProbeDriverVersion(appContext, driverKey)
                    ?: 0L
            val coreIdentity = VulkanDeviceState.coreIdentity(coreLibraryPath, appContext)
            VulkanDeviceState.block(appContext, coreId, reason, driverVersion, coreIdentity, driverKey)
        }
    }

    private fun getErrorMessage(gameError: GameLoaderError): String {
        val message =
            when (gameError) {
                is GameLoaderError.GLIncompatible -> {
                    appContext.getString(R.string.game_loader_error_gl_incompatible)
                }
                is GameLoaderError.Generic -> {
                    appContext.getString(R.string.game_loader_error_generic)
                }
                is GameLoaderError.LoadCore -> {
                    appContext.getString(R.string.game_loader_error_core_missing)
                }
                is GameLoaderError.LoadGame -> {
                    appContext.getString(R.string.game_loader_error_load_game)
                }
                is GameLoaderError.Saves -> {
                    appContext.getString(R.string.game_loader_error_save)
                }
                is GameLoaderError.UnsupportedArchitecture -> {
                    appContext.getString(R.string.game_loader_error_unsupported_architecture)
                }
                is GameLoaderError.Encrypted3dsRom -> {
                    appContext.getString(R.string.game_loader_error_encrypted_3ds)
                }
                is GameLoaderError.AzaharRequired -> {
                    appContext.getString(R.string.game_loader_error_azahar_required)
                }
                is GameLoaderError.MissingBiosFiles -> {
                    val missingVitaParts =
                        gameError.missingFiles.mapNotNull {
                            when (it) {
                                VitaFirmware.FIRMWARE -> appContext.getString(R.string.vita_firmware_part_system)
                                VitaFirmware.PREINST -> appContext.getString(R.string.vita_firmware_part_preinst)
                                VitaFirmware.FONT -> appContext.getString(R.string.vita_firmware_part_font)
                                else -> null
                            }
                        }
                    if (missingVitaParts.isNotEmpty()) {
                        appContext.getString(
                            R.string.game_loader_error_missing_vita_firmware,
                            missingVitaParts.joinToString(", "),
                        )
                    } else if (gameError.missingFiles.any { Ps2Bios.USA in it }) {
                        appContext.getString(R.string.ps2_error_missing_bios)
                    } else {
                        appContext.getString(
                            R.string.game_loader_error_missing_bios,
                            gameError.missingFiles.joinToString(", "),
                        )
                    }
                }
                is GameLoaderError.NotEnoughSpace -> {
                    appContext.getString(
                        R.string.game_loader_error_vita_firmware_space,
                        Formatter.formatShortFileSize(appContext, gameError.requiredBytes),
                        Formatter.formatShortFileSize(appContext, gameError.availableBytes),
                    )
                }
            }

        return message
    }

    companion object {
        private val JAVA_STATE_SAFE_SETTINGS =
            setOf(
                "nano_j2me_scale",
                "nano_j2me_filter",
                "nano_j2me_fps",
                "nano_j2me_rumble",
                "nano_j2me_softkeys",
            )
        private const val TOUCH_EVENT_OUTSIDE_X = -10f
        private const val TOUCH_EVENT_OUTSIDE_Y = 10f
        private const val VULKAN_LAUNCH_FRAMES = 300
        private const val CONSOLE_START_TIMEOUT_MS = 20_000L
        private const val CONSOLE_START_POLL_INTERVAL_MS = 100L
        private const val PICTURE_TIMEOUT_MS = 20_000L
        private const val PICTURE_SETTLE_FRAMES = 3
        private const val PICTURE_POLL_INTERVAL_MS = 50L
        private const val PICTURE_SAMPLE_SIZE = 48
        private const val EMPTY_PICTURE_BLACK_LEVEL = 24
        private const val MAX_TOUCH_POINTS = 8
        private const val CORE_MESSAGE_DELAY_MS = 300L
        private const val CORE_MESSAGE_SHUTDOWN_WINDOW_MS = 5_000L
        private const val JAVA_GAME_START_WINDOW_MS = 5_000L
        private const val JAVA_GAME_CLOSED_MESSAGE = "The game closed itself"
        private val HIDDEN_CORE_MESSAGE_MARKERS =
            listOf(
                "RetroArch",
                "restarting content",
                "Algunes opcions requereixen un contingut per aplicar-ho correctament.",
                "Einige Einstellungsänderungen erfordern einen Neustart des Inhalts, um vollständig wirksam zu werden.",
                "Es necesario reiniciar el contenido para poder aplicar algunos de los cambios en los ajustes.",
                "Éilíonn roinnt athruithe roghanna atosú an ábhair le go gcuirfear i bhfeidhm go hiomlán iad.",
                "Niektoré zmeny nastavení vyžadujú reštart obsahu, aby sa úplne prejavili.",
                "Vissa ändringar i alternativen kräver att innehållet startas om för att tillämpas fullt ut.",
                "Một số thay đổi tùy chọn cần khởi động lại nội dung để được áp dụng hoàn toàn.",
            )
        private const val PKG_LICENCE_MESSAGE_MARKER = "zRIF"
        private const val PKG_LICENCE_INVALID_MARKER = "Invalid zRIF"
    }
}
