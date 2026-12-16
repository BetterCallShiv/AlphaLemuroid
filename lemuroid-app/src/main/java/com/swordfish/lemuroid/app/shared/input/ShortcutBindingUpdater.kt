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
import com.swordfish.lemuroid.app.shared.settings.GameShortcutType
import kotlinx.coroutines.runBlocking

class ShortcutBindingUpdater(
    private val inputDeviceManager: InputDeviceManager,
    intent: Intent,
    private val confirmConflicts: Boolean = false,
) {
    val extras = parseExtras(intent)

    private val heldHardwareKeys = mutableSetOf<Int>()
    private val capturedChordKeys = LinkedHashSet<Int>()
    private var activeMotionKeys: Set<Int> = emptySet()

    var capturedKeysPreview by mutableStateOf("")
        private set

    var pendingConflict by mutableStateOf<PendingShortcutConflict?>(null)
        private set

    var isCompleted: Boolean = false
        private set

    fun getTitle(context: Context): String {
        return context.getString(R.string.shortcut_binding_update_title, extras.shortcutType.displayName())
    }

    fun getMessage(context: Context): String {
        return context.getString(R.string.shortcut_binding_update_description, extras.device.name)
    }

    fun clearShortcut() {
        if (isCompleted) return
        pendingConflict = null
        heldHardwareKeys.clear()
        capturedChordKeys.clear()
        activeMotionKeys = emptySet()
        capturedKeysPreview = ""
        runBlocking {
            inputDeviceManager.updateShortcutBinding(extras.device, extras.shortcutType, emptyList())
        }
        isCompleted = true
    }

    fun confirmConflictOverride() {
        val conflict = pendingConflict ?: return
        runBlocking {
            inputDeviceManager.overrideShortcutBinding(
                inputDevice = extras.device,
                shortcutType = extras.shortcutType,
                inputKeys = conflict.keys,
                conflictsToClear = conflict.conflictingTypes,
            )
        }
        pendingConflict = null
        isCompleted = true
    }

    fun dismissConflictForNewBinding() {
        pendingConflict = null
        heldHardwareKeys.clear()
        capturedChordKeys.clear()
        activeMotionKeys = emptySet()
        capturedKeysPreview = ""
    }

    fun handleKeyEvent(event: KeyEvent): Boolean {
        if (isCompleted || pendingConflict != null) return false
        if (!isValidCaptureKey(event)) return false
        return when (event.action) {
            KeyEvent.ACTION_DOWN -> onKeyDown(event)
            KeyEvent.ACTION_UP -> onKeyUp(event)
            else -> false
        }
    }

    fun handleMotionEvent(event: MotionEvent): Boolean {
        if (isCompleted || pendingConflict != null) return false
        val device = event.device ?: return false
        if (device.isVirtual) return false
        if ((event.source and InputDevice.SOURCE_CLASS_JOYSTICK) != InputDevice.SOURCE_CLASS_JOYSTICK) {
            return false
        }

        val currentKeys = event.resolvePressedMotionKeys()
        for (keyCode in currentKeys) {
            if (keyCode !in capturedChordKeys && capturedChordKeys.size < MAX_CHORD_KEYS) {
                capturedChordKeys.add(keyCode)
            }
        }
        val prevCount = activeMotionKeys.size
        activeMotionKeys = currentKeys
        updatePreview()

        if (activeMotionKeys.isEmpty() && heldHardwareKeys.isEmpty() && capturedChordKeys.isNotEmpty()) {
            commitCapturedChord()
            return true
        }
        return currentKeys.isNotEmpty() || prevCount > 0
    }

    private fun onKeyDown(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        heldHardwareKeys.add(keyCode)
        if (event.repeatCount == 0 && keyCode !in capturedChordKeys && capturedChordKeys.size < MAX_CHORD_KEYS) {
            capturedChordKeys.add(keyCode)
            updatePreview()
        }
        return true
    }

    private fun onKeyUp(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        val wasHeld = heldHardwareKeys.remove(keyCode)
        activeMotionKeys = activeMotionKeys - keyCode
        if (!wasHeld && keyCode !in capturedChordKeys) {
            return false
        }
        if (heldHardwareKeys.isEmpty() && activeMotionKeys.isEmpty() && capturedChordKeys.isNotEmpty()) {
            commitCapturedChord()
        }
        return true
    }

    private fun commitCapturedChord() {
        val keys = capturedChordKeys.take(MAX_CHORD_KEYS).map(::InputKey).distinct()
        if (confirmConflicts) {
            val conflicts =
                runBlocking {
                    inputDeviceManager.findConflictingShortcuts(
                        inputDevice = extras.device,
                        targetShortcutType = extras.shortcutType,
                        inputKeys = keys,
                    )
                }
            if (conflicts.isNotEmpty()) {
                heldHardwareKeys.clear()
                activeMotionKeys = emptySet()
                pendingConflict =
                    PendingShortcutConflict(
                        keys = keys,
                        keysLabel = keys.joinToString(" + ") { it.displayName() },
                        conflictingTypes = conflicts.map { it.type },
                        conflictTargetLabel = conflicts.joinToString(", ") { it.type.displayName() },
                    )
                return
            }
        }
        runBlocking {
            inputDeviceManager.updateShortcutBinding(extras.device, extras.shortcutType, keys)
        }
        isCompleted = true
    }

    private fun updatePreview() {
        capturedKeysPreview =
            capturedChordKeys.joinToString(" + ") { keyCode -> InputKey(keyCode).displayName() }
    }

    private fun isValidCaptureKey(event: KeyEvent): Boolean {
        val device = event.device ?: return false
        if (device.isVirtual) return false
        if (event.keyCode in IGNORED_SYSTEM_KEYS) return false
        val isStylusOrTouch =
            (event.source and InputDevice.SOURCE_TOUCHSCREEN) == InputDevice.SOURCE_TOUCHSCREEN ||
                (event.source and InputDevice.SOURCE_STYLUS) == InputDevice.SOURCE_STYLUS
        return !isStylusOrTouch
    }

    private fun parseExtras(intent: Intent): IntentExtras {
        val device =
            intent.extras?.getParcelable<InputDevice>(REQUEST_DEVICE)
                ?: throw IllegalArgumentException("REQUEST_DEVICE has not been passed")

        val shortcutType =
            intent.extras?.getString(REQUEST_SHORTCUT_TYPE)
                ?: throw IllegalArgumentException("REQUEST_SHORTCUT_TYPE has not been passed")

        return IntentExtras(device, GameShortcutType.valueOf(shortcutType))
    }

    data class IntentExtras(val device: InputDevice, val shortcutType: GameShortcutType)

    @Immutable
    data class PendingShortcutConflict(
        val keys: List<InputKey>,
        val keysLabel: String,
        val conflictingTypes: List<GameShortcutType>,
        val conflictTargetLabel: String,
    )

    companion object {
        const val REQUEST_DEVICE = "REQUEST_DEVICE"
        const val REQUEST_SHORTCUT_TYPE = "REQUEST_SHORTCUT_TYPE"
        private const val MAX_CHORD_KEYS = 4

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
