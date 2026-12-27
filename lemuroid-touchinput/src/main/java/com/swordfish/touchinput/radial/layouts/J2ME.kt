package com.swordfish.touchinput.radial.layouts

import android.view.KeyEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.LocalFastForwardEnabled
import com.swordfish.touchinput.radial.LocalHideScreenshotButton
import com.swordfish.touchinput.radial.LocalKeypadVisible
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import com.swordfish.touchinput.radial.controls.LemuroidControlButton
import com.swordfish.touchinput.radial.controls.LemuroidControlCross
import com.swordfish.touchinput.radial.layouts.shared.ComposeTouchLayouts
import com.swordfish.touchinput.radial.layouts.shared.ResponsivePadContainer
import com.swordfish.touchinput.radial.layouts.shared.TouchKeypadPanel
import com.swordfish.touchinput.radial.layouts.shared.TouchKeypadSurface
import com.swordfish.touchinput.radial.settings.HudControlIds
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.settings.trackHudBounds
import com.swordfish.touchinput.radial.ui.GlassSurface
import com.swordfish.touchinput.radial.ui.GlassSurfaceShape
import gg.padkit.PadKitScope
import gg.padkit.ids.Id
import kotlin.math.PI
import kotlin.math.atan2

private val J2ME_TOP_GAP = 16.dp
private val J2ME_BOTTOM_PADDING = 28.dp
private val J2ME_PRIMARY_SIZE = 148.dp
private val J2ME_BUTTON_SIZE = 48.dp
private val J2ME_KEYPAD_WIDTH = 140.dp
private val J2ME_KEYPAD_HEIGHT = 182.dp

internal const val PHONE_OK_FRACTION = 0.38f
private const val PHONE_RING_INNER_FRACTION = 0.42f
private const val PHONE_RING_ICON_FRACTION = 0.17f
private const val PHONE_RING_ICON_BIAS = 0.86f
private const val PHONE_DIRECTION_THRESHOLD = 0.5f

internal val J2ME_KEYPAD_ROWS =
    listOf(
        listOf(
            "1" to KeyEvent.KEYCODE_1,
            "2" to KeyEvent.KEYCODE_2,
            "3" to KeyEvent.KEYCODE_3,
        ),
        listOf(
            "4" to KeyEvent.KEYCODE_4,
            "5" to KeyEvent.KEYCODE_5,
            "6" to KeyEvent.KEYCODE_6,
        ),
        listOf(
            "7" to KeyEvent.KEYCODE_7,
            "8" to KeyEvent.KEYCODE_8,
            "9" to KeyEvent.KEYCODE_9,
        ),
        listOf(
            "*" to KeyEvent.KEYCODE_STAR,
            "0" to KeyEvent.KEYCODE_0,
            "#" to KeyEvent.KEYCODE_POUND,
        ),
    )

internal val J2ME_ARROW_ROWS =
    listOf(
        listOf(
            ComposeTouchLayouts.VIRTUAL_KEY_J2ME_UP_LEFT,
            KeyEvent.KEYCODE_DPAD_UP,
            ComposeTouchLayouts.VIRTUAL_KEY_J2ME_UP_RIGHT,
        ),
        listOf(
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_BUTTON_B,
            KeyEvent.KEYCODE_DPAD_RIGHT,
        ),
        listOf(
            ComposeTouchLayouts.VIRTUAL_KEY_J2ME_DOWN_LEFT,
            KeyEvent.KEYCODE_DPAD_DOWN,
            ComposeTouchLayouts.VIRTUAL_KEY_J2ME_DOWN_RIGHT,
        ),
    )

@Composable
fun PadKitScope.J2meLeft(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    val isFfEnabled = LocalFastForwardEnabled.current

    ResponsivePadContainer(
        modifier = modifier,
        settings = settings,
        horizontalSide = -1,
        desiredRowWidthDp = 172.dp,
        desiredPrimarySizeDp = J2ME_PRIMARY_SIZE,
        desiredButtonSizeDp = J2ME_BUTTON_SIZE,
        extraBottomPaddingDp = J2ME_BOTTOM_PADDING,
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
                        modifier = Modifier.size(dims.buttonSize).aspectRatio(1f).trackHudBounds(HudControlIds.BTN_SOFT_LEFT),
                        id = Id.Key(KeyEvent.KEYCODE_BUTTON_Y),
                        label = "L",
                    )
                    LemuroidControlButton(
                        modifier = Modifier.size(dims.buttonSize).aspectRatio(1f).trackHudBounds(HudControlIds.BTN_FAST_FORWARD),
                        id = Id.Key(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD),
                        icon = R.drawable.button_fast_forward,
                        active = isFfEnabled,
                    )
                }
            }
            Spacer(modifier = Modifier.height(J2ME_TOP_GAP * dims.normScale))
            PhoneDirectionPad(
                modifier = Modifier.size(dims.primarySize).aspectRatio(1f).trackHudBounds(HudControlIds.LEFT_DPAD),
            )
        }
    }
}

@Composable
fun PadKitScope.J2meCenter(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    val isKeypadVisible = LocalKeypadVisible.current

    ResponsivePadContainer(
        modifier = modifier,
        settings = settings,
        horizontalSide = 0,
        desiredRowWidthDp = 172.dp,
        desiredPrimarySizeDp = J2ME_PRIMARY_SIZE,
        desiredButtonSizeDp = J2ME_BUTTON_SIZE,
        extraBottomPaddingDp = J2ME_BOTTOM_PADDING,
        maxButtonsInRow = 2,
        isCenterFullWidthPortrait = true,
    ) { dims ->
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (isKeypadVisible) {
                J2meKeypadPanel(
                    modifier =
                        Modifier
                            .size(
                                width = J2ME_KEYPAD_WIDTH * dims.normScale,
                                height = J2ME_KEYPAD_HEIGHT * dims.normScale,
                            )
                            .trackHudBounds(HudControlIds.J2ME_KEYPAD),
                )
                Spacer(modifier = Modifier.height(8.dp * dims.normScale))
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp * dims.normScale),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LemuroidControlButton(
                    modifier =
                        Modifier
                            .size(dims.buttonSize)
                            .aspectRatio(1f)
                            .trackHudBounds(HudControlIds.BTN_KEYPAD_TOGGLE),
                    id = Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_J2ME_KEYPAD_TOGGLE),
                    label = "123",
                    active = isKeypadVisible,
                )
                if (!LocalHideScreenshotButton.current) {
                    LemuroidControlButton(
                        modifier =
                            Modifier
                                .size(dims.buttonSize)
                                .aspectRatio(1f)
                                .trackHudBounds(HudControlIds.BTN_SCREENSHOT),
                        id = Id.Key(ComposeTouchLayouts.VIRTUAL_KEY_SCREENSHOT),
                        icon = R.drawable.button_screenshot,
                    )
                }
            }
        }
    }
}

@Composable
fun PadKitScope.J2meRight(
    modifier: Modifier = Modifier,
    settings: TouchControllerSettingsManager.Settings,
) {
    ResponsivePadContainer(
        modifier = modifier,
        settings = settings,
        horizontalSide = 1,
        desiredRowWidthDp = 172.dp,
        desiredPrimarySizeDp = J2ME_PRIMARY_SIZE,
        desiredButtonSizeDp = J2ME_BUTTON_SIZE,
        extraBottomPaddingDp = J2ME_BOTTOM_PADDING,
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
                        modifier = Modifier.size(dims.buttonSize).aspectRatio(1f).trackHudBounds(HudControlIds.BTN_MENU),
                        id = Id.Key(KeyEvent.KEYCODE_BUTTON_MODE),
                        icon = R.drawable.button_menu,
                    )
                    LemuroidControlButton(
                        modifier = Modifier.size(dims.buttonSize).aspectRatio(1f).trackHudBounds(HudControlIds.BTN_SOFT_RIGHT),
                        id = Id.Key(KeyEvent.KEYCODE_BUTTON_A),
                        label = "R",
                    )
                }
            }
            Spacer(modifier = Modifier.height(J2ME_TOP_GAP * dims.normScale))
            Box(
                modifier = Modifier.size(dims.primarySize),
                contentAlignment = Alignment.Center,
            ) {
                LemuroidControlButton(
                    modifier = Modifier.size(dims.buttonSize).aspectRatio(1f).trackHudBounds(HudControlIds.BTN_CLEAR),
                    id = Id.Key(KeyEvent.KEYCODE_BUTTON_X),
                    label = "C",
                )
            }
        }
    }
}

@Composable
fun PadKitScope.J2meKeypadPanel(modifier: Modifier = Modifier) {
    TouchKeypadPanel(
        rows = J2ME_KEYPAD_ROWS,
        modifier = modifier,
    )
}

@Composable
fun PadKitScope.J2meArrowsPanel(modifier: Modifier = Modifier) {
    TouchKeypadSurface(modifier = modifier) { cellSize, gridGap ->
        val gridSize = cellSize * 3 + gridGap * 2
        Row(
            modifier = Modifier.width(gridSize),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            LemuroidControlButton(
                modifier = Modifier.size(cellSize),
                id = Id.Key(KeyEvent.KEYCODE_BUTTON_Y),
                label = "L",
            )
            LemuroidControlButton(
                modifier = Modifier.size(cellSize),
                id = Id.Key(KeyEvent.KEYCODE_BUTTON_A),
                label = "R",
            )
        }
        val touchSize = cellSize + gridGap
        Column(modifier = Modifier.size(gridSize).wrapContentSize(unbounded = true)) {
            J2ME_ARROW_ROWS.forEach { keyCodes ->
                Row {
                    keyCodes.forEach { keyCode ->
                        J2meArrowButton(
                            keyCode = keyCode,
                            touchMargin = gridGap / 2,
                            modifier = Modifier.size(touchSize),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun PadKitScope.J2meArrowButton(
    keyCode: Int,
    touchMargin: Dp,
    modifier: Modifier = Modifier,
) {
    val isOk = keyCode == KeyEvent.KEYCODE_BUTTON_B
    val row = J2ME_ARROW_ROWS.indexOfFirst { keyCode in it }
    val column = J2ME_ARROW_ROWS[row].indexOf(keyCode)
    LemuroidControlButton(
        modifier = modifier,
        id = Id.Key(keyCode),
        label = if (isOk) "OK" else null,
        icon = if (isOk) null else R.drawable.direction_arrow_foreground,
        iconRotationDegrees = atan2(row - 1f, column - 1f) * 180f / PI.toFloat(),
        touchMargin = touchMargin,
    )
}

@Composable
fun PadKitScope.PhoneKeypad(modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        J2ME_KEYPAD_ROWS.forEach { row ->
            Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                row.forEach { (label, keyCode) ->
                    LemuroidControlButton(
                        modifier = Modifier.fillMaxHeight().weight(1f),
                        id = Id.Key(keyCode),
                        label = label,
                        shape = GlassSurfaceShape.RECTANGLE,
                    )
                }
            }
        }
    }
}

@Composable
fun PadKitScope.PhoneDirectionPad(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        LemuroidControlButton(
            modifier = Modifier.fillMaxSize(PHONE_OK_FRACTION).zIndex(1f),
            id = Id.Key(KeyEvent.KEYCODE_BUTTON_B),
            label = "OK",
        )
        LemuroidControlCross(
            modifier = Modifier.fillMaxSize(),
            id = Id.DiscreteDirection(ComposeTouchLayouts.MOTION_SOURCE_DPAD),
            useFlatCross = false,
            foreground = { PhoneDirectionRing(directionState = it) },
        )
    }
}

@Composable
private fun PhoneDirectionRing(directionState: State<Offset>) {
    val theme = LocalLemuroidPadTheme.current
    val direction = directionState.value
    val directionX = if (direction.x.isFinite()) direction.x else 0f
    val directionY = if (direction.y.isFinite()) direction.y else 0f
    val sectors =
        listOf(
            PhoneRingSector(directionX > PHONE_DIRECTION_THRESHOLD, -45f, 1f, 0f, R.drawable.direction_alt_foreground_right),
            PhoneRingSector(directionY < -PHONE_DIRECTION_THRESHOLD, 45f, 0f, 1f, R.drawable.direction_alt_foreground_down),
            PhoneRingSector(directionX < -PHONE_DIRECTION_THRESHOLD, 135f, -1f, 0f, R.drawable.direction_alt_foreground_left),
            PhoneRingSector(directionY > PHONE_DIRECTION_THRESHOLD, 225f, 0f, -1f, R.drawable.direction_alt_foreground_up),
        )
    val pressedFill = theme.foregroundFill(true)

    GlassSurface(
        modifier = Modifier.fillMaxSize().padding(theme.foregroundPadding),
        fillColor = theme.foregroundFill(false),
        fillGradient = theme.foregroundFillGradient(false),
        shadowColor = theme.level3Shadow,
        shadowWidth = theme.level3ShadowWidth,
        borderColor = theme.foregroundBorder(false),
        borderGradient = theme.foregroundBorderGradient(false),
        borderWidth = theme.level3BorderWidth,
        specularTint = theme.foregroundSpecularTint(false),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val outerRadius = size.minDimension / 2f
            val ringWidth = outerRadius * (1f - PHONE_RING_INNER_FRACTION)
            val arcDiameter = outerRadius * 2f - ringWidth
            sectors.filter { it.pressed }.forEach { sector ->
                drawArc(
                    color = pressedFill,
                    startAngle = sector.startAngle,
                    sweepAngle = 90f,
                    useCenter = false,
                    topLeft = Offset((size.width - arcDiameter) / 2f, (size.height - arcDiameter) / 2f),
                    size = Size(arcDiameter, arcDiameter),
                    style = Stroke(width = ringWidth, cap = StrokeCap.Butt),
                )
            }
        }
        sectors.forEach { sector ->
            Icon(
                modifier =
                    Modifier
                        .align(
                            BiasAlignment(
                                sector.horizontal * PHONE_RING_ICON_BIAS,
                                sector.vertical * PHONE_RING_ICON_BIAS,
                            ),
                        )
                        .size(maxWidth * PHONE_RING_ICON_FRACTION),
                painter = painterResource(sector.iconRes),
                contentDescription = "",
                tint = theme.icons(sector.pressed),
            )
        }
    }
}

private data class PhoneRingSector(
    val pressed: Boolean,
    val startAngle: Float,
    val horizontal: Float,
    val vertical: Float,
    val iconRes: Int,
)
