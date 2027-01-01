package com.swordfish.lemuroid.app.mobile.feature.game

import android.graphics.RectF
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.RotateLeft
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.constraintlayout.compose.ConstraintLayout
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.swordfish.lemuroid.app.mobile.feature.game.overlay.DisplayCutoutInsetsPx
import com.swordfish.lemuroid.app.mobile.feature.game.overlay.RetroArchInputBridge
import com.swordfish.lemuroid.app.mobile.feature.game.overlay.RetroArchOverlayLayer
import com.swordfish.lemuroid.app.mobile.feature.game.overlay.computePageRectPx
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidDialog
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LocalAmoledBlack
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.amoledOverlayBorder
import com.swordfish.lemuroid.app.shared.game.BaseGameScreenViewModel
import com.swordfish.lemuroid.app.shared.settings.GameSpeed
import com.swordfish.lemuroid.app.shared.settings.HapticFeedbackMode
import com.swordfish.lemuroid.app.shared.settings.SettingsScope
import com.swordfish.lemuroid.lib.controller.ControllerConfig
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.HudVisualStyle
import com.swordfish.touchinput.radial.LemuroidPadTheme
import com.swordfish.touchinput.radial.LocalActiveComboIds
import com.swordfish.touchinput.radial.LocalAnalogLockStates
import com.swordfish.touchinput.radial.LocalBeanShoulderButtons
import com.swordfish.touchinput.radial.LocalComboPressedKeys
import com.swordfish.touchinput.radial.LocalCurrentFps
import com.swordfish.touchinput.radial.LocalFastForwardEnabled
import com.swordfish.touchinput.radial.LocalFpsCounterEnabled
import com.swordfish.touchinput.radial.LocalHideScreenshotButton
import com.swordfish.touchinput.radial.LocalKeypadVisible
import com.swordfish.touchinput.radial.LocalLatchHapticEnabled
import com.swordfish.touchinput.radial.LocalLatchHoldProgress
import com.swordfish.touchinput.radial.LocalLatchedKeys
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import com.swordfish.touchinput.radial.LocalPsxLeftJoystick
import com.swordfish.touchinput.radial.LocalSwapThreeDsDpadJoystick
import com.swordfish.touchinput.radial.LocalRewindActive
import com.swordfish.touchinput.radial.LocalRewindEnabled
import com.swordfish.touchinput.radial.LocalSlowMotionLabel
import com.swordfish.touchinput.radial.layouts.CustomHudOverlay
import com.swordfish.touchinput.radial.layouts.FpsCounterHudBadge
import com.swordfish.touchinput.radial.layouts.RewindHudButton
import com.swordfish.touchinput.radial.layouts.hudLayoutDirection
import com.swordfish.touchinput.radial.layouts.resolveHudControlBounds
import com.swordfish.touchinput.radial.layouts.shared.rememberIsPortraitScreen
import com.swordfish.touchinput.radial.sensors.TiltConfiguration
import com.swordfish.touchinput.radial.settings.HudControlIds
import com.swordfish.touchinput.radial.settings.LocalHudControlBoundsRecorder
import com.swordfish.touchinput.radial.settings.TouchControllerID
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.settings.getHudControlSpecs
import com.swordfish.touchinput.radial.settings.trackHudBounds
import gg.padkit.PadKit
import gg.padkit.config.HapticFeedbackType
import gg.padkit.inputstate.InputState
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt
import timber.log.Timber

@Composable
fun MobileGameScreen(viewModel: BaseGameScreenViewModel) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isLandscape = constraints.maxWidth > constraints.maxHeight

        LaunchedEffect(isLandscape) {
            val orientation =
                if (isLandscape) {
                    TouchControllerSettingsManager.Orientation.LANDSCAPE
                } else {
                    TouchControllerSettingsManager.Orientation.PORTRAIT
                }
            viewModel.onScreenOrientationChanged(orientation)
        }

        val controllerConfigState = viewModel.getTouchControllerConfig().collectAsState(null)
        val initialTouchControlsVisible = remember(viewModel) { viewModel.isTouchControllerVisibleNow() }
        val touchControlsVisibleState = viewModel.isTouchControllerVisible().collectAsState(initialTouchControlsVisible)
        val touchControllerSettingsState =
            viewModel
                .getTouchControlsSettings(LocalDensity.current, WindowInsets.displayCutout)
                .collectAsState(null)

        val touchControllerSettings = touchControllerSettingsState.value
        val currentControllerConfig = controllerConfigState.value

        val tiltConfiguration = viewModel.getTiltConfiguration().collectAsState(TiltConfiguration.Disabled)
        val tiltSimulatedStates = viewModel.getSimulatedTiltEvents().collectAsState(InputState())
        val tiltSimulatedControls = remember { derivedStateOf { tiltConfiguration.value.controlIds() } }

        val touchGamePads = currentControllerConfig?.getTouchControllerConfig()
        val leftGamePad = touchGamePads?.leftComposable
        val rightGamePad = touchGamePads?.rightComposable
        val centerGamePad = touchGamePads?.centerComposable

        val hapticFeedbackMode =
            viewModel
                .getTouchHapticFeedbackMode()
                .collectAsState(HapticFeedbackMode.NONE)

        val padHapticFeedback =
            when (hapticFeedbackMode.value) {
                HapticFeedbackMode.NONE -> HapticFeedbackType.NONE
                HapticFeedbackMode.PRESS -> HapticFeedbackType.PRESS
                HapticFeedbackMode.PRESS_RELEASE -> HapticFeedbackType.PRESS_RELEASE
            }

        val isWaitingForPicture by viewModel.isWaitingForPicture.collectAsState()
        val showAdvancedHudEditor = viewModel.isAdvancedHudEditorShown().collectAsState(false).value
        val showFpsCounter by viewModel.getShowFpsCounterFlow().collectAsState()
        val activeOverlayState by viewModel.getActiveOverlayStateFlow().collectAsState()
        val overlaySettings = activeOverlayState.settings
        val touchLayer = if (overlaySettings.enabled) activeOverlayState.touchLayer else null
        val bezelLayer = if (overlaySettings.enabled) activeOverlayState.bezelLayer else null
        val effectLayer = if (overlaySettings.enabled) activeOverlayState.effectLayer else null
        var touchPageIndex by
            remember(touchLayer?.overlayId, isLandscape) {
                mutableIntStateOf(touchLayer?.config?.selectInitialPageIndex(isLandscape) ?: 0)
            }
        var bezelPageIndex by
            remember(bezelLayer?.overlayId, isLandscape) {
                mutableIntStateOf(bezelLayer?.config?.selectInitialPageIndex(isLandscape) ?: 0)
            }
        var effectPageIndex by
            remember(effectLayer?.overlayId, isLandscape) {
                mutableIntStateOf(effectLayer?.config?.selectInitialPageIndex(isLandscape) ?: 0)
            }
        val overlayInputBridge =
            remember(viewModel) {
                RetroArchInputBridge(viewModel.overlayActionHandler)
            }
        val globalHudStyle = viewModel.getGlobalTouchHudStyleFlow().collectAsState(HudVisualStyle.DEFAULT).value
        val hideScreenshotButton by viewModel.getHideScreenshotButtonFlow().collectAsState(false)
        val saveStatesSupported by viewModel.getSaveStatesSupportedFlow().collectAsState()
        val beanLrButtons by viewModel.getBeanLrButtonsFlow().collectAsState(false)
        val psxLeftJoystick by viewModel.getPsxLeftJoystickFlow().collectAsState(false)
        val swapThreeDsDpadJoystick by viewModel.getSwapThreeDsDpadJoystickFlow().collectAsState(false)
        val density = LocalDensity.current
        val screenWidthDp = with(density) { constraints.maxWidth.toDp().value }
        val screenHeightDp = with(density) { constraints.maxHeight.toDp().value }
        val avoidDisplayCutout by viewModel.getAvoidDisplayCutoutFlow().collectAsState(true)
        val topCutoutPx = WindowInsets.displayCutout.getTop(density).toFloat()
        val bottomCutoutPx = WindowInsets.displayCutout.getBottom(density).toFloat()
        val topCutoutInsetDp = with(density) { topCutoutPx.toDp().value }
        val leftCutoutPx = WindowInsets.displayCutout.getLeft(density, LayoutDirection.Ltr).toFloat()
        val rightCutoutPx = WindowInsets.displayCutout.getRight(density, LayoutDirection.Ltr).toFloat()
        val canvasAspectRatio =
            if (constraints.maxHeight > 0) {
                constraints.maxWidth.toFloat() / constraints.maxHeight.toFloat()
            } else {
                1f
            }
        val topCutoutFraction =
            if (avoidDisplayCutout && constraints.maxHeight > 0) {
                topCutoutPx / constraints.maxHeight.toFloat()
            } else {
                0f
            }
        val bottomCutoutFraction =
            if (avoidDisplayCutout && constraints.maxHeight > 0) {
                bottomCutoutPx / constraints.maxHeight.toFloat()
            } else {
                0f
            }
        val leftCutoutFraction =
            if (avoidDisplayCutout && constraints.maxWidth > 0) {
                leftCutoutPx / constraints.maxWidth.toFloat()
            } else {
                0f
            }
        val rightCutoutFraction =
            if (avoidDisplayCutout && constraints.maxWidth > 0) {
                rightCutoutPx / constraints.maxWidth.toFloat()
            } else {
                0f
            }
        val overlayCutoutInsets =
            if (avoidDisplayCutout && overlaySettings.avoidDisplayCutout) {
                DisplayCutoutInsetsPx(
                    left = leftCutoutPx,
                    top = topCutoutPx,
                    right = rightCutoutPx,
                    bottom = bottomCutoutPx,
                )
            } else {
                DisplayCutoutInsetsPx.Zero
            }
        val retroViewState by viewModel.getRetroGameViewFlow().collectAsState()
        val gameAspectRatio = retroViewState?.getGameAspectRatio()?.collectAsState()?.value
        val viewportAlignment by viewModel.getViewportAlignmentFlow().collectAsState("center")
        val aspectRatioMode by viewModel.getAspectRatioModeFlow().collectAsState()
        val overscanCrop by viewModel.getOverscanCropFlow().collectAsState()
        val effectiveAspectRatio =
            when (aspectRatioMode) {
                "stretch" -> null
                "4_3" -> 4f / 3f
                "16_9" -> 16f / 9f
                else -> gameAspectRatio
            }
        val measuredControlBounds =
            remember(currentControllerConfig?.touchControllerID, isLandscape) {
                mutableStateMapOf<String, Rect>()
            }
        var editorDraft by remember { mutableStateOf<TouchControllerSettingsManager.Settings?>(null) }
        var editorBaseline by remember { mutableStateOf<TouchControllerSettingsManager.Settings?>(null) }
        var editorInitialSettings by remember { mutableStateOf<TouchControllerSettingsManager.Settings?>(null) }
        var showHiddenInEditor by remember { mutableStateOf(true) }

        LaunchedEffect(isLandscape, currentControllerConfig?.touchControllerID) {
            editorDraft = null
            editorBaseline = null
            editorInitialSettings = null
            viewModel.showAdvancedHudEditor(false)
        }

        val effectiveSettings =
            if (showAdvancedHudEditor) {
                editorDraft ?: touchControllerSettings
            } else {
                touchControllerSettings
            }
        val touchControlsVisible = touchControlsVisibleState.value
        val hasPhysicalGamepad = !touchControlsVisible
        val showInteractiveOverlay =
            touchLayer != null &&
                !showAdvancedHudEditor &&
                (!hasPhysicalGamepad || !overlaySettings.hideWhenGamepadConnected)
        val showBezelOverlay =
            bezelLayer != null &&
                (!hasPhysicalGamepad || overlaySettings.showBezelWhenGamepadConnected)
        val showEffectOverlay = effectLayer != null
        val hideBuiltInForOverlay =
            showInteractiveOverlay && overlaySettings.hideBuiltInTouchControls
        val effectiveTouchControlsVisible = touchControlsVisible && !hideBuiltInForOverlay
        val touchActivePage =
            touchLayer?.config?.let { cfg ->
                cfg.pages.getOrNull(touchPageIndex) ?: cfg.pages.firstOrNull()
            }
        val bezelActivePage =
            bezelLayer?.config?.let { cfg ->
                cfg.pages.getOrNull(bezelPageIndex) ?: cfg.pages.firstOrNull()
            }
        val activeCutoutPair =
            when {
                showInteractiveOverlay && touchActivePage != null ->
                    touchLayer.cutoutForPage(touchActivePage.index)?.let { touchActivePage to it }
                        ?: if (showBezelOverlay && bezelActivePage != null) {
                            bezelLayer.cutoutForPage(bezelActivePage.index)?.let { bezelActivePage to it }
                        } else {
                            null
                        }
                showBezelOverlay && bezelActivePage != null ->
                    bezelLayer.cutoutForPage(bezelActivePage.index)?.let { bezelActivePage to it }
                else -> null
            }

        LaunchedEffect(hideBuiltInForOverlay) {
            if (hideBuiltInForOverlay) {
                viewModel.clearVirtualInputs()
            }
        }

        LaunchedEffect(showInteractiveOverlay, hideBuiltInForOverlay, touchLayer?.overlayId) {
            val touchConfig = touchLayer?.config ?: return@LaunchedEffect
            if (showInteractiveOverlay && hideBuiltInForOverlay && !touchConfig.hasMenuToggle) {
                viewModel.showOverlayBackMenuHint()
            }
        }

        val isCustomHudActive = effectiveSettings?.customHudEnabled == true
        val activeCustomViewport =
            if (effectiveTouchControlsVisible) {
                effectiveSettings?.customViewport
                    ?: if (showAdvancedHudEditor) editorBaseline?.customViewport else null
            } else {
                null
            }
        val estimatedPadHeightDp =
            GameScreenLayout.estimatePadHeightDp(
                scale = effectiveSettings?.scale ?: TouchControllerSettingsManager.DEFAULT_SCALE,
                screenWidthDp = screenWidthDp,
                isLandscape = isLandscape,
                controllerId = currentControllerConfig?.touchControllerID,
            )
        val maxVerticalMargin =
            GameScreenLayout.computeMaxVerticalMargin(
                screenHeightDp = screenHeightDp,
                padHeightDp = estimatedPadHeightDp,
                isLandscape = isLandscape,
                hasCustomViewport = activeCustomViewport != null,
                topInsetDp = topCutoutInsetDp,
            )
        val clampedPadSettings =
            effectiveSettings?.let { settings ->
                settings.copy(marginY = settings.marginY.coerceIn(0f, maxVerticalMargin))
            }

        LaunchedEffect(touchControlsVisible) {
            if (!touchControlsVisible && showAdvancedHudEditor) {
                editorDraft = null
                editorBaseline = null
                editorInitialSettings = null
                viewModel.showAdvancedHudEditor(false)
            }
        }

        val fullScreenPosition = remember { mutableStateOf<Rect?>(null) }
        val viewportPosition = remember { mutableStateOf<Rect?>(null) }
        val defaultViewportPosition =
            remember(currentControllerConfig?.touchControllerID, isLandscape) {
                mutableStateOf<Rect?>(null)
            }

        PadKit(
            modifier = Modifier.fillMaxSize(),
            onInputEvents = {
                if (!showAdvancedHudEditor) {
                    viewModel.handleVirtualInputEvent(it)
                }
            },
            hapticFeedbackType = padHapticFeedback,
            simulatedState = tiltSimulatedStates,
            simulatedControlIds = tiltSimulatedControls,
        ) {
            val localContext = LocalContext.current
            val lifecycle = LocalLifecycleOwner.current

            AndroidView(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { fullScreenPosition.value = it.boundsInRoot() },
                factory = {
                    viewModel.createRetroView(localContext, lifecycle)
                },
            )

            if (isWaitingForPicture) {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black))
            }

            val fullPos = fullScreenPosition.value
            val viewPos = viewportPosition.value
            var renderedViewportRect by remember { mutableStateOf<Rect?>(null) }

            LaunchedEffect(
                fullPos,
                viewPos,
                effectiveAspectRatio,
                aspectRatioMode,
                overscanCrop,
                viewportAlignment,
                activeCustomViewport,
                effectiveTouchControlsVisible,
                showBezelOverlay,
                showInteractiveOverlay,
                showAdvancedHudEditor,
                overlaySettings.autoFitCutout,
                overlaySettings.scale,
                activeCutoutPair,
                overlayCutoutInsets,
                avoidDisplayCutout,
                leftCutoutPx,
                topCutoutPx,
                rightCutoutPx,
                bottomCutoutPx,
            ) {
                val gameView = viewModel.retroGameView.retroGameViewFlow()
                if (fullPos == null || viewPos == null || fullPos.width <= 1f || fullPos.height <= 1f) {
                    return@LaunchedEffect
                }
                val effectiveViewPos =
                    if (!showAdvancedHudEditor &&
                        (showBezelOverlay || showInteractiveOverlay) &&
                        overlaySettings.autoFitCutout &&
                        activeCutoutPair != null
                    ) {
                        val (activePage, bezelCutout) = activeCutoutPair
                        val pageRectPx =
                            computePageRectPx(
                                page = activePage,
                                canvasW = fullPos.width,
                                canvasH = fullPos.height,
                                viewportRectPx = null,
                                scale = overlaySettings.scale,
                                cutoutInsets = overlayCutoutInsets,
                            )
                        val rawCutoutRect =
                            Rect(
                                left = (fullPos.left + pageRectPx.left + bezelCutout.left * pageRectPx.width).coerceIn(fullPos.left, fullPos.right),
                                top = (fullPos.top + pageRectPx.top + bezelCutout.top * pageRectPx.height).coerceIn(fullPos.top, fullPos.bottom),
                                right = (fullPos.left + pageRectPx.left + bezelCutout.right * pageRectPx.width).coerceIn(fullPos.left, fullPos.right),
                                bottom = (fullPos.top + pageRectPx.top + bezelCutout.bottom * pageRectPx.height).coerceIn(fullPos.top, fullPos.bottom),
                            )
                        val cutoutRect =
                            if (avoidDisplayCutout) {
                                val safeLeft = (fullPos.left + leftCutoutPx).coerceIn(fullPos.left, fullPos.right)
                                val safeTop = (fullPos.top + topCutoutPx).coerceIn(fullPos.top, fullPos.bottom)
                                val safeRight = (fullPos.right - rightCutoutPx).coerceIn(safeLeft, fullPos.right)
                                val safeBottom = (fullPos.bottom - bottomCutoutPx).coerceIn(safeTop, fullPos.bottom)
                                val clamped =
                                    Rect(
                                        left = maxOf(rawCutoutRect.left, safeLeft),
                                        top = maxOf(rawCutoutRect.top, safeTop),
                                        right = minOf(rawCutoutRect.right, safeRight),
                                        bottom = minOf(rawCutoutRect.bottom, safeBottom),
                                    )
                                if (clamped.width > 1f && clamped.height > 1f) clamped else rawCutoutRect
                            } else {
                                rawCutoutRect
                            }
                        if (aspectRatioMode == "stretch") {
                            cutoutRect
                        } else {
                            GameScreenLayout.fitRectToAspectRatio(cutoutRect, effectiveAspectRatio, "center")
                        }
                    } else if (activeCustomViewport == null) {
                        if (aspectRatioMode == "stretch") {
                            viewPos
                        } else {
                            GameScreenLayout.fitRectToAspectRatio(viewPos, effectiveAspectRatio, viewportAlignment)
                        }
                    } else {
                        viewPos
                    }
                renderedViewportRect = effectiveViewPos
                if (effectiveTouchControlsVisible && activeCustomViewport == null) {
                    defaultViewportPosition.value = effectiveViewPos
                }
                val viewport =
                    RectF(
                        (effectiveViewPos.left - fullPos.left) / fullPos.width,
                        (effectiveViewPos.top - fullPos.top) / fullPos.height,
                        (effectiveViewPos.right - fullPos.left) / fullPos.width,
                        (effectiveViewPos.bottom - fullPos.top) / fullPos.height,
                    )
                try {
                    gameView.viewport = viewport
                } catch (e: IllegalStateException) {
                    Timber.w(e, "Game view closed before the viewport was set")
                }
            }

            val localOverlayViewportRect =
                if (fullPos != null && renderedViewportRect != null) {
                    Rect(
                        left = renderedViewportRect!!.left - fullPos.left,
                        top = renderedViewportRect!!.top - fullPos.top,
                        right = renderedViewportRect!!.right - fullPos.left,
                        bottom = renderedViewportRect!!.bottom - fullPos.top,
                    )
                } else {
                    null
                }

            if (showEffectOverlay) {
                RetroArchOverlayLayer(
                    config = effectLayer!!.config,
                    pageIndex = effectPageIndex,
                    settings = overlaySettings,
                    viewportRectPx = localOverlayViewportRect,
                    cutoutInsets = overlayCutoutInsets,
                    isEffectLayer = true,
                    interactiveEnabled = false,
                    hapticFeedbackMode = HapticFeedbackMode.NONE,
                    inputBridge = null,
                    onPageSelected = { effectPageIndex = it },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            if (showBezelOverlay) {
                val bezelViewport =
                    if (overlaySettings.autoFitCutout && activeCutoutPair?.first === bezelActivePage) {
                        null
                    } else {
                        localOverlayViewportRect
                    }
                RetroArchOverlayLayer(
                    config = bezelLayer!!.config,
                    pageIndex = bezelPageIndex,
                    settings = overlaySettings,
                    viewportRectPx = bezelViewport,
                    cutoutInsets = overlayCutoutInsets,
                    isEffectLayer = false,
                    interactiveEnabled = false,
                    hapticFeedbackMode = HapticFeedbackMode.NONE,
                    inputBridge = null,
                    onPageSelected = { bezelPageIndex = it },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            val isVisible =
                effectiveSettings != null &&
                    currentControllerConfig != null &&
                    effectiveTouchControlsVisible
            val isRewindFeatureEnabled = viewModel.isRewindFeatureEnabled.collectAsState().value
            val isKeypadVisible = viewModel.isKeypadVisible().collectAsState(false).value
            val customHudControlBounds =
                remember(
                    currentControllerConfig?.touchControllerID,
                    isLandscape,
                    isCustomHudActive,
                    effectiveSettings,
                    hideScreenshotButton,
                    beanLrButtons,
                    isRewindFeatureEnabled,
                    isKeypadVisible,
                ) {
                    mutableStateMapOf<String, Rect>()
                }

            val activeHudBounds =
                if (!isVisible || showAdvancedHudEditor) {
                    emptyMap()
                } else if (isCustomHudActive) {
                    customHudControlBounds.toMap()
                } else {
                    measuredControlBounds.toMap()
                }
            val hudExclusionRects =
                if (fullPos == null || activeHudBounds.isEmpty()) {
                    emptyList()
                } else {
                    activeHudBounds.entries.mapNotNull { (id, rect) ->
                        when {
                            id == HudControlIds.FPS_COUNTER -> null
                            !isCustomHudActive && id == HudControlIds.BTN_SCREENSHOT && hideScreenshotButton -> null
                            !isCustomHudActive && id == HudControlIds.BTN_REWIND && !isRewindFeatureEnabled -> null
                            rect.width <= 1f || rect.height <= 1f -> null
                            else ->
                                RectF(
                                    rect.left - fullPos.left,
                                    rect.top - fullPos.top,
                                    rect.right - fullPos.left,
                                    rect.bottom - fullPos.top,
                                )
                        }
                    }
                }
            SideEffect {
                viewModel.setHudTouchExclusionRects(hudExclusionRects)
            }
            DisposableEffect(Unit) {
                onDispose {
                    viewModel.setHudTouchExclusionRects(emptyList())
                }
            }

            ConstraintLayout(
                modifier = Modifier.fillMaxSize(),
                constraintSet =
                    GameScreenLayout.buildConstraintSet(
                        isLandscape = isLandscape,
                        centerTouchPads = currentControllerConfig?.centerTouchPads ?: false,
                        customViewport = activeCustomViewport,
                        includeDefaultPads = !isCustomHudActive,
                        hasVisibleTouchControls = isVisible,
                        gameAspectRatio = effectiveAspectRatio,
                        screenAspectRatio = canvasAspectRatio,
                        viewportAlignment = viewportAlignment,
                        topInsetFraction = topCutoutFraction,
                        bottomInsetFraction = bottomCutoutFraction,
                        leftInsetFraction = leftCutoutFraction,
                        rightInsetFraction = rightCutoutFraction,
                    ),
            ) {
                Box(
                    modifier =
                        Modifier
                            .layoutId(GameScreenLayout.CONSTRAINTS_GAME_VIEW)
                            .onGloballyPositioned {
                                viewportPosition.value = it.boundsInRoot()
                            },
                )

                if (isVisible) {
                    val isFfEnabled = viewModel.isFastForwardEnabled.collectAsState().value
                    val selectedGameSpeed = viewModel.selectedGameSpeed.collectAsState().value
                    val isRewindActive = viewModel.isRewindActive.collectAsState().value
                    val activeComboIds = viewModel.getActiveComboIds().collectAsState(emptySet()).value
                    val comboPressedKeys = viewModel.getComboPressedKeys().collectAsState(emptySet()).value
                    val latchedButtonKeys = viewModel.getLatchedButtonKeys().collectAsState(emptySet()).value
                    val latchHoldProgress = viewModel.getLatchHoldProgress().collectAsState(emptyMap()).value
                    val analogLockStates = viewModel.getAnalogLockStates().collectAsState(emptyMap()).value
                    val padOpacity =
                        effectiveSettings.opacity.coerceIn(
                            TouchControllerSettingsManager.MIN_OPACITY,
                            TouchControllerSettingsManager.MAX_OPACITY,
                        )
                    val effectiveHudStyle = effectiveSettings.hudStyle ?: globalHudStyle
                    val padTheme =
                        remember(padOpacity, effectiveHudStyle) {
                            LemuroidPadTheme(padOpacity, effectiveHudStyle)
                        }
                    CompositionLocalProvider(
                        LocalLemuroidPadTheme provides padTheme,
                        LocalFastForwardEnabled provides isFfEnabled,
                        LocalSlowMotionLabel provides selectedGameSpeed.takeIf(GameSpeed::isSlow)?.let(GameSpeed::label),
                        LocalRewindEnabled provides isRewindFeatureEnabled,
                        LocalRewindActive provides isRewindActive,
                        LocalKeypadVisible provides isKeypadVisible,
                        LocalActiveComboIds provides activeComboIds,
                        LocalComboPressedKeys provides comboPressedKeys,
                        LocalLatchedKeys provides latchedButtonKeys,
                        LocalLatchHoldProgress provides latchHoldProgress,
                        LocalAnalogLockStates provides analogLockStates,
                        LocalLatchHapticEnabled provides (hapticFeedbackMode.value != HapticFeedbackMode.NONE),
                        LocalFpsCounterEnabled provides showFpsCounter,
                        LocalHideScreenshotButton provides hideScreenshotButton,
                        LocalBeanShoulderButtons provides beanLrButtons,
                        LocalPsxLeftJoystick provides psxLeftJoystick,
                        LocalSwapThreeDsDpadJoystick provides swapThreeDsDpadJoystick,
                    ) {
                        if (isCustomHudActive) {
                            val currentFps by viewModel.getCurrentFpsFlow().collectAsState()
                            CompositionLocalProvider(
                                LocalCurrentFps provides currentFps,
                                LocalLayoutDirection provides
                                    hudLayoutDirection(currentControllerConfig.touchControllerID),
                                LocalHudControlBoundsRecorder provides { id, rect ->
                                    customHudControlBounds[id] = rect
                                },
                            ) {
                                CustomHudOverlay(
                                    modifier = Modifier.fillMaxSize(),
                                    controllerId = currentControllerConfig.touchControllerID,
                                    settings = effectiveSettings,
                                    isEditorMode = showAdvancedHudEditor,
                                    showHiddenInEditor = showHiddenInEditor,
                                    showFpsCounter = showFpsCounter,
                                    includeRewind = viewModel.isRewindSupported(),
                                    includeQuickState = saveStatesSupported,
                                )
                            }
                        } else {
                            CompositionLocalProvider(
                                LocalHudControlBoundsRecorder provides { id, rect ->
                                    measuredControlBounds[id] = rect
                                },
                            ) {
                                val appliedSettings = clampedPadSettings ?: effectiveSettings
                                leftGamePad?.invoke(
                                    this,
                                    Modifier.layoutId(GameScreenLayout.CONSTRAINTS_LEFT_PAD),
                                    appliedSettings,
                                )
                                rightGamePad?.invoke(
                                    this,
                                    Modifier.layoutId(GameScreenLayout.CONSTRAINTS_RIGHT_PAD),
                                    appliedSettings,
                                )
                                centerGamePad?.invoke(
                                    this,
                                    Modifier.layoutId(GameScreenLayout.CONSTRAINTS_CENTER_PAD),
                                    appliedSettings,
                                )
                                val controllerId = currentControllerConfig.touchControllerID
                                val isRewindHandledByLayout =
                                    rememberIsPortraitScreen() && (
                                        controllerId == TouchControllerID.PSX_DUALSHOCK ||
                                            controllerId == TouchControllerID.PS2 ||
                                            controllerId == TouchControllerID.ATARI800 ||
                                            controllerId == TouchControllerID.PSX ||
                                            controllerId == TouchControllerID.ARCADE_4 ||
                                            controllerId == TouchControllerID.ARCADE_6 ||
                                            controllerId == TouchControllerID.GENESIS_3 ||
                                            controllerId == TouchControllerID.GENESIS_6 ||
                                            controllerId == TouchControllerID.ATARI2600 ||
                                            controllerId == TouchControllerID.VECTREX ||
                                            controllerId == TouchControllerID.WS_LANDSCAPE ||
                                            controllerId == TouchControllerID.WS_PORTRAIT
                                        )
                                if (isRewindFeatureEnabled && !isRewindHandledByLayout) {
                                    val dialScale =
                                        lerp(
                                            TouchControllerSettingsManager.MIN_SCALE,
                                            TouchControllerSettingsManager.MAX_SCALE,
                                            appliedSettings.scale,
                                        )
                                    val defaultDialScale =
                                        lerp(
                                            TouchControllerSettingsManager.MIN_SCALE,
                                            TouchControllerSettingsManager.MAX_SCALE,
                                            TouchControllerSettingsManager.DEFAULT_SCALE,
                                        )
                                    val normScale = dialScale / defaultDialScale
                                    val baseButtonDp = if (!isLandscape) 60f else 56f
                                    val rewindButtonSize = (baseButtonDp * normScale).coerceAtLeast(36f).dp
                                    val marginBottom =
                                        if (isLandscape) {
                                            TouchControllerSettingsManager.MAX_MARGINS.dp * appliedSettings.marginY * 0.5f
                                        } else {
                                            TouchControllerSettingsManager.MAX_MARGINS.dp * appliedSettings.marginY
                                        }
                                    val bottomPadding = marginBottom + 12.dp * normScale
                                    val (offsetX, offsetY) =
                                        when {
                                            isLandscape && (
                                                controllerId == TouchControllerID.PSX_DUALSHOCK ||
                                                    controllerId == TouchControllerID.POKEMINI ||
                                                    controllerId == TouchControllerID.VB
                                                ) -> -(rewindButtonSize + 12.dp * normScale) to 0.dp
                                            isLandscape && (
                                                controllerId == TouchControllerID.COLECOVISION ||
                                                    controllerId == TouchControllerID.ATARI5200 ||
                                                    controllerId == TouchControllerID.ATARI5200_ANALOG ||
                                                    controllerId == TouchControllerID.ATARI_JAGUAR
                                                ) -> -(rewindButtonSize * 1.5f + 18.dp * normScale) to 0.dp
                                            !isLandscape && (
                                                controllerId == TouchControllerID.COLECOVISION ||
                                                    controllerId == TouchControllerID.ATARI5200 ||
                                                    controllerId == TouchControllerID.ATARI5200_ANALOG ||
                                                    controllerId == TouchControllerID.ATARI_JAGUAR
                                                ) -> 0.dp to -(rewindButtonSize + 10.dp * normScale)
                                            else -> 0.dp to 0.dp
                                        }

                                    Box(
                                        modifier =
                                            Modifier
                                                .fillMaxSize()
                                                .windowInsetsPadding(
                                                    WindowInsets.displayCutout.only(WindowInsetsSides.Bottom),
                                                )
                                                .padding(bottom = bottomPadding),
                                        contentAlignment = Alignment.BottomCenter,
                                    ) {
                                        RewindHudButton(
                                            modifier =
                                                Modifier
                                                    .offset(x = offsetX, y = offsetY)
                                                    .size(rewindButtonSize),
                                            active = isRewindActive,
                                        )
                                    }
                                }
                                if (showFpsCounter) {
                                    Box(
                                        modifier =
                                            Modifier
                                                .fillMaxSize()
                                                .windowInsetsPadding(
                                                    WindowInsets.displayCutout.only(
                                                        WindowInsetsSides.Top + WindowInsetsSides.Start,
                                                    ),
                                                )
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                        contentAlignment = Alignment.TopStart,
                                    ) {
                                        FpsCounterHudBadgeSlot(
                                            fpsFlow = viewModel.getCurrentFpsFlow(),
                                            opacity = padOpacity,
                                            style = effectiveHudStyle,
                                            modifier =
                                                Modifier
                                                    .size(width = 58.dp, height = 23.dp)
                                                    .trackHudBounds(HudControlIds.FPS_COUNTER),
                                        )
                                    }
                                }
                            }
                        }

                        GameScreenRunningCentralMenu(
                            modifier = Modifier.layoutId(GameScreenLayout.CONSTRAINTS_GAME_CONTAINER),
                            controllerConfig = currentControllerConfig,
                            touchControllerSettings = effectiveSettings,
                            globalHudStyle = globalHudStyle,
                            maxVerticalMargin = maxVerticalMargin,
                            viewModel = viewModel,
                            onOpenAdvancedHud = {
                                val baseline =
                                    buildBaselineCustomSettings(
                                        baseSettings = effectiveSettings,
                                        controllerId = currentControllerConfig.touchControllerID,
                                        measuredControlBounds = measuredControlBounds.toMap(),
                                        fullScreenRect = fullScreenPosition.value,
                                        viewportRect =
                                            if (effectiveSettings.customViewport != null ||
                                                effectiveSettings.customHudEnabled
                                            ) {
                                                defaultViewportPosition.value
                                            } else {
                                                defaultViewportPosition.value ?: viewportPosition.value
                                            },
                                        density = density,
                                        isLandscape = isLandscape,
                                        gameAspectRatio = effectiveAspectRatio,
                                        viewportAlignment = viewportAlignment,
                                        topInsetFraction = topCutoutFraction,
                                        bottomInsetFraction = bottomCutoutFraction,
                                        leftInsetFraction = leftCutoutFraction,
                                        rightInsetFraction = rightCutoutFraction,
                                        includeFpsCounter = showFpsCounter,
                                        beanShoulderButtons = beanLrButtons,
                                        hudStyle = effectiveHudStyle,
                                    )
                                editorInitialSettings = effectiveSettings
                                editorBaseline = baseline
                                editorDraft = buildInitialEditorDraft(effectiveSettings, baseline)
                                showHiddenInEditor = true
                                viewModel.showAdvancedHudEditor(true)
                            },
                        )
                    }
                }
            }
            if (showInteractiveOverlay) {
                val touchViewport =
                    if (overlaySettings.autoFitCutout && activeCutoutPair?.first === touchActivePage) {
                        null
                    } else {
                        localOverlayViewportRect
                    }
                RetroArchOverlayLayer(
                    config = touchLayer!!.config,
                    pageIndex = touchPageIndex,
                    settings = overlaySettings,
                    viewportRectPx = touchViewport,
                    cutoutInsets = overlayCutoutInsets,
                    isEffectLayer = false,
                    interactiveEnabled = true,
                    hapticFeedbackMode = hapticFeedbackMode.value,
                    inputBridge = overlayInputBridge,
                    onPageSelected = { touchPageIndex = it },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        if (!effectiveTouchControlsVisible && showFpsCounter && !showAdvancedHudEditor) {
            val effectiveHudStyle = effectiveSettings?.hudStyle ?: globalHudStyle
            val baseOpacity =
                (effectiveSettings?.opacity ?: TouchControllerSettingsManager.DEFAULT_OPACITY).coerceIn(
                    TouchControllerSettingsManager.MIN_OPACITY,
                    TouchControllerSettingsManager.MAX_OPACITY,
                )
            val customFpsOverride =
                if (effectiveSettings?.customHudEnabled == true) {
                    effectiveSettings.controlOverrides[HudControlIds.FPS_COUNTER]
                } else {
                    null
                }
            val fpsSpec =
                if (customFpsOverride != null && currentControllerConfig != null && effectiveSettings != null) {
                    remember(currentControllerConfig.touchControllerID, effectiveSettings) {
                        getHudControlSpecs(
                            currentControllerConfig.touchControllerID,
                            effectiveSettings,
                            includeFpsCounter = true,
                        ).firstOrNull { it.id == HudControlIds.FPS_COUNTER }
                    }
                } else {
                    null
                }
            if (fpsSpec != null && customFpsOverride != null) {
                val resolved =
                    resolveHudControlBounds(
                        spec = fpsSpec,
                        override = customFpsOverride,
                        canvasWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f),
                        canvasHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f),
                        densityScale = density.density,
                    )
                val badgeOpacity =
                    (resolved.opacityOverride ?: baseOpacity).coerceIn(
                        TouchControllerSettingsManager.MIN_OPACITY,
                        TouchControllerSettingsManager.MAX_OPACITY,
                    )
                Box(
                    modifier =
                        Modifier
                            .offset {
                                IntOffset(
                                    resolved.leftPx.roundToInt(),
                                    resolved.topPx.roundToInt(),
                                )
                            }
                            .size(resolved.widthDp, resolved.heightDp),
                    contentAlignment = Alignment.Center,
                ) {
                    FpsCounterHudBadgeSlot(
                        fpsFlow = viewModel.getCurrentFpsFlow(),
                        opacity = badgeOpacity,
                        style = effectiveHudStyle,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } else {
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.TopStart)
                            .windowInsetsPadding(
                                WindowInsets.displayCutout.only(
                                    WindowInsetsSides.Top + WindowInsetsSides.Start,
                                ),
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    FpsCounterHudBadgeSlot(
                        fpsFlow = viewModel.getCurrentFpsFlow(),
                        opacity = baseOpacity,
                        style = effectiveHudStyle,
                        modifier = Modifier.size(width = 58.dp, height = 23.dp),
                    )
                }
            }
        }

        val activeControllerConfig = currentControllerConfig
        val activeDraft = editorDraft
        val activeBaseline = editorBaseline
        if (showAdvancedHudEditor && activeControllerConfig != null && activeDraft != null && activeBaseline != null) {
            AdvancedHudEditorOverlay(
                controllerId = activeControllerConfig.touchControllerID,
                isLandscape = isLandscape,
                screenWidthDp = screenWidthDp.roundToInt(),
                screenHeightDp = screenHeightDp.roundToInt(),
                gameAspectRatio = effectiveAspectRatio,
                draft = activeDraft,
                baseline = activeBaseline,
                showHiddenInEditor = showHiddenInEditor,
                includeFpsCounter = showFpsCounter,
                includeRewind = viewModel.isRewindSupported(),
                includeQuickState = saveStatesSupported,
                hideScreenshotGlobally = hideScreenshotButton,
                beanShoulderButtons = beanLrButtons,
                psxLeftJoystick = psxLeftJoystick,
                swapThreeDsDpadJoystick = swapThreeDsDpadJoystick,
                hudStyle = activeDraft.hudStyle ?: globalHudStyle,
                onToggleShowHidden = { showHiddenInEditor = !showHiddenInEditor },
                onDraftChange = { editorDraft = it },
                onResetAll = {
                    viewModel.resetTouchControls()
                    editorDraft = null
                    editorBaseline = null
                    editorInitialSettings = null
                    viewModel.showAdvancedHudEditor(false)
                },
                onCancel = {
                    editorDraft = null
                    editorBaseline = null
                    editorInitialSettings = null
                    viewModel.showAdvancedHudEditor(false)
                },
                onSave = {
                    val finalized =
                        finalizeHudEditorSettings(
                            draft = activeDraft,
                            baseline = activeBaseline,
                            initialSettings = editorInitialSettings ?: touchControllerSettings ?: activeBaseline,
                            controllerId = activeControllerConfig.touchControllerID,
                            includeFpsCounter = showFpsCounter,
                            psxLeftJoystick = psxLeftJoystick,
                            swapThreeDsDpadJoystick = swapThreeDsDpadJoystick,
                        )
                    viewModel.updateTouchControllerSettings(finalized)
                    editorDraft = null
                    editorBaseline = null
                    editorInitialSettings = null
                    viewModel.showAdvancedHudEditor(false)
                },
            )
        }

        val isLoading =
            viewModel.loadingState
                .collectAsState(true)
                .value
        val isInitialLaunchLoading =
            viewModel.isInitialLaunchLoading
                .collectAsState()
                .value
        val isLaunchCoverVisible = viewModel.showLaunchCover && isInitialLaunchLoading

        if (!isLaunchCoverVisible && (isLoading || isWaitingForPicture)) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }

        val isRewindingNow = viewModel.isRewindActive.collectAsState().value
        val activeRewindSpeed = viewModel.rewindSpeedState.collectAsState().value
        if (isRewindingNow) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f),
                tonalElevation = 4.dp,
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top))
                        .padding(top = 12.dp),
            ) {
                Text(
                    text =
                        stringResource(
                            id = com.swordfish.lemuroid.R.string.game_badge_rewinding,
                            activeRewindSpeed,
                        ),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }

        val systemLabel = stringResource(viewModel.getSystemTitleResId())

        val showSpeedDialog = viewModel.showFastForwardSpeedDialog.collectAsState().value
        if (showSpeedDialog) {
            var selectedScope by remember(showSpeedDialog) { mutableStateOf(SettingsScope.GAME) }
            val currentSpeed = remember(selectedScope, showSpeedDialog) { viewModel.getFastForwardSpeed(selectedScope) }
            SpeedSelectorDialog(
                title = stringResource(com.swordfish.lemuroid.R.string.settings_title_fast_forward_speed),
                speeds = GameSpeed.OPTIONS,
                isSpeedEnabled = { !viewModel.isGameSpeedBlocked(it) },
                speedLabel = GameSpeed::label,
                selectedSpeed = currentSpeed,
                selectedScope = selectedScope,
                systemLabel = systemLabel,
                onSelectScope = { selectedScope = it },
                onSelectSpeed = { speed ->
                    viewModel.updateFastForwardSpeed(speed, selectedScope)
                    viewModel.showFastForwardSpeedDialog.value = false
                },
                onDismiss = { viewModel.showFastForwardSpeedDialog.value = false },
            )
        }

        val showRewindSpeedDialog = viewModel.showRewindSpeedDialog.collectAsState().value
        if (showRewindSpeedDialog) {
            var selectedScope by remember(showRewindSpeedDialog) { mutableStateOf(SettingsScope.GAME) }
            val currentRewindSpeed = remember(selectedScope, showRewindSpeedDialog) { viewModel.getRewindSpeed(selectedScope) }
            SpeedSelectorDialog(
                title = stringResource(com.swordfish.lemuroid.R.string.settings_title_rewind_speed),
                speeds = listOf(1, 2, 3),
                selectedSpeed = currentRewindSpeed,
                selectedScope = selectedScope,
                systemLabel = systemLabel,
                onSelectScope = { selectedScope = it },
                onSelectSpeed = { speed ->
                    viewModel.updateRewindSpeed(speed, selectedScope)
                },
                onDismiss = { viewModel.showRewindSpeedDialog.value = false },
            )
        }

        val vulkanRestartMessage = viewModel.showVulkanRestartDialog.collectAsState().value
        if (vulkanRestartMessage != null) {
            val showVitaNote = remember(vulkanRestartMessage) { viewModel.isVitaLeaveWarningEnabled() }
            LemuroidAlertDialog(
                onDismissRequest = { viewModel.showVulkanRestartDialog.value = null },
                title = { Text(stringResource(com.swordfish.lemuroid.R.string.vulkan_restart_required_title)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(vulkanRestartMessage))
                        if (showVitaNote) {
                            Text(stringResource(com.swordfish.lemuroid.R.string.vita_exit_message))
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = { viewModel.restartGameForPendingOptions() }) {
                        Text(stringResource(com.swordfish.lemuroid.R.string.game_menu_patches_restart_action))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.showVulkanRestartDialog.value = null }) {
                        Text(stringResource(com.swordfish.lemuroid.R.string.updater_action_later))
                    }
                },
            )
        }

        com.swordfish.lemuroid.app.shared.retroachievements.AchievementPopupOverlay()
    }
}

@Composable
private fun SpeedSelectorDialog(
    title: String,
    speeds: List<Int>,
    selectedSpeed: Int,
    selectedScope: SettingsScope,
    systemLabel: String,
    isSpeedEnabled: (Int) -> Boolean = { true },
    speedLabel: (Int) -> String = { "${it}x" },
    onSelectScope: (SettingsScope) -> Unit,
    onSelectSpeed: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    LemuroidAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .selectableGroup(),
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        SettingsScope.entries.forEach { scopeOption ->
                            val scopeLabel = when (scopeOption) {
                                SettingsScope.GAME -> stringResource(com.swordfish.lemuroid.R.string.profile_scope_game)
                                SettingsScope.SYSTEM -> systemLabel
                                SettingsScope.GLOBAL -> stringResource(com.swordfish.lemuroid.R.string.profile_scope_global)
                            }
                            val isScopeSelected = selectedScope == scopeOption
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isScopeSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onSelectScope(scopeOption) },
                            ) {
                                Text(
                                    text = scopeLabel,
                                    fontSize = 11.sp,
                                    fontWeight = if (isScopeSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isScopeSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                                )
                            }
                        }
                    }
                }
                speeds.forEach { speed ->
                    val isSelected = (selectedSpeed == speed)
                    val isEnabled = isSpeedEnabled(speed)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 38.dp)
                            .selectable(
                                role = Role.RadioButton,
                                selected = isSelected,
                                enabled = isEnabled,
                                onClick = { onSelectSpeed(speed) },
                            )
                            .alpha(if (isEnabled) 1f else 0.38f)
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = null,
                        )
                        Text(
                            text = speedLabel(speed),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.padding(start = 16.dp),
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun GameScreenRunningCentralMenu(
    modifier: Modifier = Modifier,
    viewModel: BaseGameScreenViewModel,
    touchControllerSettings: TouchControllerSettingsManager.Settings,
    globalHudStyle: HudVisualStyle,
    maxVerticalMargin: Float,
    controllerConfig: ControllerConfig,
    onOpenAdvancedHud: () -> Unit,
) {
    Box(
        modifier = modifier.wrapContentSize(),
        contentAlignment = Alignment.Center,
    ) {
        MenuEditTouchControls(
            viewModel = viewModel,
            controllerConfig = controllerConfig,
            touchControllerSettings = touchControllerSettings,
            globalHudStyle = globalHudStyle,
            maxVerticalMargin = maxVerticalMargin,
            onOpenAdvancedHud = onOpenAdvancedHud,
        )
    }
}

@Composable
private fun MenuEditTouchControls(
    viewModel: BaseGameScreenViewModel,
    controllerConfig: ControllerConfig,
    touchControllerSettings: TouchControllerSettingsManager.Settings,
    globalHudStyle: HudVisualStyle,
    maxVerticalMargin: Float,
    onOpenAdvancedHud: () -> Unit,
) {
    val showEditControls = viewModel.isEditControlShown().collectAsState(false)
    if (!showEditControls.value) return

    val maxDialogHeight = (LocalConfiguration.current.screenHeightDp * 0.90f).dp
    val isAmoled = LocalAmoledBlack.current
    LemuroidDialog(onDismissRequest = { viewModel.showEditControls(false) }) {
        Card(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxDialogHeight),
            colors =
                CardDefaults.cardColors(
                    containerColor =
                        if (isAmoled) {
                            androidx.compose.ui.graphics.Color.Black
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                ),
            border = amoledOverlayBorder(),
        ) {
            val isCustomActive = touchControllerSettings.customHudEnabled
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    MenuEditTouchControlRow(Icons.Default.OpenInFull, stringResource(com.swordfish.lemuroid.R.string.overlay_scale), 0f) {
                        Slider(
                            value = touchControllerSettings.scale,
                            enabled = !isCustomActive,
                            onValueChange = {
                                viewModel.updateTouchControllerSettings(
                                    touchControllerSettings.copy(scale = it),
                                )
                            },
                        )
                    }
                    MenuEditTouchControlRow(Icons.Default.Height, stringResource(com.swordfish.lemuroid.R.string.touch_controls_horizontal_margin), 90f) {
                        Slider(
                            value = touchControllerSettings.marginX,
                            enabled = !isCustomActive,
                            onValueChange = {
                                viewModel.updateTouchControllerSettings(
                                    touchControllerSettings.copy(marginX = it),
                                )
                            },
                        )
                    }
                    MenuEditTouchControlRow(Icons.Default.Height, stringResource(com.swordfish.lemuroid.R.string.touch_controls_vertical_margin), 0f) {
                        Slider(
                            value = (touchControllerSettings.marginY / maxVerticalMargin).coerceIn(0f, 1f),
                            enabled = !isCustomActive,
                            onValueChange = {
                                viewModel.updateTouchControllerSettings(
                                    touchControllerSettings.copy(marginY = it * maxVerticalMargin),
                                )
                            },
                        )
                    }
                    if (controllerConfig.allowTouchRotation) {
                        val canRotateInCustomHud =
                            !touchControllerSettings.ungroupFaceButtons &&
                                controllerConfig.touchControllerID in CUSTOM_HUD_ROTATABLE_IDS
                        MenuEditTouchControlRow(Icons.Default.RotateLeft, stringResource(com.swordfish.lemuroid.R.string.touch_controls_rotate), 0f) {
                            Slider(
                                value = touchControllerSettings.rotation,
                                enabled = !isCustomActive || canRotateInCustomHud,
                                onValueChange = {
                                    viewModel.updateTouchControllerSettings(
                                        touchControllerSettings.copy(rotation = it),
                                    )
                                },
                            )
                        }
                    }
                    val currentOpacity =
                        touchControllerSettings.opacity.coerceIn(
                            TouchControllerSettingsManager.MIN_OPACITY,
                            TouchControllerSettingsManager.MAX_OPACITY,
                        )
                    MenuEditTouchControlRow(Icons.Default.Opacity, stringResource(R.string.touch_hud_editor_opacity), 0f) {
                        Slider(
                            value = currentOpacity,
                            onValueChange = { newOpacity ->
                                viewModel.updateTouchControllerSettings(
                                    touchControllerSettings.copy(
                                        opacity = TouchControllerSettingsManager.quantizeOpacity(newOpacity),
                                    ),
                                )
                            },
                            valueRange =
                                TouchControllerSettingsManager.MIN_OPACITY..
                                    TouchControllerSettingsManager.MAX_OPACITY,
                        )
                    }
                    HudStyleSelectorRow(
                        selectedOverride = touchControllerSettings.hudStyle,
                        globalStyle = globalHudStyle,
                        onSelectStyle = { newOverride ->
                            viewModel.updateTouchControllerSettings(
                                touchControllerSettings.copy(hudStyle = newOverride),
                            )
                        },
                        onSetAsGlobal = { style ->
                            viewModel.updateGlobalTouchHudStyle(style)
                            viewModel.updateTouchControllerSettings(
                                touchControllerSettings.copy(hudStyle = null),
                            )
                        },
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                    if (isCustomActive) {
                        Text(
                            text = stringResource(R.string.touch_hud_editor_custom_active_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    }
                }
                OutlinedButton(
                    onClick = onOpenAdvancedHud,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.touch_customize_button_advanced_hud))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    TextButton(
                        onClick = { viewModel.resetTouchControls() },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(text = stringResource(R.string.touch_customize_button_reset))
                    }
                    TextButton(
                        onClick = { viewModel.showEditControls(false) },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(text = stringResource(R.string.touch_customize_button_done))
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuEditTouchControlRow(
    icon: ImageVector,
    label: String,
    rotation: Float,
    slider: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            modifier = Modifier.rotate(rotation),
            imageVector = icon,
            contentDescription = label,
        )
        slider()
    }
}

private val CUSTOM_HUD_ROTATABLE_IDS =
    setOf(
        TouchControllerID.GENESIS_6,
        TouchControllerID.ARCADE_6,
        TouchControllerID.SATURN,
        TouchControllerID.SATURN_3D,
        TouchControllerID.N64,
        TouchControllerID.GAMECUBE,
    )

@Composable
private fun FpsCounterHudBadgeSlot(
    fpsFlow: StateFlow<Int>,
    opacity: Float,
    style: HudVisualStyle,
    modifier: Modifier = Modifier,
) {
    val currentFps by fpsFlow.collectAsState()
    FpsCounterHudBadge(
        fps = currentFps,
        opacity = opacity,
        style = style,
        modifier = modifier,
    )
}
