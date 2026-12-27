package com.swordfish.touchinput.radial.settings

import androidx.compose.ui.unit.dp
import com.swordfish.touchinput.radial.layouts.J2ME_ARROW_ROWS
import com.swordfish.touchinput.radial.layouts.J2ME_KEYPAD_ROWS
import com.swordfish.touchinput.radial.layouts.PHONE_OK_FRACTION
import com.swordfish.touchinput.radial.layouts.resolveHudBaseSizeDp
import com.swordfish.touchinput.radial.layouts.resolveHudControlBounds
import com.swordfish.touchinput.radial.layouts.shared.touchKeypadGrid
import kotlin.math.abs

enum class HudControlGroupKind {
    DPAD,
    FACE_BUTTONS,
    SECONDARY_DPAD,
    KEYPAD,
}

internal data class HudChildPlacement(
    val offsetXDp: Float,
    val offsetYDp: Float,
    val sizeDp: Float,
)

private const val PHONE_ARROW_OFFSET = 0.345f
private const val SPLIT_SCALE_TOLERANCE = 0.05f
private const val SPLIT_POSITION_TOLERANCE = 0.002f

fun isJavaController(controllerId: TouchControllerID): Boolean =
    controllerId == TouchControllerID.J2ME_PHONE || controllerId == TouchControllerID.J2ME_KEYPAD

fun supportsControlGroup(
    controllerId: TouchControllerID,
    kind: HudControlGroupKind,
): Boolean =
    when (kind) {
        HudControlGroupKind.DPAD ->
            controllerId != TouchControllerID.VECTREX &&
                controllerId != TouchControllerID.ATARI5200_ANALOG
        HudControlGroupKind.FACE_BUTTONS ->
            controllerId != TouchControllerID.ATARI2600 &&
                controllerId != TouchControllerID.VB &&
                controllerId != TouchControllerID.J2ME_PHONE &&
                controllerId != TouchControllerID.J2ME_KEYPAD
        HudControlGroupKind.SECONDARY_DPAD ->
            controllerId == TouchControllerID.VB || controllerId == TouchControllerID.N64
        HudControlGroupKind.KEYPAD -> isJavaController(controllerId)
    }

fun groupedControlIdFor(
    controllerId: TouchControllerID,
    kind: HudControlGroupKind,
): String? {
    if (!supportsControlGroup(controllerId, kind)) return null
    return when (kind) {
        HudControlGroupKind.DPAD ->
            if (controllerId == TouchControllerID.J2ME_KEYPAD) HudControlIds.J2ME_ARROWS else HudControlIds.LEFT_DPAD
        HudControlGroupKind.FACE_BUTTONS -> HudControlIds.RIGHT_FACE
        HudControlGroupKind.SECONDARY_DPAD ->
            when (controllerId) {
                TouchControllerID.VB -> HudControlIds.RIGHT_DPAD
                TouchControllerID.N64 -> HudControlIds.RIGHT_C_PAD
                else -> null
            }
        HudControlGroupKind.KEYPAD ->
            if (controllerId == TouchControllerID.J2ME_KEYPAD) HudControlIds.J2ME_KEYPAD else HudControlIds.PHONE_KEYPAD
    }
}

fun controlGroupForId(
    controlId: String,
    controllerId: TouchControllerID,
): HudControlGroupKind? =
    when {
        isJavaController(controllerId) ->
            HudControlGroupKind.entries.firstOrNull { kind ->
                val childIds = javaGroupChildIds(controllerId, kind)
                supportsControlGroup(controllerId, kind) &&
                    (controlId == groupedControlIdFor(controllerId, kind) || controlId in childIds)
            }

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
        HudControlGroupKind.KEYPAD -> settings.ungroupKeypad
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
        HudControlGroupKind.KEYPAD -> settings.copy(ungroupKeypad = ungrouped)
    }

internal fun javaGroupChildPlacements(
    controllerId: TouchControllerID,
    kind: HudControlGroupKind,
    widthDp: Float,
    heightDp: Float,
): Map<String, HudChildPlacement> {
    if (controllerId == TouchControllerID.J2ME_PHONE && kind == HudControlGroupKind.DPAD) {
        val offset = widthDp * PHONE_ARROW_OFFSET
        val size = widthDp * PHONE_ARROW_FRACTION
        return mapOf(
            HudControlIds.DPAD_UP to HudChildPlacement(0f, -offset, size),
            HudControlIds.DPAD_DOWN to HudChildPlacement(0f, offset, size),
            HudControlIds.DPAD_LEFT to HudChildPlacement(-offset, 0f, size),
            HudControlIds.DPAD_RIGHT to HudChildPlacement(offset, 0f, size),
            HudControlIds.BTN_OK to HudChildPlacement(0f, 0f, widthDp * PHONE_OK_FRACTION),
        )
    }
    if (controllerId == TouchControllerID.J2ME_PHONE) {
        return keypadKeyPlacements(stepXDp = widthDp / 3f, stepYDp = heightDp / 4f, sizeDp = widthDp / 3f)
    }
    val grid = touchKeypadGrid(widthDp.dp, heightDp.dp)
    val cell = grid.cellSize.value
    val step = cell + grid.gridGap.value
    if (kind == HudControlGroupKind.KEYPAD) {
        return keypadKeyPlacements(stepXDp = step, stepYDp = step, sizeDp = cell)
    }
    return buildMap {
        put(HudControlIds.BTN_SOFT_LEFT, HudChildPlacement(-step, -1.5f * step, cell))
        put(HudControlIds.BTN_SOFT_RIGHT, HudChildPlacement(step, -1.5f * step, cell))
        J2ME_ARROW_ROWS.forEachIndexed { row, keyCodes ->
            keyCodes.forEachIndexed { column, keyCode ->
                put(
                    HudControlIds.arrowKeyId(keyCode),
                    HudChildPlacement((column - 1f) * step, (row - 0.5f) * step, step),
                )
            }
        }
    }
}

private fun keypadKeyPlacements(
    stepXDp: Float,
    stepYDp: Float,
    sizeDp: Float,
): Map<String, HudChildPlacement> =
    buildMap {
        J2ME_KEYPAD_ROWS.forEachIndexed { row, keys ->
            keys.forEachIndexed { column, (_, keyCode) ->
                put(
                    HudControlIds.phoneKeyId(keyCode),
                    HudChildPlacement((column - 1f) * stepXDp, (row - 1.5f) * stepYDp, sizeDp),
                )
            }
        }
    }

private fun javaGroupChildIds(
    controllerId: TouchControllerID,
    kind: HudControlGroupKind,
): Set<String> = javaGroupChildPlacements(controllerId, kind, widthDp = 100f, heightDp = 100f).keys

fun splitChildOverrides(
    settings: TouchControllerSettingsManager.Settings,
    controllerId: TouchControllerID,
    kind: HudControlGroupKind,
    groupOverride: TouchControllerSettingsManager.HudControlOverride?,
    canvasWidthPx: Float,
    canvasHeightPx: Float,
    densityScale: Float,
): Map<String, TouchControllerSettingsManager.HudControlOverride> {
    if (!isJavaController(controllerId) || !supportsControlGroup(controllerId, kind)) return emptyMap()
    val groupId = groupedControlIdFor(controllerId, kind)
    val groupSpec =
        getHudControlSpecs(controllerId, setGroupUngrouped(settings, kind, false))
            .firstOrNull { it.id == groupId }
            ?: return emptyMap()
    val safeW = canvasWidthPx.coerceAtLeast(1f)
    val safeH = canvasHeightPx.coerceAtLeast(1f)
    val safeDensity = densityScale.coerceAtLeast(1f)
    val bounds =
        resolveHudControlBounds(
            spec = groupSpec,
            override = groupOverride,
            canvasWidthPx = safeW,
            canvasHeightPx = safeH,
            densityScale = safeDensity,
        )
    val placements =
        javaGroupChildPlacements(controllerId, kind, bounds.widthPx / safeDensity, bounds.heightPx / safeDensity)
    val toggledIds = groupOverride?.toggleChildIds.orEmpty()

    return getHudControlSpecs(controllerId, setGroupUngrouped(settings, kind, true))
        .mapNotNull { spec -> placements[spec.id]?.let { spec to it } }
        .associate { (spec, placement) ->
            val baseSizeDp = resolveHudBaseSizeDp(spec, safeW, safeH, safeDensity)
            val exactScale = placement.sizeDp / baseSizeDp
            val scale =
                (if (abs(exactScale - bounds.scale) < SPLIT_SCALE_TOLERANCE) bounds.scale else exactScale)
                    .coerceIn(
                        TouchControllerSettingsManager.MIN_CUSTOM_CONTROL_SCALE,
                        TouchControllerSettingsManager.MAX_CUSTOM_CONTROL_SCALE,
                    )
            val halfWidthPx = (baseSizeDp * scale * spec.widthAspect * safeDensity / 2f).coerceAtMost(safeW / 2f)
            val halfHeightPx = (baseSizeDp * scale * spec.heightAspect * safeDensity / 2f).coerceAtMost(safeH / 2f)
            val centerX = bounds.centerXFraction * safeW + placement.offsetXDp * safeDensity
            val centerY = bounds.centerYFraction * safeH + placement.offsetYDp * safeDensity
            spec.id to
                TouchControllerSettingsManager.HudControlOverride(
                    xFraction = centerX.coerceIn(halfWidthPx, safeW - halfWidthPx) / safeW,
                    yFraction = centerY.coerceIn(halfHeightPx, safeH - halfHeightPx) / safeH,
                    scale = scale,
                    visible = bounds.visible,
                    opacity = bounds.opacityOverride,
                    toggleMode = spec.toggleKeyCode != null && spec.id in toggledIds,
                )
        }
}

private fun toggleJavaControlGroup(
    draft: TouchControllerSettingsManager.Settings,
    baseline: TouchControllerSettingsManager.Settings,
    controllerId: TouchControllerID,
    kind: HudControlGroupKind,
    ungrouped: Boolean,
    canvasWidthPx: Float,
    canvasHeightPx: Float,
    densityScale: Float,
): TouchControllerSettingsManager.Settings {
    val groupId = groupedControlIdFor(controllerId, kind) ?: return draft
    val childrenOf = { group: TouchControllerSettingsManager.HudControlOverride? ->
        splitChildOverrides(draft, controllerId, kind, group, canvasWidthPx, canvasHeightPx, densityScale)
    }
    val overrides = draft.controlOverrides.toMutableMap()

    if (ungrouped) {
        childrenOf(overrides[groupId] ?: baseline.controlOverrides[groupId]).forEach { (id, child) ->
            overrides[id] = overrides[id]?.copy(toggleMode = child.toggleMode) ?: child
        }
    } else {
        val children = overrides.filterKeys { it in javaGroupChildIds(controllerId, kind) }
        val group =
            overrides[groupId]
                ?: groupOverrideFromChildren(children, childrenOf(baseline.controlOverrides[groupId]))
                ?: baseline.controlOverrides[groupId]
        if (group != null) {
            overrides[groupId] =
                group.copy(
                    toggleMode = false,
                    toggleChildIds = children.filterValues { it.toggleMode }.keys - HudControlIds.diagonalChildIds,
                )
            val untouched = childrenOf(group)
            if (children.all { (id, child) -> isSamePlace(child, untouched[id]) }) {
                overrides.keys.removeAll(children.keys)
            }
        }
    }
    return setGroupUngrouped(draft, kind, ungrouped).copy(controlOverrides = overrides)
}

private fun groupOverrideFromChildren(
    children: Map<String, TouchControllerSettingsManager.HudControlOverride>,
    standard: Map<String, TouchControllerSettingsManager.HudControlOverride>,
): TouchControllerSettingsManager.HudControlOverride? {
    val pairs = children.mapNotNull { (id, child) -> standard[id]?.let { child to it } }
    if (pairs.isEmpty()) return null
    val used = pairs.filter { (child, _) -> child.visible }.ifEmpty { pairs }
    val centerX = standard.values.map { it.xFraction }.let { (it.min() + it.max()) / 2f }
    val centerY = standard.values.map { it.yFraction }.let { (it.min() + it.max()) / 2f }
    val movedX = median(used.map { (child, base) -> child.xFraction - base.xFraction })
    val movedY = median(used.map { (child, base) -> child.yFraction - base.yFraction })
    val scale = median(used.map { (child, _) -> child.scale })
    return TouchControllerSettingsManager.HudControlOverride(
        xFraction = (centerX + movedX).coerceIn(0.04f, 0.96f),
        yFraction = (centerY + movedY).coerceIn(0.04f, 0.96f),
        scale = TouchControllerSettingsManager.quantizeCustomControlScale(scale),
        visible = pairs.any { (child, _) -> child.visible },
        opacity =
            used.mapNotNull { (child, _) -> child.opacity }
                .takeIf { it.isNotEmpty() }
                ?.let { TouchControllerSettingsManager.quantizeOpacity(median(it)) },
    )
}

private fun median(values: List<Float>): Float = values.sorted()[values.size / 2]

private fun isSamePlace(
    first: TouchControllerSettingsManager.HudControlOverride,
    second: TouchControllerSettingsManager.HudControlOverride?,
): Boolean =
    second != null &&
        abs(first.xFraction - second.xFraction) < SPLIT_POSITION_TOLERANCE &&
        abs(first.yFraction - second.yFraction) < SPLIT_POSITION_TOLERANCE &&
        abs(first.scale - second.scale) < SPLIT_POSITION_TOLERANCE &&
        first.visible == second.visible &&
        first.opacity == second.opacity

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
    if (isJavaController(controllerId)) {
        return toggleJavaControlGroup(
            draft = draft,
            baseline = baseline,
            controllerId = controllerId,
            kind = kind,
            ungrouped = ungrouped,
            canvasWidthPx = canvasWidthPx,
            canvasHeightPx = canvasHeightPx,
            densityScale = densityScale,
        )
    }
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
