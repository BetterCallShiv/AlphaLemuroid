package com.swordfish.touchinput.radial.layouts

import android.view.KeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import com.swordfish.touchinput.radial.layouts.shared.LandscapeShoulderSideLeft
import com.swordfish.touchinput.radial.layouts.shared.LandscapeShoulderSideRight
import com.swordfish.touchinput.radial.layouts.shared.PortraitTwoButtonSplitCenter
import com.swordfish.touchinput.radial.layouts.shared.PortraitTwoButtonSplitLeft
import com.swordfish.touchinput.radial.layouts.shared.PortraitTwoButtonSplitRight
import com.swordfish.touchinput.radial.layouts.shared.rememberIsPortraitScreen
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.ui.LemuroidButtonForeground
import gg.padkit.PadKitScope
import gg.padkit.ids.Id
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf

private val SNES_FACE_IDS =
    persistentListOf(
        Id.Key(KeyEvent.KEYCODE_BUTTON_A),
        Id.Key(KeyEvent.KEYCODE_BUTTON_B),
        Id.Key(KeyEvent.KEYCODE_BUTTON_Y),
        Id.Key(KeyEvent.KEYCODE_BUTTON_X),
    )

private val SNES_FACE_FOREGROUNDS =
    persistentMapOf<Id.Key, @Composable (State<Boolean>) -> Unit>(
        Id.Key(KeyEvent.KEYCODE_BUTTON_A) to { LemuroidButtonForeground(pressed = it, label = "A") },
        Id.Key(KeyEvent.KEYCODE_BUTTON_B) to { LemuroidButtonForeground(pressed = it, label = "B") },
        Id.Key(KeyEvent.KEYCODE_BUTTON_Y) to { LemuroidButtonForeground(pressed = it, label = "Y") },
        Id.Key(KeyEvent.KEYCODE_BUTTON_X) to { LemuroidButtonForeground(pressed = it, label = "X") },
    )

@Composable
fun PadKitScope.SNESLeft(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    if (rememberIsPortraitScreen()) {
        PortraitTwoButtonSplitLeft(
            modifier = modifier,
            settings = settings,
            includeShoulders = true,
        )
    } else {
        LandscapeShoulderSideLeft(modifier = modifier, settings = settings)
    }
}

@Composable
fun PadKitScope.SNESCenter(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    if (rememberIsPortraitScreen()) {
        PortraitTwoButtonSplitCenter(
            modifier = modifier,
            settings = settings,
            includeShoulders = true,
        )
    }
}

@Composable
fun PadKitScope.SNESRight(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    if (rememberIsPortraitScreen()) {
        PortraitTwoButtonSplitRight(
            modifier = modifier,
            settings = settings,
            faceIds = SNES_FACE_IDS,
            faceForegrounds = SNES_FACE_FOREGROUNDS,
            faceRotationInDegrees = 0f,
            includeShoulders = true,
        )
    } else {
        LandscapeShoulderSideRight(
            modifier = modifier,
            settings = settings,
            faceIds = SNES_FACE_IDS,
            faceForegrounds = SNES_FACE_FOREGROUNDS,
            faceRotationInDegrees = 0f,
        )
    }
}
