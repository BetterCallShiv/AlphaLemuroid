package com.swordfish.touchinput.radial.settings

import com.swordfish.touchinput.radial.HudVisualStyle
import com.swordfish.touchinput.radial.layouts.resolveHudControlVisibility
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale
import kotlin.math.roundToInt

const val HUD_LAYOUT_FORMAT_ID = "alphalemuroid_hud_layout"
const val HUD_LAYOUT_FORMAT_VERSION = 2

private val hudTransferExportJson =
    Json {
        prettyPrint = true
        encodeDefaults = true
    }

private val hudTransferImportJson =
    Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

@Serializable
data class HudLayoutExportViewport(
    val xFraction: Float,
    val yFraction: Float,
    val widthFraction: Float,
    val heightFraction: Float,
)

@Serializable
data class HudLayoutExportControl(
    val label: String? = null,
    val xFraction: Float,
    val yFraction: Float,
    val scale: Float = 1.0f,
    val sizeDp: Float? = null,
    val visible: Boolean = true,
    val explicitVisibility: Boolean = false,
    val opacity: Float? = null,
    val toggleMode: Boolean = false,
    val toggleChildIds: List<String>? = null,
)

@Serializable
data class HudLayoutExportComboButton(
    val id: String,
    val memberKeys: List<String>,
    val customLabel: String? = null,
    val holdMode: String = "hold",
    val turboEnabled: Boolean? = null,
    val turboSpeed: Float? = null,
)

@Serializable
data class HudLayoutExportPayload(
    val format: String = HUD_LAYOUT_FORMAT_ID,
    val version: Int = HUD_LAYOUT_FORMAT_VERSION,
    val controllerId: String,
    val orientation: String,
    val screenWidthDp: Int? = null,
    val screenHeightDp: Int? = null,
    val scale: Float = TouchControllerSettingsManager.DEFAULT_SCALE,
    val rotation: Float = TouchControllerSettingsManager.DEFAULT_ROTATION,
    val marginX: Float = TouchControllerSettingsManager.DEFAULT_MARGIN_X,
    val marginY: Float = TouchControllerSettingsManager.DEFAULT_MARGIN_Y,
    val opacity: Float = TouchControllerSettingsManager.DEFAULT_OPACITY,
    val hudStyle: String? = null,
    val ungroupDpad: Boolean = false,
    val ungroupFaceButtons: Boolean = false,
    val ungroupSecondaryDpad: Boolean = false,
    val ungroupKeypad: Boolean = false,
    val viewport: HudLayoutExportViewport? = null,
    val controls: Map<String, HudLayoutExportControl> = emptyMap(),
    val comboButtons: List<HudLayoutExportComboButton> = emptyList(),
)

sealed interface HudLayoutImportError {
    data object EmptyInput : HudLayoutImportError

    data object InvalidJson : HudLayoutImportError

    data object UnsupportedFormat : HudLayoutImportError

    data class UnsupportedVersion(val version: Int) : HudLayoutImportError

    data object EmptyPayload : HudLayoutImportError
}

sealed interface HudLayoutParseResult {
    data class Success(
        val payload: HudLayoutExportPayload,
        val sourceControllerId: TouchControllerID?,
        val sourceOrientation: TouchControllerSettingsManager.Orientation?,
        val controllerMismatch: Boolean,
        val orientationMismatch: Boolean,
        val matchedControlCount: Int,
        val totalTargetCount: Int,
        val missingControlLabels: List<String> = emptyList(),
        val extraControlIds: List<String> = emptyList(),
    ) : HudLayoutParseResult {
        val requiresConfirmation: Boolean
            get() =
                controllerMismatch ||
                    orientationMismatch ||
                    missingControlLabels.isNotEmpty() ||
                    extraControlIds.isNotEmpty()
    }

    data class Error(val error: HudLayoutImportError) : HudLayoutParseResult
}

private fun Float.roundTo4(): Float = if (isFinite()) (this * 10_000f).roundToInt() / 10_000f else 0f

private fun Float.roundTo1(): Float = if (isFinite()) (this * 10f).roundToInt() / 10f else 0f

private fun Float.finiteOr(fallback: Float): Float = if (isFinite()) this else fallback

fun buildHudLayoutExportPayload(
    controllerId: TouchControllerID,
    orientation: TouchControllerSettingsManager.Orientation,
    draft: TouchControllerSettingsManager.Settings,
    baseline: TouchControllerSettingsManager.Settings,
    specs: List<HudControlSpec> = getHudControlSpecs(controllerId, draft),
    screenWidthDp: Int? = null,
    screenHeightDp: Int? = null,
    hideScreenshotGlobally: Boolean = false,
): HudLayoutExportPayload {
    val effectiveViewport =
        (draft.customViewport ?: baseline.customViewport)?.let { vp ->
            HudLayoutExportViewport(
                xFraction = vp.xFraction.roundTo4(),
                yFraction = vp.yFraction.roundTo4(),
                widthFraction = vp.widthFraction.roundTo4(),
                heightFraction = vp.heightFraction.roundTo4(),
            )
        }

    val exportedControls = linkedMapOf<String, HudLayoutExportControl>()
    specs.forEach { spec ->
        val ov = draft.controlOverrides[spec.id] ?: baseline.controlOverrides[spec.id]
        val scale =
            TouchControllerSettingsManager.quantizeCustomControlScale(
                (ov?.scale ?: 1.0f).finiteOr(1.0f),
            )
        val x = (ov?.xFraction ?: spec.defaultXFraction).finiteOr(spec.defaultXFraction).coerceIn(0.04f, 0.96f)
        val y = (ov?.yFraction ?: spec.defaultYFraction).finiteOr(spec.defaultYFraction).coerceIn(0.04f, 0.96f)
        val visible = resolveHudControlVisibility(spec, ov, hideScreenshotGlobally)
        val explicitVisibility = spec.canHide && ov?.explicitVisibility == true
        val controlOpacity =
            ov?.opacity
                ?.takeIf { it.isFinite() }
                ?.let { TouchControllerSettingsManager.quantizeOpacity(it).roundTo4() }

        val validToggleMemberIds = spec.toggleMembers.mapTo(mutableSetOf()) { it.childControlId }
        val exportedToggleChildIds =
            if (validToggleMemberIds.isNotEmpty()) {
                ov?.toggleChildIds
                    ?.filter { it in validToggleMemberIds }
                    ?.sorted()
                    ?.takeIf { it.isNotEmpty() }
            } else {
                null
            }

        exportedControls[spec.id] =
            HudLayoutExportControl(
                label = spec.label,
                xFraction = x.roundTo4(),
                yFraction = y.roundTo4(),
                scale = scale.roundTo1(),
                sizeDp = (spec.baseSizeDp * scale).roundTo1(),
                visible = visible,
                explicitVisibility = explicitVisibility,
                opacity = controlOpacity,
                toggleMode = (spec.toggleKeyCode != null || spec.supportsHoldToLock) && (ov?.toggleMode == true),
                toggleChildIds = exportedToggleChildIds,
            )
    }

    val sanitizedCombos = sanitizeComboButtons(controllerId, draft.comboButtons)
    val exportedCombos =
        sanitizedCombos.map { combo ->
            val isTurbo = combo.isTurboEnabled
            HudLayoutExportComboButton(
                id = combo.id,
                memberKeys = combo.memberKeys.map(::keyCodeToPortableName),
                customLabel = combo.customLabel,
                holdMode =
                    when (combo.effectiveTriggerMode) {
                        TouchControllerSettingsManager.HudComboHoldMode.TOGGLE -> "toggle"
                        else -> "hold"
                    },
                turboEnabled = if (isTurbo) true else null,
                turboSpeed =
                    if (isTurbo) {
                        TouchControllerSettingsManager.quantizeTurboSpeed(combo.turboSpeed)
                    } else {
                        null
                    },
            )
        }

    return HudLayoutExportPayload(
        format = HUD_LAYOUT_FORMAT_ID,
        version = if (exportedCombos.isEmpty()) 1 else HUD_LAYOUT_FORMAT_VERSION,
        controllerId = controllerId.name,
        orientation = orientation.name,
        screenWidthDp = screenWidthDp?.takeIf { it > 0 },
        screenHeightDp = screenHeightDp?.takeIf { it > 0 },
        scale = draft.scale.finiteOr(TouchControllerSettingsManager.DEFAULT_SCALE).roundTo4(),
        rotation = draft.rotation.finiteOr(TouchControllerSettingsManager.DEFAULT_ROTATION).roundTo4(),
        marginX = draft.marginX.finiteOr(TouchControllerSettingsManager.DEFAULT_MARGIN_X).roundTo4(),
        marginY = draft.marginY.finiteOr(TouchControllerSettingsManager.DEFAULT_MARGIN_Y).roundTo4(),
        opacity =
            draft.opacity
                .finiteOr(TouchControllerSettingsManager.DEFAULT_OPACITY)
                .coerceIn(
                    TouchControllerSettingsManager.MIN_OPACITY,
                    TouchControllerSettingsManager.MAX_OPACITY,
                )
                .roundTo4(),
        hudStyle = draft.hudStyle?.name?.lowercase(Locale.ROOT),
        ungroupDpad = draft.ungroupDpad && supportsControlGroup(controllerId, HudControlGroupKind.DPAD),
        ungroupFaceButtons =
            draft.ungroupFaceButtons && supportsControlGroup(controllerId, HudControlGroupKind.FACE_BUTTONS),
        ungroupSecondaryDpad =
            draft.ungroupSecondaryDpad && supportsControlGroup(controllerId, HudControlGroupKind.SECONDARY_DPAD),
        ungroupKeypad = draft.ungroupKeypad && supportsControlGroup(controllerId, HudControlGroupKind.KEYPAD),
        viewport = effectiveViewport,
        controls = exportedControls,
        comboButtons = exportedCombos,
    )
}

fun encodeHudLayoutExportJson(payload: HudLayoutExportPayload): String {
    return hudTransferExportJson.encodeToString(HudLayoutExportPayload.serializer(), payload)
}

fun parseHudLayoutImport(
    rawText: String,
    targetControllerId: TouchControllerID,
    targetOrientation: TouchControllerSettingsManager.Orientation,
    includeRewind: Boolean = true,
    includeQuickState: Boolean = true,
): HudLayoutParseResult {
    val trimmed = rawText.trim()
    if (trimmed.isEmpty()) {
        return HudLayoutParseResult.Error(HudLayoutImportError.EmptyInput)
    }

    val importedPayload =
        runCatching {
            hudTransferImportJson.decodeFromString(HudLayoutExportPayload.serializer(), trimmed)
        }.getOrNull()
            ?: return HudLayoutParseResult.Error(HudLayoutImportError.InvalidJson)

    if (importedPayload.format != HUD_LAYOUT_FORMAT_ID) {
        return HudLayoutParseResult.Error(HudLayoutImportError.UnsupportedFormat)
    }
    if (importedPayload.version < 1 || importedPayload.version > HUD_LAYOUT_FORMAT_VERSION) {
        return HudLayoutParseResult.Error(HudLayoutImportError.UnsupportedVersion(importedPayload.version))
    }
    if (importedPayload.controllerId.isBlank() ||
        (importedPayload.controls.isEmpty() && importedPayload.viewport == null)
    ) {
        return HudLayoutParseResult.Error(HudLayoutImportError.EmptyPayload)
    }

    val sourceControllerId =
        TouchControllerID.entries.firstOrNull {
            it.name == importedPayload.controllerId.trim().uppercase(Locale.US)
        }
    val payload =
        if (sourceControllerId == targetControllerId &&
            HudControlIds.isOldJavaKeypad(targetControllerId, importedPayload.controls)
        ) {
            importedPayload.copy(
                ungroupDpad = false,
                viewport = null,
                controls = importedPayload.controls.filterKeys(HudControlIds::isKeptFromOldJavaKeypad),
            )
        } else {
            importedPayload
        }
    val sourceOrientation =
        TouchControllerSettingsManager.Orientation.entries.firstOrNull {
            it.name == payload.orientation.trim().uppercase(Locale.US)
        }

    val targetGroupSettings = normalizeImportedGroupSettings(payload, targetControllerId)
    val includeFps = payload.controls.containsKey(HudControlIds.FPS_COUNTER)
    val targetSpecs =
        getHudControlSpecs(
            targetControllerId,
            targetGroupSettings,
            includeFpsCounter = includeFps,
            includeRewind = includeRewind,
            includeQuickState = includeQuickState,
        )
    val targetIds = targetSpecs.mapTo(mutableSetOf()) { it.id }
    val matchedControlCount = targetSpecs.count { it.id in payload.controls }
    val missingControlLabels = targetSpecs.filter { it.id !in payload.controls }.map { it.label }
    val extraControlIds =
        payload.controls.keys.filter {
            it !in targetIds &&
                (includeRewind || it != HudControlIds.BTN_REWIND) &&
                (includeQuickState || !HudControlIds.isQuickStateControlId(it))
        }

    return HudLayoutParseResult.Success(
        payload = payload,
        sourceControllerId = sourceControllerId,
        sourceOrientation = sourceOrientation,
        controllerMismatch = sourceControllerId != targetControllerId,
        orientationMismatch = sourceOrientation != targetOrientation,
        matchedControlCount = matchedControlCount,
        totalTargetCount = targetSpecs.size,
        missingControlLabels = missingControlLabels,
        extraControlIds = extraControlIds,
    )
}

fun applyHudLayoutImport(
    payload: HudLayoutExportPayload,
    targetControllerId: TouchControllerID,
    baseline: TouchControllerSettingsManager.Settings,
    psxLeftJoystick: Boolean = false,
    swapThreeDsDpadJoystick: Boolean = false,
): TouchControllerSettingsManager.Settings {
    val groupSettings = normalizeImportedGroupSettings(payload, targetControllerId)

    val safeScale = payload.scale.finiteOr(baseline.scale).coerceIn(0f, 1f)
    val safeRotation = payload.rotation.finiteOr(baseline.rotation).coerceIn(0f, 1f)
    val safeMarginX = payload.marginX.finiteOr(baseline.marginX).coerceIn(0f, 1f)
    val safeMarginY = payload.marginY.finiteOr(baseline.marginY).coerceIn(0f, 10f)
    val safeOpacity =
        payload.opacity.finiteOr(baseline.opacity).coerceIn(
            TouchControllerSettingsManager.MIN_OPACITY,
            TouchControllerSettingsManager.MAX_OPACITY,
        )

    val fallbackVp =
        baseline.customViewport ?: TouchControllerSettingsManager.HudViewportRect(0f, 0f, 1f, 0.55f)
    val safeViewport =
        payload.viewport?.let { vp ->
            val w =
                vp.widthFraction.finiteOr(fallbackVp.widthFraction).coerceIn(
                    TouchControllerSettingsManager.MIN_VIEWPORT_WIDTH,
                    1f,
                )
            val h =
                vp.heightFraction.finiteOr(fallbackVp.heightFraction).coerceIn(
                    TouchControllerSettingsManager.MIN_VIEWPORT_HEIGHT,
                    1f,
                )
            val x = vp.xFraction.finiteOr(fallbackVp.xFraction).coerceIn(0f, (1f - w).coerceAtLeast(0f))
            val y = vp.yFraction.finiteOr(fallbackVp.yFraction).coerceIn(0f, (1f - h).coerceAtLeast(0f))
            TouchControllerSettingsManager.HudViewportRect(
                xFraction = x,
                yFraction = y,
                widthFraction = w,
                heightFraction = h,
            )
        } ?: baseline.customViewport

    val intermediate =
        groupSettings.copy(
            scale = safeScale,
            rotation = safeRotation,
            marginX = safeMarginX,
            marginY = safeMarginY,
            opacity = safeOpacity,
            customHudEnabled = true,
            customViewport = safeViewport,
        )

    val includeFps =
        payload.controls.containsKey(HudControlIds.FPS_COUNTER) ||
            baseline.controlOverrides.containsKey(HudControlIds.FPS_COUNTER)
    val targetSpecs =
        getHudControlSpecs(
            targetControllerId,
            intermediate,
            includeFpsCounter = includeFps,
            psxLeftJoystick = psxLeftJoystick,
            swapThreeDsDpadJoystick = swapThreeDsDpadJoystick,
        )
    val sanitizedOverrides = linkedMapOf<String, TouchControllerSettingsManager.HudControlOverride>()
    targetSpecs.forEach { spec ->
        val importedControl = payload.controls[spec.id]
        val baseControl = baseline.controlOverrides[spec.id]
        val resolved =
            if (importedControl != null) {
                val validToggleMemberIds = spec.toggleMembers.mapTo(mutableSetOf()) { it.childControlId }
                val sanitizedToggleChildIds =
                    if (validToggleMemberIds.isNotEmpty()) {
                        importedControl.toggleChildIds
                            ?.filter { it in validToggleMemberIds }
                            ?.toSet()
                            .orEmpty()
                    } else {
                        emptySet()
                    }
                TouchControllerSettingsManager.HudControlOverride(
                    xFraction = importedControl.xFraction.finiteOr(spec.defaultXFraction).coerceIn(0.04f, 0.96f),
                    yFraction = importedControl.yFraction.finiteOr(spec.defaultYFraction).coerceIn(0.04f, 0.96f),
                    scale =
                        TouchControllerSettingsManager.quantizeCustomControlScale(
                            importedControl.scale.finiteOr(1.0f),
                        ),
                    visible = if (spec.canHide) importedControl.visible else true,
                    explicitVisibility = spec.canHide && importedControl.explicitVisibility,
                    opacity =
                        importedControl.opacity
                            ?.takeIf { it.isFinite() }
                            ?.let(TouchControllerSettingsManager::quantizeOpacity),
                    toggleMode = (spec.toggleKeyCode != null || spec.supportsHoldToLock) && importedControl.toggleMode,
                    toggleChildIds = sanitizedToggleChildIds,
                )
            } else {
                baseControl
                    ?: TouchControllerSettingsManager.HudControlOverride(
                        xFraction = spec.defaultXFraction,
                        yFraction = spec.defaultYFraction,
                        scale = 1.0f,
                        visible = true,
                    )
            }
        sanitizedOverrides[spec.id] = resolved
    }

    return intermediate.copy(controlOverrides = sanitizedOverrides)
}

private fun parseOptionalHudStyle(raw: String?): HudVisualStyle? {
    return when (raw?.trim()?.lowercase(Locale.ROOT)) {
        "default" -> HudVisualStyle.DEFAULT
        "outline" -> HudVisualStyle.OUTLINE
        "glass" -> HudVisualStyle.GLASS
        "flat" -> HudVisualStyle.FLAT
        else -> null
    }
}

private fun parseComboHoldMode(raw: String?): TouchControllerSettingsManager.HudComboHoldMode {
    return when (raw?.trim()?.lowercase(Locale.ROOT)) {
        "toggle" -> TouchControllerSettingsManager.HudComboHoldMode.TOGGLE
        else -> TouchControllerSettingsManager.HudComboHoldMode.HOLD
    }
}

private fun resolveImportedComboButtons(
    payload: HudLayoutExportPayload,
    targetControllerId: TouchControllerID,
): List<TouchControllerSettingsManager.HudComboButtonConfig> {
    if (payload.comboButtons.isEmpty()) return emptyList()
    val rawConfigs =
        payload.comboButtons.map { entry ->
            val isLegacyTurbo = entry.holdMode.trim().equals("turbo", ignoreCase = true)
            val turboEnabled = entry.turboEnabled ?: isLegacyTurbo
            TouchControllerSettingsManager.HudComboButtonConfig(
                id = entry.id.trim().lowercase(Locale.ROOT),
                memberKeys = entry.memberKeys.mapNotNull(::portableNameToKeyCode),
                customLabel = entry.customLabel,
                holdMode = parseComboHoldMode(entry.holdMode),
                turboEnabled = turboEnabled,
                turboSpeed =
                    TouchControllerSettingsManager.quantizeTurboSpeed(
                        entry.turboSpeed ?: TouchControllerSettingsManager.DEFAULT_TURBO_SPEED,
                    ),
            )
        }
    return sanitizeComboButtons(targetControllerId, rawConfigs)
}

private fun normalizeImportedGroupSettings(
    payload: HudLayoutExportPayload,
    targetControllerId: TouchControllerID,
): TouchControllerSettingsManager.Settings {
    return TouchControllerSettingsManager.Settings(
        rotation = payload.rotation.finiteOr(TouchControllerSettingsManager.DEFAULT_ROTATION).coerceIn(0f, 1f),
        hudStyle = parseOptionalHudStyle(payload.hudStyle),
        ungroupDpad = payload.ungroupDpad && supportsControlGroup(targetControllerId, HudControlGroupKind.DPAD),
        ungroupFaceButtons =
            payload.ungroupFaceButtons && supportsControlGroup(targetControllerId, HudControlGroupKind.FACE_BUTTONS),
        ungroupSecondaryDpad =
            payload.ungroupSecondaryDpad &&
                supportsControlGroup(targetControllerId, HudControlGroupKind.SECONDARY_DPAD),
        ungroupKeypad = payload.ungroupKeypad && supportsControlGroup(targetControllerId, HudControlGroupKind.KEYPAD),
        comboButtons = resolveImportedComboButtons(payload, targetControllerId),
        controlOverrides =
            payload.controls
                .filterKeys(HudControlIds::isQuickStateControlId)
                .mapValues { (_, control) ->
                    TouchControllerSettingsManager.HudControlOverride(control.xFraction, control.yFraction)
                },
    )
}
