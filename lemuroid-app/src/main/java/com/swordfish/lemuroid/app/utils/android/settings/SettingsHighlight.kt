package com.swordfish.lemuroid.app.utils.android.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay

/**
 * Brings the decorated setting row into view and pulses a brief highlight tint when
 * [activeHighlightKey] matches [itemId].
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.settingsHighlightTarget(
    itemId: String,
    activeHighlightKey: String?,
): Modifier {
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    var highlighted by remember(itemId, activeHighlightKey) { mutableStateOf(false) }

    LaunchedEffect(itemId, activeHighlightKey) {
        if (activeHighlightKey == itemId) {
            delay(140)
            bringIntoViewRequester.bringIntoView()
            highlighted = true
            delay(1600)
            highlighted = false
        }
    }

    val overlayColor by animateColorAsState(
        targetValue =
            if (highlighted) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
            } else {
                Color.Transparent
            },
        animationSpec = tween(durationMillis = 350),
        label = "setting_highlight",
    )

    // Material3 ListItem wraps tiles in an opaque Surface that paints over outer .background(),
    // so draw the highlight as a foreground tint in drawWithContent instead.
    return this
        .bringIntoViewRequester(bringIntoViewRequester)
        .drawWithContent {
            drawContent()
            if (overlayColor.alpha > 0f) {
                drawRect(overlayColor)
            }
        }
}
