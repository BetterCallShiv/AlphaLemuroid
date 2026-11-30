package com.swordfish.touchinput.radial.layouts.shared

data class VirtualDirectionUpdate(
    val motionSource: Int,
    val xAxis: Float,
    val yAxis: Float,
)

class VirtualDirectionPadTracker {
    private var arcadeUp = false
    private var arcadeDown = false
    private var arcadeLeft = false
    private var arcadeRight = false

    private var rightPadUp = false
    private var rightPadDown = false
    private var rightPadLeft = false
    private var rightPadRight = false

    fun onKeyEvent(
        keyCode: Int,
        pressed: Boolean,
    ): VirtualDirectionUpdate? {
        return when (keyCode) {
            ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_UP -> {
                arcadeUp = pressed
                arcadeUpdate()
            }
            ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_DOWN -> {
                arcadeDown = pressed
                arcadeUpdate()
            }
            ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_LEFT -> {
                arcadeLeft = pressed
                arcadeUpdate()
            }
            ComposeTouchLayouts.VIRTUAL_KEY_ARCADE_DPAD_RIGHT -> {
                arcadeRight = pressed
                arcadeUpdate()
            }
            ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_UP -> {
                rightPadUp = pressed
                rightPadUpdate()
            }
            ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_DOWN -> {
                rightPadDown = pressed
                rightPadUpdate()
            }
            ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_LEFT -> {
                rightPadLeft = pressed
                rightPadUpdate()
            }
            ComposeTouchLayouts.VIRTUAL_KEY_RIGHT_DPAD_RIGHT -> {
                rightPadRight = pressed
                rightPadUpdate()
            }
            else -> null
        }
    }

    fun resetAll(): List<VirtualDirectionUpdate> {
        val updates = mutableListOf<VirtualDirectionUpdate>()
        if (arcadeUp || arcadeDown || arcadeLeft || arcadeRight) {
            arcadeUp = false
            arcadeDown = false
            arcadeLeft = false
            arcadeRight = false
            updates += arcadeUpdate()
        }
        if (rightPadUp || rightPadDown || rightPadLeft || rightPadRight) {
            rightPadUp = false
            rightPadDown = false
            rightPadLeft = false
            rightPadRight = false
            updates += rightPadUpdate()
        }
        return updates
    }

    private fun arcadeUpdate(): VirtualDirectionUpdate =
        computeDirectionUpdate(
            motionSource = ComposeTouchLayouts.MOTION_SOURCE_DPAD_AND_LEFT_STICK,
            up = arcadeUp,
            down = arcadeDown,
            left = arcadeLeft,
            right = arcadeRight,
        )

    private fun rightPadUpdate(): VirtualDirectionUpdate =
        computeDirectionUpdate(
            motionSource = ComposeTouchLayouts.MOTION_SOURCE_RIGHT_DPAD,
            up = rightPadUp,
            down = rightPadDown,
            left = rightPadLeft,
            right = rightPadRight,
        )

    private fun computeDirectionUpdate(
        motionSource: Int,
        up: Boolean,
        down: Boolean,
        left: Boolean,
        right: Boolean,
    ): VirtualDirectionUpdate {
        val xAxis = (if (right) 1f else 0f) - (if (left) 1f else 0f)
        val yAxis = (if (down) 1f else 0f) - (if (up) 1f else 0f)
        return VirtualDirectionUpdate(
            motionSource = motionSource,
            xAxis = xAxis,
            yAxis = yAxis,
        )
    }
}
