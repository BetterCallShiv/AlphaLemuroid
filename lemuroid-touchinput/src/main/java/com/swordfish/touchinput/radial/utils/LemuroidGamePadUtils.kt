package com.swordfish.touchinput.radial.utils

import android.view.KeyEvent
import androidx.compose.ui.geometry.Offset
import com.swordfish.lemuroid.common.graphics.GraphicsUtils.rotatePoint
import com.swordfish.lemuroid.common.math.computeSizeOfItemsAroundCircumference
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import gg.padkit.anchors.Anchor
import gg.padkit.ids.Id
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toPersistentList
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

fun buildCentral6ButtonsAnchors(
    rotation: Float,
    id0: Int,
    id1: Int,
    id2: Int,
    id3: Int,
): PersistentList<Anchor<Id.Key>> {
    val buttonSize = computeSizeOfItemsAroundCircumference(12)
    val distance = 3f * buttonSize

    val rotationAngle = rotation * TouchControllerSettingsManager.MAX_ROTATION.toDouble()

    val delta = Offset(-tan(Math.toRadians(15.0)).toFloat(), 1f) * distance * 1.25f
    val topLeftLine = Offset(0f, -1f - distance)
    val topRightLine = Offset(sin(Math.toRadians(30.0)).toFloat(), -cos(Math.toRadians(30.0)).toFloat())

    val pointA = rotatePoint(topLeftLine + delta * 1.0f, rotationAngle)
    val pointB = rotatePoint(topLeftLine + delta * 2.0f, rotationAngle)
    val pointC = rotatePoint(topRightLine * (1f + distance) + delta * 1.0f, rotationAngle)
    val pointD = rotatePoint(topRightLine * (1f + distance) + delta * 2.0f, rotationAngle)

    val result =
        persistentListOf(
            Anchor(pointA, persistentSetOf(Id.Key(id0)), buttonSize),
            Anchor(pointB, persistentSetOf(Id.Key(id1)), buttonSize),
            Anchor(pointC, persistentSetOf(Id.Key(id2)), buttonSize),
            Anchor(pointD, persistentSetOf(Id.Key(id3)), buttonSize),
        )

    return result
}

fun n64FaceRotationDegrees(rotation: Float): Float {
    return 90f - rotation * TouchControllerSettingsManager.MAX_ROTATION
}

fun buildSaturn6ButtonsAnchors(
    rotation: Float,
    keyCodes: List<Int>,
): PersistentList<Anchor<Id.Key>> {
    val buttonSize = computeSizeOfItemsAroundCircumference(12) * 0.85f
    val rotationAngle = rotation * TouchControllerSettingsManager.MAX_ROTATION.toDouble()
    val positions =
        listOf(
            Offset(-0.62f, 0.08f),
            Offset(-0.08f, -0.26f),
            Offset(0.46f, -0.60f),
            Offset(-0.54f, 0.84f),
            Offset(0.00f, 0.50f),
            Offset(0.54f, 0.16f),
        )
    return positions.zip(keyCodes) { pos, keyCode ->
        Anchor(rotatePoint(pos, rotationAngle), persistentSetOf(Id.Key(keyCode)), buttonSize)
    }.toPersistentList()
}

internal const val FACE_ANCHOR_UNIT_FRACTION = 0.64f

fun buildGameCubeFaceAnchors(rotation: Float): PersistentList<Anchor<Id.Key>> {
    val rotationAngle = rotation * TouchControllerSettingsManager.MAX_ROTATION.toDouble()

    fun anchor(
        position: Offset,
        keyCode: Int,
        size: Float,
    ) = Anchor(rotatePoint(position, rotationAngle), persistentSetOf(Id.Key(keyCode)), size)

    return persistentListOf(
        anchor(Offset(-0.03f, 0.11f), KeyEvent.KEYCODE_BUTTON_A, 0.48f),
        anchor(Offset(-0.82f, 0.72f), KeyEvent.KEYCODE_BUTTON_B, 0.36f),
        anchor(Offset(0.93f, -0.05f), KeyEvent.KEYCODE_BUTTON_X, 0.36f),
        anchor(Offset(-0.08f, -0.88f), KeyEvent.KEYCODE_BUTTON_Y, 0.36f),
    )
}
