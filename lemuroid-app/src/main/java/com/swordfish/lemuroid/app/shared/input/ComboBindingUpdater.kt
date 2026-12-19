package com.swordfish.lemuroid.app.shared.input

import android.content.Context
import android.content.Intent
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.swordfish.lemuroid.R
import kotlinx.coroutines.runBlocking

class ComboBindingUpdater(
    private val inputDeviceManager: InputDeviceManager,
    intent: Intent,
) {
    val extras = parseExtras(intent)

    private val heldKeyCodes = mutableSetOf<Int>()
    private var activeMotionKeys: Set<Int> = emptySet()

    var rejectedKeyHint by mutableStateOf("")
        private set

    var pendingConflict by mutableStateOf<PendingComboConflict?>(null)
        private set

    var capturedResult by mutableStateOf<CaptureResult?>(null)
        private set

    val isCompleted: Boolean
        get() = capturedResult != null

    fun getTitle(context: Context): String {
        val label = extras.comboTitle
        return if (label.isNotBlank()) {
            context.getString(R.string.gamepad_combo_binding_title_named, label)
        } else {
            context.getString(R.string.gamepad_combo_binding_title)
        }
    }

    fun getMessage(context: Context): String {
        return context.getString(R.string.gamepad_combo_binding_description, extras.device.name)
    }

    fun clearBinding() {
        if (isCompleted) return
        pendingConflict = null
        heldKeyCodes.clear()
        activeMotionKeys = emptySet()
        rejectedKeyHint = ""
        capturedResult = CaptureResult(inputKeyCode = KeyEvent.KEYCODE_UNKNOWN, clearConflicts = false)
    }

    fun confirmConflictOverride() {
        val conflict = pendingConflict ?: return
        pendingConflict = null
        capturedResult = CaptureResult(inputKeyCode = conflict.inputKey.keyCode, clearConflicts = true)
    }

    fun dismissConflictForNewBinding() {
        pendingConflict = null
        heldKeyCodes.clear()
        activeMotionKeys = emptySet()
        rejectedKeyHint = ""
    }

    fun handleKeyEvent(
        event: KeyEvent,
        context: Context,
    ): Boolean {
        if (isCompleted || pendingConflict != null) return false
        if (!isValidCaptureKey(event)) return false
        return when (event.action) {
            KeyEvent.ACTION_DOWN -> onKeyDown(event, context)
            KeyEvent.ACTION_UP -> onKeyUp(event, context)
            else -> false
        }
    }

    fun handleMotionEvent(
        event: MotionEvent,
        context: Context,
    ): Boolean {
        if (isCompleted || pendingConflict != null) return false
        val device = event.device ?: return false
        if (!isValidDevice(device)) return false
        if ((event.source and InputDevice.SOURCE_CLASS_JOYSTICK) != InputDevice.SOURCE_CLASS_JOYSTICK) {
            return false
        }

        val currentKeys = event.resolvePressedMotionKeys()
        val releasedKey = (activeMotionKeys - currentKeys).firstOrNull()
        activeMotionKeys = currentKeys

        val reservedPressed = currentKeys.firstOrNull { it in RESERVED_TRIGGER_KEYS }
        if (reservedPressed != null) {
            rejectedKeyHint =
                context.getString(
                    R.string.gamepad_combo_reserved_key,
                    InputKey(reservedPressed).displayName(),
                )
        } else if (currentKeys.isNotEmpty()) {
            rejectedKeyHint = ""
        }

        if (releasedKey == null) {
            return currentKeys.isNotEmpty()
        }
        if (releasedKey in RESERVED_TRIGGER_KEYS) {
            return true
        }
        commitInputKey(InputKey(releasedKey), context)
        return true
    }

    private fun onKeyDown(
        event: KeyEvent,
        context: Context,
    ): Boolean {
        val keyCode = event.keyCode
        if (keyCode in RESERVED_TRIGGER_KEYS) {
            if (event.repeatCount == 0) {
                rejectedKeyHint =
                    context.getString(
                        R.string.gamepad_combo_reserved_key,
                        InputKey(keyCode).displayName(),
                    )
            }
            return keyCode !in PASS_THROUGH_RESERVED_KEYS
        }
        rejectedKeyHint = ""
        if (event.repeatCount == 0) {
            heldKeyCodes.add(keyCode)
        }
        return true
    }

    private fun onKeyUp(
        event: KeyEvent,
        context: Context,
    ): Boolean {
        val keyCode = event.keyCode
        if (keyCode in RESERVED_TRIGGER_KEYS) {
            return keyCode !in PASS_THROUGH_RESERVED_KEYS
        }
        if (!heldKeyCodes.remove(keyCode)) {
            return false
        }
        activeMotionKeys = emptySet()
        commitInputKey(InputKey(keyCode), context)
        return true
    }

    private fun commitInputKey(
        inputKey: InputKey,
        context: Context,
    ) {
        val conflict =
            runBlocking {
                inputDeviceManager.findConflictingComboKeyTargets(
                    inputDevice = extras.device,
                    inputKey = inputKey,
                    ignoreComboId = extras.comboId,
                )
            }
        if (conflict != null) {
            heldKeyCodes.clear()
            activeMotionKeys = emptySet()
            pendingConflict =
                PendingComboConflict(
                    inputKey = inputKey,
                    keysLabel = inputKey.displayName(),
                    conflictTargetLabel = conflict.formatTargetLabel(context),
                )
            return
        }
        capturedResult = CaptureResult(inputKeyCode = inputKey.keyCode, clearConflicts = false)
    }

    private fun isValidCaptureKey(event: KeyEvent): Boolean {
        val device = event.device ?: return false
        if (!isValidDevice(device)) return false
        if (event.keyCode in IGNORED_SYSTEM_KEYS) return false
        val isStylusOrTouch =
            (event.source and InputDevice.SOURCE_TOUCHSCREEN) == InputDevice.SOURCE_TOUCHSCREEN ||
                (event.source and InputDevice.SOURCE_STYLUS) == InputDevice.SOURCE_STYLUS
        return !isStylusOrTouch
    }

    private fun isValidDevice(device: InputDevice): Boolean {
        return !device.isVirtual && device.descriptor == extras.device.descriptor
    }

    private fun parseExtras(intent: Intent): IntentExtras {
        val device =
            intent.extras?.getParcelable<InputDevice>(REQUEST_DEVICE)
                ?: throw IllegalArgumentException("REQUEST_DEVICE has not been passed")
        val comboId = intent.extras?.getString(REQUEST_COMBO_ID)
        val comboTitle = intent.extras?.getString(REQUEST_COMBO_TITLE).orEmpty()
        return IntentExtras(device = device, comboId = comboId, comboTitle = comboTitle)
    }

    data class IntentExtras(
        val device: InputDevice,
        val comboId: String?,
        val comboTitle: String,
    )

    @Immutable
    data class CaptureResult(
        val inputKeyCode: Int,
        val clearConflicts: Boolean,
    )

    @Immutable
    data class PendingComboConflict(
        val inputKey: InputKey,
        val keysLabel: String,
        val conflictTargetLabel: String,
    )

    companion object {
        const val REQUEST_DEVICE = "REQUEST_DEVICE"
        const val REQUEST_COMBO_ID = "REQUEST_COMBO_ID"
        const val REQUEST_COMBO_TITLE = "REQUEST_COMBO_TITLE"
        const val RESULT_INPUT_KEY_CODE = "RESULT_INPUT_KEY_CODE"
        const val RESULT_CLEAR_CONFLICTS = "RESULT_CLEAR_CONFLICTS"

        private val PASS_THROUGH_RESERVED_KEYS =
            setOf(
                KeyEvent.KEYCODE_BACK,
                KeyEvent.KEYCODE_ESCAPE,
            )

        private val RESERVED_TRIGGER_KEYS =
            setOf(
                KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_DPAD_UP_LEFT,
                KeyEvent.KEYCODE_DPAD_UP_RIGHT,
                KeyEvent.KEYCODE_DPAD_DOWN_LEFT,
                KeyEvent.KEYCODE_DPAD_DOWN_RIGHT,
                KeyEvent.KEYCODE_BUTTON_MODE,
                KeyEvent.KEYCODE_BACK,
                KeyEvent.KEYCODE_ESCAPE,
            )

        private val IGNORED_SYSTEM_KEYS =
            setOf(
                KeyEvent.KEYCODE_UNKNOWN,
                KeyEvent.KEYCODE_VOLUME_UP,
                KeyEvent.KEYCODE_VOLUME_DOWN,
                KeyEvent.KEYCODE_VOLUME_MUTE,
                KeyEvent.KEYCODE_POWER,
                KeyEvent.KEYCODE_HOME,
                KeyEvent.KEYCODE_APP_SWITCH,
                KeyEvent.KEYCODE_CAMERA,
                KeyEvent.KEYCODE_CALL,
                KeyEvent.KEYCODE_ENDCALL,
            )
    }
}
