package com.swordfish.lemuroid.app.tv.game

import android.graphics.RectF
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.game.overlay.RetroArchOverlayLayer
import com.swordfish.lemuroid.app.mobile.feature.game.overlay.computePageRectPx
import com.swordfish.lemuroid.app.shared.game.BaseGameScreenViewModel
import com.swordfish.lemuroid.app.shared.settings.HapticFeedbackMode
import com.swordfish.touchinput.radial.layouts.FpsCounterHudBadge

@Composable
fun TVGameScreen(viewModel: BaseGameScreenViewModel) {
    val localContext = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val isWaitingForPicture by viewModel.isWaitingForPicture.collectAsState()
    val showFpsCounter by viewModel.getShowFpsCounterFlow().collectAsState()
    val currentFps by viewModel.getCurrentFpsFlow().collectAsState()
    val activeOverlayState by viewModel.getActiveOverlayStateFlow().collectAsState()
    val overlaySettings = activeOverlayState.settings
    val aspectRatioMode by viewModel.getAspectRatioModeFlow().collectAsState()
    val overscanCrop by viewModel.getOverscanCropFlow().collectAsState()
    val bezelLayer = if (overlaySettings.enabled) activeOverlayState.bezelLayer else null
    val effectLayer = if (overlaySettings.enabled) activeOverlayState.effectLayer else null
    val bezelPageIndex = bezelLayer?.config?.selectInitialPageIndex(isLandscape = true) ?: 0
    val effectPageIndex = effectLayer?.config?.selectInitialPageIndex(isLandscape = true) ?: 0
    val showTvBezel = bezelLayer != null && overlaySettings.showOnTv
    val showTvEffect = effectLayer != null && overlaySettings.showOnTv

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val canvasW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val canvasH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = {
                viewModel.createRetroView(localContext, lifecycle)
            },
        )

        if (isWaitingForPicture) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black))
        }

        var renderedViewportPx by remember { mutableStateOf<Rect?>(null) }
        var bezelAutoFitted by remember { mutableStateOf(false) }

        LaunchedEffect(
            showTvBezel,
            overlaySettings.autoFitCutout,
            overlaySettings.scale,
            aspectRatioMode,
            overscanCrop,
            bezelLayer,
            bezelPageIndex,
            canvasW,
            canvasH,
        ) {
            val gameView = viewModel.retroGameView.retroGameViewFlow()
            val page = bezelLayer?.config?.let { cfg -> cfg.pages.getOrNull(bezelPageIndex) ?: cfg.pages.firstOrNull() }
            val cutout = page?.let { bezelLayer.cutoutForPage(it.index) }
            val isAutoFittedCutout = showTvBezel && overlaySettings.autoFitCutout && page != null && cutout != null
            val viewportRect =
                if (isAutoFittedCutout) {
                    val pageRect = computePageRectPx(page!!, canvasW, canvasH, null, overlaySettings.scale)
                    val left = ((pageRect.left + cutout!!.left * pageRect.width) / canvasW).coerceIn(0f, 1f)
                    val top = ((pageRect.top + cutout.top * pageRect.height) / canvasH).coerceIn(0f, 1f)
                    val right = ((pageRect.left + cutout.right * pageRect.width) / canvasW).coerceIn(0f, 1f)
                    val bottom = ((pageRect.top + cutout.bottom * pageRect.height) / canvasH).coerceIn(0f, 1f)
                    gameView.viewport = RectF(left, top, right, bottom)
                    Rect(left * canvasW, top * canvasH, right * canvasW, bottom * canvasH)
                } else {
                    gameView.viewport = RectF(0f, 0f, 1f, 1f)
                    Rect(0f, 0f, canvasW, canvasH)
                }
            bezelAutoFitted = isAutoFittedCutout
            renderedViewportPx = viewportRect
        }

        if (showTvEffect) {
            RetroArchOverlayLayer(
                config = effectLayer!!.config,
                pageIndex = effectPageIndex,
                settings = overlaySettings,
                viewportRectPx = renderedViewportPx,
                isEffectLayer = true,
                interactiveEnabled = false,
                hapticFeedbackMode = HapticFeedbackMode.NONE,
                inputBridge = null,
                onPageSelected = {},
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (showTvBezel) {
            RetroArchOverlayLayer(
                config = bezelLayer!!.config,
                pageIndex = bezelPageIndex,
                settings = overlaySettings,
                viewportRectPx = if (bezelAutoFitted) null else renderedViewportPx,
                isEffectLayer = false,
                interactiveEnabled = false,
                hapticFeedbackMode = HapticFeedbackMode.NONE,
                inputBridge = null,
                onPageSelected = {},
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (showFpsCounter) {
            FpsCounterHudBadge(
                fps = currentFps,
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(16.dp)
                        .size(width = 66.dp, height = 25.dp),
            )
        }

        val isLoading =
            viewModel.loadingState
                .collectAsState(true)
                .value

        if (isLoading || isWaitingForPicture) {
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
                        .padding(top = 16.dp),
            ) {
                Text(
                    text =
                        stringResource(
                            id = R.string.game_badge_rewinding,
                            activeRewindSpeed,
                        ),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }

        com.swordfish.lemuroid.app.shared.retroachievements.AchievementPopupOverlay()
    }
}
