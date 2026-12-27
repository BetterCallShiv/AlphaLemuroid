package com.swordfish.touchinput.radial.layouts

import android.view.KeyEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.LocalFastForwardEnabled
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import com.swordfish.touchinput.radial.LocalRewindEnabled
import com.swordfish.touchinput.radial.controls.LemuroidControlButton
import com.swordfish.touchinput.radial.controls.LemuroidControlCross
import com.swordfish.touchinput.radial.controls.LemuroidControlFaceButtons
import com.swordfish.touchinput.radial.layouts.shared.ComposeTouchLayouts
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonFastForwardRight
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonMenu
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonPortraitRewind
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonScreenshot
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonSelect
import com.swordfish.touchinput.radial.layouts.shared.SecondaryButtonStart
import com.swordfish.touchinput.radial.layouts.shared.rememberIsPortraitScreen
import com.swordfish.touchinput.radial.settings.HudControlIds
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.settings.trackHudBounds
import com.swordfish.touchinput.radial.ui.LemuroidButtonForeground
import gg.padkit.PadKitScope
import gg.padkit.ids.Id
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf

@Composable
fun PadKitScope.Atari800Left(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    BaseLayoutLeft(
        settings = settings,
        modifier = modifier,
        primaryDial = { LemuroidControlCross(id = Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_DPAD)) },
        secondaryDials = {
            LemuroidControlButton(
                modifier = Modifier.radialPosition(120f).trackHudBounds(HudControlIds.BTN_L2),
                id = Id.Key(KeyEvent.KEYCODE_BUTTON_L2),
                label = "ESC",
            )
            LemuroidControlButton(
                modifier = Modifier.radialPosition(90f).trackHudBounds(HudControlIds.BTN_L1),
                id = Id.Key(KeyEvent.KEYCODE_BUTTON_L1),
                label = "OPT",
            )
            SecondaryButtonSelect(position = 2)
            LemuroidControlButton(
                modifier =
                    Modifier
                        .radialPosition(
                            -120f - 2f * settings.rotation * TouchControllerSettingsManager.MAX_ROTATION,
                        )
                        .trackHudBounds(HudControlIds.BTN_KEYBOARD),
                id = Id.Key(KeyEvent.KEYCODE_BUTTON_THUMBL),
                icon = R.drawable.button_keyboard,
            )
            SecondaryButtonPortraitRewind(settings)
        },
    )
}

@Composable
fun PadKitScope.Atari800Right(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    val isPortrait = rememberIsPortraitScreen()
    val isRewindEnabled = LocalRewindEnabled.current
    BaseLayoutRight(
        settings = settings,
        modifier = modifier,
        primaryDial = {
            LemuroidControlFaceButtons(
                ids =
                    persistentListOf(
                        Id.Key(KeyEvent.KEYCODE_BUTTON_A),
                        Id.Key(KeyEvent.KEYCODE_BUTTON_B),
                        Id.Key(KeyEvent.KEYCODE_BUTTON_Y),
                        Id.Key(KeyEvent.KEYCODE_BUTTON_X),
                    ),
                idsForegrounds =
                    persistentMapOf<Id.Key, @Composable (State<Boolean>) -> Unit>(
                        Id.Key(KeyEvent.KEYCODE_BUTTON_A) to { LemuroidButtonForeground(pressed = it, label = "F2") },
                        Id.Key(KeyEvent.KEYCODE_BUTTON_B) to { LemuroidButtonForeground(pressed = it, label = "FIRE") },
                        Id.Key(KeyEvent.KEYCODE_BUTTON_Y) to { LemuroidButtonForeground(pressed = it, label = "SPC") },
                        Id.Key(KeyEvent.KEYCODE_BUTTON_X) to { LemuroidButtonForeground(pressed = it, label = "RET") },
                    ),
            )
        },
        secondaryDials = {
            SecondaryButtonScreenshot(angleDegrees = 120f)
            LemuroidControlButton(
                modifier = Modifier.radialPosition(60f).trackHudBounds(HudControlIds.BTN_R2),
                id = Id.Key(KeyEvent.KEYCODE_BUTTON_R2),
                label = "HELP",
            )
            SecondaryButtonStart(position = 1)
            SecondaryButtonMenu(settings)
            if (!isPortrait || isRewindEnabled) {
                SecondaryButtonFastForwardRight(settings)
            }
        },
    )
}

@Composable
fun PadKitScope.Atari800Center(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    if (!rememberIsPortraitScreen() || LocalRewindEnabled.current) return
    val theme = LocalLemuroidPadTheme.current
    val isFfEnabled = LocalFastForwardEnabled.current

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.BottomCenter,
    ) {
        val sidePadMaxWidth = maxWidth / 2f
        val radialAvailableWidth =
            (sidePadMaxWidth - TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginX - theme.padding * 2)
                .coerceAtLeast(0.dp)
        val radialAvailableHeight =
            (maxHeight - TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginY - theme.padding * 2)
                .coerceAtLeast(0.dp)
        val rot = settings.rotation * TouchControllerSettingsManager.MAX_ROTATION
        val rightPortraitDials =
            listOf(
                RadialDialSpec(120f),
                RadialDialSpec(90f),
                RadialDialSpec(60f),
                RadialDialSpec(-60f + 2f * rot),
            )
        val primarySize =
            computeRadialPrimarySize(
                settings = settings,
                availableWidth = radialAvailableWidth,
                availableHeight = radialAvailableHeight,
                baseRotationDegrees = -rot,
                dials = rightPortraitDials,
            )
        val buttonSize = primarySize * RADIAL_SECONDARY_SCALE
        val bottomPad = TouchControllerSettingsManager.MAX_MARGINS.dp * settings.marginY + theme.padding

        Box(
            modifier =
                Modifier
                    .absolutePadding(bottom = bottomPad)
                    .size(buttonSize),
            contentAlignment = Alignment.Center,
        ) {
            LemuroidControlButton(
                modifier = Modifier.fillMaxSize().trackHudBounds(HudControlIds.BTN_FAST_FORWARD),
                id = Id.Key(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD),
                icon = R.drawable.button_fast_forward,
                active = isFfEnabled,
            )
        }
    }
}
