package com.swordfish.touchinput.radial.controls

import android.view.KeyEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.swordfish.touchinput.radial.LocalComboPressedKeys
import com.swordfish.touchinput.radial.LocalLatchHapticEnabled
import com.swordfish.touchinput.radial.LocalLatchHoldProgress
import com.swordfish.touchinput.radial.LocalLatchedKeys
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import com.swordfish.touchinput.radial.layouts.shared.ComposeTouchLayouts
import com.swordfish.touchinput.radial.ui.FlatCrossForeground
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
    useFlatCross: Boolean = true,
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
    val latchedKeys = LocalLatchedKeys.current
    val holdProgressMap = LocalLatchHoldProgress.current
    val dirKeys = remember(id) { crossDirectionIds(id) }
    val currentLatchedInCross =
        remember(dirKeys, latchedKeys) {
            dirKeys.filter { it in latchedKeys }.toSet()
        }
    val latchHapticEnabled = LocalLatchHapticEnabled.current
    val haptic = LocalHapticFeedback.current
    var prevLatchedInCross by remember(id) { mutableStateOf(currentLatchedInCross) }
    LaunchedEffect(currentLatchedInCross, latchHapticEnabled) {
        if ((currentLatchedInCross - prevLatchedInCross).isNotEmpty() && latchHapticEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        prevLatchedInCross = currentLatchedInCross
    }
    val comboOffsetState =
        rememberUpdatedState(
            remember(dirKeys, comboPressedKeys, latchedKeys) {
                resolveComboCrossOffset(dirKeys, comboPressedKeys + latchedKeys)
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
            val (upKey, downKey, leftKey, rightKey) = dirKeys
            if (theme.isFlat && useFlatCross) {
                FlatCrossForeground(
                    allowDiagonals = allowDiagonals,
                    directionState = combinedDirection,
                    upProgress = holdProgressMap[upKey] ?: 0f,
                    rightProgress = holdProgressMap[rightKey] ?: 0f,
                    downProgress = holdProgressMap[downKey] ?: 0f,
                    leftProgress = holdProgressMap[leftKey] ?: 0f,
                )
            } else {
                Box(modifier = Modifier.fillMaxSize()) {
                    foreground(combinedDirection)
                    val armIndicators =
                        listOf(
                            Triple(upKey, Alignment.TopCenter, holdProgressMap[upKey] ?: 0f),
                            Triple(downKey, Alignment.BottomCenter, holdProgressMap[downKey] ?: 0f),
                            Triple(leftKey, Alignment.CenterStart, holdProgressMap[leftKey] ?: 0f),
                            Triple(rightKey, Alignment.CenterEnd, holdProgressMap[rightKey] ?: 0f),
                        )
                    armIndicators.forEach { (_, alignment, progress) ->
                        if (progress > 0.01f) {
                            LatchProgressOverlay(
                                progress = progress,
                                modifier =
                                    Modifier
                                        .align(alignment)
                                        .fillMaxSize(PRIMARY_ANCHOR_SIZE_FRACTION)
                                        .padding(theme.foregroundPadding),
                                forceCircle = true,
                            )
                        }
                    }
                }
            }
        },
    )
}

private const val PRIMARY_ANCHOR_SIZE_FRACTION = 0.41421356f

private fun crossDirectionIds(id: Id.DiscreteDirection): List<Id.Key> =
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

private fun resolveComboCrossOffset(
    dirKeys: List<Id.Key>,
    comboPressedKeys: Set<Id.Key>,
): Offset {
    if (comboPressedKeys.isEmpty()) return Offset.Zero
    val (upKey, downKey, leftKey, rightKey) = dirKeys
    val x = (if (rightKey in comboPressedKeys) 1f else 0f) - (if (leftKey in comboPressedKeys) 1f else 0f)
    val y = (if (upKey in comboPressedKeys) 1f else 0f) - (if (downKey in comboPressedKeys) 1f else 0f)
    return if (x == 0f && y == 0f) Offset.Zero else Offset(x, y)
}
