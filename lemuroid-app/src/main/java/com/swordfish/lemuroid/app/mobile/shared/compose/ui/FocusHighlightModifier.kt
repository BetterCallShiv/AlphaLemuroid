package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.swordfish.lemuroid.app.mobile.shared.controller.LocalControllerNavigationState
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.WeakHashMap
import kotlin.math.abs

fun Modifier.lemuroidFocusPopOut(
    focusedScale: Float = 1.08f,
    focusedZIndex: Float = 1f,
    focusedElevation: Dp = 10.dp,
    unfocusedElevation: Dp = 0.dp,
    shape: Shape = RoundedCornerShape(12.dp),
    borderWidth: Dp = 2.dp,
    borderColor: Color? = null,
    useHasFocus: Boolean = true,
): Modifier = composed {
    var hasFocus by remember { mutableStateOf(false) }
    val inputModeManager = LocalInputModeManager.current
    val isActiveFocus = hasFocus && inputModeManager.inputMode != InputMode.Touch

    val scale by animateFloatAsState(
        targetValue = if (isActiveFocus) focusedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "lemuroid_focus_scale",
    )
    val elevation by animateDpAsState(
        targetValue = if (isActiveFocus) focusedElevation else unfocusedElevation,
        animationSpec = tween(durationMillis = 120),
        label = "lemuroid_focus_elevation",
    )
    val resolvedBorderColor = borderColor ?: MaterialTheme.colorScheme.primary

    this
        .zIndex(if (isActiveFocus) focusedZIndex else 0f)
        .onFocusChanged { state ->
            hasFocus = if (useHasFocus) state.hasFocus else state.isFocused
        }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .let { base ->
            if (elevation > 0.dp) {
                base.shadow(elevation = elevation, shape = shape, clip = false)
            } else {
                base
            }
        }
        .let { base ->
            if (isActiveFocus && borderWidth > 0.dp) {
                base.border(borderWidth, resolvedBorderColor, shape)
            } else {
                base
            }
        }
}

private val gridFocusScrollJobs = WeakHashMap<LazyGridState, Job>()

fun Modifier.centerFocusedItemInGrid(
    gridState: LazyGridState,
    itemKey: Any,
): Modifier = composed {
    val inputModeManager = LocalInputModeManager.current
    val controllerCoordinator = LocalControllerNavigationState.current
    val coroutineScope = rememberCoroutineScope()
    var wasFocused by remember(itemKey) { mutableStateOf(false) }
    onFocusChanged { focusState ->
        val isFocusedNow = focusState.hasFocus
        if (isFocusedNow &&
            !wasFocused &&
            inputModeManager.inputMode != InputMode.Touch &&
            controllerCoordinator?.shouldSuppressFocusCentering() != true
        ) {
            gridFocusScrollJobs.remove(gridState)?.cancel()
            gridFocusScrollJobs[gridState] =
                coroutineScope.launch {
                    withFrameNanos { }
                    withFrameNanos { }
                    val layoutInfo = gridState.layoutInfo
                    val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == itemKey } ?: return@launch
                    val usableTop = layoutInfo.viewportStartOffset + layoutInfo.beforeContentPadding
                    val usableBottom = layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding
                    val usableHeight = (usableBottom - usableTop).coerceAtLeast(1)
                    val delta =
                        if (itemInfo.size.height >= usableHeight) {
                            (itemInfo.offset.y - usableTop).toFloat()
                        } else {
                            val itemCenter = itemInfo.offset.y + itemInfo.size.height / 2f
                            val viewportCenter = usableTop + usableHeight / 2f
                            itemCenter - viewportCenter
                        }
                    if (abs(delta) >= 4f) {
                        gridState.animateScrollBy(
                            value = delta,
                            animationSpec = tween(durationMillis = 180),
                        )
                    }
                }
        }
        wasFocused = isFocusedNow
    }
}
