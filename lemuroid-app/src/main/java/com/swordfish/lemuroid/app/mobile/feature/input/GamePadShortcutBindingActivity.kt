package com.swordfish.lemuroid.app.mobile.feature.input

import android.content.res.Configuration
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.compose.setContent
import androidx.compose.foundation.focusable
import androidx.compose.material3.Text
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

        shortcutBindingUpdater = ShortcutBindingUpdater(inputDeviceManager, intent)

        setContent {
            val configuration = LocalConfiguration.current
            val isLandscape =
                configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
                    configuration.screenWidthDp > configuration.screenHeightDp
            val isFullscreen = UiFullscreenMode.isActiveForContext(applicationContext, isLandscape)

            AppTheme {
                CompositionLocalProvider(LocalImmersiveUi provides isFullscreen) {
                    val focusRequester = remember { FocusRequester() }

                    LemuroidAlertDialog(
                        modifier =
                            Modifier
                                .focusRequester(focusRequester)
                                .focusable()
                                .onKeyEvent { handleKeyEvent(it.nativeKeyEvent) }
                                .onGloballyPositioned { focusRequester.requestFocus() },
                        title = { Text(text = shortcutBindingUpdater.getTitle(applicationContext)) },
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
                            Text(text = shortcutBindingUpdater.getMessage(applicationContext))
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
        val result = shortcutBindingUpdater.handleMotionEvent(event)
        if (shortcutBindingUpdater.isCompleted) {
            finish()
        }
        return result
    }

    private fun handleKeyEvent(event: KeyEvent): Boolean {
        Timber.i("Received key event: $event")
        val result = shortcutBindingUpdater.handleKeyEvent(event)

        if (event.action == KeyEvent.ACTION_UP && result) {
            finish()
        }

        return result
    }

    @dagger.Module
    abstract class Module
}
