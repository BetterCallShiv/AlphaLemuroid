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
import com.swordfish.lemuroid.app.shared.settings.UiNavigationShortcutType
import kotlinx.coroutines.runBlocking

class ShortcutBindingUpdater<T : Enum<T>>(
    private val inputDeviceManager: InputDeviceManager,
    intent: Intent,
    private val confirmConflicts: Boolean = false,
    private val handler: ShortcutBindingHandler<T>,
    private val maxChordKeys: Int = MAX_CHORD_KEYS_DEFAULT,
) {
    val extras = parseExtras(intent, handler)

    private val heldHardwareKeys = mutableSetOf<Int>()
    private val capturedChordKeys = LinkedHashSet<Int>()
    private var activeMotionKeys: Set<Int> = emptySet()

    var capturedKeysPreview by mutableStateOf("")
        private set

    var pendingConflict by mutableStateOf<PendingShortcutConflict<T>?>(null)
        private set

    var isCompleted by mutableStateOf(false)
        private set

    fun getTitle(context: Context): String {
        return context.getString(R.string.shortcut_binding_update_title, handler.displayName(extras.shortcutType))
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
            handler.clearBinding(inputDeviceManager, extras.device, extras.shortcutType)
        }
        isCompleted = true
    }

    fun confirmConflictOverride() {
        val conflict = pendingConflict ?: return
        runBlocking {
            handler.overrideBinding(
                inputDeviceManager,
                extras.device,
                extras.shortcutType,
                conflict.keys,
                conflict.conflictingTypes,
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
            if (!handler.isValidKey(keyCode)) continue
            if (keyCode !in capturedChordKeys && capturedChordKeys.size < maxChordKeys) {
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
        if (!handler.isValidKey(keyCode)) {
            // Let system/dialog navigation keys pass through (volume, power, back, dpad, A/B, enter)
            // so they still work during capture; swallow reserved gamepad buttons (L1/R1/L2/R2).
            return keyCode !in PASS_THROUGH_KEYS
        }
        heldHardwareKeys.add(keyCode)
        if (event.repeatCount == 0 && keyCode !in capturedChordKeys && capturedChordKeys.size < maxChordKeys) {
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
        val keys = capturedChordKeys.take(maxChordKeys).map(::InputKey).distinct()
        if (confirmConflicts) {
            val conflicts =
                runBlocking {
                    handler.findConflicting(
                        inputDeviceManager,
                        extras.device,
                        extras.shortcutType,
                        keys,
                    )
                }
            if (conflicts.isNotEmpty()) {
                heldHardwareKeys.clear()
                activeMotionKeys = emptySet()
                pendingConflict =
                    PendingShortcutConflict(
                        keys = keys,
                        keysLabel = keys.joinToString(" + ") { it.displayName() },
                        conflictingTypes = conflicts,
                        conflictTargetLabel = conflicts.joinToString(", ") { handler.displayName(it) },
                    )
                return
            }
        }
        runBlocking {
            handler.updateBinding(inputDeviceManager, extras.device, extras.shortcutType, keys)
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

    private fun parseExtras(intent: Intent, handler: ShortcutBindingHandler<T>): IntentExtras<T> {
        val device =
            intent.extras?.getParcelable<InputDevice>(REQUEST_DEVICE)
                ?: throw IllegalArgumentException("REQUEST_DEVICE has not been passed")

        val shortcutTypeName =
            intent.extras?.getString(REQUEST_SHORTCUT_TYPE)
                ?: throw IllegalArgumentException("REQUEST_SHORTCUT_TYPE has not been passed")

        return IntentExtras(device, handler.typeParser(shortcutTypeName))
    }

    data class IntentExtras<T>(val device: InputDevice, val shortcutType: T)

    @Immutable
    data class PendingShortcutConflict<T>(
        val keys: List<InputKey>,
        val keysLabel: String,
        val conflictingTypes: List<T>,
        val conflictTargetLabel: String,
    )

    companion object {
        const val REQUEST_DEVICE = "REQUEST_DEVICE"
        const val REQUEST_SHORTCUT_TYPE = "REQUEST_SHORTCUT_TYPE"
        const val MAX_CHORD_KEYS_DEFAULT = 4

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

        /**
         * Keys that should pass through (not be swallowed) during UI shortcut capture when
         * [ShortcutBindingHandler.isValidKey] rejects them. System volume/power/home keys are
         * already blocked by [IGNORED_SYSTEM_KEYS] in [isValidCaptureKey].
         */
        val PASS_THROUGH_KEYS =
            setOf(
                KeyEvent.KEYCODE_BACK,
                KeyEvent.KEYCODE_ESCAPE,
                KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_BUTTON_A,
                KeyEvent.KEYCODE_BUTTON_B,
                KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_NUMPAD_ENTER,
            )
    }
}

/**
 * Abstraction over shortcut-type-specific storage and conflict resolution so a single
 * [ShortcutBindingUpdater] can drive both in-game ([GameShortcutType]) and UI navigation
 * ([UiNavigationShortcutType]) bindings without mixing their concerns.
 */
interface ShortcutBindingHandler<T : Enum<T>> {
    val typeParser: (String) -> T
    val displayName: (T) -> String

    /**
     * Whether a captured key is allowed for this shortcut category. Returning false rejects the
     * key during capture (e.g. D-pad directions, confirm/back, L1/R1, volume/power for UI shortcuts).
     */
    open fun isValidKey(keyCode: Int): Boolean = true

    suspend fun clearBinding(
        inputDeviceManager: InputDeviceManager,
        inputDevice: InputDevice,
        shortcutType: T,
    )

    suspend fun findConflicting(
        inputDeviceManager: InputDeviceManager,
        inputDevice: InputDevice,
        targetShortcutType: T,
        inputKeys: List<InputKey>,
    ): List<T>

    suspend fun updateBinding(
        inputDeviceManager: InputDeviceManager,
        inputDevice: InputDevice,
        shortcutType: T,
        inputKeys: List<InputKey>,
    )

    suspend fun overrideBinding(
        inputDeviceManager: InputDeviceManager,
        inputDevice: InputDevice,
        shortcutType: T,
        inputKeys: List<InputKey>,
        conflictsToClear: List<T>,
    )
}

class GameShortcutHandler : ShortcutBindingHandler<GameShortcutType> {
    override val typeParser: (String) -> GameShortcutType = { GameShortcutType.valueOf(it) }
    override val displayName: (GameShortcutType) -> String = { it.displayName() }

    override suspend fun clearBinding(
        inputDeviceManager: InputDeviceManager,
        inputDevice: InputDevice,
        shortcutType: GameShortcutType,
    ) = inputDeviceManager.updateShortcutBinding(inputDevice, shortcutType, emptyList())

    override suspend fun findConflicting(
        inputDeviceManager: InputDeviceManager,
        inputDevice: InputDevice,
        targetShortcutType: GameShortcutType,
        inputKeys: List<InputKey>,
    ): List<GameShortcutType> =
        inputDeviceManager.findConflictingShortcuts(inputDevice, targetShortcutType, inputKeys).map { it.type }

    override suspend fun updateBinding(
        inputDeviceManager: InputDeviceManager,
        inputDevice: InputDevice,
        shortcutType: GameShortcutType,
        inputKeys: List<InputKey>,
    ) = inputDeviceManager.updateShortcutBinding(inputDevice, shortcutType, inputKeys)

    override suspend fun overrideBinding(
        inputDeviceManager: InputDeviceManager,
        inputDevice: InputDevice,
        shortcutType: GameShortcutType,
        inputKeys: List<InputKey>,
        conflictsToClear: List<GameShortcutType>,
    ) = inputDeviceManager.overrideShortcutBinding(inputDevice, shortcutType, inputKeys, conflictsToClear)
}

class UiNavigationShortcutHandler : ShortcutBindingHandler<UiNavigationShortcutType> {
    override val typeParser: (String) -> UiNavigationShortcutType = { UiNavigationShortcutType.valueOf(it) }
    override val displayName: (UiNavigationShortcutType) -> String = { it.displayName() }

    // Keys reserved for core app/controller behavior and never assignable as UI navigation shortcuts.
    // Split into two categories:
    //  - swallowKeys: reserved gamepad buttons that are ignored during capture (L1/R1/L2/R2)
    //  - passThroughKeys: system/dialog navigation keys that must still work during capture
    private val swallowKeys =
        setOf(
            KeyEvent.KEYCODE_BUTTON_L1,
            KeyEvent.KEYCODE_BUTTON_R1,
            KeyEvent.KEYCODE_BUTTON_L2,
            KeyEvent.KEYCODE_BUTTON_R2,
        )

    private val passThroughKeys =
        setOf(
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_BUTTON_A,
            KeyEvent.KEYCODE_BUTTON_B,
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_ESCAPE,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
        )

    override fun isValidKey(keyCode: Int): Boolean = when {
        keyCode in swallowKeys -> false
        keyCode in passThroughKeys -> false
        else -> true
    }

    override suspend fun clearBinding(
        inputDeviceManager: InputDeviceManager,
        inputDevice: InputDevice,
        shortcutType: UiNavigationShortcutType,
    ) = inputDeviceManager.updateUiNavigationShortcutBinding(inputDevice, shortcutType, emptyList())

    override suspend fun findConflicting(
        inputDeviceManager: InputDeviceManager,
        inputDevice: InputDevice,
        targetShortcutType: UiNavigationShortcutType,
        inputKeys: List<InputKey>,
    ): List<UiNavigationShortcutType> =
        inputDeviceManager.findConflictingUiNavigationShortcuts(inputDevice, targetShortcutType, inputKeys)

    override suspend fun updateBinding(
        inputDeviceManager: InputDeviceManager,
        inputDevice: InputDevice,
        shortcutType: UiNavigationShortcutType,
        inputKeys: List<InputKey>,
    ) = inputDeviceManager.updateUiNavigationShortcutBinding(inputDevice, shortcutType, inputKeys)

    override suspend fun overrideBinding(
        inputDeviceManager: InputDeviceManager,
        inputDevice: InputDevice,
        shortcutType: UiNavigationShortcutType,
        inputKeys: List<InputKey>,
        conflictsToClear: List<UiNavigationShortcutType>,
    ) =
        inputDeviceManager.overrideUiNavigationShortcutBinding(inputDevice, shortcutType, inputKeys, conflictsToClear)
}
