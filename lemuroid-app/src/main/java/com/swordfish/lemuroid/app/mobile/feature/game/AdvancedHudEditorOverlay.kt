package com.swordfish.lemuroid.app.mobile.feature.game

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Grid4x4
import androidx.compose.material.icons.filled.GridOff
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RotateLeft
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toComposeRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.ViewCompat
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.HudVisualStyle
import com.swordfish.touchinput.radial.layouts.findFreeHudPosition
import com.swordfish.touchinput.radial.layouts.resolveHudControlBounds
import com.swordfish.touchinput.radial.layouts.resolveHudControlVisibility
import com.swordfish.touchinput.radial.layouts.resolveSpecAspect
import com.swordfish.touchinput.radial.layouts.shared.ComposeTouchLayouts
import com.swordfish.touchinput.radial.settings.HudBindableButton
import com.swordfish.touchinput.radial.settings.HudBindableCategory
import com.swordfish.touchinput.radial.settings.HudControlGroupKind
import com.swordfish.touchinput.radial.settings.HudControlIds
import com.swordfish.touchinput.radial.settings.HudControlSpec
import com.swordfish.touchinput.radial.settings.HudLayoutImportError
import com.swordfish.touchinput.radial.settings.HudLayoutParseResult
import com.swordfish.touchinput.radial.settings.MAX_COMBO_CUSTOM_LABEL_LENGTH
import com.swordfish.touchinput.radial.settings.MAX_COMBO_MEMBER_KEYS
import com.swordfish.touchinput.radial.settings.MIN_COMBO_MEMBER_KEYS
import com.swordfish.touchinput.radial.settings.TouchControllerID
import com.swordfish.touchinput.radial.settings.TouchControllerSettingsManager
import com.swordfish.touchinput.radial.settings.applyHudLayoutImport
import com.swordfish.touchinput.radial.settings.buildHudLayoutExportPayload
import com.swordfish.touchinput.radial.settings.controlGroupForId
import com.swordfish.touchinput.radial.settings.defaultComboSpawnPosition
import com.swordfish.touchinput.radial.settings.encodeHudLayoutExportJson
import com.swordfish.touchinput.radial.settings.formatComboAutoLabel
import com.swordfish.touchinput.radial.settings.getBindableButtonsForController
import com.swordfish.touchinput.radial.settings.getHudControlSpecs
import com.swordfish.touchinput.radial.settings.groupedControlIdFor
import com.swordfish.touchinput.radial.settings.isGroupUngrouped
import com.swordfish.touchinput.radial.settings.isJavaController
import com.swordfish.touchinput.radial.settings.minMemberKeysForCombo
import com.swordfish.touchinput.radial.settings.nextAvailableComboId
import com.swordfish.touchinput.radial.settings.parseHudLayoutImport
import com.swordfish.touchinput.radial.settings.sanitizeComboLabel
import com.swordfish.touchinput.radial.settings.splitChildOverrides
import com.swordfish.touchinput.radial.settings.supportsControlGroup
import com.swordfish.touchinput.radial.settings.toggleHudControlGroup
import com.swordfish.touchinput.radial.settings.turboRateHz
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round
import kotlin.math.roundToInt
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.R as AppR

private const val HUD_GRID_STEP_DP = 20f
private val HUD_CHIP_ROW_FADE = 20.dp

private sealed interface HudSelection {
    data class Control(val spec: HudControlSpec) : HudSelection

    data object GameScreen : HudSelection
}

private sealed interface HudComboEditorTarget {
    data object Create : HudComboEditorTarget

    data class Edit(val config: TouchControllerSettingsManager.HudComboButtonConfig) : HudComboEditorTarget
}

private sealed interface HudDragTarget {
    data class Control(val spec: HudControlSpec) : HudDragTarget

    data object GameScreenMove : HudDragTarget

    data object GameScreenResize : HudDragTarget

    fun toSelection(): HudSelection =
        when (this) {
            is Control -> HudSelection.Control(spec)
            GameScreenMove, GameScreenResize -> HudSelection.GameScreen
        }
}

fun buildBaselineCustomSettings(
    baseSettings: TouchControllerSettingsManager.Settings,
    controllerId: TouchControllerID,
    measuredControlBounds: Map<String, Rect>,
    fullScreenRect: Rect?,
    viewportRect: Rect?,
    density: Density,
    isLandscape: Boolean = false,
    allowTouchOverlay: Boolean = true,
    gameAspectRatio: Float? = null,
    viewportAlignment: String = "center",
    topInsetFraction: Float = 0f,
    bottomInsetFraction: Float = 0f,
    leftInsetFraction: Float = 0f,
    rightInsetFraction: Float = 0f,
    includeFpsCounter: Boolean = false,
    beanShoulderButtons: Boolean = false,
    hudStyle: HudVisualStyle = HudVisualStyle.DEFAULT,
): TouchControllerSettingsManager.Settings {
    val specs = getHudControlSpecs(controllerId, baseSettings, includeFpsCounter = includeFpsCounter)
    val orientation =
        if (isLandscape) {
            TouchControllerSettingsManager.Orientation.LANDSCAPE
        } else {
            TouchControllerSettingsManager.Orientation.PORTRAIT
        }
    val builtInPreset = TouchControllerSettingsManager.defaultPresetFor(controllerId, orientation)
    val safeFull = fullScreenRect?.takeIf { it.width > 1f && it.height > 1f }
    val screenAspect =
        if (safeFull != null) {
            safeFull.width / safeFull.height
        } else if (isLandscape) {
            16f / 9f
        } else {
            9f / 16f
        }

    val fallbackViewport =
        builtInPreset?.customViewport
            ?: GameScreenLayout.defaultViewportFor(
                isLandscape = isLandscape,
                allowTouchOverlay = allowTouchOverlay,
                gameAspectRatio = gameAspectRatio,
                screenAspectRatio = screenAspect,
                viewportAlignment = viewportAlignment,
                topInsetFraction = topInsetFraction,
                bottomInsetFraction = bottomInsetFraction,
                leftInsetFraction = leftInsetFraction,
                rightInsetFraction = rightInsetFraction,
            )

    val initialViewport =
        if (safeFull != null && viewportRect != null && viewportRect.width > 1f && viewportRect.height > 1f) {
            val w = (viewportRect.width / safeFull.width).coerceIn(TouchControllerSettingsManager.MIN_VIEWPORT_WIDTH, 1f)
            val h = (viewportRect.height / safeFull.height).coerceIn(TouchControllerSettingsManager.MIN_VIEWPORT_HEIGHT, 1f)
            val x = ((viewportRect.left - safeFull.left) / safeFull.width).coerceIn(0f, 1f - w)
            val y = ((viewportRect.top - safeFull.top) / safeFull.height).coerceIn(0f, 1f - h)
            TouchControllerSettingsManager.HudViewportRect(x, y, w, h)
        } else {
            fallbackViewport
        }

    val initialOverrides =
        specs.associate { spec ->
            val measured = measuredControlBounds[spec.id]
            val override =
                if (safeFull != null && measured != null && measured.width > 1f && measured.height > 1f) {
                    val (effectiveWidthAspect, _) = resolveSpecAspect(spec, beanShoulderButtons, hudStyle)
                    val measuredWidthDp = measured.width / density.density
                    val baseWidthDp = (spec.baseSizeDp * effectiveWidthAspect).coerceAtLeast(1f)
                    val scale =
                        TouchControllerSettingsManager.quantizeCustomControlScale(
                            measuredWidthDp / baseWidthDp,
                        )
                    TouchControllerSettingsManager.HudControlOverride(
                        xFraction = ((measured.center.x - safeFull.left) / safeFull.width).coerceIn(0.04f, 0.96f),
                        yFraction = ((measured.center.y - safeFull.top) / safeFull.height).coerceIn(0.04f, 0.96f),
                        scale = scale,
                        visible = true,
                    )
                } else {
                    builtInPreset?.controlOverrides?.get(spec.id)
                        ?: TouchControllerSettingsManager.HudControlOverride(
                            xFraction = spec.defaultXFraction,
                            yFraction = spec.defaultYFraction,
                            scale = 1.0f,
                            visible = true,
                        )
                }
            spec.id to override
        }

    return baseSettings.copy(
        customHudEnabled = true,
        customViewport = initialViewport,
        controlOverrides = initialOverrides,
    )
}

fun mergeMissingHudOverrides(
    current: TouchControllerSettingsManager.Settings,
    baseline: TouchControllerSettingsManager.Settings,
): TouchControllerSettingsManager.Settings {
    val mergedControls =
        baseline.controlOverrides.toMutableMap().apply {
            current.controlOverrides.forEach { (id, ov) ->
                put(id, ov)
            }
        }
    return current.copy(
        customHudEnabled = true,
        customViewport = current.customViewport,
        controlOverrides = mergedControls,
    )
}

private const val HUD_VALUE_EPSILON = 1e-4f

private fun Float.approxEquals(other: Float): Boolean = abs(this - other) <= HUD_VALUE_EPSILON

private fun Float?.approxEqualsNullable(other: Float?): Boolean =
    when {
        this == null && other == null -> true
        this != null && other != null -> this.approxEquals(other)
        else -> false
    }

internal fun areHudViewportRectsEqual(
    first: TouchControllerSettingsManager.HudViewportRect?,
    second: TouchControllerSettingsManager.HudViewportRect?,
): Boolean {
    if (first == null && second == null) return true
    if (first == null || second == null) return false
    return first.xFraction.approxEquals(second.xFraction) &&
        first.yFraction.approxEquals(second.yFraction) &&
        first.widthFraction.approxEquals(second.widthFraction) &&
        first.heightFraction.approxEquals(second.heightFraction)
}

internal fun areHudControlOverridesEqual(
    first: Map<String, TouchControllerSettingsManager.HudControlOverride>,
    second: Map<String, TouchControllerSettingsManager.HudControlOverride>,
): Boolean {
    if (first.keys != second.keys) return false
    return first.all { (id, firstOverride) ->
        val secondOverride = second[id] ?: return@all false
        firstOverride.xFraction.approxEquals(secondOverride.xFraction) &&
            firstOverride.yFraction.approxEquals(secondOverride.yFraction) &&
            firstOverride.scale.approxEquals(secondOverride.scale) &&
            firstOverride.visible == secondOverride.visible &&
            firstOverride.explicitVisibility == secondOverride.explicitVisibility &&
            firstOverride.opacity.approxEqualsNullable(secondOverride.opacity) &&
            firstOverride.toggleMode == secondOverride.toggleMode &&
            firstOverride.toggleChildIds == secondOverride.toggleChildIds
    }
}

fun buildInitialEditorDraft(
    current: TouchControllerSettingsManager.Settings,
    baseline: TouchControllerSettingsManager.Settings,
): TouchControllerSettingsManager.Settings {
    return if (current.customHudEnabled) {
        mergeMissingHudOverrides(current, baseline)
    } else {
        baseline.copy(customViewport = current.customViewport)
    }
}

fun finalizeHudEditorSettings(
    draft: TouchControllerSettingsManager.Settings,
    baseline: TouchControllerSettingsManager.Settings,
    initialSettings: TouchControllerSettingsManager.Settings,
    controllerId: TouchControllerID? = null,
    includeFpsCounter: Boolean = false,
    psxLeftJoystick: Boolean = false,
    swapThreeDsDpadJoystick: Boolean = false,
): TouchControllerSettingsManager.Settings {
    val anyUngrouped = HudControlGroupKind.entries.any { isGroupUngrouped(draft, it) }
    val hasComboButtons = draft.comboButtons.isNotEmpty()
    val activeIds =
        controllerId?.let { id ->
            getHudControlSpecs(
                id,
                draft,
                includeFpsCounter = includeFpsCounter,
                psxLeftJoystick = psxLeftJoystick,
                swapThreeDsDpadJoystick = swapThreeDsDpadJoystick,
            ).map { it.id }.toSet()
        }
    val draftOverridesForCheck =
        if (activeIds != null) draft.controlOverrides.filterKeys { it in activeIds } else draft.controlOverrides
    val baselineOverridesForCheck =
        if (activeIds != null) baseline.controlOverrides.filterKeys { it in activeIds } else baseline.controlOverrides
    val buttonsCustomized =
        initialSettings.customHudEnabled ||
            anyUngrouped ||
            hasComboButtons ||
            !areHudControlOverridesEqual(draftOverridesForCheck, baselineOverridesForCheck)

    val resolvedViewport =
        when {
            draft.customViewport == null -> null
            initialSettings.customViewport == null &&
                areHudViewportRectsEqual(draft.customViewport, baseline.customViewport) -> null
            else -> draft.customViewport
        }

    return if (buttonsCustomized) {
        draft.copy(
            customHudEnabled = true,
            customViewport = resolvedViewport,
        )
    } else {
        draft.copy(
            customHudEnabled = false,
            customViewport = resolvedViewport,
            controlOverrides = emptyMap(),
            comboButtons = emptyList(),
        )
    }
}

@Composable
fun AdvancedHudEditorOverlay(
    controllerId: TouchControllerID,
    isLandscape: Boolean,
    screenWidthDp: Int,
    screenHeightDp: Int,
    gameAspectRatio: Float? = null,
    draft: TouchControllerSettingsManager.Settings,
    baseline: TouchControllerSettingsManager.Settings,
    showHiddenInEditor: Boolean,
    includeFpsCounter: Boolean = false,
    includeRewind: Boolean = true,
    includeQuickState: Boolean = true,
    hideScreenshotGlobally: Boolean = false,
    beanShoulderButtons: Boolean = false,
    psxLeftJoystick: Boolean = false,
    swapThreeDsDpadJoystick: Boolean = false,
    hudStyle: HudVisualStyle = HudVisualStyle.DEFAULT,
    onToggleShowHidden: () -> Unit,
    onDraftChange: (TouchControllerSettingsManager.Settings) -> Unit,
    onResetAll: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    BackHandler { onCancel() }

    val activeOrientation =
        if (isLandscape) {
            TouchControllerSettingsManager.Orientation.LANDSCAPE
        } else {
            TouchControllerSettingsManager.Orientation.PORTRAIT
        }

    val specs =
        remember(
            controllerId,
            draft.rotation,
            draft.ungroupDpad,
            draft.ungroupFaceButtons,
            draft.ungroupSecondaryDpad,
            draft.ungroupKeypad,
            draft.comboButtons,
            HudControlIds.addedQuickStateIds(draft),
            includeFpsCounter,
            includeRewind,
            includeQuickState,
            psxLeftJoystick,
            swapThreeDsDpadJoystick,
        ) {
            getHudControlSpecs(
                controllerId,
                draft,
                includeFpsCounter = includeFpsCounter,
                includeRewind = includeRewind,
                includeQuickState = includeQuickState,
                psxLeftJoystick = psxLeftJoystick,
                swapThreeDsDpadJoystick = swapThreeDsDpadJoystick,
            )
        }
    val context = LocalContext.current
    val sharedPrefs = remember(context) { SharedPreferencesHelper.getSharedPreferences(context) }
    val showGridKey = stringResource(AppR.string.pref_key_hud_editor_show_grid)
    val snapToGridKey = stringResource(AppR.string.pref_key_hud_editor_snap_to_grid)

    var showGrid by remember { mutableStateOf(sharedPrefs.getBoolean(showGridKey, false)) }
    var snapToGrid by remember { mutableStateOf(sharedPrefs.getBoolean(snapToGridKey, false)) }
    var lockGameScreenAspect by remember { mutableStateOf(true) }

    var selection by remember { mutableStateOf<HudSelection?>(null) }
    var dockOverride by remember(selection) { mutableStateOf<Boolean?>(null) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var pendingMismatchImport by remember { mutableStateOf<HudLayoutParseResult.Success?>(null) }
    var comboEditorTarget by remember { mutableStateOf<HudComboEditorTarget?>(null) }
    var activeDragControlCenterPx by remember { mutableStateOf<Offset?>(null) }

    val latestDraft by rememberUpdatedState(draft)
    val latestBaseline by rememberUpdatedState(baseline)
    val latestSpecs by rememberUpdatedState(specs)
    val latestShowHidden by rememberUpdatedState(showHiddenInEditor)
    val latestHideScreenshotGlobally by rememberUpdatedState(hideScreenshotGlobally)
    val latestBeanShoulderButtons by rememberUpdatedState(beanShoulderButtons)
    val latestHudStyle by rememberUpdatedState(hudStyle)
    val latestSnapToGrid by rememberUpdatedState(snapToGrid)
    val latestGameAspectRatio by rememberUpdatedState(gameAspectRatio)
    val latestLockGameScreenAspect by rememberUpdatedState(lockGameScreenAspect)
    val latestOnDraftChange by rememberUpdatedState(onDraftChange)
    val density = LocalDensity.current
    val view = LocalView.current
    val gridAccentColor = MaterialTheme.colorScheme.primary

    val activeSelection =
        when (val current = selection) {
            is HudSelection.Control -> {
                specs.firstOrNull { it.id == current.spec.id }?.let { HudSelection.Control(it) }
            }
            is HudSelection.GameScreen -> HudSelection.GameScreen
            null -> null
        }
    val selectedControlSpec = (activeSelection as? HudSelection.Control)?.spec
    val selectedCenterY =
        when (activeSelection) {
            is HudSelection.Control -> {
                val ov = draft.controlOverrides[activeSelection.spec.id]
                ov?.yFraction ?: activeSelection.spec.defaultYFraction
            }
            is HudSelection.GameScreen -> {
                val vp = draft.customViewport ?: baseline.customViewport
                if (vp != null) vp.yFraction + vp.heightFraction / 2f else 0.3f
            }
            null -> 0.5f
        }
    val autoDockAtTop =
        when (activeSelection) {
            null -> {
                val vp = draft.customViewport ?: baseline.customViewport
                (vp?.heightFraction ?: 0.55f) > 0.72f
            }
            else -> selectedCenterY > 0.52f
        }
    val dockInspectorAtTop = dockOverride ?: autoDockAtTop

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.22f))
                    .pointerInput(widthPx, heightPx, density.density) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val target =
                                hitTestHudTarget(
                                    position = down.position,
                                    specs = latestSpecs,
                                    draft = latestDraft,
                                    baseline = latestBaseline,
                                    showHiddenInEditor = latestShowHidden,
                                    hideScreenshotGlobally = latestHideScreenshotGlobally,
                                    beanShoulderButtons = latestBeanShoulderButtons,
                                    hudStyle = latestHudStyle,
                                    canvasWidthPx = widthPx,
                                    canvasHeightPx = heightPx,
                                    densityScale = density.density,
                                )
                            if (target == null) {
                                val up = waitForUpOrCancellation()
                                if (up != null) {
                                    selection = null
                                }
                                return@awaitEachGesture
                            }

                            down.consume()
                            selection = target.toSelection()

                            var rawAnchor =
                                initRawDragAnchor(
                                    target = target,
                                    draft = latestDraft,
                                    baseline = latestBaseline,
                                    beanShoulderButtons = latestBeanShoulderButtons,
                                    hudStyle = latestHudStyle,
                                    canvasWidthPx = widthPx,
                                    canvasHeightPx = heightPx,
                                    densityScale = density.density,
                                )

                            try {
                                var dragStarted = false
                                val dragChange =
                                    awaitTouchSlopOrCancellation(down.id) { change, over ->
                                        change.consume()
                                        dragStarted = true
                                        rawAnchor =
                                            clampRawDragAnchor(
                                                target = target,
                                                raw = rawAnchor + over,
                                                draft = latestDraft,
                                                baseline = latestBaseline,
                                                beanShoulderButtons = latestBeanShoulderButtons,
                                                hudStyle = latestHudStyle,
                                                canvasWidthPx = widthPx,
                                                canvasHeightPx = heightPx,
                                                densityScale = density.density,
                                            )
                                        val controlCenter =
                                            applyHudDragAtRawPosition(
                                                target = target,
                                                rawAnchor = rawAnchor,
                                                snapToGrid = latestSnapToGrid,
                                                gameAspectRatio = latestGameAspectRatio,
                                                lockGameScreenAspect = latestLockGameScreenAspect,
                                                draft = latestDraft,
                                                baseline = latestBaseline,
                                                beanShoulderButtons = latestBeanShoulderButtons,
                                                hudStyle = latestHudStyle,
                                                canvasWidthPx = widthPx,
                                                canvasHeightPx = heightPx,
                                                densityScale = density.density,
                                                onDraftChange = latestOnDraftChange,
                                            )
                                        activeDragControlCenterPx = controlCenter
                                    }
                                if (dragChange != null || dragStarted) {
                                    val trackId = (dragChange ?: down).id
                                    drag(trackId) { change ->
                                        val delta = change.positionChange()
                                        if (delta != Offset.Zero) {
                                            change.consume()
                                            rawAnchor =
                                                clampRawDragAnchor(
                                                    target = target,
                                                    raw = rawAnchor + delta,
                                                    draft = latestDraft,
                                                    baseline = latestBaseline,
                                                    beanShoulderButtons = latestBeanShoulderButtons,
                                                    hudStyle = latestHudStyle,
                                                    canvasWidthPx = widthPx,
                                                    canvasHeightPx = heightPx,
                                                    densityScale = density.density,
                                                )
                                            val controlCenter =
                                                applyHudDragAtRawPosition(
                                                    target = target,
                                                    rawAnchor = rawAnchor,
                                                    snapToGrid = latestSnapToGrid,
                                                    gameAspectRatio = latestGameAspectRatio,
                                                    lockGameScreenAspect = latestLockGameScreenAspect,
                                                    draft = latestDraft,
                                                    baseline = latestBaseline,
                                                    beanShoulderButtons = latestBeanShoulderButtons,
                                                    hudStyle = latestHudStyle,
                                                    canvasWidthPx = widthPx,
                                                    canvasHeightPx = heightPx,
                                                    densityScale = density.density,
                                                    onDraftChange = latestOnDraftChange,
                                                )
                                            activeDragControlCenterPx = controlCenter
                                        }
                                    }
                                }
                            } finally {
                                activeDragControlCenterPx = null
                            }
                        }
                    },
        )

        val draggingCenter = activeDragControlCenterPx
        if (showGrid || (snapToGrid && draggingCenter != null)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val centerX = size.width / 2f
                val centerY = size.height / 2f
                val stepPx = HUD_GRID_STEP_DP * density.density

                if (showGrid && stepPx > 1f) {
                    val minorColor = Color.White.copy(alpha = 0.14f)
                    val majorColor = Color.White.copy(alpha = 0.28f)
                    val axisColor = gridAccentColor.copy(alpha = 0.58f)
                    val minorStroke = 0.8.dp.toPx()
                    val majorStroke = 1.1.dp.toPx()
                    val axisStroke = 1.6.dp.toPx()

                    var k = 1
                    while (centerX - k * stepPx >= 0f || centerX + k * stepPx <= size.width) {
                        val isMajor = (k % 2 == 0)
                        val color = if (isMajor) majorColor else minorColor
                        val stroke = if (isMajor) majorStroke else minorStroke
                        val leftX = centerX - k * stepPx
                        val rightX = centerX + k * stepPx
                        if (leftX >= 0f) {
                            drawLine(color = color, start = Offset(leftX, 0f), end = Offset(leftX, size.height), strokeWidth = stroke)
                        }
                        if (rightX <= size.width) {
                            drawLine(color = color, start = Offset(rightX, 0f), end = Offset(rightX, size.height), strokeWidth = stroke)
                        }
                        k++
                    }

                    k = 1
                    while (centerY - k * stepPx >= 0f || centerY + k * stepPx <= size.height) {
                        val isMajor = (k % 2 == 0)
                        val color = if (isMajor) majorColor else minorColor
                        val stroke = if (isMajor) majorStroke else minorStroke
                        val topY = centerY - k * stepPx
                        val bottomY = centerY + k * stepPx
                        if (topY >= 0f) {
                            drawLine(color = color, start = Offset(0f, topY), end = Offset(size.width, topY), strokeWidth = stroke)
                        }
                        if (bottomY <= size.height) {
                            drawLine(color = color, start = Offset(0f, bottomY), end = Offset(size.width, bottomY), strokeWidth = stroke)
                        }
                        k++
                    }

                    drawLine(color = axisColor, start = Offset(centerX, 0f), end = Offset(centerX, size.height), strokeWidth = axisStroke)
                    drawLine(color = axisColor, start = Offset(0f, centerY), end = Offset(size.width, centerY), strokeWidth = axisStroke)
                }

                if (draggingCenter != null) {
                    val activeLineColor = gridAccentColor.copy(alpha = 0.65f)
                    val mirrorLineColor = Color(0xFFFFD54F).copy(alpha = 0.45f)
                    val guideStroke = 1.2.dp.toPx()

                    drawLine(
                        color = activeLineColor,
                        start = Offset(draggingCenter.x, 0f),
                        end = Offset(draggingCenter.x, size.height),
                        strokeWidth = guideStroke,
                    )
                    drawLine(
                        color = activeLineColor,
                        start = Offset(0f, draggingCenter.y),
                        end = Offset(size.width, draggingCenter.y),
                        strokeWidth = guideStroke,
                    )
                    val mirrorX = size.width - draggingCenter.x
                    if (abs(mirrorX - draggingCenter.x) > 4.dp.toPx()) {
                        drawLine(
                            color = mirrorLineColor,
                            start = Offset(mirrorX, 0f),
                            end = Offset(mirrorX, size.height),
                            strokeWidth = guideStroke,
                        )
                    }
                }
            }
        }

        val viewport =
            draft.customViewport ?: baseline.customViewport
                ?: TouchControllerSettingsManager.HudViewportRect(0f, 0f, 1f, 0.6f)
        val vpLeftPx = (viewport.xFraction * widthPx).roundToInt()
        val vpTopPx = (viewport.yFraction * heightPx).roundToInt()
        val vpWidthDp = with(density) { (viewport.widthFraction * widthPx).toDp() }
        val vpHeightDp = with(density) { (viewport.heightFraction * heightPx).toDp() }
        val isScreenSelected = activeSelection is HudSelection.GameScreen

        Box(
            modifier =
                Modifier
                    .offset { IntOffset(vpLeftPx, vpTopPx) }
                    .size(vpWidthDp, vpHeightDp)
                    .border(
                        width = if (isScreenSelected) 2.5.dp else 1.5.dp,
                        color = if (isScreenSelected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(4.dp),
                    ),
        ) {

            Surface(
                color = if (isScreenSelected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.72f),
                contentColor = if (isScreenSelected) MaterialTheme.colorScheme.onPrimary else Color.White,
                shape = RoundedCornerShape(bottomEnd = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.touch_hud_editor_game_screen),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }

            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(
                            if (isScreenSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                Color.Black.copy(alpha = 0.75f)
                            },
                        ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.OpenInFull,
                    contentDescription = stringResource(R.string.touch_hud_editor_size),
                    tint = if (isScreenSelected) MaterialTheme.colorScheme.onPrimary else Color.White,
                    modifier = Modifier.size(15.dp),
                )
            }
        }

        specs.forEach { spec ->
            key(spec.id) {
                val currentOverride = draft.controlOverrides[spec.id]
                val resolved =
                    resolveHudControlBounds(
                        spec = spec,
                        override = currentOverride,
                        canvasWidthPx = widthPx,
                        canvasHeightPx = heightPx,
                        densityScale = density.density,
                        hideScreenshotGlobally = hideScreenshotGlobally,
                        beanShoulderButtons = beanShoulderButtons,
                        hudStyle = hudStyle,
                    )

                if (resolved.visible || showHiddenInEditor) {
                    val isControlSelected = selectedControlSpec?.id == spec.id
                    val borderColor =
                        when {
                            isControlSelected -> MaterialTheme.colorScheme.primary
                            !resolved.visible -> Color(0xFFFFB74D).copy(alpha = 0.85f)
                            else -> Color.White.copy(alpha = 0.45f)
                        }
                    val position = IntOffset(resolved.leftPx.roundToInt(), resolved.topPx.roundToInt())
                    val positionModifier =
                        if (isJavaController(controllerId)) {
                            Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset { position }
                        } else {
                            Modifier.offset { position }
                        }

                    Box(
                        modifier =
                            positionModifier
                                .size(resolved.widthDp, resolved.heightDp)
                                .border(
                                    width = if (isControlSelected) 2.5.dp else 1.dp,
                                    color = borderColor,
                                    shape = RoundedCornerShape(12.dp),
                                ),
                    ) {
                        val isCompactControl = resolved.widthDp < 52.dp || resolved.heightDp < 44.dp
                        val toggleBadgeText =
                            when {
                                spec.supportsHoldToLock && currentOverride?.toggleMode == true ->
                                    if (isCompactControl) "L" else "L·1.5s"
                                spec.toggleKeyCode != null && currentOverride?.toggleMode == true -> "T"
                                spec.toggleMembers.isNotEmpty() -> {
                                    val activeMembers =
                                        spec.toggleMembers.filter {
                                            it.childControlId in currentOverride?.toggleChildIds.orEmpty()
                                        }
                                    when {
                                        activeMembers.isEmpty() -> null
                                        activeMembers.size == 1 -> {
                                            val label = activeMembers.first().label
                                            val normalizedLabel = label.removePrefix("C-").removePrefix("R-")
                                            val shortLabel =
                                                when (normalizedLabel) {
                                                    "Up" -> "↑"
                                                    "Down" -> "↓"
                                                    "Left" -> "←"
                                                    "Right" -> "→"
                                                    else -> if (label.length <= 2) label else null
                                                }
                                            if (shortLabel != null) "T·$shortLabel" else "T·1"
                                        }
                                        else -> "T·${activeMembers.size}"
                                    }
                                }
                                else -> null
                            }
                        if (toggleBadgeText != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                shape = RoundedCornerShape(bottomEnd = 8.dp, topStart = 10.dp),
                                modifier =
                                    Modifier
                                        .align(Alignment.TopStart)
                                        .padding(end = if (!resolved.visible) 20.dp else 0.dp),
                            ) {
                                Text(
                                    text = toggleBadgeText,
                                    style =
                                        if (isCompactControl) {
                                            MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 8.sp,
                                                lineHeight = 10.sp,
                                            )
                                        } else {
                                            MaterialTheme.typography.labelSmall
                                        },
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Clip,
                                    modifier =
                                        Modifier.padding(
                                            horizontal = if (isCompactControl) 3.dp else 5.dp,
                                            vertical = if (isCompactControl) 0.dp else 1.dp,
                                        ),
                                )
                            }
                        }
                        if (!resolved.visible) {
                            Box(
                                modifier =
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(2.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.78f))
                                        .padding(3.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VisibilityOff,
                                    contentDescription = null,
                                    tint = Color(0xFFFFB74D),
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        val freePositionOverride: (String) -> TouchControllerSettingsManager.HudControlOverride = { controlId ->
            val (freeX, freeY) =
                findFreeHudPosition(
                    controlId = controlId,
                    controllerId = controllerId,
                    settings = draft,
                    specs = specs,
                    viewport = draft.customViewport ?: baseline.customViewport,
                    cutouts =
                        ViewCompat.getRootWindowInsets(view)
                            ?.displayCutout
                            ?.boundingRects
                            .orEmpty()
                            .map { it.toComposeRect() },
                    canvasWidthPx = widthPx,
                    canvasHeightPx = heightPx,
                    densityScale = density.density,
                    hideScreenshotGlobally = hideScreenshotGlobally,
                    beanShoulderButtons = beanShoulderButtons,
                    hudStyle = hudStyle,
                )
            TouchControllerSettingsManager.HudControlOverride(freeX, freeY)
        }
        val splitChildDefault: (String) -> TouchControllerSettingsManager.HudControlOverride? = { controlId ->
            controlGroupForId(controlId, controllerId)
                ?.takeIf { isGroupUngrouped(draft, it) }
                ?.let { kind ->
                    splitChildOverrides(
                        settings = draft,
                        controllerId = controllerId,
                        kind = kind,
                        groupOverride =
                            TouchControllerSettingsManager.defaultPresetFor(controllerId, activeOrientation)
                                ?.controlOverrides
                                ?.get(groupedControlIdFor(controllerId, kind)),
                        canvasWidthPx = widthPx,
                        canvasHeightPx = heightPx,
                        densityScale = density.density,
                    )[controlId]
                }
        }
        val toggleGroup: (HudControlGroupKind) -> Unit = { kind ->
            val nextUngrouped = !isGroupUngrouped(latestDraft, kind)
            val updatedDraft =
                toggleHudControlGroup(
                    draft = latestDraft,
                    baseline = latestBaseline,
                    controllerId = controllerId,
                    kind = kind,
                    ungrouped = nextUngrouped,
                    canvasWidthPx = widthPx,
                    canvasHeightPx = heightPx,
                    densityScale = density.density,
                    psxLeftJoystick = psxLeftJoystick,
                    swapThreeDsDpadJoystick = swapThreeDsDpadJoystick,
                )
            onDraftChange(updatedDraft)
            val currentSelId = (selection as? HudSelection.Control)?.spec?.id
            if (currentSelId != null && controlGroupForId(currentSelId, controllerId) == kind) {
                val nextSpecs =
                    getHudControlSpecs(
                        controllerId,
                        updatedDraft,
                        includeFpsCounter = includeFpsCounter,
                        includeRewind = includeRewind,
                        psxLeftJoystick = psxLeftJoystick,
                        swapThreeDsDpadJoystick = swapThreeDsDpadJoystick,
                    )
                val replacement =
                    if (nextUngrouped) {
                        nextSpecs.firstOrNull { controlGroupForId(it.id, controllerId) == kind }
                    } else {
                        val gid = groupedControlIdFor(controllerId, kind)
                        nextSpecs.firstOrNull { it.id == gid }
                    }
                selection = replacement?.let { HudSelection.Control(it) }
            }
        }

        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(
                        WindowInsets.displayCutout
                            .union(WindowInsets.navigationBars)
                            .only(WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = if (dockInspectorAtTop) Alignment.TopCenter else Alignment.BottomCenter,
        ) {
            HudInspectorBar(
                controllerId = controllerId,
                orientation = activeOrientation,
                selection = activeSelection,
                draft = draft,
                baseline = baseline,
                canvasAspectRatio = widthPx / heightPx,
                gameAspectRatio = gameAspectRatio,
                lockGameScreenAspect = lockGameScreenAspect,
                showHiddenInEditor = showHiddenInEditor,
                hideScreenshotGlobally = hideScreenshotGlobally,
                psxLeftJoystick = psxLeftJoystick,
                splitChildDefault = splitChildDefault,
                freePositionOverride = freePositionOverride,
                showGrid = showGrid,
                snapToGrid = snapToGrid,
                onToggleDock = { dockOverride = !dockInspectorAtTop },
                onToggleAspectLock = { lockGameScreenAspect = !lockGameScreenAspect },
                onToggleGrid = {
                    val next = !showGrid
                    showGrid = next
                    sharedPrefs.edit().putBoolean(showGridKey, next).apply()
                },
                onToggleSnapToGrid = {
                    val next = !snapToGrid
                    snapToGrid = next
                    sharedPrefs.edit().putBoolean(snapToGridKey, next).apply()
                },
                onToggleShowHidden = onToggleShowHidden,
                onToggleGroup = toggleGroup,
                includeQuickState = includeQuickState,
                onAddCombo = { comboEditorTarget = HudComboEditorTarget.Create },
                onAddQuickStateButton = { controlId ->
                    val updatedDraft =
                        draft.copy(
                            controlOverrides = draft.controlOverrides + (controlId to freePositionOverride(controlId)),
                        )
                    onDraftChange(updatedDraft)
                    selection =
                        getHudControlSpecs(controllerId, updatedDraft)
                            .firstOrNull { it.id == controlId }
                            ?.let { HudSelection.Control(it) }
                },
                onEditCombo = { comboId ->
                    draft.comboButtons.firstOrNull { it.id == comboId }?.let { combo ->
                        comboEditorTarget = HudComboEditorTarget.Edit(combo)
                    }
                },
                onToggleComboHoldMode = { comboId ->
                    val updatedCombos =
                        draft.comboButtons.map { combo ->
                            if (combo.id == comboId) {
                                val nextMode =
                                    if (combo.effectiveTriggerMode == TouchControllerSettingsManager.HudComboHoldMode.TOGGLE) {
                                        TouchControllerSettingsManager.HudComboHoldMode.HOLD
                                    } else {
                                        TouchControllerSettingsManager.HudComboHoldMode.TOGGLE
                                    }
                                combo.copy(
                                    holdMode = nextMode,
                                    turboEnabled = combo.isTurboEnabled,
                                )
                            } else {
                                combo
                            }
                        }
                    onDraftChange(draft.copy(comboButtons = updatedCombos))
                },
                onToggleComboTurbo = { comboId ->
                    val updatedCombos =
                        draft.comboButtons.map { combo ->
                            if (combo.id == comboId) {
                                val nextTurbo = !combo.isTurboEnabled
                                if (!nextTurbo && combo.memberKeys.size < MIN_COMBO_MEMBER_KEYS) {
                                    combo
                                } else {
                                    combo.copy(
                                        holdMode = combo.effectiveTriggerMode,
                                        turboEnabled = nextTurbo,
                                    )
                                }
                            } else {
                                combo
                            }
                        }
                    onDraftChange(draft.copy(comboButtons = updatedCombos))
                },
                onUpdateComboTurboSpeed = { comboId, newSpeed ->
                    val quantized = TouchControllerSettingsManager.quantizeTurboSpeed(newSpeed)
                    val updatedCombos =
                        draft.comboButtons.map { combo ->
                            if (combo.id == comboId) {
                                combo.copy(turboSpeed = quantized)
                            } else {
                                combo
                            }
                        }
                    onDraftChange(draft.copy(comboButtons = updatedCombos))
                },
                onDeleteButton = { controlId ->
                    val updatedCombos = draft.comboButtons.filterNot { it.id == controlId }
                    val updatedOverrides = draft.controlOverrides.toMutableMap().apply { remove(controlId) }
                    onDraftChange(
                        draft.copy(
                            comboButtons = updatedCombos,
                            controlOverrides = updatedOverrides,
                        ),
                    )
                    if ((selection as? HudSelection.Control)?.spec?.id == controlId) {
                        selection = null
                    }
                },
                onDraftChange = onDraftChange,
                onOpenImport = { showImportDialog = true },
                onOpenExport = { showExportDialog = true },
                onRequestResetAll = { showResetConfirm = true },
                onCancel = onCancel,
                onSave = onSave,
            )
        }
    }

    if (showResetConfirm) {
        LemuroidAlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(stringResource(R.string.touch_hud_editor_reset_confirm_title)) },
            text = { Text(stringResource(R.string.touch_hud_editor_reset_confirm_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirm = false
                        selection = null
                        onResetAll()
                    },
                ) {
                    Text(
                        text = stringResource(R.string.touch_hud_editor_reset_all),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text(stringResource(R.string.touch_hud_editor_cancel))
                }
            },
        )
    }

    if (showExportDialog) {
        val exportJson =
            remember(
                controllerId,
                activeOrientation,
                screenWidthDp,
                screenHeightDp,
                draft,
                baseline,
                specs,
                hideScreenshotGlobally,
            ) {
                val payload =
                    buildHudLayoutExportPayload(
                        controllerId = controllerId,
                        orientation = activeOrientation,
                        draft = draft,
                        baseline = baseline,
                        specs = specs,
                        screenWidthDp = screenWidthDp,
                        screenHeightDp = screenHeightDp,
                        hideScreenshotGlobally = hideScreenshotGlobally,
                    )
                encodeHudLayoutExportJson(payload)
            }
        HudExportDialog(
            controllerId = controllerId,
            orientation = activeOrientation,
            screenWidthDp = screenWidthDp,
            screenHeightDp = screenHeightDp,
            exportedJson = exportJson,
            onDismiss = { showExportDialog = false },
        )
    }

    if (showImportDialog) {
        val applyImportedSuccess: (HudLayoutParseResult.Success) -> Unit = { parsed ->
            val imported =
                applyHudLayoutImport(
                    payload = parsed.payload,
                    targetControllerId = controllerId,
                    baseline = baseline,
                    psxLeftJoystick = psxLeftJoystick,
                    swapThreeDsDpadJoystick = swapThreeDsDpadJoystick,
                )
            selection = null
            onDraftChange(imported)
            showImportDialog = false
            pendingMismatchImport = null
            Toast.makeText(
                context,
                context.getString(R.string.touch_hud_editor_import_success),
                Toast.LENGTH_SHORT,
            ).show()
        }

        HudImportDialog(
            controllerId = controllerId,
            orientation = activeOrientation,
            screenHeightDp = screenHeightDp,
            includeRewind = includeRewind,
            includeQuickState = includeQuickState,
            onDismiss = {
                showImportDialog = false
                pendingMismatchImport = null
            },
            onParsed = { parsed ->
                if (parsed.requiresConfirmation) {
                    pendingMismatchImport = parsed
                } else {
                    applyImportedSuccess(parsed)
                }
            },
        )

        val mismatch = pendingMismatchImport
        if (mismatch != null) {
            LemuroidAlertDialog(
                onDismissRequest = { pendingMismatchImport = null },
                title = { Text(stringResource(R.string.touch_hud_editor_import_mismatch_title)) },
                text = {
                    val parts = mutableListOf<String>()
                    if (mismatch.controllerMismatch || mismatch.orientationMismatch) {
                        val sourceConsole = mismatch.sourceControllerId?.name ?: mismatch.payload.controllerId
                        val sourceOrient = mismatch.sourceOrientation?.name ?: mismatch.payload.orientation
                        parts +=
                            stringResource(
                                R.string.touch_hud_editor_import_mismatch_message,
                                sourceConsole,
                                sourceOrient,
                                controllerId.name,
                                activeOrientation.name,
                                mismatch.matchedControlCount,
                                mismatch.totalTargetCount,
                            )
                    } else {
                        if (mismatch.missingControlLabels.isNotEmpty()) {
                            parts +=
                                stringResource(
                                    R.string.touch_hud_editor_import_missing_controls,
                                    mismatch.matchedControlCount,
                                    mismatch.totalTargetCount,
                                    controllerId.name,
                                    mismatch.missingControlLabels.joinToString(", "),
                                )
                        }
                        if (mismatch.extraControlIds.isNotEmpty()) {
                            parts +=
                                stringResource(
                                    R.string.touch_hud_editor_import_extra_controls,
                                    mismatch.extraControlIds.size,
                                    controllerId.name,
                                )
                        }
                    }
                    Text(parts.joinToString("\n\n"))
                },
                confirmButton = {
                    Button(onClick = { applyImportedSuccess(mismatch) }) {
                        Text(stringResource(R.string.touch_hud_editor_import_anyway))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingMismatchImport = null }) {
                        Text(stringResource(R.string.touch_hud_editor_cancel))
                    }
                },
            )
        }
    }

    val activeComboTarget = comboEditorTarget
    if (activeComboTarget != null) {
        val editingConfig = (activeComboTarget as? HudComboEditorTarget.Edit)?.config
        HudComboEditorDialog(
            controllerId = controllerId,
            initialConfig = editingConfig,
            onDismiss = { comboEditorTarget = null },
            onConfirm = { memberKeys, customLabel, holdMode, turboEnabled, turboSpeed ->
                val quantizedSpeed = TouchControllerSettingsManager.quantizeTurboSpeed(turboSpeed)
                if (editingConfig != null) {
                    val updatedConfig =
                        editingConfig.copy(
                            memberKeys = memberKeys,
                            customLabel = sanitizeComboLabel(customLabel),
                            holdMode = holdMode,
                            turboEnabled = turboEnabled,
                            turboSpeed = quantizedSpeed,
                        )
                    val updatedCombos =
                        draft.comboButtons.map { existing ->
                            if (existing.id == editingConfig.id) updatedConfig else existing
                        }
                    val updatedDraft = draft.copy(comboButtons = updatedCombos)
                    onDraftChange(updatedDraft)
                    val updatedSpec =
                        getHudControlSpecs(
                            controllerId,
                            updatedDraft,
                            includeFpsCounter = includeFpsCounter,
                            includeRewind = includeRewind,
                            psxLeftJoystick = psxLeftJoystick,
                            swapThreeDsDpadJoystick = swapThreeDsDpadJoystick,
                        )
                            .firstOrNull { it.id == editingConfig.id }
                    if (updatedSpec != null) {
                        selection = HudSelection.Control(updatedSpec)
                    }
                } else {
                    val newId = nextAvailableComboId(draft.comboButtons)
                    val slotIndex = newId?.let(HudControlIds::comboSlotIndex)
                    if (newId != null && slotIndex != null) {
                        val newConfig =
                            TouchControllerSettingsManager.HudComboButtonConfig(
                                id = newId,
                                memberKeys = memberKeys,
                                customLabel = sanitizeComboLabel(customLabel),
                                holdMode = holdMode,
                                turboEnabled = turboEnabled,
                                turboSpeed = quantizedSpeed,
                            )
                        val (spawnX, spawnY) = defaultComboSpawnPosition(slotIndex)
                        val updatedOverrides = draft.controlOverrides.toMutableMap()
                        updatedOverrides[newId] =
                            TouchControllerSettingsManager.HudControlOverride(
                                xFraction = spawnX,
                                yFraction = spawnY,
                                scale = 1.0f,
                                visible = true,
                            )
                        val updatedDraft =
                            draft.copy(
                                comboButtons = draft.comboButtons + newConfig,
                                controlOverrides = updatedOverrides,
                            )
                        onDraftChange(updatedDraft)
                        val newSpec =
                            getHudControlSpecs(
                                controllerId,
                                updatedDraft,
                                includeFpsCounter = includeFpsCounter,
                                includeRewind = includeRewind,
                                psxLeftJoystick = psxLeftJoystick,
                                swapThreeDsDpadJoystick = swapThreeDsDpadJoystick,
                            )
                                .firstOrNull { it.id == newId }
                        if (newSpec != null) {
                            selection = HudSelection.Control(newSpec)
                        }
                    }
                }
                comboEditorTarget = null
            },
        )
    }
}

@Composable
private fun HudInspectorBar(
    controllerId: TouchControllerID,
    orientation: TouchControllerSettingsManager.Orientation,
    selection: HudSelection?,
    draft: TouchControllerSettingsManager.Settings,
    baseline: TouchControllerSettingsManager.Settings,
    canvasAspectRatio: Float,
    gameAspectRatio: Float?,
    lockGameScreenAspect: Boolean,
    showHiddenInEditor: Boolean,
    hideScreenshotGlobally: Boolean,
    psxLeftJoystick: Boolean = false,
    splitChildDefault: (String) -> TouchControllerSettingsManager.HudControlOverride?,
    freePositionOverride: (String) -> TouchControllerSettingsManager.HudControlOverride,
    showGrid: Boolean,
    snapToGrid: Boolean,
    onToggleDock: () -> Unit,
    onToggleAspectLock: () -> Unit,
    onToggleGrid: () -> Unit,
    onToggleSnapToGrid: () -> Unit,
    onToggleShowHidden: () -> Unit,
    onToggleGroup: (HudControlGroupKind) -> Unit,
    includeQuickState: Boolean,
    onAddCombo: () -> Unit,
    onAddQuickStateButton: (String) -> Unit,
    onEditCombo: (String) -> Unit,
    onToggleComboHoldMode: (String) -> Unit,
    onToggleComboTurbo: (String) -> Unit,
    onUpdateComboTurboSpeed: (String, Float) -> Unit,
    onDeleteButton: (String) -> Unit,
    onDraftChange: (TouchControllerSettingsManager.Settings) -> Unit,
    onOpenImport: () -> Unit,
    onOpenExport: () -> Unit,
    onRequestResetAll: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 8.dp,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier.widthIn(max = 540.dp).fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val toggleModeLabel = stringResource(R.string.touch_hud_editor_combo_mode_toggle)
                val analogLockLabel = stringResource(R.string.touch_hud_editor_analog_lock)
                val titleText =
                    when (selection) {
                        is HudSelection.Control -> {
                            val selectedSpec = selection.spec
                            val selectedOverride =
                                draft.controlOverrides[selectedSpec.id] ?: baseline.controlOverrides[selectedSpec.id]
                            when {
                                selectedSpec.supportsHoldToLock && selectedOverride?.toggleMode == true ->
                                    "${selectedSpec.label} • $analogLockLabel"
                                selectedSpec.toggleKeyCode != null && selectedOverride?.toggleMode == true ->
                                    "${selectedSpec.label} • $toggleModeLabel"
                                selectedSpec.toggleMembers.isNotEmpty() -> {
                                    val activeLabels =
                                        selectedSpec.toggleMembers
                                            .filter { it.childControlId in selectedOverride?.toggleChildIds.orEmpty() }
                                            .map { it.label }
                                    if (activeLabels.isNotEmpty()) {
                                        "${selectedSpec.label} • $toggleModeLabel: ${activeLabels.joinToString(", ")}"
                                    } else {
                                        selectedSpec.label
                                    }
                                }
                                else -> selectedSpec.label
                            }
                        }
                        is HudSelection.GameScreen -> stringResource(R.string.touch_hud_editor_game_screen)
                        null -> stringResource(R.string.touch_hud_editor_hint)
                    }

                Text(
                    text = titleText,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                IconButton(
                    onClick = onToggleGrid,
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        imageVector = if (showGrid) Icons.Default.GridOn else Icons.Default.GridOff,
                        contentDescription = stringResource(R.string.touch_hud_editor_grid_toggle),
                        tint = if (showGrid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color =
                        if (snapToGrid) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                    contentColor =
                        if (snapToGrid) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    border =
                        BorderStroke(
                            width = 1.dp,
                            color =
                                if (snapToGrid) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                },
                        ),
                    modifier =
                        Modifier
                            .height(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onToggleSnapToGrid),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = if (snapToGrid) Icons.Default.Grid4x4 else Icons.Default.OpenWith,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text =
                                stringResource(
                                    if (snapToGrid) {
                                        R.string.touch_hud_editor_snap_mode
                                    } else {
                                        R.string.touch_hud_editor_free_mode
                                    },
                                ),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                IconButton(
                    onClick = onToggleDock,
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapVert,
                        contentDescription = stringResource(R.string.touch_hud_editor_dock_toggle),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }

                IconButton(
                    onClick = onToggleShowHidden,
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        imageVector = if (showHiddenInEditor) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                        contentDescription = stringResource(R.string.touch_hud_editor_show_hidden),
                        tint = if (showHiddenInEditor) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            if (selection == null) {
                val availableGroups =
                    remember(controllerId) {
                        HudControlGroupKind.entries.filter { supportsControlGroup(controllerId, it) }
                    }
                val supportsCombo =
                    remember(controllerId) {
                        getBindableButtonsForController(controllerId).size >= MIN_COMBO_MEMBER_KEYS
                    }
                val canAddCombo =
                    supportsCombo && draft.comboButtons.size < ComposeTouchLayouts.MAX_COMBO_BUTTONS
                val addableQuickStateButtons =
                    listOf(
                        HudControlIds.BTN_QUICK_SAVE to R.string.touch_hud_editor_add_quick_save,
                        HudControlIds.BTN_QUICK_LOAD to R.string.touch_hud_editor_add_quick_load,
                    ).filter { (controlId, _) -> includeQuickState && controlId !in draft.controlOverrides }
                if (availableGroups.isNotEmpty() || supportsCombo || addableQuickStateButtons.isNotEmpty()) {
                    HudChipRow(scrollKey = null) {
                        availableGroups.forEach { kind ->
                            val isUngrouped = isGroupUngrouped(draft, kind)
                            HudGroupToggleChip(
                                label = groupToggleLabel(controllerId, kind, isUngrouped),
                                isUngrouped = isUngrouped,
                                onClick = { onToggleGroup(kind) },
                            )
                        }
                        if (supportsCombo) {
                            val comboCount = draft.comboButtons.size
                            val comboLabel =
                                if (comboCount > 0) {
                                    "${stringResource(R.string.touch_hud_editor_add_combo)} ($comboCount/${ComposeTouchLayouts.MAX_COMBO_BUTTONS})"
                                } else {
                                    stringResource(R.string.touch_hud_editor_add_combo)
                                }
                            HudInspectorActionChip(
                                label = comboLabel,
                                icon = Icons.Default.Add,
                                highlighted = comboCount > 0,
                                enabled = canAddCombo,
                                onClick = onAddCombo,
                            )
                        }
                        addableQuickStateButtons.forEach { (controlId, labelRes) ->
                            HudInspectorActionChip(
                                label = stringResource(labelRes),
                                icon = Icons.Default.Add,
                                onClick = { onAddQuickStateButton(controlId) },
                            )
                        }
                    }
                }
            }

            if (selection is HudSelection.Control) {
                val spec = selection.spec
                val currentOverride =
                    draft.controlOverrides[spec.id]
                        ?: baseline.controlOverrides[spec.id]
                        ?: TouchControllerSettingsManager.HudControlOverride(
                            xFraction = spec.defaultXFraction,
                            yFraction = spec.defaultYFraction,
                            scale = 1.0f,
                            visible = true,
                        )
                val isVisible =
                    resolveHudControlVisibility(
                        spec = spec,
                        override = currentOverride,
                        hideScreenshotGlobally = hideScreenshotGlobally,
                    )
                val selectedGroupKind = controlGroupForId(spec.id, controllerId)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "${stringResource(R.string.touch_hud_editor_size)} ${String.format(Locale.US, "%.1fx", currentOverride.scale)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Slider(
                        value = currentOverride.scale,
                        onValueChange = { newScale ->
                            val quantizedScale =
                                TouchControllerSettingsManager.quantizeCustomControlScale(newScale)
                            val updated = draft.controlOverrides.toMutableMap()
                            updated[spec.id] = currentOverride.copy(scale = quantizedScale)
                            onDraftChange(draft.copy(controlOverrides = updated))
                        },
                        valueRange =
                            TouchControllerSettingsManager.MIN_CUSTOM_CONTROL_SCALE..
                                TouchControllerSettingsManager.MAX_CUSTOM_CONTROL_SCALE,
                        steps = 16,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        enabled = spec.canHide,
                        onClick = {
                            if (spec.canHide) {
                                val nextVisible = !isVisible
                                val updated = draft.controlOverrides.toMutableMap()
                                updated[spec.id] =
                                    if (spec.id == HudControlIds.BTN_SCREENSHOT &&
                                        nextVisible == !hideScreenshotGlobally
                                    ) {
                                        currentOverride.copy(
                                            visible = true,
                                            explicitVisibility = false,
                                        )
                                    } else {
                                        currentOverride.copy(
                                            visible = nextVisible,
                                            explicitVisibility = true,
                                        )
                                    }
                                onDraftChange(draft.copy(controlOverrides = updated))
                            }
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector =
                                when {
                                    !spec.canHide -> Icons.Default.Lock
                                    isVisible -> Icons.Default.Visibility
                                    else -> Icons.Default.VisibilityOff
                                },
                            contentDescription = null,
                            tint =
                                when {
                                    !spec.canHide -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                    isVisible -> MaterialTheme.colorScheme.primary
                                    else -> Color(0xFFFFB74D)
                                },
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            val baseOverride =
                                spec.id.takeIf(HudControlIds::isQuickStateControlId)?.let(freePositionOverride)
                                    ?: splitChildDefault(spec.id)
                                    ?: baseline.controlOverrides[spec.id]
                                    ?: TouchControllerSettingsManager.HudControlOverride(
                                        xFraction = spec.defaultXFraction,
                                        yFraction = spec.defaultYFraction,
                                        scale = 1.0f,
                                        visible = true,
                                        opacity = null,
                                    )
                            val updated = draft.controlOverrides.toMutableMap()
                            updated[spec.id] = baseOverride
                            onDraftChange(draft.copy(controlOverrides = updated))
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.RotateLeft,
                            contentDescription = stringResource(R.string.touch_hud_editor_reset_item),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                val effectiveOpacity =
                    (currentOverride.opacity ?: draft.opacity).coerceIn(
                        TouchControllerSettingsManager.MIN_OPACITY,
                        TouchControllerSettingsManager.MAX_OPACITY,
                    )
                val hasCustomControlOpacity = currentOverride.opacity != null
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val opacityLabel = stringResource(R.string.touch_hud_editor_opacity)
                    Text(
                        text = "$opacityLabel ${(effectiveOpacity * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color =
                            if (hasCustomControlOpacity) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                    )
                    Slider(
                        value = effectiveOpacity,
                        onValueChange = { newOpacity ->
                            val updated = draft.controlOverrides.toMutableMap()
                            updated[spec.id] =
                                currentOverride.copy(
                                    opacity = TouchControllerSettingsManager.quantizeOpacity(newOpacity),
                                )
                            onDraftChange(draft.copy(controlOverrides = updated))
                        },
                        valueRange =
                            TouchControllerSettingsManager.MIN_OPACITY..
                                TouchControllerSettingsManager.MAX_OPACITY,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        enabled = hasCustomControlOpacity,
                        onClick = {
                            val updated = draft.controlOverrides.toMutableMap()
                            updated[spec.id] = currentOverride.copy(opacity = null)
                            onDraftChange(draft.copy(controlOverrides = updated))
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.RotateLeft,
                            contentDescription = stringResource(R.string.touch_hud_editor_reset_item),
                            tint =
                                if (hasCustomControlOpacity) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                                },
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                if (HudControlIds.isComboControlId(spec.id)) {
                    val comboConfig = draft.comboButtons.firstOrNull { it.id == spec.id }
                    if (comboConfig != null) {
                        val isToggleMode =
                            comboConfig.effectiveTriggerMode == TouchControllerSettingsManager.HudComboHoldMode.TOGGLE
                        val modeLabelRes =
                            if (isToggleMode) {
                                R.string.touch_hud_editor_combo_mode_toggle
                            } else {
                                R.string.touch_hud_editor_combo_mode_hold
                            }
                        val isTurbo = comboConfig.isTurboEnabled
                        val canToggleTurbo =
                            !isTurbo || comboConfig.memberKeys.size >= MIN_COMBO_MEMBER_KEYS
                        if (isTurbo) {
                            val currentSpeed =
                                TouchControllerSettingsManager.quantizeTurboSpeed(comboConfig.turboSpeed)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "${stringResource(R.string.touch_hud_editor_combo_turbo_speed)} ${turboSpeedHeadingLabel(currentSpeed)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Slider(
                                    value = currentSpeed,
                                    onValueChange = { onUpdateComboTurboSpeed(spec.id, it) },
                                    valueRange =
                                        TouchControllerSettingsManager.TURBO_SPEED_MIN..
                                            TouchControllerSettingsManager.TURBO_SPEED_MAX,
                                    steps = 3,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        HudChipRow(scrollKey = spec.id) {
                            HudInspectorActionChip(
                                label = stringResource(R.string.touch_hud_editor_combo_edit),
                                icon = Icons.Default.Edit,
                                onClick = { onEditCombo(spec.id) },
                            )
                            HudInspectorActionChip(
                                label = stringResource(modeLabelRes),
                                highlighted = isToggleMode,
                                onClick = { onToggleComboHoldMode(spec.id) },
                            )
                            HudInspectorActionChip(
                                label = stringResource(R.string.touch_hud_editor_combo_mode_turbo),
                                highlighted = isTurbo,
                                enabled = canToggleTurbo,
                                onClick = { onToggleComboTurbo(spec.id) },
                            )
                            HudInspectorActionChip(
                                label = stringResource(R.string.touch_hud_editor_combo_delete),
                                icon = Icons.Default.DeleteOutline,
                                destructive = true,
                                onClick = { onDeleteButton(spec.id) },
                            )
                        }
                    }
                } else if (HudControlIds.isQuickStateControlId(spec.id)) {
                    HudChipRow(scrollKey = spec.id) {
                        HudInspectorActionChip(
                            label = stringResource(R.string.touch_hud_editor_combo_delete),
                            icon = Icons.Default.DeleteOutline,
                            destructive = true,
                            onClick = { onDeleteButton(spec.id) },
                        )
                    }
                } else if (spec.toggleMembers.isNotEmpty()) {
                    val activeToggleChildIds = currentOverride.toggleChildIds
                    HudChipRow(scrollKey = spec.id) {
                        if (selectedGroupKind != null) {
                            val isUngrouped = isGroupUngrouped(draft, selectedGroupKind)
                            HudGroupToggleChip(
                                label = groupToggleLabel(controllerId, selectedGroupKind, isUngrouped),
                                isUngrouped = isUngrouped,
                                onClick = { onToggleGroup(selectedGroupKind) },
                            )
                        }
                        Text(
                            text = "${stringResource(R.string.touch_hud_editor_combo_mode_toggle)}:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        spec.toggleMembers.forEach { member ->
                            val memberSelected = member.childControlId in activeToggleChildIds
                            HudToggleMemberChip(
                                label = member.label,
                                iconRes = member.iconRes,
                                selected = memberSelected,
                                onClick = {
                                    val nextChildIds =
                                        if (memberSelected) {
                                            activeToggleChildIds - member.childControlId
                                        } else {
                                            activeToggleChildIds + member.childControlId
                                        }
                                    val updated = draft.controlOverrides.toMutableMap()
                                    updated[spec.id] = currentOverride.copy(toggleChildIds = nextChildIds)
                                    onDraftChange(draft.copy(controlOverrides = updated))
                                },
                            )
                        }
                    }
                } else if (spec.toggleKeyCode != null) {
                    val isToggleMode = currentOverride.toggleMode
                    val modeLabelRes =
                        if (isToggleMode) {
                            R.string.touch_hud_editor_combo_mode_toggle
                        } else {
                            R.string.touch_hud_editor_combo_mode_hold
                        }
                    HudChipRow(scrollKey = spec.id) {
                        if (selectedGroupKind != null) {
                            val isUngrouped = isGroupUngrouped(draft, selectedGroupKind)
                            HudGroupToggleChip(
                                label = groupToggleLabel(controllerId, selectedGroupKind, isUngrouped),
                                isUngrouped = isUngrouped,
                                onClick = { onToggleGroup(selectedGroupKind) },
                            )
                        }
                        HudInspectorActionChip(
                            label = stringResource(modeLabelRes),
                            highlighted = isToggleMode,
                            onClick = {
                                val updated = draft.controlOverrides.toMutableMap()
                                updated[spec.id] = currentOverride.copy(toggleMode = !isToggleMode)
                                onDraftChange(draft.copy(controlOverrides = updated))
                            },
                        )
                    }
                } else if (spec.supportsHoldToLock) {
                    val isLockEnabled = currentOverride.toggleMode
                    val canToggleGroup =
                        selectedGroupKind != null &&
                            !(controllerId == TouchControllerID.PSX && psxLeftJoystick && selectedGroupKind == HudControlGroupKind.DPAD)
                    HudChipRow(scrollKey = spec.id) {
                        if (canToggleGroup) {
                            val isUngrouped = isGroupUngrouped(draft, selectedGroupKind!!)
                            HudGroupToggleChip(
                                label = groupToggleLabel(controllerId, selectedGroupKind, isUngrouped),
                                isUngrouped = isUngrouped,
                                onClick = { onToggleGroup(selectedGroupKind) },
                            )
                        }
                        HudInspectorActionChip(
                            label = stringResource(R.string.touch_hud_editor_analog_lock),
                            highlighted = isLockEnabled,
                            onClick = {
                                val updated = draft.controlOverrides.toMutableMap()
                                updated[spec.id] = currentOverride.copy(toggleMode = !isLockEnabled)
                                onDraftChange(draft.copy(controlOverrides = updated))
                            },
                        )
                    }
                } else if (selectedGroupKind != null) {
                    val isUngrouped = isGroupUngrouped(draft, selectedGroupKind)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HudGroupToggleChip(
                            label = groupToggleLabel(controllerId, selectedGroupKind, isUngrouped),
                            isUngrouped = isUngrouped,
                            onClick = { onToggleGroup(selectedGroupKind) },
                        )
                    }
                }
            }

            if (selection is HudSelection.GameScreen) {
                val viewport =
                    draft.customViewport ?: baseline.customViewport
                        ?: TouchControllerSettingsManager.HudViewportRect(0f, 0f, 1f, 0.55f)

                if (gameAspectRatio != null && gameAspectRatio > 0f) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color =
                                if (lockGameScreenAspect) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                },
                            contentColor =
                                if (lockGameScreenAspect) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            border =
                                BorderStroke(
                                    width = 1.dp,
                                    color =
                                        if (lockGameScreenAspect) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                        },
                                ),
                            modifier =
                                Modifier
                                    .height(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onToggleAspectLock),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = if (lockGameScreenAspect) Icons.Default.Lock else Icons.Default.LockOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = stringResource(R.string.touch_hud_editor_aspect_lock),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                            modifier =
                                Modifier
                                    .height(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        onDraftChange(
                                            draft.copy(
                                                customViewport =
                                                    fitViewportInsideCurrent(
                                                        viewport = viewport,
                                                        gameAspectRatio = gameAspectRatio,
                                                        canvasAspectRatio = canvasAspectRatio,
                                                    ),
                                            ),
                                        )
                                    },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AspectRatio,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = stringResource(R.string.touch_hud_editor_fit_screen),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.touch_hud_editor_width),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(46.dp),
                    )
                    Slider(
                        value = viewport.widthFraction,
                        onValueChange = { newW ->
                            onDraftChange(
                                draft.copy(
                                    customViewport =
                                        resizeViewportWidth(
                                            viewport = viewport,
                                            targetWidthFraction = newW,
                                            gameAspectRatio = gameAspectRatio,
                                            canvasAspectRatio = canvasAspectRatio,
                                            lockAspect = lockGameScreenAspect,
                                        ),
                                ),
                            )
                        },
                        valueRange = TouchControllerSettingsManager.MIN_VIEWPORT_WIDTH..1f,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${(viewport.widthFraction * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(34.dp),
                    )
                    IconButton(
                        onClick = {
                            val centeredX = ((1f - viewport.widthFraction) / 2f).coerceAtLeast(0f)
                            onDraftChange(draft.copy(customViewport = viewport.copy(xFraction = centeredX)))
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.CenterFocusStrong,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.touch_hud_editor_height),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(46.dp),
                    )
                    Slider(
                        value = viewport.heightFraction,
                        onValueChange = { newH ->
                            onDraftChange(
                                draft.copy(
                                    customViewport =
                                        resizeViewportHeight(
                                            viewport = viewport,
                                            targetHeightFraction = newH,
                                            gameAspectRatio = gameAspectRatio,
                                            canvasAspectRatio = canvasAspectRatio,
                                            lockAspect = lockGameScreenAspect,
                                        ),
                                ),
                            )
                        },
                        valueRange = TouchControllerSettingsManager.MIN_VIEWPORT_HEIGHT..1f,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${(viewport.heightFraction * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(34.dp),
                    )
                    IconButton(
                        onClick = {
                            val preset = TouchControllerSettingsManager.defaultPresetFor(controllerId, orientation)
                            onDraftChange(draft.copy(customViewport = preset?.customViewport))
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.RotateLeft,
                            contentDescription = stringResource(R.string.touch_hud_editor_reset_item),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TextButton(
                    onClick = onRequestResetAll,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                    modifier = Modifier.height(34.dp),
                ) {
                    Text(
                        text = stringResource(R.string.touch_hud_editor_reset_all),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                HudCompactToolbarAction(
                    icon = Icons.Default.Download,
                    contentDescription = stringResource(R.string.touch_hud_editor_import),
                    onClick = onOpenImport,
                )

                HudCompactToolbarAction(
                    icon = Icons.Default.Upload,
                    contentDescription = stringResource(R.string.touch_hud_editor_export),
                    onClick = onOpenExport,
                )

                Spacer(modifier = Modifier.weight(1f))

                OutlinedButton(
                    onClick = onCancel,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                    modifier = Modifier.height(34.dp),
                ) {
                    Text(
                        text = stringResource(R.string.touch_hud_editor_cancel),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Button(
                    onClick = onSave,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
                    modifier = Modifier.height(34.dp),
                ) {
                    Text(
                        text = stringResource(R.string.touch_hud_editor_save),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun HudCompactToolbarAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier =
            Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun HudExportDialog(
    controllerId: TouchControllerID,
    orientation: TouchControllerSettingsManager.Orientation,
    screenWidthDp: Int,
    screenHeightDp: Int,
    exportedJson: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val maxPreviewHeight = (screenHeightDp * 0.36f).coerceIn(110f, 240f).dp

    LemuroidAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = stringResource(R.string.touch_hud_editor_export_title))
                Text(
                    text = "${controllerId.name} • ${orientation.name} ($screenWidthDp×$screenHeightDp dp)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth().heightIn(max = maxPreviewHeight),
            ) {
                Box(
                    modifier =
                        Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp),
                ) {
                    SelectionContainer {
                        Text(
                            text = exportedJson,
                            style =
                                MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    clipboardManager.setText(AnnotatedString(exportedJson))
                    Toast.makeText(
                        context,
                        context.getString(R.string.touch_hud_editor_copied_json),
                        Toast.LENGTH_SHORT,
                    ).show()
                },
            ) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.touch_hud_editor_copy_json))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.touch_hud_editor_close))
            }
        },
    )
}

@Composable
private fun HudImportDialog(
    controllerId: TouchControllerID,
    orientation: TouchControllerSettingsManager.Orientation,
    screenHeightDp: Int,
    includeRewind: Boolean,
    includeQuickState: Boolean,
    onDismiss: () -> Unit,
    onParsed: (HudLayoutParseResult.Success) -> Unit,
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val isCompactHeight = screenHeightDp < 520
    var rawJson by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LemuroidAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = stringResource(R.string.touch_hud_editor_import_title))
                Text(
                    text = "${controllerId.name} • ${orientation.name}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    OutlinedButton(
                        onClick = {
                            val clipText = clipboardManager.getText()?.text.orEmpty()
                            if (clipText.isBlank()) {
                                errorMessage = context.getString(R.string.touch_hud_editor_import_error_empty)
                            } else {
                                rawJson = clipText
                                errorMessage = null
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentPaste,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.touch_hud_editor_paste),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }

                OutlinedTextField(
                    value = rawJson,
                    onValueChange = {
                        rawJson = it
                        errorMessage = null
                    },
                    placeholder = { Text(stringResource(R.string.touch_hud_editor_import_placeholder)) },
                    textStyle =
                        MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                        ),
                    isError = errorMessage != null,
                    minLines = if (isCompactHeight) 3 else 5,
                    maxLines = if (isCompactHeight) 4 else 8,
                    modifier = Modifier.fillMaxWidth(),
                )

                val currentError = errorMessage
                if (currentError != null) {
                    Text(
                        text = currentError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when (val result = parseHudLayoutImport(rawJson, controllerId, orientation, includeRewind, includeQuickState)) {
                        is HudLayoutParseResult.Success -> onParsed(result)
                        is HudLayoutParseResult.Error -> {
                            errorMessage =
                                when (val importError = result.error) {
                                    HudLayoutImportError.EmptyInput ->
                                        context.getString(R.string.touch_hud_editor_import_error_empty)
                                    HudLayoutImportError.InvalidJson ->
                                        context.getString(R.string.touch_hud_editor_import_error_json)
                                    HudLayoutImportError.UnsupportedFormat ->
                                        context.getString(R.string.touch_hud_editor_import_error_format)
                                    is HudLayoutImportError.UnsupportedVersion ->
                                        context.getString(
                                            R.string.touch_hud_editor_import_error_version,
                                            importError.version,
                                        )
                                    HudLayoutImportError.EmptyPayload ->
                                        context.getString(R.string.touch_hud_editor_import_error_payload)
                                }
                        }
                    }
                },
            ) {
                Text(stringResource(R.string.touch_hud_editor_import_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.touch_hud_editor_cancel))
            }
        },
    )
}

@Composable
private fun HudChipRow(
    scrollKey: Any?,
    content: @Composable RowScope.() -> Unit,
) {
    val scrollState = remember(scrollKey) { ScrollState(0) }
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    val fadeWidth = HUD_CHIP_ROW_FADE.toPx()
                    val fadeLeft = if (isRtl) scrollState.canScrollForward else scrollState.canScrollBackward
                    val fadeRight = if (isRtl) scrollState.canScrollBackward else scrollState.canScrollForward
                    if (fadeLeft) {
                        drawRect(
                            brush = Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), endX = fadeWidth),
                            size = Size(fadeWidth, size.height),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                    if (fadeRight) {
                        drawRect(
                            brush =
                                Brush.horizontalGradient(
                                    listOf(Color.Black, Color.Transparent),
                                    startX = size.width - fadeWidth,
                                    endX = size.width,
                                ),
                            topLeft = Offset(size.width - fadeWidth, 0f),
                            size = Size(fadeWidth, size.height),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                }
                .horizontalScroll(scrollState),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun groupToggleLabel(
    controllerId: TouchControllerID,
    kind: HudControlGroupKind,
    isUngrouped: Boolean,
): String {
    val resId =
        when (kind) {
            HudControlGroupKind.DPAD ->
                if (controllerId == TouchControllerID.J2ME_KEYPAD) {
                    if (isUngrouped) R.string.touch_hud_editor_group_arrows else R.string.touch_hud_editor_split_arrows
                } else {
                    if (isUngrouped) R.string.touch_hud_editor_group_dpad else R.string.touch_hud_editor_split_dpad
                }
            HudControlGroupKind.KEYPAD ->
                if (isUngrouped) R.string.touch_hud_editor_group_keypad else R.string.touch_hud_editor_split_keypad
            HudControlGroupKind.FACE_BUTTONS ->
                if (isUngrouped) R.string.touch_hud_editor_group_buttons else R.string.touch_hud_editor_split_buttons
            HudControlGroupKind.SECONDARY_DPAD ->
                if (controllerId == TouchControllerID.N64) {
                    if (isUngrouped) R.string.touch_hud_editor_group_cpad else R.string.touch_hud_editor_split_cpad
                } else {
                    if (isUngrouped) {
                        R.string.touch_hud_editor_group_right_dpad
                    } else {
                        R.string.touch_hud_editor_split_right_dpad
                    }
                }
        }
    return stringResource(resId)
}

@Composable
internal fun HudStyleSelectorRow(
    selectedOverride: HudVisualStyle?,
    globalStyle: HudVisualStyle,
    onSelectStyle: (HudVisualStyle?) -> Unit,
    onSetAsGlobal: (HudVisualStyle) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier =
                Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HudStyleChip(
                label = stringResource(R.string.touch_hud_editor_style_global),
                selected = selectedOverride == null,
                onClick = { onSelectStyle(null) },
            )
            HudStyleChip(
                label = stringResource(R.string.touch_hud_editor_style_classic),
                selected = selectedOverride == HudVisualStyle.DEFAULT,
                onClick = { onSelectStyle(HudVisualStyle.DEFAULT) },
            )
            HudStyleChip(
                label = stringResource(R.string.touch_hud_editor_style_outline),
                selected = selectedOverride == HudVisualStyle.OUTLINE,
                onClick = { onSelectStyle(HudVisualStyle.OUTLINE) },
            )
            HudStyleChip(
                label = stringResource(R.string.touch_hud_editor_style_glass),
                selected = selectedOverride == HudVisualStyle.GLASS,
                onClick = { onSelectStyle(HudVisualStyle.GLASS) },
            )
            HudStyleChip(
                label = stringResource(R.string.touch_hud_editor_style_flat),
                selected = selectedOverride == HudVisualStyle.FLAT,
                onClick = { onSelectStyle(HudVisualStyle.FLAT) },
            )
        }
        if (selectedOverride != null && selectedOverride != globalStyle) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.primary,
                border =
                    BorderStroke(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    ),
                modifier =
                    Modifier
                        .size(width = 30.dp, height = 30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSetAsGlobal(selectedOverride) },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Public,
                        contentDescription = stringResource(R.string.touch_hud_editor_set_global),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun HudStyleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color =
            if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHighest
            },
        contentColor =
            if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        border =
            BorderStroke(
                width = 1.dp,
                color =
                    if (selected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    },
            ),
        modifier =
            modifier
                .height(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun HudInspectorActionChip(
    label: String,
    icon: ImageVector? = null,
    highlighted: Boolean = false,
    destructive: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val containerColor =
        when {
            !enabled -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f)
            destructive -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)
            highlighted -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainerHighest
        }
    val contentColor =
        when {
            !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
            destructive -> MaterialTheme.colorScheme.onErrorContainer
            highlighted -> MaterialTheme.colorScheme.onPrimaryContainer
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
    val borderColor =
        when {
            !enabled -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            destructive -> MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
            highlighted -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(1.dp, borderColor),
        modifier =
            Modifier
                .height(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = enabled, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun turboSpeedLabel(speed: Float): String {
    return stringResource(R.string.touch_hud_editor_combo_turbo_rate_hz, turboRateHz(speed))
}

@Composable
private fun turboSpeedHeadingLabel(speed: Float): String {
    return stringResource(R.string.touch_hud_editor_combo_turbo_rate_taps_per_sec, turboRateHz(speed))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HudComboEditorDialog(
    controllerId: TouchControllerID,
    initialConfig: TouchControllerSettingsManager.HudComboButtonConfig?,
    onDismiss: () -> Unit,
    onConfirm: (
        memberKeys: List<Int>,
        customLabel: String?,
        holdMode: TouchControllerSettingsManager.HudComboHoldMode,
        turboEnabled: Boolean,
        turboSpeed: Float,
    ) -> Unit,
) {
    val allButtons = remember(controllerId) { getBindableButtonsForController(controllerId) }
    val primaryButtons =
        remember(allButtons) {
            allButtons.filter { it.category == HudBindableCategory.PRIMARY }
        }
    val secondaryButtons =
        remember(allButtons) {
            allButtons.filter { it.category == HudBindableCategory.DIRECTIONAL_AND_SYSTEM }
        }

    var selectedKeys by remember(initialConfig, controllerId) {
        val defaultKeys =
            initialConfig?.memberKeys?.distinct()
                ?: primaryButtons.take(MIN_COMBO_MEMBER_KEYS).map { it.keyCode }
        mutableStateOf(defaultKeys)
    }
    var customLabel by remember(initialConfig) {
        mutableStateOf(initialConfig?.customLabel.orEmpty())
    }
    var holdMode by remember(initialConfig) {
        mutableStateOf(
            initialConfig?.effectiveTriggerMode ?: TouchControllerSettingsManager.HudComboHoldMode.HOLD,
        )
    }
    var turboEnabled by remember(initialConfig) {
        mutableStateOf(initialConfig?.isTurboEnabled ?: false)
    }
    var turboSpeed by remember(initialConfig) {
        mutableStateOf(
            TouchControllerSettingsManager.quantizeTurboSpeed(
                initialConfig?.turboSpeed ?: TouchControllerSettingsManager.DEFAULT_TURBO_SPEED,
            ),
        )
    }
    var showMoreSection by remember(initialConfig, secondaryButtons) {
        val secondaryKeySet = secondaryButtons.mapTo(mutableSetOf()) { it.keyCode }
        mutableStateOf(initialConfig?.memberKeys?.any { it in secondaryKeySet } == true)
    }

    val minRequiredKeys = minMemberKeysForCombo(turboEnabled)
    val autoLabel =
        remember(controllerId, selectedKeys, turboEnabled) {
            val base = formatComboAutoLabel(controllerId, selectedKeys)
            if (turboEnabled &&
                selectedKeys.size == 1 &&
                base.isNotEmpty()
            ) {
                "T·$base"
            } else {
                base
            }
        }
    val previewLabel = sanitizeComboLabel(customLabel) ?: autoLabel.ifEmpty { "+" }
    val canConfirm = selectedKeys.size in minRequiredKeys..MAX_COMBO_MEMBER_KEYS

    val toggleKey: (Int) -> Unit = { keyCode ->
        selectedKeys =
            if (keyCode in selectedKeys) {
                selectedKeys.filterNot { it == keyCode }
            } else if (selectedKeys.size < MAX_COMBO_MEMBER_KEYS) {
                selectedKeys + keyCode
            } else {
                selectedKeys
            }
    }

    LemuroidAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = previewLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text =
                            stringResource(
                                if (initialConfig != null) {
                                    R.string.touch_hud_editor_combo_edit_title
                                } else {
                                    R.string.touch_hud_editor_combo_create_title
                                },
                            ),
                    )
                    Text(
                        text =
                            stringResource(
                                if (turboEnabled) {
                                    R.string.touch_hud_editor_combo_turbo_buttons_hint
                                } else {
                                    R.string.touch_hud_editor_combo_buttons_hint
                                },
                            ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        text = {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (primaryButtons.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.touch_hud_editor_combo_primary_section),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        primaryButtons.forEach { button ->
                            val isSelected = button.keyCode in selectedKeys
                            val canSelect = isSelected || selectedKeys.size < MAX_COMBO_MEMBER_KEYS
                            HudComboBindableChip(
                                button = button,
                                selected = isSelected,
                                enabled = canSelect,
                                onClick = { toggleKey(button.keyCode) },
                            )
                        }
                    }
                }

                if (secondaryButtons.isNotEmpty()) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { showMoreSection = !showMoreSection }
                                .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.touch_hud_editor_combo_more_section),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = if (showMoreSection) "−" else "+",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (showMoreSection) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            secondaryButtons.forEach { button ->
                                val isSelected = button.keyCode in selectedKeys
                                val canSelect = isSelected || selectedKeys.size < MAX_COMBO_MEMBER_KEYS
                                HudComboBindableChip(
                                    button = button,
                                    selected = isSelected,
                                    enabled = canSelect,
                                    onClick = { toggleKey(button.keyCode) },
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.touch_hud_editor_combo_trigger_mode),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HudInspectorActionChip(
                            label = stringResource(R.string.touch_hud_editor_combo_mode_hold),
                            highlighted = holdMode == TouchControllerSettingsManager.HudComboHoldMode.HOLD,
                            onClick = { holdMode = TouchControllerSettingsManager.HudComboHoldMode.HOLD },
                        )
                        HudInspectorActionChip(
                            label = stringResource(R.string.touch_hud_editor_combo_mode_toggle),
                            highlighted = holdMode == TouchControllerSettingsManager.HudComboHoldMode.TOGGLE,
                            onClick = { holdMode = TouchControllerSettingsManager.HudComboHoldMode.TOGGLE },
                        )
                    }
                }

                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { turboEnabled = !turboEnabled }
                            .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.touch_hud_editor_combo_turbo_rapid_fire),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Switch(
                        checked = turboEnabled,
                        onCheckedChange = { turboEnabled = it },
                    )
                }

                if (turboEnabled) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.touch_hud_editor_combo_turbo_speed),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = turboSpeedHeadingLabel(turboSpeed),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Slider(
                            value = turboSpeed,
                            onValueChange = {
                                turboSpeed = TouchControllerSettingsManager.quantizeTurboSpeed(it)
                            },
                            valueRange =
                                TouchControllerSettingsManager.TURBO_SPEED_MIN..
                                    TouchControllerSettingsManager.TURBO_SPEED_MAX,
                            steps = 3,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            listOf(0.0f, 0.25f, 0.5f, 0.75f, 1.0f).forEach { stop ->
                                val isCurrent = turboSpeed == stop
                                Text(
                                    text = turboSpeedLabel(stop),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                    color =
                                        if (isCurrent) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = customLabel,
                    onValueChange = { updated ->
                        customLabel = updated.replace("\n", "").take(MAX_COMBO_CUSTOM_LABEL_LENGTH)
                    },
                    label = { Text(stringResource(R.string.touch_hud_editor_combo_custom_label)) },
                    placeholder = {
                        if (autoLabel.isNotEmpty()) {
                            Text(autoLabel)
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = canConfirm,
                onClick = { onConfirm(selectedKeys, customLabel, holdMode, turboEnabled, turboSpeed) },
            ) {
                Text(
                    text =
                        stringResource(
                            if (initialConfig != null) {
                                R.string.touch_hud_editor_save
                            } else {
                                R.string.touch_hud_editor_combo_add_action
                            },
                        ),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.touch_hud_editor_cancel))
            }
        },
    )
}

@Composable
private fun HudComboBindableChip(
    button: HudBindableButton,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color =
            when {
                selected -> MaterialTheme.colorScheme.primaryContainer
                !enabled -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.surfaceContainerHighest
            },
        contentColor =
            when {
                selected -> MaterialTheme.colorScheme.onPrimaryContainer
                !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.onSurface
            },
        border =
            BorderStroke(
                width = if (selected) 1.5.dp else 1.dp,
                color =
                    if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    },
            ),
        modifier =
            Modifier
                .height(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(enabled = enabled, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            val iconRes = button.iconRes
            if (iconRes != null) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = button.displayLabel,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = button.displayLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun HudToggleMemberChip(
    label: String,
    iconRes: Int?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color =
            if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHighest
            },
        contentColor =
            if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        border =
            BorderStroke(
                width = if (selected) 1.5.dp else 1.dp,
                color =
                    if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    },
            ),
        modifier =
            Modifier
                .height(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (iconRes != null) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = label,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun HudGroupToggleChip(
    label: String,
    isUngrouped: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color =
            if (isUngrouped) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHighest
            },
        contentColor =
            if (isUngrouped) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        border =
            BorderStroke(
                width = 1.dp,
                color =
                    if (isUngrouped) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    },
            ),
        modifier =
            Modifier
                .height(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = if (isUngrouped) Icons.AutoMirrored.Filled.CallMerge else Icons.AutoMirrored.Filled.CallSplit,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

private fun hitTestHudTarget(
    position: Offset,
    specs: List<HudControlSpec>,
    draft: TouchControllerSettingsManager.Settings,
    baseline: TouchControllerSettingsManager.Settings,
    showHiddenInEditor: Boolean,
    hideScreenshotGlobally: Boolean = false,
    beanShoulderButtons: Boolean = false,
    hudStyle: HudVisualStyle = HudVisualStyle.DEFAULT,
    canvasWidthPx: Float,
    canvasHeightPx: Float,
    densityScale: Float,
): HudDragTarget? {
    val minControlHalfHitPx = 22f * densityScale
    for (i in specs.indices.reversed()) {
        val spec = specs[i]
        val resolved =
            resolveHudControlBounds(
                spec = spec,
                override = draft.controlOverrides[spec.id],
                canvasWidthPx = canvasWidthPx,
                canvasHeightPx = canvasHeightPx,
                densityScale = densityScale,
                hideScreenshotGlobally = hideScreenshotGlobally,
                beanShoulderButtons = beanShoulderButtons,
                hudStyle = hudStyle,
            )
        if (!resolved.visible && !showHiddenInEditor) continue
        val halfHitW = max(resolved.widthPx / 2f, minControlHalfHitPx)
        val halfHitH = max(resolved.heightPx / 2f, minControlHalfHitPx)
        val centerX = resolved.centerXFraction * canvasWidthPx
        val centerY = resolved.centerYFraction * canvasHeightPx
        if (abs(position.x - centerX) <= halfHitW && abs(position.y - centerY) <= halfHitH) {
            return HudDragTarget.Control(spec)
        }
    }

    val viewport =
        draft.customViewport ?: baseline.customViewport
            ?: TouchControllerSettingsManager.HudViewportRect(0f, 0f, 1f, 0.55f)
    val vpLeft = viewport.xFraction * canvasWidthPx
    val vpTop = viewport.yFraction * canvasHeightPx
    val vpRight = vpLeft + viewport.widthFraction * canvasWidthPx
    val vpBottom = vpTop + viewport.heightFraction * canvasHeightPx
    val resizeHalfHitPx = 24f * densityScale
    val handleCenterX = vpRight - 18f * densityScale
    val handleCenterY = vpBottom - 18f * densityScale
    if (abs(position.x - handleCenterX) <= resizeHalfHitPx && abs(position.y - handleCenterY) <= resizeHalfHitPx) {
        return HudDragTarget.GameScreenResize
    }

    if (position.x in vpLeft..vpRight && position.y in vpTop..vpBottom) {
        return HudDragTarget.GameScreenMove
    }

    return null
}

private fun initRawDragAnchor(
    target: HudDragTarget,
    draft: TouchControllerSettingsManager.Settings,
    baseline: TouchControllerSettingsManager.Settings,
    beanShoulderButtons: Boolean = false,
    hudStyle: HudVisualStyle = HudVisualStyle.DEFAULT,
    canvasWidthPx: Float,
    canvasHeightPx: Float,
    densityScale: Float,
): Offset {
    val safeW = canvasWidthPx.coerceAtLeast(1f)
    val safeH = canvasHeightPx.coerceAtLeast(1f)
    val defaultViewport =
        baseline.customViewport
            ?: TouchControllerSettingsManager.HudViewportRect(0f, 0f, 1f, 0.55f)

    return when (target) {
        is HudDragTarget.Control -> {
            val resolved =
                resolveHudControlBounds(
                    spec = target.spec,
                    override = draft.controlOverrides[target.spec.id] ?: baseline.controlOverrides[target.spec.id],
                    canvasWidthPx = safeW,
                    canvasHeightPx = safeH,
                    densityScale = densityScale,
                    beanShoulderButtons = beanShoulderButtons,
                    hudStyle = hudStyle,
                )
            Offset(resolved.centerXFraction * safeW, resolved.centerYFraction * safeH)
        }
        HudDragTarget.GameScreenMove -> {
            val cur = draft.customViewport ?: defaultViewport
            Offset(cur.xFraction * safeW, cur.yFraction * safeH)
        }
        HudDragTarget.GameScreenResize -> {
            val cur = draft.customViewport ?: defaultViewport
            Offset(cur.widthFraction * safeW, cur.heightFraction * safeH)
        }
    }
}

private fun clampRawDragAnchor(
    target: HudDragTarget,
    raw: Offset,
    draft: TouchControllerSettingsManager.Settings,
    baseline: TouchControllerSettingsManager.Settings,
    beanShoulderButtons: Boolean = false,
    hudStyle: HudVisualStyle = HudVisualStyle.DEFAULT,
    canvasWidthPx: Float,
    canvasHeightPx: Float,
    densityScale: Float,
): Offset {
    val safeW = canvasWidthPx.coerceAtLeast(1f)
    val safeH = canvasHeightPx.coerceAtLeast(1f)
    val defaultViewport =
        baseline.customViewport
            ?: TouchControllerSettingsManager.HudViewportRect(0f, 0f, 1f, 0.55f)

    return when (target) {
        is HudDragTarget.Control -> {
            val resolved =
                resolveHudControlBounds(
                    spec = target.spec,
                    override = draft.controlOverrides[target.spec.id] ?: baseline.controlOverrides[target.spec.id],
                    canvasWidthPx = safeW,
                    canvasHeightPx = safeH,
                    densityScale = densityScale,
                    beanShoulderButtons = beanShoulderButtons,
                    hudStyle = hudStyle,
                )
            val halfW = (resolved.widthPx / 2f).coerceAtMost(safeW / 2f)
            val halfH = (resolved.heightPx / 2f).coerceAtMost(safeH / 2f)
            Offset(
                raw.x.coerceIn(halfW, (safeW - halfW).coerceAtLeast(halfW)),
                raw.y.coerceIn(halfH, (safeH - halfH).coerceAtLeast(halfH)),
            )
        }
        HudDragTarget.GameScreenMove -> {
            val cur = draft.customViewport ?: defaultViewport
            val maxX = ((1f - cur.widthFraction) * safeW).coerceAtLeast(0f)
            val maxY = ((1f - cur.heightFraction) * safeH).coerceAtLeast(0f)
            Offset(raw.x.coerceIn(0f, maxX), raw.y.coerceIn(0f, maxY))
        }
        HudDragTarget.GameScreenResize -> {
            val cur = draft.customViewport ?: defaultViewport
            val minW = TouchControllerSettingsManager.MIN_VIEWPORT_WIDTH * safeW
            val minH = TouchControllerSettingsManager.MIN_VIEWPORT_HEIGHT * safeH
            val maxW = ((1f - cur.xFraction) * safeW).coerceAtLeast(minW)
            val maxH = ((1f - cur.yFraction) * safeH).coerceAtLeast(minH)
            Offset(raw.x.coerceIn(minW, maxW), raw.y.coerceIn(minH, maxH))
        }
    }
}

private fun snapCoordinateToGrid(
    valuePx: Float,
    axisCenterPx: Float,
    stepPx: Float,
): Float {
    if (stepPx <= 1f) return valuePx
    return axisCenterPx + round((valuePx - axisCenterPx) / stepPx) * stepPx
}

private fun applyHudDragAtRawPosition(
    target: HudDragTarget,
    rawAnchor: Offset,
    snapToGrid: Boolean,
    gameAspectRatio: Float?,
    lockGameScreenAspect: Boolean,
    draft: TouchControllerSettingsManager.Settings,
    baseline: TouchControllerSettingsManager.Settings,
    beanShoulderButtons: Boolean = false,
    hudStyle: HudVisualStyle = HudVisualStyle.DEFAULT,
    canvasWidthPx: Float,
    canvasHeightPx: Float,
    densityScale: Float,
    onDraftChange: (TouchControllerSettingsManager.Settings) -> Unit,
): Offset? {
    val safeW = canvasWidthPx.coerceAtLeast(1f)
    val safeH = canvasHeightPx.coerceAtLeast(1f)
    val stepPx = HUD_GRID_STEP_DP * densityScale
    val axisCenterX = safeW / 2f
    val axisCenterY = safeH / 2f
    val defaultViewport =
        baseline.customViewport
            ?: TouchControllerSettingsManager.HudViewportRect(0f, 0f, 1f, 0.55f)

    when (target) {
        is HudDragTarget.Control -> {
            val spec = target.spec
            val existing =
                draft.controlOverrides[spec.id]
                    ?: baseline.controlOverrides[spec.id]
                    ?: TouchControllerSettingsManager.HudControlOverride(
                        xFraction = spec.defaultXFraction,
                        yFraction = spec.defaultYFraction,
                        scale = 1.0f,
                        visible = true,
                    )
            val curBounds =
                resolveHudControlBounds(
                    spec = spec,
                    override = existing,
                    canvasWidthPx = safeW,
                    canvasHeightPx = safeH,
                    densityScale = densityScale,
                    beanShoulderButtons = beanShoulderButtons,
                    hudStyle = hudStyle,
                )
            val halfW = (curBounds.widthPx / 2f).coerceAtMost(safeW / 2f)
            val halfH = (curBounds.heightPx / 2f).coerceAtMost(safeH / 2f)

            val candidateX = if (snapToGrid) snapCoordinateToGrid(rawAnchor.x, axisCenterX, stepPx) else rawAnchor.x
            val candidateY = if (snapToGrid) snapCoordinateToGrid(rawAnchor.y, axisCenterY, stepPx) else rawAnchor.y

            val finalX = candidateX.coerceIn(halfW, (safeW - halfW).coerceAtLeast(halfW))
            val finalY = candidateY.coerceIn(halfH, (safeH - halfH).coerceAtLeast(halfH))

            val updatedOverrides = draft.controlOverrides.toMutableMap()
            updatedOverrides[spec.id] = existing.copy(xFraction = finalX / safeW, yFraction = finalY / safeH)
            onDraftChange(draft.copy(controlOverrides = updatedOverrides))
            return Offset(finalX, finalY)
        }

        HudDragTarget.GameScreenMove -> {
            val cur = draft.customViewport ?: defaultViewport
            val vpWidthPx = cur.widthFraction * safeW
            val maxX = (safeW - vpWidthPx).coerceAtLeast(0f)
            val maxY = (safeH - cur.heightFraction * safeH).coerceAtLeast(0f)

            val finalX =
                if (snapToGrid && stepPx > 1f) {
                    val edgeThreshold = stepPx * 0.45f
                    when {
                        rawAnchor.x <= edgeThreshold -> 0f
                        maxX - rawAnchor.x <= edgeThreshold -> maxX
                        else -> {
                            val snappedCenter = snapCoordinateToGrid(rawAnchor.x + vpWidthPx / 2f, axisCenterX, stepPx)
                            (snappedCenter - vpWidthPx / 2f).coerceIn(0f, maxX)
                        }
                    }
                } else {
                    rawAnchor.x.coerceIn(0f, maxX)
                }

            val finalY =
                if (snapToGrid && stepPx > 1f) {
                    val edgeThreshold = stepPx * 0.45f
                    when {
                        rawAnchor.y <= edgeThreshold -> 0f
                        maxY - rawAnchor.y <= edgeThreshold -> maxY
                        else -> snapCoordinateToGrid(rawAnchor.y, axisCenterY, stepPx).coerceIn(0f, maxY)
                    }
                } else {
                    rawAnchor.y.coerceIn(0f, maxY)
                }

            onDraftChange(draft.copy(customViewport = cur.copy(xFraction = finalX / safeW, yFraction = finalY / safeH)))
            return null
        }

        HudDragTarget.GameScreenResize -> {
            val cur = draft.customViewport ?: defaultViewport
            val minW = TouchControllerSettingsManager.MIN_VIEWPORT_WIDTH * safeW
            val minH = TouchControllerSettingsManager.MIN_VIEWPORT_HEIGHT * safeH
            val maxW = ((1f - cur.xFraction) * safeW).coerceAtLeast(minW)
            val maxH = ((1f - cur.yFraction) * safeH).coerceAtLeast(minH)

            val candidateW =
                if (snapToGrid && stepPx > 1f) {
                    if (maxW - rawAnchor.x <= stepPx * 0.45f) {
                        maxW
                    } else {
                        (round(rawAnchor.x / stepPx) * stepPx).coerceIn(minW, maxW)
                    }
                } else {
                    rawAnchor.x.coerceIn(minW, maxW)
                }

            val candidateH =
                if (snapToGrid && stepPx > 1f) {
                    if (maxH - rawAnchor.y <= stepPx * 0.45f) {
                        maxH
                    } else {
                        (round(rawAnchor.y / stepPx) * stepPx).coerceIn(minH, maxH)
                    }
                } else {
                    rawAnchor.y.coerceIn(minH, maxH)
                }

            val (finalW, finalH) =
                if (lockGameScreenAspect && gameAspectRatio != null && gameAspectRatio > 0f && gameAspectRatio.isFinite()) {
                    val prevW = cur.widthFraction * safeW
                    val prevH = cur.heightFraction * safeH
                    val horizontalDelta = kotlin.math.abs(candidateW - prevW)
                    val verticalProjectedDelta = kotlin.math.abs(candidateH - prevH) * gameAspectRatio
                    var lockedW: Float
                    var lockedH: Float
                    if (verticalProjectedDelta > horizontalDelta) {
                        lockedH = candidateH
                        lockedW = lockedH * gameAspectRatio
                    } else {
                        lockedW = candidateW
                        lockedH = lockedW / gameAspectRatio
                    }
                    if (lockedW > maxW) {
                        lockedW = maxW
                        lockedH = lockedW / gameAspectRatio
                    } else if (lockedW < minW) {
                        lockedW = minW
                        lockedH = lockedW / gameAspectRatio
                    }
                    if (lockedH > maxH) {
                        lockedH = maxH
                        lockedW = (lockedH * gameAspectRatio).coerceIn(minW, maxW)
                    } else if (lockedH < minH) {
                        lockedH = minH
                        lockedW = (lockedH * gameAspectRatio).coerceIn(minW, maxW)
                    }
                    lockedW to lockedH.coerceIn(minH, maxH)
                } else {
                    candidateW to candidateH
                }

            onDraftChange(draft.copy(customViewport = cur.copy(widthFraction = finalW / safeW, heightFraction = finalH / safeH)))
            return null
        }
    }
}

private fun resizeViewportWidth(
    viewport: TouchControllerSettingsManager.HudViewportRect,
    targetWidthFraction: Float,
    gameAspectRatio: Float?,
    canvasAspectRatio: Float,
    lockAspect: Boolean,
): TouchControllerSettingsManager.HudViewportRect {
    var w = targetWidthFraction.coerceIn(TouchControllerSettingsManager.MIN_VIEWPORT_WIDTH, 1f)
    val h: Float
    if (lockAspect && gameAspectRatio != null && gameAspectRatio > 0f && canvasAspectRatio > 0f) {
        val normAspect = (gameAspectRatio / canvasAspectRatio).coerceAtLeast(0.05f)
        val clampedH = (w / normAspect).coerceIn(TouchControllerSettingsManager.MIN_VIEWPORT_HEIGHT, 1f)
        w = (clampedH * normAspect).coerceIn(TouchControllerSettingsManager.MIN_VIEWPORT_WIDTH, 1f)
        h = (w / normAspect).coerceIn(TouchControllerSettingsManager.MIN_VIEWPORT_HEIGHT, 1f)
    } else {
        h = viewport.heightFraction.coerceIn(TouchControllerSettingsManager.MIN_VIEWPORT_HEIGHT, 1f)
    }
    val x = viewport.xFraction.coerceIn(0f, (1f - w).coerceAtLeast(0f))
    val y = viewport.yFraction.coerceIn(0f, (1f - h).coerceAtLeast(0f))
    return viewport.copy(xFraction = x, yFraction = y, widthFraction = w, heightFraction = h)
}

private fun resizeViewportHeight(
    viewport: TouchControllerSettingsManager.HudViewportRect,
    targetHeightFraction: Float,
    gameAspectRatio: Float?,
    canvasAspectRatio: Float,
    lockAspect: Boolean,
): TouchControllerSettingsManager.HudViewportRect {
    var h = targetHeightFraction.coerceIn(TouchControllerSettingsManager.MIN_VIEWPORT_HEIGHT, 1f)
    val w: Float
    if (lockAspect && gameAspectRatio != null && gameAspectRatio > 0f && canvasAspectRatio > 0f) {
        val normAspect = (gameAspectRatio / canvasAspectRatio).coerceAtLeast(0.05f)
        val clampedW = (h * normAspect).coerceIn(TouchControllerSettingsManager.MIN_VIEWPORT_WIDTH, 1f)
        h = (clampedW / normAspect).coerceIn(TouchControllerSettingsManager.MIN_VIEWPORT_HEIGHT, 1f)
        w = (h * normAspect).coerceIn(TouchControllerSettingsManager.MIN_VIEWPORT_WIDTH, 1f)
    } else {
        w = viewport.widthFraction.coerceIn(TouchControllerSettingsManager.MIN_VIEWPORT_WIDTH, 1f)
    }
    val x = viewport.xFraction.coerceIn(0f, (1f - w).coerceAtLeast(0f))
    val y = viewport.yFraction.coerceIn(0f, (1f - h).coerceAtLeast(0f))
    return viewport.copy(xFraction = x, yFraction = y, widthFraction = w, heightFraction = h)
}

private fun fitViewportInsideCurrent(
    viewport: TouchControllerSettingsManager.HudViewportRect,
    gameAspectRatio: Float?,
    canvasAspectRatio: Float,
): TouchControllerSettingsManager.HudViewportRect {
    if (gameAspectRatio == null || !gameAspectRatio.isFinite() || gameAspectRatio <= 0f || canvasAspectRatio <= 0f) {
        return viewport
    }
    val normAspect = (gameAspectRatio / canvasAspectRatio).coerceAtLeast(0.05f)
    val curW = viewport.widthFraction.coerceIn(TouchControllerSettingsManager.MIN_VIEWPORT_WIDTH, 1f)
    val curH = viewport.heightFraction.coerceIn(TouchControllerSettingsManager.MIN_VIEWPORT_HEIGHT, 1f)
    val curAspect = curW / curH
    val fittedW: Float
    val fittedH: Float
    if (normAspect > curAspect) {
        fittedW = curW
        fittedH = (curW / normAspect).coerceIn(TouchControllerSettingsManager.MIN_VIEWPORT_HEIGHT, curH)
    } else {
        fittedH = curH
        fittedW = (curH * normAspect).coerceIn(TouchControllerSettingsManager.MIN_VIEWPORT_WIDTH, curW)
    }
    val centerX = viewport.xFraction + curW / 2f
    val centerY = viewport.yFraction + curH / 2f
    val x = (centerX - fittedW / 2f).coerceIn(0f, (1f - fittedW).coerceAtLeast(0f))
    val y = (centerY - fittedH / 2f).coerceIn(0f, (1f - fittedH).coerceAtLeast(0f))
    return viewport.copy(xFraction = x, yFraction = y, widthFraction = fittedW, heightFraction = fittedH)
}
