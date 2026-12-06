package com.swordfish.lemuroid.app.tv.game

import android.graphics.RectF
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.swordfish.lemuroid.app.mobile.feature.game.overlay.RetroArchOverlayLayer
import com.swordfish.lemuroid.app.mobile.feature.game.overlay.computePageRectPx
import com.swordfish.lemuroid.app.shared.game.BaseGameScreenViewModel
import com.swordfish.lemuroid.app.shared.settings.HapticFeedbackMode
import com.swordfish.lemuroid.lib.overlay.OverlayKind
import com.swordfish.touchinput.radial.layouts.FpsCounterHudBadge

@Composable
fun TVGameScreen(viewModel: BaseGameScreenViewModel) {
    val localContext = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val showFpsCounter by viewModel.getShowFpsCounterFlow().collectAsState()
    val currentFps by viewModel.getCurrentFpsFlow().collectAsState()
    val activeOverlayState by viewModel.getActiveOverlayStateFlow().collectAsState()
    val overlayConfig = activeOverlayState.config
    val overlaySettings = activeOverlayState.settings
    val showTvBezel =
        overlayConfig != null &&
            overlayConfig.kind == OverlayKind.BEZEL &&
            overlaySettings.enabled &&
            overlaySettings.showOnTv

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val canvasW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val canvasH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = {
                viewModel.createRetroView(localContext, lifecycle)
            },
        )

        LaunchedEffect(
            showTvBezel,
            overlaySettings.autoFitCutout,
            overlaySettings.scale,
            activeOverlayState.detectedCutoutsByPage,
            overlayConfig?.id,
            canvasW,
            canvasH,
        ) {
            val gameView = viewModel.retroGameView.retroGameViewFlow()
            val cutout = activeOverlayState.cutoutForPage(0)
            val page = overlayConfig?.pages?.firstOrNull()
            if (showTvBezel && overlaySettings.autoFitCutout && cutout != null && page != null) {
                val pageRect = computePageRectPx(page, canvasW, canvasH, null, overlaySettings.scale)
                val left = ((pageRect.left + cutout.left * pageRect.width) / canvasW).coerceIn(0f, 1f)
                val top = ((pageRect.top + cutout.top * pageRect.height) / canvasH).coerceIn(0f, 1f)
                val right = ((pageRect.left + cutout.right * pageRect.width) / canvasW).coerceIn(0f, 1f)
                val bottom = ((pageRect.top + cutout.bottom * pageRect.height) / canvasH).coerceIn(0f, 1f)
                gameView.viewport = RectF(left, top, right, bottom)
            } else {
                gameView.viewport = RectF(0f, 0f, 1f, 1f)
            }
        }

        if (showTvBezel) {
            RetroArchOverlayLayer(
                config = overlayConfig!!,
                pageIndex = 0,
                settings = overlaySettings,
                viewportRectPx = null,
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

        if (isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }

        com.swordfish.lemuroid.app.shared.retroachievements.AchievementPopupOverlay()
    }
}
