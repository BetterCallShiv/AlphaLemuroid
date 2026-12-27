package com.swordfish.lemuroid.app.shared.game

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.google.accompanist.drawablepainter.rememberDrawablePainter
import com.swordfish.lemuroid.app.shared.covers.CoverUtils
import com.swordfish.lemuroid.app.shared.covers.GameIcons
import com.swordfish.lemuroid.app.shared.covers.rememberCoverUrl
import com.swordfish.lemuroid.lib.library.db.entity.Game
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

object GameLaunchCoverSpec {
    const val DEFAULT_ASPECT_RATIO = 0.75f
    const val MIN_ASPECT_RATIO = 0.45f
    const val MAX_ASPECT_RATIO = 1.85f

    val CORNER_RADIUS = 16.dp
    val CARD_BG_COLOR = Color(0xFF141418)
    val CARD_BORDER_COLOR = Color.White.copy(alpha = 0.14f)
    val CARD_SHADOW_ELEVATION = 24.dp
    val SPINNER_SIZE = 26.dp
    val SPINNER_STROKE_WIDTH = 2.5.dp
    val SPINNER_TOP_SPACING = 18.dp
    val SPINNER_BOTTOM_MARGIN = 12.dp

    fun clampAspectRatio(aspectRatio: Float): Float {
        if (!aspectRatio.isFinite() || aspectRatio <= 0f) {
            return DEFAULT_ASPECT_RATIO
        }
        return aspectRatio.coerceIn(MIN_ASPECT_RATIO, MAX_ASPECT_RATIO)
    }

    fun computeTargetSizePx(
        screenW: Float,
        screenH: Float,
        aspectRatio: Float,
    ): Pair<Float, Float> {
        val safeW = screenW.coerceAtLeast(1f)
        val safeH = screenH.coerceAtLeast(1f)
        val clampedRatio = clampAspectRatio(aspectRatio)
        val maxTargetW = safeW * (if (safeW > safeH) 0.34f else 0.58f)
        val maxTargetH = safeH * (if (safeW > safeH) 0.64f else 0.48f)
        val targetW = min(maxTargetW, maxTargetH * clampedRatio)
        val targetH = (targetW / clampedRatio).coerceAtMost(maxTargetH)
        return targetW to targetH
    }

    fun computeCenteredTopLeftPx(
        screenW: Float,
        screenH: Float,
        targetW: Float,
        targetH: Float,
    ): Pair<Float, Float> {
        return ((screenW - targetW) / 2f) to ((screenH - targetH) / 2f)
    }

    fun computeSpinnerTopPx(
        screenH: Float,
        coverBottomPx: Float,
        spacingPx: Float,
        spinnerSizePx: Float,
        bottomMarginPx: Float,
    ): Float {
        val maxTop = (screenH - spinnerSizePx - bottomMarginPx).coerceAtLeast(0f)
        return min(coverBottomPx + spacingPx, maxTop)
    }
}

@Composable
fun GameLoadingCoverOverlay(
    game: Game,
    initialAspectRatio: Float,
    statusMessage: String? = null,
    modifier: Modifier = Modifier,
    onCoverReady: () -> Unit = {},
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val coverUrl = rememberCoverUrl(game)
    val fallbackDrawable =
        remember(game.id, game.title, game.systemId) {
            CoverUtils.getFallbackDrawable(context, game)
        }
    val fallbackPainter = rememberDrawablePainter(drawable = fallbackDrawable)
    var resolvedAspectRatio by remember(game.id, initialAspectRatio) {
        mutableFloatStateOf(GameLaunchCoverSpec.clampAspectRatio(initialAspectRatio))
    }
    val blockerInteraction = remember { MutableInteractionSource() }
    var usesFallback by remember(game.id, coverUrl) { mutableStateOf(false) }

    LaunchedEffect(usesFallback) {
        if (!usesFallback) return@LaunchedEffect
        val hasIcon =
            GameIcons.isSupported(game) &&
                withContext(Dispatchers.IO) { GameIcons.load(context.applicationContext, game) }.bitmap != null
        if (hasIcon || coverUrl == game.displayCoverUrl()) onCoverReady()
    }

    BoxWithConstraints(
        modifier =
            modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(
                    interactionSource = blockerInteraction,
                    indication = null,
                    onClick = {},
                ),
    ) {
        val screenW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val screenH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val (targetW, targetH) =
            GameLaunchCoverSpec.computeTargetSizePx(
                screenW = screenW,
                screenH = screenH,
                aspectRatio = resolvedAspectRatio,
            )
        val (leftPx, topPx) =
            GameLaunchCoverSpec.computeCenteredTopLeftPx(
                screenW = screenW,
                screenH = screenH,
                targetW = targetW,
                targetH = targetH,
            )
        val widthDp = with(density) { targetW.toDp() }
        val heightDp = with(density) { targetH.toDp() }
        val spinnerTopPx =
            with(density) {
                GameLaunchCoverSpec.computeSpinnerTopPx(
                    screenH = screenH,
                    coverBottomPx = topPx + targetH,
                    spacingPx = GameLaunchCoverSpec.SPINNER_TOP_SPACING.toPx(),
                    spinnerSizePx = GameLaunchCoverSpec.SPINNER_SIZE.toPx(),
                    bottomMarginPx = GameLaunchCoverSpec.SPINNER_BOTTOM_MARGIN.toPx(),
                )
            }

        Surface(
            modifier =
                Modifier
                    .offset {
                        IntOffset(
                            x = leftPx.roundToInt(),
                            y = topPx.roundToInt(),
                        )
                    }
                    .size(width = widthDp, height = heightDp),
            shape = RoundedCornerShape(GameLaunchCoverSpec.CORNER_RADIUS),
            color = GameLaunchCoverSpec.CARD_BG_COLOR,
            shadowElevation = GameLaunchCoverSpec.CARD_SHADOW_ELEVATION,
            border = BorderStroke(1.dp, GameLaunchCoverSpec.CARD_BORDER_COLOR),
        ) {
            AsyncImage(
                model =
                    ImageRequest.Builder(context)
                        .data(coverUrl)
                        .crossfade(false)
                        .build(),
                contentDescription = game.displayName(),
                fallback = fallbackPainter,
                error = fallbackPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onSuccess = { state ->
                    val w = state.result.drawable.intrinsicWidth
                    val h = state.result.drawable.intrinsicHeight
                    if (w > 0 && h > 0) {
                        resolvedAspectRatio = GameLaunchCoverSpec.clampAspectRatio(w.toFloat() / h.toFloat())
                    }
                    onCoverReady()
                },
                onError = { usesFallback = true },
            )
        }

        Column(
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .offset { IntOffset(x = 0, y = spinnerTopPx.roundToInt()) }
                    .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(GameLaunchCoverSpec.SPINNER_SIZE),
                strokeWidth = GameLaunchCoverSpec.SPINNER_STROKE_WIDTH,
            )
            AnimatedVisibility(
                visible = !statusMessage.isNullOrBlank(),
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                Text(
                    text = statusMessage.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
