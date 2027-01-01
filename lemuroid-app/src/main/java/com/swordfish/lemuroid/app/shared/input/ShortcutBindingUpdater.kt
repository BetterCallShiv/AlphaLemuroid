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

    var rejectedKeyHint by mutableStateOf("")
        private set

    var pendingConflict by mutableStateOf<PendingShortcutConflict<T>?>(null)
        private set

    var isCompleted by mutableStateOf(false)
        private set

    fun getTitle(context: Context): String {
        return context.getString(R.string.shortcut_binding_update_title, handler.displayName(context, extras.shortcutType))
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
        rejectedKeyHint = ""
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
        rejectedKeyHint = ""
    }

    fun handleKeyEvent(event: KeyEvent): Boolean = handleKeyEvent(event, null)

    fun handleKeyEvent(event: KeyEvent, context: Context?): Boolean {
        if (isCompleted || pendingConflict != null) return false
        if (!isValidCaptureKey(event)) return false
        return when (event.action) {
            KeyEvent.ACTION_DOWN -> onKeyDown(event, context)
            KeyEvent.ACTION_UP -> onKeyUp(event)
            else -> false
        }
    }

    fun handleMotionEvent(event: MotionEvent): Boolean = handleMotionEvent(event, null)

    fun handleMotionEvent(event: MotionEvent, context: Context?): Boolean {
        if (isCompleted || pendingConflict != null) return false
        val device = event.device ?: return false
        if (device.isVirtual) return false
        if (device.descriptor != extras.device.descriptor) return false
        if ((event.source and InputDevice.SOURCE_CLASS_JOYSTICK) != InputDevice.SOURCE_CLASS_JOYSTICK) {
            return false
        }

        val currentKeys = event.resolvePressedMotionKeys()
        val capturableKeys = mutableSetOf<Int>()
        var hasSwallowedKey = false
        for (keyCode in currentKeys) {
            when (handler.keyCapturePolicy(keyCode)) {
                KeyCapturePolicy.PASS_THROUGH -> {
                    context?.let { handler.reservedKeyMessage(it, keyCode) }?.let { rejectedKeyHint = it }
                }
                KeyCapturePolicy.SWALLOW -> {
                    hasSwallowedKey = true
                    rejectedKeyHint = context?.let { handler.reservedKeyMessage(it, keyCode) } ?: ""
                }
                KeyCapturePolicy.CAPTURE -> {
                    rejectedKeyHint = ""
                    capturableKeys.add(keyCode)
                    if (keyCode !in capturedChordKeys && capturedChordKeys.size < maxChordKeys) {
                        capturedChordKeys.add(keyCode)
                    }
                }
            }
        }
        val prevCount = activeMotionKeys.size
        activeMotionKeys = capturableKeys
        updatePreview()

        if (activeMotionKeys.isEmpty() && heldHardwareKeys.isEmpty() && capturedChordKeys.isNotEmpty()) {
            commitCapturedChord()
            return true
        }
        return activeMotionKeys.isNotEmpty() || hasSwallowedKey || prevCount > 0
    }

    private fun onKeyDown(event: KeyEvent, context: Context?): Boolean {
        val keyCode = event.keyCode
        when (handler.keyCapturePolicy(keyCode)) {
            KeyCapturePolicy.PASS_THROUGH -> {
                if (event.repeatCount == 0) {
                    context?.let { handler.reservedKeyMessage(it, keyCode) }?.let { rejectedKeyHint = it }
                }
                return false
            }
            KeyCapturePolicy.SWALLOW -> {
                if (event.repeatCount == 0) {
                    rejectedKeyHint = context?.let { handler.reservedKeyMessage(it, keyCode) } ?: ""
                }
                return true
            }
            KeyCapturePolicy.CAPTURE -> {
                rejectedKeyHint = ""
            }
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
        when (handler.keyCapturePolicy(keyCode)) {
            KeyCapturePolicy.PASS_THROUGH -> return false
            KeyCapturePolicy.SWALLOW -> return true
            KeyCapturePolicy.CAPTURE -> Unit
        }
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
            val (conflicts, comboConflicts) =
                runBlocking {
                    val shortcutConflicts =
                        handler.findConflicting(
                            inputDeviceManager,
                            extras.device,
                            extras.shortcutType,
                            keys,
                        )
                    val combos =
                        handler.findConflictingCombos(
                            inputDeviceManager,
                            extras.device,
                            keys,
                        )
                    shortcutConflicts to combos
                }
            if (conflicts.isNotEmpty() || comboConflicts.isNotEmpty()) {
                heldHardwareKeys.clear()
                activeMotionKeys = emptySet()
                val conflictTargetLabel = { context: Context ->
                    buildList {
                        conflicts.forEach { add(handler.displayName(context, it)) }
                        comboConflicts.forEach { add(it.displayTitle()) }
                    }.joinToString(", ")
                }
                pendingConflict =
                    PendingShortcutConflict(
                        keys = keys,
                        keysLabel = keys.joinToString(" + ") { it.displayName() },
                        conflictingTypes = conflicts,
                        conflictTargetLabel = conflictTargetLabel,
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
        if (device.descriptor != extras.device.descriptor) return false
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
        val conflictTargetLabel: (Context) -> String,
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
    }
}

enum class KeyCapturePolicy {
    CAPTURE,
    SWALLOW,
    PASS_THROUGH,
}

/**
 * Abstraction over shortcut-type-specific storage and conflict resolution so a single
 * [ShortcutBindingUpdater] can drive both in-game ([GameShortcutType]) and UI navigation
 * ([UiNavigationShortcutType]) bindings without mixing their concerns.
 */
interface ShortcutBindingHandler<T : Enum<T>> {
    val typeParser: (String) -> T
    val displayName: (Context, T) -> String

    fun keyCapturePolicy(keyCode: Int): KeyCapturePolicy = KeyCapturePolicy.CAPTURE

    fun reservedKeyMessage(context: Context, keyCode: Int): String? = null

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

    suspend fun findConflictingCombos(
        inputDeviceManager: InputDeviceManager,
        inputDevice: InputDevice,
        inputKeys: List<InputKey>,
    ): List<GamepadComboMapping> = emptyList()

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
    override val displayName: (Context, GameShortcutType) -> String = { context, type -> type.displayName(context) }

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

    override suspend fun findConflictingCombos(
        inputDeviceManager: InputDeviceManager,
        inputDevice: InputDevice,
        inputKeys: List<InputKey>,
    ): List<GamepadComboMapping> =
        if (inputKeys.size == 1) {
            inputDeviceManager.findConflictingCombosForKey(inputDevice, inputKeys.first())
        } else {
            emptyList()
        }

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
    ) = inputDeviceManager.overrideShortcutBinding(
        inputDevice,
        shortcutType,
        inputKeys,
        conflictsToClear,
        clearConflictingCombos = true,
    )
}

class UiNavigationShortcutHandler : ShortcutBindingHandler<UiNavigationShortcutType> {
    override val typeParser: (String) -> UiNavigationShortcutType = { UiNavigationShortcutType.valueOf(it) }
    override val displayName: (Context, UiNavigationShortcutType) -> String = { context, type -> type.displayName(context) }

    private val reservedHintKeys =
        setOf(
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_BUTTON_A,
            KeyEvent.KEYCODE_BUTTON_B,
        )

    private val passThroughKeys =
        (reservedHintKeys - KeyEvent.KEYCODE_BUTTON_B) +
            setOf(
                KeyEvent.KEYCODE_BACK,
                KeyEvent.KEYCODE_ESCAPE,
                KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_NUMPAD_ENTER,
            )

    override fun keyCapturePolicy(keyCode: Int): KeyCapturePolicy =
        when (keyCode) {
            KeyEvent.KEYCODE_BUTTON_B -> KeyCapturePolicy.SWALLOW
            in passThroughKeys -> KeyCapturePolicy.PASS_THROUGH
            else -> KeyCapturePolicy.CAPTURE
        }

    override fun reservedKeyMessage(context: Context, keyCode: Int): String? =
        if (keyCode in reservedHintKeys) {
            context.getString(R.string.shortcut_binding_reserved_key, InputKey(keyCode).displayName())
        } else {
            null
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
