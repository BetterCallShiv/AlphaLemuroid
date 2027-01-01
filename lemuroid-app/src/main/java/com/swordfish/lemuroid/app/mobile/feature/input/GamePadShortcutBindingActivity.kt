package com.swordfish.lemuroid.app.mobile.feature.input

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.Window
import androidx.activity.compose.setContent
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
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
import com.swordfish.lemuroid.app.shared.input.GameShortcutHandler
import com.swordfish.lemuroid.app.shared.input.InputDeviceManager
import com.swordfish.lemuroid.app.shared.input.ShortcutBindingHandler
import com.swordfish.lemuroid.app.shared.input.ShortcutBindingUpdater
import com.swordfish.lemuroid.app.shared.input.UiNavigationShortcutHandler
import com.swordfish.lemuroid.app.shared.input.lemuroiddevice.getLemuroidInputDevice
import com.swordfish.lemuroid.app.shared.settings.GameShortcut
import com.swordfish.lemuroid.app.shared.settings.GameShortcutType
import com.swordfish.lemuroid.app.shared.settings.UiNavigationShortcut
import com.swordfish.lemuroid.app.shared.settings.UiNavigationShortcutType
import com.swordfish.lemuroid.lib.android.RetrogradeActivity
import timber.log.Timber
import javax.inject.Inject

class GamePadShortcutBindingActivity : RetrogradeActivity() {
    @Inject
    lateinit var inputDeviceManager: InputDeviceManager

    private lateinit var device: InputDevice
    private lateinit var baseIntent: Intent

    // Single-shot mode (settings screen): initialized once in onCreate, finished on capture complete.
    private var shortcutBindingUpdater: ShortcutBindingUpdater<*>? = null

    private var activeUpdater by mutableStateOf<ShortcutBindingUpdater<*>?>(null)

    private var refreshTrigger by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        device =
            intent.extras?.getParcelable<InputDevice>(ShortcutBindingUpdater.REQUEST_DEVICE)
                ?: throw IllegalArgumentException("REQUEST_DEVICE has not been passed")

        baseIntent =
            Intent().apply {
                putExtra(ShortcutBindingUpdater.REQUEST_DEVICE, device)
            }

        val isLandscapeNow =
            resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
                resources.configuration.screenWidthDp > resources.configuration.screenHeightDp
        if (UiFullscreenMode.isActiveForContext(applicationContext, isLandscapeNow)) {
            applyImmersiveSystemBarsToWindow(window)
        }

        val requestedShortcutType = intent.extras?.getString(ShortcutBindingUpdater.REQUEST_SHORTCUT_TYPE)

        // Single-shot mode: initialize the updater once outside of composition.
        if (requestedShortcutType != null) {
            setupUpdater(requestedShortcutType)
        }

        setContent {
            val configuration = LocalConfiguration.current
            val isLandscape =
                configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
                    configuration.screenWidthDp > configuration.screenHeightDp
            val isFullscreen = UiFullscreenMode.isActiveForContext(applicationContext, isLandscape)

            AppTheme {
                CompositionLocalProvider(LocalImmersiveUi provides isFullscreen) {
                    var gameShortcuts by remember { mutableStateOf<List<GameShortcut>>(emptyList()) }
                    var uiShortcuts by remember { mutableStateOf<List<UiNavigationShortcut>>(emptyList()) }

                    // Only load shortcut lists in list mode (single-shot mode skips this).
                    if (requestedShortcutType == null) {
                        LaunchedEffect(device, refreshTrigger) {
                            gameShortcuts =
                                inputDeviceManager.getCurrentShortcuts(device)
                                    .filter {
                                        it.type in device.getLemuroidInputDevice().getSupportedShortcuts()
                                    }
                            uiShortcuts = inputDeviceManager.getCurrentUiNavigationShortcuts(device)
                        }
                    }

                    if (requestedShortcutType != null) {
                        // Single-shot capture mode: bind one specific shortcut (used by settings screens).
                        CaptureDialog(
                            updater = shortcutBindingUpdater!!,
                            onComplete = {
                                shortcutBindingUpdater = null
                                finish()
                            },
                        )
                    } else {
                        // List mode: two clearly separated sections — in-game shortcuts and UI navigation shortcuts.
                        ShortcutListScreen(
                            gameShortcuts = gameShortcuts,
                            uiShortcuts = uiShortcuts,
                            onBindGameShortcut = { type ->
                                activeUpdater = createUpdater(type.name)
                            },
                            onBindUiShortcut = { type ->
                                activeUpdater = createUpdater(type.name)
                            },
                        )
                        activeUpdater?.let { updater ->
                            CaptureDialog(
                                updater = updater,
                                onComplete = ::completeActiveCapture,
                            )
                        }
                    }
                }
            }
        }
    }

    private fun createUpdater(shortcutTypeName: String): ShortcutBindingUpdater<*> {
        val handler: ShortcutBindingHandler<*> =
            if (GameShortcutType.entries.any { it.name == shortcutTypeName }) {
                GameShortcutHandler()
            } else {
                UiNavigationShortcutHandler()
            }
        return ShortcutBindingUpdater(
            inputDeviceManager = inputDeviceManager,
            intent =
                Intent(baseIntent).apply {
                    putExtra(ShortcutBindingUpdater.REQUEST_SHORTCUT_TYPE, shortcutTypeName)
                },
            confirmConflicts = true,
            handler = handler,
            maxChordKeys =
                if (handler is UiNavigationShortcutHandler) {
                    1
                } else {
                    ShortcutBindingUpdater.MAX_CHORD_KEYS_DEFAULT
                },
        )
    }

    private fun setupUpdater(shortcutTypeName: String) {
        shortcutBindingUpdater = createUpdater(shortcutTypeName)
    }

    private fun completeActiveCapture() {
        activeUpdater = null
        refreshTrigger += 1
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (isFinishing) return super.dispatchKeyEvent(event)

        // Single-shot mode: activity-level updater, finish when capture completes.
        if (requestedShortcutType != null) {
            shortcutBindingUpdater?.let { updater ->
                if (updater.handleKeyEvent(event, this)) {
                    if (updater.isCompleted) {
                        shortcutBindingUpdater = null
                        finish()
                    }
                    return true
                }
            }
        }
        // List mode: dialog-level updater, close dialog (not activity) when capture completes.
        activeUpdater?.let { updater ->
            if (updater.handleKeyEvent(event, this)) {
                if (updater.isCompleted) {
                    completeActiveCapture()
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (isFinishing) return super.onGenericMotionEvent(event)

        if (requestedShortcutType != null) {
            shortcutBindingUpdater?.let { updater ->
                if (updater.handleMotionEvent(event, this)) {
                    if (updater.isCompleted) {
                        shortcutBindingUpdater = null
                        finish()
                    }
                    return true
                }
            }
        }
        activeUpdater?.let { updater ->
            if (updater.handleMotionEvent(event, this)) {
                if (updater.isCompleted) {
                    completeActiveCapture()
                }
                return true
            }
        }
        return super.onGenericMotionEvent(event)
    }

    private val requestedShortcutType: String?
        get() = intent.extras?.getString(ShortcutBindingUpdater.REQUEST_SHORTCUT_TYPE)

    @dagger.Module
    abstract class Module
}

@Composable
private fun ShortcutListScreen(
    gameShortcuts: List<GameShortcut>,
    uiShortcuts: List<UiNavigationShortcut>,
    onBindGameShortcut: (GameShortcutType) -> Unit,
    onBindUiShortcut: (UiNavigationShortcutType) -> Unit,
) {
    val context = LocalContext.current
    val isImmersive = LocalImmersiveUi.current
    Surface(
        modifier =
            Modifier
                .fillMaxSize()
                .then(if (isImmersive) Modifier else Modifier.systemBarsPadding()),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                stickyHeader {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = context.getString(R.string.section_in_game_shortcuts),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
                if (gameShortcuts.isEmpty()) {
                    item {
                        Text(
                            text = context.getString(R.string.shortcut_list_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                } else {
                    items(gameShortcuts, key = { "game_${it.type.name}" }) { shortcut ->
                        ShortcutRow(
                            title = shortcut.type.displayName(context),
                            subtitle = shortcut.name.ifBlank { context.getString(R.string.none) },
                            onClick = { onBindGameShortcut(shortcut.type) },
                        )
                    }
                }
                stickyHeader {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = context.getString(R.string.section_ui_navigation_shortcuts),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = context.getString(R.string.ui_navigation_shortcuts_description),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                items(uiShortcuts, key = { "ui_${it.type.name}" }) { shortcut ->
                    ShortcutRow(
                        title = shortcut.type.displayName(context),
                        subtitle = shortcut.name.ifBlank { context.getString(R.string.none) },
                        onClick = { onBindUiShortcut(shortcut.type) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ShortcutRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.Start,
        ) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CaptureDialog(
    updater: ShortcutBindingUpdater<*>,
    onComplete: () -> Unit,
) {
    val context = LocalContext.current
    val focusRequester = remember { FocusRequester() }
    val pendingConflict = updater.pendingConflict
    val captureFocusRequested = remember { booleanArrayOf(false) }
    if (pendingConflict != null) {
        captureFocusRequested[0] = false
    }

    fun handleKeyEvent(event: KeyEvent): Boolean {
        Timber.i("Received key event: $event")
        val result = updater.handleKeyEvent(event, context)
        if (updater.isCompleted) {
            onComplete()
        }
        return result
    }

    fun handleMotionEvent(event: MotionEvent): Boolean {
        val result = updater.handleMotionEvent(event, context)
        if (updater.isCompleted) {
            onComplete()
        }
        return result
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
                        updater.getTitle(context)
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
                                    if (updater.pendingConflict != null) {
                                        updater.dismissConflictForNewBinding()
                                    } else {
                                        onComplete()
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
                            pendingConflict.conflictTargetLabel(context),
                        ),
                )
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(text = updater.getMessage(context))
                    if (updater.capturedKeysPreview.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.shortcut_binding_live_keys, updater.capturedKeysPreview),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else if (updater.rejectedKeyHint.isNotEmpty()) {
                        Text(
                            text = updater.rejectedKeyHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        },
        dismissButton = {
            if (pendingConflict != null) {
                TextButton(
                    onClick = {
                        updater.dismissConflictForNewBinding()
                    },
                ) {
                    Text(text = stringResource(R.string.binding_conflict_new))
                }
            } else {
                TextButton(
                    onClick = {
                        updater.clearShortcut()
                        onComplete()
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
                        updater.confirmConflictOverride()
                        onComplete()
                    },
                ) {
                    Text(text = stringResource(R.string.binding_conflict_override))
                }
            } else {
                TextButton(onClick = { onComplete() }) {
                    Text(text = stringResource(android.R.string.cancel))
                }
            }
        },
        onDismissRequest = { onComplete() },
    )
}
