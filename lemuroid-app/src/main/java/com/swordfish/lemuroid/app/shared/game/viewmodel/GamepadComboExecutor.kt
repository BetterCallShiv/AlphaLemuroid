package com.swordfish.lemuroid.app.shared.game.viewmodel

import android.os.SystemClock
import android.view.KeyEvent
import com.swordfish.lemuroid.app.shared.input.GamepadComboMapping
import com.swordfish.lemuroid.app.shared.input.GamepadComboTriggerMode
import com.swordfish.lemuroid.app.shared.input.InputKey
import com.swordfish.lemuroid.app.shared.input.JavaPhoneKeys
import com.swordfish.lemuroid.app.shared.input.RetroKey
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.touchinput.radial.layouts.shared.VirtualDirectionPadTracker
import com.swordfish.touchinput.radial.settings.turboHalfPeriodMillis
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

internal class GamepadComboExecutor(
    private val retroGameView: GameViewModelRetroGameView,
    private val scope: CoroutineScope,
    private val phoneKeys: PhoneKeyTranslator? = null,
) {
    private sealed interface SourceId {
        data class NormalKey(val rawKeyCode: Int) : SourceId

        data class ComboHold(val comboId: String) : SourceId

        data class ComboToggle(val comboId: String) : SourceId

        data class ComboTurbo(val comboId: String) : SourceId
    }

    private data class PortKey(val port: Int, val keyCode: Int)

    private data class PortComboKey(val port: Int, val comboId: String)

    private data class ActiveComboState(val mapping: GamepadComboMapping)

    private sealed interface PendingEmission {
        data class Key(val port: Int, val keyCode: Int, val down: Boolean) : PendingEmission

        data class RightAnalog(val port: Int, val xAxis: Float, val yAxis: Float) : PendingEmission
    }

    private val lock = Any()
    private val activeSourcesByLeafKey = mutableMapOf<PortKey, MutableSet<SourceId>>()
    private val rightDirectionTrackersByPort = mutableMapOf<Int, VirtualDirectionPadTracker>()
    private val activeToggleCombos = mutableMapOf<PortComboKey, ActiveComboState>()
    private val activeHoldCombos = mutableMapOf<PortComboKey, ActiveComboState>()
    private val turboJobs = mutableMapOf<PortComboKey, Job>()
    private val comboRightAxesByPort = mutableMapOf<Int, Pair<Float, Float>>()
    private val physicalRightAxesByPort = mutableMapOf<Int, Pair<Float, Float>>()

    fun resolveRightStick(
        port: Int,
        physicalX: Float,
        physicalY: Float,
    ): Pair<Float, Float> =
        synchronized(lock) {
            physicalRightAxesByPort[port] = physicalX to physicalY
            mergeRightAxesLocked(port)
        }

    fun sendRightStick(
        port: Int,
        xAxis: Float,
        yAxis: Float,
        bindings: Map<InputKey, RetroKey> = emptyMap(),
    ) {
        val gameView = retroGameView.retroGameView ?: return
        if (phoneKeys == null || port != 0) {
            gameView.sendMotionEvent(GLRetroView.MOTION_SOURCE_ANALOG_RIGHT, xAxis, yAxis, port)
            return
        }
        phoneKeys.updateStick(xAxis, yAxis, bindings).forEach { (keyCode, pressed) ->
            val action = if (pressed) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP
            gameView.sendKeyEvent(action, keyCode, port)
        }
    }

    fun onNormalKey(
        port: Int,
        rawKeyCode: Int,
        boundKeyCode: Int,
        down: Boolean,
    ) {
        if (boundKeyCode == KeyEvent.KEYCODE_UNKNOWN || boundKeyCode == JavaPhoneKeys.NO_KEY) return
        val emissions =
            synchronized(lock) {
                val sourceId = SourceId.NormalKey(rawKeyCode)
                if (down) {
                    acquireLeafKeysLocked(port, sourceId, listOf(boundKeyCode))
                } else {
                    releaseLeafSourceLocked(port, sourceId)
                }
            }
        emitAll(emissions)
    }

    fun onComboPhysicalEdge(
        port: Int,
        combo: GamepadComboMapping,
        down: Boolean,
    ) {
        val outputs = combo.normalizedOutputs
        if (outputs.isEmpty()) return

        val key = PortComboKey(port, combo.id)
        when (combo.triggerMode) {
            GamepadComboTriggerMode.HOLD -> {
                if (combo.turboEnabled) {
                    if (down) {
                        synchronized(lock) {
                            activeHoldCombos[key] = ActiveComboState(combo)
                        }
                        startTurboJob(port, combo, SourceId.ComboTurbo(combo.id))
                    } else {
                        stopTurboJob(key)
                        val emissions =
                            synchronized(lock) {
                                activeHoldCombos.remove(key)
                                releaseLeafSourceLocked(port, SourceId.ComboTurbo(combo.id))
                            }
                        emitAll(emissions)
                    }
                } else {
                    val emissions =
                        synchronized(lock) {
                            val sourceId = SourceId.ComboHold(combo.id)
                            if (down) {
                                activeHoldCombos[key] = ActiveComboState(combo)
                                acquireLeafKeysLocked(port, sourceId, outputs)
                            } else {
                                activeHoldCombos.remove(key)
                                releaseLeafSourceLocked(port, sourceId)
                            }
                        }
                    emitAll(emissions)
                }
            }

            GamepadComboTriggerMode.TOGGLE -> {
                if (!down) return
                var shouldStartTurbo = false
                var shouldStopTurbo = false
                val emissions =
                    synchronized(lock) {
                        if (activeToggleCombos.containsKey(key)) {
                            activeToggleCombos.remove(key)
                            shouldStopTurbo = true
                            releaseLeafSourceLocked(port, SourceId.ComboToggle(combo.id)) +
                                releaseLeafSourceLocked(port, SourceId.ComboTurbo(combo.id))
                        } else {
                            activeToggleCombos[key] = ActiveComboState(combo)
                            if (combo.turboEnabled) {
                                shouldStartTurbo = true
                                emptyList()
                            } else {
                                acquireLeafKeysLocked(port, SourceId.ComboToggle(combo.id), outputs)
                            }
                        }
                    }
                if (shouldStopTurbo) {
                    stopTurboJob(key)
                }
                emitAll(emissions)
                if (shouldStartTurbo) {
                    startTurboJob(port, combo, SourceId.ComboTurbo(combo.id))
                }
            }
        }
    }

    fun undoComboPress(
        port: Int,
        combo: GamepadComboMapping,
    ) {
        when (combo.triggerMode) {
            GamepadComboTriggerMode.HOLD -> onComboPhysicalEdge(port, combo, down = false)
            GamepadComboTriggerMode.TOGGLE -> onComboPhysicalEdge(port, combo, down = true)
        }
    }

    fun syncMappings(activeCombosByPort: Map<Int, Map<String, GamepadComboMapping>>) {
        val jobsToCancel = mutableListOf<Job>()
        val emissions = mutableListOf<PendingEmission>()
        synchronized(lock) {
            val staleKeys =
                (activeToggleCombos.keys + activeHoldCombos.keys + turboJobs.keys).distinct().filter { key ->
                    val current = activeCombosByPort[key.port]?.get(key.comboId)
                    val activeSnapshot = activeToggleCombos[key] ?: activeHoldCombos[key]
                    current == null || !current.isBound || current != activeSnapshot?.mapping
                }
            for (key in staleKeys) {
                activeToggleCombos.remove(key)
                activeHoldCombos.remove(key)
                turboJobs.remove(key)?.let(jobsToCancel::add)
                emissions += releaseLeafSourceLocked(key.port, SourceId.ComboHold(key.comboId))
                emissions += releaseLeafSourceLocked(key.port, SourceId.ComboToggle(key.comboId))
                emissions += releaseLeafSourceLocked(key.port, SourceId.ComboTurbo(key.comboId))
            }
        }
        jobsToCancel.forEach { it.cancel() }
        emitAll(emissions)
    }

    fun releaseAll() {
        val jobsToCancel: List<Job>
        val emissions = mutableListOf<PendingEmission>()
        synchronized(lock) {
            jobsToCancel = turboJobs.values.toList()
            turboJobs.clear()
            activeToggleCombos.clear()
            activeHoldCombos.clear()
            val heldKeys = activeSourcesByLeafKey.keys.toList()
            activeSourcesByLeafKey.clear()
            for (portKey in heldKeys) {
                if (isRightStickKey(portKey.port, portKey.keyCode)) {
                    val tracker = rightDirectionTrackersByPort.getOrPut(portKey.port) { VirtualDirectionPadTracker() }
                    tracker.onKeyEvent(portKey.keyCode, false)?.let { update ->
                        emissions += rightAnalogEmissionLocked(portKey.port, update.xAxis, update.yAxis)
                    }
                } else {
                    emissions += PendingEmission.Key(portKey.port, portKey.keyCode, down = false)
                }
            }
            rightDirectionTrackersByPort.forEach { (port, tracker) ->
                tracker.resetAll().forEach { update ->
                    emissions += rightAnalogEmissionLocked(port, update.xAxis, update.yAxis)
                }
            }
            comboRightAxesByPort.clear()
            if (phoneKeys != null) {
                physicalRightAxesByPort.clear()
            }
        }
        jobsToCancel.forEach { it.cancel() }
        emitAll(emissions)
        if (phoneKeys != null) {
            sendRightStick(0, 0f, 0f)
        }
    }

    private fun startTurboJob(
        port: Int,
        combo: GamepadComboMapping,
        sourceId: SourceId,
    ) {
        val key = PortComboKey(port, combo.id)
        val outputs = combo.normalizedOutputs
        if (outputs.isEmpty()) return
        val halfPeriodMs = turboHalfPeriodMillis(combo.turboSpeed)
        val job =
            scope.launch(Dispatchers.Main.immediate) {
                var nextEdgeMs = SystemClock.uptimeMillis()
                var pressed = false
                try {
                    while (isActive) {
                        pressed = !pressed
                        val emissions =
                            synchronized(lock) {
                                val stillActive =
                                    activeHoldCombos.containsKey(key) || activeToggleCombos.containsKey(key)
                                if (!stillActive) {
                                    emptyList()
                                } else if (pressed) {
                                    acquireLeafKeysLocked(port, sourceId, outputs)
                                } else {
                                    releaseLeafSourceLocked(port, sourceId)
                                }
                            }
                        emitAll(emissions)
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
                    val cleanup =
                        synchronized(lock) {
                            releaseLeafSourceLocked(port, sourceId)
                        }
                    emitAll(cleanup)
                }
            }
        synchronized(lock) {
            turboJobs.remove(key)?.cancel()
            turboJobs[key] = job
        }
    }

    private fun stopTurboJob(key: PortComboKey) {
        val job = synchronized(lock) { turboJobs.remove(key) }
        job?.cancel()
    }

    private fun acquireLeafKeysLocked(
        port: Int,
        sourceId: SourceId,
        targetKeys: List<Int>,
    ): List<PendingEmission> {
        val emissions = mutableListOf<PendingEmission>()
        for (targetKey in targetKeys) {
            val portKey = PortKey(port, targetKey)
            val sources = activeSourcesByLeafKey.getOrPut(portKey) { mutableSetOf() }
            val wasEmpty = sources.isEmpty()
            sources.add(sourceId)
            if (wasEmpty) {
                emissions += edgeEmissionLocked(port, targetKey, down = true)
            }
        }
        return emissions
    }

    private fun releaseLeafSourceLocked(
        port: Int,
        sourceId: SourceId,
    ): List<PendingEmission> {
        val emissions = mutableListOf<PendingEmission>()
        val iterator = activeSourcesByLeafKey.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.key.port != port) continue
            if (entry.value.remove(sourceId) && entry.value.isEmpty()) {
                val targetKey = entry.key.keyCode
                iterator.remove()
                emissions += edgeEmissionLocked(port, targetKey, down = false)
            }
        }
        return emissions
    }

    private fun edgeEmissionLocked(
        port: Int,
        targetKey: Int,
        down: Boolean,
    ): PendingEmission {
        if (isRightStickKey(port, targetKey)) {
            val tracker = rightDirectionTrackersByPort.getOrPut(port) { VirtualDirectionPadTracker() }
            val update = tracker.onKeyEvent(targetKey, down)
            if (update != null) {
                return rightAnalogEmissionLocked(port, update.xAxis, update.yAxis)
            }
        }
        return PendingEmission.Key(port, targetKey, down)
    }

    private fun isRightStickKey(
        port: Int,
        keyCode: Int,
    ): Boolean = (phoneKeys == null || port != 0) && GamepadComboMapping.isRightDpadVirtualKey(keyCode)

    private fun rightAnalogEmissionLocked(
        port: Int,
        comboX: Float,
        comboY: Float,
    ): PendingEmission {
        comboRightAxesByPort[port] = comboX to comboY
        val (x, y) = mergeRightAxesLocked(port)
        return PendingEmission.RightAnalog(port, x, y)
    }

    private fun mergeRightAxesLocked(port: Int): Pair<Float, Float> {
        val (physicalX, physicalY) = physicalRightAxesByPort[port] ?: (0f to 0f)
        val (comboX, comboY) = comboRightAxesByPort[port] ?: (0f to 0f)
        val x = if (abs(comboX) > abs(physicalX)) comboX else physicalX
        val y = if (abs(comboY) > abs(physicalY)) comboY else physicalY
        return x to y
    }

    private fun emitAll(emissions: List<PendingEmission>) {
        if (emissions.isEmpty()) return
        val gameView = retroGameView.retroGameView ?: return
        for (emission in emissions) {
            when (emission) {
                is PendingEmission.Key -> {
                    val action = if (emission.down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP
                    val keyCode =
                        if (emission.port == 0) {
                            phoneKeys?.translateButton(emission.keyCode) ?: emission.keyCode
                        } else {
                            emission.keyCode
                        }
                    gameView.sendKeyEvent(action, keyCode, emission.port)
                }
                is PendingEmission.RightAnalog -> sendRightStick(emission.port, emission.xAxis, emission.yAxis)
            }
        }
    }
}
