package com.swordfish.lemuroid.app.mobile.feature.input

import android.content.res.Configuration
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.Window
import androidx.activity.compose.setContent
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.main.UiFullscreenMode
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.AppTheme
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LocalImmersiveUi
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.applyImmersiveSystemBarsToWindow
import com.swordfish.lemuroid.app.shared.input.InputDeviceManager
import com.swordfish.lemuroid.app.shared.input.ShortcutBindingUpdater
import com.swordfish.lemuroid.lib.android.RetrogradeActivity
import timber.log.Timber
import javax.inject.Inject

class GamePadShortcutBindingActivity : RetrogradeActivity() {
    @Inject
    lateinit var inputDeviceManager: InputDeviceManager

    private lateinit var shortcutBindingUpdater: ShortcutBindingUpdater

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val isLandscapeNow =
            resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
                resources.configuration.screenWidthDp > resources.configuration.screenHeightDp
        if (UiFullscreenMode.isActiveForContext(applicationContext, isLandscapeNow)) {
            applyImmersiveSystemBarsToWindow(window)
        }

        shortcutBindingUpdater =
            ShortcutBindingUpdater(
                inputDeviceManager = inputDeviceManager,
                intent = intent,
                confirmConflicts = true,
            )

        setContent {
            val configuration = LocalConfiguration.current
            val isLandscape =
                configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
                    configuration.screenWidthDp > configuration.screenHeightDp
            val isFullscreen = UiFullscreenMode.isActiveForContext(applicationContext, isLandscape)

            AppTheme {
                CompositionLocalProvider(LocalImmersiveUi provides isFullscreen) {
                    val focusRequester = remember { FocusRequester() }
                    val previewText = shortcutBindingUpdater.capturedKeysPreview
                    val pendingConflict = shortcutBindingUpdater.pendingConflict
                    val captureFocusRequested = remember { booleanArrayOf(false) }
                    if (pendingConflict != null) {
                        captureFocusRequested[0] = false
                    }

                    LemuroidAlertDialog(
                        modifier =
                            if (pendingConflict == null) {
                                Modifier
                                    .focusRequester(focusRequester)
                                    .focusable()
                                    .onKeyEvent { handleKeyEvent(it.nativeKeyEvent) }
                                    .onGloballyPositioned {
                                        if (!captureFocusRequested[0] &&
                                            runCatching { focusRequester.requestFocus() }.isSuccess
                                        ) {
                                            captureFocusRequested[0] = true
                                        }
                                    }
                            } else {
                                Modifier
                            },
                        properties =
                            DialogProperties(
                                dismissOnBackPress = false,
                                dismissOnClickOutside = true,
                            ),
                        title = {
                            Text(
                                text =
                                    if (pendingConflict != null) {
                                        stringResource(R.string.binding_conflict_title)
                                    } else {
                                        shortcutBindingUpdater.getTitle(applicationContext)
                                    },
                            )
                        },
                        text = {
                            val dialogView = LocalView.current
                            DisposableEffect(dialogView, pendingConflict != null) {
                                val dialogWindow = findDialogWindow(dialogView)
                                val previousCallback = dialogWindow?.callback
                                if (dialogWindow != null && previousCallback != null) {
                                    dialogWindow.callback =
                                        object : Window.Callback by previousCallback {
                                            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                                                if (handleKeyEvent(event)) {
                                                    return true
                                                }
                                                val isVirtualBack =
                                                    event.keyCode == KeyEvent.KEYCODE_BACK &&
                                                        (event.device == null || event.device.isVirtual)
                                                if (isVirtualBack && event.action == KeyEvent.ACTION_UP) {
                                                    if (shortcutBindingUpdater.pendingConflict != null) {
                                                        shortcutBindingUpdater.dismissConflictForNewBinding()
                                                    } else {
                                                        finish()
                                                    }
                                                    return true
                                                }
                                                return previousCallback.dispatchKeyEvent(event)
                                            }

                                            override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
                                                if (handleMotionEvent(event)) {
                                                    return true
                                                }
                                                return previousCallback.dispatchGenericMotionEvent(event)
                                            }
                                        }
                                }
                                val rootView = dialogView.rootView
                                rootView.setOnGenericMotionListener { _, event ->
                                    handleMotionEvent(event)
                                }
                                onDispose {
                                    rootView.setOnGenericMotionListener(null)
                                    if (dialogWindow != null && previousCallback != null) {
                                        dialogWindow.callback = previousCallback
                                    }
                                }
                            }
                            if (pendingConflict != null) {
                                Text(
                                    text =
                                        stringResource(
                                            R.string.binding_conflict_message,
                                            pendingConflict.keysLabel,
                                            pendingConflict.conflictTargetLabel,
                                        ),
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(text = shortcutBindingUpdater.getMessage(applicationContext))
                                    if (previewText.isNotEmpty()) {
                                        Text(
                                            text = stringResource(R.string.shortcut_binding_live_keys, previewText),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        },
                        dismissButton = {
                            if (pendingConflict != null) {
                                TextButton(
                                    onClick = {
                                        shortcutBindingUpdater.dismissConflictForNewBinding()
                                    },
                                ) {
                                    Text(text = stringResource(R.string.binding_conflict_new))
                                }
                            } else {
                                TextButton(
                                    onClick = {
                                        shortcutBindingUpdater.clearShortcut()
                                        finish()
                                    },
                                ) {
                                    Text(text = stringResource(R.string.shortcut_binding_clear))
                                }
                            }
                        },
                        confirmButton = {
                            if (pendingConflict != null) {
                                TextButton(
                                    onClick = {
                                        shortcutBindingUpdater.confirmConflictOverride()
                                        finish()
                                    },
                                ) {
                                    Text(text = stringResource(R.string.binding_conflict_override))
                                }
                            } else {
                                TextButton(onClick = { finish() }) {
                                    Text(text = stringResource(android.R.string.cancel))
                                }
                            }
                        },
                        onDismissRequest = { finish() },
                    )
                }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (handleKeyEvent(event)) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (handleMotionEvent(event)) {
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    private fun handleMotionEvent(event: MotionEvent): Boolean {
        val result = shortcutBindingUpdater.handleMotionEvent(event)
        if (shortcutBindingUpdater.isCompleted) {
            finish()
        }
        return result
    }

    private fun handleKeyEvent(event: KeyEvent): Boolean {
        Timber.i("Received key event: $event")
        val result = shortcutBindingUpdater.handleKeyEvent(event)
        if (shortcutBindingUpdater.isCompleted) {
            finish()
        }
        return result
    }

    private fun findDialogWindow(view: View): Window? {
        var parent = view.parent
        while (parent != null) {
            if (parent is DialogWindowProvider) {
                return parent.window
            }
            parent = parent.parent
        }
        return null
    }

    @dagger.Module
    abstract class Module
}
