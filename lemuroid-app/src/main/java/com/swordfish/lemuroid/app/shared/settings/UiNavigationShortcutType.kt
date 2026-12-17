package com.swordfish.lemuroid.app.shared.settings

import android.view.InputDevice
import com.swordfish.lemuroid.app.shared.input.InputKey
import kotlinx.serialization.Serializable

@Serializable
enum class UiNavigationShortcutType {
    HOME,
    SEARCH,
    FAVORITES,
    SYSTEMS,
    SETTINGS;

    fun displayName(): String =
        when (this) {
            HOME -> "Home"
            SEARCH -> "Search"
            FAVORITES -> "Favorites"
            SYSTEMS -> "Systems"
            SETTINGS -> "Settings"
        }
}

data class UiNavigationShortcut(
    val type: UiNavigationShortcutType,
    val keys: Set<Int>,
) {
    val name: String = keys.joinToString(" + ") { InputKey(it).displayName() }

    companion object {
        // UI navigation shortcuts always default to None / Unassigned (hard rule #2).
        fun getDefault(
            inputDevice: InputDevice,
            type: UiNavigationShortcutType,
        ): UiNavigationShortcut? = null
    }
}
