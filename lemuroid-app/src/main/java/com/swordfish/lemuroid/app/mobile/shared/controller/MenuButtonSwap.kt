package com.swordfish.lemuroid.app.mobile.shared.controller

import android.content.Context
import android.os.Build
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.tv.shared.TVHelper
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper

object MenuButtonSwap {
    fun handle(
        view: View,
        event: KeyEvent,
        send: (KeyEvent) -> Boolean,
    ): Boolean {
        val keyCode =
            when (event.keyCode) {
                KeyEvent.KEYCODE_BUTTON_A -> KeyEvent.KEYCODE_BACK
                KeyEvent.KEYCODE_BUTTON_B -> KeyEvent.KEYCODE_DPAD_CENTER
                else -> return false
            }
        if (!isEnabled(view.context)) return false
        if (event.repeatCount > 0) return true
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER && view.isInTouchMode) {
            view.requestFocusFromTouch()
            return true
        }
        if (keyCode == KeyEvent.KEYCODE_BACK && closeKeyboard(view, event)) return true
        send(
            KeyEvent(
                event.downTime,
                event.eventTime,
                event.action,
                keyCode,
                event.repeatCount,
                event.metaState,
                event.deviceId,
                event.scanCode,
                event.flags,
                event.source,
            ),
        )
        return true
    }

    private fun isEnabled(context: Context): Boolean {
        val key = context.getString(R.string.pref_key_swap_menu_buttons)
        return SharedPreferencesHelper.getSharedPreferences(context).getBoolean(key, false) && !TVHelper.isTV(context)
    }

    private fun closeKeyboard(
        view: View,
        event: KeyEvent,
    ): Boolean {
        val insets = ViewCompat.getRootWindowInsets(view) ?: return false
        if (!insets.isVisible(WindowInsetsCompat.Type.ime())) return false
        if (event.action == KeyEvent.ACTION_UP) {
            val inputMethodManager = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            inputMethodManager.hideSoftInputFromWindow(view.windowToken, 0)
        }
        return true
    }
}

@Composable
fun MenuButtonSwapEffect() {
    val view = LocalView.current
    DisposableEffect(view) {
        val swap = { target: View, event: KeyEvent ->
            MenuButtonSwap.handle(target, event) { target.rootView.dispatchKeyEvent(it) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val listener = View.OnUnhandledKeyEventListener { target, event -> swap(target, event) }
            view.addOnUnhandledKeyEventListener(listener)
            onDispose { view.removeOnUnhandledKeyEventListener(listener) }
        } else {
            view.setOnKeyListener { target, _, event -> swap(target, event) }
            onDispose { view.setOnKeyListener(null) }
        }
    }
}
