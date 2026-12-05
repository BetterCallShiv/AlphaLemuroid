package com.swordfish.touchinput.radial.controls

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.swordfish.touchinput.radial.LocalComboPressedKeys
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import com.swordfish.touchinput.radial.ui.LemuroidButtonForeground
import com.swordfish.touchinput.radial.ui.LemuroidControlBackground
import gg.padkit.PadKitScope
import gg.padkit.controls.ControlButton
import gg.padkit.ids.Id

context(PadKitScope)
@Composable
fun LemuroidControlButton(
    modifier: Modifier = Modifier,
    id: Id.Key,
    label: String? = null,
    icon: Int? = null,
    imageVector: ImageVector? = null,
    active: Boolean = false,
) {
    val theme = LocalLemuroidPadTheme.current
    val comboPressedKeys = LocalComboPressedKeys.current
    ControlButton(
        modifier = modifier.padding(theme.padding),
        id = id,
        foreground = { pressState ->
            val pressedNow = pressState.value || active || id in comboPressedKeys
            val isPressed = rememberUpdatedState(pressedNow)
            LemuroidButtonForeground(
                pressed = isPressed,
                icon = icon,
                imageVector = imageVector,
                label = label,
            )
        },
        background = {
            if (!theme.isGlass) {
                LemuroidControlBackground()
            }
        },
    )
}
