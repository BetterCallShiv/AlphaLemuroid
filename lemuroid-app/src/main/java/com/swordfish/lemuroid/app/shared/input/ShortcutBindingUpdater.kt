package com.swordfish.lemuroid.app.shared.input

import android.content.Context
import android.content.Intent
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.settings.GameShortcutType
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.runBlocking

@OptIn(DelicateCoroutinesApi::class)
class ShortcutBindingUpdater(private val inputDeviceManager: InputDeviceManager, intent: Intent) {
    val extras = parseExtras(intent)

    private var firstKeyCodeInCombo: Int? = null
    private var activeMotionKeys: Set<Int> = emptySet()
    var isCompleted: Boolean = false
        private set

    fun getTitle(context: Context): String {
        return context.getString(R.string.shortcut_binding_update_title, extras.shortcutType.displayName())
    }

    fun getMessage(context: Context): String {
        return context.getString(R.string.shortcut_binding_update_description, extras.device.name)
    }

    fun handleKeyEvent(event: KeyEvent): Boolean {
        return when (event.action) {
            KeyEvent.ACTION_DOWN -> onKeyDown(event)
            KeyEvent.ACTION_UP -> onKeyUp(event)
            else -> false
        }
    }

    fun handleMotionEvent(event: MotionEvent): Boolean {
        if (isCompleted) return false
        if (!isTargetedDevice(event.device)) return false
        if ((event.source and InputDevice.SOURCE_CLASS_JOYSTICK) != InputDevice.SOURCE_CLASS_JOYSTICK) {
            return false
        }

        val currentKeys = event.resolvePressedMotionKeys()
        val releasedKey = (activeMotionKeys - currentKeys).firstOrNull()
        activeMotionKeys = currentKeys
        if (releasedKey == null) {
            return currentKeys.isNotEmpty()
        }

        return recordReleasedKey(event.device, releasedKey)
    }

    private fun onKeyDown(event: KeyEvent): Boolean {
        if (isCompleted) return false
        return isTargetedDevice(event.device)
    }

    private fun onKeyUp(event: KeyEvent): Boolean {
        if (isCompleted) return false
        if (!isTargetedDevice(event.device)) return false
        activeMotionKeys = activeMotionKeys - event.keyCode
        return recordReleasedKey(event.device, event.keyCode)
    }

    private fun recordReleasedKey(
        device: InputDevice,
        keyCode: Int,
    ): Boolean {
        if (firstKeyCodeInCombo == null) {
            firstKeyCodeInCombo = keyCode
            return false // wait for second key
        }
        if (firstKeyCodeInCombo == keyCode) return false // ignore duplicate release of same key
        val combo = Pair(InputKey(firstKeyCodeInCombo!!), InputKey(keyCode))
        // TODO runBlocking here should go away.
        runBlocking {
            inputDeviceManager.updateShortcutBinding(device, extras.shortcutType, combo)
        }
        isCompleted = true
        return true
    }

    private fun isTargetedDevice(device: InputDevice?): Boolean {
        return device != null && extras.device.name == device.name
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

    companion object {
        const val REQUEST_DEVICE = "REQUEST_DEVICE"
        const val REQUEST_SHORTCUT_TYPE = "REQUEST_SHORTCUT_TYPE"
    }
}
