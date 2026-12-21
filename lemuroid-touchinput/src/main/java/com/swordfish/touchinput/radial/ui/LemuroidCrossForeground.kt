package com.swordfish.touchinput.radial.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import gg.padkit.ui.DefaultCrossForeground

@Composable
fun LemuroidCrossForeground(
    allowDiagonals: Boolean,
    directionState: State<Offset>,
) {
    if (LocalLemuroidPadTheme.current.isFlat) {
        FlatCrossForeground(
            allowDiagonals = allowDiagonals,
            directionState = directionState,
        )
        return
    }
    DefaultCrossForeground(
        modifier = Modifier.fillMaxSize(),
        directionState = directionState,
        allowDiagonals = allowDiagonals,
        leftDial = {
            LemuroidCrossButton(
                pressedState = it,
                imageVector = Icons.Default.KeyboardArrowLeft,
                outlineIcon = R.drawable.direction_alt_foreground_left,
            )
        },
        rightDial = {
            LemuroidCrossButton(
                pressedState = it,
                imageVector = Icons.Default.KeyboardArrowRight,
                outlineIcon = R.drawable.direction_alt_foreground_right,
            )
        },
        topDial = {
            LemuroidCrossButton(
                pressedState = it,
                imageVector = Icons.Default.KeyboardArrowUp,
                outlineIcon = R.drawable.direction_alt_foreground_up,
            )
        },
        bottomDial = {
            LemuroidCrossButton(
                pressedState = it,
                imageVector = Icons.Default.KeyboardArrowDown,
                outlineIcon = R.drawable.direction_alt_foreground_down,
            )
        },
        foregroundComposite = {
            LemuroidCompositeForeground(it)
        },
    )
}

@Composable
private fun LemuroidCrossButton(
    pressedState: State<Boolean>,
    imageVector: ImageVector,
    outlineIcon: Int,
) {
    val theme = LocalLemuroidPadTheme.current
    LemuroidButtonForeground(
        pressed = pressedState,
        label = { },
        icon = {
            if (theme.isOutlineOrGlass) {
                Icon(
                    modifier = Modifier.size(maxWidth * 0.5f, maxHeight * 0.5f),
                    painter = painterResource(outlineIcon),
                    contentDescription = "",
                    tint = theme.icons(pressedState.value),
                )
            } else {
                Icon(
                    modifier = Modifier.size(maxWidth * 0.5f, maxHeight * 0.5f),
                    imageVector = imageVector,
                    contentDescription = "",
                    tint = theme.icons(pressedState.value),
                )
            }
        },
    )
}
