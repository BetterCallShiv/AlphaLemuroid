package com.swordfish.touchinput.radial.layouts

import android.view.KeyEvent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.LocalFastForwardEnabled
import com.swordfish.touchinput.radial.LocalHideScreenshotButton
import com.swordfish.touchinput.radial.controls.LemuroidControlButton
import com.swordfish.touchinput.radial.controls.LemuroidControlCross
import com.swordfish.touchinput.radial.controls.LemuroidControlFaceButtons
import com.swordfish.touchinput.radial.layouts.shared.ComposeTouchLayouts
import com.swordfish.touchinput.radial.layouts.shared.ResponsivePadContainer
import com.swordfish.touchinput.radial.settings.HudControlIds
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.settings.trackHudBounds
import com.swordfish.touchinput.radial.ui.LemuroidButtonForeground
import gg.padkit.PadKitScope
import gg.padkit.ids.Id
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf

private val POKEMINI_TOP_GAP = 16.dp
private val POKEMINI_BOTTOM_PADDING = 28.dp
private val POKEMINI_PRIMARY_SIZE = 156.dp
private val POKEMINI_BUTTON_SIZE = 48.dp

@Composable
fun PadKitScope.PokeminiLeft(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    ResponsivePadContainer(
        modifier = modifier,
        settings = settings,
        horizontalSide = -1,
        desiredRowWidthDp = 172.dp,
        desiredPrimarySizeDp = POKEMINI_PRIMARY_SIZE,
        desiredButtonSizeDp = POKEMINI_BUTTON_SIZE,
        extraBottomPaddingDp = POKEMINI_BOTTOM_PADDING,
        maxButtonsInRow = 2,
    ) { dims ->
        val innerGap = 24.dp * dims.normScale
        val innerReserve = 28.dp * dims.normScale
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier.width(dims.rowWidth),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(
                    modifier = Modifier.padding(end = innerReserve),
                    horizontalArrangement = Arrangement.spacedBy(innerGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LemuroidControlButton(
                        modifier = Modifier.size(dims.buttonSize).aspectRatio(1f).trackHudBounds(HudControlIds.BTN_L),
                        id = Id.Key(KeyEvent.KEYCODE_BUTTON_L1),
                        label = "SHAKE",
                    )
                    LemuroidControlButton(
                        modifier = Modifier.size(dims.buttonSize).aspectRatio(1f).trackHudBounds(HudControlIds.BTN_SELECT),
                        id = Id.Key(KeyEvent.KEYCODE_BUTTON_SELECT),
                        label = "PWR",
                    )
                }
            }
            Spacer(modifier = Modifier.height(POKEMINI_TOP_GAP * dims.normScale))
            LemuroidControlCross(
                modifier = Modifier.size(dims.primarySize).aspectRatio(1f).trackHudBounds(HudControlIds.LEFT_DPAD),
                id = Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_DPAD),
            )
        }
    }
}

@Composable
fun PadKitScope.PokeminiCenter(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    ResponsivePadContainer(
        modifier = modifier,
        settings = settings,
        horizontalSide = 0,
        desiredRowWidthDp = 172.dp,
        desiredPrimarySizeDp = POKEMINI_PRIMARY_SIZE,
        desiredButtonSizeDp = POKEMINI_BUTTON_SIZE,
        extraBottomPaddingDp = POKEMINI_BOTTOM_PADDING,
        maxButtonsInRow = 3,
        isCenterFullWidthPortrait = true,
    ) { dims ->
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            LemuroidControlButton(
                modifier = Modifier.size(dims.buttonSize).aspectRatio(1f).trackHudBounds(HudControlIds.BTN_MENU),
                id = Id.Key(KeyEvent.KEYCODE_BUTTON_MODE),
                icon = R.drawable.button_menu,
            )
            Box(
                modifier =
                    Modifier
                        .height(dims.primarySize + POKEMINI_TOP_GAP * dims.normScale)
                        .padding(top = POKEMINI_TOP_GAP * dims.normScale),
                contentAlignment = Alignment.TopCenter,
            ) {
                if (!LocalHideScreenshotButton.current) {
                    LemuroidControlButton(
                        modifier = Modifier.size(dims.buttonSize).aspectRatio(1f).trackHudBounds(HudControlIds.BTN_SCREENSHOT),
                        id = Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_SCREENSHOT),
                        icon = R.drawable.button_screenshot,
                    )
                }
            }
        }
    }
}

@Composable
fun PadKitScope.PokeminiRight(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    val isFfEnabled = LocalFastForwardEnabled.current

    ResponsivePadContainer(
        modifier = modifier,
        settings = settings,
        horizontalSide = 1,
        desiredRowWidthDp = 172.dp,
        desiredPrimarySizeDp = POKEMINI_PRIMARY_SIZE,
        desiredButtonSizeDp = POKEMINI_BUTTON_SIZE,
        extraBottomPaddingDp = POKEMINI_BOTTOM_PADDING,
        maxButtonsInRow = 2,
    ) { dims ->
        val innerGap = 24.dp * dims.normScale
        val innerReserve = 28.dp * dims.normScale
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier.width(dims.rowWidth),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Row(
                    modifier = Modifier.padding(start = innerReserve),
                    horizontalArrangement = Arrangement.spacedBy(innerGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LemuroidControlButton(
                        modifier = Modifier.size(dims.buttonSize).aspectRatio(1f).trackHudBounds(HudControlIds.BTN_FAST_FORWARD),
                        id = Id.Key(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD),
                        icon = R.drawable.button_fast_forward,
                        active = isFfEnabled,
                    )
                    LemuroidControlButton(
                        modifier = Modifier.size(dims.buttonSize).aspectRatio(1f).trackHudBounds(HudControlIds.BTN_R),
                        id = Id.Key(KeyEvent.KEYCODE_BUTTON_R1),
                        label = "C",
                    )
                }
            }
            Spacer(modifier = Modifier.height(POKEMINI_TOP_GAP * dims.normScale))
            LemuroidControlFaceButtons(
                modifier = Modifier.size(dims.primarySize).aspectRatio(1f).trackHudBounds(HudControlIds.RIGHT_FACE),
                rotationInDegrees = -30f,
                ids =
                    persistentListOf(
                        Id.Key(KeyEvent.KEYCODE_BUTTON_A),
                        Id.Key(KeyEvent.KEYCODE_BUTTON_B),
                    ),
                idsForegrounds =
                    persistentMapOf<Id.Key, @Composable (State<Boolean>) -> Unit>(
                        Id.Key(KeyEvent.KEYCODE_BUTTON_A) to { LemuroidButtonForeground(pressed = it, label = "A") },
                        Id.Key(KeyEvent.KEYCODE_BUTTON_B) to { LemuroidButtonForeground(pressed = it, label = "B") },
                    ),
            )
        }
    }
}
