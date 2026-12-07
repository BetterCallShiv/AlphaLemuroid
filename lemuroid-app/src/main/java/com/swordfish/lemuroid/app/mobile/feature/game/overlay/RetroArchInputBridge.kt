package com.swordfish.lemuroid.app.mobile.feature.game.overlay

import android.view.KeyEvent
import com.swordfish.libretrodroid.GLRetroView

interface RetroArchOverlayActionHandler {
    fun sendOverlayKeyEvent(
        action: Int,
        keyCode: Int,
    )

    fun sendOverlayMotionEvent(
        motionSource: Int,
        xAxis: Float,
        yAxis: Float,
    )

    fun onOverlayMenuToggle()

    fun onOverlayToggleFastForward()

    fun onOverlayHoldFastForward(pressed: Boolean)

    fun onOverlayRewind(pressed: Boolean)

    fun onOverlaySaveState()

    fun onOverlayLoadState()

    fun onOverlayStateSlotDelta(delta: Int)

    fun onOverlayShaderDelta(delta: Int)

    fun onOverlayToggleAudioMute()

    fun onOverlayToggleFps()

    fun onOverlayDiskDelta(delta: Int)

    fun onOverlayScreenshot()

    fun onOverlayReset()

    fun onOverlayExitEmulator()

    fun onOverlayVolumeDelta(delta: Int)
}

class RetroArchInputBridge(
    private val handler: RetroArchOverlayActionHandler,
) {
    private val activeKeySources = HashMap<Int, MutableSet<String>>()
    private val activeHotkeys = HashSet<String>()
    private var analogLeftActive = false
    private var analogRightActive = false

    fun updateButtonsForSource(
        sourceId: String,
        buttonNames: Set<String>,
    ) {
        val nextKeyCodes = buttonNames.mapNotNull { BUTTON_KEYCODES[it] }.toSet()
        val iterator = activeKeySources.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            val keyCode = entry.key
            val sources = entry.value
            if (keyCode !in nextKeyCodes && sources.remove(sourceId) && sources.isEmpty()) {
                iterator.remove()
                handler.sendOverlayKeyEvent(KeyEvent.ACTION_UP, keyCode)
            }
        }
        nextKeyCodes.forEach { keyCode ->
            val sources = activeKeySources.getOrPut(keyCode) { HashSet() }
            val wasEmpty = sources.isEmpty()
            sources.add(sourceId)
            if (wasEmpty) {
                handler.sendOverlayKeyEvent(KeyEvent.ACTION_DOWN, keyCode)
            }
        }
    }

    fun updateAnalogLeft(
        xAxis: Float,
        yAxis: Float,
        active: Boolean,
    ) {
        if (active) {
            analogLeftActive = true
            handler.sendOverlayMotionEvent(
                GLRetroView.MOTION_SOURCE_ANALOG_LEFT,
                xAxis.coerceIn(-1f, 1f),
                yAxis.coerceIn(-1f, 1f),
            )
        } else if (analogLeftActive) {
            analogLeftActive = false
            handler.sendOverlayMotionEvent(GLRetroView.MOTION_SOURCE_ANALOG_LEFT, 0f, 0f)
        }
    }

    fun updateAnalogRight(
        xAxis: Float,
        yAxis: Float,
        active: Boolean,
    ) {
        if (active) {
            analogRightActive = true
            handler.sendOverlayMotionEvent(
                GLRetroView.MOTION_SOURCE_ANALOG_RIGHT,
                xAxis.coerceIn(-1f, 1f),
                yAxis.coerceIn(-1f, 1f),
            )
        } else if (analogRightActive) {
            analogRightActive = false
            handler.sendOverlayMotionEvent(GLRetroView.MOTION_SOURCE_ANALOG_RIGHT, 0f, 0f)
        }
    }

    fun updateHotkeys(nextActiveHotkeys: Set<String>) {
        val released = activeHotkeys.filter { it !in nextActiveHotkeys }
        released.forEach { setHotkeyState(it, false) }
        nextActiveHotkeys.forEach { setHotkeyState(it, true) }
    }

    fun setHotkeyState(
        hotkeyName: String,
        pressed: Boolean,
    ) {
        val wasPressed = hotkeyName in activeHotkeys
        if (pressed == wasPressed) return
        if (pressed) {
            activeHotkeys.add(hotkeyName)
        } else {
            activeHotkeys.remove(hotkeyName)
        }
        when (hotkeyName) {
            "menu_toggle", "pause_toggle" -> if (pressed) handler.onOverlayMenuToggle()
            "fast_forward" -> if (pressed) handler.onOverlayToggleFastForward()
            "hold_fast_forward" -> handler.onOverlayHoldFastForward(pressed)
            "rewind" -> handler.onOverlayRewind(pressed)
            "save_state" -> if (pressed) handler.onOverlaySaveState()
            "load_state" -> if (pressed) handler.onOverlayLoadState()
            "state_slot_increase" -> if (pressed) handler.onOverlayStateSlotDelta(1)
            "state_slot_decrease" -> if (pressed) handler.onOverlayStateSlotDelta(-1)
            "shader_next" -> if (pressed) handler.onOverlayShaderDelta(1)
            "shader_prev" -> if (pressed) handler.onOverlayShaderDelta(-1)
            "audio_mute" -> if (pressed) handler.onOverlayToggleAudioMute()
            "fps_toggle" -> if (pressed) handler.onOverlayToggleFps()
            "disk_next" -> if (pressed) handler.onOverlayDiskDelta(1)
            "disk_prev" -> if (pressed) handler.onOverlayDiskDelta(-1)
            "screenshot" -> if (pressed) handler.onOverlayScreenshot()
            "reset" -> if (pressed) handler.onOverlayReset()
            "exit_emulator" -> if (pressed) handler.onOverlayExitEmulator()
            "volume_up" -> if (pressed) handler.onOverlayVolumeDelta(1)
            "volume_down" -> if (pressed) handler.onOverlayVolumeDelta(-1)
        }
    }

    fun releaseAll() {
        if (activeKeySources.isNotEmpty()) {
            val keys = activeKeySources.keys.toList()
            activeKeySources.clear()
            keys.forEach { keyCode ->
                handler.sendOverlayKeyEvent(KeyEvent.ACTION_UP, keyCode)
            }
        }
        if (analogLeftActive) {
            analogLeftActive = false
            handler.sendOverlayMotionEvent(GLRetroView.MOTION_SOURCE_ANALOG_LEFT, 0f, 0f)
        }
        if (analogRightActive) {
            analogRightActive = false
            handler.sendOverlayMotionEvent(GLRetroView.MOTION_SOURCE_ANALOG_RIGHT, 0f, 0f)
        }
        if ("hold_fast_forward" in activeHotkeys) {
            handler.onOverlayHoldFastForward(false)
        }
        if ("rewind" in activeHotkeys) {
            handler.onOverlayRewind(false)
        }
        activeHotkeys.clear()
    }

    companion object {
        private val BUTTON_KEYCODES =
            mapOf(
                "a" to KeyEvent.KEYCODE_BUTTON_A,
                "b" to KeyEvent.KEYCODE_BUTTON_B,
                "x" to KeyEvent.KEYCODE_BUTTON_X,
                "y" to KeyEvent.KEYCODE_BUTTON_Y,
                "l" to KeyEvent.KEYCODE_BUTTON_L1,
                "r" to KeyEvent.KEYCODE_BUTTON_R1,
                "l2" to KeyEvent.KEYCODE_BUTTON_L2,
                "r2" to KeyEvent.KEYCODE_BUTTON_R2,
                "l3" to KeyEvent.KEYCODE_BUTTON_THUMBL,
                "r3" to KeyEvent.KEYCODE_BUTTON_THUMBR,
                "start" to KeyEvent.KEYCODE_BUTTON_START,
                "select" to KeyEvent.KEYCODE_BUTTON_SELECT,
                "up" to KeyEvent.KEYCODE_DPAD_UP,
                "down" to KeyEvent.KEYCODE_DPAD_DOWN,
                "left" to KeyEvent.KEYCODE_DPAD_LEFT,
                "right" to KeyEvent.KEYCODE_DPAD_RIGHT,
            )
    }
}
