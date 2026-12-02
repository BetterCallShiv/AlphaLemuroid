package com.swordfish.touchinput.radial.layouts

import android.view.KeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import com.swordfish.touchinput.radial.layouts.shared.LandscapeTwoButtonSideLeft
import com.swordfish.touchinput.radial.layouts.shared.LandscapeTwoButtonSideRight
import com.swordfish.touchinput.radial.layouts.shared.PortraitTwoButtonSplitLeft
import com.swordfish.touchinput.radial.layouts.shared.PortraitTwoButtonSplitRight
import com.swordfish.touchinput.radial.layouts.shared.rememberIsPortraitScreen
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.ui.LemuroidButtonForeground
import gg.padkit.PadKitScope
import gg.padkit.ids.Id
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf

private val SMS_FACE_IDS =
    persistentListOf(
        Id.Key(KeyEvent.KEYCODE_BUTTON_A),
        Id.Key(KeyEvent.KEYCODE_BUTTON_B),
    )

private val SMS_FACE_FOREGROUNDS =
    persistentMapOf<Id.Key, @Composable (State<Boolean>) -> Unit>(
        Id.Key(KeyEvent.KEYCODE_BUTTON_A) to { LemuroidButtonForeground(pressed = it, label = "2") },
        Id.Key(KeyEvent.KEYCODE_BUTTON_B) to { LemuroidButtonForeground(pressed = it, label = "1") },
    )

@Composable
fun PadKitScope.SMSLeft(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    if (rememberIsPortraitScreen()) {
        PortraitTwoButtonSplitLeft(modifier = modifier, settings = settings, includeSelect = false)
    } else {
        LandscapeTwoButtonSideLeft(modifier = modifier, settings = settings, includeSelect = false)
    }
}

@Composable
fun PadKitScope.SMSRight(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    if (rememberIsPortraitScreen()) {
        PortraitTwoButtonSplitRight(
            modifier = modifier,
            settings = settings,
            faceIds = SMS_FACE_IDS,
            faceForegrounds = SMS_FACE_FOREGROUNDS,
            includeSelect = false,
        )
    } else {
        LandscapeTwoButtonSideRight(
            modifier = modifier,
            settings = settings,
            faceIds = SMS_FACE_IDS,
            faceForegrounds = SMS_FACE_FOREGROUNDS,
        )
    }
}
