package com.swordfish.lemuroid.app.mobile.shared.controller

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ControllerLetterOverlay(
    overlayState: LetterOverlayState?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .focusProperties { canFocus = false },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(
            visible = overlayState != null,
            enter =
                fadeIn(animationSpec = tween(durationMillis = 90)) +
                    scaleIn(initialScale = 0.9f, animationSpec = tween(durationMillis = 90)),
            exit =
                fadeOut(animationSpec = tween(durationMillis = 240)) +
                    scaleOut(targetScale = 0.94f, animationSpec = tween(durationMillis = 240)),
        ) {
            if (overlayState != null) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.94f),
                    tonalElevation = 8.dp,
                    shadowElevation = 12.dp,
                    border =
                        BorderStroke(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        ),
                ) {
                    Column(
                        modifier =
                            Modifier
                                .defaultMinSize(minWidth = 116.dp, minHeight = 116.dp)
                                .padding(horizontal = 24.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = overlayState.letter,
                            fontSize = 64.sp,
                            lineHeight = 68.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (overlayState.totalCount > 0) {
                            Text(
                                text = "${overlayState.itemIndex + 1} / ${overlayState.totalCount}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
