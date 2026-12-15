package com.swordfish.touchinput.radial.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme

@Composable
fun LemuroidControlBackground(
    modifier: Modifier = Modifier,
    shape: GlassSurfaceShape = GlassSurfaceShape.PILL,
) {
    val theme = LocalLemuroidPadTheme.current
    GlassSurface(
        modifier = modifier.fillMaxSize(),
        shape = shape,
        fillColor = theme.level1Fill,
        fillGradient = theme.backgroundFillGradient(),
        shadowColor = theme.level1Shadow,
        shadowWidth = theme.level1ShadowWidth,
        borderColor = theme.level1Border,
        borderGradient = theme.backgroundBorderGradient(),
        borderWidth = theme.level1BorderWidth,
    )
}
