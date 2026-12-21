package com.swordfish.touchinput.radial.controls

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.swordfish.touchinput.radial.LocalComboPressedKeys
import com.swordfish.touchinput.radial.LocalLatchHapticEnabled
import com.swordfish.touchinput.radial.LocalLatchHoldProgress
import com.swordfish.touchinput.radial.LocalLatchedKeys
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import com.swordfish.touchinput.radial.ui.LemuroidCompositeForeground
import com.swordfish.touchinput.radial.ui.LemuroidControlBackground
import gg.padkit.PadKitScope
import gg.padkit.anchors.Anchor
import gg.padkit.controls.ControlFaceButtons
import gg.padkit.ids.Id
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.PersistentMap
import kotlinx.collections.immutable.persistentListOf

context(PadKitScope)
@Composable
fun LemuroidControlFaceButtons(
    modifier: Modifier = Modifier,
    rotationInDegrees: Float = 0f,
    ids: PersistentList<Id.Key>,
    includeComposite: Boolean = true,
    applyPadding: Boolean = true,
    trackPointers: Boolean = true,
    background: @Composable () -> Unit = {
        if (!LocalLemuroidPadTheme.current.isFlat) {
            LemuroidControlBackground()
        }
    },
    idsForegrounds: PersistentMap<Id.Key, @Composable (State<Boolean>) -> Unit>,
) {
    val theme = LocalLemuroidPadTheme.current
    val comboPressedKeys = LocalComboPressedKeys.current
    val latchedKeys = LocalLatchedKeys.current
    val holdProgressMap = LocalLatchHoldProgress.current
    val latchHapticEnabled = LocalLatchHapticEnabled.current
    val haptic = LocalHapticFeedback.current
    ControlFaceButtons(
        modifier =
            modifier
                .run { if (applyPadding) padding(theme.padding) else modifier },
        includeComposite = includeComposite,
        ids = ids,
        trackPointers = trackPointers,
        rotationInDegrees = rotationInDegrees,
        foreground = { id, pressed ->
            val isLatched = id in latchedKeys
            val holdProgress = holdProgressMap[id] ?: 0f
            var wasLatched by remember(id) { mutableStateOf(isLatched) }
            LaunchedEffect(isLatched, latchHapticEnabled) {
                if (isLatched && !wasLatched && latchHapticEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                wasLatched = isLatched
            }
            val combinedPressed = rememberUpdatedState(pressed.value || id in comboPressedKeys || isLatched)
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                (idsForegrounds[id]!!)(combinedPressed)
                if (holdProgress > 0.01f) {
                    LatchProgressOverlay(
                        progress = holdProgress,
                        modifier = Modifier.fillMaxSize().padding(theme.foregroundPadding),
                        forceCircle = true,
                    )
                }
            }
        },
        background = background,
        foregroundComposite = { LemuroidCompositeForeground(it) },
    )
}

context(PadKitScope)
@Composable
fun LemuroidControlFaceButtons(
    modifier: Modifier = Modifier,
    primaryAnchors: PersistentList<Anchor<Id.Key>>,
    background: @Composable () -> Unit = {
        if (!LocalLemuroidPadTheme.current.isFlat) {
            LemuroidControlBackground()
        }
    },
    applyPadding: Boolean = true,
    trackPointers: Boolean = true,
    idsForegrounds: PersistentMap<Id.Key, @Composable (State<Boolean>) -> Unit>,
) {
    val theme = LocalLemuroidPadTheme.current
    val comboPressedKeys = LocalComboPressedKeys.current
    val latchedKeys = LocalLatchedKeys.current
    val holdProgressMap = LocalLatchHoldProgress.current
    val latchHapticEnabled = LocalLatchHapticEnabled.current
    val haptic = LocalHapticFeedback.current
    ControlFaceButtons(
        modifier =
            modifier
                .run { if (applyPadding) padding(theme.padding) else modifier },
        primaryAnchors = primaryAnchors,
        compositeAnchors = persistentListOf(),
        trackPointers = trackPointers,
        foreground = { id, pressed ->
            val isLatched = id in latchedKeys
            val holdProgress = holdProgressMap[id] ?: 0f
            var wasLatched by remember(id) { mutableStateOf(isLatched) }
            LaunchedEffect(isLatched, latchHapticEnabled) {
                if (isLatched && !wasLatched && latchHapticEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                wasLatched = isLatched
            }
            val combinedPressed = rememberUpdatedState(pressed.value || id in comboPressedKeys || isLatched)
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                (idsForegrounds[id]!!)(combinedPressed)
                if (holdProgress > 0.01f) {
                    val inset = if (applyPadding) theme.foregroundPadding else theme.padding + theme.foregroundPadding
                    LatchProgressOverlay(
                        progress = holdProgress,
                        modifier = Modifier.fillMaxSize().padding(inset),
                        forceCircle = true,
                    )
                }
            }
        },
        background = background,
        foregroundComposite = { LemuroidCompositeForeground(it) },
    )
}
