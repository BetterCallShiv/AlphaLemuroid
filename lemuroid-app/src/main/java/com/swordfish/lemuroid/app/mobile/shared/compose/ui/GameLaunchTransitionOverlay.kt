package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.google.accompanist.drawablepainter.rememberDrawablePainter
import com.swordfish.lemuroid.app.shared.covers.CoverUtils
import com.swordfish.lemuroid.app.shared.covers.rememberCoverUrl
import com.swordfish.lemuroid.app.shared.game.GameLaunchCoverSpec
import com.swordfish.lemuroid.app.shared.game.GameLauncher
import com.swordfish.lemuroid.lib.library.db.entity.Game
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Immutable
data class PreparedLaunchSource(
    val gameId: Int,
    val coverRectInRoot: Rect?,
    val cornerRadius: Dp,
    val preparedAtMs: Long,
)

@Immutable
data class LaunchTransitionRequest(
    val game: Game,
    val sourceRectInRoot: Rect?,
    val cornerRadius: Dp,
    val requestId: Long,
)

@Stable
class GameLaunchTransitionController(
    private val scope: CoroutineScope,
    private val isAnimationsEnabled: () -> Boolean,
) {
    var activeRequest by mutableStateOf<LaunchTransitionRequest?>(null)
        private set

    @Volatile
    var lastResolvedAspectRatio: Float = GameLaunchCoverSpec.DEFAULT_ASPECT_RATIO
        private set

    private var preparedSource: PreparedLaunchSource? = null
    private var detailCoverSource: PreparedLaunchSource? = null
    private var requestCounter = 0L
    private var safetyTimeoutJob: Job? = null

    fun prepareSource(
        gameId: Int,
        coverRectInRoot: Rect?,
        cornerRadius: Dp = 12.dp,
    ) {
        val validRect = coverRectInRoot?.takeIf { !it.isEmpty && it.width > 1f && it.height > 1f }
        preparedSource =
            PreparedLaunchSource(
                gameId = gameId,
                coverRectInRoot = validRect,
                cornerRadius = cornerRadius,
                preparedAtMs = SystemClock.uptimeMillis(),
            )
    }

    fun updateDetailCoverBounds(
        gameId: Int,
        coverRectInRoot: Rect?,
        cornerRadius: Dp = 12.dp,
    ) {
        val validRect = coverRectInRoot?.takeIf { !it.isEmpty && it.width > 1f && it.height > 1f }
        detailCoverSource =
            PreparedLaunchSource(
                gameId = gameId,
                coverRectInRoot = validRect,
                cornerRadius = cornerRadius,
                preparedAtMs = SystemClock.uptimeMillis(),
            )
    }

    fun clearDetailCoverBounds(gameId: Int) {
        if (detailCoverSource?.gameId == gameId) {
            detailCoverSource = null
        }
    }

    fun promoteDetailCoverSource(gameId: Int) {
        val detail = detailCoverSource?.takeIf { it.gameId == gameId }
        if (detail != null) {
            preparedSource = detail.copy(preparedAtMs = SystemClock.uptimeMillis())
        }
    }

    fun clearPreparedSource() {
        preparedSource = null
    }

    private fun consumeSourceFor(gameId: Int): PreparedLaunchSource? {
        val current = preparedSource
        preparedSource = null
        if (current == null || current.gameId != gameId) {
            return null
        }
        return if (SystemClock.uptimeMillis() - current.preparedAtMs <= SOURCE_MAX_AGE_MS) {
            current
        } else {
            null
        }
    }

    fun launchWithTransition(
        game: Game,
        startLaunch: (minBeatMs: Long, onRejected: () -> Unit) -> Boolean,
    ) {
        if (!isAnimationsEnabled()) {
            preparedSource = null
            startLaunch(0L) {}
            return
        }
        if (activeRequest != null) {
            return
        }

        val source = consumeSourceFor(game.id)
        val initialAspect =
            source?.coverRectInRoot
                ?.takeIf { it.width > 1f && it.height > 1f }
                ?.let { GameLaunchCoverSpec.clampAspectRatio(it.width / it.height) }
                ?: GameLaunchCoverSpec.DEFAULT_ASPECT_RATIO
        lastResolvedAspectRatio = initialAspect

        val newRequestId = ++requestCounter
        val started =
            startLaunch(LAUNCH_TRANSITION_BEAT_MS) {
                dismiss(newRequestId)
            }
        if (!started) {
            return
        }

        activeRequest =
            LaunchTransitionRequest(
                game = game,
                sourceRectInRoot = source?.coverRectInRoot,
                cornerRadius = source?.cornerRadius ?: 12.dp,
                requestId = newRequestId,
            )

        safetyTimeoutJob?.cancel()
        safetyTimeoutJob =
            scope.launch {
                GameLauncher.launchDialogOpen.collectLatest { open ->
                    if (!open) {
                        delay(SAFETY_TIMEOUT_MS)
                        dismiss(newRequestId)
                    }
                }
            }
    }

    fun updateResolvedAspectRatio(
        requestId: Long,
        aspectRatio: Float,
    ) {
        if (activeRequest?.requestId == requestId) {
            lastResolvedAspectRatio = GameLaunchCoverSpec.clampAspectRatio(aspectRatio)
        }
    }

    fun dismiss(onlyRequestId: Long? = null) {
        if (onlyRequestId != null && activeRequest?.requestId != onlyRequestId) {
            return
        }
        safetyTimeoutJob?.cancel()
        safetyTimeoutJob = null
        activeRequest = null
    }

    private companion object {
        const val SOURCE_MAX_AGE_MS = 650L
        const val LAUNCH_TRANSITION_BEAT_MS = 320L
        const val SAFETY_TIMEOUT_MS = 10000L
    }
}

val LocalGameLaunchTransition = staticCompositionLocalOf<GameLaunchTransitionController?> { null }

@Composable
fun GameLaunchTransitionOverlay(
    request: LaunchTransitionRequest?,
    modifier: Modifier = Modifier,
    onAspectRatioResolved: (requestId: Long, aspectRatio: Float) -> Unit = { _, _ -> },
) {
    if (request == null) {
        return
    }

    val context = LocalContext.current
    val density = LocalDensity.current
    val progress = remember(request.requestId) { Animatable(0f) }

    LaunchedEffect(request.requestId) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        )
    }

    val game = request.game
    val coverUrl = rememberCoverUrl(game)
    val fallbackDrawable = remember(game.id, game.title, game.systemId) {
        CoverUtils.getFallbackDrawable(context, game)
    }
    val fallbackPainter = rememberDrawablePainter(drawable = fallbackDrawable)

    val initialAspectRatio =
        remember(request.requestId) {
            val src = request.sourceRectInRoot
            if (src != null && src.width > 1f && src.height > 1f) {
                GameLaunchCoverSpec.clampAspectRatio(src.width / src.height)
            } else {
                GameLaunchCoverSpec.DEFAULT_ASPECT_RATIO
            }
        }
    var resolvedAspectRatio by remember(request.requestId) { mutableFloatStateOf(initialAspectRatio) }

    val blockerInteraction = remember { MutableInteractionSource() }

    BoxWithConstraints(
        modifier =
            modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = blockerInteraction,
                    indication = null,
                    onClick = {},
                ),
    ) {
        val screenW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val screenH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val t = progress.value
        val scrimAlpha = (t * 1.25f).coerceIn(0f, 1f)

        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = scrimAlpha)),
        )

        val (targetW, targetH) =
            GameLaunchCoverSpec.computeTargetSizePx(
                screenW = screenW,
                screenH = screenH,
                aspectRatio = resolvedAspectRatio,
            )
        val (endLeft, endTop) =
            GameLaunchCoverSpec.computeCenteredTopLeftPx(
                screenW = screenW,
                screenH = screenH,
                targetW = targetW,
                targetH = targetH,
            )

        val src = request.sourceRectInRoot
        val startW = src?.width ?: (targetW * 0.78f)
        val startH = src?.height ?: (targetH * 0.78f)
        val startLeft = src?.left ?: ((screenW - startW) / 2f)
        val startTop = src?.top ?: ((screenH - startH) / 2f)

        val currentLeft = lerp(startLeft, endLeft, t)
        val currentTop = lerp(startTop, endTop, t)
        val currentW = lerp(startW, targetW, t)
        val currentH = lerp(startH, targetH, t)
        val currentWidthDp = with(density) { currentW.toDp() }
        val currentHeightDp = with(density) { currentH.toDp() }
        val cornerRadius = lerp(request.cornerRadius, GameLaunchCoverSpec.CORNER_RADIUS, t)
        val cardAlpha = if (src == null) (t * 1.5f).coerceIn(0f, 1f) else 1f

        Surface(
            modifier =
                Modifier
                    .offset {
                        IntOffset(
                            x = currentLeft.roundToInt(),
                            y = currentTop.roundToInt(),
                        )
                    }
                    .size(width = currentWidthDp, height = currentHeightDp)
                    .graphicsLayer { alpha = cardAlpha },
            shape = RoundedCornerShape(cornerRadius),
            color = GameLaunchCoverSpec.CARD_BG_COLOR,
            shadowElevation = lerp(4.dp, GameLaunchCoverSpec.CARD_SHADOW_ELEVATION, t),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f * t)),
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
                        val clamped = GameLaunchCoverSpec.clampAspectRatio(w.toFloat() / h.toFloat())
                        resolvedAspectRatio = clamped
                        onAspectRatioResolved(request.requestId, clamped)
                    }
                },
            )
        }

        val spinnerAlpha = ((t - 0.85f) / 0.15f).coerceIn(0f, 1f)
        if (spinnerAlpha > 0f) {
            val spinnerTopPx =
                with(density) {
                    GameLaunchCoverSpec.computeSpinnerTopPx(
                        screenH = screenH,
                        coverBottomPx = endTop + targetH,
                        spacingPx = GameLaunchCoverSpec.SPINNER_TOP_SPACING.toPx(),
                        spinnerSizePx = GameLaunchCoverSpec.SPINNER_SIZE.toPx(),
                        bottomMarginPx = GameLaunchCoverSpec.SPINNER_BOTTOM_MARGIN.toPx(),
                    )
                }
            Box(
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .offset { IntOffset(x = 0, y = spinnerTopPx.roundToInt()) }
                        .graphicsLayer { alpha = spinnerAlpha },
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(GameLaunchCoverSpec.SPINNER_SIZE),
                    strokeWidth = GameLaunchCoverSpec.SPINNER_STROKE_WIDTH,
                )
            }
        }
    }
}
