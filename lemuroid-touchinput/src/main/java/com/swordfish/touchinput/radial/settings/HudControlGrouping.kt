package com.swordfish.touchinput.radial.settings

import com.swordfish.touchinput.radial.layouts.resolveHudControlBounds

enum class HudControlGroupKind {
    DPAD,
    FACE_BUTTONS,
    SECONDARY_DPAD,
}

fun supportsControlGroup(
    controllerId: TouchControllerID,
    kind: HudControlGroupKind,
): Boolean =
    when (kind) {
        HudControlGroupKind.DPAD ->
            controllerId != TouchControllerID.VECTREX &&
                controllerId != TouchControllerID.ATARI5200_ANALOG &&
                controllerId != TouchControllerID.J2ME_PHONE
        HudControlGroupKind.FACE_BUTTONS ->
            controllerId != TouchControllerID.ATARI2600 &&
                controllerId != TouchControllerID.VB &&
                controllerId != TouchControllerID.J2ME_PHONE &&
                controllerId != TouchControllerID.J2ME_KEYPAD
        HudControlGroupKind.SECONDARY_DPAD ->
            controllerId == TouchControllerID.VB || controllerId == TouchControllerID.N64
    }

fun groupedControlIdFor(
    controllerId: TouchControllerID,
    kind: HudControlGroupKind,
): String? {
    if (!supportsControlGroup(controllerId, kind)) return null
    return when (kind) {
        HudControlGroupKind.DPAD -> HudControlIds.LEFT_DPAD
        HudControlGroupKind.FACE_BUTTONS -> HudControlIds.RIGHT_FACE
        HudControlGroupKind.SECONDARY_DPAD ->
            when (controllerId) {
                TouchControllerID.VB -> HudControlIds.RIGHT_DPAD
                TouchControllerID.N64 -> HudControlIds.RIGHT_C_PAD
                else -> null
            }
    }
}

fun controlGroupForId(
    controlId: String,
    controllerId: TouchControllerID,
): HudControlGroupKind? =
    when {
        (controlId == HudControlIds.LEFT_DPAD || controlId in HudControlIds.dpadChildIds) &&
            supportsControlGroup(controllerId, HudControlGroupKind.DPAD) -> HudControlGroupKind.DPAD

        (controlId == HudControlIds.RIGHT_FACE || HudControlIds.isFaceChildId(controlId)) &&
            supportsControlGroup(controllerId, HudControlGroupKind.FACE_BUTTONS) -> HudControlGroupKind.FACE_BUTTONS

        (
            controlId == HudControlIds.RIGHT_DPAD ||
                controlId == HudControlIds.RIGHT_C_PAD ||
                controlId in HudControlIds.secondaryDpadChildIds
        ) &&
            supportsControlGroup(
                controllerId,
                HudControlGroupKind.SECONDARY_DPAD,
            ) -> HudControlGroupKind.SECONDARY_DPAD

        else -> null
    }

fun isGroupUngrouped(
    settings: TouchControllerSettingsManager.Settings,
    kind: HudControlGroupKind,
): Boolean =
    when (kind) {
        HudControlGroupKind.DPAD -> settings.ungroupDpad
        HudControlGroupKind.FACE_BUTTONS -> settings.ungroupFaceButtons
        HudControlGroupKind.SECONDARY_DPAD -> settings.ungroupSecondaryDpad
    }

fun setGroupUngrouped(
    settings: TouchControllerSettingsManager.Settings,
    kind: HudControlGroupKind,
    ungrouped: Boolean,
): TouchControllerSettingsManager.Settings =
    when (kind) {
        HudControlGroupKind.DPAD -> settings.copy(ungroupDpad = ungrouped)
        HudControlGroupKind.FACE_BUTTONS -> settings.copy(ungroupFaceButtons = ungrouped)
        HudControlGroupKind.SECONDARY_DPAD -> settings.copy(ungroupSecondaryDpad = ungrouped)
    }

fun toggleHudControlGroup(
    draft: TouchControllerSettingsManager.Settings,
    baseline: TouchControllerSettingsManager.Settings,
    controllerId: TouchControllerID,
    kind: HudControlGroupKind,
    ungrouped: Boolean,
    canvasWidthPx: Float,
    canvasHeightPx: Float,
    densityScale: Float,
    psxLeftJoystick: Boolean = false,
    swapThreeDsDpadJoystick: Boolean = false,
): TouchControllerSettingsManager.Settings {
    if (!supportsControlGroup(controllerId, kind)) return draft
    val groupId = groupedControlIdFor(controllerId, kind) ?: return draft
    val toggleGroupId =
        if (controllerId == TouchControllerID.NINTENDO_3DS && kind == HudControlGroupKind.DPAD && swapThreeDsDpadJoystick) {
            HudControlIds.LEFT_ANALOG
        } else {
            groupId
        }

    val safeW = canvasWidthPx.coerceAtLeast(1f)
    val safeH = canvasHeightPx.coerceAtLeast(1f)
    val safeDensity = densityScale.coerceAtLeast(1f)

    val updatedOverrides = draft.controlOverrides.toMutableMap()

    if (ungrouped) {
        val groupedSpecs =
            getHudControlSpecs(
                controllerId,
                setGroupUngrouped(draft, kind, false),
                psxLeftJoystick = psxLeftJoystick,
                swapThreeDsDpadJoystick = swapThreeDsDpadJoystick,
            )
        val groupSpec = groupedSpecs.firstOrNull { it.id == groupId } ?: return draft
        val groupOverride = draft.controlOverrides[groupId] ?: baseline.controlOverrides[groupId]
        val isPsxJoystickDpad =
            controllerId == TouchControllerID.PSX && kind == HudControlGroupKind.DPAD && psxLeftJoystick
        val toggleGroupSpec = groupedSpecs.firstOrNull { it.id == toggleGroupId }
        val toggleGroupOverride = draft.controlOverrides[toggleGroupId] ?: baseline.controlOverrides[toggleGroupId]
        val hasToggleMembers = toggleGroupSpec?.toggleMembers?.isNotEmpty() == true
        val parentToggleChildIds =
            if (hasToggleMembers || isPsxJoystickDpad) {
                toggleGroupOverride?.toggleChildIds.orEmpty()
            } else {
                emptySet()
            }
        val groupBounds =
            resolveHudControlBounds(
                spec = groupSpec,
                override = groupOverride,
                canvasWidthPx = safeW,
                canvasHeightPx = safeH,
                densityScale = safeDensity,
            )

        val ungroupedSpecs =
            getHudControlSpecs(
                controllerId,
                setGroupUngrouped(draft, kind, true),
                psxLeftJoystick = psxLeftJoystick,
                swapThreeDsDpadJoystick = swapThreeDsDpadJoystick,
            )
        val unitOffsets = getGroupChildUnitOffsets(controllerId, kind, draft.rotation).toMap()

        val halfGroupPx = groupBounds.sizePx / 2f
        val groupCenterXPx = groupBounds.centerXFraction * safeW
        val groupCenterYPx = groupBounds.centerYFraction * safeH

        ungroupedSpecs
            .filter { controlGroupForId(it.id, controllerId) == kind }
            .forEach { childSpec ->
                val existingChild = updatedOverrides[childSpec.id]
                if (existingChild != null) {
                    if (hasToggleMembers && !isPsxJoystickDpad) {
                        updatedOverrides[childSpec.id] =
                            existingChild.copy(toggleMode = childSpec.id in parentToggleChildIds)
                    }
                } else {
                    val (ux, uy) = unitOffsets[childSpec.id] ?: (0f to 0f)
                    val childScale =
                        groupBounds.scale.coerceIn(
                            TouchControllerSettingsManager.MIN_CUSTOM_CONTROL_SCALE,
                            TouchControllerSettingsManager.MAX_CUSTOM_CONTROL_SCALE,
                        )
                    val childHalfPx = (childSpec.baseSizeDp * childScale * safeDensity) / 2f
                    val minX = childHalfPx.coerceAtMost(safeW / 2f)
                    val maxX = (safeW - minX).coerceAtLeast(minX)
                    val minY = childHalfPx.coerceAtMost(safeH / 2f)
                    val maxY = (safeH - minY).coerceAtLeast(minY)

                    val rawX = groupCenterXPx + ux * halfGroupPx
                    val rawY = groupCenterYPx + uy * halfGroupPx
                    updatedOverrides[childSpec.id] =
                        TouchControllerSettingsManager.HudControlOverride(
                            xFraction = (rawX.coerceIn(minX, maxX) / safeW),
                            yFraction = (rawY.coerceIn(minY, maxY) / safeH),
                            scale = childScale,
                            visible = groupBounds.visible,
                            opacity = groupBounds.opacityOverride,
                            toggleMode = childSpec.id in parentToggleChildIds,
                        )
                }
            }
    } else {
        val childIds =
            getGroupChildUnitOffsets(controllerId, kind, draft.rotation)
                .map { it.first }
                .toSet()
        val isPsxJoystickDpad =
            controllerId == TouchControllerID.PSX && kind == HudControlGroupKind.DPAD && psxLeftJoystick
        val toggleGroupSpec =
            getHudControlSpecs(
                controllerId,
                setGroupUngrouped(draft, kind, false),
                psxLeftJoystick = psxLeftJoystick,
                swapThreeDsDpadJoystick = swapThreeDsDpadJoystick,
            ).firstOrNull { it.id == toggleGroupId }
        val supportsGroupMembers = toggleGroupSpec?.toggleMembers?.isNotEmpty() == true
        val shouldSyncToggleChildren =
            supportsGroupMembers || (isPsxJoystickDpad && childIds.any { it in updatedOverrides })
        val syncedToggleChildIds =
            if (shouldSyncToggleChildren) {
                childIds.filter { updatedOverrides[it]?.toggleMode == true }.toSet()
            } else {
                emptySet()
            }
        val existingGroup = updatedOverrides[groupId]
        if (existingGroup != null) {
            updatedOverrides[groupId] =
                if (shouldSyncToggleChildren && toggleGroupId == groupId) {
                    existingGroup.copy(toggleChildIds = syncedToggleChildIds)
                } else {
                    existingGroup
                }
        } else {
            val baseGroup = baseline.controlOverrides[groupId]
            if (baseGroup != null) {
                updatedOverrides[groupId] =
                    if (shouldSyncToggleChildren && toggleGroupId == groupId) {
                        baseGroup.copy(toggleChildIds = syncedToggleChildIds)
                    } else {
                        baseGroup
                    }
            } else {
                val childOverrides = updatedOverrides.filterKeys { it in childIds }.values
                if (childOverrides.isNotEmpty()) {
                    val visibleChildren = childOverrides.filter { it.visible }.ifEmpty { childOverrides }
                    val avgX = visibleChildren.map { it.xFraction }.average().toFloat()
                    val avgY = visibleChildren.map { it.yFraction }.average().toFloat()
                    val avgScale =
                        visibleChildren.map { it.scale }.average().toFloat().coerceIn(
                            TouchControllerSettingsManager.MIN_CUSTOM_CONTROL_SCALE,
                            TouchControllerSettingsManager.MAX_CUSTOM_CONTROL_SCALE,
                        )
                    val overriddenOpacities = visibleChildren.mapNotNull { it.opacity }
                    val avgOpacity =
                        if (overriddenOpacities.isNotEmpty()) {
                            TouchControllerSettingsManager.quantizeOpacity(
                                overriddenOpacities.average().toFloat(),
                            )
                        } else {
                            null
                        }
                    updatedOverrides[groupId] =
                        TouchControllerSettingsManager.HudControlOverride(
                            xFraction = avgX.coerceIn(0.04f, 0.96f),
                            yFraction = avgY.coerceIn(0.04f, 0.96f),
                            scale = avgScale,
                            visible = childOverrides.any { it.visible },
                            opacity = avgOpacity,
                            toggleChildIds = if (toggleGroupId == groupId && shouldSyncToggleChildren) syncedToggleChildIds else emptySet(),
                        )
                }
            }
        }
        if (supportsGroupMembers && toggleGroupId != groupId) {
            val existingToggleGroup = updatedOverrides[toggleGroupId] ?: baseline.controlOverrides[toggleGroupId]
            updatedOverrides[toggleGroupId] =
                if (existingToggleGroup != null) {
                    existingToggleGroup.copy(toggleChildIds = syncedToggleChildIds)
                } else {
                    TouchControllerSettingsManager.HudControlOverride(
                        xFraction = toggleGroupSpec.defaultXFraction,
                        yFraction = toggleGroupSpec.defaultYFraction,
                        scale = 1.0f,
                        visible = true,
                        toggleChildIds = syncedToggleChildIds,
                    )
                }
        }
    }

    return setGroupUngrouped(draft, kind, ungrouped).copy(controlOverrides = updatedOverrides)
}
