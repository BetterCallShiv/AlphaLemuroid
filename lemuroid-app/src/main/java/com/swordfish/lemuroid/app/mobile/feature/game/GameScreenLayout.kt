package com.swordfish.lemuroid.app.mobile.feature.game

import androidx.constraintlayout.compose.ChainStyle
import androidx.constraintlayout.compose.ConstraintSet
import androidx.constraintlayout.compose.Dimension
import com.swordfish.touchinput.radial.settings.TouchControllerID
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager

object GameScreenLayout {
    const val CONSTRAINTS_LEFT_PAD = "leftPad"
    const val CONSTRAINTS_RIGHT_PAD = "rightPad"
    const val CONSTRAINTS_CENTER_PAD = "centerPad"
    const val CONSTRAINTS_GAME_VIEW = "gameView"
    const val CONSTRAINTS_GAME_CONTAINER = "gameContainer"

    fun defaultViewportFor(
        isLandscape: Boolean,
        allowTouchOverlay: Boolean,
    ): TouchControllerSettingsManager.HudViewportRect {
        return when {
            !isLandscape -> TouchControllerSettingsManager.HudViewportRect(0f, 0f, 1f, 0.55f)
            allowTouchOverlay -> TouchControllerSettingsManager.HudViewportRect(0f, 0f, 1f, 1f)
            else -> TouchControllerSettingsManager.HudViewportRect(0.22f, 0f, 0.56f, 1f)
        }
    }

    private fun hasExtendedSecondaryStick(controllerId: TouchControllerID?): Boolean {
        return controllerId == TouchControllerID.PSX_DUALSHOCK ||
            controllerId == TouchControllerID.N64 ||
            controllerId == TouchControllerID.PSP ||
            controllerId == TouchControllerID.DOS ||
            controllerId == TouchControllerID.NINTENDO_3DS ||
            controllerId == TouchControllerID.DREAMCAST ||
            controllerId == TouchControllerID.SATURN_3D
    }

    fun estimatePadHeightDp(
        scale: Float,
        screenWidthDp: Float,
        isLandscape: Boolean,
        controllerId: TouchControllerID? = null,
    ): Float {
        val dialScale =
            TouchControllerSettingsManager.MIN_SCALE +
                (TouchControllerSettingsManager.MAX_SCALE - TouchControllerSettingsManager.MIN_SCALE) *
                scale.coerceIn(0f, 1f)
        val hasTallSecondary = hasExtendedSecondaryStick(controllerId)
        val radialMultiplier = if (hasTallSecondary) 1.88f else 1.56f
        val portraitWidthMultiplier = if (hasTallSecondary) 1.65f else 1.4f
        val maxRadialDiameterDp = 160f * dialScale * radialMultiplier
        return if (isLandscape) {
            maxRadialDiameterDp
        } else {
            minOf(maxRadialDiameterDp, (screenWidthDp / 2f) * portraitWidthMultiplier)
        }
    }

    fun computeMaxVerticalMargin(
        screenHeightDp: Float,
        padHeightDp: Float,
        isLandscape: Boolean,
        hasCustomViewport: Boolean,
        topInsetDp: Float = 0f,
    ): Float {
        val reservedTopDp =
            if (!isLandscape && !hasCustomViewport) {
                topInsetDp + screenHeightDp * TouchControllerSettingsManager.MIN_VIEWPORT_HEIGHT
            } else {
                topInsetDp
            }
        val availableTravelDp =
            (screenHeightDp - reservedTopDp - padHeightDp)
                .coerceAtLeast(TouchControllerSettingsManager.MAX_MARGINS)
        return (availableTravelDp / TouchControllerSettingsManager.MAX_MARGINS).coerceAtLeast(1f)
    }

    fun buildConstraintSet(
        isLandscape: Boolean,
        allowTouchOverlay: Boolean,
        customViewport: TouchControllerSettingsManager.HudViewportRect? = null,
        includeDefaultPads: Boolean = true,
    ): ConstraintSet {
        val effectiveCustomViewport =
            customViewport ?: if (!includeDefaultPads) {
                defaultViewportFor(isLandscape, allowTouchOverlay)
            } else {
                null
            }

        return ConstraintSet {
            val gameView = createRefFor(CONSTRAINTS_GAME_VIEW)
            val gameContainer = createRefFor(CONSTRAINTS_GAME_CONTAINER)
            val leftPad = createRefFor(CONSTRAINTS_LEFT_PAD)
            val rightPad = createRefFor(CONSTRAINTS_RIGHT_PAD)
            val centerPad = createRefFor(CONSTRAINTS_CENTER_PAD)

            if (includeDefaultPads) {
                constrain(centerPad) {
                    absoluteLeft.linkTo(parent.absoluteLeft)
                    absoluteRight.linkTo(parent.absoluteRight)
                    bottom.linkTo(parent.bottom)
                }
                when {
                    !isLandscape -> {
                        val gamePadChain =
                            createHorizontalChain(leftPad, rightPad, chainStyle = ChainStyle.SpreadInside)
                        constrain(gamePadChain) {
                            absoluteLeft.linkTo(parent.absoluteLeft)
                            absoluteRight.linkTo(parent.absoluteRight)
                        }
                        constrain(rightPad) {
                            width = Dimension.fillToConstraints
                            bottom.linkTo(parent.bottom)
                        }
                        constrain(leftPad) {
                            width = Dimension.fillToConstraints
                            bottom.linkTo(parent.bottom)
                        }
                    }
                    allowTouchOverlay -> {
                        val gamePadChain =
                            createHorizontalChain(leftPad, rightPad, chainStyle = ChainStyle.SpreadInside)
                        constrain(gamePadChain) {
                            absoluteLeft.linkTo(parent.absoluteLeft)
                            absoluteRight.linkTo(parent.absoluteRight)
                        }
                        constrain(rightPad) {
                            verticalBias = 1.0f
                            bottom.linkTo(parent.bottom)
                            top.linkTo(parent.top)
                        }
                        constrain(leftPad) {
                            verticalBias = 1.0f
                            bottom.linkTo(parent.bottom)
                            top.linkTo(parent.top)
                        }
                    }
                    else -> {
                        constrain(leftPad) {
                            absoluteLeft.linkTo(parent.absoluteLeft)
                            top.linkTo(parent.top)
                            bottom.linkTo(parent.bottom)
                            width = Dimension.wrapContent
                        }
                        constrain(rightPad) {
                            absoluteRight.linkTo(parent.absoluteRight)
                            top.linkTo(parent.top)
                            bottom.linkTo(parent.bottom)
                            width = Dimension.wrapContent
                        }
                    }
                }
            }

            if (effectiveCustomViewport != null) {
                val minWidth = TouchControllerSettingsManager.MIN_VIEWPORT_WIDTH
                val minHeight = TouchControllerSettingsManager.MIN_VIEWPORT_HEIGHT
                val left = effectiveCustomViewport.xFraction.coerceIn(0f, 1f - minWidth)
                val top = effectiveCustomViewport.yFraction.coerceIn(0f, 1f - minHeight)
                val right = (left + effectiveCustomViewport.widthFraction).coerceIn(left + minWidth, 1f)
                val bottom = (top + effectiveCustomViewport.heightFraction).coerceIn(top + minHeight, 1f)

                val leftGuideline = createGuidelineFromAbsoluteLeft(left)
                val rightGuideline = createGuidelineFromAbsoluteLeft(right)
                val topGuideline = createGuidelineFromTop(top)
                val bottomGuideline = createGuidelineFromTop(bottom)

                constrain(gameView) {
                    width = Dimension.fillToConstraints
                    height = Dimension.fillToConstraints
                    absoluteLeft.linkTo(leftGuideline)
                    absoluteRight.linkTo(rightGuideline)
                    this.top.linkTo(topGuideline)
                    this.bottom.linkTo(bottomGuideline)
                }
            } else {
                constrain(gameView) {
                    width = Dimension.fillToConstraints
                    height = Dimension.fillToConstraints
                    top.linkTo(parent.top)
                    when {
                        !isLandscape -> {
                            absoluteLeft.linkTo(parent.absoluteLeft)
                            absoluteRight.linkTo(parent.absoluteRight)
                            bottom.linkTo(leftPad.top)
                        }
                        allowTouchOverlay -> {
                            absoluteLeft.linkTo(parent.absoluteLeft)
                            absoluteRight.linkTo(parent.absoluteRight)
                            bottom.linkTo(parent.bottom)
                        }
                        else -> {
                            absoluteLeft.linkTo(leftPad.absoluteRight)
                            absoluteRight.linkTo(rightPad.absoluteLeft)
                            bottom.linkTo(parent.bottom)
                        }
                    }
                }
            }

            constrain(gameContainer) {
                absoluteLeft.linkTo(gameView.absoluteLeft)
                absoluteRight.linkTo(gameView.absoluteRight)
                top.linkTo(gameView.top)
                bottom.linkTo(gameView.bottom)
            }
        }
    }
}
