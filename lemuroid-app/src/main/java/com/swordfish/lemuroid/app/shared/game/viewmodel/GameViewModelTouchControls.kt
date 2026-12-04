package com.swordfish.lemuroid.app.shared.game.viewmodel

import android.view.KeyEvent
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.unit.Density
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.swordfish.lemuroid.app.mobile.feature.settings.SettingsManager
import com.swordfish.lemuroid.app.shared.settings.HapticFeedbackMode
import com.swordfish.lemuroid.common.coroutines.launchOnState
import com.swordfish.lemuroid.common.coroutines.safeCollect
import com.swordfish.lemuroid.lib.controller.ControllerConfig
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.GLRetroView.Companion.MOTION_SOURCE_ANALOG_LEFT
import com.swordfish.libretrodroid.GLRetroView.Companion.MOTION_SOURCE_ANALOG_RIGHT
import com.swordfish.libretrodroid.GLRetroView.Companion.MOTION_SOURCE_DPAD
import com.swordfish.touchinput.radial.HudVisualStyle
import com.swordfish.touchinput.radial.layouts.shared.ComposeTouchLayouts
import com.swordfish.touchinput.radial.layouts.shared.VirtualDirectionPadTracker
import com.swordfish.touchinput.radial.settings.TouchControllerID
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import gg.padkit.inputevents.InputEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class GameViewModelTouchControls(
    private val settingsManager: SettingsManager,
    private val touchControllerSettingsManager: TouchControllerSettingsManager,
    private val retroGameView: GameViewModelRetroGameView,
    private val inputs: GameViewModelInput,
    private val tilt: GameViewModelTilt,
    private val sideEffects: GameViewModelSideEffects,
    private val scope: CoroutineScope,
    private val isRewindToggleMode: () -> Boolean = { false },
) : DefaultLifecycleObserver {
    private val touchControlId = MutableStateFlow(TouchControllerID.GB)
    private val screenOrientation = MutableStateFlow(TouchControllerSettingsManager.Orientation.PORTRAIT)
    private val menuPressed = MutableStateFlow(false)
    private val showEditControls = MutableStateFlow(false)
    private val showAdvancedHudEditor = MutableStateFlow(false)
    private val keypadVisible = MutableStateFlow(false)
    private val hapticFeedbackMode = MutableStateFlow(HapticFeedbackMode.NONE)
    private val virtualDirectionTracker = VirtualDirectionPadTracker()
    private var colecoKey9Pressed = false
    private var colecoKey0Pressed = false
    private val activeAnalogNumpadKeys = mutableMapOf<Int, Int>()

    private var loadingMenuJob: Job? = null

    override fun onCreate(owner: LifecycleOwner) {
        owner.launchOnState(Lifecycle.State.CREATED) {
            getTouchControllerConfig().safeCollect {
                touchControlId.value = it.touchControllerID
            }
        }
        owner.launchOnState(Lifecycle.State.CREATED) {
            withContext(Dispatchers.IO) {
                hapticFeedbackMode.value = HapticFeedbackMode.parse(settingsManager.hapticFeedbackMode())
            }
        }
    }

    fun getTouchControlsSettings(
        density: Density,
        insets: WindowInsets,
    ): Flow<TouchControllerSettingsManager.Settings?> {
        return combine(
            touchControlId,
            screenOrientation,
        ) { touchControlId, orientation -> touchControlId to orientation }
            .flatMapLatest { (touchControlId, orientation) ->
                touchControllerSettingsManager.observeSettings(touchControlId, orientation, density, insets)
            }
    }

    fun getTouchHapticFeedbackMode(): Flow<HapticFeedbackMode> {
        return hapticFeedbackMode
    }

    fun getGlobalTouchHudStyleFlow(): Flow<HudVisualStyle> {
        return settingsManager.touchHudStyleFlow()
    }

    fun updateGlobalTouchHudStyle(style: HudVisualStyle) {
        settingsManager.setTouchHudStyle(style)
    }

    fun updateTouchControllerSettings(touchControllerSettings: TouchControllerSettingsManager.Settings) {
        val controller = touchControlId.value
        val orientation = screenOrientation.value
        touchControllerSettingsManager.updateCachedSettings(controller, orientation, touchControllerSettings)
        scope.launch {
            touchControllerSettingsManager.storeSettings(
                controller,
                orientation,
                touchControllerSettings,
            )
        }
    }

    fun resetTouchControls() {
        val controller = touchControlId.value
        val orientation = screenOrientation.value
        touchControllerSettingsManager.updateCachedSettings(controller, orientation, null)
        scope.launch {
            touchControllerSettingsManager.resetSettings(
                controller,
                orientation,
            )
        }
    }

    fun updateScreenOrientation(orientation: TouchControllerSettingsManager.Orientation) {
        screenOrientation.value = orientation
    }

    fun isTouchControllerVisible(): Flow<Boolean> {
        return inputs.getEnabledInputDevices()
            .map { it.isEmpty() }
    }

    fun getTouchControllerConfig(): Flow<ControllerConfig> {
        return inputs.getControllerConfigState()
            .map { it[0] }
            .filterNotNull()
            .distinctUntilChanged()
    }

    fun handleVirtualInputEvent(events: List<InputEvent>) {
        val menuEvent = events.firstOrNull { it is InputEvent.Button && it.id == KeyEvent.KEYCODE_BUTTON_MODE }
        if (menuEvent != null) {
            onMenuPressed((menuEvent as InputEvent.Button).pressed)
        }

        val ffEvent = events.firstOrNull { it is InputEvent.Button && it.id == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD }
        if (ffEvent != null) {
            onFastForwardPressed((ffEvent as InputEvent.Button).pressed)
        }

        val rewindEvent = events.firstOrNull { it is InputEvent.Button && it.id == KeyEvent.KEYCODE_MEDIA_REWIND }
        if (rewindEvent != null) {
            onRewindPressed((rewindEvent as InputEvent.Button).pressed)
        }

        val screenshotEvent =
            events.firstOrNull {
                it is InputEvent.Button && it.id == ComposeTouchLayouts.VIRTUAL_KEY_SCREENSHOT
            }
        if (screenshotEvent != null) {
            onScreenshotPressed((screenshotEvent as InputEvent.Button).pressed)
        }

        events.forEach { event ->
            when (event) {
                is InputEvent.Button -> {
                    handleVirtualInputButton(event)
                }

                is InputEvent.DiscreteDirection -> {
                    handleVirtualInputDirection(event.id, event.direction.x, -event.direction.y)
                }

                is InputEvent.ContinuousDirection -> {
                    handleVirtualInputDirection(event.id, event.direction.x, -event.direction.y)
                }
            }
        }
    }

    private fun onMenuPressed(pressed: Boolean) {
        menuPressed.value = pressed

        if (pressed) {
            loadingMenuJob?.cancel()
            loadingMenuJob =
                scope.launch {
                    delay(MENU_LOADING_ANIMATION_MILLIS.toLong())
                    sideEffects.showMenu(tilt, inputs)
                }
        } else {
            loadingMenuJob?.cancel()
            loadingMenuJob = null
        }
    }

    private var fastForwardJob: Job? = null
    private var fastForwardLongPressTriggered = false
    private var rewindLongPressJob: Job? = null
    private var rewindLongPressTriggered = false

    private fun onFastForwardPressed(pressed: Boolean) {
        if (pressed) {
            fastForwardLongPressTriggered = false
            fastForwardJob?.cancel()
            fastForwardJob =
                scope.launch {
                    delay(MENU_LOADING_ANIMATION_MILLIS.toLong())
                    fastForwardLongPressTriggered = true
                    sideEffects.showFastForwardSpeedDialog()
                }
        } else {
            fastForwardJob?.cancel()
            fastForwardJob = null
            if (!fastForwardLongPressTriggered) {
                sideEffects.toggleFastForward()
            }
        }
    }

    private fun onRewindPressed(pressed: Boolean) {
        if (!isRewindToggleMode()) {
            rewindLongPressJob?.cancel()
            rewindLongPressJob = null
            rewindLongPressTriggered = false
            sideEffects.sendRewindInput(pressed)
            return
        }

        if (pressed) {
            rewindLongPressTriggered = false
            rewindLongPressJob?.cancel()
            rewindLongPressJob =
                scope.launch {
                    delay(MENU_LOADING_ANIMATION_MILLIS.toLong())
                    rewindLongPressTriggered = true
                    sideEffects.showRewindSpeedDialog()
                }
        } else {
            rewindLongPressJob?.cancel()
            rewindLongPressJob = null
            if (!rewindLongPressTriggered) {
                sideEffects.sendRewindInput(true)
            }
        }
    }

    private fun onScreenshotPressed(pressed: Boolean) {
        if (pressed) {
            sideEffects.captureScreenshot()
        }
    }

    fun isMenuPressed(): Flow<Boolean> {
        return menuPressed
    }

    fun isEditControlsShown(): Flow<Boolean> {
        return showEditControls
    }

    fun showEditControls(show: Boolean) {
        showEditControls.value = show
    }

    fun isAdvancedHudEditorShown(): Flow<Boolean> {
        return showAdvancedHudEditor
    }

    fun isKeypadVisible(): Flow<Boolean> {
        return keypadVisible
    }

    fun showAdvancedHudEditor(show: Boolean) {
        if (show) {
            showEditControls.value = false
            keypadVisible.value = false
            resetVirtualDirections()
        }
        showAdvancedHudEditor.value = show
    }

    override fun onPause(owner: LifecycleOwner) {
        resetVirtualDirections()
    }

    private var rewindVirtualPressed = false

    private fun resetVirtualDirections() {
        fastForwardJob?.cancel()
        fastForwardJob = null
        fastForwardLongPressTriggered = false
        rewindLongPressJob?.cancel()
        rewindLongPressJob = null
        rewindLongPressTriggered = false
        if (rewindVirtualPressed) {
            rewindVirtualPressed = false
            sideEffects.sendRewindInput(false)
        }
        virtualDirectionTracker.resetAll().forEach { update ->
            handleVirtualInputDirection(update.motionSource, update.xAxis, update.yAxis)
        }
        if (colecoKey9Pressed || colecoKey0Pressed) {
            colecoKey9Pressed = false
            colecoKey0Pressed = false
            retroGameView.retroGameView?.sendMotionEvent(MOTION_SOURCE_ANALOG_LEFT, 0f, 0f)
        }
        if (activeAnalogNumpadKeys.isNotEmpty()) {
            val activeSources = activeAnalogNumpadKeys.keys.toList()
            activeAnalogNumpadKeys.clear()
            activeSources.forEach { source ->
                retroGameView.retroGameView?.sendMotionEvent(source, 0f, 0f)
            }
        }
    }

    private fun updateColecoAnalogKeypad() {
        retroGameView.retroGameView?.sendMotionEvent(
            MOTION_SOURCE_ANALOG_LEFT,
            if (colecoKey0Pressed) 1f else 0f,
            if (colecoKey9Pressed) 1f else 0f,
        )
    }

    private fun handleVirtualInputButton(event: InputEvent.Button) {
        when (event.id) {
            ComposeTouchLayouts.VIRTUAL_KEY_SCREENSHOT -> return
            KeyEvent.KEYCODE_MEDIA_REWIND -> {
                rewindVirtualPressed = event.pressed
                return
            }
            ComposeTouchLayouts.VIRTUAL_KEY_COLECO_KEYPAD_TOGGLE,
            ComposeTouchLayouts.VIRTUAL_KEY_ATARI5200_KEYPAD_TOGGLE,
            ComposeTouchLayouts.VIRTUAL_KEY_JAGUAR_KEYPAD_TOGGLE,
            -> {
                if (event.pressed) {
                    keypadVisible.value = !keypadVisible.value
                }
                return
            }
            ComposeTouchLayouts.VIRTUAL_KEY_COLECO_9 -> {
                colecoKey9Pressed = event.pressed
                updateColecoAnalogKeypad()
                return
            }
            ComposeTouchLayouts.VIRTUAL_KEY_COLECO_0 -> {
                colecoKey0Pressed = event.pressed
                updateColecoAnalogKeypad()
                return
            }
        }
        ANALOG_KEYPAD_BINDINGS[event.id]?.let { binding ->
            if (event.pressed) {
                activeAnalogNumpadKeys[binding.motionSource] = event.id
                retroGameView.retroGameView?.sendMotionEvent(binding.motionSource, binding.xAxis, binding.yAxis)
            } else if (activeAnalogNumpadKeys[binding.motionSource] == event.id) {
                activeAnalogNumpadKeys.remove(binding.motionSource)
                retroGameView.retroGameView?.sendMotionEvent(binding.motionSource, 0f, 0f)
            }
            return
        }
        val directionUpdate = virtualDirectionTracker.onKeyEvent(event.id, event.pressed)
        if (directionUpdate != null) {
            handleVirtualInputDirection(
                directionUpdate.motionSource,
                directionUpdate.xAxis,
                directionUpdate.yAxis,
            )
            return
        }
        val action = if (event.pressed) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP
        retroGameView.retroGameView?.sendKeyEvent(action, event.id)
    }

    private fun handleVirtualInputDirection(
        id: Int,
        xAxis: Float,
        yAxis: Float,
    ) {
        when (id) {
            ComposeTouchLayouts.MOTION_SOURCE_DPAD -> {
                retroGameView.retroGameView?.sendMotionEvent(GLRetroView.MOTION_SOURCE_DPAD, xAxis, yAxis)
            }

            ComposeTouchLayouts.MOTION_SOURCE_LEFT_STICK -> {
                retroGameView.retroGameView?.sendMotionEvent(
                    MOTION_SOURCE_ANALOG_LEFT,
                    xAxis,
                    yAxis,
                )
            }

            ComposeTouchLayouts.MOTION_SOURCE_RIGHT_STICK -> {
                retroGameView.retroGameView?.sendMotionEvent(
                    MOTION_SOURCE_ANALOG_RIGHT,
                    xAxis,
                    yAxis,
                )
            }

            ComposeTouchLayouts.MOTION_SOURCE_DPAD_AND_LEFT_STICK -> {
                retroGameView.retroGameView?.sendMotionEvent(
                    MOTION_SOURCE_ANALOG_LEFT,
                    xAxis,
                    yAxis,
                )
                retroGameView.retroGameView?.sendMotionEvent(MOTION_SOURCE_DPAD, xAxis, yAxis)
            }

            ComposeTouchLayouts.MOTION_SOURCE_RIGHT_DPAD -> {
                retroGameView.retroGameView?.sendMotionEvent(
                    MOTION_SOURCE_ANALOG_RIGHT,
                    xAxis,
                    yAxis,
                )
            }
        }
    }

    private data class AnalogKeypadBinding(
        val motionSource: Int,
        val xAxis: Float,
        val yAxis: Float,
    )

    companion object {
        const val MENU_LOADING_ANIMATION_MILLIS = 500
        private val ANALOG_KEYPAD_BINDINGS =
            mapOf(
                ComposeTouchLayouts.VIRTUAL_KEY_ATARI5200_2 to AnalogKeypadBinding(MOTION_SOURCE_ANALOG_RIGHT, 0f, -1f),
                ComposeTouchLayouts.VIRTUAL_KEY_ATARI5200_4 to AnalogKeypadBinding(MOTION_SOURCE_ANALOG_RIGHT, -1f, 0f),
                ComposeTouchLayouts.VIRTUAL_KEY_ATARI5200_6 to AnalogKeypadBinding(MOTION_SOURCE_ANALOG_RIGHT, 1f, 0f),
                ComposeTouchLayouts.VIRTUAL_KEY_ATARI5200_8 to AnalogKeypadBinding(MOTION_SOURCE_ANALOG_RIGHT, 0f, 1f),
                ComposeTouchLayouts.VIRTUAL_KEY_ATARI5200_9 to AnalogKeypadBinding(MOTION_SOURCE_ANALOG_RIGHT, 1f, 1f),
                ComposeTouchLayouts.VIRTUAL_KEY_JAGUAR_7 to AnalogKeypadBinding(MOTION_SOURCE_ANALOG_LEFT, 0f, -1f),
                ComposeTouchLayouts.VIRTUAL_KEY_JAGUAR_8 to AnalogKeypadBinding(MOTION_SOURCE_ANALOG_LEFT, 0f, 1f),
                ComposeTouchLayouts.VIRTUAL_KEY_JAGUAR_9 to AnalogKeypadBinding(MOTION_SOURCE_ANALOG_LEFT, -1f, 0f),
                ComposeTouchLayouts.VIRTUAL_KEY_JAGUAR_STAR to AnalogKeypadBinding(MOTION_SOURCE_ANALOG_LEFT, 1f, 0f),
                ComposeTouchLayouts.VIRTUAL_KEY_JAGUAR_HASH to AnalogKeypadBinding(MOTION_SOURCE_ANALOG_RIGHT, 0f, -1f),
            )
    }
}
