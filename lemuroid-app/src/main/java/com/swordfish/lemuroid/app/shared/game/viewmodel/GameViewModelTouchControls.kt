package com.swordfish.lemuroid.app.shared.game.viewmodel

import android.os.SystemClock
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
import com.swordfish.touchinput.radial.AnalogLockVisualState
import com.swordfish.touchinput.radial.HudVisualStyle
import com.swordfish.touchinput.radial.layouts.shared.ComposeTouchLayouts
import com.swordfish.touchinput.radial.layouts.shared.VirtualDirectionPadTracker
import com.swordfish.touchinput.radial.settings.HudControlIds
import com.swordfish.touchinput.radial.settings.TouchControllerID
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.settings.getHudControlSpecs
import com.swordfish.touchinput.radial.settings.sanitizeComboButtons
import com.swordfish.touchinput.radial.settings.turboHalfPeriodMillis
import androidx.compose.ui.geometry.Offset
import kotlin.math.hypot
import gg.padkit.ids.Id
import gg.padkit.inputevents.InputEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

internal enum class LatchButtonResult {
    NOT_TOGGLED,
    HOLD_STARTED,
    HOLD_RELEASED,
    UNLATCHED,
    CONSUME_RELEASE,
    RELEASED_STALE,
}

internal data class CrossDirectionKeys(
    val up: Int,
    val down: Int,
    val left: Int,
    val right: Int,
)

internal data class LatchTickResult(
    val newlyLatched: List<Int> = emptyList(),
    val releasedNonCrossKeys: List<Int> = emptyList(),
    val crossSourcesToEmit: Set<Int> = emptySet(),
)

internal class TouchInputLatchState {
    private data class HoldState(
        val startedAtMs: Long,
        val progress: Float = 0f,
    )

    @Volatile
    var toggleModeKeyCodes: Set<Int> = emptySet()
        private set

    private val latchedKeyCodes = mutableSetOf<Int>()
    private val latchedFromCrossKeys = mutableSetOf<Int>()
    private val holdingKeys = mutableMapOf<Int, HoldState>()
    private val holdingFromCrossKeys = mutableSetOf<Int>()
    private val unlatchedUntilRelease = mutableSetOf<Int>()
    private val rawCrossAxes = mutableMapOf<Int, Pair<Int, Int>>()

    fun snapshotLatchedKeyCodes(): Set<Int> = latchedKeyCodes.toSet()

    fun hasActiveHold(): Boolean = holdingKeys.isNotEmpty()

    fun snapshotHoldProgress(): Map<Int, Float> {
        if (holdingKeys.isEmpty()) return emptyMap()
        return buildMap {
            holdingKeys.forEach { (keyCode, hold) ->
                if (hold.progress > 0f) {
                    put(keyCode, hold.progress)
                }
            }
        }
    }

    fun syncToggleModeKeys(nextKeys: Set<Int>): Pair<List<Int>, Set<Int>> {
        toggleModeKeyCodes = nextKeys
        val staleHolding = holdingKeys.keys.filter { it !in nextKeys }.toSet()
        staleHolding.forEach { key ->
            holdingKeys.remove(key)
            holdingFromCrossKeys.remove(key)
        }
        unlatchedUntilRelease.removeAll { it !in nextKeys && !isRawCrossKeyActive(it) }
        val staleLatched = latchedKeyCodes.filter { it !in nextKeys }
        if (staleLatched.isEmpty()) {
            return emptyList<Int>() to emptySet()
        }
        val staleSet = staleLatched.toSet()
        latchedKeyCodes.removeAll(staleSet)
        val nonCrossToRelease = mutableListOf<Int>()
        val crossSourcesToEmit = mutableSetOf<Int>()
        staleLatched.forEach { key ->
            if (latchedFromCrossKeys.remove(key)) {
                crossSourcesForKey(key).forEach { crossSourcesToEmit.add(it) }
            } else {
                nonCrossToRelease.add(key)
            }
        }
        return nonCrossToRelease to crossSourcesToEmit
    }

    fun handleButton(
        keyCode: Int,
        pressed: Boolean,
        nowMs: Long = 0L,
    ): LatchButtonResult {
        if (keyCode in toggleModeKeyCodes) {
            if (pressed) {
                return when {
                    keyCode in latchedKeyCodes -> {
                        latchedKeyCodes.remove(keyCode)
                        holdingKeys.remove(keyCode)
                        latchedFromCrossKeys.remove(keyCode)
                        holdingFromCrossKeys.remove(keyCode)
                        unlatchedUntilRelease.add(keyCode)
                        LatchButtonResult.UNLATCHED
                    }
                    keyCode in unlatchedUntilRelease || keyCode in holdingKeys -> {
                        LatchButtonResult.CONSUME_RELEASE
                    }
                    else -> {
                        holdingKeys[keyCode] = HoldState(startedAtMs = nowMs, progress = 0f)
                        holdingFromCrossKeys.remove(keyCode)
                        LatchButtonResult.HOLD_STARTED
                    }
                }
            }
            if (unlatchedUntilRelease.remove(keyCode)) {
                return LatchButtonResult.CONSUME_RELEASE
            }
            if (keyCode in latchedKeyCodes) {
                return LatchButtonResult.CONSUME_RELEASE
            }
            holdingKeys.remove(keyCode)
            holdingFromCrossKeys.remove(keyCode)
            return LatchButtonResult.HOLD_RELEASED
        }
        val wasLatched = latchedKeyCodes.remove(keyCode)
        val wasHolding = holdingKeys.remove(keyCode) != null
        latchedFromCrossKeys.remove(keyCode)
        holdingFromCrossKeys.remove(keyCode)
        unlatchedUntilRelease.remove(keyCode)
        if (!pressed && (wasLatched || wasHolding)) {
            return LatchButtonResult.RELEASED_STALE
        }
        return LatchButtonResult.NOT_TOGGLED
    }

    fun handleDiscreteCross(
        motionSource: Int,
        xAxis: Float,
        yAxis: Float,
        nowMs: Long = 0L,
    ): Pair<Float, Float> {
        val safeX = if (xAxis.isFinite()) xAxis else 0f
        val safeY = if (yAxis.isFinite()) yAxis else 0f
        val source = canonicalCrossSource(motionSource)
        val keys = crossDirectionKeys(source) ?: return safeX to safeY

        val rawX = if (safeX > 0.5f) 1 else if (safeX < -0.5f) -1 else 0
        val rawY = if (safeY > 0.5f) 1 else if (safeY < -0.5f) -1 else 0
        val (prevX, prevY) = rawCrossAxes[source] ?: (0 to 0)
        val wasNeutral = prevX == 0 && prevY == 0
        rawCrossAxes[source] = rawX to rawY

        val directions =
            listOf(
                Triple(keys.up, prevY < 0, rawY < 0),
                Triple(keys.down, prevY > 0, rawY > 0),
                Triple(keys.left, prevX < 0, rawX < 0),
                Triple(keys.right, prevX > 0, rawX > 0),
            )
        directions.forEach { (keyCode, wasActive, isActive) ->
            if (!wasActive && isActive && keyCode in toggleModeKeyCodes) {
                if (keyCode in latchedKeyCodes) {
                    if (wasNeutral) {
                        latchedKeyCodes.remove(keyCode)
                        latchedFromCrossKeys.remove(keyCode)
                        holdingKeys.remove(keyCode)
                        holdingFromCrossKeys.remove(keyCode)
                        unlatchedUntilRelease.add(keyCode)
                    }
                } else if (keyCode !in unlatchedUntilRelease) {
                    holdingKeys[keyCode] = HoldState(startedAtMs = nowMs, progress = 0f)
                    holdingFromCrossKeys.add(keyCode)
                }
            } else if (wasActive && !isActive) {
                unlatchedUntilRelease.remove(keyCode)
                holdingKeys.remove(keyCode)
                holdingFromCrossKeys.remove(keyCode)
            }
        }

        val hasAnyOverride =
            keys.up in latchedKeyCodes ||
                keys.down in latchedKeyCodes ||
                keys.left in latchedKeyCodes ||
                keys.right in latchedKeyCodes ||
                keys.up in unlatchedUntilRelease ||
                keys.down in unlatchedUntilRelease ||
                keys.left in unlatchedUntilRelease ||
                keys.right in unlatchedUntilRelease
        if (!hasAnyOverride) {
            return safeX to safeY
        }
        return computeMergedCross(source)
    }

    fun onTick(nowMs: Long): LatchTickResult {
        if (holdingKeys.isEmpty()) return LatchTickResult()
        val newlyLatched = mutableListOf<Int>()
        val releasedNonCrossKeys = mutableListOf<Int>()
        val crossSourcesToEmit = mutableSetOf<Int>()
        val keys = holdingKeys.keys.toList()
        keys.forEach { keyCode ->
            val hold = holdingKeys[keyCode] ?: return@forEach
            val elapsed = (nowMs - hold.startedAtMs).coerceAtLeast(0L)
            if (elapsed >= HOLD_TO_LATCH_DURATION_MS) {
                holdingKeys.remove(keyCode)
                oppositeCrossKey(keyCode)?.let { opposite ->
                    if (latchedKeyCodes.remove(opposite)) {
                        newlyLatched.remove(opposite)
                        if (latchedFromCrossKeys.remove(opposite)) {
                            crossSourcesForKey(opposite).forEach { crossSourcesToEmit.add(it) }
                        } else {
                            releasedNonCrossKeys.add(opposite)
                        }
                    }
                }
                latchedKeyCodes.add(keyCode)
                if (holdingFromCrossKeys.remove(keyCode)) {
                    latchedFromCrossKeys.add(keyCode)
                }
                newlyLatched += keyCode
            } else {
                val progress = (elapsed.toFloat() / HOLD_TO_LATCH_DURATION_MS).coerceIn(0f, 1f)
                holdingKeys[keyCode] = hold.copy(progress = progress)
            }
        }
        return LatchTickResult(newlyLatched, releasedNonCrossKeys, crossSourcesToEmit)
    }

    internal fun oppositeCrossKey(keyCode: Int): Int? {
        for (source in crossSourcesForKey(keyCode)) {
            val keys = crossDirectionKeys(source) ?: continue
            return when (keyCode) {
                keys.up -> keys.down
                keys.down -> keys.up
                keys.left -> keys.right
                keys.right -> keys.left
                else -> null
            }
        }
        return null
    }

    fun computeMergedCross(motionSource: Int): Pair<Float, Float> {
        val source = canonicalCrossSource(motionSource)
        val keys = crossDirectionKeys(source) ?: return 0f to 0f
        val (rawX, rawY) = rawCrossAxes[source] ?: (0 to 0)
        return resolveAxis(keys.left, keys.right, rawX) to resolveAxis(keys.up, keys.down, rawY)
    }

    fun computeCrossAxesWithCombo(
        motionSource: Int,
        comboX: Float,
        comboY: Float,
    ): Pair<Float, Float> {
        val source = canonicalCrossSource(motionSource)
        val keys = crossDirectionKeys(source) ?: return comboX to comboY
        val (rawX, rawY) = rawCrossAxes[source] ?: (0 to 0)
        return resolveAxis(keys.left, keys.right, rawX, comboX) to resolveAxis(keys.up, keys.down, rawY, comboY)
    }

    private fun resolveAxis(
        negKey: Int,
        posKey: Int,
        rawAxis: Int,
        comboAxis: Float = 0f,
    ): Float {
        val negLatched = negKey in latchedKeyCodes
        val posLatched = posKey in latchedKeyCodes
        val negActive = (rawAxis < 0 && negKey !in unlatchedUntilRelease) || comboAxis < -0.5f
        val posActive = (rawAxis > 0 && posKey !in unlatchedUntilRelease) || comboAxis > 0.5f
        val neg = if (negActive || posActive) negActive else negLatched
        val pos = if (negActive || posActive) posActive else posLatched
        return (if (pos) 1f else 0f) - (if (neg) 1f else 0f)
    }

    private fun isRawCrossKeyActive(keyCode: Int): Boolean {
        return crossSourcesForKey(keyCode).any { source ->
            val keys = crossDirectionKeys(source) ?: return@any false
            val (rawX, rawY) = rawCrossAxes[source] ?: return@any false
            when (keyCode) {
                keys.up -> rawY < 0
                keys.down -> rawY > 0
                keys.left -> rawX < 0
                keys.right -> rawX > 0
                else -> false
            }
        }
    }

    fun clearAll(): Set<Int> {
        val activeCrossSources =
            (rawCrossAxes.keys + latchedFromCrossKeys.flatMap(::crossSourcesForKey)).toSet()
        rawCrossAxes.clear()
        unlatchedUntilRelease.clear()
        holdingKeys.clear()
        holdingFromCrossKeys.clear()
        latchedFromCrossKeys.clear()
        latchedKeyCodes.clear()
        return activeCrossSources
    }

    companion object {
        const val HOLD_TO_LATCH_DURATION_MS = 1_500L

        fun canonicalCrossSource(motionSource: Int): Int =
            when (motionSource) {
                ComposeTouchLayouts.MOTION_SOURCE_RIGHT_STICK,
                ComposeTouchLayouts.MOTION_SOURCE_RIGHT_DPAD,
                -> ComposeTouchLayouts.MOTION_SOURCE_RIGHT_DPAD
                else -> motionSource
            }
    }

    fun crossDirectionKeys(motionSource: Int): CrossDirectionKeys? =
        when (motionSource) {
            ComposeTouchLayouts.MOTION_SOURCE_DPAD ->
                CrossDirectionKeys(
                    up = KeyEvent.KEYCODE_DPAD_UP,
                    down = KeyEvent.KEYCODE_DPAD_DOWN,
                    left = KeyEvent.KEYCODE_DPAD_LEFT,
                    right = KeyEvent.KEYCODE_DPAD_RIGHT,
                )
            ComposeTouchLayouts.MOTION_SOURCE_DPAD_AND_LEFT_STICK ->
                CrossDirectionKeys(
                    up = ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_UP,
                    down = ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_DOWN,
                    left = ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_LEFT,
                    right = ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_RIGHT,
                )
            ComposeTouchLayouts.MOTION_SOURCE_RIGHT_STICK,
            ComposeTouchLayouts.MOTION_SOURCE_RIGHT_DPAD,
            ->
                CrossDirectionKeys(
                    up = ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_UP,
                    down = ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_DOWN,
                    left = ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_LEFT,
                    right = ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_RIGHT,
                )
            else -> null
        }

    fun crossSourcesForKey(keyCode: Int): List<Int> =
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            -> listOf(ComposeTouchLayouts.MOTION_SOURCE_DPAD)
            ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_UP,
            ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_DOWN,
            ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_LEFT,
            ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_RIGHT,
            -> listOf(ComposeTouchLayouts.MOTION_SOURCE_DPAD_AND_LEFT_STICK)
            ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_UP,
            ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_DOWN,
            ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_LEFT,
            ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_RIGHT,
            -> listOf(ComposeTouchLayouts.MOTION_SOURCE_RIGHT_DPAD)
            else -> emptyList()
        }
}

internal data class AnalogLockSnapshot(
    val progress: Float,
    val lockedX: Float?,
    val lockedY: Float?,
)

internal class AnalogStickLockState {
    private sealed class StickPhase {
        data class Holding(
            val anchorX: Float,
            val anchorY: Float,
            val startedAtMs: Long,
            val progress: Float = 0f,
        ) : StickPhase()

        data class ArmedLocked(
            val lockedX: Float,
            val lockedY: Float,
        ) : StickPhase()

        data class Locked(
            val lockedX: Float,
            val lockedY: Float,
        ) : StickPhase()
    }

    @Volatile
    var enabledSources: Set<Int> = emptySet()
        private set

    private val phases = mutableMapOf<Int, StickPhase>()

    fun hasActiveHold(): Boolean = phases.values.any { it is StickPhase.Holding }

    fun syncEnabledSources(nextSources: Set<Int>): Set<Int> {
        enabledSources = nextSources
        val stale = phases.keys.filter { it !in nextSources }.toSet()
        stale.forEach { phases.remove(it) }
        return stale
    }

    fun snapshotVisuals(): Map<Int, AnalogLockSnapshot> {
        if (phases.isEmpty()) return emptyMap()
        return buildMap {
            phases.forEach { (source, phase) ->
                when (phase) {
                    is StickPhase.Holding -> {
                        if (phase.progress > 0f) {
                            put(source, AnalogLockSnapshot(progress = phase.progress, lockedX = null, lockedY = null))
                        }
                    }
                    is StickPhase.ArmedLocked ->
                        put(source, AnalogLockSnapshot(progress = 1f, lockedX = phase.lockedX, lockedY = phase.lockedY))
                    is StickPhase.Locked ->
                        put(source, AnalogLockSnapshot(progress = 1f, lockedX = phase.lockedX, lockedY = phase.lockedY))
                }
            }
        }
    }

    fun onInput(
        motionSource: Int,
        xAxis: Float,
        yAxis: Float,
        nowMs: Long,
    ): Pair<Float, Float> {
        if (motionSource !in enabledSources) {
            return xAxis to yAxis
        }
        val isFinite = xAxis.isFinite() && yAxis.isFinite()
        val mag = if (isFinite) hypot(xAxis.toDouble(), yAxis.toDouble()).toFloat() else 0f
        val phase = phases[motionSource]

        if (!isFinite) {
            return when (phase) {
                is StickPhase.ArmedLocked -> {
                    phases[motionSource] = StickPhase.Locked(phase.lockedX, phase.lockedY)
                    phase.lockedX to phase.lockedY
                }
                is StickPhase.Locked -> {
                    phase.lockedX to phase.lockedY
                }
                is StickPhase.Holding -> {
                    phases.remove(motionSource)
                    0f to 0f
                }
                null -> 0f to 0f
            }
        }

        if (mag < RELEASE_THRESHOLD) {
            if (phase != null) {
                phases.remove(motionSource)
                return 0f to 0f
            }
            return xAxis to yAxis
        }

        return when (phase) {
            is StickPhase.Locked -> {
                phases.remove(motionSource)
                if (mag >= HOLD_TO_LOCK_MIN_MAGNITUDE) {
                    phases[motionSource] = StickPhase.Holding(xAxis, yAxis, nowMs, progress = 0f)
                }
                xAxis to yAxis
            }
            is StickPhase.ArmedLocked -> {
                val drift = hypot((xAxis - phase.lockedX).toDouble(), (yAxis - phase.lockedY).toDouble()).toFloat()
                if (drift <= HOLD_TO_LOCK_DRIFT_TOLERANCE) {
                    phase.lockedX to phase.lockedY
                } else {
                    phases.remove(motionSource)
                    if (mag >= HOLD_TO_LOCK_MIN_MAGNITUDE) {
                        phases[motionSource] = StickPhase.Holding(xAxis, yAxis, nowMs, progress = 0f)
                    }
                    xAxis to yAxis
                }
            }
            is StickPhase.Holding -> {
                if (mag < HOLD_TO_LOCK_MIN_MAGNITUDE) {
                    phases.remove(motionSource)
                    xAxis to yAxis
                } else {
                    val drift = hypot((xAxis - phase.anchorX).toDouble(), (yAxis - phase.anchorY).toDouble()).toFloat()
                    if (drift > HOLD_TO_LOCK_DRIFT_TOLERANCE) {
                        phases[motionSource] = StickPhase.Holding(xAxis, yAxis, nowMs, progress = 0f)
                        xAxis to yAxis
                    } else {
                        val elapsed = (nowMs - phase.startedAtMs).coerceAtLeast(0L)
                        if (elapsed >= HOLD_TO_LOCK_DURATION_MS) {
                            phases[motionSource] = StickPhase.ArmedLocked(phase.anchorX, phase.anchorY)
                            phase.anchorX to phase.anchorY
                        } else {
                            val progress = (elapsed.toFloat() / HOLD_TO_LOCK_DURATION_MS).coerceIn(0f, 1f)
                            phases[motionSource] = phase.copy(progress = progress)
                            xAxis to yAxis
                        }
                    }
                }
            }
            null -> {
                if (mag >= HOLD_TO_LOCK_MIN_MAGNITUDE) {
                    phases[motionSource] = StickPhase.Holding(xAxis, yAxis, nowMs, progress = 0f)
                }
                xAxis to yAxis
            }
        }
    }

    fun onTick(nowMs: Long): List<Triple<Int, Float, Float>> {
        if (phases.isEmpty()) return emptyList()
        val newlyLocked = mutableListOf<Triple<Int, Float, Float>>()
        val keys = phases.keys.toList()
        keys.forEach { source ->
            val phase = phases[source] as? StickPhase.Holding ?: return@forEach
            val elapsed = (nowMs - phase.startedAtMs).coerceAtLeast(0L)
            if (elapsed >= HOLD_TO_LOCK_DURATION_MS) {
                phases[source] = StickPhase.ArmedLocked(phase.anchorX, phase.anchorY)
                newlyLocked += Triple(source, phase.anchorX, phase.anchorY)
            } else {
                val progress = (elapsed.toFloat() / HOLD_TO_LOCK_DURATION_MS).coerceIn(0f, 1f)
                phases[source] = phase.copy(progress = progress)
            }
        }
        return newlyLocked
    }

    fun clearAll(): Set<Int> {
        val active = phases.keys.toSet()
        phases.clear()
        return active
    }

    companion object {
        const val HOLD_TO_LOCK_DURATION_MS = 1_500L
        const val HOLD_TO_LOCK_MIN_MAGNITUDE = 0.35f
        const val HOLD_TO_LOCK_DRIFT_TOLERANCE = 0.25f
        private const val RELEASE_THRESHOLD = 0.05f
    }
}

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
    private val psxLeftJoystickFlow: Flow<Boolean> = flowOf(false),
    private val swapThreeDsDpadJoystickFlow: Flow<Boolean> = flowOf(false),
) : DefaultLifecycleObserver {
    private val touchControlId = MutableStateFlow(TouchControllerID.GB)
    private val screenOrientation = MutableStateFlow(TouchControllerSettingsManager.Orientation.PORTRAIT)
    private val showEditControls = MutableStateFlow(false)
    private val showAdvancedHudEditor = MutableStateFlow(false)
    private val keypadVisible = MutableStateFlow(false)
    private val activeComboIds = MutableStateFlow<Set<String>>(emptySet())
    private val comboPressedKeys = MutableStateFlow<Set<Id.Key>>(emptySet())
    private val latchedButtonKeys = MutableStateFlow<Set<Id.Key>>(emptySet())
    private val latchHoldProgress = MutableStateFlow<Map<Id.Key, Float>>(emptyMap())
    private val analogLockStates = MutableStateFlow<Map<Id.ContinuousDirection, AnalogLockVisualState>>(emptyMap())
    private val latchState = TouchInputLatchState()
    private val analogLockState = AnalogStickLockState()
    private var holdTickJob: Job? = null
    private val hapticFeedbackMode = MutableStateFlow(HapticFeedbackMode.NONE)
    private val virtualDirectionTracker = VirtualDirectionPadTracker()
    private val virtualTrackerAxes = mutableMapOf<Int, Pair<Float, Float>>()
    private val activeSourcesByLeafKey = mutableMapOf<Int, MutableSet<Int>>()
    private val physicallyHeldSplitKeys = mutableMapOf<Int, MutableSet<Int>>()
    private val suppressedSplitLatchedKeys = mutableSetOf<Int>()
    private val turboJobsByVirtualKey = mutableMapOf<Int, Job>()
    private var colecoKey9Pressed = false
    private var colecoKey0Pressed = false
    private val activeAnalogNumpadKeys = mutableMapOf<Int, Int>()

    @Volatile
    private var currentPsxLeftJoystick: Boolean = false

    @Volatile
    private var currentSwapThreeDsDpadJoystick: Boolean = false

    @Volatile
    private var activeCombosByVirtualKey: Map<Int, TouchControllerSettingsManager.HudComboButtonConfig> = emptyMap()

    private var lastMenuTriggerAtMs = 0L

    override fun onCreate(owner: LifecycleOwner) {
        owner.launchOnState(Lifecycle.State.CREATED) {
            getTouchControllerConfig().safeCollect {
                touchControlId.value = it.touchControllerID
            }
        }
        owner.launchOnState(Lifecycle.State.CREATED) {
            isTouchControllerVisible().safeCollect { visible ->
                if (!visible) {
                    resetVirtualDirections()
                }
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
                combine(
                    touchControllerSettingsManager.observeSettings(touchControlId, orientation, density, insets),
                    psxLeftJoystickFlow.distinctUntilChanged(),
                    swapThreeDsDpadJoystickFlow.distinctUntilChanged(),
                    tilt.getTiltConfiguration().distinctUntilChanged(),
                ) { settings, psxLeftJoystick, swapThreeDsDpadJoystick, _ ->
                    currentPsxLeftJoystick = psxLeftJoystick
                    currentSwapThreeDsDpadJoystick = swapThreeDsDpadJoystick
                    syncActiveCombos(touchControlId, settings)
                    syncToggleModeKeys(touchControlId, settings)
                    syncAnalogLockSources(touchControlId, settings)
                    settings
                }
            }
    }

    fun getActiveComboIds(): Flow<Set<String>> {
        return activeComboIds
    }

    fun getComboPressedKeys(): Flow<Set<Id.Key>> {
        return comboPressedKeys
    }

    fun getLatchedButtonKeys(): Flow<Set<Id.Key>> {
        return latchedButtonKeys
    }

    fun getLatchHoldProgress(): Flow<Map<Id.Key, Float>> {
        return latchHoldProgress
    }

    fun getAnalogLockStates(): Flow<Map<Id.ContinuousDirection, AnalogLockVisualState>> {
        return analogLockStates
    }

    private fun syncAnalogLockSources(
        controllerId: TouchControllerID,
        settings: TouchControllerSettingsManager.Settings?,
    ) {
        val simulatedIds = tilt.getCurrentControlIds()
        val nextSources =
            if (settings != null && settings.customHudEnabled) {
                buildSet {
                    getHudControlSpecs(
                        controllerId,
                        settings,
                        psxLeftJoystick = currentPsxLeftJoystick,
                        swapThreeDsDpadJoystick = currentSwapThreeDsDpadJoystick,
                    ).forEach { spec ->
                        if (!spec.supportsHoldToLock) return@forEach
                        val ov = settings.controlOverrides[spec.id]
                        if (ov?.visible == false || ov?.toggleMode != true) return@forEach
                        val motionSource =
                            when (spec.id) {
                                HudControlIds.LEFT_ANALOG,
                                HudControlIds.LEFT_DPAD,
                                -> ComposeTouchLayouts.MOTION_SOURCE_LEFT_STICK
                                HudControlIds.RIGHT_ANALOG -> ComposeTouchLayouts.MOTION_SOURCE_RIGHT_STICK
                                else -> null
                            }
                        if (motionSource != null && Id.ContinuousDirection(motionSource) !in simulatedIds) {
                            add(motionSource)
                        }
                    }
                }
            } else {
                emptySet()
            }
        val prev = analogLockState.enabledSources
        val staleSources = analogLockState.syncEnabledSources(nextSources)
        if (prev != nextSources) {
            Timber.i(
                "Synced analog hold-to-lock sources for %s (sources=%s)",
                controllerId.name,
                nextSources.sorted().joinToString(","),
            )
        }
        if (staleSources.isNotEmpty()) {
            Timber.d("Resetting %d stale analog lock source(s)", staleSources.size)
            staleSources.forEach { source ->
                handleVirtualInputDirection(source, 0f, 0f)
            }
        }
        publishAnalogLockStates()
        if (!analogLockState.hasActiveHold() && !latchState.hasActiveHold()) {
            stopHoldTicker()
        }
    }

    private fun publishAnalogLockStates() {
        val next =
            analogLockState.snapshotVisuals().entries.associate { (source, raw) ->
                Id.ContinuousDirection(source) to
                    AnalogLockVisualState(
                        progress = raw.progress,
                        lockedOffset =
                            if (raw.lockedX != null && raw.lockedY != null) {
                                Offset(raw.lockedX, raw.lockedY)
                            } else {
                                null
                            },
                    )
            }
        if (analogLockStates.value != next) {
            analogLockStates.value = next
        }
    }

    private fun publishLatchHoldProgress() {
        val next =
            latchState.snapshotHoldProgress().entries.associate { (keyCode, progress) ->
                Id.Key(keyCode) to progress
            }
        if (latchHoldProgress.value != next) {
            latchHoldProgress.value = next
        }
    }

    private fun startHoldTickerIfNeeded() {
        if (!analogLockState.hasActiveHold() && !latchState.hasActiveHold()) {
            stopHoldTicker()
            return
        }
        if (holdTickJob?.isActive == true) return
        holdTickJob =
            scope.launch(Dispatchers.Main.immediate) {
                while (isActive && (analogLockState.hasActiveHold() || latchState.hasActiveHold())) {
                    delay(HOLD_TICK_MS)
                    val nowMs = SystemClock.uptimeMillis()
                    val newlyLocked = analogLockState.onTick(nowMs)
                    newlyLocked.forEach { (source, lx, ly) ->
                        Timber.i("Analog stick locked (source=%d, x=%.2f, y=%.2f)", source, lx, ly)
                        handleVirtualInputDirection(source, lx, ly)
                    }
                    val tickResult = latchState.onTick(nowMs)
                    if (
                        tickResult.newlyLatched.isNotEmpty() ||
                        tickResult.releasedNonCrossKeys.isNotEmpty() ||
                        tickResult.crossSourcesToEmit.isNotEmpty()
                    ) {
                        updateLatchedButtonKeysState()
                        tickResult.releasedNonCrossKeys.forEach { releaseLeafSource(it) }
                        tickResult.crossSourcesToEmit.forEach { emitCombinedCrossDirection(it) }
                        if (tickResult.newlyLatched.isNotEmpty()) {
                            Timber.d("Hold-latched keys=%s", tickResult.newlyLatched.sorted().joinToString(","))
                        }
                    }
                    publishAnalogLockStates()
                    publishLatchHoldProgress()
                }
            }
    }

    private fun stopHoldTicker() {
        holdTickJob?.cancel()
        holdTickJob = null
    }

    private fun handleContinuousAnalogInput(
        motionSource: Int,
        xAxis: Float,
        yAxis: Float,
    ) {
        if (motionSource !in analogLockState.enabledSources) {
            handleVirtualInputDirection(motionSource, xAxis, yAxis)
            return
        }
        val (outX, outY) = analogLockState.onInput(motionSource, xAxis, yAxis, SystemClock.uptimeMillis())
        publishAnalogLockStates()
        startHoldTickerIfNeeded()
        handleVirtualInputDirection(motionSource, outX, outY)
    }

    private fun syncToggleModeKeys(
        controllerId: TouchControllerID,
        settings: TouchControllerSettingsManager.Settings?,
    ) {
        val simulatedIds = tilt.getCurrentControlIds()
        val isKeypadShown =
            keypadVisible.value ||
                settings?.controlOverrides?.get(HudControlIds.BTN_KEYPAD_TOGGLE)?.visible == false
        val nextKeys =
            if (settings != null && settings.customHudEnabled) {
                buildSet {
                    getHudControlSpecs(
                        controllerId,
                        settings,
                        psxLeftJoystick = currentPsxLeftJoystick,
                        swapThreeDsDpadJoystick = currentSwapThreeDsDpadJoystick,
                    ).forEach { spec ->
                        val ov = settings.controlOverrides[spec.id]
                        if (ov?.visible == false) return@forEach
                        if (HudControlIds.isKeypadControlId(spec.id) && !isKeypadShown) return@forEach
                        val isToggleKeySimulated: (Int) -> Boolean = { keyCode ->
                            Id.Key(keyCode) in simulatedIds ||
                                latchState.crossSourcesForKey(keyCode).any {
                                    Id.DiscreteDirection(it) in simulatedIds
                                }
                        }
                        val singleKey = spec.toggleKeyCode
                        if (singleKey != null && ov?.toggleMode == true && !isToggleKeySimulated(singleKey)) {
                            add(singleKey)
                        }
                        if (spec.toggleMembers.isNotEmpty()) {
                            val selectedChildren = ov?.toggleChildIds.orEmpty()
                            spec.toggleMembers.forEach { member ->
                                if (member.childControlId in selectedChildren && !isToggleKeySimulated(member.keyCode)) {
                                    add(member.keyCode)
                                }
                            }
                        }
                    }
                }
            } else {
                emptySet()
            }
        val previousKeys = latchState.toggleModeKeyCodes
        val (nonCrossToRelease, crossSourcesToEmit) = latchState.syncToggleModeKeys(nextKeys)
        if (previousKeys != nextKeys) {
            Timber.i(
                "Synced toggle-mode keys for %s (count=%d, keys=%s)",
                controllerId.name,
                nextKeys.size,
                nextKeys.sorted().joinToString(","),
            )
        }
        publishLatchHoldProgress()
        if (!analogLockState.hasActiveHold() && !latchState.hasActiveHold()) {
            stopHoldTicker()
        }
        if (nonCrossToRelease.isNotEmpty() || crossSourcesToEmit.isNotEmpty()) {
            Timber.d(
                "Releasing stale latched keys (buttons=%d, crossSources=%d)",
                nonCrossToRelease.size,
                crossSourcesToEmit.size,
            )
            updateLatchedButtonKeysState()
            nonCrossToRelease.forEach { releaseLeafSource(it) }
            crossSourcesToEmit.forEach { source ->
                emitCombinedCrossDirection(source)
            }
        }
    }

    private fun updateLatchedButtonKeysState() {
        val next = latchState.snapshotLatchedKeyCodes().mapTo(mutableSetOf()) { Id.Key(it) }
        if (latchedButtonKeys.value != next) {
            latchedButtonKeys.value = next
        }
    }

    private fun handleDiscreteCrossInput(
        motionSource: Int,
        xAxis: Float,
        yAxis: Float,
    ) {
        val before = latchState.snapshotLatchedKeyCodes()
        val (mergedX, mergedY) = latchState.handleDiscreteCross(motionSource, xAxis, yAxis, SystemClock.uptimeMillis())
        val after = latchState.snapshotLatchedKeyCodes()
        if (before != after) {
            updateLatchedButtonKeysState()
            Timber.d("D-Pad latch updated (source=%d, latched=%s)", motionSource, after.sorted().joinToString(","))
        }
        publishLatchHoldProgress()
        startHoldTickerIfNeeded()
        emitCombinedCrossDirection(motionSource, fallbackAxes = mergedX to mergedY)
    }

    private fun emitCombinedCrossDirection(
        motionSource: Int,
        fallbackAxes: Pair<Float, Float>? = null,
    ) {
        val canonical = TouchInputLatchState.canonicalCrossSource(motionSource)
        val combo = virtualTrackerAxes[canonical]
        val (outX, outY) =
            when {
                combo != null && (combo.first != 0f || combo.second != 0f) ->
                    latchState.computeCrossAxesWithCombo(canonical, combo.first, combo.second)
                fallbackAxes != null -> fallbackAxes
                else -> latchState.computeMergedCross(canonical)
            }
        handleVirtualInputDirection(canonical, outX, outY)
    }

    private fun syncActiveCombos(
        controllerId: TouchControllerID,
        settings: TouchControllerSettingsManager.Settings?,
    ) {
        val nextMap =
            if (settings != null && settings.customHudEnabled && settings.comboButtons.isNotEmpty()) {
                sanitizeComboButtons(controllerId, settings.comboButtons).mapNotNull { combo ->
                    val slotIndex = HudControlIds.comboSlotIndex(combo.id) ?: return@mapNotNull null
                    ComposeTouchLayouts.comboVirtualKey(slotIndex) to combo
                }.toMap()
            } else {
                emptyMap()
            }
        val previousMap = activeCombosByVirtualKey
        if (previousMap != nextMap) {
            previousMap.forEach { (virtualKey, prevCombo) ->
                val updated = nextMap[virtualKey]
                if (updated == null || updated != prevCombo) {
                    stopTurboJob(virtualKey)
                    releaseLeafSource(virtualKey)
                    if (prevCombo.id in activeComboIds.value) {
                        activeComboIds.value = activeComboIds.value - prevCombo.id
                    }
                }
            }
            activeCombosByVirtualKey = nextMap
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
        syncActiveCombos(controller, touchControllerSettings)
        syncToggleModeKeys(controller, touchControllerSettings)
        syncAnalogLockSources(controller, touchControllerSettings)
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
        syncActiveCombos(controller, null)
        syncToggleModeKeys(controller, null)
        syncAnalogLockSources(controller, null)
        touchControllerSettingsManager.updateCachedSettings(controller, orientation, null)
        scope.launch {
            touchControllerSettingsManager.resetSettings(
                controller,
                orientation,
            )
        }
    }

    fun clearCustomViewportIfSet() {
        val controller = touchControlId.value
        val orientation = screenOrientation.value
        val current = touchControllerSettingsManager.getStoredSettings(controller, orientation) ?: return
        if (current.customViewport == null) return
        updateTouchControllerSettings(current.copy(customViewport = null))
    }

    fun updateScreenOrientation(orientation: TouchControllerSettingsManager.Orientation) {
        if (screenOrientation.value != orientation) {
            resetVirtualDirections()
            screenOrientation.value = orientation
        }
    }

    fun isTouchControllerVisible(): Flow<Boolean> {
        return inputs.getEnabledInputDevices()
            .map { it.isEmpty() }
            .distinctUntilChanged()
    }

    fun isTouchControllerVisibleNow(): Boolean {
        return inputs.isTouchControllerVisibleNow()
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

        if (events.any { it.isPressOf(ComposeTouchLayouts.VIRTUAL_KEY_QUICK_SAVE) }) {
            sideEffects.saveQuickSave()
        }
        if (events.any { it.isPressOf(ComposeTouchLayouts.VIRTUAL_KEY_QUICK_LOAD) }) {
            sideEffects.loadQuickSave()
        }

        val buttonEvents = events.filterIsInstance<InputEvent.Button>()
        val hasDuplicateButtonId =
            buttonEvents.size > 1 && buttonEvents.mapTo(mutableSetOf()) { it.id }.size < buttonEvents.size
        if (hasDuplicateButtonId) {
            buttonEvents.forEach { handleVirtualInputButton(it) }
        } else {
            buttonEvents.filter { it.pressed }.forEach { handleVirtualInputButton(it) }
            buttonEvents.filter { !it.pressed }.forEach { handleVirtualInputButton(it) }
        }

        events.forEach { event ->
            when (event) {
                is InputEvent.Button -> Unit

                is InputEvent.DiscreteDirection -> {
                    handleDiscreteCrossInput(event.id, event.direction.x, -event.direction.y)
                }

                is InputEvent.ContinuousDirection -> {
                    handleContinuousAnalogInput(event.id, event.direction.x, -event.direction.y)
                }
            }
        }
    }

    private fun onMenuPressed(pressed: Boolean) {
        if (!pressed) return
        val nowMs = SystemClock.uptimeMillis()
        if (nowMs - lastMenuTriggerAtMs < MENU_TAP_DEBOUNCE_MS) return
        lastMenuTriggerAtMs = nowMs
        sideEffects.showMenu(tilt, inputs)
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

    private fun InputEvent.isPressOf(keyCode: Int): Boolean =
        this is InputEvent.Button && id == keyCode && pressed

    private fun onScreenshotPressed(pressed: Boolean) {
        if (pressed) {
            sideEffects.captureScreenshot()
        }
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

    fun resetVirtualDirections(preserveSpeedLongPress: Boolean = false) {
        fastForwardJob?.cancel()
        fastForwardJob = null
        if (!preserveSpeedLongPress) {
            fastForwardLongPressTriggered = false
        }
        rewindLongPressJob?.cancel()
        rewindLongPressJob = null
        if (!preserveSpeedLongPress) {
            rewindLongPressTriggered = false
        }
        if (rewindVirtualPressed) {
            rewindVirtualPressed = false
            sideEffects.sendRewindInput(false)
        }
        releaseAllVirtualKeys()
        virtualDirectionTracker.resetAll().forEach { update ->
            val canonical = TouchInputLatchState.canonicalCrossSource(update.motionSource)
            virtualTrackerAxes.remove(canonical)
            emitCombinedCrossDirection(canonical)
        }
        if (virtualTrackerAxes.isNotEmpty()) {
            val remainingSources = virtualTrackerAxes.keys.toList()
            virtualTrackerAxes.clear()
            remainingSources.forEach { source ->
                emitCombinedCrossDirection(source)
            }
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

    private fun updateComboPressedKeysState() {
        val nextKeys =
            activeSourcesByLeafKey.entries
                .filter { (_, sources) ->
                    sources.any { ComposeTouchLayouts.comboSlotIndexFromVirtualKey(it) != null }
                }
                .map { (leafKey, _) -> Id.Key(leafKey) }
                .toSet()
        if (comboPressedKeys.value != nextKeys) {
            comboPressedKeys.value = nextKeys
        }
    }

    private fun acquireLeafKeys(
        sourceId: Int,
        targetKeys: List<Int>,
    ) {
        targetKeys.forEach { targetKey ->
            val sources = activeSourcesByLeafKey.getOrPut(targetKey) { mutableSetOf() }
            val wasInactive = sources.isEmpty() || suppressedSplitLatchedKeys.remove(targetKey)
            sources.add(sourceId)
            if (wasInactive) {
                dispatchLeafKeyEvent(targetKey, true)
            }
        }
        if (ComposeTouchLayouts.comboSlotIndexFromVirtualKey(sourceId) != null) {
            updateComboPressedKeysState()
        }
    }

    private fun releaseLeafSource(sourceId: Int) {
        val iterator = activeSourcesByLeafKey.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.value.remove(sourceId) && entry.value.isEmpty()) {
                val targetKey = entry.key
                iterator.remove()
                if (!suppressedSplitLatchedKeys.remove(targetKey)) {
                    dispatchLeafKeyEvent(targetKey, false)
                }
            }
        }
        if (ComposeTouchLayouts.comboSlotIndexFromVirtualKey(sourceId) != null) {
            updateComboPressedKeysState()
        }
    }

    private fun releaseHeldSplitKey(
        keyCode: Int,
        sourceId: Int,
    ): Boolean {
        val sources = physicallyHeldSplitKeys[keyCode] ?: return true
        sources.remove(sourceId)
        if (sources.isNotEmpty()) return false
        physicallyHeldSplitKeys.remove(keyCode)
        return true
    }

    private fun suppressOppositeLatchedSplitKey(
        keyCode: Int,
        sourceId: Int = keyCode,
    ) {
        if (latchState.crossSourcesForKey(keyCode).isEmpty()) return
        physicallyHeldSplitKeys.getOrPut(keyCode) { mutableSetOf() }.add(sourceId)
        val opposite = latchState.oppositeCrossKey(keyCode) ?: return
        if (opposite in physicallyHeldSplitKeys) return
        if (opposite !in latchState.snapshotLatchedKeyCodes()) return
        if (activeSourcesByLeafKey[opposite] != setOf(opposite)) return
        if (suppressedSplitLatchedKeys.add(opposite)) {
            dispatchLeafKeyEvent(opposite, false, emitCrossDirection = false)
        }
    }

    private fun restoreSuppressedOppositeSplitKey(
        keyCode: Int,
        sourceId: Int = keyCode,
    ) {
        if (latchState.crossSourcesForKey(keyCode).isEmpty()) return
        if (!releaseHeldSplitKey(keyCode, sourceId)) return
        val opposite = latchState.oppositeCrossKey(keyCode) ?: return
        if (!suppressedSplitLatchedKeys.remove(opposite)) return
        if (opposite in latchState.snapshotLatchedKeyCodes() && opposite in activeSourcesByLeafKey[opposite].orEmpty()) {
            dispatchLeafKeyEvent(opposite, true)
        }
    }

    private fun stopTurboJob(virtualKey: Int) {
        turboJobsByVirtualKey.remove(virtualKey)?.cancel()
    }

    private fun stopAllTurboJobs() {
        if (turboJobsByVirtualKey.isNotEmpty()) {
            val jobs = turboJobsByVirtualKey.values.toList()
            turboJobsByVirtualKey.clear()
            jobs.forEach { it.cancel() }
        }
    }

    private fun startTurboJob(
        virtualKey: Int,
        combo: TouchControllerSettingsManager.HudComboButtonConfig,
    ) {
        stopTurboJob(virtualKey)
        val halfPeriodMs = turboHalfPeriodMillis(combo.turboSpeed)
        val memberKeys = combo.memberKeys
        turboJobsByVirtualKey[virtualKey] =
            scope.launch(Dispatchers.Main.immediate) {
                var nextEdgeMs = SystemClock.uptimeMillis()
                var pressed = false
                try {
                    while (isActive) {
                        pressed = !pressed
                        if (pressed) {
                            acquireLeafKeys(virtualKey, memberKeys)
                        } else {
                            releaseLeafSource(virtualKey)
                        }
                        nextEdgeMs += retroGameView.scaleToGameTime(halfPeriodMs)
                        val sleepMs = nextEdgeMs - SystemClock.uptimeMillis()
                        if (sleepMs > 0L) {
                            delay(sleepMs)
                        } else {
                            nextEdgeMs = SystemClock.uptimeMillis()
                            delay(1L)
                        }
                    }
                } finally {
                    releaseLeafSource(virtualKey)
                }
            }
    }

    private fun releaseAllVirtualKeys() {
        stopAllTurboJobs()
        stopHoldTicker()
        val activeCrossSources = latchState.clearAll()
        if (latchedButtonKeys.value.isNotEmpty()) {
            Timber.d("Clearing %d latched toggle key(s)", latchedButtonKeys.value.size)
        }
        updateLatchedButtonKeysState()
        publishLatchHoldProgress()
        physicallyHeldSplitKeys.clear()
        suppressedSplitLatchedKeys.clear()
        if (activeSourcesByLeafKey.isNotEmpty()) {
            val activeKeys = activeSourcesByLeafKey.keys.toList()
            activeSourcesByLeafKey.clear()
            activeKeys.forEach { targetKey ->
                dispatchLeafKeyEvent(targetKey, false)
            }
        }
        if (activeComboIds.value.isNotEmpty()) {
            activeComboIds.value = emptySet()
        }
        if (comboPressedKeys.value.isNotEmpty()) {
            comboPressedKeys.value = emptySet()
        }
        activeCrossSources.forEach { source ->
            emitCombinedCrossDirection(source)
        }
        val activeAnalogSources = analogLockState.clearAll()
        if (activeAnalogSources.isNotEmpty()) {
            Timber.d("Clearing %d analog lock/hold source(s)", activeAnalogSources.size)
        }
        publishAnalogLockStates()
        activeAnalogSources.forEach { source ->
            handleVirtualInputDirection(source, 0f, 0f)
        }
    }

    private fun handleVirtualInputButton(event: InputEvent.Button) {
        when (event.id) {
            KeyEvent.KEYCODE_BUTTON_MODE,
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
            ComposeTouchLayouts.VIRTUAL_KEY_SCREENSHOT,
            ComposeTouchLayouts.VIRTUAL_KEY_QUICK_SAVE,
            ComposeTouchLayouts.VIRTUAL_KEY_QUICK_LOAD,
            -> return
            KeyEvent.KEYCODE_MEDIA_REWIND -> {
                rewindVirtualPressed = event.pressed
                return
            }
            ComposeTouchLayouts.VIRTUAL_KEY_COLECO_KEYPAD_TOGGLE,
            ComposeTouchLayouts.VIRTUAL_KEY_ATARI5200_KEYPAD_TOGGLE,
            ComposeTouchLayouts.VIRTUAL_KEY_JAGUAR_KEYPAD_TOGGLE,
            ComposeTouchLayouts.VIRTUAL_KEY_J2ME_KEYPAD_TOGGLE,
            -> {
                if (event.pressed) {
                    keypadVisible.value = !keypadVisible.value
                    val controller = touchControlId.value
                    syncToggleModeKeys(
                        controller,
                        touchControllerSettingsManager.getStoredSettings(controller, screenOrientation.value),
                    )
                }
                return
            }
        }

        val diagonalKeys = ComposeTouchLayouts.diagonalKeys(event.id)
        if (diagonalKeys != null) {
            if (event.pressed) {
                diagonalKeys.forEach { suppressOppositeLatchedSplitKey(it, event.id) }
                acquireLeafKeys(event.id, diagonalKeys)
            } else {
                releaseLeafSource(event.id)
                diagonalKeys.forEach { restoreSuppressedOppositeSplitKey(it, event.id) }
            }
            return
        }

        if (ComposeTouchLayouts.comboSlotIndexFromVirtualKey(event.id) != null) {
            val combo = activeCombosByVirtualKey[event.id]
            if (combo == null) {
                if (!event.pressed) {
                    stopTurboJob(event.id)
                    releaseLeafSource(event.id)
                }
                return
            }
            when (combo.effectiveTriggerMode) {
                TouchControllerSettingsManager.HudComboHoldMode.HOLD -> {
                    if (combo.isTurboEnabled) {
                        if (event.pressed) {
                            startTurboJob(event.id, combo)
                        } else {
                            stopTurboJob(event.id)
                            releaseLeafSource(event.id)
                        }
                    } else {
                        if (event.pressed) {
                            acquireLeafKeys(event.id, combo.memberKeys)
                        } else {
                            releaseLeafSource(event.id)
                        }
                    }
                }
                TouchControllerSettingsManager.HudComboHoldMode.TOGGLE -> {
                    if (event.pressed) {
                        if (combo.id in activeComboIds.value) {
                            activeComboIds.value = activeComboIds.value - combo.id
                            stopTurboJob(event.id)
                            releaseLeafSource(event.id)
                        } else {
                            activeComboIds.value = activeComboIds.value + combo.id
                            if (combo.isTurboEnabled) {
                                startTurboJob(event.id, combo)
                            } else {
                                acquireLeafKeys(event.id, combo.memberKeys)
                            }
                        }
                    }
                }
                TouchControllerSettingsManager.HudComboHoldMode.TURBO -> Unit
            }
            return
        }

        when (latchState.handleButton(event.id, event.pressed, SystemClock.uptimeMillis())) {
            LatchButtonResult.HOLD_STARTED -> {
                Timber.d("Latch hold started key=%d", event.id)
                suppressOppositeLatchedSplitKey(event.id)
                acquireLeafKeys(event.id, listOf(event.id))
                publishLatchHoldProgress()
                startHoldTickerIfNeeded()
                return
            }
            LatchButtonResult.HOLD_RELEASED -> {
                Timber.d("Latch hold cancelled key=%d", event.id)
                releaseLeafSource(event.id)
                restoreSuppressedOppositeSplitKey(event.id)
                publishLatchHoldProgress()
                startHoldTickerIfNeeded()
                return
            }
            LatchButtonResult.UNLATCHED -> {
                updateLatchedButtonKeysState()
                publishLatchHoldProgress()
                releaseLeafSource(event.id)
                Timber.d("Unlatched toggle key=%d", event.id)
                return
            }
            LatchButtonResult.CONSUME_RELEASE -> {
                if (!event.pressed) {
                    releaseHeldSplitKey(event.id, event.id)
                }
                return
            }
            LatchButtonResult.RELEASED_STALE -> {
                updateLatchedButtonKeysState()
                publishLatchHoldProgress()
                releaseLeafSource(event.id)
                restoreSuppressedOppositeSplitKey(event.id)
                Timber.d("Released stale latched key=%d", event.id)
                return
            }
            LatchButtonResult.NOT_TOGGLED -> Unit
        }

        if (event.pressed) {
            suppressOppositeLatchedSplitKey(event.id)
            acquireLeafKeys(event.id, listOf(event.id))
        } else {
            releaseLeafSource(event.id)
            restoreSuppressedOppositeSplitKey(event.id)
        }
    }

    private fun dispatchLeafKeyEvent(
        keyCode: Int,
        pressed: Boolean,
        emitCrossDirection: Boolean = true,
    ) {
        when (keyCode) {
            ComposeTouchLayouts.VIRTUAL_KEY_COLECO_9 -> {
                colecoKey9Pressed = pressed
                updateColecoAnalogKeypad()
                return
            }
            ComposeTouchLayouts.VIRTUAL_KEY_COLECO_0 -> {
                colecoKey0Pressed = pressed
                updateColecoAnalogKeypad()
                return
            }
        }
        ANALOG_KEYPAD_BINDINGS[keyCode]?.let { binding ->
            if (pressed) {
                activeAnalogNumpadKeys[binding.motionSource] = keyCode
                retroGameView.retroGameView?.sendMotionEvent(binding.motionSource, binding.xAxis, binding.yAxis)
            } else if (activeAnalogNumpadKeys[binding.motionSource] == keyCode) {
                activeAnalogNumpadKeys.remove(binding.motionSource)
                retroGameView.retroGameView?.sendMotionEvent(binding.motionSource, 0f, 0f)
            }
            return
        }
        val directionUpdate = virtualDirectionTracker.onKeyEvent(keyCode, pressed)
        if (directionUpdate != null) {
            val canonical = TouchInputLatchState.canonicalCrossSource(directionUpdate.motionSource)
            if (directionUpdate.xAxis == 0f && directionUpdate.yAxis == 0f) {
                virtualTrackerAxes.remove(canonical)
            } else {
                virtualTrackerAxes[canonical] = directionUpdate.xAxis to directionUpdate.yAxis
            }
            if (emitCrossDirection) {
                emitCombinedCrossDirection(canonical)
            }
            return
        }
        val action = if (pressed) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP
        retroGameView.retroGameView?.sendKeyEvent(action, keyCode)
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
        private const val MENU_TAP_DEBOUNCE_MS = 350L
        private const val HOLD_TICK_MS = 50L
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
