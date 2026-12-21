package com.swordfish.touchinput.radial.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme

@Composable
fun LemuroidCompositeForeground(pressed: State<Boolean>) {
    val theme = LocalLemuroidPadTheme.current
    if (theme.isFlat && !pressed.value) {
        return
    }
    GlassSurface(
        modifier = Modifier.fillMaxSize(),
        fillColor = theme.compositeFill(pressed.value),
        fillGradient = theme.compositeFillGradient(pressed.value),
        shadowColor = theme.level2Shadow,
        shadowWidth = theme.level2ShadowWidth,
        borderColor = theme.compositeBorder(pressed.value),
        borderGradient = theme.compositeBorderGradient(pressed.value),
        borderWidth = theme.level2BorderWidth,
    )
}
