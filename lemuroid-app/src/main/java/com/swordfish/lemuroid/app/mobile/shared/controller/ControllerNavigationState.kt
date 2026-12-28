package com.swordfish.lemuroid.app.mobile.shared.controller

import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.lib.library.db.entity.Game
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sign

object ControllerInputMath {
    const val DEFAULT_STICK_DEADZONE = 0.15f
    const val STICK_EXPONENT = 1.6f
    const val TRIGGER_PRESS_THRESHOLD = 0.55f
    const val TRIGGER_RELEASE_THRESHOLD = 0.30f
    const val TRIGGER_DEDUPE_WINDOW_MS = 60L
    const val NAV_AXIS_PRESS_THRESHOLD = 0.55f
    const val NAV_AXIS_RELEASE_THRESHOLD = 0.35f
    const val NAV_AXIS_SWITCH_RATIO = 1.35f
    const val NAV_RETRIGGER_COOLDOWN_MS = 80L
    const val DPAD_HAT_DEDUPE_WINDOW_MS = 60L

    fun resolveLeftStickNavDirection(
        event: MotionEvent,
        currentDirectionKey: Int,
    ): Int {
        val device = event.device
        val xRange = device?.getMotionRange(MotionEvent.AXIS_X, event.source)
        val yRange = device?.getMotionRange(MotionEvent.AXIS_Y, event.source)
        return resolveLeftStickNavDirection(
            x = event.getAxisValue(MotionEvent.AXIS_X),
            y = event.getAxisValue(MotionEvent.AXIS_Y),
            flatX = xRange?.flat ?: 0f,
            flatY = yRange?.flat ?: 0f,
            currentDirectionKey = currentDirectionKey,
        )
    }

    fun resolveLeftStickNavDirection(
        x: Float,
        y: Float,
        flatX: Float = 0f,
        flatY: Float = 0f,
        currentDirectionKey: Int = 0,
    ): Int {
        val deadzoneX = max(NAV_AXIS_PRESS_THRESHOLD, flatX)
        val deadzoneY = max(NAV_AXIS_PRESS_THRESHOLD, flatY)
        val releaseX = max(NAV_AXIS_RELEASE_THRESHOLD, flatX)
        val releaseY = max(NAV_AXIS_RELEASE_THRESHOLD, flatY)
        val absX = abs(x)
        val absY = abs(y)

        if (currentDirectionKey != 0) {
            val activeStillAboveRelease =
                when (currentDirectionKey) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> x <= -releaseX
                    KeyEvent.KEYCODE_DPAD_RIGHT -> x >= releaseX
                    KeyEvent.KEYCODE_DPAD_UP -> y <= -releaseY
                    KeyEvent.KEYCODE_DPAD_DOWN -> y >= releaseY
                    else -> false
                }
            if (activeStillAboveRelease) {
                val switchToPerpendicular =
                    when (currentDirectionKey) {
                        KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT ->
                            absY >= deadzoneY && absY >= absX * NAV_AXIS_SWITCH_RATIO
                        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN ->
                            absX >= deadzoneX && absX >= absY * NAV_AXIS_SWITCH_RATIO
                        else -> false
                    }
                if (!switchToPerpendicular) {
                    return currentDirectionKey
                }
            }
        }

        return when {
            absX >= deadzoneX && absX >= absY ->
                if (x < 0f) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
            absY >= deadzoneY && absY > absX ->
                if (y < 0f) KeyEvent.KEYCODE_DPAD_UP else KeyEvent.KEYCODE_DPAD_DOWN
            else -> 0
        }
    }

    fun resolveHatNavDirection(event: MotionEvent): Int {
        val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        val absX = abs(hatX)
        val absY = abs(hatY)
        return when {
            absX >= NAV_AXIS_PRESS_THRESHOLD && absX >= absY ->
                if (hatX < 0f) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
            absY >= NAV_AXIS_PRESS_THRESHOLD && absY > absX ->
                if (hatY < 0f) KeyEvent.KEYCODE_DPAD_UP else KeyEvent.KEYCODE_DPAD_DOWN
            else -> 0
        }
    }

    fun computeRightStickNormalizedVelocity(
        rawAxisY: Float,
        flat: Float = 0f,
    ): Float {
        val effectiveDeadzone = max(DEFAULT_STICK_DEADZONE, flat).coerceIn(0.05f, 0.5f)
        val magnitude = abs(rawAxisY)
        if (magnitude <= effectiveDeadzone) return 0f
        val normalized = ((magnitude - effectiveDeadzone) / (1f - effectiveDeadzone)).coerceIn(0f, 1f)
        return sign(rawAxisY) * normalized.pow(STICK_EXPONENT)
    }

    fun isGamepadOrJoystick(source: Int): Boolean {
        val hasGamepad = (source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
        val hasJoystick = (source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
        return hasGamepad || hasJoystick
    }

    fun resolveRightStickAxisY(event: MotionEvent): Pair<Float, Float> {
        val device = event.device
        val rzRange = device?.getMotionRange(MotionEvent.AXIS_RZ, event.source)
        if (rzRange != null) {
            return event.getAxisValue(MotionEvent.AXIS_RZ) to rzRange.flat
        }
        val ryRange = device?.getMotionRange(MotionEvent.AXIS_RY, event.source)
        if (ryRange != null) {
            return event.getAxisValue(MotionEvent.AXIS_RY) to ryRange.flat
        }
        val rzValue = event.getAxisValue(MotionEvent.AXIS_RZ)
        if (abs(rzValue) > 0f) {
            return rzValue to 0f
        }
        return event.getAxisValue(MotionEvent.AXIS_RY) to 0f
    }

    fun resolveRightStickAxisX(event: MotionEvent): Pair<Float, Float> {
        val device = event.device
        val zRange = device?.getMotionRange(MotionEvent.AXIS_Z, event.source)
        if (zRange != null) {
            return event.getAxisValue(MotionEvent.AXIS_Z) to zRange.flat
        }
        val rxRange = device?.getMotionRange(MotionEvent.AXIS_RX, event.source)
        if (rxRange != null) {
            return event.getAxisValue(MotionEvent.AXIS_RX) to rxRange.flat
        }
        val zValue = event.getAxisValue(MotionEvent.AXIS_Z)
        if (abs(zValue) > 0f) {
            return zValue to 0f
        }
        return event.getAxisValue(MotionEvent.AXIS_RX) to 0f
    }

    fun resolveLeftStickScrollAxisY(event: MotionEvent): Pair<Float, Float> {
        val yRange = event.device?.getMotionRange(MotionEvent.AXIS_Y, event.source)
        return event.getAxisValue(MotionEvent.AXIS_Y) to (yRange?.flat ?: 0f)
    }

    fun resolveLeftStickScrollAxisX(event: MotionEvent): Pair<Float, Float> {
        val xRange = event.device?.getMotionRange(MotionEvent.AXIS_X, event.source)
        return event.getAxisValue(MotionEvent.AXIS_X) to (xRange?.flat ?: 0f)
    }

    fun resolveTriggerAxisValues(event: MotionEvent): Pair<Float, Float> {
        val left = max(event.getAxisValue(MotionEvent.AXIS_LTRIGGER), event.getAxisValue(MotionEvent.AXIS_BRAKE))
        val right = max(event.getAxisValue(MotionEvent.AXIS_RTRIGGER), event.getAxisValue(MotionEvent.AXIS_GAS))
        return left to right
    }
}

enum class ControllerScrollStickMode(val prefValue: String) {
    RIGHT("right"),
    LEFT("left"),
    OFF("off"),
    ;

    companion object {
        fun fromPreference(value: String?): ControllerScrollStickMode =
            entries.firstOrNull { it.prefValue == value } ?: RIGHT
    }
}

enum class TriggerAction {
    NONE,
    PRESSED,
    RELEASED,
}

class TriggerEdgeDetector {
    private var digitalPressed = false
    private var analogPressed = false
    private var lastTriggerActionTimeMs = Long.MIN_VALUE

    val isHeld: Boolean
        get() = digitalPressed || analogPressed

    fun onDigitalEvent(
        isDown: Boolean,
        repeatCount: Int,
        nowMs: Long,
    ): TriggerAction {
        if (!isDown) {
            val wasHeld = isHeld
            digitalPressed = false
            return if (wasHeld && !analogPressed) TriggerAction.RELEASED else TriggerAction.NONE
        }
        if (repeatCount > 0) return TriggerAction.NONE
        val wasHeld = isHeld
        digitalPressed = true
        val withinDedupe =
            lastTriggerActionTimeMs != Long.MIN_VALUE &&
                nowMs - lastTriggerActionTimeMs < ControllerInputMath.TRIGGER_DEDUPE_WINDOW_MS
        if (!wasHeld && !withinDedupe) {
            lastTriggerActionTimeMs = nowMs
            return TriggerAction.PRESSED
        }
        return TriggerAction.NONE
    }

    fun onAnalogValue(
        value: Float,
        nowMs: Long,
    ): TriggerAction {
        if (!analogPressed && value >= ControllerInputMath.TRIGGER_PRESS_THRESHOLD) {
            val wasHeld = isHeld
            analogPressed = true
            val withinDedupe =
                lastTriggerActionTimeMs != Long.MIN_VALUE &&
                    nowMs - lastTriggerActionTimeMs < ControllerInputMath.TRIGGER_DEDUPE_WINDOW_MS
            if (!wasHeld && !withinDedupe) {
                lastTriggerActionTimeMs = nowMs
                return TriggerAction.PRESSED
            }
            return TriggerAction.NONE
        }
        if (analogPressed && value <= ControllerInputMath.TRIGGER_RELEASE_THRESHOLD) {
            analogPressed = false
            return if (!digitalPressed) TriggerAction.RELEASED else TriggerAction.NONE
        }
        return TriggerAction.NONE
    }

    fun reset() {
        digitalPressed = false
        analogPressed = false
    }
}

sealed class LetterJumpOutcome {
    data class Jumped(
        val letter: String,
        val itemIndex: Int,
        val totalCount: Int,
    ) : LetterJumpOutcome()

    data object RequiresNameSort : LetterJumpOutcome()

    data object Unavailable : LetterJumpOutcome()
}

data class LetterOverlayState(
    val letter: String,
    val itemIndex: Int,
    val totalCount: Int,
    val updateToken: Long,
)

@Stable
class ControllerNavigationCoordinator(
    private val clockMs: () -> Long = { SystemClock.uptimeMillis() },
) {
    private class ScrollTargetEntry(
        val token: Long,
        val state: ScrollableState,
        val isHorizontal: Boolean = false,
    )

    private class LetterHandlerEntry(
        val token: Long,
        val handler: suspend (Int) -> LetterJumpOutcome?,
    )

    private var nextToken = 1L
    private val scrollTargets = mutableStateListOf<ScrollTargetEntry>()
    private val letterHandlers = mutableStateListOf<LetterHandlerEntry>()

    var modalBlockCount by mutableIntStateOf(0)
        private set

    var externalBlockActive by mutableStateOf(false)
        internal set

    var scrollStickMode by mutableStateOf(ControllerScrollStickMode.RIGHT)
        internal set

    var onTabStep: ((Int) -> Boolean)? = null
    var onUiShortcut: ((Int, InputDevice?) -> Boolean)? = null
    var onQuickJumpDirection: ((Int, InputDevice?) -> Int)? = null
    var onRequireNameSortHint: (() -> Unit)? = null
    var onControllerInput: (() -> Unit)? = null
    var onEnsureInitialContentFocus: (() -> Boolean)? = null
    var onDirectionalKey: ((Int) -> Unit)? = null

    var gameDetailsKeyName by mutableStateOf<String?>(null)
        internal set

    private var selectedGameOwner: Any? = null
    private var selectedGameProvider: () -> Game? = { null }

    val selectedGame: Game?
        get() = selectedGameProvider()

    internal fun onGameFocusChanged(
        owner: Any,
        hasFocus: Boolean,
        game: () -> Game?,
    ) {
        if (hasFocus) {
            selectedGameOwner = owner
            selectedGameProvider = game
        } else if (selectedGameOwner === owner) {
            selectedGameOwner = null
            selectedGameProvider = { null }
        }
    }

    var rightStickNormalizedY by mutableFloatStateOf(0f)
        private set

    var heldTriggerDirection by mutableIntStateOf(0)
        private set

    var heldDirectionalKey by mutableIntStateOf(0)
        private set

    internal val pendingTriggerSteps = Channel<Int>(Channel.UNLIMITED)
    internal val pendingDirectionalKeys = Channel<Int>(Channel.UNLIMITED)

    var activeLetterOverlay by mutableStateOf<LetterOverlayState?>(null)
        private set

    private var overlaySequence = 0L
    private var lastRequireNameSortToastMs = 0L
    private var suppressFocusCenteringUntilMs = 0L

    internal fun markProgrammaticFocusJump(durationMs: Long = 300L) {
        suppressFocusCenteringUntilMs = clockMs() + durationMs
    }

    internal fun shouldSuppressFocusCentering(): Boolean = clockMs() < suppressFocusCenteringUntilMs

    private val leftTriggerDetector = TriggerEdgeDetector()
    private val rightTriggerDetector = TriggerEdgeDetector()
    private val consumedShortcutKeys = mutableSetOf<Pair<Int, Int>>()
    private val consumedInitialDpadKeys = mutableSetOf<Pair<Int, Int>>()
    private var activeLeftStickNavKey = 0
    private var activeHatNavKey = 0
    private var lastLeftStickEmitKey = 0
    private var lastLeftStickEmitMs = Long.MIN_VALUE
    private var lastHardwareDpadDownMs = 0L
    private var textInputFocusCount = 0

    val isBlocked: Boolean
        get() = externalBlockActive || modalBlockCount > 0

    val isTextInputFocused: Boolean
        get() = textInputFocusCount > 0

    internal fun acquireTextInputFocus() {
        if (textInputFocusCount == 0) {
            rightStickNormalizedY = 0f
            heldTriggerDirection = 0
            while (pendingTriggerSteps.tryReceive().isSuccess) {
            }
            leftTriggerDetector.reset()
            rightTriggerDetector.reset()
            dismissLetterOverlay()
        }
        textInputFocusCount += 1
    }

    internal fun releaseTextInputFocus() {
        textInputFocusCount = (textInputFocusCount - 1).coerceAtLeast(0)
    }

    val activeScrollTarget: ScrollableState?
        get() = scrollTargets.lastOrNull()?.state

    val isHorizontalScrollTarget: Boolean
        get() = scrollTargets.lastOrNull()?.isHorizontal == true

    val hasLetterJumpHandler: Boolean
        get() = letterHandlers.isNotEmpty()

    internal fun registerScrollTarget(
        state: ScrollableState,
        isHorizontal: Boolean = false,
    ): Long {
        val token = nextToken++
        scrollTargets.add(ScrollTargetEntry(token, state, isHorizontal))
        return token
    }

    internal fun unregisterScrollTarget(token: Long) {
        scrollTargets.removeAll { it.token == token }
    }

    internal fun registerLetterJumpHandler(handler: suspend (Int) -> LetterJumpOutcome?): Long {
        val token = nextToken++
        letterHandlers.add(LetterHandlerEntry(token, handler))
        return token
    }

    internal fun unregisterLetterJumpHandler(token: Long) {
        letterHandlers.removeAll { it.token == token }
    }

    internal fun acquireModalBlock() {
        modalBlockCount += 1
        if (modalBlockCount > 0) {
            clearTransientInput()
        }
    }

    internal fun releaseModalBlock() {
        modalBlockCount = (modalBlockCount - 1).coerceAtLeast(0)
    }

    fun clearTransientInput() {
        rightStickNormalizedY = 0f
        heldTriggerDirection = 0
        heldDirectionalKey = 0
        activeLeftStickNavKey = 0
        activeHatNavKey = 0
        lastLeftStickEmitKey = 0
        lastLeftStickEmitMs = Long.MIN_VALUE
        lastLeftTriggerDir = 0
        lastRightTriggerDir = 0
        consumedShortcutKeys.clear()
        consumedInitialDpadKeys.clear()
        activeShortcutTriggerKeys.clear()
        heldHardwareDpadKeys.clear()
        while (pendingTriggerSteps.tryReceive().isSuccess) {
        }
        while (pendingDirectionalKeys.tryReceive().isSuccess) {
        }
        leftTriggerDetector.reset()
        rightTriggerDetector.reset()
    }

    private val activeShortcutTriggerKeys = HashSet<Pair<Int, Int>>()
    private val heldHardwareDpadKeys = HashSet<Pair<Int, Int>>()
    private var lastLeftTriggerDir: Int = 0
    private var lastRightTriggerDir: Int = 0

    fun dismissLetterOverlay() {
        activeLetterOverlay = null
    }

    fun handleKeyEvent(event: KeyEvent): Boolean =
        handleKeyEventInternal(
            action = event.action,
            keyCode = event.keyCode,
            source = event.source,
            flags = event.flags,
            deviceId = event.deviceId,
            repeatCount = event.repeatCount,
            device = event.device,
        )

    internal fun handleKeyEventInternal(
        action: Int,
        keyCode: Int,
        source: Int,
        flags: Int,
        deviceId: Int,
        repeatCount: Int,
        device: InputDevice? = null,
    ): Boolean {
        if (action != KeyEvent.ACTION_DOWN && action != KeyEvent.ACTION_UP) return false
        val isGamepad = ControllerInputMath.isGamepadOrJoystick(source)
        if (isGamepad) {
            val shortcutKey = deviceId to keyCode
            if (shortcutKey in consumedShortcutKeys) {
                when {
                    action == KeyEvent.ACTION_UP -> {
                        consumedShortcutKeys.remove(shortcutKey)
                        return true
                    }

                    repeatCount > 0 -> return true

                    else -> consumedShortcutKeys.remove(shortcutKey)
                }
            }
        }

        if (isBlocked) return false

        val isDpadKey =
            keyCode == KeyEvent.KEYCODE_DPAD_UP ||
                keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
                keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
                keyCode == KeyEvent.KEYCODE_DPAD_RIGHT

        if (isDpadKey && (flags and KeyEvent.FLAG_FALLBACK) != 0) {
            return true
        }

        val nowMs = clockMs()

        if (isGamepad && isDpadKey) {
            val dpadKey = deviceId to keyCode
            if (action == KeyEvent.ACTION_UP) {
                heldHardwareDpadKeys.remove(dpadKey)
                if (dpadKey in consumedInitialDpadKeys) {
                    consumedInitialDpadKeys.remove(dpadKey)
                    return true
                }
                return false
            }
            if (action == KeyEvent.ACTION_DOWN) {
                heldHardwareDpadKeys.add(dpadKey)
                lastHardwareDpadDownMs = nowMs
                onControllerInput?.invoke()
                if (!isTextInputFocused && repeatCount == 0 && onEnsureInitialContentFocus?.invoke() == true) {
                    consumedInitialDpadKeys.add(dpadKey)
                    return true
                }
            }
            return false
        }

        val isTriggerKey =
            keyCode == KeyEvent.KEYCODE_BUTTON_L2 || keyCode == KeyEvent.KEYCODE_BUTTON_R2
        if (isGamepad && action == KeyEvent.ACTION_UP && isTriggerKey) {
            activeShortcutTriggerKeys.remove(deviceId to keyCode)
        }

        if (action == KeyEvent.ACTION_DOWN && repeatCount == 0 && isGamepad) {
            val triggerKey = deviceId to keyCode
            if (isTriggerKey && triggerKey in activeShortcutTriggerKeys) {
                return true
            }
            onControllerInput?.invoke()
            if (onUiShortcut?.invoke(keyCode, device) == true) {
                consumedShortcutKeys.add(triggerKey)
                if (isTriggerKey) {
                    activeShortcutTriggerKeys.add(triggerKey)
                    val detector =
                        if (keyCode == KeyEvent.KEYCODE_BUTTON_L2) leftTriggerDetector else rightTriggerDetector
                    detector.onDigitalEvent(isDown = true, repeatCount = repeatCount, nowMs = nowMs)
                }
                return true
            }
        }

        if (isTextInputFocused || !isGamepad) return false

        val quickJumpDir = onQuickJumpDirection?.invoke(keyCode, device) ?: 0
        if (quickJumpDir != 0) {
            if (!hasLetterJumpHandler) return false
            val isLeft = keyCode == KeyEvent.KEYCODE_BUTTON_L2
            val detector = if (isLeft) leftTriggerDetector else rightTriggerDetector
            val triggerAction =
                detector.onDigitalEvent(
                    isDown = action == KeyEvent.ACTION_DOWN,
                    repeatCount = repeatCount,
                    nowMs = nowMs,
                )
            if (triggerAction == TriggerAction.PRESSED) {
                if (isLeft) lastLeftTriggerDir = quickJumpDir else lastRightTriggerDir = quickJumpDir
            } else if (triggerAction == TriggerAction.RELEASED) {
                if (isLeft) lastLeftTriggerDir = 0 else lastRightTriggerDir = 0
            }
            handleTriggerTransition(quickJumpDir, triggerAction)
            return true
        }

        return false
    }

    fun handleGenericMotionEvent(event: MotionEvent): Boolean {
        val isJoystick = (event.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
        val isGamepad = (event.source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
        if (!isJoystick && !isGamepad) {
            return false
        }
        if (event.action == MotionEvent.ACTION_CANCEL) {
            clearTransientInput()
            return false
        }
        if (event.action != MotionEvent.ACTION_MOVE) return false

        if (isBlocked) {
            clearTransientInput()
            return false
        }

        val nowMs = clockMs()
        val nextStickNavKey =
            if (scrollStickMode != ControllerScrollStickMode.LEFT) {
                ControllerInputMath.resolveLeftStickNavDirection(event, activeLeftStickNavKey)
            } else {
                0
            }
        val rawHatKey = ControllerInputMath.resolveHatNavDirection(event)
        var handled = applyDirectionalAxisStep(isJoystick, nextStickNavKey, rawHatKey, nowMs)

        if (isTextInputFocused) {
            rightStickNormalizedY = 0f
            heldTriggerDirection = 0
            leftTriggerDetector.reset()
            rightTriggerDetector.reset()
            return handled
        }

        if (activeScrollTarget != null && scrollStickMode != ControllerScrollStickMode.OFF) {
            val horizontal = isHorizontalScrollTarget
            val (rawAxis, flat) =
                when (scrollStickMode) {
                    ControllerScrollStickMode.RIGHT -> {
                        val yAxis = ControllerInputMath.resolveRightStickAxisY(event)
                        if (horizontal) {
                            val xAxis = ControllerInputMath.resolveRightStickAxisX(event)
                            if (abs(xAxis.first) >= abs(yAxis.first)) xAxis else yAxis
                        } else {
                            yAxis
                        }
                    }

                    ControllerScrollStickMode.LEFT -> {
                        val yAxis = ControllerInputMath.resolveLeftStickScrollAxisY(event)
                        if (horizontal) {
                            val xAxis = ControllerInputMath.resolveLeftStickScrollAxisX(event)
                            if (abs(xAxis.first) >= abs(yAxis.first)) xAxis else yAxis
                        } else {
                            yAxis
                        }
                    }

                    ControllerScrollStickMode.OFF -> 0f to 0f
                }
            val velocity = ControllerInputMath.computeRightStickNormalizedVelocity(rawAxis, flat)
            rightStickNormalizedY = velocity
            if (abs(velocity) > 0f) {
                handled = true
            }
        } else {
            rightStickNormalizedY = 0f
        }

        val (leftVal, rightVal) = ControllerInputMath.resolveTriggerAxisValues(event)
        val leftAction = leftTriggerDetector.onAnalogValue(leftVal, nowMs)
        val rightAction = rightTriggerDetector.onAnalogValue(rightVal, nowMs)

        if (leftAction == TriggerAction.RELEASED) {
            activeShortcutTriggerKeys.remove(event.deviceId to KeyEvent.KEYCODE_BUTTON_L2)
            consumedShortcutKeys.remove(event.deviceId to KeyEvent.KEYCODE_BUTTON_L2)
        }
        if (leftAction != TriggerAction.NONE) {
            val l2Pair = event.deviceId to KeyEvent.KEYCODE_BUTTON_L2
            if (leftAction == TriggerAction.PRESSED &&
                l2Pair !in activeShortcutTriggerKeys &&
                onUiShortcut?.invoke(KeyEvent.KEYCODE_BUTTON_L2, event.device) == true
            ) {
                activeShortcutTriggerKeys.add(l2Pair)
                consumedShortcutKeys.add(l2Pair)
                handled = true
            } else if (hasLetterJumpHandler) {
                val dir = onQuickJumpDirection?.invoke(KeyEvent.KEYCODE_BUTTON_L2, event.device) ?: 0
                if (dir != 0) {
                    if (leftAction == TriggerAction.PRESSED) {
                        lastLeftTriggerDir = dir
                    } else if (leftAction == TriggerAction.RELEASED) {
                        lastLeftTriggerDir = 0
                    }
                    handleTriggerTransition(dir, leftAction)
                    handled = true
                }
            }
        }

        if (rightAction == TriggerAction.RELEASED) {
            activeShortcutTriggerKeys.remove(event.deviceId to KeyEvent.KEYCODE_BUTTON_R2)
            consumedShortcutKeys.remove(event.deviceId to KeyEvent.KEYCODE_BUTTON_R2)
        }
        if (rightAction != TriggerAction.NONE) {
            val r2Pair = event.deviceId to KeyEvent.KEYCODE_BUTTON_R2
            if (rightAction == TriggerAction.PRESSED &&
                r2Pair !in activeShortcutTriggerKeys &&
                onUiShortcut?.invoke(KeyEvent.KEYCODE_BUTTON_R2, event.device) == true
            ) {
                activeShortcutTriggerKeys.add(r2Pair)
                consumedShortcutKeys.add(r2Pair)
                handled = true
            } else if (hasLetterJumpHandler) {
                val dir = onQuickJumpDirection?.invoke(KeyEvent.KEYCODE_BUTTON_R2, event.device) ?: 0
                if (dir != 0) {
                    if (rightAction == TriggerAction.PRESSED) {
                        lastRightTriggerDir = dir
                    } else if (rightAction == TriggerAction.RELEASED) {
                        lastRightTriggerDir = 0
                    }
                    handleTriggerTransition(dir, rightAction)
                    handled = true
                }
            }
        }

        if (!hasLetterJumpHandler) {
            if (leftAction == TriggerAction.RELEASED) {
                leftTriggerDetector.reset()
                lastLeftTriggerDir = 0
            }
            if (rightAction == TriggerAction.RELEASED) {
                rightTriggerDetector.reset()
                lastRightTriggerDir = 0
            }
            heldTriggerDirection = 0
        }

        return handled
    }

    internal fun applyDirectionalAxisStep(
        isJoystick: Boolean,
        nextStickNavKey: Int,
        rawHatKey: Int,
        nowMs: Long = clockMs(),
    ): Boolean {
        if (isBlocked) {
            clearTransientInput()
            return false
        }

        var handled = isJoystick
        val stickChanged = nextStickNavKey != activeLeftStickNavKey
        activeLeftStickNavKey = nextStickNavKey

        val nextHatNavKey =
            if (heldHardwareDpadKeys.isNotEmpty() ||
                nowMs - lastHardwareDpadDownMs < ControllerInputMath.DPAD_HAT_DEDUPE_WINDOW_MS
            ) {
                0
            } else {
                rawHatKey
            }
        val hatChanged = nextHatNavKey != activeHatNavKey
        activeHatNavKey = nextHatNavKey

        val nextDirectionalKey = if (nextStickNavKey != 0) nextStickNavKey else nextHatNavKey
        if (nextDirectionalKey != heldDirectionalKey) {
            val suppressedStickBounce =
                nextStickNavKey != 0 &&
                    nextStickNavKey == lastLeftStickEmitKey &&
                    lastLeftStickEmitMs != Long.MIN_VALUE &&
                    nowMs - lastLeftStickEmitMs < ControllerInputMath.NAV_RETRIGGER_COOLDOWN_MS
            heldDirectionalKey = nextDirectionalKey
            if (nextDirectionalKey != 0 && !suppressedStickBounce) {
                if (nextStickNavKey != 0) {
                    lastLeftStickEmitKey = nextStickNavKey
                    lastLeftStickEmitMs = nowMs
                }
                onControllerInput?.invoke()
                pendingDirectionalKeys.trySend(nextDirectionalKey)
            }
        }
        if (nextDirectionalKey != 0 || stickChanged || hatChanged) {
            handled = true
        }
        return handled
    }

    internal fun handleLeftStickMotionSample(
        isJoystick: Boolean,
        x: Float,
        y: Float,
        flatX: Float = 0f,
        flatY: Float = 0f,
        rawHatKey: Int = 0,
    ): Boolean {
        if (isBlocked) {
            clearTransientInput()
            return false
        }
        val nextStickNavKey =
            if (scrollStickMode != ControllerScrollStickMode.LEFT) {
                ControllerInputMath.resolveLeftStickNavDirection(
                    x = x,
                    y = y,
                    flatX = flatX,
                    flatY = flatY,
                    currentDirectionKey = activeLeftStickNavKey,
                )
            } else {
                0
            }
        return applyDirectionalAxisStep(isJoystick, nextStickNavKey, rawHatKey, clockMs())
    }

    private fun handleTriggerTransition(
        direction: Int,
        action: TriggerAction,
    ) {
        when (action) {
            TriggerAction.PRESSED -> {
                heldTriggerDirection = direction
                pendingTriggerSteps.trySend(direction)
            }

            TriggerAction.RELEASED -> {
                if (heldTriggerDirection == direction) {
                    heldTriggerDirection =
                        when {
                            leftTriggerDetector.isHeld && lastLeftTriggerDir != 0 -> lastLeftTriggerDir
                            rightTriggerDetector.isHeld && lastRightTriggerDir != 0 -> lastRightTriggerDir
                            else -> 0
                        }
                }
            }

            TriggerAction.NONE -> Unit
        }
    }

    internal suspend fun dispatchCurrentLetterStep(direction: Int) {
        val handler = letterHandlers.lastOrNull()?.handler ?: return
        when (val outcome = handler(direction)) {
            is LetterJumpOutcome.Jumped -> {
                overlaySequence += 1
                activeLetterOverlay =
                    LetterOverlayState(
                        letter = outcome.letter,
                        itemIndex = outcome.itemIndex,
                        totalCount = outcome.totalCount,
                        updateToken = overlaySequence,
                    )
            }

            LetterJumpOutcome.RequiresNameSort -> {
                val now = SystemClock.uptimeMillis()
                if (now - lastRequireNameSortToastMs >= 1800L) {
                    lastRequireNameSortToastMs = now
                    onRequireNameSortHint?.invoke()
                }
                heldTriggerDirection = 0
            }

            LetterJumpOutcome.Unavailable, null -> Unit
        }
    }
}

val LocalControllerNavigationState =
    staticCompositionLocalOf<ControllerNavigationCoordinator?> { null }

@Composable
fun ControllerNavigationEffects(coordinator: ControllerNavigationCoordinator) {
    val density = LocalDensity.current
    val maxScrollSpeedPxPerSec = with(density) { 2200.dp.toPx() }
    val scrollTarget = coordinator.activeScrollTarget
    val stickVelocity = coordinator.rightStickNormalizedY
    val isScrolling = !coordinator.isBlocked && scrollTarget != null && abs(stickVelocity) > 0f

    LaunchedEffect(scrollTarget, isScrolling) {
        if (scrollTarget == null || !isScrolling) return@LaunchedEffect
        var lastFrameNanos = 0L
        scrollTarget.scroll(MutatePriority.UserInput) {
            while (true) {
                withFrameNanos { frameNanos ->
                    if (lastFrameNanos != 0L) {
                        val dtSec = ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                        val velocity = coordinator.rightStickNormalizedY
                        if (abs(velocity) > 0f) {
                            scrollBy(velocity * maxScrollSpeedPxPerSec * dtSec)
                        }
                    }
                    lastFrameNanos = frameNanos
                }
            }
        }
    }

    LaunchedEffect(coordinator) {
        for (direction in coordinator.pendingTriggerSteps) {
            if (!coordinator.isBlocked && !coordinator.isTextInputFocused) {
                coordinator.dispatchCurrentLetterStep(direction)
            }
        }
    }

    val heldDirection = coordinator.heldTriggerDirection
    LaunchedEffect(heldDirection, coordinator.isBlocked) {
        if (coordinator.isBlocked || coordinator.isTextInputFocused || heldDirection == 0) return@LaunchedEffect
        delay(380L)
        while (
            !coordinator.isBlocked &&
            !coordinator.isTextInputFocused &&
            coordinator.heldTriggerDirection == heldDirection
        ) {
            coordinator.dispatchCurrentLetterStep(heldDirection)
            delay(160L)
        }
    }

    LaunchedEffect(coordinator) {
        for (directionKey in coordinator.pendingDirectionalKeys) {
            if (!coordinator.isBlocked) {
                coordinator.onDirectionalKey?.invoke(directionKey)
            }
        }
    }

    val heldDirectionalKey = coordinator.heldDirectionalKey
    LaunchedEffect(heldDirectionalKey, coordinator.isBlocked) {
        if (coordinator.isBlocked || heldDirectionalKey == 0) return@LaunchedEffect
        delay(380L)
        while (!coordinator.isBlocked && coordinator.heldDirectionalKey == heldDirectionalKey) {
            coordinator.onDirectionalKey?.invoke(heldDirectionalKey)
            delay(145L)
        }
    }

    val overlay = coordinator.activeLetterOverlay
    LaunchedEffect(overlay?.updateToken) {
        if (overlay == null) return@LaunchedEffect
        delay(900L)
        coordinator.dismissLetterOverlay()
    }
}

@Composable
fun RegisterControllerScrollTarget(
    scrollableState: ScrollableState?,
    isHorizontal: Boolean = false,
) {
    val coordinator = LocalControllerNavigationState.current ?: return
    if (scrollableState == null) return
    DisposableEffect(coordinator, scrollableState, isHorizontal) {
        val token = coordinator.registerScrollTarget(scrollableState, isHorizontal)
        onDispose {
            coordinator.unregisterScrollTarget(token)
        }
    }
}

@Composable
fun RegisterControllerLetterJumpHandler(
    enabled: Boolean = true,
    handler: suspend (direction: Int) -> LetterJumpOutcome?,
) {
    val coordinator = LocalControllerNavigationState.current ?: return
    if (!enabled) return
    val currentHandler by rememberUpdatedState(handler)
    DisposableEffect(coordinator) {
        val token = coordinator.registerLetterJumpHandler { dir -> currentHandler(dir) }
        onDispose {
            coordinator.unregisterLetterJumpHandler(token)
        }
    }
}

@Composable
fun AcquireControllerModalBlock(active: Boolean) {
    val coordinator = LocalControllerNavigationState.current ?: return
    if (!active) return
    DisposableEffect(coordinator) {
        coordinator.acquireModalBlock()
        onDispose {
            coordinator.releaseModalBlock()
        }
    }
}

fun Modifier.trackControllerTextInputFocus(): Modifier = composed {
    val coordinator = LocalControllerNavigationState.current
    var isFocused by remember { mutableStateOf(false) }
    DisposableEffect(coordinator, isFocused) {
        val isCounted = isFocused
        if (isCounted) {
            coordinator?.acquireTextInputFocus()
        }
        onDispose {
            if (isCounted) {
                coordinator?.releaseTextInputFocus()
            }
        }
    }
    onFocusChanged { state ->
        isFocused = state.hasFocus
    }
}
