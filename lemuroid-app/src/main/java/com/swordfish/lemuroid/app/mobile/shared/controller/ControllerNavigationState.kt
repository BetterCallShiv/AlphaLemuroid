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

    fun resolveTriggerAxisValues(event: MotionEvent): Pair<Float, Float> {
        val left = max(event.getAxisValue(MotionEvent.AXIS_LTRIGGER), event.getAxisValue(MotionEvent.AXIS_BRAKE))
        val right = max(event.getAxisValue(MotionEvent.AXIS_RTRIGGER), event.getAxisValue(MotionEvent.AXIS_GAS))
        return left to right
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
class ControllerNavigationCoordinator {
    private class ScrollTargetEntry(
        val token: Long,
        val state: ScrollableState,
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

    var onTabStep: ((Int) -> Boolean)? = null
    var onUiShortcut: ((Int, InputDevice?) -> Boolean)? = null
    var onRequireNameSortHint: (() -> Unit)? = null

    var rightStickNormalizedY by mutableFloatStateOf(0f)
        private set

    var heldTriggerDirection by mutableIntStateOf(0)
        private set

    internal val pendingTriggerSteps = Channel<Int>(Channel.UNLIMITED)

    var activeLetterOverlay by mutableStateOf<LetterOverlayState?>(null)
        private set

    private var overlaySequence = 0L
    private var lastRequireNameSortToastMs = 0L
    private var suppressFocusCenteringUntilMs = 0L

    internal fun markProgrammaticFocusJump(durationMs: Long = 300L) {
        suppressFocusCenteringUntilMs = SystemClock.uptimeMillis() + durationMs
    }

    internal fun shouldSuppressFocusCentering(): Boolean = SystemClock.uptimeMillis() < suppressFocusCenteringUntilMs

    private val leftTriggerDetector = TriggerEdgeDetector()
    private val rightTriggerDetector = TriggerEdgeDetector()
    private var consumedL1 = false
    private var consumedR1 = false
    private val consumedShortcutKeys = mutableSetOf<Pair<Int, Int>>()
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

    val hasLetterJumpHandler: Boolean
        get() = letterHandlers.isNotEmpty()

    internal fun registerScrollTarget(state: ScrollableState): Long {
        val token = nextToken++
        scrollTargets.add(ScrollTargetEntry(token, state))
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
        consumedL1 = false
        consumedR1 = false
        consumedShortcutKeys.clear()
        while (pendingTriggerSteps.tryReceive().isSuccess) {
        }
        leftTriggerDetector.reset()
        rightTriggerDetector.reset()
    }

    fun dismissLetterOverlay() {
        activeLetterOverlay = null
    }

    fun handleKeyEvent(event: KeyEvent): Boolean {
        val action = event.action
        if (action != KeyEvent.ACTION_DOWN && action != KeyEvent.ACTION_UP) return false
        val keyCode = event.keyCode
        val isGamepad = ControllerInputMath.isGamepadOrJoystick(event.source)
        if (isGamepad) {
            val shortcutKey = event.deviceId to keyCode
            if (shortcutKey in consumedShortcutKeys) {
                when {
                    action == KeyEvent.ACTION_UP -> {
                        consumedShortcutKeys.remove(shortcutKey)
                        return true
                    }

                    event.repeatCount > 0 -> return true

                    else -> consumedShortcutKeys.remove(shortcutKey)
                }
            }
            if (keyCode == KeyEvent.KEYCODE_BUTTON_L1 || keyCode == KeyEvent.KEYCODE_BUTTON_R1) {
                val isLeft = keyCode == KeyEvent.KEYCODE_BUTTON_L1
                val wasConsumed = if (isLeft) consumedL1 else consumedR1
                if (wasConsumed) {
                    when {
                        action == KeyEvent.ACTION_UP -> {
                            if (isLeft) {
                                consumedL1 = false
                            } else {
                                consumedR1 = false
                            }
                            return true
                        }

                        event.repeatCount > 0 -> return true

                        else -> {
                            if (isLeft) {
                                consumedL1 = false
                            } else {
                                consumedR1 = false
                            }
                        }
                    }
                }
            }
        }

        if (isBlocked || isTextInputFocused) return false

        val nowMs = SystemClock.uptimeMillis()

        if (isGamepad && (keyCode == KeyEvent.KEYCODE_BUTTON_L1 || keyCode == KeyEvent.KEYCODE_BUTTON_R1)) {
            return handleShoulderTabKey(event, isLeft = keyCode == KeyEvent.KEYCODE_BUTTON_L1)
        }

        if (action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && isGamepad) {
            if (onUiShortcut?.invoke(keyCode, event.device) == true) {
                consumedShortcutKeys.add(event.deviceId to keyCode)
                return true
            }
        }

        if (!isGamepad) return false

        return when (keyCode) {
            KeyEvent.KEYCODE_BUTTON_L2 -> {
                if (!hasLetterJumpHandler) return false
                val triggerAction =
                    leftTriggerDetector.onDigitalEvent(
                        isDown = action == KeyEvent.ACTION_DOWN,
                        repeatCount = event.repeatCount,
                        nowMs = nowMs,
                    )
                handleTriggerTransition(-1, triggerAction)
                true
            }

            KeyEvent.KEYCODE_BUTTON_R2 -> {
                if (!hasLetterJumpHandler) return false
                val triggerAction =
                    rightTriggerDetector.onDigitalEvent(
                        isDown = action == KeyEvent.ACTION_DOWN,
                        repeatCount = event.repeatCount,
                        nowMs = nowMs,
                    )
                handleTriggerTransition(+1, triggerAction)
                true
            }

            else -> false
        }
    }

    private fun handleShoulderTabKey(
        event: KeyEvent,
        isLeft: Boolean,
    ): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) return false
        if (event.repeatCount == 0) {
            val handled = onTabStep?.invoke(if (isLeft) -1 else +1) == true
            if (isLeft) {
                consumedL1 = handled
            } else {
                consumedR1 = handled
            }
        }
        return if (isLeft) consumedL1 else consumedR1
    }

    fun handleGenericMotionEvent(event: MotionEvent): Boolean {
        if ((event.source and InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK &&
            (event.source and InputDevice.SOURCE_GAMEPAD) != InputDevice.SOURCE_GAMEPAD
        ) {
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

        if (isTextInputFocused) {
            rightStickNormalizedY = 0f
            heldTriggerDirection = 0
            leftTriggerDetector.reset()
            rightTriggerDetector.reset()
            return false
        }

        var handled = false

        if (activeScrollTarget != null) {
            val (rawY, flat) = ControllerInputMath.resolveRightStickAxisY(event)
            val velocity = ControllerInputMath.computeRightStickNormalizedVelocity(rawY, flat)
            rightStickNormalizedY = velocity
            if (abs(velocity) > 0f) {
                handled = true
            }
        } else {
            rightStickNormalizedY = 0f
        }

        if (hasLetterJumpHandler) {
            val nowMs = SystemClock.uptimeMillis()
            val (leftVal, rightVal) = ControllerInputMath.resolveTriggerAxisValues(event)
            val leftAction = leftTriggerDetector.onAnalogValue(leftVal, nowMs)
            val rightAction = rightTriggerDetector.onAnalogValue(rightVal, nowMs)
            if (leftAction != TriggerAction.NONE) {
                handleTriggerTransition(-1, leftAction)
                handled = true
            }
            if (rightAction != TriggerAction.NONE) {
                handleTriggerTransition(+1, rightAction)
                handled = true
            }
        } else {
            leftTriggerDetector.reset()
            rightTriggerDetector.reset()
            heldTriggerDirection = 0
        }

        return handled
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
                            direction < 0 && rightTriggerDetector.isHeld -> +1
                            direction > 0 && leftTriggerDetector.isHeld -> -1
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

    val overlay = coordinator.activeLetterOverlay
    LaunchedEffect(overlay?.updateToken) {
        if (overlay == null) return@LaunchedEffect
        delay(900L)
        coordinator.dismissLetterOverlay()
    }
}

@Composable
fun RegisterControllerScrollTarget(scrollableState: ScrollableState?) {
    val coordinator = LocalControllerNavigationState.current ?: return
    if (scrollableState == null) return
    DisposableEffect(coordinator, scrollableState) {
        val token = coordinator.registerScrollTarget(scrollableState)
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
        if (isFocused) {
            coordinator?.acquireTextInputFocus()
        }
        onDispose {
            if (isFocused) {
                coordinator?.releaseTextInputFocus()
            }
        }
    }
    onFocusChanged { state ->
        isFocused = state.hasFocus
    }
}
