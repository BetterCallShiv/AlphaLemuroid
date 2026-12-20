package com.swordfish.lemuroid.app.shared.game.viewmodel

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.view.MotionEvent
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.swordfish.lemuroid.BuildConfig
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.settings.GameProfileConfig
import com.swordfish.lemuroid.app.mobile.feature.settings.SettingsManager
import com.swordfish.lemuroid.app.shared.game.ShaderChooser
import com.swordfish.lemuroid.app.shared.rumble.RumbleManager
import com.swordfish.lemuroid.app.shared.settings.HDModeQuality
import com.swordfish.lemuroid.app.shared.settings.OverscanCropConfig
import com.swordfish.lemuroid.app.shared.vulkan.VulkanApiResolver
import com.swordfish.lemuroid.app.shared.vulkan.VulkanCoreRegistry
import com.swordfish.lemuroid.app.shared.vulkan.VulkanDeviceState
import com.swordfish.lemuroid.common.coroutines.MutableStateProperty
import com.swordfish.lemuroid.common.coroutines.launchOnState
import com.swordfish.lemuroid.common.graphics.takeScreenshot
import com.swordfish.lemuroid.common.view.disableTouchEvents
import com.swordfish.lemuroid.lib.core.CoreOptionCatalog
import com.swordfish.lemuroid.lib.core.CoreVariable
import com.swordfish.lemuroid.lib.core.CoreVariablesManager
import com.swordfish.lemuroid.lib.game.GameLoader
import com.swordfish.lemuroid.lib.game.GameLoaderError
import com.swordfish.lemuroid.lib.game.GameLoaderException
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.logging.AppLoggingManager
import com.swordfish.lemuroid.lib.storage.RomFiles
import com.swordfish.libretrodroid.AspectRatioMode
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.GLRetroViewData
import com.swordfish.libretrodroid.ImmersiveMode
import com.swordfish.libretrodroid.LibretroDroid
import com.swordfish.libretrodroid.RetroView
import com.swordfish.libretrodroid.Variable
import com.swordfish.libretrodroid.ViewportAlignment
import com.swordfish.libretrodroid.VirtualFile
import com.swordfish.libretrodroid.VulkanRetroView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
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
    private var vulkanErrorHandled: Boolean = false
    private var vulkanLaunchFinished: Boolean = false
    private var coreLibraryPath: String? = null
    private var sessionGraphicsApi: String? = null
    private var currentGameId: Int? = null
    private val aspectRatioModeFlow = MutableStateFlow("original")
    private val overscanCropFlow = MutableStateFlow(OverscanCropConfig())
    private val showFpsCounterFlow = MutableStateFlow(false)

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

        val autoSaveEnabled = settingsManager.autoSave()
        val resolvedDisplay = settingsManager.resolveDisplay(
            game.id,
            game.systemId,
            VulkanCoreRegistry.defaultGraphicsApi(appContext, systemCoreConfig.coreID),
        )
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
                        val useVulkan =
                            VulkanApiResolver.shouldUseVulkan(
                                applicationContext,
                                systemCoreConfig.coreID,
                                resolvedDisplay.graphicsApi,
                                loadingState.gameData.coreLibrary,
                            )
                        sessionGraphicsApi = resolvedDisplay.graphicsApi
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

        if (system.hasTouchScreen) {
            installStylusTouchHandler(result)
        } else {
            result.surfaceView.disableTouchEvents()
        }

        lifecycle.lifecycle.addObserver(result)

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
        scope.launch {
            view.getGLRetroEvents()
                .filterIsInstance<GLRetroView.GLRetroEvents.FrameRendered>()
                .take(VULKAN_LAUNCH_FRAMES)
                .collect { }
            if (vulkanErrorHandled) return@launch
            withContext(Dispatchers.IO) { VulkanDeviceState.markLaunchFinished(appContext, coreId) }
            vulkanLaunchFinished = true
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        super.onStart(owner)
        if (!vulkanLaunchFinished || vulkanErrorHandled || !isVulkanSession()) return
        val coreId = systemCoreConfig.coreID
        scope.launch(Dispatchers.IO) { VulkanDeviceState.markSessionStarted(appContext, coreId) }
    }

    override fun onStop(owner: LifecycleOwner) {
        super.onStop(owner)
        if (!vulkanLaunchFinished || !isVulkanSession()) return
        val coreId = systemCoreConfig.coreID
        scope.launch(Dispatchers.IO) { VulkanDeviceState.clearSessionMarker(appContext, coreId) }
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
                    if (isInsideViewport(x, y)) {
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
                        if (isInsideViewport(x, y)) {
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
                                index != liftedIndex && isInsideViewport(event.getX(index), event.getY(index))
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

    suspend fun reloadDisplayAndCoreFromProfile(game: Game) {
        currentGameId = game.id
        val resolvedDisplay = settingsManager.resolveDisplay(
            game.id,
            game.systemId,
            VulkanCoreRegistry.defaultGraphicsApi(appContext, systemCoreConfig.coreID),
        )
        activeHdMode = resolvedDisplay.hdMode
        activeScreenFilter = resolvedDisplay.shader
        activeCasSharpening = resolvedDisplay.casSharpening
        applyActiveShader()
        updateAspectRatioMode(resolvedDisplay.aspectRatioMode)
        updateShowFpsCounter(resolvedDisplay.showFps)
        initializeCoreVariablesFlow()
        promptRestartIfRendererChanged(resolvedDisplay.graphicsApi)
    }

    private fun promptRestartIfRendererChanged(graphicsApi: String) {
        val previous = sessionGraphicsApi ?: return
        if (graphicsApi == previous) return
        sessionGraphicsApi = graphicsApi
        val wantsVulkan =
            graphicsApi == GameProfileConfig.GRAPHICS_API_VULKAN &&
                VulkanCoreRegistry.isSettingVisible(appContext, systemCoreConfig.coreID)
        if (wantsVulkan != isVulkanSession()) {
            sideEffects.requestVulkanRestartPrompt(R.string.vulkan_restart_required_renderer_message)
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

    private fun updateCoreVariables(options: List<CoreVariable>) {
        val updatedVariables =
            withGraphicsApiOverrides(options.map { Variable(it.key, it.value) }, isVulkanSession())
                .let { holdRestartOnlyValues(it) }
                .toTypedArray()

        updatedVariables.forEach {
            Timber.i("Updating core variable: ${it.key} ${it.value}")
        }

        retroGameView?.updateVariables(*updatedVariables)
    }

    fun resetCoreVariablesToDefaults() {
        val gameView = retroGameView ?: return
        val systemDefaults = systemCoreConfig.defaultSettings.associate { it.key to it.value }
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

    private fun recordVulkanSessionValues(
        variables: Array<Variable>,
        useVulkan: Boolean,
    ) {
        vulkanSessionValues.clear()
        vulkanPendingValues = emptyMap()
        if (!useVulkan) return
        val keys = VulkanCoreRegistry.restartOnlyKeys(systemCoreConfig.coreID)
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
        val keys =
            if (isVulkanSession()) {
                VulkanCoreRegistry.restartOnlyKeys(systemCoreConfig.coreID) + sessionKeys
            } else {
                sessionKeys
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

    private fun withGraphicsApiOverrides(
        variables: List<Variable>,
        useVulkan: Boolean,
    ): List<Variable> {
        val values = variables.mapNotNull { variable -> variable.key?.let { it to (variable.value ?: "") } }.toMap()
        val overridden = VulkanCoreRegistry.applyOptionOverrides(appContext, systemCoreConfig.coreID, useVulkan, values)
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
                    Timber.w("Vulkan failed for $coreId before the first frame ($reason), restarting on OpenGL")
                    sideEffects.requestVulkanFallbackRestart()
                }
            }
            RetroView.ERROR_VULKAN_DEVICE_LOST -> {
                val reason = view.deviceLostReason ?: VulkanRetroView.DEVICE_LOST_REASON_LOST
                scope.launch {
                    blockVulkan(coreId, reason)
                    Timber.w("Vulkan stopped for $coreId ($reason), closing the game")
                    sideEffects.requestVulkanFailureFinish(
                        appContext.getString(R.string.vulkan_device_lost_error),
                        killProcess = false,
                    )
                }
            }
            else -> {
                Timber.w("Vulkan session for $coreId ended with error $errorCode, closing the game process")
                sideEffects.requestVulkanFailureFinish(getErrorMessage(gameLoaderError), killProcess = true)
            }
        }
    }

    private suspend fun blockVulkan(
        coreId: CoreID,
        reason: String,
    ) {
        withContext(Dispatchers.IO) {
            val driverVersion =
                runCatching { LibretroDroid.queryVulkanSupport().driverVersion }
                    .getOrDefault(0L)
                    .takeIf { it > 0L }
                    ?: VulkanDeviceState.cachedProbeDriverVersion(appContext)
                    ?: 0L
            val coreIdentity = VulkanDeviceState.coreIdentity(coreLibraryPath, appContext)
            VulkanDeviceState.block(appContext, coreId, reason, driverVersion, coreIdentity)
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
                    appContext.getString(com.swordfish.lemuroid.ext.R.string.game_loader_error_load_core)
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
                    appContext.getString(
                        R.string.game_loader_error_missing_bios,
                        gameError.missingFiles.joinToString(", "),
                    )
                }
            }

        return message
    }

    companion object {
        private const val TOUCH_EVENT_OUTSIDE_X = -10f
        private const val TOUCH_EVENT_OUTSIDE_Y = 10f
        private const val VULKAN_LAUNCH_FRAMES = 300
        private const val PICTURE_TIMEOUT_MS = 20_000L
        private const val PICTURE_SETTLE_FRAMES = 3
        private const val PICTURE_POLL_INTERVAL_MS = 50L
        private const val PICTURE_SAMPLE_SIZE = 48
        private const val EMPTY_PICTURE_BLACK_LEVEL = 24
    }
}
