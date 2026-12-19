package com.swordfish.lemuroid.app.mobile.feature.input

import android.app.Activity
import android.content.Intent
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.main.UiFullscreenMode
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.AppTheme
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LocalImmersiveUi
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.applyImmersiveSystemBarsToWindow
import com.swordfish.lemuroid.app.shared.input.ComboBindingUpdater
import com.swordfish.lemuroid.app.shared.input.InputDeviceManager
import com.swordfish.lemuroid.lib.android.RetrogradeActivity
import javax.inject.Inject

class GamePadComboBindingActivity : RetrogradeActivity() {
    @Inject
    lateinit var inputDeviceManager: InputDeviceManager

    private lateinit var comboBindingUpdater: ComboBindingUpdater

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val isLandscapeNow =
            resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
                resources.configuration.screenWidthDp > resources.configuration.screenHeightDp
        if (UiFullscreenMode.isActiveForContext(applicationContext, isLandscapeNow)) {
            applyImmersiveSystemBarsToWindow(window)
        }

        comboBindingUpdater =
            ComboBindingUpdater(
                inputDeviceManager = inputDeviceManager,
                intent = intent,
            )

        setContent {
            val configuration = LocalConfiguration.current
            val isLandscape =
                configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
                    configuration.screenWidthDp > configuration.screenHeightDp
            val isFullscreen = UiFullscreenMode.isActiveForContext(applicationContext, isLandscape)

            AppTheme {
                CompositionLocalProvider(LocalImmersiveUi provides isFullscreen) {
                    val context = LocalContext.current
                    val focusRequester = remember { FocusRequester() }
                    val pendingConflict = comboBindingUpdater.pendingConflict
                    val captureFocusRequested = remember { booleanArrayOf(false) }
                    if (pendingConflict != null) {
                        captureFocusRequested[0] = false
                    }

                    fun finishIfCompleted() {
                        val result = comboBindingUpdater.capturedResult ?: return
                        setResult(
                            Activity.RESULT_OK,
                            Intent().apply {
                                putExtra(ComboBindingUpdater.RESULT_INPUT_KEY_CODE, result.inputKeyCode)
                                putExtra(ComboBindingUpdater.RESULT_CLEAR_CONFLICTS, result.clearConflicts)
                            },
                        )
                        finish()
                    }

                    fun findDialogWindow(view: View): Window? {
                        var parent = view.parent
                        while (parent != null) {
                            if (parent is DialogWindowProvider) {
                                return parent.window
                            }
                            parent = parent.parent
                        }
                        return null
                    }

                    LemuroidAlertDialog(
                        modifier =
                            if (pendingConflict == null) {
                                Modifier
                                    .focusRequester(focusRequester)
                                    .focusable()
                                    .onKeyEvent { keyEvent ->
                                        val handled =
                                            comboBindingUpdater.handleKeyEvent(keyEvent.nativeKeyEvent, context)
                                        if (comboBindingUpdater.isCompleted) {
                                            finishIfCompleted()
                                        }
                                        handled
                                    }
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
                                        comboBindingUpdater.getTitle(context)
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
                                                if (comboBindingUpdater.handleKeyEvent(event, context)) {
                                                    if (comboBindingUpdater.isCompleted) {
                                                        finishIfCompleted()
                                                    }
                                                    return true
                                                }
                                                val isVirtualBack =
                                                    event.keyCode == KeyEvent.KEYCODE_BACK &&
                                                        (event.device == null || event.device.isVirtual)
                                                if (isVirtualBack && event.action == KeyEvent.ACTION_UP) {
                                                    if (comboBindingUpdater.pendingConflict != null) {
                                                        comboBindingUpdater.dismissConflictForNewBinding()
                                                    } else {
                                                        finish()
                                                    }
                                                    return true
                                                }
                                                return previousCallback.dispatchKeyEvent(event)
                                            }

                                            override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
                                                if (comboBindingUpdater.handleMotionEvent(event, context)) {
                                                    if (comboBindingUpdater.isCompleted) {
                                                        finishIfCompleted()
                                                    }
                                                    return true
                                                }
                                                return previousCallback.dispatchGenericMotionEvent(event)
                                            }
                                        }
                                }
                                val rootView = dialogView.rootView
                                rootView.setOnGenericMotionListener { _, event ->
                                    val handled = comboBindingUpdater.handleMotionEvent(event, context)
                                    if (comboBindingUpdater.isCompleted) {
                                        finishIfCompleted()
                                    }
                                    handled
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
                                    Text(text = comboBindingUpdater.getMessage(context))
                                    if (comboBindingUpdater.rejectedKeyHint.isNotEmpty()) {
                                        Text(
                                            text = comboBindingUpdater.rejectedKeyHint,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                        },
                        dismissButton = {
                            if (pendingConflict != null) {
                                TextButton(onClick = { comboBindingUpdater.dismissConflictForNewBinding() }) {
                                    Text(text = stringResource(R.string.binding_conflict_new))
                                }
                            } else {
                                TextButton(
                                    onClick = {
                                        comboBindingUpdater.clearBinding()
                                        finishIfCompleted()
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
                                        comboBindingUpdater.confirmConflictOverride()
                                        finishIfCompleted()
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

    @dagger.Module
    abstract class Module
}
