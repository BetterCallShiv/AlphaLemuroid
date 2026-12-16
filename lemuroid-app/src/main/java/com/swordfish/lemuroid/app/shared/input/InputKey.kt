package com.swordfish.lemuroid.app.shared.input

import android.view.KeyEvent
import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
@JvmInline
value class InputKey(val keyCode: Int) {
    fun displayName(): String {
        return when (keyCode) {
            KeyEvent.KEYCODE_BUTTON_THUMBL -> "L3"
            KeyEvent.KEYCODE_BUTTON_THUMBR -> "R3"
            KeyEvent.KEYCODE_BUTTON_MODE -> "Options"
            KeyEvent.KEYCODE_BACK -> "Back"
            KeyEvent.KEYCODE_UNKNOWN -> " - "
            in KeyEvent.KEYCODE_BUTTON_1..KeyEvent.KEYCODE_BUTTON_16 ->
                "Button ${keyCode - KeyEvent.KEYCODE_BUTTON_1 + 1}"
            in 313..316 ->
                "Macro ${keyCode - 313 + 1}"
            else ->
                KeyEvent.keyCodeToString(keyCode)
                    .split("_")
                    .last()
                    .lowercase()
                    .replaceFirstChar { it.titlecase(Locale.ENGLISH) }
        }
    }
}
