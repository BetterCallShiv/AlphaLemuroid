package com.swordfish.lemuroid.app.shared.game.viewmodel

import android.content.Context
import android.content.pm.PackageManager
import android.view.MotionEvent
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.swordfish.lemuroid.BuildConfig
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.settings.SettingsManager
import com.swordfish.lemuroid.app.shared.game.ShaderChooser
import com.swordfish.lemuroid.app.shared.rumble.RumbleManager
import com.swordfish.lemuroid.app.shared.settings.HDModeQuality
import com.swordfish.lemuroid.app.shared.settings.OverscanCropConfig
import com.swordfish.lemuroid.common.coroutines.MutableStateProperty
import com.swordfish.lemuroid.common.coroutines.launchOnState
import com.swordfish.lemuroid.common.view.disableTouchEvents
import com.swordfish.lemuroid.lib.core.CoreVariable
import com.swordfish.lemuroid.lib.core.CoreVariablesManager
import com.swordfish.lemuroid.lib.game.GameLoader
import com.swordfish.lemuroid.lib.game.GameLoaderError
import com.swordfish.lemuroid.lib.game.GameLoaderException
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.storage.RomFiles
import com.swordfish.libretrodroid.AspectRatioMode
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.GLRetroViewData
import com.swordfish.libretrodroid.ImmersiveMode
import com.swordfish.libretrodroid.LibretroDroid
import com.swordfish.libretrodroid.Variable
import com.swordfish.libretrodroid.ViewportAlignment
import com.swordfish.libretrodroid.VirtualFile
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
import kotlinx.coroutines.launch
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
        ) : GameState

        data object Ready : GameState
    }

    private val gameState: MutableStateFlow<GameState> = MutableStateFlow(GameState.Uninitialized)

    private val retroGameViewFlow = MutableStateFlow<GLRetroView?>(null)
    var retroGameView: GLRetroView? by MutableStateProperty(retroGameViewFlow)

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
            )
    }

    fun getRetroGameViewStateFlow(): StateFlow<GLRetroView?> = retroGameViewFlow.asStateFlow()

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
        val resolvedDisplay = settingsManager.resolveDisplay(game.id, game.systemId)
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
                                enableRumble,
                                enableMicrophone,
                                enableImmersiveMode,
                            )
                        GameState.Loaded(
                            gameData = loadingState.gameData,
                            retroViewData = retroViewData,
                        )
                    } else {
                        GameState.Loading(getLoadingMessage(loadingState))
                    }
            }
    }

    fun createRetroView(
        context: Context,
        lifecycle: LifecycleOwner,
    ): Pair<GameLoader.GameData, GLRetroView> {
        val currentState = gameState.value
        if (currentState !is GameState.Loaded) throw IllegalStateException("Game is not loaded.")

        val result =
            GLRetroView(context, currentState.retroViewData)
                .apply {
                    isFocusable = false
                    isFocusableInTouchMode = false
                }

        if (system.hasTouchScreen) {
            installStylusTouchHandler(result)
        } else {
            result.disableTouchEvents()
        }

        lifecycle.lifecycle.addObserver(result)

        if (BuildConfig.DEBUG) {
            runCatching {
                printRetroVariables(result)
            }
        }

        retroGameViewFlow.value = result
        gameState.value = GameState.Ready

        return currentState.gameData to result
    }

    private fun installStylusTouchHandler(retroView: GLRetroView) {
        var activePointerId = MotionEvent.INVALID_POINTER_ID

        fun isInsideViewport(
            x: Float,
            y: Float,
        ): Boolean {
            if (retroView.width <= 0 || retroView.height <= 0) return false
            val nx = x / retroView.width
            val ny = y / retroView.height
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
            val nx = (2f * x / retroView.width - 1f).coerceIn(-1f, 1f)
            val ny = (2f * y / retroView.height - 1f).coerceIn(-1f, 1f)
            LibretroDroid.onTouchEvent(nx, ny)
        }

        retroView.setOnTouchListener { _, event ->
            if (retroView.width <= 0 || retroView.height <= 0) return@setOnTouchListener true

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

    suspend inline fun <reified T> waitGLEvent() {
        val retroView = retroGameViewFlow()
        retroView.getGLRetroEvents()
            .filterIsInstance<T>()
            .first()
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
        requestRumble: Boolean,
        requestMicrophone: Boolean,
        enableImmersiveMode: Boolean,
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
            variables = gameData.coreVariables.map { Variable(it.key, it.value) }.toTypedArray()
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

    private fun printRetroVariables(retroGameView: GLRetroView) {
        scope.launch {
            // Some cores do not immediately call SET_VARIABLES so we might need to wait a little bit
            delay(1.seconds)
            retroGameView.getVariables().forEach {
                Timber.i("Libretro variable: $it")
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
        val resolvedDisplay = settingsManager.resolveDisplay(game.id, game.systemId)
        activeHdMode = resolvedDisplay.hdMode
        activeScreenFilter = resolvedDisplay.shader
        activeCasSharpening = resolvedDisplay.casSharpening
        applyActiveShader()
        updateAspectRatioMode(resolvedDisplay.aspectRatioMode)
        updateShowFpsCounter(resolvedDisplay.showFps)
        initializeCoreVariablesFlow()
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
            options.map { Variable(it.key, it.value) }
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
            }.toTypedArray()
        if (resetVariables.isNotEmpty()) {
            gameView.updateVariables(*resetVariables)
        }
        scope.launch {
            initializeCoreVariablesFlow()
        }
    }

    private fun handleRetroViewError(errorCode: Int) {
        Timber.e("Error in GLRetroView $errorCode")
        val gameLoaderError =
            when (errorCode) {
                GLRetroView.ERROR_GL_NOT_COMPATIBLE -> GameLoaderError.GLIncompatible
                GLRetroView.ERROR_LOAD_GAME -> GameLoaderError.LoadGame
                GLRetroView.ERROR_LOAD_LIBRARY -> GameLoaderError.LoadCore
                GLRetroView.ERROR_SERIALIZATION -> GameLoaderError.Saves
                else -> GameLoaderError.Generic
            }

        sideEffects.requestFailureFinish(getErrorMessage(gameLoaderError))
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
    }
}
