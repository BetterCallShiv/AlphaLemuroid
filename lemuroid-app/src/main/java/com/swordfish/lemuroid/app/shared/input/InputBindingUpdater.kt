package com.swordfish.lemuroid.app.shared.input

import android.content.Context
import android.content.Intent
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.swordfish.lemuroid.R
import kotlinx.coroutines.runBlocking
import timber.log.Timber

class InputBindingUpdater(private val inputDeviceManager: InputDeviceManager, intent: Intent) {
    val extras = parseExtras(intent)
    private var activeMotionKeys: Set<Int> = emptySet()
    var isCompleted: Boolean = false
        private set

    fun getTitle(context: Context): String {
        val keyName = InputKey(extras.retroKey).displayName()
        return context.getString(R.string.gamepad_binding_update_title, keyName)
    }

    fun getMessage(context: Context): String {
        return context.getString(R.string.gamepad_binding_update_description, extras.device.name)
    }

    fun handleKeyEvent(event: KeyEvent): Boolean {
        Timber.d("Received input binding event: $event ${event.device}")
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

        runBlocking {
            inputDeviceManager.updateBinding(event.device, RetroKey(extras.retroKey), InputKey(releasedKey))
        }
        isCompleted = true
        return true
    }

    private fun onKeyDown(event: KeyEvent): Boolean {
        if (isCompleted) return false
        return isTargetedDevice(event.device)
    }

    private fun onKeyUp(event: KeyEvent): Boolean {
        if (isCompleted) return false
        if (!isTargetedDevice(event.device)) return false

        activeMotionKeys = emptySet()
        runBlocking {
            inputDeviceManager.updateBinding(event.device, RetroKey(extras.retroKey), InputKey(event.keyCode))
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

        val retroKey =
            intent.extras?.getInt(REQUEST_RETRO_KEY)
                ?: throw IllegalArgumentException("REQUEST_RETRO_KEY has not been passed")

        return IntentExtras(device, retroKey)
    }

    data class IntentExtras(val device: InputDevice, val retroKey: Int)

    companion object {
        const val REQUEST_DEVICE = "REQUEST_DEVICE"
        const val REQUEST_RETRO_KEY = "REQUEST_RETRO_KEY"
    }
}
