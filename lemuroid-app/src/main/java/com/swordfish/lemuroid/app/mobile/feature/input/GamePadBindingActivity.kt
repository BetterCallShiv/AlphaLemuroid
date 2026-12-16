package com.swordfish.lemuroid.app.mobile.feature.input

import android.content.res.Configuration
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.compose.setContent
import androidx.compose.foundation.focusable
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
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.main.UiFullscreenMode
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.AppTheme
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LocalImmersiveUi
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.applyImmersiveSystemBarsToWindow
import com.swordfish.lemuroid.app.shared.input.InputBindingUpdater
import com.swordfish.lemuroid.app.shared.input.InputDeviceManager
import com.swordfish.lemuroid.lib.android.RetrogradeActivity
import timber.log.Timber
import javax.inject.Inject

class GamePadBindingActivity : RetrogradeActivity() {
    @Inject
    lateinit var inputDeviceManager: InputDeviceManager

    private lateinit var inputBindingUpdater: InputBindingUpdater

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val isLandscapeNow =
            resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
                resources.configuration.screenWidthDp > resources.configuration.screenHeightDp
        if (UiFullscreenMode.isActiveForContext(applicationContext, isLandscapeNow)) {
            applyImmersiveSystemBarsToWindow(window)
        }

        inputBindingUpdater =
            InputBindingUpdater(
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
                    val context = LocalContext.current
                    val focusRequester = remember { FocusRequester() }
                    val pendingConflict = inputBindingUpdater.pendingConflict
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
                        title = {
                            Text(
                                text =
                                    if (pendingConflict != null) {
                                        stringResource(R.string.binding_conflict_title)
                                    } else {
                                        inputBindingUpdater.getTitle(applicationContext)
                                    },
                            )
                        },
                        text = {
                            val rootView = LocalView.current.rootView
                            DisposableEffect(rootView) {
                                rootView.setOnGenericMotionListener { _, event ->
                                    handleMotionEvent(event)
                                }
                                onDispose {
                                    rootView.setOnGenericMotionListener(null)
                                }
                            }
                            if (pendingConflict != null) {
                                val targetName = pendingConflict.conflictingRetroKey.displayName(context)
                                Text(
                                    text =
                                        stringResource(
                                            R.string.binding_conflict_message,
                                            pendingConflict.keysLabel,
                                            targetName,
                                        ),
                                )
                            } else {
                                Text(text = inputBindingUpdater.getMessage(applicationContext))
                            }
                        },
                        dismissButton =
                            if (pendingConflict != null) {
                                {
                                    TextButton(
                                        onClick = {
                                            inputBindingUpdater.dismissConflictForNewBinding()
                                        },
                                    ) {
                                        Text(text = stringResource(R.string.binding_conflict_new))
                                    }
                                }
                            } else {
                                null
                            },
                        confirmButton =
                            if (pendingConflict != null) {
                                {
                                    TextButton(
                                        onClick = {
                                            inputBindingUpdater.confirmConflictOverride()
                                            finish()
                                        },
                                    ) {
                                        Text(text = stringResource(R.string.binding_conflict_override))
                                    }
                                }
                            } else {
                                null
                            },
                        onDismissRequest = { finish() },
                    )
                }
            }
        }
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (handleMotionEvent(event)) {
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    private fun handleMotionEvent(event: MotionEvent): Boolean {
        val result = inputBindingUpdater.handleMotionEvent(event)
        if (inputBindingUpdater.isCompleted) {
            finish()
        }
        return result
    }

    private fun handleKeyEvent(event: KeyEvent): Boolean {
        Timber.i("Received key event: $event")
        val result = inputBindingUpdater.handleKeyEvent(event)

        if (inputBindingUpdater.isCompleted) {
            finish()
        }

        return result
    }

    @dagger.Module
    abstract class Module
}
