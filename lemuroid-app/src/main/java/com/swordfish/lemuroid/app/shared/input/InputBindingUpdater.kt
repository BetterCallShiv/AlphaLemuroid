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
import timber.log.Timber

class InputBindingUpdater(
    private val inputDeviceManager: InputDeviceManager,
    intent: Intent,
    private val confirmConflicts: Boolean = false,
) {
    val extras = parseExtras(intent)
    private val heldKeyCodes = mutableSetOf<Int>()
    private var activeMotionKeys: Set<Int> = emptySet()

    var pendingConflict by mutableStateOf<PendingKeyConflict?>(null)
        private set

    var isCompleted: Boolean = false
        private set

    fun getTitle(context: Context): String {
        if (extras.isJavaPhoneKey) {
            val phoneKeyName = JavaPhoneKeys.displayName(context, RetroKey(extras.retroKey))
            return context.getString(R.string.java_phone_key_update_title, phoneKeyName)
        }
        val keyName = InputKey(extras.retroKey).displayName()
        return context.getString(R.string.gamepad_binding_update_title, keyName)
    }

    fun getMessage(context: Context): String {
        val descriptionRes =
            if (extras.isJavaPhoneKey) {
                R.string.java_phone_key_update_description
            } else {
                R.string.gamepad_binding_update_description
            }
        return context.getString(descriptionRes, extras.device.name)
    }

    fun confirmConflictOverride() {
        val conflict = pendingConflict ?: return
        storeBinding(conflict.device, conflict.inputKey, clearConflictingCombos = true)
        pendingConflict = null
        isCompleted = true
    }

    fun dismissConflictForNewBinding() {
        pendingConflict = null
        heldKeyCodes.clear()
        activeMotionKeys = emptySet()
    }

    fun handleKeyEvent(event: KeyEvent): Boolean {
        if (isCompleted || pendingConflict != null) return false
        Timber.d("Received input binding event: $event ${event.device}")
        return when (event.action) {
            KeyEvent.ACTION_DOWN -> onKeyDown(event)
            KeyEvent.ACTION_UP -> onKeyUp(event)
            else -> false
        }
    }

    fun handleMotionEvent(event: MotionEvent): Boolean {
        if (isCompleted || pendingConflict != null) return false
        val device = event.device ?: return false
        if (!isTargetedDevice(device)) return false
        if ((event.source and InputDevice.SOURCE_CLASS_JOYSTICK) != InputDevice.SOURCE_CLASS_JOYSTICK) {
            return false
        }

        val stickKey = if (extras.isJavaPhoneKey) event.resolveRightStickKey() else null
        val currentKeys = event.resolvePressedMotionKeys() + setOfNotNull(stickKey)
        val releasedKey = (activeMotionKeys - currentKeys).firstOrNull()
        activeMotionKeys = currentKeys
        if (releasedKey == null) {
            return currentKeys.isNotEmpty()
        }

        commitKeyBinding(device, InputKey(releasedKey))
        return true
    }

    private fun onKeyDown(event: KeyEvent): Boolean {
        if (isCompleted || pendingConflict != null) return false
        if (!isTargetedDevice(event.device)) return false
        heldKeyCodes.add(event.keyCode)
        return true
    }

    private fun onKeyUp(event: KeyEvent): Boolean {
        if (isCompleted || pendingConflict != null) return false
        val device = event.device ?: return false
        if (!isTargetedDevice(device)) return false
        if (!heldKeyCodes.remove(event.keyCode)) return false

        activeMotionKeys = emptySet()
        commitKeyBinding(device, InputKey(event.keyCode))
        return true
    }

    private fun commitKeyBinding(
        device: InputDevice,
        inputKey: InputKey,
    ) {
        if (confirmConflicts) {
            val (conflictingRetroKey, conflictingCombos) =
                runBlocking {
                    val retroConflict =
                        if (extras.isJavaPhoneKey) {
                            null
                        } else {
                            inputDeviceManager.findConflictingRetroKey(
                                inputDevice = device,
                                targetRetroKey = RetroKey(extras.retroKey),
                                inputKey = inputKey,
                            )
                        }
                    val comboConflicts =
                        inputDeviceManager.findConflictingCombosForKey(
                            inputDevice = device,
                            inputKey = inputKey,
                        )
                    retroConflict to comboConflicts
                }
            if (conflictingRetroKey != null || conflictingCombos.isNotEmpty()) {
                pendingConflict =
                    PendingKeyConflict(
                        device = device,
                        inputKey = inputKey,
                        keysLabel = inputKey.displayName(),
                        conflictingRetroKey = conflictingRetroKey,
                        conflictingCombos = conflictingCombos,
                    )
                return
            }
        }
        storeBinding(device, inputKey, clearConflictingCombos = false)
        isCompleted = true
    }

    private fun storeBinding(
        device: InputDevice,
        inputKey: InputKey,
        clearConflictingCombos: Boolean,
    ) {
        val targetKey = RetroKey(extras.retroKey)
        runBlocking {
            if (extras.isJavaPhoneKey) {
                inputDeviceManager.updateJavaPhoneKey(device, targetKey, inputKey, clearConflictingCombos)
            } else {
                inputDeviceManager.updateBinding(device, targetKey, inputKey, clearConflictingCombos)
            }
        }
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

        val isJavaPhoneKey = intent.getBooleanExtra(REQUEST_JAVA_PHONE_KEY, false)

        return IntentExtras(device, retroKey, isJavaPhoneKey)
    }

    data class IntentExtras(
        val device: InputDevice,
        val retroKey: Int,
        val isJavaPhoneKey: Boolean = false,
    )

    @Immutable
    data class PendingKeyConflict(
        val device: InputDevice,
        val inputKey: InputKey,
        val keysLabel: String,
        val conflictingRetroKey: RetroKey? = null,
        val conflictingCombos: List<GamepadComboMapping> = emptyList(),
    ) {
        fun formatTargetLabel(context: Context): String {
            return buildList {
                conflictingRetroKey?.let { add(it.displayName(context)) }
                conflictingCombos.forEach { add(it.displayTitle()) }
            }.joinToString(", ")
        }
    }

    companion object {
        const val REQUEST_DEVICE = "REQUEST_DEVICE"
        const val REQUEST_RETRO_KEY = "REQUEST_RETRO_KEY"
        const val REQUEST_JAVA_PHONE_KEY = "REQUEST_JAVA_PHONE_KEY"
    }
}
