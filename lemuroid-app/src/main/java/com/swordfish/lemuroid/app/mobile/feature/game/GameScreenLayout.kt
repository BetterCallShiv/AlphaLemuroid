package com.swordfish.lemuroid.app.mobile.feature.game

import androidx.compose.ui.geometry.Rect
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

    fun fitRectToAspectRatio(
        availableRect: Rect,
        gameAspectRatio: Float?,
        viewportAlignment: String = "center",
    ): Rect {
        if (gameAspectRatio == null || !gameAspectRatio.isFinite() || gameAspectRatio <= 0f) {
            return availableRect
        }
        if (availableRect.width <= 1f || availableRect.height <= 1f) {
            return availableRect
        }
        val availableAspect = availableRect.width / availableRect.height
        val fittedW: Float
        val fittedH: Float
        val left: Float
        val top: Float
        if (gameAspectRatio > availableAspect) {
            fittedW = availableRect.width
            fittedH = (availableRect.width / gameAspectRatio).coerceIn(1f, availableRect.height)
            left = availableRect.left
            top =
                when (viewportAlignment) {
                    "top" -> availableRect.top
                    "bottom" -> availableRect.bottom - fittedH
                    else -> availableRect.top + (availableRect.height - fittedH) / 2f
                }
        } else {
            fittedH = availableRect.height
            fittedW = (availableRect.height * gameAspectRatio).coerceIn(1f, availableRect.width)
            left = availableRect.left + (availableRect.width - fittedW) / 2f
            top = availableRect.top
        }
        return Rect(left, top, left + fittedW, top + fittedH)
    }

    private fun fitNormalizedRectToAspectRatio(
        availableRect: Rect,
        gameAspectRatio: Float?,
        screenAspectRatio: Float,
        viewportAlignment: String,
    ): Rect {
        if (gameAspectRatio == null ||
            !gameAspectRatio.isFinite() ||
            gameAspectRatio <= 0f ||
            !screenAspectRatio.isFinite() ||
            screenAspectRatio <= 0f
        ) {
            return availableRect
        }
        val normalizedAspect = (gameAspectRatio / screenAspectRatio).coerceAtLeast(0.05f)
        val availW = availableRect.width.coerceAtLeast(0.01f)
        val availH = availableRect.height.coerceAtLeast(0.01f)
        val availNormAspect = availW / availH
        val fittedW: Float
        val fittedH: Float
        val left: Float
        val top: Float
        if (normalizedAspect > availNormAspect) {
            fittedW = availW
            fittedH = (availW / normalizedAspect).coerceIn(TouchControllerSettingsManager.MIN_VIEWPORT_HEIGHT, availH)
            left = availableRect.left
            top =
                when (viewportAlignment) {
                    "top" -> availableRect.top
                    "bottom" -> availableRect.bottom - fittedH
                    else -> availableRect.top + (availH - fittedH) / 2f
                }
        } else {
            fittedH = availH
            fittedW = (availH * normalizedAspect).coerceIn(TouchControllerSettingsManager.MIN_VIEWPORT_WIDTH, availW)
            left = availableRect.left + (availW - fittedW) / 2f
            top = availableRect.top
        }
        return Rect(left, top, left + fittedW, top + fittedH)
    }

    fun defaultViewportFor(
        isLandscape: Boolean,
        allowTouchOverlay: Boolean,
        gameAspectRatio: Float? = null,
        screenAspectRatio: Float = if (isLandscape) 16f / 9f else 9f / 16f,
        viewportAlignment: String = "center",
        topInsetFraction: Float = 0f,
        bottomInsetFraction: Float = 0f,
        leftInsetFraction: Float = 0f,
        rightInsetFraction: Float = 0f,
    ): TouchControllerSettingsManager.HudViewportRect {
        val safeTop = topInsetFraction.coerceIn(0f, 0.25f)
        val safeBottom = bottomInsetFraction.coerceIn(0f, 0.25f)
        val safeLeft = leftInsetFraction.coerceIn(0f, 0.25f)
        val safeRight = rightInsetFraction.coerceIn(0f, 0.25f)
        val rightBound = (1f - safeRight).coerceAtLeast(safeLeft + 0.20f)
        val bottomBound = (1f - safeBottom).coerceAtLeast(safeTop + 0.20f)
        val availableNorm =
            when {
                !isLandscape -> {
                    val portraitBottom = minOf(0.62f, bottomBound).coerceAtLeast(safeTop + 0.20f)
                    Rect(safeLeft, safeTop, rightBound, portraitBottom)
                }
                allowTouchOverlay -> Rect(safeLeft, safeTop, rightBound, bottomBound)
                else -> {
                    val leftBound = maxOf(0.22f, safeLeft)
                    val horizRightBound = minOf(0.78f, rightBound).coerceAtLeast(leftBound + 0.20f)
                    Rect(leftBound, safeTop, horizRightBound, bottomBound)
                }
            }
        val fitted =
            fitNormalizedRectToAspectRatio(
                availableRect = availableNorm,
                gameAspectRatio = gameAspectRatio,
                screenAspectRatio = screenAspectRatio,
                viewportAlignment = viewportAlignment,
            )
        return TouchControllerSettingsManager.HudViewportRect(
            xFraction = fitted.left,
            yFraction = fitted.top,
            widthFraction = fitted.width,
            heightFraction = fitted.height,
        )
    }

    private fun hasExtendedSecondaryStick(controllerId: TouchControllerID?): Boolean {
        return controllerId == TouchControllerID.PSX_DUALSHOCK ||
            controllerId == TouchControllerID.PS2 ||
            controllerId == TouchControllerID.N64 ||
            controllerId == TouchControllerID.PSP ||
            controllerId == TouchControllerID.PSVITA ||
            controllerId == TouchControllerID.DOS ||
            controllerId == TouchControllerID.NINTENDO_3DS ||
            controllerId == TouchControllerID.DREAMCAST ||
            controllerId == TouchControllerID.SATURN_3D ||
            controllerId == TouchControllerID.GAMECUBE ||
            controllerId == TouchControllerID.WII_NUNCHUK ||
            controllerId == TouchControllerID.WII_CLASSIC ||
            controllerId == TouchControllerID.WII_CLASSIC_PRO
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
        hasVisibleTouchControls: Boolean = true,
        gameAspectRatio: Float? = null,
        screenAspectRatio: Float = if (isLandscape) 16f / 9f else 9f / 16f,
        viewportAlignment: String = "center",
        topInsetFraction: Float = 0f,
        bottomInsetFraction: Float = 0f,
        leftInsetFraction: Float = 0f,
        rightInsetFraction: Float = 0f,
    ): ConstraintSet {
        val effectiveCustomViewport =
            when {
                !hasVisibleTouchControls -> null
                customViewport != null -> customViewport
                !includeDefaultPads ->
                    defaultViewportFor(
                        isLandscape = isLandscape,
                        allowTouchOverlay = allowTouchOverlay,
                        gameAspectRatio = gameAspectRatio,
                        screenAspectRatio = screenAspectRatio,
                        viewportAlignment = viewportAlignment,
                        topInsetFraction = topInsetFraction,
                        bottomInsetFraction = bottomInsetFraction,
                        leftInsetFraction = leftInsetFraction,
                        rightInsetFraction = rightInsetFraction,
                    )
                else -> null
            }

        return ConstraintSet {
            val gameView = createRefFor(CONSTRAINTS_GAME_VIEW)
            val gameContainer = createRefFor(CONSTRAINTS_GAME_CONTAINER)
            val leftPad = createRefFor(CONSTRAINTS_LEFT_PAD)
            val rightPad = createRefFor(CONSTRAINTS_RIGHT_PAD)
            val centerPad = createRefFor(CONSTRAINTS_CENTER_PAD)

            if (includeDefaultPads && hasVisibleTouchControls) {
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
                val safeTop = topInsetFraction.coerceIn(0f, 0.25f)
                val safeBottom = (1f - bottomInsetFraction.coerceIn(0f, 0.25f)).coerceAtLeast(safeTop + 0.20f)
                val safeLeft = leftInsetFraction.coerceIn(0f, 0.25f)
                val safeRight = (1f - rightInsetFraction.coerceIn(0f, 0.25f)).coerceAtLeast(safeLeft + 0.20f)
                val usesFullWidth = !hasVisibleTouchControls || !isLandscape || allowTouchOverlay
                val topCutoutGuideline = if (safeTop > 0f) createGuidelineFromTop(safeTop) else null
                val bottomCutoutGuideline = if (safeBottom < 1f) createGuidelineFromTop(safeBottom) else null
                val leftCutoutGuideline =
                    if (usesFullWidth && safeLeft > 0f) createGuidelineFromAbsoluteLeft(safeLeft) else null
                val rightCutoutGuideline =
                    if (usesFullWidth && safeRight < 1f) createGuidelineFromAbsoluteLeft(safeRight) else null

                constrain(gameView) {
                    width = Dimension.fillToConstraints
                    height = Dimension.fillToConstraints
                    top.linkTo(topCutoutGuideline ?: parent.top)
                    when {
                        !hasVisibleTouchControls -> {
                            absoluteLeft.linkTo(leftCutoutGuideline ?: parent.absoluteLeft)
                            absoluteRight.linkTo(rightCutoutGuideline ?: parent.absoluteRight)
                            bottom.linkTo(bottomCutoutGuideline ?: parent.bottom)
                        }
                        !isLandscape -> {
                            absoluteLeft.linkTo(leftCutoutGuideline ?: parent.absoluteLeft)
                            absoluteRight.linkTo(rightCutoutGuideline ?: parent.absoluteRight)
                            bottom.linkTo(leftPad.top)
                        }
                        allowTouchOverlay -> {
                            absoluteLeft.linkTo(leftCutoutGuideline ?: parent.absoluteLeft)
                            absoluteRight.linkTo(rightCutoutGuideline ?: parent.absoluteRight)
                            bottom.linkTo(bottomCutoutGuideline ?: parent.bottom)
                        }
                        else -> {
                            absoluteLeft.linkTo(leftPad.absoluteRight)
                            absoluteRight.linkTo(rightPad.absoluteLeft)
                            bottom.linkTo(bottomCutoutGuideline ?: parent.bottom)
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
