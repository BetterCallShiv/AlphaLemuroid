package com.swordfish.touchinput.radial.controls

import android.view.KeyEvent
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import com.swordfish.touchinput.radial.LocalComboPressedKeys
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import com.swordfish.touchinput.radial.layouts.shared.ComposeTouchLayouts
import com.swordfish.touchinput.radial.ui.LemuroidControlBackground
import com.swordfish.touchinput.radial.ui.LemuroidCrossForeground
import gg.padkit.PadKitScope
import gg.padkit.controls.ControlCross
import gg.padkit.ids.Id

context(PadKitScope)
@Composable
fun LemuroidControlCross(
    modifier: Modifier = Modifier,
    id: Id.DiscreteDirection,
    allowDiagonals: Boolean = true,
    background: @Composable () -> Unit = {
        if (!LocalLemuroidPadTheme.current.isFlat) {
            LemuroidControlBackground()
        }
    },
    foreground: @Composable (State<Offset>) -> Unit = {
        LemuroidCrossForeground(
            allowDiagonals = allowDiagonals,
            directionState = it,
        )
    },
) {
    val theme = LocalLemuroidPadTheme.current
    val comboPressedKeys = LocalComboPressedKeys.current
    val comboOffsetState =
        rememberUpdatedState(
            remember(id, comboPressedKeys) {
                resolveComboCrossOffset(id, comboPressedKeys)
            },
        )
    ControlCross(
        modifier = modifier.padding(theme.padding),
        id = id,
        allowDiagonals = allowDiagonals,
        background = background,
        foreground = { directionState ->
            val combinedDirection =
                remember(directionState) {
                    derivedStateOf {
                        val rawBase = directionState.value
                        val comboOffset = comboOffsetState.value
                        if (comboOffset == Offset.Zero) {
                            rawBase
                        } else {
                            val baseX = if (rawBase.x.isFinite()) rawBase.x else 0f
                            val baseY = if (rawBase.y.isFinite()) rawBase.y else 0f
                            Offset(
                                x = if (baseX != 0f) baseX else comboOffset.x,
                                y = if (baseY != 0f) baseY else comboOffset.y,
                            )
                        }
                    }
                }
            foreground(combinedDirection)
        },
    )
}

private fun resolveComboCrossOffset(
    id: Id.DiscreteDirection,
    comboPressedKeys: Set<Id.Key>,
): Offset {
    if (comboPressedKeys.isEmpty()) return Offset.Zero
    val (upKey, downKey, leftKey, rightKey) =
        when (id) {
            Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_DPAD_AND_LEFT_STICK) ->
                listOf(
                    Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_UP),
                    Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_DOWN),
                    Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_LEFT),
                    Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_RIGHT),
                )
            Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_RIGHT_DPAD),
            Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_RIGHT_STICK),
            ->
                listOf(
                    Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_UP),
                    Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_DOWN),
                    Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_LEFT),
                    Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_RIGHT),
                )
            else ->
                listOf(
                    Id.Key(KeyEvent.KEYCODE_DPAD_UP),
                    Id.Key(KeyEvent.KEYCODE_DPAD_DOWN),
                    Id.Key(KeyEvent.KEYCODE_DPAD_LEFT),
                    Id.Key(KeyEvent.KEYCODE_DPAD_RIGHT),
                )
        }
    val x = (if (rightKey in comboPressedKeys) 1f else 0f) - (if (leftKey in comboPressedKeys) 1f else 0f)
    val y = (if (upKey in comboPressedKeys) 1f else 0f) - (if (downKey in comboPressedKeys) 1f else 0f)
    return if (x == 0f && y == 0f) Offset.Zero else Offset(x, y)
}
