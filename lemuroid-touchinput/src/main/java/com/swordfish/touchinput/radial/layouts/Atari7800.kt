package com.swordfish.touchinput.radial.layouts

import android.view.KeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import com.swordfish.touchinput.radial.layouts.shared.LandscapeTwoButtonSideLeft
import com.swordfish.touchinput.radial.layouts.shared.LandscapeTwoButtonSideRight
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

private val ATARI7800_FACE_IDS =
    persistentListOf(
        Id.Key(KeyEvent.KEYCODE_BUTTON_A),
        Id.Key(KeyEvent.KEYCODE_BUTTON_B),
    )

private val ATARI7800_FACE_FOREGROUNDS =
    persistentMapOf<Id.Key, @Composable (State<Boolean>) -> Unit>(
        Id.Key(KeyEvent.KEYCODE_BUTTON_A) to { LemuroidButtonForeground(pressed = it, label = "2") },
        Id.Key(KeyEvent.KEYCODE_BUTTON_B) to { LemuroidButtonForeground(pressed = it, label = "1") },
    )

@Composable
fun PadKitScope.Atari7800Left(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    if (rememberIsPortraitScreen()) {
        PortraitTwoButtonSplitLeft(modifier = modifier, settings = settings)
    } else {
        LandscapeTwoButtonSideLeft(modifier = modifier, settings = settings)
    }
}

@Composable
fun PadKitScope.Atari7800Center(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    if (rememberIsPortraitScreen()) {
        PortraitTwoButtonSplitCenter(modifier = modifier, settings = settings)
    }
}

@Composable
fun PadKitScope.Atari7800Right(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    if (rememberIsPortraitScreen()) {
        PortraitTwoButtonSplitRight(
            modifier = modifier,
            settings = settings,
            faceIds = ATARI7800_FACE_IDS,
            faceForegrounds = ATARI7800_FACE_FOREGROUNDS,
        )
    } else {
        LandscapeTwoButtonSideRight(
            modifier = modifier,
            settings = settings,
            faceIds = ATARI7800_FACE_IDS,
            faceForegrounds = ATARI7800_FACE_FOREGROUNDS,
        )
    }
}
