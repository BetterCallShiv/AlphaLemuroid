package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.DialogInterface
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.View
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowInsetsController
import android.view.WindowManager
import androidx.activity.ComponentDialog
import androidx.activity.compose.BackHandler
import androidx.activity.setViewTreeOnBackPressedDispatcherOwner
import androidx.appcompat.app.AlertDialog
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.PopupProperties
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.swordfish.lemuroid.app.mobile.shared.controller.AcquireControllerModalBlock
import com.swordfish.lemuroid.app.mobile.shared.controller.MenuButtonSwapEffect

val LocalImmersiveUi = compositionLocalOf { false }

internal tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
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

internal fun applyImmersiveSystemBarsToWindow(window: Window) {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val attrs = window.attributes
        if (attrs.layoutInDisplayCutoutMode != WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES) {
            attrs.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            window.attributes = attrs
        }
    }
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    controller.systemBarsBehavior =
        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    controller.hide(WindowInsetsCompat.Type.systemBars())
}

private fun applyImmersiveSystemBarsToView(view: View) {
    val dialogWindow = findDialogWindow(view)
    if (dialogWindow != null) {
        applyImmersiveSystemBarsToWindow(dialogWindow)
        return
    }
    val root = view.rootView ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        root.windowInsetsController?.let { controller ->
            controller.systemBarsBehavior =
                WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(android.view.WindowInsets.Type.systemBars())
        }
    } else {
        @Suppress("DEPRECATION")
        root.systemUiVisibility =
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
    }
}

@Composable
fun ImmersiveOverlayWindowEffect(enabled: Boolean = LocalImmersiveUi.current) {
    if (!enabled) return
    val view = LocalView.current
    val context = LocalContext.current

    SideEffect {
        applyImmersiveSystemBarsToView(view)
    }

    DisposableEffect(view, enabled) {
        val root = view.rootView
        applyImmersiveSystemBarsToView(view)
        view.post { applyImmersiveSystemBarsToView(view) }

        val focusListener =
            ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
                if (hasFocus) {
                    applyImmersiveSystemBarsToView(view)
                }
            }
        val attachListener =
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    applyImmersiveSystemBarsToView(view)
                    v.post { applyImmersiveSystemBarsToView(view) }
                }

                override fun onViewDetachedFromWindow(v: View) = Unit
            }

        root?.viewTreeObserver?.addOnWindowFocusChangeListener(focusListener)
        root?.addOnAttachStateChangeListener(attachListener)

        onDispose {
            if (root != null) {
                if (root.viewTreeObserver.isAlive) {
                    root.viewTreeObserver.removeOnWindowFocusChangeListener(focusListener)
                }
                root.removeOnAttachStateChangeListener(attachListener)
            }
            context.findActivity()?.window?.let { activityWindow ->
                applyImmersiveSystemBarsToWindow(activityWindow)
            }
        }
    }
}

fun android.app.Dialog.showImmersiveIfNeeded(activity: Activity) {
    val decorView = activity.window?.decorView
    val activityBarsHidden =
        if (decorView != null) {
            val insets = androidx.core.view.ViewCompat.getRootWindowInsets(decorView)
            insets != null && !insets.isVisible(WindowInsetsCompat.Type.navigationBars())
        } else {
            false
        }
    if (!activityBarsHidden) {
        show()
        applyAppThemeToAlertDialog(activity)
        return
    }
    window?.setFlags(
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
    )
    show()
    applyAppThemeToAlertDialog(activity)
    window?.let { dialogWindow ->
        applyImmersiveSystemBarsToWindow(dialogWindow)
        dialogWindow.clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
    }
}

private fun android.app.Dialog.applyAppThemeToAlertDialog(activity: Activity) {
    val alertDialog = this as? AlertDialog ?: return
    val primaryArgb = resolveAppColorScheme(activity).primary.toArgb()
    listOf(
        DialogInterface.BUTTON_POSITIVE,
        DialogInterface.BUTTON_NEGATIVE,
        DialogInterface.BUTTON_NEUTRAL,
    ).forEach { which ->
        alertDialog.getButton(which)?.setTextColor(primaryArgb)
    }
}

@Composable
fun amoledOverlayBorder(): BorderStroke? {
    return if (LocalAmoledBlack.current) {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    } else {
        null
    }
}

@Composable
fun LemuroidDialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    content: @Composable () -> Unit,
) {
    AcquireControllerModalBlock(true)
    val isImmersive = LocalImmersiveUi.current
    val effectiveProperties =
        if (isImmersive && properties.decorFitsSystemWindows) {
            DialogProperties(
                dismissOnBackPress = properties.dismissOnBackPress,
                dismissOnClickOutside = properties.dismissOnClickOutside,
                securePolicy = properties.securePolicy,
                usePlatformDefaultWidth = properties.usePlatformDefaultWidth,
                decorFitsSystemWindows = false,
            )
        } else {
            properties
        }
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = effectiveProperties,
    ) {
        ImmersiveOverlayWindowEffect(enabled = isImmersive)
        MenuButtonSwapEffect()
        if (isImmersive && properties.decorFitsSystemWindows) {
            Box(modifier = Modifier.imePadding()) {
                content()
            }
        } else {
            content()
        }
    }
}

@Composable
fun LemuroidAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    shape: Shape = AlertDialogDefaults.shape,
    containerColor: Color = AlertDialogDefaults.containerColor,
    iconContentColor: Color = AlertDialogDefaults.iconContentColor,
    titleContentColor: Color = AlertDialogDefaults.titleContentColor,
    textContentColor: Color = AlertDialogDefaults.textContentColor,
    tonalElevation: Dp = AlertDialogDefaults.TonalElevation,
    properties: DialogProperties = DialogProperties(),
) {
    LemuroidDialog(
        onDismissRequest = onDismissRequest,
        properties = properties,
    ) {
        LemuroidAlertDialogSurface(
            confirmButton = confirmButton,
            modifier = modifier,
            dismissButton = dismissButton,
            icon = icon,
            title = title,
            text = text,
            shape = shape,
            containerColor = containerColor,
            iconContentColor = iconContentColor,
            titleContentColor = titleContentColor,
            textContentColor = textContentColor,
            tonalElevation = tonalElevation,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LemuroidAlertDialogSurface(
    confirmButton: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    shape: Shape = AlertDialogDefaults.shape,
    containerColor: Color = AlertDialogDefaults.containerColor,
    iconContentColor: Color = AlertDialogDefaults.iconContentColor,
    titleContentColor: Color = AlertDialogDefaults.titleContentColor,
    textContentColor: Color = AlertDialogDefaults.textContentColor,
    tonalElevation: Dp = AlertDialogDefaults.TonalElevation,
) {
    val isAmoled = LocalAmoledBlack.current
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val isCompactHeight = screenHeightDp < 500
    val maxDialogHeight = (screenHeightDp * 0.90f).dp
    val hasButtons = confirmButton != null || dismissButton != null
    val effectiveContainerColor =
        if (isAmoled && containerColor == AlertDialogDefaults.containerColor) {
            Color.Black
        } else {
            containerColor
        }

    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(max = maxDialogHeight),
        shape = shape,
        color = effectiveContainerColor,
        tonalElevation = if (isAmoled) 0.dp else tonalElevation,
        border = amoledOverlayBorder(),
    ) {
        Column(
            modifier =
                Modifier.padding(
                    start = if (isCompactHeight) 20.dp else 24.dp,
                    end = if (isCompactHeight) 20.dp else 24.dp,
                    top = if (isCompactHeight) 16.dp else 20.dp,
                    bottom =
                        if (hasButtons) {
                            if (isCompactHeight) 10.dp else 14.dp
                        } else {
                            if (isCompactHeight) 14.dp else 18.dp
                        },
                ),
        ) {
            if (icon != null) {
                CompositionLocalProvider(LocalContentColor provides iconContentColor) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(bottom = if (isCompactHeight) 8.dp else 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        icon()
                    }
                }
            }

            if (title != null) {
                CompositionLocalProvider(LocalContentColor provides titleContentColor) {
                    val titleStyle =
                        if (isCompactHeight) {
                            MaterialTheme.typography.titleLarge
                        } else {
                            MaterialTheme.typography.headlineSmall
                        }
                    ProvideTextStyle(titleStyle) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        bottom =
                                            if (text != null) {
                                                if (isCompactHeight) 8.dp else 12.dp
                                            } else {
                                                0.dp
                                            },
                                    ),
                            contentAlignment =
                                if (icon != null) Alignment.Center else Alignment.CenterStart,
                        ) {
                            title()
                        }
                    }
                }
            }

            if (text != null) {
                CompositionLocalProvider(LocalContentColor provides textContentColor) {
                    ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false)
                                    .padding(
                                        bottom =
                                            if (hasButtons) {
                                                if (isCompactHeight) 8.dp else 12.dp
                                            } else {
                                                0.dp
                                            },
                                    ),
                        ) {
                            text()
                        }
                    }
                }
            }

            if (hasButtons) {
                CompositionLocalProvider(
                    LocalContentColor provides MaterialTheme.colorScheme.primary,
                ) {
                    ProvideTextStyle(MaterialTheme.typography.labelLarge) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            dismissButton?.invoke()
                            confirmButton?.invoke()
                        }
                    }
                }
            }
        }
    }
}

fun Activity.showMaterialDialog(
    cancelable: Boolean = true,
    onDismiss: () -> Unit = {},
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    dismissButton: (@Composable (dismiss: () -> Unit) -> Unit)? = null,
    confirmButton: (@Composable (dismiss: () -> Unit) -> Unit)? = null,
): ComponentDialog {
    val dialog = ComponentDialog(this)
    dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
    dialog.setCancelable(cancelable)
    dialog.setCanceledOnTouchOutside(cancelable)

    val lifecycle = (this as? LifecycleOwner)?.lifecycle
    var lifecycleObserver: LifecycleEventObserver? = null
    dialog.setOnDismissListener {
        lifecycleObserver?.let { lifecycle?.removeObserver(it) }
        onDismiss()
    }
    lifecycleObserver =
        LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_DESTROY && dialog.isShowing) {
                dialog.dismiss()
            }
        }.also { lifecycle?.addObserver(it) }

    val dismissAction: () -> Unit = {
        if (dialog.isShowing) {
            dialog.dismiss()
        }
    }

    val composeView =
        ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                MenuButtonSwapEffect()
                AppTheme {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        LemuroidAlertDialogSurface(
                            modifier = Modifier.widthIn(min = 280.dp, max = 480.dp),
                            title = title,
                            text = text,
                            dismissButton = dismissButton?.let { block -> { block(dismissAction) } },
                            confirmButton = confirmButton?.let { block -> { block(dismissAction) } },
                        )
                    }
                }
            }
        }

    dialog.setContentView(composeView)
    dialog.window?.apply {
        decorView.setViewTreeLifecycleOwner(dialog)
        decorView.setViewTreeSavedStateRegistryOwner(dialog)
        decorView.setViewTreeOnBackPressedDispatcherOwner(dialog)
        (this@showMaterialDialog as? ViewModelStoreOwner)?.let {
            decorView.setViewTreeViewModelStoreOwner(it)
        }
        setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
        setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
        addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        setDimAmount(0.55f)
    }

    dialog.showImmersiveIfNeeded(this)
    return dialog
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LemuroidModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    sheetMaxWidth: Dp = BottomSheetDefaults.SheetMaxWidth,
    shape: Shape = BottomSheetDefaults.ExpandedShape,
    containerColor: Color = BottomSheetDefaults.ContainerColor,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    tonalElevation: Dp = BottomSheetDefaults.Elevation,
    scrimColor: Color = BottomSheetDefaults.ScrimColor,
    dragHandle: @Composable (() -> Unit)? = { BottomSheetDefaults.DragHandle() },
    contentWindowInsets: @Composable () -> WindowInsets = { BottomSheetDefaults.windowInsets },
    content: @Composable ColumnScope.() -> Unit,
) {
    AcquireControllerModalBlock(true)
    val isImmersive = LocalImmersiveUi.current
    val isAmoled = LocalAmoledBlack.current
    val effectiveContainerColor =
        if (isAmoled && containerColor == BottomSheetDefaults.ContainerColor) {
            Color.Black
        } else {
            containerColor
        }
    val effectiveWindowInsets: @Composable () -> WindowInsets =
        if (isImmersive) {
            { WindowInsets(0) }
        } else {
            contentWindowInsets
        }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        sheetMaxWidth = sheetMaxWidth,
        shape = shape,
        containerColor = effectiveContainerColor,
        contentColor = contentColor,
        tonalElevation = if (isAmoled) 0.dp else tonalElevation,
        scrimColor = scrimColor,
        dragHandle = dragHandle,
        contentWindowInsets = effectiveWindowInsets,
    ) {
        ImmersiveOverlayWindowEffect(enabled = isImmersive)
        MenuButtonSwapEffect()
        content()
    }
}

@Composable
fun LemuroidDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 0.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val isImmersive = LocalImmersiveUi.current
    val isAmoled = LocalAmoledBlack.current

    BackHandler(enabled = expanded) {
        onDismissRequest()
    }
    AcquireControllerModalBlock(expanded)

    val backgroundColor =
        if (isAmoled) {
            Color.Black
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }
    val styledModifier =
        modifier
            .background(backgroundColor)
            .let { base ->
                if (isAmoled) {
                    base.border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(4.dp),
                    )
                } else {
                    base
                }
            }

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = styledModifier,
        offset = offset,
        properties =
            PopupProperties(
                focusable = true,
                dismissOnBackPress = true,
                dismissOnClickOutside = true,
            ),
    ) {
        ImmersiveOverlayWindowEffect(enabled = isImmersive)
        MenuButtonSwapEffect()
        content()
    }
}
