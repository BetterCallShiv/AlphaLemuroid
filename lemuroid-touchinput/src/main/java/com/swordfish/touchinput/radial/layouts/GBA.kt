package com.swordfish.touchinput.radial.layouts

import android.view.KeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import com.swordfish.touchinput.radial.layouts.shared.LandscapeCompactShoulderSideLeft
import com.swordfish.touchinput.radial.layouts.shared.LandscapeCompactShoulderSideRight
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

private val GBA_FACE_IDS =
    persistentListOf(
        Id.Key(KeyEvent.KEYCODE_BUTTON_A),
        Id.Key(KeyEvent.KEYCODE_BUTTON_B),
    )

private val GBA_FACE_FOREGROUNDS =
    persistentMapOf<Id.Key, @Composable (State<Boolean>) -> Unit>(
        Id.Key(KeyEvent.KEYCODE_BUTTON_A) to { LemuroidButtonForeground(pressed = it, label = "A") },
        Id.Key(KeyEvent.KEYCODE_BUTTON_B) to { LemuroidButtonForeground(pressed = it, label = "B") },
    )

@Composable
fun PadKitScope.GBALeft(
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
        LandscapeCompactShoulderSideLeft(modifier = modifier, settings = settings)
    }
}

@Composable
fun PadKitScope.GBACenter(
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
fun PadKitScope.GBARight(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    if (rememberIsPortraitScreen()) {
        PortraitTwoButtonSplitRight(
            modifier = modifier,
            settings = settings,
            faceIds = GBA_FACE_IDS,
            faceForegrounds = GBA_FACE_FOREGROUNDS,
            faceRotationInDegrees = -30f,
            includeShoulders = true,
        )
    } else {
        LandscapeCompactShoulderSideRight(
            modifier = modifier,
            settings = settings,
            faceIds = GBA_FACE_IDS,
            faceForegrounds = GBA_FACE_FOREGROUNDS,
            faceRotationInDegrees = -30f,
        )
    }
}
