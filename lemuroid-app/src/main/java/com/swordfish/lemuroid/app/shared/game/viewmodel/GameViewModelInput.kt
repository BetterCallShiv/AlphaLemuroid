package com.swordfish.lemuroid.app.shared.game.viewmodel

import android.content.Context
import android.graphics.PointF
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.input.AXIS_PRESS_THRESHOLD
import com.swordfish.lemuroid.app.shared.input.GamepadComboMapping
import com.swordfish.lemuroid.app.shared.input.InputDeviceManager
import com.swordfish.lemuroid.app.shared.input.InputKey
import com.swordfish.lemuroid.app.shared.input.RetroKey
import com.swordfish.lemuroid.app.shared.input.inputclass.getInputClass
import com.swordfish.lemuroid.app.shared.settings.ControllerConfigsManager
import com.swordfish.lemuroid.app.shared.settings.GameShortcut
import com.swordfish.lemuroid.app.shared.settings.GameShortcutType
import com.swordfish.lemuroid.common.coroutines.launchOnState
import com.swordfish.lemuroid.common.coroutines.safeCollect
import com.swordfish.lemuroid.common.kotlin.NTuple2
import com.swordfish.lemuroid.common.kotlin.NTuple4
import com.swordfish.lemuroid.common.kotlin.filterNotNullValues
import com.swordfish.lemuroid.common.kotlin.toIndexedMap
import com.swordfish.lemuroid.common.kotlin.zipOnKeys
import com.swordfish.lemuroid.lib.controller.ControllerConfig
import com.swordfish.lemuroid.lib.library.ControllerConfigs
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.libretrodroid.Controller
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.GLRetroView.Companion.MOTION_SOURCE_ANALOG_LEFT
import com.swordfish.libretrodroid.GLRetroView.Companion.MOTION_SOURCE_ANALOG_RIGHT
import com.swordfish.libretrodroid.GLRetroView.Companion.MOTION_SOURCE_DPAD
import com.swordfish.touchinput.radial.sensors.TiltConfiguration
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import kotlin.math.abs

class GameViewModelInput(
    private val appContext: Context,
    private val system: GameSystem,
    private val gameId: Int,
    private val systemCoreConfig: SystemCoreConfig,
    private val inputDeviceManager: InputDeviceManager,
    private val controllerConfigsManager: ControllerConfigsManager,
    private val retroGameView: GameViewModelRetroGameView,
    private val tilt: GameViewModelTilt,
    private val sideEffects: GameViewModelSideEffects,
    private val scope: CoroutineScope,
    private val psxLeftJoystickFlow: Flow<Boolean> = flowOf(false),
) : DefaultLifecycleObserver {
    private data class SingleAxisEvent(
        val axis: Int,
        val action: Int,
        val keyCode: Int,
        val port: Int,
        val forwardToRetroView: Boolean = true,
    )

    private data class MotionEventSnapshot(
        val device: InputDevice?,
        val source: Int,
        val axisValues: Map<Int, Float>,
    ) {
        fun getAxisValue(axis: Int): Float = axisValues[axis] ?: 0f
    }

    private data class PortRawKey(
        val port: Int,
        val rawKeyCode: Int,
    )

    private val controllerConfigsState = MutableStateFlow<Map<Int, ControllerConfig>>(mapOf())
    private val controllersApplied = CompletableDeferred<Unit>()
    private val keyEventsFlow: MutableSharedFlow<KeyEvent> = MutableSharedFlow(extraBufferCapacity = 64)
    private val motionEventsFlow: MutableSharedFlow<MotionEventSnapshot> = MutableSharedFlow(extraBufferCapacity = 64)
    private val inputStateLock = Any()
    private val hardwarePressedKeys = mutableSetOf<PortRawKey>()
    private val motionPressedKeys = mutableSetOf<PortRawKey>()
    private val activeCombosByRawKey = mutableMapOf<PortRawKey, GamepadComboMapping>()
    private val suppressedShortcutKeys = mutableSetOf<PortRawKey>()
    private val motionResetGeneration = MutableStateFlow(0)
    private var activeHoldShortcut: GameShortcut? = null
    private val phoneKeys = if (system.id == SystemID.J2ME) PhoneKeyTranslator() else null
    private val comboExecutor = GamepadComboExecutor(retroGameView, scope, phoneKeys)
    private var isResumed = false

    @Volatile
    private var psxLeftJoystickEnabled: Boolean = false

    @Volatile
    private var enabledDeviceIds: Set<Int>? = null

    @Volatile
    private var activeShortcutKeyCodes: Set<Int> = emptySet()

    @Volatile
    private var activeComboKeysByDescriptor: Map<String, Set<Int>> = emptyMap()

    @Volatile
    private var activeCombosByDescriptor: Map<String, Map<Int, GamepadComboMapping>> = emptyMap()

    @Volatile
    private var currentBindingsProvider: (InputDevice?) -> Map<InputKey, RetroKey> = { emptyMap() }

    fun getAllTiltConfigurations(): List<TiltConfiguration> {
        return controllerConfigsState.value[0]
            ?.tiltConfigurations
            ?: emptyList()
    }

    fun getControllerConfigState(): Flow<Map<Int, ControllerConfig>> {
        return controllerConfigsState
    }

    private fun sendStickMotions(
        event: MotionEventSnapshot,
        port: Int,
    ) {
        if (port < 0) return
        if ((event.source and InputDevice.SOURCE_CLASS_JOYSTICK) == InputDevice.SOURCE_CLASS_JOYSTICK) {
            val mergeDpadAndLeftStick =
                controllerConfigsState.value[port]?.mergeDPADAndLeftStickEvents == true &&
                    !(system.id == SystemID.PSX && port == 0 && psxLeftJoystickEnabled)
            if (mergeDpadAndLeftStick) {
                sendMergedMotionEvents(event, port)
            } else {
                sendSeparateMotionEvents(event, port)
            }
        }
    }

    private fun sendMergedMotionEvents(
        event: MotionEventSnapshot,
        port: Int,
    ) {
        val hatCoords = resolveFilteredHatAxes(event, currentBindingsProvider(event.device))
        val events =
            listOf(
                hatCoords,
                retrieveCoordinates(event, MotionEvent.AXIS_X, MotionEvent.AXIS_Y),
            )

        val xVal = events.maxByOrNull { abs(it.x) }?.x ?: 0f
        val yVal = events.maxByOrNull { abs(it.y) }?.y ?: 0f

        retroGameView.retroGameView?.sendMotionEvent(MOTION_SOURCE_DPAD, xVal, yVal, port)
        retroGameView.retroGameView?.sendMotionEvent(MOTION_SOURCE_ANALOG_LEFT, xVal, yVal, port)

        sendStickMotion(
            event,
            MOTION_SOURCE_ANALOG_RIGHT,
            MotionEvent.AXIS_Z,
            MotionEvent.AXIS_RZ,
            port,
        )
    }

    private fun sendStickMotion(
        event: MotionEventSnapshot,
        source: Int,
        xAxis: Int,
        yAxis: Int,
        port: Int,
    ) {
        val coords = retrieveCoordinates(event, xAxis, yAxis)
        if (source == MOTION_SOURCE_ANALOG_RIGHT) {
            if (phoneKeys != null && !isResumed) return
            val (x, y) = comboExecutor.resolveRightStick(port, coords.x, coords.y)
            comboExecutor.sendRightStick(port, x, y, currentBindingsProvider(event.device))
        } else {
            retroGameView.retroGameView?.sendMotionEvent(source, coords.x, coords.y, port)
        }
    }

    private fun sendSeparateMotionEvents(
        event: MotionEventSnapshot,
        port: Int,
    ) {
        val hatCoords = resolveFilteredHatAxes(event, currentBindingsProvider(event.device))
        retroGameView.retroGameView?.sendMotionEvent(
            MOTION_SOURCE_DPAD,
            hatCoords.x,
            hatCoords.y,
            port,
        )
        sendStickMotion(
            event,
            MOTION_SOURCE_ANALOG_LEFT,
            MotionEvent.AXIS_X,
            MotionEvent.AXIS_Y,
            port,
        )
        sendStickMotion(
            event,
            MOTION_SOURCE_ANALOG_RIGHT,
            MotionEvent.AXIS_Z,
            MotionEvent.AXIS_RZ,
            port,
        )
    }

    private fun resolveFilteredHatAxes(
        event: MotionEventSnapshot,
        bindings: Map<InputKey, RetroKey>,
    ): PointF {
        val rawX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val rawY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        val x =
            when {
                rawX < -AXIS_PRESS_THRESHOLD && isHatDirectionOverridden(bindings, KeyEvent.KEYCODE_DPAD_LEFT) -> 0f
                rawX > AXIS_PRESS_THRESHOLD && isHatDirectionOverridden(bindings, KeyEvent.KEYCODE_DPAD_RIGHT) -> 0f
                else -> rawX
            }
        val y =
            when {
                rawY < -AXIS_PRESS_THRESHOLD && isHatDirectionOverridden(bindings, KeyEvent.KEYCODE_DPAD_UP) -> 0f
                rawY > AXIS_PRESS_THRESHOLD && isHatDirectionOverridden(bindings, KeyEvent.KEYCODE_DPAD_DOWN) -> 0f
                else -> rawY
            }
        return PointF(x, y)
    }

    private fun isHatDirectionOverridden(
        bindings: Map<InputKey, RetroKey>,
        dpadKeyCode: Int,
    ): Boolean {
        val mapped = bindings[InputKey(dpadKeyCode)]?.keyCode
        return mapped != null && mapped != KeyEvent.KEYCODE_UNKNOWN && mapped != dpadKeyCode
    }

    private fun retrieveCoordinates(
        event: MotionEventSnapshot,
        xAxis: Int,
        yAxis: Int,
    ): PointF {
        return PointF(event.getAxisValue(xAxis), event.getAxisValue(yAxis))
    }

    fun sendKeyEvent(
        keyCode: Int,
        event: KeyEvent,
    ): Boolean {
        val device = event.device
        if (device?.isVirtual == true) return false
        val enabledIds = enabledDeviceIds
        val isDeviceEnabled = device == null || enabledIds == null || device.id in enabledIds
        val isBoundShortcutKey =
            isDeviceEnabled && keyCode != KeyEvent.KEYCODE_UNKNOWN && keyCode in activeShortcutKeyCodes
        val isBoundComboKey =
            isDeviceEnabled &&
                device != null &&
                keyCode != KeyEvent.KEYCODE_UNKNOWN &&
                keyCode in activeComboKeysByDescriptor[device.descriptor].orEmpty()
        val isStandardPadKey = isDeviceEnabled && InputKey(keyCode) in device.getInputClass().getInputKeys()
        val isPhoneKey = isDeviceEnabled && phoneKeys != null && keyCode in PhoneKeyTranslator.KEYBOARD_KEYS
        if (isStandardPadKey || isBoundShortcutKey || isBoundComboKey || isPhoneKey) {
            keyEventsFlow.tryEmit(KeyEvent(event))
            return true
        }
        return false
    }

    fun sendMotionEvent(event: MotionEvent): Boolean {
        val device = event.device
        val enabledIds = enabledDeviceIds
        if (device != null && enabledIds != null && device.id !in enabledIds) {
            return false
        }
        if ((event.source and InputDevice.SOURCE_CLASS_JOYSTICK) != InputDevice.SOURCE_CLASS_JOYSTICK) {
            return false
        }
        val snapshot = captureMotionSnapshot(event)
        motionEventsFlow.tryEmit(snapshot)
        return true
    }

    private fun captureMotionSnapshot(event: MotionEvent): MotionEventSnapshot {
        val trackedAxes =
            buildSet {
                add(MotionEvent.AXIS_HAT_X)
                add(MotionEvent.AXIS_HAT_Y)
                add(MotionEvent.AXIS_X)
                add(MotionEvent.AXIS_Y)
                add(MotionEvent.AXIS_Z)
                add(MotionEvent.AXIS_RZ)
                addAll(event.device.getInputClass().getAxesMap().keys)
            }
        val axisValues = trackedAxes.associateWith { axis -> event.getAxisValue(axis) }
        return MotionEventSnapshot(
            device = event.device,
            source = event.source,
            axisValues = axisValues,
        )
    }

    private fun getBindingsObservable(): Flow<(InputDevice?) -> Map<InputKey, RetroKey>> {
        return if (phoneKeys != null) {
            inputDeviceManager.getJavaGameBindingsObservable()
        } else {
            inputDeviceManager.getInputBindingsObservable()
        }
    }

    fun getEnabledInputDevices(): Flow<List<InputDevice>> {
        return inputDeviceManager.getEnabledInputsObservable()
    }

    fun isTouchControllerVisibleNow(): Boolean {
        return inputDeviceManager.isTouchControllerVisibleNow()
    }

    private fun updateControllers(
        controllers: Map<Int, ControllerConfig>,
        connectedDeviceCount: Int,
        psxLeftJoystick: Boolean,
    ) {
        psxLeftJoystickEnabled = psxLeftJoystick
        val coreControllers =
            if (system.id == SystemID.PSX &&
                psxLeftJoystick &&
                controllers[0]?.name == ControllerConfigs.PSX_STANDARD.name
            ) {
                val dualShock =
                    if (systemCoreConfig.coreID == CoreID.SWANSTATION) {
                        ControllerConfigs.SWANSTATION_DUALSHOCK
                    } else {
                        ControllerConfigs.PSX_DUALSHOCK
                    }
                controllers + (0 to dualShock)
            } else {
                controllers
            }
        retroGameView.retroGameView
            ?.getControllers()?.toIndexedMap()
            ?.zipOnKeys(coreControllers, this::findControllerId)
            ?.filterNotNullValues()
            ?.forEach { (port, controllerId) ->
                val resolvedControllerId =
                    if (system.id in setOf(SystemID.SATURN, SystemID.DREAMCAST, SystemID.GAMECUBE, SystemID.WII) &&
                        port > 0 &&
                        connectedDeviceCount <= port
                    ) {
                        0
                    } else {
                        controllerId
                    }
                Timber.i("Controls setting $port to $resolvedControllerId")
                retroGameView.retroGameView?.setControllerType(port, resolvedControllerId)
            }
    }

    private fun findControllerId(
        supported: Array<Controller>,
        controllerConfig: ControllerConfig,
    ): Int? {
        return supported
            .firstOrNull { controller ->
                sequenceOf(
                    controller.id == controllerConfig.libretroId,
                    controller.description == controllerConfig.libretroDescriptor,
                ).any { it }
            }?.id
    }

    override fun onCreate(owner: LifecycleOwner) {
        super.onCreate(owner)

        owner.launchOnState(Lifecycle.State.CREATED) {
            getEnabledInputDevices().safeCollect { devices ->
                enabledDeviceIds = devices.map { it.id }.toSet()
            }
        }

        owner.launchOnState(Lifecycle.State.CREATED) {
            inputDeviceManager.getGameShortcutsObservable().safeCollect { allShortcuts ->
                activeShortcutKeyCodes =
                    allShortcuts.values
                        .flatten()
                        .flatMap { it.keys }
                        .toSet()
            }
        }

        owner.launchOnState(Lifecycle.State.CREATED) {
            getBindingsObservable().safeCollect { provider ->
                currentBindingsProvider = provider
            }
        }

        owner.launchOnState(Lifecycle.State.CREATED) {
            combine(
                inputDeviceManager.getGamePadsPortMapperObservable(),
                inputDeviceManager.getComboMappingsObservable(),
                ::Pair,
            ).safeCollect { (portMapper, combosByDevice) ->
                val keysByDesc = mutableMapOf<String, Set<Int>>()
                val combosByDesc = mutableMapOf<String, Map<Int, GamepadComboMapping>>()
                val combosByPort = mutableMapOf<Int, Map<String, GamepadComboMapping>>()
                combosByDevice.forEach { (device, combos) ->
                    val boundCombos = combos.filter { it.isBound }
                    if (boundCombos.isNotEmpty()) {
                        keysByDesc[device.descriptor] = boundCombos.mapTo(mutableSetOf()) { it.inputKeyCode }
                        combosByDesc[device.descriptor] = boundCombos.associateBy { it.inputKeyCode }
                        portMapper(device)?.let { port ->
                            combosByPort[port] = boundCombos.associateBy { it.id }
                        }
                    }
                }
                activeComboKeysByDescriptor = keysByDesc
                activeCombosByDescriptor = combosByDesc
                comboExecutor.syncMappings(combosByPort)
            }
        }

        owner.launchOnState(Lifecycle.State.CREATED) {
            initializeControllerConfigsFlow()
        }

        owner.launchOnState(Lifecycle.State.CREATED) {
            initializeGamePadShortcutsFlow()
        }

        owner.launchOnState(Lifecycle.State.CREATED) {
            initializeGamePadKeysFlow()
        }

        owner.launchOnState(Lifecycle.State.CREATED) {
            initializeVirtualGamePadMotionsFlow()
        }

        owner.launchOnState(Lifecycle.State.CREATED) {
            initializeGamePadMotionsFlow()
        }

        owner.launchOnState(Lifecycle.State.RESUMED) {
            initializeControllersConfigFlow()
        }
    }

    override fun onResume(owner: LifecycleOwner) {
        super.onResume(owner)
        isResumed = true
    }

    override fun onPause(owner: LifecycleOwner) {
        super.onPause(owner)
        isResumed = false
        clearAllPressedKeys()
    }

    fun clearAllPressedKeys() {
        val shouldReleaseRewind: Boolean
        synchronized(inputStateLock) {
            hardwarePressedKeys.clear()
            motionPressedKeys.clear()
            suppressedShortcutKeys.clear()
            activeCombosByRawKey.clear()
            shouldReleaseRewind = activeHoldShortcut?.type == GameShortcutType.REWIND
            activeHoldShortcut = null
        }
        comboExecutor.releaseAll()
        motionResetGeneration.value += 1
        if (shouldReleaseRewind) {
            sideEffects.sendRewindInput(false)
        }
    }

    private fun triggerShortcut(type: GameShortcutType) {
        when (type) {
            GameShortcutType.MENU -> sideEffects.showMenu(tilt, this)
            GameShortcutType.QUICK_LOAD -> sideEffects.loadQuickSave()
            GameShortcutType.QUICK_SAVE -> sideEffects.saveQuickSave()
            GameShortcutType.TOGGLE_FAST_FORWARD -> sideEffects.toggleFastForward()
            GameShortcutType.REWIND -> sideEffects.sendRewindInput(true)
            GameShortcutType.QUIT -> sideEffects.requestQuit(exitApp = false)
            GameShortcutType.EXIT_APP -> sideEffects.requestQuit(exitApp = true)
            GameShortcutType.RESET -> sideEffects.requestReset()
            GameShortcutType.CAPTURE_SCREENSHOT -> sideEffects.captureScreenshot()
            GameShortcutType.TOGGLE_AUDIO_MUTE -> sideEffects.toggleAudioMute()
        }
    }

    private fun dispatchPhysicalInput(
        port: Int,
        rawKeyCode: Int,
        boundKeyCode: Int,
        action: Int,
        isMotionSource: Boolean,
        forwardToRetroView: Boolean,
        device: InputDevice?,
        shortcuts: Map<InputDevice, List<GameShortcut>>,
    ) {
        var shortcutToTrigger: GameShortcut? = null
        var releaseRewindShortcut = false
        var showMenu = false
        var comboToDispatch: GamepadComboMapping? = null
        var comboDown = false
        var normalKeyToDispatch: Pair<Int, Boolean>? = null
        val combosToUndo = mutableListOf<GamepadComboMapping>()

        val portRawKey = PortRawKey(port, rawKeyCode)

        synchronized(inputStateLock) {
            val sourceSet = if (isMotionSource) motionPressedKeys else hardwarePressedKeys
            val otherSet = if (isMotionSource) hardwarePressedKeys else motionPressedKeys
            val wasActive = portRawKey in hardwarePressedKeys || portRawKey in motionPressedKeys

            if (action == KeyEvent.ACTION_DOWN) {
                sourceSet.add(portRawKey)
                if (!wasActive) {
                    if (port == 0 && boundKeyCode == KeyEvent.KEYCODE_BUTTON_MODE) {
                        showMenu = true
                    } else {
                        if (port == 0) {
                            val combinedPressed =
                                (hardwarePressedKeys + motionPressedKeys)
                                    .filter { it.port == 0 }
                                    .mapTo(mutableSetOf()) { it.rawKeyCode }
                            val candidateShortcuts =
                                shortcuts.entries
                                    .firstOrNull { it.key.id == device?.id }
                                    ?.value
                                    ?: shortcuts.values.flatten()
                            shortcutToTrigger =
                                candidateShortcuts
                                    .filter { shortcut ->
                                        shortcut.keys.isNotEmpty() &&
                                            rawKeyCode in shortcut.keys &&
                                            combinedPressed.containsAll(shortcut.keys)
                                    }
                                    .maxByOrNull { it.keys.size }
                            if (shortcutToTrigger?.type == GameShortcutType.REWIND) {
                                activeHoldShortcut = shortcutToTrigger
                            }
                            if (shortcutToTrigger != null) {
                                suppressedShortcutKeys.add(portRawKey)
                                shortcutToTrigger?.keys?.forEach { key ->
                                    activeCombosByRawKey.remove(PortRawKey(port, key))?.let(combosToUndo::add)
                                }
                            }
                        }

                        if (shortcutToTrigger == null) {
                            val descriptor = device?.descriptor
                            val matchedCombo =
                                if (descriptor != null) {
                                    activeCombosByDescriptor[descriptor]?.get(rawKeyCode)
                                } else {
                                    null
                                }
                            if (forwardToRetroView && matchedCombo != null && matchedCombo.isBound) {
                                activeCombosByRawKey[portRawKey] = matchedCombo
                                comboToDispatch = matchedCombo
                                comboDown = true
                            } else if (forwardToRetroView) {
                                normalKeyToDispatch = boundKeyCode to true
                            }
                        }
                    }
                }
            } else if (action == KeyEvent.ACTION_UP) {
                sourceSet.remove(portRawKey)
                val stillActive = portRawKey in otherSet
                if (!stillActive) {
                    val heldRewind = activeHoldShortcut
                    if (port == 0 && heldRewind != null && rawKeyCode in heldRewind.keys) {
                        activeHoldShortcut = null
                        releaseRewindShortcut = true
                    }
                    val wasSuppressedShortcut = suppressedShortcutKeys.remove(portRawKey)
                    val activeCombo = activeCombosByRawKey.remove(portRawKey)
                    if (activeCombo != null) {
                        comboToDispatch = activeCombo
                        comboDown = false
                    } else if (
                        forwardToRetroView &&
                        !wasSuppressedShortcut &&
                        (port != 0 || boundKeyCode != KeyEvent.KEYCODE_BUTTON_MODE)
                    ) {
                        normalKeyToDispatch = boundKeyCode to false
                    }
                }
            }
        }

        if (showMenu) {
            clearAllPressedKeys()
            sideEffects.showMenu(tilt, this)
            return
        }
        if (releaseRewindShortcut) {
            sideEffects.sendRewindInput(false)
            return
        }
        if (shortcutToTrigger != null) {
            combosToUndo.forEach { combo -> comboExecutor.undoComboPress(port, combo) }
            if (shortcutToTrigger?.type == GameShortcutType.MENU) {
                clearAllPressedKeys()
            }
            triggerShortcut(shortcutToTrigger!!.type)
            return
        }
        comboToDispatch?.let { combo ->
            comboExecutor.onComboPhysicalEdge(port, combo, comboDown)
            return
        }
        normalKeyToDispatch?.let { (resolvedKey, isDown) ->
            comboExecutor.onNormalKey(port, rawKeyCode, resolvedKey, isDown)
        }
    }

    private suspend fun initializeControllerConfigsFlow() {
        retroGameView.waitGLEvent<GLRetroView.GLRetroEvents.FrameRendered>()
        combine(
            controllerConfigsState,
            getEnabledInputDevices()
                .map { devices -> devices.map { it.id to it.descriptor } }
                .distinctUntilChanged(),
            psxLeftJoystickFlow.distinctUntilChanged(),
            ::Triple,
        ).safeCollect { (controllers, deviceKeys, psxLeftJoystick) ->
            updateControllers(controllers, deviceKeys.size, psxLeftJoystick)
            if (controllers.isNotEmpty()) {
                controllersApplied.complete(Unit)
            }
        }
    }

    suspend fun waitForControllers() {
        withTimeoutOrNull(CONTROLLERS_TIMEOUT_MS) { controllersApplied.await() }
    }

    private suspend fun initializeGamePadShortcutsFlow() {
        inputDeviceManager.getGameShortcutsObservable()
            .distinctUntilChanged()
            .safeCollect { allShortcuts ->
                allShortcuts.values
                    .firstNotNullOfOrNull { shortcuts ->
                        shortcuts.firstOrNull { it.type == GameShortcutType.MENU && it.keys.isNotEmpty() }
                    }
                    ?.let {
                        val message =
                            appContext.resources.getString(
                                R.string.game_toast_settings_button_using_gamepad,
                                it.name,
                            )
                        sideEffects.showToast(message)
                    }
            }
    }

    private suspend fun initializeGamePadKeysFlow() {
        val filteredKeyEvents =
            keyEventsFlow
                .filterNotNull()
                .filter { it.repeatCount == 0 }
                .map { Triple(it.device, it.action, it.keyCode) }

        val combinedObservable =
            combine(
                inputDeviceManager.getGameShortcutsObservable(),
                inputDeviceManager.getGamePadsPortMapperObservable(),
                getBindingsObservable(),
                filteredKeyEvents,
                ::NTuple4,
            )

        combinedObservable
            .onStart { clearAllPressedKeys() }
            .onCompletion { clearAllPressedKeys() }
            .safeCollect { (shortcuts, ports, bindings, event) ->
                val (device, action, keyCode) = event
                val port = ports(device)
                val bindKeyCode =
                    bindings(device)[InputKey(keyCode)]?.keyCode
                        ?.takeUnless { it == KeyEvent.KEYCODE_UNKNOWN }
                        ?: keyCode

                val resolvedPort =
                    when {
                        port != null -> port
                        keyCode in activeShortcutKeyCodes -> 0
                        else -> return@safeCollect
                    }

                dispatchPhysicalInput(
                    port = resolvedPort,
                    rawKeyCode = keyCode,
                    boundKeyCode = bindKeyCode,
                    action = action,
                    isMotionSource = false,
                    forwardToRetroView = port != null,
                    device = device,
                    shortcuts = shortcuts,
                )
            }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun initializeVirtualGamePadMotionsFlow() {
        val events =
            combine(
                inputDeviceManager.getGamePadsPortMapperObservable(),
                getBindingsObservable(),
                inputDeviceManager.getGameShortcutsObservable(),
                motionEventsFlow,
                ::NTuple4,
            )

        motionResetGeneration
            .flatMapLatest {
                events
                    .mapNotNull { (ports, bindings, shortcuts, event) ->
                        ports(event.device)?.let { NTuple4(it, bindings(event.device), shortcuts, event) }
                    }
                    .scan(emptyMap<Int, Set<SingleAxisEvent>>()) { prevByPort, (port, deviceBindings, shortcuts, event) ->
                        val prevForPort = prevByPort[port].orEmpty()
                        val triggerStates =
                            event.device.getInputClass().getAxesMap().entries
                                .groupBy({ it.value }, { it.key })
                                .map { (rawKeyCode, axes) ->
                                    val pressed =
                                        if (rawKeyCode == KeyEvent.KEYCODE_BUTTON_L2 ||
                                            rawKeyCode == KeyEvent.KEYCODE_BUTTON_R2
                                        ) {
                                            val wasPressed =
                                                prevForPort.any {
                                                    it.axis == rawKeyCode && it.action == KeyEvent.ACTION_DOWN
                                                }
                                            if (wasPressed) {
                                                axes.any { event.getAxisValue(it) >= TRIGGER_RELEASE_THRESHOLD }
                                            } else {
                                                axes.any { event.getAxisValue(it) > TRIGGER_PRESS_THRESHOLD }
                                            }
                                        } else {
                                            axes.any { event.getAxisValue(it) > AXIS_PRESS_THRESHOLD }
                                        }
                                    val action = if (pressed) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP
                                    val boundKeyCode =
                                        deviceBindings[InputKey(rawKeyCode)]?.keyCode
                                            ?.takeUnless { it == KeyEvent.KEYCODE_UNKNOWN }
                                            ?: rawKeyCode
                                    SingleAxisEvent(rawKeyCode, action, boundKeyCode, port)
                                }

                        val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
                        val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
                        val hatStates =
                            listOf(
                                KeyEvent.KEYCODE_DPAD_LEFT to (hatX < -AXIS_PRESS_THRESHOLD),
                                KeyEvent.KEYCODE_DPAD_RIGHT to (hatX > AXIS_PRESS_THRESHOLD),
                                KeyEvent.KEYCODE_DPAD_UP to (hatY < -AXIS_PRESS_THRESHOLD),
                                KeyEvent.KEYCODE_DPAD_DOWN to (hatY > AXIS_PRESS_THRESHOLD),
                            ).mapNotNull { (dpadKey, isPressed) ->
                                val action = if (isPressed) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP
                                val bound = deviceBindings[InputKey(dpadKey)]?.keyCode
                                val isOverridden =
                                    bound != null && bound != KeyEvent.KEYCODE_UNKNOWN && bound != dpadKey
                                when {
                                    isOverridden ->
                                        SingleAxisEvent(dpadKey, action, bound!!, port, forwardToRetroView = true)
                                    port == 0 ->
                                        SingleAxisEvent(dpadKey, action, dpadKey, port, forwardToRetroView = false)
                                    else -> null
                                }
                            }

                        val currentEvents = (triggerStates + hatStates).toSet()
                        currentEvents.minus(prevForPort).forEach {
                            dispatchPhysicalInput(
                                port = it.port,
                                rawKeyCode = it.axis,
                                boundKeyCode = it.keyCode,
                                action = it.action,
                                isMotionSource = true,
                                forwardToRetroView = it.forwardToRetroView,
                                device = event.device,
                                shortcuts = shortcuts,
                            )
                        }
                        prevByPort + (port to currentEvents)
                    }
            }
            .safeCollect { }
    }

    private suspend fun initializeGamePadMotionsFlow() {
        val events =
            combine(
                inputDeviceManager.getGamePadsPortMapperObservable(),
                motionEventsFlow,
                ::NTuple2,
            )

        events
            .safeCollect { (ports, event) ->
                ports(event.device)?.let {
                    sendStickMotions(event, it)
                }
            }
    }

    private suspend fun initializeControllersConfigFlow() {
        try {
            retroGameView.waitRetroGameViewInitialized()
            val controllers = controllerConfigsManager.getControllerConfigs(system.id, systemCoreConfig, gameId)
            controllerConfigsState.value = controllers
        } catch (e: Exception) {
            Timber.e(e)
        }
    }

    companion object {
        private const val CONTROLLERS_TIMEOUT_MS = 3000L
        private const val TRIGGER_PRESS_THRESHOLD = 0.25f
        private const val TRIGGER_RELEASE_THRESHOLD = 0.15f
    }
}
